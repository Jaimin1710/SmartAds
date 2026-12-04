package AdsClass;

import android.app.Activity;
import android.content.Context;
import android.widget.FrameLayout;

import java.util.List;

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Uninstall Placement Manager.
 * <ul>
 *   <li>{@code uninstall_interonsplash} — ONLY UninstallSplash fullscreen ad
 *       ({@code true}=Interstitial, {@code false}=AppOpen)</li>
 *   <li>Retention / Feedback clicks — ALWAYS Interstitial via
 *       {@code uninstall_inter_priority} / {@code uninstall_inter_fail_priority}</li>
 * </ul>
 */
public final class UninstallAdManager {

    private UninstallAdManager() {
    }

    public static void preloadUninstallAds(Context context) {
        if (context == null || !AdUtils.isNetworkAvailable(context)) {
            return;
        }
        Context appContext = context.getApplicationContext();
        ParallelPriorityPreloadNativeManager.getInstance(appContext).fillQueue();
        // Retention/Feedback always need interstitial — always preload
        ParallelPriorityInterstitialManager.getInstance(appContext).fillQueue();
        // Splash may use AppOpen when uninstall_interonsplash=false
        boolean splashUsesInter = SessionManager.getBoolean(
                appContext, SessionManager.KEY_UNINSTALL_INTER_ON_SPLASH, true);
        if (!splashUsesInter) {
            ParallelPriorityAppOpenManager.getInstance(appContext).fillQueue();
        }
    }

    public static void showUninstallBigNative(
            Activity activity,
            FrameLayout container,
            NativeAdManager.OnAdLoadStatusListener listener
    ) {
        if (!AdUtils.isActivityValid(activity) || container == null) {
            if (listener != null) {
                listener.onAdFailed();
            }
            return;
        }
        List<Integer> chain = InterstitialAdManager.buildPriorityChain(
                activity,
                SessionManager.KEY_UNINSTALL_NATIVE_PRIORITY,
                SessionManager.KEY_UNINSTALL_NATIVE_FAIL_PRIORITY,
                new int[]{1, 2, 3, 4}
        );
        NativeAdManager.showNativeWithCustomChain(activity, container, true, false, chain, listener);
    }

    /**
     * UninstallSplash only — respects {@code uninstall_interonsplash}.
     * true → Interstitial (uninstall_inter_priority), false → AppOpen.
     */
    public static void showUninstallSplashFullScreenAd(Activity activity, Runnable onComplete) {
        if (!AdUtils.isActivityValid(activity)) {
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }
        Runnable done = () -> {
            if (onComplete != null) {
                onComplete.run();
            }
        };

        boolean useInterstitial = SessionManager.getBoolean(
                activity, SessionManager.KEY_UNINSTALL_INTER_ON_SPLASH, true);

        if (!useInterstitial) {
            if (ParallelPriorityAppOpenManager.getInstance(activity).showReadyAd(activity, done)) {
                ParallelPriorityAppOpenManager.getInstance(activity).fillQueue();
                return;
            }
            if (!AdUtils.isNetworkAvailable(activity)) {
                done.run();
                return;
            }
            AppOpenAdFormatManager.loadAndShow(activity, shown -> done.run());
            return;
        }

        showUninstallInterstitialAlways(activity, onComplete);
    }

    /**
     * Retention / Feedback / any non-splash uninstall click.
     * ALWAYS Interstitial using {@code uninstall_inter_priority} /
     * {@code uninstall_inter_fail_priority}. Ignores {@code uninstall_interonsplash}.
     */
    public static void showUninstallInterstitialAlways(Activity activity, Runnable onComplete) {
        if (!AdUtils.isActivityValid(activity)) {
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }
        Runnable done = () -> {
            if (onComplete != null) {
                onComplete.run();
            }
        };

        ParallelPriorityInterstitialManager ppm =
                ParallelPriorityInterstitialManager.getInstance(activity);
        if (ppm.showFloorAd(activity, () -> {
            ppm.fillQueue();
            done.run();
        }) || ppm.showPreloadAd(activity, () -> {
            ppm.fillQueue();
            done.run();
        })) {
            return;
        }

        if (!AdUtils.isNetworkAvailable(activity)) {
            done.run();
            return;
        }

        List<Integer> chain = InterstitialAdManager.buildPriorityChain(
                activity,
                SessionManager.KEY_UNINSTALL_INTER_PRIORITY,
                SessionManager.KEY_UNINSTALL_INTER_FAIL_PRIORITY,
                new int[]{1, 2, 3}
        );
        InterstitialAdManager.loadAndShowWithCustomChain(activity, chain, shown -> done.run());
    }

    /**
     * @deprecated Use {@link #showUninstallSplashFullScreenAd} or
     * {@link #showUninstallInterstitialAlways}. Kept for binary compat — maps to interstitial-always.
     */
    @Deprecated
    public static void showUninstallFullScreenAd(Activity activity, Runnable onComplete) {
        showUninstallInterstitialAlways(activity, onComplete);
    }
}
