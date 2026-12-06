package Helpers;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;

/**
 * Soft in-app update prompt from PHP:
 * <ul>
 *   <li>{@code isonupdate=true} → skip (no check)</li>
 *   <li>{@code isonupdate=false} → compare PHP {@code version} to app versionName
 *       (or versionCode if remote is numeric); mismatch → soft dialog</li>
 *   <li>Update → open {@code updatelink}; Continue → proceed without update</li>
 * </ul>
 */
public final class SoftUpdateHelper {

    private SoftUpdateHelper() {
    }

    public static void checkAndPrompt(Activity activity, Runnable onContinue) {
        if (!AdUtils.isActivityValid(activity)) {
            runSafe(onContinue);
            return;
        }
        // true = ignore update gate entirely
        if (SessionManager.getBoolean(activity, SessionManager.KEY_IS_ON_UPDATE, false)) {
            AdUtils.logD("SoftUpdate skip: isonupdate=true");
            runSafe(onContinue);
            return;
        }

        String remoteVersion = SessionManager.getString(activity, SessionManager.KEY_VERSION, "").trim();
        if (TextUtils.isEmpty(remoteVersion)) {
            AdUtils.logD("SoftUpdate skip: empty PHP version");
            runSafe(onContinue);
            return;
        }

        String localName = "";
        long localCode = 0L;
        try {
            PackageInfo info;
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                info = activity.getPackageManager().getPackageInfo(
                        activity.getPackageName(), PackageManager.PackageInfoFlags.of(0));
            } else {
                info = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            }
            localName = info.versionName != null ? info.versionName.trim() : "";
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                localCode = info.getLongVersionCode();
            } else {
                localCode = info.versionCode;
            }
        } catch (Exception e) {
            AdUtils.logE("SoftUpdate: failed to read package version", e);
            runSafe(onContinue);
            return;
        }

        if (versionsMatch(remoteVersion, localName, localCode)) {
            AdUtils.logD("SoftUpdate skip: version match remote=" + remoteVersion
                    + " localName=" + localName + " localCode=" + localCode);
            runSafe(onContinue);
            return;
        }

        String updateLink = SessionManager.getString(activity, SessionManager.KEY_UPDATE_LINK, "").trim();
        AdUtils.logD("SoftUpdate show dialog remote=" + remoteVersion
                + " localName=" + localName + " localCode=" + localCode);
        showSoftDialog(activity, remoteVersion, updateLink, onContinue);
    }

    private static boolean versionsMatch(String remote, String localName, long localCode) {
        if (remote.equalsIgnoreCase(localName)) {
            return true;
        }
        return remote.matches("\\d+") && remote.equals(String.valueOf(localCode));
    }

    private static void showSoftDialog(
            Activity activity,
            String remoteVersion,
            String updateLink,
            Runnable onContinue
    ) {
        try {
            Dialog dialog = new Dialog(activity);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setContentView(com.smartads.sdk.R.layout.dialog_soft_update);
            dialog.setCancelable(false);

            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                window.setDimAmount(0.72f);
            }

            TextView tvVersion = dialog.findViewById(com.smartads.sdk.R.id.tv_soft_update_version);
            if (tvVersion != null && !TextUtils.isEmpty(remoteVersion)) {
                tvVersion.setVisibility(View.VISIBLE);
                tvVersion.setText(activity.getString(
                        com.smartads.sdk.R.string.sa_soft_update_version_fmt, remoteVersion));
            }

            View btnUpdate = dialog.findViewById(com.smartads.sdk.R.id.btn_soft_update);
            View btnContinue = dialog.findViewById(com.smartads.sdk.R.id.btn_soft_continue);

            if (btnUpdate != null) {
                btnUpdate.setOnClickListener(v -> openUpdateLink(activity, updateLink));
            }
            if (btnContinue != null) {
                btnContinue.setOnClickListener(v -> {
                    try {
                        dialog.dismiss();
                    } catch (Exception ignored) {
                    }
                    runSafe(onContinue);
                });
            }

            dialog.show();
        } catch (Exception e) {
            AdUtils.logE("SoftUpdate dialog failed", e);
            runSafe(onContinue);
        }
    }

    private static void openUpdateLink(Activity activity, String updateLink) {
        String link = updateLink;
        if (TextUtils.isEmpty(link)) {
            link = "https://play.google.com/store/apps/details?id=" + activity.getPackageName();
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(link));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
        } catch (Exception e) {
            AdUtils.logE("SoftUpdate failed to open updatelink=" + link, e);
        }
    }

    private static void runSafe(Runnable r) {
        if (r != null) {
            r.run();
        }
    }
}
