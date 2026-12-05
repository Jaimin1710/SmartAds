package AdsClass;

import android.app.Activity;
import android.content.Context;

import androidx.annotation.NonNull;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;
import com.tradplus.ads.base.bean.TPAdError;
import com.tradplus.ads.base.bean.TPAdInfo;
import com.tradplus.ads.open.reward.RewardAdListener;
import com.tradplus.ads.open.reward.TPReward;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Live Rewarded Ad manager executing "rewardedPriority" and "rewardedFailPriority"
 * across AdMob (1), AdX (2), and TradPlus Facebook (3).
 */
public final class RewardedAdManager {

    public interface Callback {
        void onComplete(boolean adShown, boolean rewardEarned);
    }

    private RewardedAdManager() {
    }

    public static void loadAndShow(Activity activity, Callback callback) {
        if (!AdUtils.isActivityValid(activity) || !AdUtils.isNetworkAvailable(activity)) {
            if (callback != null) {
                callback.onComplete(false, false);
            }
            return;
        }
        List<Integer> chain = InterstitialAdManager.buildRotatedShowChain(
                activity,
                SessionManager.KEY_REWARDED_PRIORITY,
                SessionManager.KEY_REWARDED_FAIL_PRIORITY,
                new int[]{1, 2, 3}
        );
        tryNextProvider(activity, chain, 0, callback);
    }

    private static void tryNextProvider(
            Activity activity,
            List<Integer> chain,
            int index,
            Callback callback
    ) {
        if (!AdUtils.isActivityValid(activity) || index >= chain.size()) {
            if (callback != null) {
                callback.onComplete(false, false);
            }
            return;
        }
        int code = chain.get(index);
        if (code == 1 || code == 2) {
            String key = (code == 1) ? SessionManager.KEY_ADMOB_REWARD : SessionManager.KEY_ADX_REWARD;
            String unitId = SessionManager.getString(activity, key, "");
            if (!SessionManager.isValidUnitId(unitId)) {
                tryNextProvider(activity, chain, index + 1, callback);
                return;
            }
            // AdMob (1) + AdX (2) both need OnPaidEventListener → Firebase ad_impression
            loadGoogleRewarded(activity, unitId, true,
                    earned -> {
                        if (callback != null) {
                            callback.onComplete(true, earned);
                        }
                    },
                    () -> tryNextProvider(activity, chain, index + 1, callback));
        } else if (code == 3) {
            String unitId = SessionManager.getString(activity, SessionManager.KEY_FB_REWARD, "");
            if (!SessionManager.isValidUnitId(unitId)) {
                tryNextProvider(activity, chain, index + 1, callback);
                return;
            }
            loadTradPlusRewarded(activity, unitId,
                    earned -> {
                        if (callback != null) {
                            callback.onComplete(true, earned);
                        }
                    },
                    () -> tryNextProvider(activity, chain, index + 1, callback));
        } else {
            tryNextProvider(activity, chain, index + 1, callback);
        }
    }

    private interface RewardResult {
        void onClosed(boolean earned);
    }

    private static void loadGoogleRewarded(
            Activity activity,
            String unitId,
            boolean isAdx,
            RewardResult onClosed,
            Runnable onFailed
    ) {
        final Context appContext = activity.getApplicationContext();
        final AtomicBoolean earned = new AtomicBoolean(false);
        RewardedAd.load(appContext, unitId, new AdRequest.Builder().build(), new RewardedAdLoadCallback() {
            @Override
            public void onAdLoaded(@NonNull RewardedAd rewardedAd) {
                if (!AdUtils.isActivityValid(activity)) {
                    onFailed.run();
                    return;
                }
                AdAnalytics.attachAdxPaidListener(appContext, rewardedAd, unitId);
                rewardedAd.setFullScreenContentCallback(new FullScreenContentCallback() {
                    @Override
                    public void onAdShowedFullScreenContent() {
                        AppOpenManager.setAdCurrentlyShowing(true);
                    }

                    @Override
                    public void onAdDismissedFullScreenContent() {
                        AppOpenManager.setAdCurrentlyShowing(false);
                        onClosed.onClosed(earned.get());
                    }

                    @Override
                    public void onAdFailedToShowFullScreenContent(@NonNull AdError adError) {
                        AppOpenManager.setAdCurrentlyShowing(false);
                        onFailed.run();
                    }
                });
                rewardedAd.show(activity, rewardItem -> earned.set(true));
            }

            @Override
            public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                onFailed.run();
            }
        });
    }

    private static void loadTradPlusRewarded(
            Activity activity,
            String unitId,
            RewardResult onClosed,
            Runnable onFailed
    ) {
        final Context appContext = activity.getApplicationContext();
        final AtomicBoolean earned = new AtomicBoolean(false);
        try {
            TPReward tpReward = new TPReward(appContext, unitId);
            tpReward.setAdListener(new RewardAdListener() {
                @Override
                public void onAdLoaded(TPAdInfo tpAdInfo) {
                    if (!AdUtils.isActivityValid(activity) || !tpReward.isReady()) {
                        tpReward.onDestroy();
                        onFailed.run();
                        return;
                    }
                    AppOpenManager.setAdCurrentlyShowing(true);
                    tpReward.showAd(activity, "");
                }

                @Override
                public void onAdClicked(TPAdInfo tpAdInfo) {
                }

                @Override
                public void onAdImpression(TPAdInfo tpAdInfo) {
                    // Firebase/Meta: AdAnalytics GlobalImpressionManager only (no double entry)
                }

                @Override
                public void onAdFailed(TPAdError tpAdError) {
                    tpReward.onDestroy();
                    onFailed.run();
                }

                @Override
                public void onAdClosed(TPAdInfo tpAdInfo) {
                    AppOpenManager.setAdCurrentlyShowing(false);
                    tpReward.onDestroy();
                    onClosed.onClosed(earned.get());
                }

                @Override
                public void onAdReward(TPAdInfo tpAdInfo) {
                    earned.set(true);
                }

                @Override
                public void onAdVideoStart(TPAdInfo tpAdInfo) {
                }

                @Override
                public void onAdVideoEnd(TPAdInfo tpAdInfo) {
                }

                @Override
                public void onAdVideoError(TPAdInfo tpAdInfo, TPAdError tpAdError) {
                    AppOpenManager.setAdCurrentlyShowing(false);
                    tpReward.onDestroy();
                    onFailed.run();
                }
            });
            tpReward.loadAd();
        } catch (Throwable t) {
            AdUtils.logE("TradPlus rewarded error", t);
            onFailed.run();
        }
    }
}
