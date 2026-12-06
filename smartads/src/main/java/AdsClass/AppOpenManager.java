package AdsClass;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
 * App-wide pause/resume AppOpen:
 * <ul>
 *   <li>Only after real background → foreground (not cold start)</li>
 *   <li>{@code pausecnt}: show on every Nth return (e.g. 2 = every 2nd resume)</li>
 *   <li>Alternates {@code onpauseappopen} ↔ {@code onpauseappopen2}</li>
 *   <li>Requires {@code onresume=true}</li>
 * </ul>
 */
public final class AppOpenManager implements Application.ActivityLifecycleCallbacks, DefaultLifecycleObserver {

    private static final long FOUR_HOURS_MS = 4L * 60L * 60L * 1000L;
    private static final long SHOW_RETRY_DELAY_MS = 250L;

    public static volatile boolean suppressForPermissionFlow = false;
    private static volatile boolean adCurrentlyShowing = false;
    private static volatile AppOpenManager instance;

    private final Application application;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private Activity currentActivity;
    private AppOpenAd loadedAppOpenAd;
    private long loadedTimeMs = 0L;
    private boolean isLoadingAd = false;
    /** Next fetch uses unit2 when true (1-by-1 rotate). */
    private boolean useSecondAdUnit = false;
    /** True only after process went to background (not while AppOpen AdActivity is up). */
    private boolean movedToBackground = false;
    /** Counts real background→foreground resumes for pausecnt. */
    private int pauseResumeCount = 0;

    private AppOpenManager(Application application) {
        this.application = application;
        application.registerActivityLifecycleCallbacks(this);
        ProcessLifecycleOwner.get().getLifecycle().addObserver(this);
        // Warm first unit so first eligible resume can show
        mainHandler.post(this::fetchAd);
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

    /** Call after PHP config apply so pause units are ready. AdMob load = main thread only. */
    public static void preloadAfterConfig(Context context) {
        AppOpenManager mgr = getInstance(context);
        if (mgr == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            mgr.fetchAd();
        } else {
            new Handler(Looper.getMainLooper()).post(mgr::fetchAd);
        }
    }

    public static void setSuppressForPermissionFlow(boolean suppress) {
        suppressForPermissionFlow = suppress;
    }

    public static void setAdCurrentlyShowing(boolean showing) {
        adCurrentlyShowing = showing;
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        // AdActivity / other full-screen ads briefly stop process — don't count those
        if (!adCurrentlyShowing) {
            movedToBackground = true;
            AdUtils.logD("AppOpen: movedToBackground=true");
        }
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        if (!movedToBackground) {
            // Cold start / first frame — preload only, do not show / do not bump pausecnt
            fetchAd();
            return;
        }
        movedToBackground = false;
        showAdIfAvailable();
    }

    public void fetchAd() {
        if (isAdAvailable()) {
            AdUtils.logD("AppOpen: already loaded — skip");
            return;
        }
        if (isLoadingAd || !AdUtils.isNetworkAvailable(application)) {
            return;
        }
        if (!SessionManager.getBoolean(application, SessionManager.KEY_ON_RESUME, true)) {
            return;
        }
        String unitId = pickAlternatingUnitId();
        if (!SessionManager.isValidUnitId(unitId)) {
            AdUtils.logD("AppOpen: no valid onpauseappopen / onpauseappopen2");
            return;
        }
        isLoadingAd = true;
        AdUtils.logD("AppOpen: loading unit=" + unitId);
        final String loadedUnit = unitId;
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
                        AdAnalytics.attachAdxPaidListener(application, appOpenAd, loadedUnit);
                        AdUtils.logD("AppOpen: loaded ok");
                    }

                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                        isLoadingAd = false;
                        AdUtils.logD("AppOpen: load fail " + loadAdError.getMessage());
                    }
                });
    }

    /**
     * 1-by-1: resume1 → onpauseappopen, resume-show2 → onpauseappopen2, then repeat.
     * Toggle advances every successful pick; invalid unit falls back without skipping rotate.
     */
    private String pickAlternatingUnitId() {
        String unit1 = SessionManager.getString(application, SessionManager.KEY_ON_PAUSE_APP_OPEN, "");
        String unit2 = SessionManager.getString(application, SessionManager.KEY_ON_PAUSE_APP_OPEN_2, "");

        boolean preferSecond = useSecondAdUnit;
        useSecondAdUnit = !useSecondAdUnit;

        String primary = preferSecond ? unit2 : unit1;
        String secondary = preferSecond ? unit1 : unit2;
        if (SessionManager.isValidUnitId(primary)) {
            return primary;
        }
        if (SessionManager.isValidUnitId(secondary)) {
            return secondary;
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
        if (suppressForPermissionFlow || adCurrentlyShowing) {
            return;
        }
        if (!SessionManager.getBoolean(application, SessionManager.KEY_ON_RESUME, true)) {
            AdUtils.logD("AppOpen: onresume=false — skip");
            return;
        }

        int pauseCnt = SessionManager.getInt(application, SessionManager.KEY_PAUSE_CNT, 1);
        if (pauseCnt <= 0) {
            AdUtils.logD("AppOpen: pausecnt<=0 — disabled");
            return;
        }

        pauseResumeCount++;
        AdUtils.logD("AppOpen: pauseResumeCount=" + pauseResumeCount + " pausecnt=" + pauseCnt);
        if ((pauseResumeCount % pauseCnt) != 0) {
            fetchAd();
            return;
        }

        if (!isAdAvailable()) {
            AdUtils.logD("AppOpen: due to show but no ad — fetching");
            fetchAd();
            return;
        }

        Activity activity = currentActivity;
        if (!AdUtils.isActivityValid(activity) || isExcludedActivity(activity)) {
            // Process ON_START can beat Activity callback — retry once
            mainHandler.postDelayed(() -> {
                if (adCurrentlyShowing || !isAdAvailable()) {
                    return;
                }
                Activity retry = currentActivity;
                if (!AdUtils.isActivityValid(retry) || isExcludedActivity(retry)) {
                    AdUtils.logD("AppOpen: still no valid activity — skip this turn");
                    fetchAd();
                    return;
                }
                presentAd(retry);
            }, SHOW_RETRY_DELAY_MS);
            return;
        }

        presentAd(activity);
    }

    private void presentAd(@NonNull Activity activity) {
        if (!isAdAvailable() || adCurrentlyShowing) {
            return;
        }
        final AppOpenAd adToShow = loadedAppOpenAd;
        loadedAppOpenAd = null;
        // Set before show() so AdActivity onStop does not mark movedToBackground
        adCurrentlyShowing = true;

        adToShow.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override
            public void onAdShowedFullScreenContent() {
                adCurrentlyShowing = true;
                AdUtils.logD("AppOpen: showed");
            }

            @Override
            public void onAdDismissedFullScreenContent() {
                adCurrentlyShowing = false;
                fetchAd();
            }

            @Override
            public void onAdFailedToShowFullScreenContent(@NonNull AdError adError) {
                adCurrentlyShowing = false;
                AdUtils.logD("AppOpen: show fail " + adError.getMessage());
                fetchAd();
            }
        });
        try {
            adToShow.show(activity);
        } catch (Throwable t) {
            adCurrentlyShowing = false;
            AdUtils.logE("AppOpen: show threw", t);
            fetchAd();
        }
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
