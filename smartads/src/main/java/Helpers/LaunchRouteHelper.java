package Helpers;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import AdsClass.SmartAdsConfig;
import Models.NextScreen;

/**
 * Handles reinstall-safe preference sanitization against PackageInfo.firstInstallTime
 * and resolves post-splash navigation routes across host app screens.
 */
public final class LaunchRouteHelper {

    public interface AppLockStateProvider {
        boolean isAppLockRequired(Context context);
    }

    private static volatile Class<? extends Activity> mainActivityClass;
    private static volatile Class<? extends Activity> permissionActivityClass;
    private static volatile Class<? extends Activity> languageActivityClass;
    private static volatile Class<? extends Activity> appLockActivityClass;
    private static volatile AppLockStateProvider appLockStateProvider;

    private LaunchRouteHelper() {
    }

    public static void registerRoutes(
            Class<? extends Activity> mainActivity,
            Class<? extends Activity> permissionActivity,
            Class<? extends Activity> languageActivity,
            Class<? extends Activity> appLockActivity
    ) {
        mainActivityClass = mainActivity;
        permissionActivityClass = permissionActivity;
        languageActivityClass = languageActivity;
        appLockActivityClass = appLockActivity;
    }

    public static void setAppLockStateProvider(AppLockStateProvider provider) {
        appLockStateProvider = provider;
    }

    /**
     * Detects Play Auto Backup restores by comparing persisted install time with the OS
     * PackageInfo.firstInstallTime. When mismatched, resets onboarding/permission/splash gates.
     */
    public static void sanitizePrefsForThisInstall(Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        long currentInstallTime = getFirstInstallTime(appContext);
        if (currentInstallTime <= 0L) {
            return;
        }

        long savedInstallTime = SessionManager.getLong(appContext, SessionManager.KEY_INSTALL_TIMESTAMP, -1L);
        if (savedInstallTime != currentInstallTime) {
            SessionManager.getEditor(appContext)
                    .putLong(SessionManager.KEY_INSTALL_TIMESTAMP, currentInstallTime)
                    .putBoolean(SessionManager.KEY_SPLASH_FIRST_TIME_DONE, false)
                    .putBoolean(SessionManager.KEY_IS_FIRST_APP_LAUNCH, true)
                    .putBoolean(SessionManager.KEY_M1_TIME, false)
                    .putBoolean(SessionManager.KEY_PERMISSION_DONE, false)
                    .putBoolean(SessionManager.KEY_LANGUAGE_DONE, false)
                    .putBoolean(SessionManager.KEY_REFERRER_CHECKED, false)
                    .putBoolean(SessionManager.KEY_IS_INSTALL, false)
                    .putString(SessionManager.PREF_UTM_DATA, "")
                    .apply();
            AdUtils.logD("Sanitized preferences for fresh install timestamp: " + currentInstallTime);
        }
    }

