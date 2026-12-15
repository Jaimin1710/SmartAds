package AdsClass;

import android.content.Context;

import com.google.android.gms.ads.nativead.NativeAd;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import Helpers.AdUtils;
import Helpers.SessionManager;
import Models.AdUnitEcpmItem;
import Models.PreloadedAdWrapper;

/**
 * Shared Big + Small native preload pool.
 * Units: only PHP {@code preloadnativeads} (empty → no preload; live show uses its own PHP keys).
 */
public final class ParallelPriorityPreloadNativeManager extends ParallelAdLoaderBase<NativeAd> {

    private static volatile ParallelPriorityPreloadNativeManager instance;
    /** Shared cursor for live on-page loads (big + small) across the app. */
    private static final AtomicInteger LIVE_UNIT_CURSOR = new AtomicInteger(0);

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

    /**
     * Warm pool when bigNativePriority includes AdMob(1) and/or AdX(2) and units exist.
     * Not splash-only — call after config parse, app init, uninstall, post-splash.
     */
    public static void preloadIfConfigured(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        boolean allow = SessionManager.getBoolean(app, SessionManager.KEY_NEED_PRELOAD_NTV, true)
                || SessionManager.getBoolean(app, SessionManager.KEY_PRELOAD_BIG_NTV, true);
        if (!allow) {
            AdUtils.logD("Native preload skip: needPreloadntv/preloadBigNtv off");
            return;
        }
        if (!priorityWantsGoogle(app)) {
            AdUtils.logD("Native preload skip: bigNativePriority has no 1/2");
            return;
        }
        List<AdUnitEcpmItem> units = resolveUnits(app);
        if (units.isEmpty()) {
            AdUtils.logD("Native preload skip: preloadnativeads empty");
            return;
        }
        ParallelPriorityPreloadNativeManager mgr = getInstance(app);
        if (mgr.isPoolFull()) {
            AdUtils.logD("Native preload skip: already loaded");
            return;
        }
        AdUtils.logD("Native preload start units=" + units.size());
        mgr.fillQueue();
    }

    /** Only {@code preloadnativeads} from PHP — never invent from admobnative/adxnative. */
    public static List<AdUnitEcpmItem> resolveUnits(Context context) {
        List<AdUnitEcpmItem> fromList = SessionManager.getEcpmItems(
                context, SessionManager.KEY_PRELOAD_NATIVE_ADS);
        if (fromList == null || fromList.isEmpty()) {
            return new ArrayList<>();
        }
        return fromList;
    }

    static boolean priorityWantsGoogle(Context context) {
        List<Integer> priorities = SessionManager.getIntList(
                context, SessionManager.KEY_BIG_NATIVE_PRIORITY);
        if (priorities == null || priorities.isEmpty()) {
            return true;
        }
        return priorities.contains(1) || priorities.contains(2);
    }

    /**
     * Next unit id from shared pool (continues from last index). Empty if none configured.
     */
    public static String takeNextLiveUnitId(Context context) {
        if (context == null) {
            return "";
        }
        List<AdUnitEcpmItem> units = resolveUnits(context.getApplicationContext());
        if (units.isEmpty()) {
            return "";
        }
        int idx = Math.floorMod(LIVE_UNIT_CURSOR.getAndIncrement(), units.size());
        return units.get(idx).getAdUnitId();
    }

    public static boolean hasConfiguredUnits(Context context) {
        return context != null && !resolveUnits(context.getApplicationContext()).isEmpty();
    }

    /** True only when server sent non-empty {@code preloadnativeads} (shared big+small IDs). */
    public static boolean hasPreloadNativeAdsArray(Context context) {
        if (context == null) {
            return false;
        }
        List<AdUnitEcpmItem> fromList = SessionManager.getEcpmItems(
                context.getApplicationContext(), SessionManager.KEY_PRELOAD_NATIVE_ADS);
        return fromList != null && !fromList.isEmpty();
    }

    @Override
    protected List<AdUnitEcpmItem> getConfiguredAdUnits() {
        return resolveUnits(appContext);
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
        preloadIfConfigured(appContext);
        return wrapper != null ? wrapper.getAd() : null;
    }
}
