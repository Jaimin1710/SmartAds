package AdsClass;

import android.app.Activity;
import android.content.Context;
import android.widget.FrameLayout;

import java.util.List;

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Optional Uninstall Placement Manager providing unthrottled Big Native and Interstitial/AppOpen
 * ad loading driven by "uninstall_native_priority", "uninstall_native_fail_priority",
 * "uninstall_inter_priority", "uninstall_inter_fail_priority", and "uninstall_interonsplash".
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
        boolean useInterstitial = SessionManager.getBoolean(
                appContext, SessionManager.KEY_UNINSTALL_INTER_ON_SPLASH, true);
        if (useInterstitial) {
            ParallelPriorityInterstitialManager.getInstance(appContext).fillQueue();
        } else {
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
     * Shows an unthrottled full-screen Uninstall ad ASAP.
     * Prefers already-preloaded floor/preload interstitials (instant), then loads on demand.
     */
    public static void showUninstallFullScreenAd(Activity activity, Runnable onComplete) {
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

        // 1) Instant path — show already ready preloaded ads
        if (useInterstitial) {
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
        } else {
            if (ParallelPriorityAppOpenManager.getInstance(activity).showReadyAd(activity, done)) {
                ParallelPriorityAppOpenManager.getInstance(activity).fillQueue();
                return;
            }
        }

        if (!AdUtils.isNetworkAvailable(activity)) {
            done.run();
            return;
        }

        // 2) Fallback — load then show
        if (!useInterstitial) {
            AppOpenAdFormatManager.loadAndShow(activity, shown -> done.run());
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
}
