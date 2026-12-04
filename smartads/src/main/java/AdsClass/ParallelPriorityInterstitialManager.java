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

import java.util.List;

import Helpers.AdUtils;
import Helpers.SessionManager;
import Models.AdUnitEcpmItem;
import Models.PreloadedAdWrapper;

/**
 * Parallel highest-eCPM-first preloader for Interstitial ad unit lists
 * ("floorInterAdUnits" and "preLoadInterAdUnits").
 */
public final class ParallelPriorityInterstitialManager {

    private static volatile ParallelPriorityInterstitialManager instance;

    private final InterstitialPoolLoader floorPool;
    private final InterstitialPoolLoader preloadPool;

    private ParallelPriorityInterstitialManager(Context context) {
        Context appContext = context.getApplicationContext();
        this.floorPool = new InterstitialPoolLoader(appContext, SessionManager.KEY_FLOOR_INTER_AD_UNITS);
        this.preloadPool = new InterstitialPoolLoader(appContext, SessionManager.KEY_PRELOAD_INTER_AD_UNITS);
    }

    public static ParallelPriorityInterstitialManager getInstance(Context context) {
        if (instance == null) {
            synchronized (ParallelPriorityInterstitialManager.class) {
                if (instance == null) {
                    instance = new ParallelPriorityInterstitialManager(context);
                }
            }
        }
        return instance;
    }

    public void fillQueue() {
        floorPool.fillQueue();
        preloadPool.fillQueue();
    }

    public void fillFloorQueue() {
        floorPool.fillQueue();
    }

    public void fillPreloadQueue() {
        preloadPool.fillQueue();
    }

    public boolean hasReadyFloorAd() {
        return floorPool.hasReadyAd();
    }

    public boolean hasReadyPreloadAd() {
        return preloadPool.hasReadyAd();
    }

    public boolean showFloorAd(Activity activity, Runnable onDone) {
        return showFloorAd(activity, null, onDone);
    }

    public boolean showFloorAd(Activity activity, Runnable onShown, Runnable onDone) {
        return showFromPool(floorPool, activity, onShown, onDone);
    }

    public boolean showPreloadAd(Activity activity, Runnable onDone) {
        return showPreloadAd(activity, null, onDone);
    }

    public boolean showPreloadAd(Activity activity, Runnable onShown, Runnable onDone) {
        return showFromPool(preloadPool, activity, onShown, onDone);
    }

    private boolean showFromPool(
            InterstitialPoolLoader pool,
            Activity activity,
            Runnable onShown,
            Runnable onDone
    ) {
        if (!AdUtils.isActivityValid(activity)) {
            return false;
        }
        PreloadedAdWrapper<InterstitialAd> wrapper = pool.pollBestAd();
        if (wrapper == null || wrapper.getAd() == null) {
            return false;
        }
        InterstitialAd ad = wrapper.getAd();
        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override
            public void onAdShowedFullScreenContent() {
                AppOpenManager.setAdCurrentlyShowing(true);
                if (onShown != null) {
                    onShown.run();
                }
            }

            @Override
            public void onAdDismissedFullScreenContent() {
                AppOpenManager.setAdCurrentlyShowing(false);
                if (onDone != null) {
                    onDone.run();
                }
            }

            @Override
            public void onAdFailedToShowFullScreenContent(@NonNull AdError adError) {
                AppOpenManager.setAdCurrentlyShowing(false);
                if (onDone != null) {
                    onDone.run();
                }
            }
        });
        ad.show(activity);
        return true;
    }

    private static final class InterstitialPoolLoader extends ParallelAdLoaderBase<InterstitialAd> {
        private final String unitsPrefKey;

        InterstitialPoolLoader(Context context, String unitsPrefKey) {
            super(context);
            this.unitsPrefKey = unitsPrefKey;
        }

        @Override
        protected List<AdUnitEcpmItem> getConfiguredAdUnits() {
            return SessionManager.getEcpmItems(appContext, unitsPrefKey);
        }

        @Override
        protected void loadSingleAd(AdUnitEcpmItem item, LoadCallback<InterstitialAd> callback) {
            AdRequest request = new AdRequest.Builder().build();
            InterstitialAd.load(appContext, item.getAdUnitId(), request, new InterstitialAdLoadCallback() {
                @Override
                public void onAdLoaded(@NonNull InterstitialAd interstitialAd) {
                    AdAnalytics.attachAdxPaidListener(appContext, interstitialAd, item.getAdUnitId());
                    callback.onLoaded(interstitialAd);
                }

                @Override
                public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                    callback.onFailed(loadAdError.getMessage());
                }
            });
        }
    }
}
