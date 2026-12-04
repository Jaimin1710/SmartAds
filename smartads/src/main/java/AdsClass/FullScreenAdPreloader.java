package AdsClass;

import android.content.Context;

/**
 * Warms interstitial + app-open + full-native pools used by fullscreen / splash.
 */
public final class FullScreenAdPreloader {

    private FullScreenAdPreloader() {
    }

    public static void preloadAll(Context context) {
        if (context == null) {
            return;
        }
        ParallelPriorityInterstitialManager.preloadIfConfigured(context);
        ParallelPriorityAppOpenManager.preloadIfConfigured(context);
        ParallelPriorityNativeManager.preloadIfConfigured(context);
    }
}
