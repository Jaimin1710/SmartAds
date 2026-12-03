package AdsClass;

import android.content.Context;
import android.os.Bundle;
import android.provider.Settings;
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
 * Modular Splash Activity implementing reinstall-safe preference sanitization, returning-user
 * fast-skip with 350ms deferred init, first-launch InstallReferrer + Remote Config fetch with
 * offline cache fallback / Retry-Exit dialog, Splash ad gating, and LaunchRouteHelper navigation.
 */
public class SplashActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final Context appContext = getApplicationContext();
        AppApplicationClass.ensureAdsInitialized(appContext);
        LaunchRouteHelper.sanitizePrefsForThisInstall(this);

        boolean firstTimeDone = SessionManager.getBoolean(
                appContext, SessionManager.KEY_SPLASH_FIRST_TIME_DONE, false);

        if (firstTimeDone) {
            // Returning users: skip inflating splash UI, hydrate cache, defer heavy init 350ms, route immediately
            AppApplicationClass.hydrateCachedConfigIfNeeded(appContext, false);
            AppApplicationClass.scheduleDeferredPostSplashInit(appContext);
            LaunchRouteHelper.navigateToNextScreen(this, true);
            return;
        }

        // First launch: immersive splash UI + TradPlus init + InstallReferrer -> API fetch
        AdUtils.applyFullscreenImmersiveFlags(this);
        int customLayout = SmartAdsConfig.getInstance().getSplashLayoutResId();
        setContentView(customLayout != 0 ? customLayout : R.layout.activity_start_main);
        applyDefaultSplashBranding();

        AppApplicationClass.initTradPlusSafe(appContext);
        initInstallReferrerAndFetchData();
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
        boolean adsOnSplash = SessionManager.getBoolean(this, SessionManager.KEY_ADS_ON_SPLASH, true);
        boolean isFirstAppLaunch = SessionManager.getBoolean(this, SessionManager.KEY_IS_FIRST_APP_LAUNCH, true);
        boolean splashAllTime = SessionManager.getBoolean(this, SessionManager.KEY_SPLASH_ALL_TIME, true);

        if (!adsOnSplash) {
            IntentAhead();
            return;
        }
        if (!splashAllTime && Settings.canDrawOverlays(this)) {
            AdUtils.logD("Skipping splash ad (splashAllTime=false, overlay granted, firstLaunch="
                    + isFirstAppLaunch + ")");
            IntentAhead();
            return;
        }
        ShowSplashAd();
    }

    protected void ShowSplashAd() {
        AdsHandler.ShowSplashAdSpecial(this, this::IntentAhead);
    }

    protected void IntentAhead() {
        if (!AdUtils.isActivityValid(this)) {
            return;
        }
        SessionManager.getEditor(this)
                .putBoolean(SessionManager.KEY_SPLASH_FIRST_TIME_DONE, true)
                .putBoolean(SessionManager.KEY_IS_FIRST_APP_LAUNCH, false)
                .apply();

        PreLoanBigNativeAd.preloadBigNativeAdFunc(this);
        LaunchRouteHelper.navigateToNextScreen(this, false);
    }
}
