package AdsClass;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.smartads.sdk.R;

import org.json.JSONObject;

import java.util.List;

import Helpers.AdUtils;
import Helpers.InstallReferrerHelper;
import Helpers.LaunchRouteHelper;
import Helpers.NoNetworkDialog;
import Helpers.SessionManager;

/**
 * Splash + remote config:
 * <ul>
 *   <li>{@code splashAllTime=true} → show Splash UI every launch (no API every time)</li>
 *   <li>{@code splashAllTime=false} → splash UI only first time, then fast callback/home</li>
 *   <li>API: first open (or empty cache) only; later refreshes via {@code workertime} WorkManager</li>
 *   <li>{@code splash1time=true} → splash ad once; {@code false} + splashAllTime → ad every splash</li>
 *   <li>After ads: {@link SmartAdsConfig.OnSplashInitializeComplete} — host opens next screen</li>
 * </ul>
 */
public class SplashActivity extends AppCompatActivity {

    private boolean configFromCache = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final Context appContext = getApplicationContext();
        AppApplicationClass.ensureAdsInitialized(appContext);
        LaunchRouteHelper.sanitizePrefsForThisInstall(this);
        AppApplicationClass.hydrateCachedConfigIfNeeded(appContext, false);

        boolean firstTimeDone = SessionManager.getBoolean(
                appContext, SessionManager.KEY_SPLASH_FIRST_TIME_DONE, false);
        boolean splashAllTime = SessionManager.getBoolean(
                appContext, SessionManager.KEY_SPLASH_ALL_TIME, true);
        boolean hasCache = !TextUtils.isEmpty(
                SessionManager.getString(appContext, SessionManager.KEY_CACHED_ADS_CONFIG, ""));

        // Returning + splashAllTime=false → no splash UI; hand control to host
        if (firstTimeDone && !splashAllTime) {
            AppApplicationClass.scheduleDeferredPostSplashInit(appContext);
            notifySplashInitializeComplete(true);
            return;
        }

        AdUtils.applyFullscreenImmersiveFlags(this);
        int customLayout = SmartAdsConfig.getInstance().getSplashLayoutResId();
        setContentView(customLayout != 0 ? customLayout : R.layout.activity_start_main);
        applyDefaultSplashBranding();
        AppApplicationClass.initTradPlusSafe(appContext);

