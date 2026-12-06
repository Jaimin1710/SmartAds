package AdsClass;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.AdUtils;
import Helpers.FullScreenLoadingDialog;
import Helpers.SessionManager;

/**
 * Splash + fullscreen facade.
 * <p>
 * Fullscreen: gated by {@code intercnt}/{@code bcnt}, then round-robin on
 * {@code newFullScreenAdPriority} (each click advances one index). Soft-fallback
 * only if that format fails. 1=Inter 2=AppOpen 3=FullNative 4=Qureka 5=Rewarded.
 */
public final class AdsHandler {

    /**
     * Skips left before next forward show ({@code intercnt}).
     * 0 = show this click. After successful show → set to N-1 (e.g. N=2 → show, skip, show…).
     */
    private static int forwardSkipsLeft = 0;
    /** Same for back ({@code bcnt}). */
    private static int backSkipsLeft = 0;
    private static long lastFullScreenAdTimeMs = 0L;
    private static int rotationCursor = 0;

    private AdsHandler() {
    }

    public static void ShowFullScreenAd(Activity activity, Runnable onComplete) {
        handleFullScreenTrigger(activity, false, onComplete);
    }

    public static void ShowBCBAd(Activity activity, Runnable onComplete) {
        if (activity != null && !SessionManager.getBoolean(activity, SessionManager.KEY_ON_BACK, true)) {
            runSafe(onComplete);
            return;
        }
        handleFullScreenTrigger(activity, true, onComplete);
    }

    private static void handleFullScreenTrigger(Activity activity, boolean isBack, Runnable onComplete) {
        if (!AdUtils.isActivityValid(activity)) {
            runSafe(onComplete);
            return;
        }

        if (!shouldShowByGate(activity, isBack)) {
            AdUtils.logD("FullScreen gate skip isBack=" + isBack
                    + " forwardSkipsLeft=" + forwardSkipsLeft
                    + " backSkipsLeft=" + backSkipsLeft
                    + " intercnt=" + SessionManager.getInt(activity, SessionManager.KEY_INTER_CNT, 1)
                    + " bcnt=" + SessionManager.getInt(activity, SessionManager.KEY_B_CNT, 1));
            if (QurekaAdManager.tryShowExtraAd(activity, isBack, onComplete)) {
                return;
            }
            runSafe(onComplete);
            return;
        }

        if (!AdUtils.isNetworkAvailable(activity)) {
            // Keep skipsLeft=0 so next click retries show
            runSafe(onComplete);
            return;
        }

        // Start load IMMEDIATELY (no pre-delay) — waiting before request kills show-rate.
        // Optional loading dialog while waterfall runs; dismissed when host onComplete fires.
        boolean showDialog = SessionManager.getBoolean(activity, SessionManager.KEY_SHOW_AD_DIALOG, false);
        final FullScreenLoadingDialog dialog = showDialog
                ? FullScreenLoadingDialog.showSafe(
                activity, activity.getString(com.smartads.sdk.R.string.sa_ad_loading))
                : null;
        dispatchFullScreenPriorityList(activity, isBack, () -> {
            FullScreenLoadingDialog.dismissSafe(dialog, activity);
            runSafe(onComplete);
        });
    }

    /**
     * {@code intercnt}/{@code bcnt} = cycle length N:
     * show → skip (N-1) → show → skip (N-1)…
     * Example N=2: ad, skip, ad, skip. N=1: every click. N=5: ad then 4 skips.
     * Fail/miss keeps skipsLeft=0 so next click retries (no full cycle burn).
     */
    private static boolean shouldShowByGate(Context context, boolean isBack) {
        boolean timeMode = SessionManager.getBoolean(context, SessionManager.KEY_FULLSCREEN_ON_TIME, false);
        if (timeMode) {
            // PHP fullscreentime is seconds (e.g. 30 = 30s cooldown between fullscreen ads)
            long cooldownSec = SessionManager.getLong(context, SessionManager.KEY_FULLSCREEN_TIME, 0L);
            if (cooldownSec <= 0L) {
                return true;
            }
            long cooldownMs = cooldownSec * 1000L;
            long now = SystemClock.elapsedRealtime();
            return (now - lastFullScreenAdTimeMs) >= cooldownMs;
        }
        int interval = isBack
                ? SessionManager.getInt(context, SessionManager.KEY_B_CNT, 1)
                : SessionManager.getInt(context, SessionManager.KEY_INTER_CNT, 1);
        if (interval <= 0) {
            interval = 1;
        }
        if (isBack) {
            if (backSkipsLeft > 0) {
                backSkipsLeft--;
                AdUtils.logD("FullScreen bcnt SKIP left=" + backSkipsLeft + " N=" + interval);
                return false;
            }
            AdUtils.logD("FullScreen bcnt SHOW slot N=" + interval);
            return true;
        }
        if (forwardSkipsLeft > 0) {
            forwardSkipsLeft--;
            AdUtils.logD("FullScreen intercnt SKIP left=" + forwardSkipsLeft + " N=" + interval);
            return false;
        }
        AdUtils.logD("FullScreen intercnt SHOW slot N=" + interval);
        return true;
    }

