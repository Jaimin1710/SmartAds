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

import java.util.ArrayList;
import java.util.List;

import Helpers.AdUtils;
import Helpers.SessionManager;
import Models.AdUnitEcpmItem;
import Models.PreloadedAdWrapper;

/**
 * Preloads interstitial units for fullscreen code {@code 1}.
 * Units: {@code preLoadInterAdUnits} if set, else admob/adx/fb interstitial IDs.
 */
public final class ParallelPriorityInterstitialManager extends ParallelAdLoaderBase<InterstitialAd> {

    private static volatile ParallelPriorityInterstitialManager instance;

    private ParallelPriorityInterstitialManager(Context context) {
        super(context);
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

    public static void preloadIfConfigured(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        List<Integer> priorities = SessionManager.getIntList(
                app, SessionManager.KEY_NEW_FULL_SCREEN_AD_PRIORITY);
        // Only if code 1 is in rotate list — OR splash uses interstitial
        boolean needFullscreen = priorities.contains(1);
        boolean needSplash = SessionManager.getBoolean(app, SessionManager.KEY_ADS_ON_SPLASH, true)
                && SessionManager.getBoolean(app, SessionManager.KEY_INTER_ON_SPLASH, true);
        if (!needFullscreen && !needSplash) {
            AdUtils.logD("Inter preload skip: 1 not in newFullScreenAdPriority + splash not inter");
            return;
        }
        if (resolveUnits(app).isEmpty()) {
            AdUtils.logD("Inter preload skip: no units");
            return;
        }
        ParallelPriorityInterstitialManager mgr = getInstance(app);
        if (mgr.isPoolFull()) {
            AdUtils.logD("Inter preload skip: already loaded");
            return;
        }
        AdUtils.logD("Inter preload start");
        mgr.fillQueue();
    }

    static List<AdUnitEcpmItem> resolveUnits(Context context) {
        List<AdUnitEcpmItem> fromList = SessionManager.getEcpmItems(
                context, SessionManager.KEY_PRELOAD_INTER_AD_UNITS);
        if (fromList != null && !fromList.isEmpty()) {
            return fromList;
        }
        List<AdUnitEcpmItem> fallback = new ArrayList<>();
        addUnit(fallback, SessionManager.getString(context, SessionManager.KEY_ADMOB_INTER, ""), 3.0, 0);
        addUnit(fallback, SessionManager.getString(context, SessionManager.KEY_ADX_INTER, ""), 2.0, 1);
        addUnit(fallback, SessionManager.getString(context, SessionManager.KEY_FB_INTER, ""), 1.0, 2);
        return fallback;
    }

    private static void addUnit(List<AdUnitEcpmItem> out, String id, double ecpm, int order) {
        if (SessionManager.isValidUnitId(id)) {
            out.add(new AdUnitEcpmItem(id.trim(), ecpm, order));
        }
    }

    @Override
    protected List<AdUnitEcpmItem> getConfiguredAdUnits() {
        return resolveUnits(appContext);
    }

    @Override
    protected void loadSingleAd(AdUnitEcpmItem item, LoadCallback<InterstitialAd> callback) {
        InterstitialAd.load(appContext, item.getAdUnitId(), new AdRequest.Builder().build(),
                new InterstitialAdLoadCallback() {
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

    /**
     * @param onClosed user dismissed after successful show
     * @param onFailedShow failed to present — caller should try next format / live load
     */
    public boolean showReadyAd(
            Activity activity,
            Runnable onShown,
            Runnable onClosed,
            Runnable onFailedShow
    ) {
        if (!AdUtils.isActivityValid(activity) || !hasReadyAd()) {
            return false;
        }
        PreloadedAdWrapper<InterstitialAd> wrapper = pollBestAd();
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
                preloadIfConfigured(activity);
                if (onClosed != null) {
                    onClosed.run();
                }
            }

            @Override
            public void onAdFailedToShowFullScreenContent(@NonNull AdError adError) {
                AppOpenManager.setAdCurrentlyShowing(false);
                preloadIfConfigured(activity);
                if (onFailedShow != null) {
                    onFailedShow.run();
                }
            }
        });
        ad.show(activity);
        preloadIfConfigured(activity);
        return true;
    }
}
