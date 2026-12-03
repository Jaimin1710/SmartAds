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
 * Parallel highest-eCPM-first NativeAd preloader for "fullnativeads",
 * consumed by FullNativeScreen.
 */
public final class ParallelPriorityNativeManager extends ParallelAdLoaderBase<NativeAd> {

    private static volatile ParallelPriorityNativeManager instance;

    private ParallelPriorityNativeManager(Context context) {
        super(context);
    }

    public static ParallelPriorityNativeManager getInstance(Context context) {
        if (instance == null) {
            synchronized (ParallelPriorityNativeManager.class) {
                if (instance == null) {
                    instance = new ParallelPriorityNativeManager(context);
                }
            }
        }
        return instance;
    }

    @Override
    protected List<AdUnitEcpmItem> getConfiguredAdUnits() {
        return SessionManager.getEcpmItems(appContext, SessionManager.KEY_FULL_NATIVE_ADS);
    }

    @Override
    protected void loadSingleAd(AdUnitEcpmItem item, LoadCallback<NativeAd> callback) {
        loadSingleNativeAd(appContext, item, callback);
    }

    static void loadSingleNativeAd(
            Context appContext,
            AdUnitEcpmItem item,
            LoadCallback<NativeAd> callback
    ) {
        final AtomicBoolean settled = new AtomicBoolean(false);
        AdLoader loader = new AdLoader.Builder(appContext, item.getAdUnitId())
                .forNativeAd(nativeAd -> {
                    if (settled.compareAndSet(false, true)) {
                        AdAnalytics.attachAdxPaidListener(appContext, nativeAd, item.getAdUnitId());
                        callback.onLoaded(nativeAd);
                    } else {
                        nativeAd.destroy();
                    }
                })
                .withAdListener(new AdListener() {
                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                        if (settled.compareAndSet(false, true)) {
                            callback.onFailed(loadAdError.getMessage());
                        }
                    }
                })
                .build();
        loader.loadAd(new AdRequest.Builder().build());
    }

    @Override
    protected void onAdDiscarded(NativeAd ad) {
        if (ad != null) {
            ad.destroy();
        }
    }

    public NativeAd consumeReadyNativeAd() {
        PreloadedAdWrapper<NativeAd> wrapper = pollBestAd();
        return wrapper != null ? wrapper.getAd() : null;
    }
}
