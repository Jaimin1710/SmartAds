package AdsClass;

import android.content.Context;

import androidx.annotation.NonNull;

import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdLoader;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.nativead.NativeAd;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.AdUtils;
import Helpers.SessionManager;
import Models.AdUnitEcpmItem;
import Models.PreloadedAdWrapper;

/**
 * Preloads full-screen native units (code {@code 3}).
 * Prefers {@code fullnativeads}; else falls back to {@code admobnative}/{@code adxnative}.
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

    /**
     * Keep pool warm when rotate list includes 3.
     */
    public static void preloadIfConfigured(Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        List<Integer> priorities = SessionManager.getIntList(
                appContext, SessionManager.KEY_NEW_FULL_SCREEN_AD_PRIORITY);
        if (!priorities.contains(3)) {
            AdUtils.logD("FullNative preload skip: 3 not in newFullScreenAdPriority");
            return;
        }
        List<AdUnitEcpmItem> units = resolveUnits(appContext);
        if (units.isEmpty()) {
            AdUtils.logD("FullNative preload skip: fullnativeads + admobnative empty");
            return;
        }
        ParallelPriorityNativeManager mgr = getInstance(appContext);
        if (mgr.isPoolFull()) {
            AdUtils.logD("FullNative preload skip: already loaded");
            return;
        }
        AdUtils.logD("FullNative preload start units=" + units.size());
        mgr.fillQueue();
    }

    /** Public for FullNativeScreen live-load path. */
    public static List<AdUnitEcpmItem> resolveUnits(Context context) {
        List<AdUnitEcpmItem> fromList = SessionManager.getEcpmItems(
                context, SessionManager.KEY_FULL_NATIVE_ADS);
        if (fromList != null && !fromList.isEmpty()) {
            return fromList;
        }
        List<AdUnitEcpmItem> fallback = new ArrayList<>();
        addUnit(fallback, SessionManager.getString(context, SessionManager.KEY_ADMOB_NATIVE, ""), 3.0, 0);
        addUnit(fallback, SessionManager.getString(context, SessionManager.KEY_ADX_NATIVE, ""), 2.0, 1);
        addUnit(fallback, SessionManager.getString(
                context, SessionManager.KEY_ADMOB_BIG_NATIVE_LANGUAGE, ""), 1.0, 2);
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
        // Refill immediately after consume so next fullscreen click stays instant
        preloadIfConfigured(appContext);
        return wrapper != null ? wrapper.getAd() : null;
    }
}
