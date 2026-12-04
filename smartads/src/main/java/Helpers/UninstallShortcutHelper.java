package Helpers;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import java.util.Collections;
import java.util.List;

import AdsClass.UninstallSplashActivity;
import com.smartads.sdk.R;

/**
 * Creates / deletes the dynamic "Uninstall" launcher shortcut based on
 * {@link SessionManager#KEY_UNINSTALL_SHORTCUT}. Does not touch other app shortcuts.
 */
public final class UninstallShortcutHelper {

    public static final String SHORTCUT_ID = "shortcut_uninstall";
    public static final String ACTION_SHORTCUT_UNINSTALL = "com.smartads.sdk.SHORTCUT_UNINSTALL";

    private UninstallShortcutHelper() {
    }

    /**
     * Reads {@code uninstall_shortcut} pref and publishes or removes the dynamic shortcut.
     * Safe to call from Application.onCreate and right after remote-config save.
     */
    public static void apply(Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) {
            return;
        }
        boolean enabled = SessionManager.getBoolean(
                appContext, SessionManager.KEY_UNINSTALL_SHORTCUT, false);
        if (enabled) {
            publishUninstallShortcut(appContext);
        } else {
            removeUninstallShortcut(appContext);
        }
    }

    private static void publishUninstallShortcut(Context context) {
        try {
            ComponentName launcherComponent = resolveLauncherComponent(context);
            if (launcherComponent == null) {
                AdUtils.logE("Uninstall shortcut: no MAIN/LAUNCHER activity found", null);
                return;
            }

            Intent target = new Intent(context, UninstallSplashActivity.class);
            target.setAction(ACTION_SHORTCUT_UNINSTALL);
            target.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

            ShortcutInfoCompat shortcut = new ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
                    .setShortLabel(context.getString(R.string.sa_shortcut_uninstall))
                    .setLongLabel(context.getString(R.string.sa_shortcut_uninstall))
                    .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_uninstall))
                    .setIntent(target)
                    .setActivity(launcherComponent)
                    .setRank(0)
                    .build();

            ShortcutManagerCompat.addDynamicShortcuts(context, Collections.singletonList(shortcut));
            AdUtils.logD("Uninstall dynamic shortcut published");
        } catch (Throwable t) {
            AdUtils.logE("Failed to publish uninstall shortcut", t);
        }
    }

    private static void removeUninstallShortcut(Context context) {
        try {
            ShortcutManagerCompat.removeDynamicShortcuts(
                    context, Collections.singletonList(SHORTCUT_ID));
            AdUtils.logD("Uninstall dynamic shortcut removed (id only)");
        } catch (Throwable t) {
            AdUtils.logE("Failed to remove uninstall shortcut", t);
        }
    }

    /**
     * Resolves the host app's MAIN/LAUNCHER activity for ShortcutInfo.setActivity(...).
     */
    public static ComponentName resolveLauncherComponent(Context context) {
        if (context == null) {
            return null;
        }
        PackageManager pm = context.getPackageManager();
        Intent launch = pm.getLaunchIntentForPackage(context.getPackageName());
        if (launch != null && launch.getComponent() != null) {
            return launch.getComponent();
        }
        Intent probe = new Intent(Intent.ACTION_MAIN);
        probe.addCategory(Intent.CATEGORY_LAUNCHER);
        probe.setPackage(context.getPackageName());
        List<ResolveInfo> matches = pm.queryIntentActivities(probe, 0);
        if (matches == null || matches.isEmpty() || matches.get(0).activityInfo == null) {
            return null;
        }
        return new ComponentName(
                matches.get(0).activityInfo.packageName,
                matches.get(0).activityInfo.name);
    }

    /**
     * Opens system App Info page for this package ({@link Settings#ACTION_APPLICATION_DETAILS_SETTINGS}).
     * User can uninstall from there. Falls back to {@link Intent#ACTION_DELETE} if details fails.
     */
    public static void launchSystemUninstall(Context context) {
        if (context == null) {
            return;
        }
        Uri packageUri = Uri.parse("package:" + context.getPackageName());
        try {
            Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri);
            if (!(context instanceof android.app.Activity)) {
                details.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(details);
        } catch (Throwable first) {
            AdUtils.logE("App Info page failed, trying ACTION_DELETE", first);
            try {
                Intent delete = new Intent(Intent.ACTION_DELETE, packageUri);
                delete.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(delete);
            } catch (Throwable second) {
                AdUtils.logE("Failed to open uninstall / app details", second);
            }
        }
    }
}