    private static void markGateShown(Context context, boolean isBack) {
        int interval = isBack
                ? SessionManager.getInt(context, SessionManager.KEY_B_CNT, 1)
                : SessionManager.getInt(context, SessionManager.KEY_INTER_CNT, 1);
        if (interval <= 0) {
            interval = 1;
        }
        int skips = Math.max(0, interval - 1);
        if (isBack) {
            backSkipsLeft = skips;
        } else {
            forwardSkipsLeft = skips;
        }
        lastFullScreenAdTimeMs = SystemClock.elapsedRealtime();
        AdUtils.logD("FullScreen gate after show isBack=" + isBack
                + " nextSkips=" + skips + " N=" + interval);
    }

    /**
     * Splash ad — same close contract as {@link #ShowFullScreenAd}:
     * IntentAhead / host next screen runs ONLY from onComplete after user closes the ad
     * (or after load truly fails with nothing shown). Never while ad is on screen.
     */
    public static void ShowSplashAdSpecial(Activity activity, Runnable onComplete) {
        if (!AdUtils.isActivityValid(activity)) {
            runSafe(onComplete);
            return;
        }

        boolean adsOnSplash = SessionManager.getBoolean(activity, SessionManager.KEY_ADS_ON_SPLASH, true);
        if (!adsOnSplash) {
            AdUtils.logD("SplashAd skip: adsonsplash=false");
            runSafe(onComplete);
            return;
        }
        if (!AdUtils.isNetworkAvailable(activity)) {
            AdUtils.logD("SplashAd skip: no network");
            runSafe(onComplete);
            return;
        }

        boolean splash1Time = SessionManager.getBoolean(activity, SessionManager.KEY_SPLASH_1_TIME, false);
        boolean m1TimeShown = SessionManager.getBoolean(activity, SessionManager.KEY_M1_TIME, false);
        if (splash1Time && m1TimeShown) {
            AdUtils.logD("SplashAd skip: splash1time already shown (m1time=true)");
            runSafe(onComplete);
            return;
        }
        if (splash1Time) {
            SessionManager.putBoolean(activity, SessionManager.KEY_M1_TIME, true);
        }

        final AtomicBoolean completed = new AtomicBoolean(false);
        final AtomicBoolean adShowing = new AtomicBoolean(false);
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        // Do NOT show FullScreenLoadingDialog here — it paints a dark overlay and hides
        // the host's custom splash XML. Keep splash UI visible until the ad appears.

        // Load timeout ONLY if ad never appeared (must NOT fire while ad is on screen)
        final Runnable timeoutGuard = () -> {
            if (adShowing.get() || completed.get()) {
                return;
            }
            AdUtils.logD("SplashAd load timeout (no ad shown) → IntentAhead");
            if (!completed.compareAndSet(false, true)) {
                return;
            }
            lastFullScreenAdTimeMs = SystemClock.elapsedRealtime();
            runSafe(onComplete);
        };

        // Next screen — ONLY after user closes ad, or load failed with nothing shown
        final Runnable goNextAfterClose = () -> {
            if (!completed.compareAndSet(false, true)) {
                return;
            }
            mainHandler.removeCallbacks(timeoutGuard);
            lastFullScreenAdTimeMs = SystemClock.elapsedRealtime();
            AdUtils.logD("SplashAd closed/failed → IntentAhead");
            runSafe(onComplete);
        };

        final Runnable onAdShownUi = () -> {
            adShowing.set(true);
            // Cancel load-timeout — wait for dismiss callback (same as ShowFullScreenAd)
            mainHandler.removeCallbacks(timeoutGuard);
            AdUtils.logD("SplashAd shown — waiting for user close before IntentAhead");
        };

        mainHandler.postDelayed(timeoutGuard, 15000L);

        boolean interOnSplash = SessionManager.getBoolean(activity, SessionManager.KEY_INTER_ON_SPLASH, true);
        AdUtils.logD("SplashAd start interonsplash=" + interOnSplash);

        try {
            com.google.android.gms.ads.MobileAds.initialize(activity.getApplicationContext(), unused ->
                    mainHandler.post(() -> loadSplashFullscreenAd(
                            activity, interOnSplash, onAdShownUi, goNextAfterClose)));
        } catch (Throwable t) {
            AdUtils.logE("SplashAd MobileAds.initialize failed — trying load anyway", t);
            loadSplashFullscreenAd(activity, interOnSplash, onAdShownUi, goNextAfterClose);
        }
    }

