package AdsClass;

import android.app.Activity;
import android.content.Context;

import androidx.annotation.NonNull;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.tradplus.ads.base.bean.TPAdError;
import com.tradplus.ads.base.bean.TPAdInfo;
import com.tradplus.ads.open.interstitial.InterstitialAdListener;
import com.tradplus.ads.open.interstitial.TPInterstitial;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Live Interstitial manager executing "interstitialPriority" and "interstitialFailPriority"
 * chains across AdMob (1), AdX (2), and TradPlus Facebook (3).
 */
public final class InterstitialAdManager {

    /**
     * Fullscreen interstitial lifecycle — same contract as splash/fullscreen host callbacks:
     * {@link #onAdShown()} when ad is on screen; {@link #onComplete(boolean)} only after
     * user closes (true) or all providers failed before show (false).
     */
    public interface Callback {
        void onComplete(boolean adShown);

        default void onAdShown() {
        }
    }

    /** Per-primary-key round-robin cursor (banner / inter / appopen / reward / uninstall / native). */
    private static final Map<String, Integer> ROTATE_CURSORS = new ConcurrentHashMap<>();

    private InterstitialAdManager() {
    }

    public static void loadAndShow(Activity activity, Callback callback) {
        if (!AdUtils.isActivityValid(activity) || !AdUtils.isNetworkAvailable(activity)) {
            if (callback != null) {
                callback.onComplete(false);
            }
            return;
        }
        List<Integer> chain = buildRotatedShowChain(
                activity,
                SessionManager.KEY_INTERSTITIAL_PRIORITY,
                SessionManager.KEY_INTERSTITIAL_FAIL_PRIORITY,
                new int[]{1, 2, 3}
        );
        tryNextProvider(activity, chain, 0, callback);
    }

    public static void loadAndShowWithCustomChain(Activity activity, List<Integer> chain, Callback callback) {
        if (!AdUtils.isActivityValid(activity) || !AdUtils.isNetworkAvailable(activity)) {
            if (callback != null) {
                callback.onComplete(false);
            }
            return;
        }
        if (chain == null || chain.isEmpty()) {
            loadAndShow(activity, callback);
            return;
        }
        tryNextProvider(activity, chain, 0, callback);
    }

    public static void loadAndShowFacebookTradPlus(Activity activity, Callback callback) {
        if (!AdUtils.isActivityValid(activity) || !AdUtils.isNetworkAvailable(activity)) {
            if (callback != null) {
                callback.onComplete(false);
            }
            return;
        }
        String fbUnit = SessionManager.getString(activity, SessionManager.KEY_FB_INTER, "");
        loadTradPlusInterstitial(activity, fbUnit, callback,
                () -> {
                    if (callback != null) {
                        callback.onComplete(false);
                    }
                });
    }

    private static void tryNextProvider(
            Activity activity,
            List<Integer> chain,
            int index,
            Callback callback
    ) {
        if (!AdUtils.isActivityValid(activity) || index >= chain.size()) {
            if (callback != null) {
                callback.onComplete(false);
            }
            return;
        }
        int code = chain.get(index);
        // interstitialPriority: 1=AdMob, 2=AdX, 3=TradPlus/FB (7 also accepted as TradPlus alias)
        if (code == 1 || code == 2) {
            String key = (code == 1) ? SessionManager.KEY_ADMOB_INTER : SessionManager.KEY_ADX_INTER;
            String unitId = SessionManager.getString(activity, key, "");
            if (!SessionManager.isValidUnitId(unitId)) {
                tryNextProvider(activity, chain, index + 1, callback);
                return;
            }
            // AdMob (1) + AdX (2) both need OnPaidEventListener → Firebase ad_impression
            loadGoogleInterstitial(activity, unitId, true, callback,
                    () -> tryNextProvider(activity, chain, index + 1, callback));
        } else if (code == 3 || code == 6 || code == 7) {
            String fbUnit = SessionManager.getString(activity, SessionManager.KEY_FB_INTER, "");
            if (!SessionManager.isValidUnitId(fbUnit)) {
                tryNextProvider(activity, chain, index + 1, callback);
                return;
            }
            loadTradPlusInterstitial(activity, fbUnit, callback,
                    () -> tryNextProvider(activity, chain, index + 1, callback));
        } else {
            tryNextProvider(activity, chain, index + 1, callback);
        }
    }

