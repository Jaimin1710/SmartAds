package AdsClass;

import android.content.Context;

import androidx.annotation.NonNull;

import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdLoader;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.nativead.NativeAd;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.SessionManager;
import Models.AdUnitEcpmItem;
import Models.PreloadedAdWrapper;

/**
 * Parallel highest-eCPM-first NativeAd preloader for "preloadnativeads"
 * used by Big Native placements.
 */
public final class ParallelPriorityPreloadNativeManager extends ParallelAdLoaderBase<NativeAd> {

    private static volatile ParallelPriorityPreloadNativeManager instance;

    private ParallelPriorityPreloadNativeManager(Context context) {
        super(context);
    }

    public static ParallelPriorityPreloadNativeManager getInstance(Context context) {
        if (instance == null) {
            synchronized (ParallelPriorityPreloadNativeManager.class) {
                if (instance == null) {
                    instance = new ParallelPriorityPreloadNativeManager(context);
                }
            }
        }
        return instance;
    }

    @Override
    protected List<AdUnitEcpmItem> getConfiguredAdUnits() {
        return SessionManager.getEcpmItems(appContext, SessionManager.KEY_PRELOAD_NATIVE_ADS);
    }

    @Override
    protected void loadSingleAd(AdUnitEcpmItem item, LoadCallback<NativeAd> callback) {
        ParallelPriorityNativeManager.loadSingleNativeAd(appContext, item, callback);
    }

    @Override
    protected void onAdDiscarded(NativeAd ad) {
        if (ad != null) {
            ad.destroy();
        }
    }

    public NativeAd consumeReadyPreloadNativeAd() {
        PreloadedAdWrapper<NativeAd> wrapper = pollBestAd();
        return wrapper != null ? wrapper.getAd() : null;
    }
}
