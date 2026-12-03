package AdsClass;

import android.content.Context;

import Helpers.SessionManager;

/**
 * Triggers Big Native preloading on post-splash and placement transitions when enabled.
 */
public final class PreLoanBigNativeAd {

    private PreLoanBigNativeAd() {
    }

    public static void preloadBigNativeAdFunc(Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        boolean needPreload = SessionManager.getBoolean(appContext, SessionManager.KEY_NEED_PRELOAD_NTV, true)
                || SessionManager.getBoolean(appContext, SessionManager.KEY_PRELOAD_BIG_NTV, true);
        if (!needPreload) {
            return;
        }
        ParallelPriorityPreloadNativeManager.getInstance(appContext).fillQueue();
        ParallelPriorityNativeManager.getInstance(appContext).fillQueue();
    }
}
