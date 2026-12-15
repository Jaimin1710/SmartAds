package AdsClass;

import android.app.Activity;
import android.content.Context;

import androidx.annotation.NonNull;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.appopen.AppOpenAd;

import java.util.ArrayList;
import java.util.List;

import Helpers.AdUtils;
import Helpers.SessionManager;
import Models.AdUnitEcpmItem;
import Models.PreloadedAdWrapper;

/**
 * Preloads AppOpen units for fullscreen code {@code 2}.
 * Units: only PHP {@code preLoadAppOpenAdUnits} (empty → no preload).
 */
public final class ParallelPriorityAppOpenManager extends ParallelAdLoaderBase<AppOpenAd> {

    private static volatile ParallelPriorityAppOpenManager instance;

    private ParallelPriorityAppOpenManager(Context context) {
        super(context);
    }

    public static ParallelPriorityAppOpenManager getInstance(Context context) {
        if (instance == null) {
            synchronized (ParallelPriorityAppOpenManager.class) {
                if (instance == null) {
                    instance = new ParallelPriorityAppOpenManager(context);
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
        // Only if code 2 is in rotate list — OR splash uses app-open
        boolean needFullscreen = priorities.contains(2);
        boolean needSplash = SessionManager.getBoolean(app, SessionManager.KEY_ADS_ON_SPLASH, true)
                && !SessionManager.getBoolean(app, SessionManager.KEY_INTER_ON_SPLASH, true);
        if (!needFullscreen && !needSplash) {
            AdUtils.logD("AppOpen preload skip: 2 not in newFullScreenAdPriority + splash not appopen");
            return;
        }
        if (resolveUnits(app).isEmpty()) {
            AdUtils.logD("AppOpen preload skip: no units");
            return;
        }
        ParallelPriorityAppOpenManager mgr = getInstance(app);
        if (mgr.isPoolFull()) {
            AdUtils.logD("AppOpen preload skip: already loaded");
            return;
        }
        AdUtils.logD("AppOpen preload start");
        mgr.fillQueue();
    }

    /** Only {@code preLoadAppOpenAdUnits} from PHP — no stitch from single appopen keys. */
    static List<AdUnitEcpmItem> resolveUnits(Context context) {
        List<AdUnitEcpmItem> fromList = SessionManager.getEcpmItems(
                context, SessionManager.KEY_PRELOAD_APPOPEN_AD_UNITS);
        if (fromList == null || fromList.isEmpty()) {
            return new ArrayList<>();
        }
        return fromList;
    }

    @Override
    protected List<AdUnitEcpmItem> getConfiguredAdUnits() {
        return resolveUnits(appContext);
    }

    @Override
    protected void loadSingleAd(AdUnitEcpmItem item, LoadCallback<AppOpenAd> callback) {
        AppOpenAd.load(appContext, item.getAdUnitId(), new AdRequest.Builder().build(),
                new AppOpenAd.AppOpenAdLoadCallback() {
                    @Override
                    public void onAdLoaded(@NonNull AppOpenAd appOpenAd) {
                        AdAnalytics.attachAdxPaidListener(appContext, appOpenAd, item.getAdUnitId());
                        callback.onLoaded(appOpenAd);
                    }

                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                        callback.onFailed(loadAdError.getMessage());
                    }
                });
    }

    public boolean showReadyAd(
            Activity activity,
            Runnable onShown,
            Runnable onClosed,
            Runnable onFailedShow
    ) {
        if (!AdUtils.isActivityValid(activity) || !hasReadyAd()) {
            return false;
        }
        PreloadedAdWrapper<AppOpenAd> wrapper = pollBestAd();
        if (wrapper == null || wrapper.getAd() == null) {
            return false;
        }
        AppOpenAd ad = wrapper.getAd();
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