    private static void loadGoogleInterstitial(
            Activity activity,
            String unitId,
            boolean attachAdxAnalytics,
            Callback callback,
            Runnable onFailed
    ) {
        final Context appContext = activity.getApplicationContext();
        InterstitialAd.load(appContext, unitId, new AdRequest.Builder().build(), new InterstitialAdLoadCallback() {
            @Override
            public void onAdLoaded(@NonNull InterstitialAd interstitialAd) {
                if (!AdUtils.isActivityValid(activity)) {
                    if (callback != null) {
                        callback.onComplete(false);
                    }
                    return;
                }
                if (attachAdxAnalytics) {
                    AdAnalytics.attachAdxPaidListener(appContext, interstitialAd, unitId);
                }
                interstitialAd.setFullScreenContentCallback(new FullScreenContentCallback() {
                    @Override
                    public void onAdShowedFullScreenContent() {
                        AppOpenManager.setAdCurrentlyShowing(true);
                        if (callback != null) {
                            callback.onAdShown();
                        }
                    }

                    @Override
                    public void onAdDismissedFullScreenContent() {
                        AppOpenManager.setAdCurrentlyShowing(false);
                        if (callback != null) {
                            callback.onComplete(true);
                        }
                    }

                    @Override
                    public void onAdFailedToShowFullScreenContent(@NonNull AdError adError) {
                        AppOpenManager.setAdCurrentlyShowing(false);
                        onFailed.run();
                    }
                });
                interstitialAd.show(activity);
            }

            @Override
            public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                onFailed.run();
            }
        });
    }

    private static void loadTradPlusInterstitial(
            Activity activity,
            String unitId,
            Callback callback,
            Runnable onFailed
    ) {
        if (!SessionManager.isValidUnitId(unitId)) {
            onFailed.run();
            return;
        }
        final Context appContext = activity.getApplicationContext();
        try {
            TPInterstitial tpInterstitial = new TPInterstitial(appContext, unitId);
            tpInterstitial.setAdListener(new InterstitialAdListener() {
                @Override
                public void onAdLoaded(TPAdInfo tpAdInfo) {
                    if (!AdUtils.isActivityValid(activity) || !tpInterstitial.isReady()) {
                        tpInterstitial.onDestroy();
                        onFailed.run();
                        return;
                    }
                    AppOpenManager.setAdCurrentlyShowing(true);
                    if (callback != null) {
                        callback.onAdShown();
                    }
                    tpInterstitial.showAd(activity, "");
                }

                @Override
                public void onAdFailed(TPAdError tpAdError) {
                    tpInterstitial.onDestroy();
                    onFailed.run();
                }

                @Override
                public void onAdImpression(TPAdInfo tpAdInfo) {
                    // Firebase/Meta: AdAnalytics GlobalImpressionManager only (no double entry)
                }

                @Override
                public void onAdClicked(TPAdInfo tpAdInfo) {
                }

                @Override
                public void onAdClosed(TPAdInfo tpAdInfo) {
                    AppOpenManager.setAdCurrentlyShowing(false);
                    tpInterstitial.onDestroy();
                    if (callback != null) {
                        callback.onComplete(true);
                    }
                }

                @Override
                public void onAdVideoError(TPAdInfo tpAdInfo, TPAdError tpAdError) {
                    AppOpenManager.setAdCurrentlyShowing(false);
                    tpInterstitial.onDestroy();
                    onFailed.run();
                }

                @Override
                public void onAdVideoStart(TPAdInfo tpAdInfo) {
                }

                @Override
                public void onAdVideoEnd(TPAdInfo tpAdInfo) {
                }
            });
            tpInterstitial.loadAd();
        } catch (Throwable t) {
            AdUtils.logE("TradPlus interstitial error", t);
            onFailed.run();
        }
    }

    /**
     * Legacy waterfall: primary + fail merged into one list (kept for rare callers).
     * Prefer {@link #buildRotatedShowChain} for show-time rotate.
     */
    static List<Integer> buildPriorityChain(
            Context context,
            String primaryKey,
            String failKey,
            int[] fallbackOrder
    ) {
        List<Integer> combined = new ArrayList<>();
        combined.addAll(SessionManager.getIntList(context, primaryKey));
        for (Integer code : SessionManager.getIntList(context, failKey)) {
            if (!combined.contains(code)) {
                combined.add(code);
            }
        }
        if (combined.isEmpty() && fallbackOrder != null) {
            for (int code : fallbackOrder) {
                combined.add(code);
            }
        }
        return Collections.unmodifiableList(combined);
    }

    /**
     * Round-robin per show (like fullscreen / big native):
     * next code from {@code primaryKey}, then only {@code failKey} waterfall if that turn fails.
     * Example: primary=[1,5] fail=[1] → show1=1(+fail), show2=5(+fail), show3=1…
     */
    static List<Integer> buildRotatedShowChain(
            Context context,
            String primaryKey,
            String failKey,
            int[] fallbackOrder
    ) {
        List<Integer> primary = new ArrayList<>(SessionManager.getIntList(context, primaryKey));
        if (primary.isEmpty() && fallbackOrder != null) {
            for (int code : fallbackOrder) {
                primary.add(code);
            }
        }
        if (primary.isEmpty()) {
            return Collections.emptyList();
        }

        int cursor = ROTATE_CURSORS.getOrDefault(primaryKey, 0);
        int index = Math.floorMod(cursor, primary.size());
        ROTATE_CURSORS.put(primaryKey, (index + 1) % primary.size());
        int turnCode = primary.get(index);

        List<Integer> chain = new ArrayList<>();
        chain.add(turnCode);
        if (failKey != null) {
            for (Integer failCode : SessionManager.getIntList(context, failKey)) {
                if (failCode != null && !chain.contains(failCode)) {
                    chain.add(failCode);
                }
            }
        }
        AdUtils.logD("Rotate key=" + primaryKey + " index=" + index
                + " code=" + turnCode + " chain=" + chain);
        return Collections.unmodifiableList(chain);
    }
}