    private static void loadSplashFullscreenAd(
            Activity activity,
            boolean interOnSplash,
            Runnable onAdShown,
            Runnable onAdClosedOrFailed
    ) {
        if (!AdUtils.isActivityValid(activity)) {
            onAdClosedOrFailed.run();
            return;
        }
        if (interOnSplash) {
            AdUtils.logD("SplashAd primary=inter (preload→live), fallback=appopen");
            showInterPreloadOrLive(activity, onAdShown, () -> onAdClosedOrFailed.run(),
                    () -> showAppOpenPreloadOrLive(activity, onAdShown, onAdClosedOrFailed, onAdClosedOrFailed));
        } else {
            AdUtils.logD("SplashAd primary=appopen (preload→live), fallback=inter");
            showAppOpenPreloadOrLive(activity, onAdShown, () -> onAdClosedOrFailed.run(),
                    () -> showInterPreloadOrLive(activity, onAdShown, onAdClosedOrFailed, onAdClosedOrFailed));
        }
    }

    private static void showInterPreloadOrLive(
            Activity activity,
            Runnable onAdShown,
            Runnable onClosed,
            Runnable onFailed
    ) {
        Runnable live = () -> {
            AdUtils.logD("Inter live load");
            ParallelPriorityInterstitialManager.preloadIfConfigured(activity);
            InterstitialAdManager.loadAndShow(activity, new InterstitialAdManager.Callback() {
                @Override
                public void onAdShown() {
                    if (onAdShown != null) {
                        onAdShown.run();
                    }
                }

                @Override
                public void onComplete(boolean adShown) {
                    if (adShown) {
                        onClosed.run();
                    } else {
                        onFailed.run();
                    }
                }
            });
        };
        // Preload show-fail → still try live for this format (don't jump to inter yet)
        if (ParallelPriorityInterstitialManager.getInstance(activity)
                .showReadyAd(activity, onAdShown, onClosed, live)) {
            AdUtils.logD("Showing PRELOADED interstitial");
            return;
        }
        live.run();
    }

    private static void showAppOpenPreloadOrLive(
            Activity activity,
            Runnable onAdShown,
            Runnable onClosed,
            Runnable onFailed
    ) {
        Runnable live = () -> {
            AdUtils.logD("AppOpen live load");
            ParallelPriorityAppOpenManager.preloadIfConfigured(activity);
            AppOpenAdFormatManager.loadAndShow(activity, new AppOpenAdFormatManager.Callback() {
                @Override
                public void onAdShown() {
                    if (onAdShown != null) {
                        onAdShown.run();
                    }
                }

                @Override
                public void onComplete(boolean adShown) {
                    if (adShown) {
                        onClosed.run();
                    } else {
                        onFailed.run();
                    }
                }
            });
        };
        if (ParallelPriorityAppOpenManager.getInstance(activity)
                .showReadyAd(activity, onAdShown, onClosed, live)) {
            AdUtils.logD("Showing PRELOADED appopen");
            return;
        }
        live.run();
    }

