package AdsClass;

import android.app.Activity;
import android.content.Context;

import androidx.annotation.NonNull;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.appopen.AppOpenAd;

import java.util.List;

import Helpers.AdUtils;
import Helpers.SessionManager;
import Models.AdUnitEcpmItem;
import Models.PreloadedAdWrapper;

/**
 * Parallel highest-eCPM-first preloader for "preLoadAppOpenAdUnits".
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

    @Override
    protected List<AdUnitEcpmItem> getConfiguredAdUnits() {
        return SessionManager.getEcpmItems(appContext, SessionManager.KEY_PRELOAD_APPOPEN_AD_UNITS);
    }

    @Override
    protected void loadSingleAd(AdUnitEcpmItem item, LoadCallback<AppOpenAd> callback) {
        AdRequest request = new AdRequest.Builder().build();
        AppOpenAd.load(appContext, item.getAdUnitId(), request, new AppOpenAd.AppOpenAdLoadCallback() {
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

    public boolean showReadyAd(Activity activity, Runnable onDone) {
        return showReadyAd(activity, null, onDone);
    }

    public boolean showReadyAd(Activity activity, Runnable onShown, Runnable onDone) {
        if (!AdUtils.isActivityValid(activity)) {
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
}