    @SuppressWarnings("deprecation")
    private static long getFirstInstallTime(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo info;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                info = pm.getPackageInfo(
                        context.getPackageName(), PackageManager.PackageInfoFlags.of(0));
            } else {
                info = pm.getPackageInfo(context.getPackageName(), 0);
            }
            return info != null ? info.firstInstallTime : -1L;
        } catch (Exception e) {
            return -1L;
        }
    }

    public static void markPermissionFlowCompleted(Context context, boolean completed) {
        SessionManager.putBoolean(context, SessionManager.KEY_PERMISSION_DONE, completed);
    }

    public static boolean isPermissionFlowCompleted(Context context) {
        return SessionManager.getBoolean(context, SessionManager.KEY_PERMISSION_DONE, false);
    }

    public static void markLanguageFlowCompleted(Context context, boolean completed) {
        SessionManager.putBoolean(context, SessionManager.KEY_LANGUAGE_DONE, completed);
    }

    public static boolean isLanguageFlowCompleted(Context context) {
        return SessionManager.getBoolean(context, SessionManager.KEY_LANGUAGE_DONE, false);
    }

    public static void setAppLockEnabled(Context context, boolean enabled) {
        SessionManager.putBoolean(context, SessionManager.KEY_APP_LOCK_ENABLED, enabled);
    }

    public static boolean isAppLockPending(Context context) {
        if (appLockStateProvider != null) {
            return appLockStateProvider.isAppLockRequired(context);
        }
        boolean enabled = SessionManager.getBoolean(context, SessionManager.KEY_APP_LOCK_ENABLED, false);
        boolean unlocked = SessionManager.getBoolean(context, SessionManager.KEY_APP_LOCK_UNLOCKED, false);
        return enabled && !unlocked && getEffectiveAppLockClass() != null;
    }

    /**
     * Resolves next screen after splash:
     * - newmode=true -> Permission -> Language -> (AppLock) -> Main
     * - newmode=false + direct_home_mode=true -> (AppLock) -> Main
     * - newmode=false + direct_home_mode=false -> Permission -> Language -> (AppLock) -> Main
     */
    public static NextScreen resolveNextScreen(Context context) {
        boolean newMode = SessionManager.getBoolean(context, SessionManager.KEY_NEW_MODE, false);
        boolean directHomeMode = SessionManager.getBoolean(context, SessionManager.KEY_DIRECT_HOME_MODE, false);
        if (!SessionManager.contains(context, SessionManager.KEY_DIRECT_HOME_MODE)
                && SessionManager.contains(context, "directhomemode")) {
            directHomeMode = SessionManager.getBoolean(context, "directhomemode", false);
        }

        if (newMode || !directHomeMode) {
            if (!isPermissionFlowCompleted(context) && getEffectivePermissionClass() != null) {
                return NextScreen.PERMISSION;
            }
            if (!isLanguageFlowCompleted(context) && getEffectiveLanguageClass() != null) {
                return NextScreen.LANGUAGE;
            }
        }

        if (isAppLockPending(context)) {
            return NextScreen.APPLOCK;
        }
        return NextScreen.MAIN;
    }

    public static Intent buildIntentForScreen(Context context, NextScreen screen) {
        Class<? extends Activity> target = null;
        if (screen == NextScreen.PERMISSION) {
            target = getEffectivePermissionClass();
        } else if (screen == NextScreen.LANGUAGE) {
            target = getEffectiveLanguageClass();
        } else if (screen == NextScreen.APPLOCK) {
            target = getEffectiveAppLockClass();
        }
        if (target == null) {
            target = getEffectiveMainClass();
        }
        if (target == null) {
            return context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        }
        return new Intent(context, target);
    }

    public static void navigateToNextScreen(Activity activity, boolean noAnimation) {
        if (!AdUtils.isActivityValid(activity)) {
            return;
        }
        NextScreen next = resolveNextScreen(activity);
        Intent intent = buildIntentForScreen(activity, next);
        if (intent == null) {
            activity.finish();
            return;
        }
        if (noAnimation) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        }
        activity.startActivity(intent);
        if (noAnimation) {
            activity.overridePendingTransition(0, 0);
        }
        activity.finish();
    }

    private static Class<? extends Activity> getEffectiveMainClass() {
        return mainActivityClass != null
                ? mainActivityClass
                : SmartAdsConfig.getInstance().getMainActivityClass();
    }

    private static Class<? extends Activity> getEffectivePermissionClass() {
        return permissionActivityClass != null
                ? permissionActivityClass
                : SmartAdsConfig.getInstance().getPermissionActivityClass();
    }

    private static Class<? extends Activity> getEffectiveLanguageClass() {
        return languageActivityClass != null
                ? languageActivityClass
                : SmartAdsConfig.getInstance().getLanguageActivityClass();
    }

    private static Class<? extends Activity> getEffectiveAppLockClass() {
        return appLockActivityClass != null
                ? appLockActivityClass
                : SmartAdsConfig.getInstance().getAppLockActivityClass();
    }
}
