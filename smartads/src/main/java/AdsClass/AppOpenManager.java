package AdsClass;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ProcessLifecycleOwner;

import com.facebook.ads.AudienceNetworkActivity;
import com.google.android.gms.ads.AdActivity;
import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.appopen.AppOpenAd;

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Foreground resume AppOpen ad lifecycle manager observing ProcessLifecycleOwner ON_START
 * and ActivityLifecycleCallbacks. Alternates "onpauseappopen" / "onpauseappopen2", obeys
 * "pausecnt" & "onresume", supports suppressForPermissionFlow, and skips Splash/Call/Overlay screens.
 */
public final class AppOpenManager implements Application.ActivityLifecycleCallbacks, DefaultLifecycleObserver {

    private static final long FOUR_HOURS_MS = 4L * 60L * 60L * 1000L;

    public static volatile boolean suppressForPermissionFlow = false;
    private static volatile boolean adCurrentlyShowing = false;
    private static volatile AppOpenManager instance;

    private final Application application;
    private Activity currentActivity;
    private AppOpenAd loadedAppOpenAd;
    private long loadedTimeMs = 0L;
    private boolean isLoadingAd = false;
    private boolean useSecondAdUnit = false;
    private int foregroundResumeCount = 0;

    private AppOpenManager(Application application) {
        this.application = application;
        application.registerActivityLifecycleCallbacks(this);
        ProcessLifecycleOwner.get().getLifecycle().addObserver(this);
    }

    public static AppOpenManager getInstance(Context context) {
        if (instance == null && context != null) {
            synchronized (AppOpenManager.class) {
                if (instance == null) {
                    Context appCtx = context.getApplicationContext();
                    if (appCtx instanceof Application) {
                        instance = new AppOpenManager((Application) appCtx);
                    }
                }
            }
        }
        return instance;
    }

    public static void setSuppressForPermissionFlow(boolean suppress) {
        suppressForPermissionFlow = suppress;
    }

    public static void setAdCurrentlyShowing(boolean showing) {
        adCurrentlyShowing = showing;
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        showAdIfAvailable();
    }

    public void fetchAd() {
        if (isAdAvailable() || isLoadingAd || !AdUtils.isNetworkAvailable(application)) {
            return;
        }
        String unitId = pickAlternatingUnitId();
        if (!SessionManager.isValidUnitId(unitId)) {
            return;
        }
        isLoadingAd = true;
        AppOpenAd.load(
                application,
                unitId,
                new AdRequest.Builder().build(),
                new AppOpenAd.AppOpenAdLoadCallback() {
                    @Override
                    public void onAdLoaded(@NonNull AppOpenAd appOpenAd) {
                        loadedAppOpenAd = appOpenAd;
                        loadedTimeMs = SystemClock.elapsedRealtime();
                        isLoadingAd = false;
                        AdAnalytics.attachAdxPaidListener(application, appOpenAd, unitId);
                    }

                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                        isLoadingAd = false;
                    }
                });
    }

    private String pickAlternatingUnitId() {
        String unit1 = SessionManager.getString(application, SessionManager.KEY_ON_PAUSE_APP_OPEN, "");
        String unit2 = SessionManager.getString(application, SessionManager.KEY_ON_PAUSE_APP_OPEN_2, "");
        String chosen = useSecondAdUnit ? unit2 : unit1;
        useSecondAdUnit = !useSecondAdUnit;
        if (SessionManager.isValidUnitId(chosen)) {
            return chosen;
        }
        if (SessionManager.isValidUnitId(unit1)) {
            return unit1;
        }
        if (SessionManager.isValidUnitId(unit2)) {
            return unit2;
        }
        String admobFallback = SessionManager.getString(application, SessionManager.KEY_ADMOB_APPOPEN, "");
        if (SessionManager.isValidUnitId(admobFallback)) {
            return admobFallback;
        }
        return SessionManager.getString(application, SessionManager.KEY_ADX_APPOPEN, "");
    }

    private boolean isAdAvailable() {
        return loadedAppOpenAd != null
                && (SystemClock.elapsedRealtime() - loadedTimeMs) < FOUR_HOURS_MS;
    }

    public void showAdIfAvailable() {
        if (suppressForPermissionFlow || adCurrentlyShowing || isExcludedActivity(currentActivity)) {
            return;
        }
        if (!SessionManager.getBoolean(application, SessionManager.KEY_ON_RESUME, true)) {
            return;
        }
        int pauseCnt = SessionManager.getInt(application, SessionManager.KEY_PAUSE_CNT, 1);
        if (pauseCnt <= 0) {
            return;
        }
        foregroundResumeCount++;
        if ((foregroundResumeCount % pauseCnt) != 0) {
            fetchAd();
            return;
        }

        if (!isAdAvailable()) {
            fetchAd();
            return;
        }
        if (!AdUtils.isActivityValid(currentActivity)) {
            return;
        }

        final AppOpenAd adToShow = loadedAppOpenAd;
        loadedAppOpenAd = null;
        adToShow.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override
            public void onAdShowedFullScreenContent() {
                adCurrentlyShowing = true;
            }

            @Override
            public void onAdDismissedFullScreenContent() {
                adCurrentlyShowing = false;
                fetchAd();
            }

            @Override
            public void onAdFailedToShowFullScreenContent(@NonNull AdError adError) {
                adCurrentlyShowing = false;
                fetchAd();
            }
        });
        adToShow.show(currentActivity);
    }

    private boolean isExcludedActivity(Activity activity) {
        if (!AdUtils.isActivityValid(activity)) {
            return true;
        }
        if (activity instanceof SplashActivity
                || activity instanceof FullNativeScreen
                || activity instanceof WebQurekaActivity
                || activity instanceof CustomLinkActivity
                || activity instanceof UninstallSplashActivity
                || activity instanceof UninstallRetentionActivity
                || activity instanceof UninstallFeedbackActivity
                || activity instanceof AdActivity
                || activity instanceof AudienceNetworkActivity) {
            return true;
        }
        if (SmartAdsConfig.getInstance().isActivityExcludedFromAppOpen(activity)) {
            return true;
        }
        String simpleName = activity.getClass().getSimpleName();
        return !TextUtils.isEmpty(simpleName) && (simpleName.contains("Splash")
                || simpleName.contains("Call")
                || simpleName.contains("Overlay"));
    }

    @Override
    public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
        if (!adCurrentlyShowing) {
            currentActivity = activity;
        }
    }

    @Override
    public void onActivityResumed(@NonNull Activity activity) {
        if (!adCurrentlyShowing) {
            currentActivity = activity;
        }
        QurekaAdManager.onActivityResume();
    }

    @Override
    public void onActivityPaused(@NonNull Activity activity) {
    }

    @Override
    public void onActivityStopped(@NonNull Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity activity) {
        if (currentActivity == activity) {
            currentActivity = null;
        }
    }
}
