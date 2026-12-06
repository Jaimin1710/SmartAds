package Helpers;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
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

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Soft in-app update prompt from PHP:
 * <ul>
 *   <li>{@code isonupdate=true} → skip (no check)</li>
 *   <li>{@code isonupdate=false} → compare PHP {@code version} to app versionName
 *       (or versionCode if remote is numeric); mismatch → soft dialog</li>
 *   <li>Update → open {@code updatelink}; Continue → proceed without update</li>
 * </ul>
 * After background worker parse, {@link #markPendingIfNeeded(Context)} flags a pending prompt
 * so the next splash / resumed Activity still shows the dialog.
 */
public final class SoftUpdateHelper {

    private static final AtomicBoolean DIALOG_VISIBLE = new AtomicBoolean(false);

    private SoftUpdateHelper() {
    }

    /**
     * Call after every successful config parse (splash API + {@code AdConfigWorker}).
     * Marks pending when a soft update should be shown on next UI opportunity.
     */
    public static void markPendingIfNeeded(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        if (SessionManager.getBoolean(app, SessionManager.KEY_IS_ON_UPDATE, false)) {
            SessionManager.putBoolean(app, SessionManager.KEY_SOFT_UPDATE_PENDING, false);
            AdUtils.logD("SoftUpdate pending clear: isonupdate=true");
            return;
        }
        String remote = SessionManager.getString(app, SessionManager.KEY_VERSION, "").trim();
        if (TextUtils.isEmpty(remote)) {
            SessionManager.putBoolean(app, SessionManager.KEY_SOFT_UPDATE_PENDING, false);
            return;
        }
        LocalVersion local = readLocalVersion(app);
        if (local == null) {
            return;
        }
        boolean match = versionsMatch(remote, local.name, local.code);
        SessionManager.putBoolean(app, SessionManager.KEY_SOFT_UPDATE_PENDING, !match);
        AdUtils.logD("SoftUpdate pending=" + (!match)
                + " remote=" + remote
                + " localName=" + local.name
                + " localCode=" + local.code);
    }

    /**
     * Splash / explicit gate: always evaluate prefs (after hydrate or fresh API).
     */
    public static void checkAndPrompt(Activity activity, Runnable onContinue) {
        promptInternal(activity, false, onContinue);
    }

    /**
     * After worker updated prefs while app was alive / before next cold splash:
     * show only if {@link SessionManager#KEY_SOFT_UPDATE_PENDING} is set.
     */
    public static void checkPendingIfNeeded(Activity activity) {
        if (!AdUtils.isActivityValid(activity)) {
            return;
        }
        // Splash has its own checkAndPrompt path
        if (activity.getClass().getName().contains("SplashActivity")) {
            return;
        }
        if (!SessionManager.getBoolean(activity, SessionManager.KEY_SOFT_UPDATE_PENDING, false)) {
            return;
        }
        AdUtils.logD("SoftUpdate pending resume check on " + activity.getClass().getSimpleName());
        promptInternal(activity, true, () ->
                SessionManager.putBoolean(activity, SessionManager.KEY_SOFT_UPDATE_PENDING, false));
    }

    private static void promptInternal(Activity activity, boolean pendingOnly, Runnable onContinue) {
        if (!AdUtils.isActivityValid(activity)) {
            runSafe(onContinue);
            return;
        }
        if (SessionManager.getBoolean(activity, SessionManager.KEY_IS_ON_UPDATE, false)) {
            AdUtils.logD("SoftUpdate skip: isonupdate=true");
            SessionManager.putBoolean(activity, SessionManager.KEY_SOFT_UPDATE_PENDING, false);
            runSafe(onContinue);
            return;
        }

        String remoteVersion = SessionManager.getString(activity, SessionManager.KEY_VERSION, "").trim();
        if (TextUtils.isEmpty(remoteVersion)) {
            AdUtils.logD("SoftUpdate skip: empty PHP version");
            SessionManager.putBoolean(activity, SessionManager.KEY_SOFT_UPDATE_PENDING, false);
            runSafe(onContinue);
            return;
        }

        LocalVersion local = readLocalVersion(activity);
        if (local == null) {
            runSafe(onContinue);
            return;
        }

        if (versionsMatch(remoteVersion, local.name, local.code)) {
            AdUtils.logD("SoftUpdate skip: version match remote=" + remoteVersion
                    + " localName=" + local.name + " localCode=" + local.code);
            SessionManager.putBoolean(activity, SessionManager.KEY_SOFT_UPDATE_PENDING, false);
            runSafe(onContinue);
            return;
        }

        if (pendingOnly && !SessionManager.getBoolean(
                activity, SessionManager.KEY_SOFT_UPDATE_PENDING, false)) {
            runSafe(onContinue);
            return;
        }

        String updateLink = SessionManager.getString(activity, SessionManager.KEY_UPDATE_LINK, "").trim();
        AdUtils.logD("SoftUpdate SHOW dialog remote=" + remoteVersion
                + " localName=" + local.name + " localCode=" + local.code
                + " pendingOnly=" + pendingOnly);
        showSoftDialog(activity, remoteVersion, updateLink, () -> {
            SessionManager.putBoolean(activity, SessionManager.KEY_SOFT_UPDATE_PENDING, false);
            runSafe(onContinue);
        });
    }

    private static boolean versionsMatch(String remote, String localName, long localCode) {
        if (TextUtils.isEmpty(remote)) {
            return true;
        }
        if (remote.equalsIgnoreCase(localName)) {
            return true;
        }
        // 1.0.0 ↔ 1.0 ↔ 1
        if (normalizeVersion(remote).equalsIgnoreCase(normalizeVersion(localName))) {
            return true;
        }
        return remote.matches("\\d+") && remote.equals(String.valueOf(localCode));
    }

    /** Strip trailing {@code .0} so PHP {@code 1.0.0} matches app {@code 1.0}. */
    private static String normalizeVersion(String version) {
        if (version == null) {
            return "";
        }
        String s = version.trim();
        while (s.endsWith(".0")) {
            s = s.substring(0, s.length() - 2);
        }
        return s;
    }

    private static LocalVersion readLocalVersion(Context context) {
        try {
            PackageInfo info;
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                info = context.getPackageManager().getPackageInfo(
                        context.getPackageName(), PackageManager.PackageInfoFlags.of(0));
            } else {
                info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            }
            LocalVersion v = new LocalVersion();
            v.name = info.versionName != null ? info.versionName.trim() : "";
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                v.code = info.getLongVersionCode();
            } else {
                v.code = info.versionCode;
            }
            return v;
        } catch (Exception e) {
            AdUtils.logE("SoftUpdate: failed to read package version", e);
            return null;
        }
    }

    private static void showSoftDialog(
            Activity activity,
            String remoteVersion,
            String updateLink,
            Runnable onContinue
    ) {
        if (!DIALOG_VISIBLE.compareAndSet(false, true)) {
            AdUtils.logD("SoftUpdate dialog already visible — skip duplicate");
            return;
        }
        try {
            Dialog dialog = new Dialog(activity);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setContentView(com.smartads.sdk.R.layout.dialog_soft_update);
            dialog.setCancelable(false);
            dialog.setOnDismissListener(d -> DIALOG_VISIBLE.set(false));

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
                    DIALOG_VISIBLE.set(false);
                    runSafe(onContinue);
                });
            }

            dialog.show();
        } catch (Exception e) {
            DIALOG_VISIBLE.set(false);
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

    private static final class LocalVersion {
        String name = "";
        long code = 0L;
    }
}
