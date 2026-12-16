package Helpers;

import android.app.Activity;
import android.view.View;
import android.view.Window;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import AdsClass.SmartAdsConfig;

/**
 * Uninstall Splash / Retention / Feedback follow host light/dark the same way as native ads:
 * {@code setHaveDarkMode(true)} + night UI → dark colors; otherwise force light.
 */
public final class UninstallThemeHelper {

    private UninstallThemeHelper() {
    }

    /**
     * Call before {@code setContentView}. Applies local night mode from
     * {@link SmartAdsConfig#isHaveDarkMode()} + {@link SessionManager#isNightModeUi(android.content.Context)}.
     */
    public static void applyBeforeContent(AppCompatActivity activity) {
        if (activity == null) {
            return;
        }
        boolean useDark = SmartAdsConfig.getInstance().isHaveDarkMode()
                && SessionManager.isNightModeUi(activity);
        activity.getDelegate().setLocalNightMode(
                useDark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
    }

    /** After content + window ready: status-bar icon contrast for light/dark uninstall UI. */
    public static void applyStatusBarIcons(Activity activity) {
        if (activity == null || activity.getWindow() == null) {
            return;
        }
        Window window = activity.getWindow();
        View decor = window.getDecorView();
        boolean useDark = SmartAdsConfig.getInstance().isHaveDarkMode()
                && SessionManager.isNightModeUi(activity);
        WindowCompat.setDecorFitsSystemWindows(window, true);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(window, decor);
        if (controller != null) {
            // Light status-bar icons on dark bg; dark icons on light bg
            controller.setAppearanceLightStatusBars(!useDark);
        }
    }
}