    /**
     * Round-robin primary pick + soft cross-format fallback for max show-rate.
     * Click N starts at priorities[N % size]; if that format fails, walk the rest of the
     * list (wrap) until one shows or every format in the list has failed.
     */
    private static void dispatchFullScreenPriorityList(
            Activity activity,
            boolean isBack,
            Runnable onComplete
    ) {
        if (!AdUtils.isActivityValid(activity)) {
            runSafe(onComplete);
            return;
        }
        Runnable onShown = () -> {
            markGateShown(activity, isBack);
            runSafe(onComplete);
        };
        Runnable onMiss = () -> {
            // Keep skipsLeft=0 so next click retries show immediately
            AdUtils.logD("FullScreen miss — retry next click isBack=" + isBack
                    + " forwardSkipsLeft=" + forwardSkipsLeft
                    + " backSkipsLeft=" + backSkipsLeft);
            runSafe(onComplete);
        };

        List<Integer> priorities = SessionManager.getIntList(
                activity, SessionManager.KEY_NEW_FULL_SCREEN_AD_PRIORITY);
        if (priorities.isEmpty()) {
            showInterPreloadOrLive(activity, null, onShown, onMiss);
            return;
        }

        int startIndex = rotationCursor % priorities.size();
        rotationCursor = (rotationCursor + 1) % priorities.size();
        AdUtils.logD("FullScreen rotate+fallback startIndex=" + startIndex
                + " primary=" + priorities.get(startIndex) + " list=" + priorities);

        tryFullScreenFromOffset(activity, priorities, startIndex, 0, onShown, onMiss);
    }

    /**
     * Walk {@code priorities} from {@code startIndex}, trying each format once per click.
     */
    private static void tryFullScreenFromOffset(
            Activity activity,
            List<Integer> priorities,
            int startIndex,
            int offset,
            Runnable onShown,
            Runnable onMiss
    ) {
        if (!AdUtils.isActivityValid(activity)) {
            runSafe(onMiss);
            return;
        }
        if (offset >= priorities.size()) {
            AdUtils.logD("FullScreen all formats failed → done");
            runSafe(onMiss);
            return;
        }
        int index = (startIndex + offset) % priorities.size();
        int code = priorities.get(index);
        AdUtils.logD("FullScreen try offset=" + offset + " index=" + index + " code=" + code);
        executePriorityCode(
                activity,
                code,
                onShown,
                () -> tryFullScreenFromOffset(
                        activity, priorities, startIndex, offset + 1, onShown, onMiss)
        );
    }

    /**
     * 1 Interstitial, 2 AppOpen, 3 Full native, 4 Qureka CT, 5 Rewarded.
     */
    private static void executePriorityCode(
            Activity activity,
            int code,
            Runnable onSuccessDone,
            Runnable onFallback
    ) {
        switch (code) {
            case 1:
                showInterPreloadOrLive(activity, null, onSuccessDone, onFallback);
                break;
            case 2:
                showAppOpenPreloadOrLive(activity, null, onSuccessDone, onFallback);
                break;
            case 3:
                FullNativeScreen.launchPreloadOrLive(activity, onSuccessDone, onFallback);
                break;
            case 4: {
                String url = QurekaAdManager.getNextQurekaUrl(activity);
                if (TextUtils.isEmpty(url)) {
                    AdUtils.logD("Qureka SKIP: set qurekalinks[] or affilateadlink in API JSON");
                    onFallback.run();
                    break;
                }
                AdUtils.logD("Qureka CustomTab url=" + url);
                if (!QurekaAdManager.openUrlInCustomTab(activity, url, onSuccessDone)) {
                    if (!QurekaAdManager.openInDefaultBrowser(activity, url, onSuccessDone)) {
                        AdUtils.logD("Qureka open failed");
                        onFallback.run();
                    }
                }
                break;
            }
            case 5:
                RewardedAdManager.loadAndShow(activity, (shown, rewardEarned) -> {
                    if (shown) {
                        onSuccessDone.run();
                    } else {
                        onFallback.run();
                    }
                });
                break;
            default:
                AdUtils.logD("FullScreen unknown code=" + code);
                onFallback.run();
                break;
        }
    }

    private static void runSafe(Runnable r) {
        if (r != null) {
            r.run();
        }
    }
}