        // First open / empty cache → network API. Later opens with splashAllTime → cache only (worker refreshes).
        if (!firstTimeDone || !hasCache) {
            configFromCache = false;
            initInstallReferrerAndFetchData();
        } else {
            configFromCache = true;
            AdUtils.logD("Splash returning launch: using cached config (worker handles refresh)");
            InitDataAfter();
        }
    }

    private void applyDefaultSplashBranding() {
        ImageView ivLogo = findViewById(R.id.iv_splash_logo);
        TextView tvTitle = findViewById(R.id.tv_splash_title);
        int logoRes = SmartAdsConfig.getInstance().getSplashLogoResId();
        if (ivLogo != null && logoRes != 0) {
            ivLogo.setImageResource(logoRes);
        }
        String appName = SmartAdsConfig.getInstance().getAppDisplayName();
        if (TextUtils.isEmpty(appName)) {
            CharSequence label = getApplicationInfo().loadLabel(getPackageManager());
            appName = label != null ? label.toString() : "";
        }
        if (tvTitle != null && !TextUtils.isEmpty(appName)) {
            tvTitle.setText(appName);
        }
    }

    protected void initInstallReferrerAndFetchData() {
        InstallReferrerHelper.fetchInstallReferrer(this, (isCampaignInstall, utmData) -> API_Calling());
    }

    protected void API_Calling() {
        if (!AdUtils.isActivityValid(this)) {
            return;
        }
        final Context appContext = getApplicationContext();
        if (!AdUtils.isNetworkAvailable(appContext)) {
            handleFetchFailureOrOffline();
            return;
        }

        ApiClient.fetchServerDataAsync(appContext, new ApiClient.ApiCallback() {
            @Override
            public void onSuccess(JSONObject parsedConfig) {
                if (!AdUtils.isActivityValid(SplashActivity.this)) {
                    return;
                }
                configFromCache = false;
                InitDataAfter();
            }

            @Override
            public void onError(String errorMessage) {
                if (!AdUtils.isActivityValid(SplashActivity.this)) {
                    return;
                }
                handleFetchFailureOrOffline();
            }
        });
    }

    private void handleFetchFailureOrOffline() {
        if (AppApplicationClass.hydrateCachedConfigIfNeeded(getApplicationContext(), true)) {
            configFromCache = true;
            InitDataAfter();
            return;
        }
        NoNetworkDialog.show(this, new NoNetworkDialog.Callback() {
            @Override
            public void onRetry() {
                API_Calling();
            }

            @Override
            public void onExit() {
                finishAffinity();
            }
        });
    }

    protected void InitDataAfter() {
        Context appContext = getApplicationContext();
        AppApplicationClass.initCoreManagers(appContext);
        AppApplicationClass.initFacebookSdkFromCachedJson(appContext);

        // Reschedule background refresh from latest workertime (minutes)
        AdConfigWorker.scheduleNextSync(appContext, false);

        List<Integer> priorities = SessionManager.getIntList(
                appContext, SessionManager.KEY_NEW_FULL_SCREEN_AD_PRIORITY);
        if (priorities.contains(1) || priorities.contains(7)) {
            ParallelPriorityInterstitialManager.getInstance(appContext).fillQueue();
        }
        if (priorities.contains(3) || priorities.contains(9)) {
            ParallelPriorityAppOpenManager.getInstance(appContext).fillQueue();
        }
        if (priorities.contains(2)) {
            ParallelPriorityNativeManager.getInstance(appContext).fillQueue();
        }

        CheckAndShow();
    }

    protected void CheckAndShow() {
        // Parsed config already in prefs. adsonsplash=false → next screen; else show ad first.
        boolean adsOnSplash = SessionManager.getBoolean(this, SessionManager.KEY_ADS_ON_SPLASH, true);
        if (!adsOnSplash) {
            AdUtils.logD("CheckAndShow: adsonsplash=false → IntentAhead");
            IntentAhead();
            return;
        }
        // splash1time handled inside AdsHandler.ShowSplashAdSpecial (m1time flag)
        ShowSplashAd();
    }

    protected void ShowSplashAd() {
        // onComplete = IntentAhead ONLY after ad closed / load fail / timeout — never before
        AdsHandler.ShowSplashAdSpecial(this, this::IntentAhead);
    }

    /**
     * After splash ads closed (or skipped): mark first-run done, then host OnSplashInitializeComplete.
     * Library does NOT auto-open Language/Permission/Main — host navigates in the callback.
     */
    protected void IntentAhead() {
        if (!AdUtils.isActivityValid(this)) {
            return;
        }
        SessionManager.getEditor(this)
                .putBoolean(SessionManager.KEY_SPLASH_FIRST_TIME_DONE, true)
                .putBoolean(SessionManager.KEY_IS_FIRST_APP_LAUNCH, false)
                .apply();

        PreLoanBigNativeAd.preloadBigNativeAdFunc(this);
        notifySplashInitializeComplete(configFromCache);
    }

    private void notifySplashInitializeComplete(boolean fromCache) {
        SmartAdsConfig.OnSplashInitializeComplete cb =
                SmartAdsConfig.getInstance().getOnSplashInitializeComplete();
        if (cb != null) {
            try {
                cb.onSplashInitializeComplete(this, fromCache);
            } catch (Throwable t) {
                AdUtils.logE("OnSplashInitializeComplete host callback failed", t);
            }
            return;
        }
        // Fallback if host forgot callback: open MainActivity from SmartAdsConfig
        Class<? extends android.app.Activity> home =
                SmartAdsConfig.getInstance().getMainActivityClass();
        if (home != null && AdUtils.isActivityValid(this)) {
            startActivity(new android.content.Intent(this, home));
            finish();
        }
    }
}
