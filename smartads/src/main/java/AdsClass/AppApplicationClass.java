package AdsClass;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import com.facebook.FacebookSdk;
import com.facebook.ads.AudienceNetworkAds;
import com.google.android.gms.ads.MobileAds;
import com.google.firebase.FirebaseApp;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.tradplus.ads.open.TradPlusSdk;

import org.json.JSONObject;

import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.AdUtils;
import Helpers.InstallReferrerHelper;
import Helpers.SessionManager;
import Helpers.SoftUpdateHelper;
import Helpers.UninstallShortcutHelper;

/**
 * Base Application class handling synchronous cold-start cache hydration, MobileAds +
 * AudienceNetworkAds initialization, WorkManager background sync scheduling, dynamic Facebook
 * SDK initialization from server JSON, and 350ms deferred post-splash initialization.
 */
public class AppApplicationClass extends Application {

    private static final long DEFERRED_POST_SPLASH_DELAY_MS = 350L;
    private static final AtomicBoolean ADS_SDK_INITIALIZED = new AtomicBoolean(false);
    private static final AtomicBoolean CONFIG_HYDRATED = new AtomicBoolean(false);
    private static final AtomicBoolean CORE_MANAGERS_INITIALIZED = new AtomicBoolean(false);

    @Override
    public void onCreate() {
        super.onCreate();
        hydrateCachedConfigIfNeeded(this, true);
        ensureAdsInitialized(this);
        // Sync dynamic Uninstall shortcut from last saved server flag
        UninstallShortcutHelper.apply(this);
        // Worker parse may set soft_update_pending — prompt on next Activity resume
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity activity) {
                SoftUpdateHelper.checkPendingIfNeeded(activity);
            }

            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(Activity activity) {
            }

            @Override
            public void onActivityPaused(Activity activity) {
            }

            @Override
            public void onActivityStopped(Activity activity) {
            }

            @Override
            public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(Activity activity) {
            }
        });
    }

    /**
     * Synchronously parses "cached_ads_config" from SharedPreferences("mysession") on cold start
     * or returning fast-skip launches.
     */
    public static boolean hydrateCachedConfigIfNeeded(Context context, boolean force) {
        if (context == null) {
            return false;
        }
        if (!force && CONFIG_HYDRATED.get()) {
            return true;
        }
        Context appContext = context.getApplicationContext();
        String cachedJson = SessionManager.getString(appContext, SessionManager.KEY_CACHED_ADS_CONFIG, "");
        if (TextUtils.isEmpty(cachedJson)) {
            return false;
        }
        try {
            JSONObject json = new JSONObject(cachedJson);
            ApiClient.parseAndSaveAdsConfigStatic(appContext, json);
            CONFIG_HYDRATED.set(true);
            return true;
        } catch (Exception e) {
            AdUtils.logE("Failed to hydrate cached_ads_config", e);
            return false;
        }
    }

    /**
     * Initializes MobileAds, AudienceNetworkAds, Facebook SDK (if cached), AppOpenManager,
     * and schedules AdConfigWorker.
     */
    public static void ensureAdsInitialized(Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        if (ADS_SDK_INITIALIZED.compareAndSet(false, true)) {
            try {
                MobileAds.initialize(appContext, initializationStatus ->
                        AdUtils.logD("MobileAds initialized"));
            } catch (Throwable t) {
                AdUtils.logE("MobileAds initialization failed", t);
            }

            try {
                if (!AudienceNetworkAds.isInitialized(appContext)) {
                    AudienceNetworkAds.initialize(appContext);
                }
            } catch (Throwable t) {
                AdUtils.logE("AudienceNetworkAds initialization failed", t);
            }

            initFacebookSdkFromCachedJson(appContext);
            AppOpenManager.getInstance(appContext);
            AdAnalytics.initGlobalTradPlusListener(appContext);
            // KEEP on process start — REPLACE only after a worker run finishes
            AdConfigWorker.scheduleNextSync(appContext, false);
        }
    }

    /**
     * Executed for returning users ("splash_first_time_done" == true) after a 350ms delay
     * so the main screen opens immediately with zero splash UI latency.
     */
    public static void scheduleDeferredPostSplashInit(Context context) {
        if (context == null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            initTradPlusSafe(appContext);
            initCoreManagers(appContext);
            initFacebookSdkFromCachedJson(appContext);
            ParallelPriorityPreloadNativeManager.preloadIfConfigured(appContext);
            FullScreenAdPreloader.preloadAll(appContext);
        }, DEFERRED_POST_SPLASH_DELAY_MS);
    }

    public static void initTradPlusSafe(Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        String tpAppId = SmartAdsConfig.getInstance().resolveTradPlusAppId(appContext);
        if (!TextUtils.isEmpty(tpAppId) && !TradPlusSdk.getIsInit()) {
            try {
                TradPlusSdk.initSdk(appContext, tpAppId);
            } catch (Throwable t) {
                AdUtils.logE("TradPlusSdk initSdk failed", t);
            }
        }
    }

    public static void initCoreManagers(Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        if (CORE_MANAGERS_INITIALIZED.compareAndSet(false, true)) {
            try {
                if (FirebaseApp.getApps(appContext).isEmpty()) {
                    FirebaseApp.initializeApp(appContext);
                }
                if (!FirebaseApp.getApps(appContext).isEmpty()) {
                    FirebaseAnalytics.getInstance(appContext);
                }
            } catch (Throwable t) {
                AdUtils.logE("Firebase initialization check failed", t);
            }

            InstallReferrerHelper.init(appContext);
            AppOpenManager.getInstance(appContext);
            AdAnalytics.initGlobalTradPlusListener(appContext);
        }

        ParallelPriorityPreloadNativeManager.preloadIfConfigured(appContext);
        FullScreenAdPreloader.preloadAll(appContext);
    }

    public static void initFacebookSdkFromCachedJson(Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        String fbId = SessionManager.getString(appContext, SessionManager.KEY_FB_ID, "");
        String fbClient = SessionManager.getString(appContext, SessionManager.KEY_FB_CLIENT, "");
        if (!SessionManager.isValidUnitId(fbId) || !SessionManager.isValidUnitId(fbClient)) {
            return;
        }
        try {
            if (!FacebookSdk.isInitialized()) {
                FacebookSdk.setApplicationId(fbId);
                FacebookSdk.setClientToken(fbClient);
                FacebookSdk.setAutoInitEnabled(true);
                FacebookSdk.fullyInitialize();
            }
        } catch (Throwable t) {
            AdUtils.logE("Dynamic Facebook SDK initialization failed", t);
        }
    }
}
