package AdsClass;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.AdUtils;
import Helpers.FullScreenLoadingDialog;
import Helpers.SessionManager;

/**
 * Central Ads Facade orchestrating Splash ads, Forward full-screen ads (ShowFullScreenAd),
 * Back-navigation full-screen ads (ShowBCBAd), cooldown/click throttling, loading dialogs,
 * and full-screen priority dispatch codes 1-12.
 */
public final class AdsHandler {

    private static int forwardClickCount = 0;
    private static int backClickCount = 0;
    private static long lastFullScreenAdTimeMs = 0L;
    private static int rotationCursor = 0;
    private static final Map<Integer, Integer> CODE_CADENCE_COUNTERS = new HashMap<>();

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
            if (QurekaAdManager.tryShowExtraAd(activity, isBack, onComplete)) {
                return;
            }
            runSafe(onComplete);
            return;
        }

        if (!AdUtils.isNetworkAvailable(activity)) {
            runSafe(onComplete);
            return;
        }

        boolean showDialog = SessionManager.getBoolean(activity, SessionManager.KEY_SHOW_AD_DIALOG, false);
        long delayMs = Math.max(0L, SessionManager.getLong(activity, SessionManager.KEY_TIME_SHOW_AD, 500L));

        if (showDialog && delayMs > 0L) {
            FullScreenLoadingDialog dialog = FullScreenLoadingDialog.showSafe(
                    activity, activity.getString(com.smartads.sdk.R.string.sa_ad_loading));
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                FullScreenLoadingDialog.dismissSafe(dialog, activity);
                dispatchFullScreenPriorityList(activity, onComplete);
            }, delayMs);
        } else {
            dispatchFullScreenPriorityList(activity, onComplete);
        }
    }

    private static boolean shouldShowByGate(Context context, boolean isBack) {
        boolean timeMode = SessionManager.getBoolean(context, SessionManager.KEY_FULLSCREEN_ON_TIME, false);
        if (timeMode) {
            long cooldownMs = SessionManager.getLong(context, SessionManager.KEY_FULLSCREEN_TIME, 0L);
            if (cooldownMs <= 0L) {
                return true;
            }
            long now = SystemClock.elapsedRealtime();
            return (now - lastFullScreenAdTimeMs) >= cooldownMs;
        } else {
            int interval = isBack
                    ? SessionManager.getInt(context, SessionManager.KEY_B_CNT, 1)
                    : SessionManager.getInt(context, SessionManager.KEY_INTER_CNT, 1);
            if (interval <= 0) {
                return false;
            }
            int count = isBack ? (++backClickCount) : (++forwardClickCount);
            return (count % interval) == 0;
        }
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
        final FullScreenLoadingDialog dialog = FullScreenLoadingDialog.showSafe(activity, "Ad Loading...");

        // Load timeout ONLY if ad never appeared (must NOT fire while ad is on screen)
        final Runnable timeoutGuard = () -> {
            if (adShowing.get() || completed.get()) {
                return;
            }
            AdUtils.logD("SplashAd load timeout (no ad shown) → IntentAhead");
            if (!completed.compareAndSet(false, true)) {
                return;
            }
            FullScreenLoadingDialog.dismissSafe(dialog, activity);
            lastFullScreenAdTimeMs = SystemClock.elapsedRealtime();
            runSafe(onComplete);
        };

        // Next screen — ONLY after user closes ad, or load failed with nothing shown
        final Runnable goNextAfterClose = () -> {
            if (!completed.compareAndSet(false, true)) {
                return;
            }
            mainHandler.removeCallbacks(timeoutGuard);
            FullScreenLoadingDialog.dismissSafe(dialog, activity);
            lastFullScreenAdTimeMs = SystemClock.elapsedRealtime();
            AdUtils.logD("SplashAd closed/failed → IntentAhead");
            runSafe(onComplete);
        };

        final Runnable onAdShownUi = () -> {
            adShowing.set(true);
            // Cancel load-timeout — wait for dismiss callback (same as ShowFullScreenAd)
            mainHandler.removeCallbacks(timeoutGuard);
            FullScreenLoadingDialog.dismissSafe(dialog, activity);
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
            ParallelPriorityInterstitialManager ppm =
                    ParallelPriorityInterstitialManager.getInstance(activity);
            if (ppm.hasReadyPreloadAd()
                    && ppm.showPreloadAd(activity, onAdShown, onAdClosedOrFailed)) {
                AdUtils.logD("SplashAd showing preload interstitial");
                return;
            }
            if (ppm.hasReadyFloorAd()
                    && ppm.showFloorAd(activity, onAdShown, onAdClosedOrFailed)) {
                AdUtils.logD("SplashAd showing floor interstitial");
                return;
            }
            AdUtils.logD("SplashAd live interstitial loadAndShow");
            InterstitialAdManager.loadAndShow(activity, new InterstitialAdManager.Callback() {
                @Override
                public void onAdShown() {
                    onAdShown.run();
                }

                @Override
                public void onComplete(boolean adShown) {
                    // true = user closed; false = never shown / all failed
                    onAdClosedOrFailed.run();
                }
            });
        } else {
            ParallelPriorityAppOpenManager aom =
                    ParallelPriorityAppOpenManager.getInstance(activity);
            if (aom.hasReadyAd()
                    && aom.showReadyAd(activity, onAdShown, onAdClosedOrFailed)) {
                AdUtils.logD("SplashAd showing preload app-open");
                return;
            }
            AdUtils.logD("SplashAd live app-open loadAndShow");
            AppOpenAdFormatManager.loadAndShow(activity, new AppOpenAdFormatManager.Callback() {
                @Override
                public void onAdShown() {
                    onAdShown.run();
                }

                @Override
                public void onComplete(boolean adShown) {
                    onAdClosedOrFailed.run();
                }
            });
        }
    }

    private static void dispatchFullScreenPriorityList(Activity activity, Runnable onComplete) {
        if (!AdUtils.isActivityValid(activity)) {
            runSafe(onComplete);
            return;
        }
        List<Integer> priorities = SessionManager.getIntList(
                activity, SessionManager.KEY_NEW_FULL_SCREEN_AD_PRIORITY);
        if (priorities.isEmpty()) {
            // Fallback to live interstitial when priority array is absent
            InterstitialAdManager.loadAndShow(activity, shown -> {
                if (shown) {
                    lastFullScreenAdTimeMs = SystemClock.elapsedRealtime();
                }
                runSafe(onComplete);
            });
            return;
        }

        List<Integer> clickers = SessionManager.getIntList(
                activity, SessionManager.KEY_NEW_FULL_SCREEN_AD_CLICKER);

        int startIndex = rotationCursor % priorities.size();
        rotationCursor = (rotationCursor + 1) % priorities.size();

        tryPriorityAtOffset(activity, priorities, clickers, startIndex, 0, onComplete);
    }

    private static void tryPriorityAtOffset(
            Activity activity,
            List<Integer> priorities,
            List<Integer> clickers,
            int startIndex,
            int offset,
            Runnable onComplete
    ) {
        if (!AdUtils.isActivityValid(activity) || offset >= priorities.size()) {
            runSafe(onComplete);
            return;
        }
        int idx = (startIndex + offset) % priorities.size();
        int code = priorities.get(idx);

        if (!passesClickerCadence(code, clickers)) {
            tryPriorityAtOffset(activity, priorities, clickers, startIndex, offset + 1, onComplete);
            return;
        }

        Runnable nextFallback = () ->
                tryPriorityAtOffset(activity, priorities, clickers, startIndex, offset + 1, onComplete);
        Runnable successDone = () -> {
            lastFullScreenAdTimeMs = SystemClock.elapsedRealtime();
            runSafe(onComplete);
        };

        executePriorityCode(activity, code, successDone, nextFallback);
    }

    private static boolean passesClickerCadence(int code, List<Integer> clickers) {
        if (clickers == null || clickers.isEmpty()) {
            return true;
        }
        int cadenceIndex = -1;
        if (code == 5 && clickers.size() > 3) {
            cadenceIndex = 3;
        } else if (code == 7 && clickers.size() > 5) {
            cadenceIndex = 5;
        }
        if (cadenceIndex < 0) {
            return true;
        }
        int cadence = clickers.get(cadenceIndex);
        if (cadence <= 0) {
            return false;
        }
        int count = CODE_CADENCE_COUNTERS.getOrDefault(code, 0) + 1;
        CODE_CADENCE_COUNTERS.put(code, count);
        return (count % cadence) == 0;
    }

    private static void executePriorityCode(
            Activity activity,
            int code,
            Runnable onSuccessDone,
            Runnable onFallback
    ) {
        switch (code) {
            case 1: {
                if (!ParallelPriorityInterstitialManager.getInstance(activity).showPreloadAd(activity, onSuccessDone)) {
                    InterstitialAdManager.loadAndShow(activity, shown -> {
                        if (shown) {
                            onSuccessDone.run();
                        } else {
                            onFallback.run();
                        }
                    });
                }
                break;
            }
            case 2: {
                if (!FullNativeScreen.launch(activity, onSuccessDone)) {
                    onFallback.run();
                }
                break;
            }
            case 3: {
                if (!ParallelPriorityAppOpenManager.getInstance(activity).showReadyAd(activity, onSuccessDone)) {
                    AppOpenAdFormatManager.loadAndShow(activity, shown -> {
                        if (shown) {
                            onSuccessDone.run();
                        } else {
                            onFallback.run();
                        }
                    });
                }
                break;
            }
            case 4: {
                if (!QurekaAdManager.openQurekaCustomTab(activity, onSuccessDone)) {
                    onFallback.run();
                }
                break;
            }
            case 5: {
                String url = QurekaAdManager.getNextQurekaUrl(activity);
                if (!QurekaAdManager.openQurekaWebView(activity, url, onSuccessDone)) {
                    onFallback.run();
                }
                break;
            }
            case 6: {
                InterstitialAdManager.loadAndShowFacebookTradPlus(activity, shown -> {
                    if (shown) {
                        onSuccessDone.run();
                    } else {
                        onFallback.run();
                    }
                });
                break;
            }
            case 7: {
                if (!ParallelPriorityInterstitialManager.getInstance(activity).showFloorAd(activity, onSuccessDone)) {
                    onFallback.run();
                }
                break;
            }
            case 8: {
                String customUrl = SessionManager.getString(activity, SessionManager.KEY_AFFILIATE_AD_LINK, "");
                if (TextUtils.isEmpty(customUrl)) {
                    customUrl = QurekaAdManager.getNextQurekaUrl(activity);
                }
                if (!QurekaAdManager.openCustomLink(activity, customUrl, onSuccessDone)) {
                    onFallback.run();
                }
                break;
            }
            case 9: {
                if (!ParallelPriorityAppOpenManager.getInstance(activity).showReadyAd(activity, onSuccessDone)) {
                    onFallback.run();
                }
                break;
            }
            case 10: {
                InterstitialAdManager.loadAndShow(activity, shown -> {
                    if (shown) {
                        onSuccessDone.run();
                    } else {
                        onFallback.run();
                    }
                });
                break;
            }
            case 11: {
                AppOpenAdFormatManager.loadAndShow(activity, shown -> {
                    if (shown) {
                        onSuccessDone.run();
                    } else {
                        onFallback.run();
                    }
                });
                break;
            }
            case 12: {
                RewardedAdManager.loadAndShow(activity, (shown, rewardEarned) -> {
                    if (shown) {
                        onSuccessDone.run();
                    } else {
                        onFallback.run();
                    }
                });
                break;
            }
            default:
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
