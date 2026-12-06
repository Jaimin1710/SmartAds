package AdsClass;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.LayoutRes;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.smartads.sdk.R;

import org.json.JSONObject;

import Helpers.AdUtils;
import Helpers.InstallReferrerHelper;
import Helpers.LaunchRouteHelper;
import Helpers.NoNetworkDialog;
import Helpers.SessionManager;

/**
 * Splash + remote config. Host custom UI:
 * <ol>
 *   <li>{@link SmartAdsConfig#setSplashLayoutResId(int)} in Application, or</li>
 *   <li>Override {@link #provideSplashLayoutResId()}, or</li>
 *   <li>Ship {@code res/layout/activity_splash.xml} (auto-detected by name)</li>
 * </ol>
 * Ads / navigation start only AFTER the splash view has been laid out (no black flash).
 */
public class SplashActivity extends AppCompatActivity {

    /** Keep splash on screen at least this long so users see host design. */
    private static final long MIN_SPLASH_VISIBLE_MS = 1500L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean configFromCache = false;
    private boolean splashFlowStarted = false;
    private long splashUiShownAtMs = 0L;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final Context appContext = getApplicationContext();
        AppApplicationClass.ensureAdsInitialized(appContext);
        LaunchRouteHelper.sanitizePrefsForThisInstall(this);
        AppApplicationClass.hydrateCachedConfigIfNeeded(appContext, false);

        // 1) Paint splash UI first — never start ads/navigation before first layout
        inflateSplashContent();
        applyDefaultSplashBranding();
        AdUtils.applyFullscreenImmersiveFlags(this);

        View content = findViewById(android.R.id.content);
        if (content != null) {
            content.post(this::onSplashFirstFrame);
        } else {
            mainHandler.post(this::onSplashFirstFrame);
        }
    }

    /**
     * Called after splash layout is attached & posted to the main queue (first frame ready).
     */
    private void onSplashFirstFrame() {
        if (splashFlowStarted || !AdUtils.isActivityValid(this)) {
            return;
        }
        splashFlowStarted = true;
        splashUiShownAtMs = SystemClock.elapsedRealtime();
        AdUtils.logD("Splash first frame ready layout=" + provideSplashLayoutResId());

        final Context appContext = getApplicationContext();
        AppApplicationClass.initTradPlusSafe(appContext);

        boolean firstTimeDone = SessionManager.getBoolean(
                appContext, SessionManager.KEY_SPLASH_FIRST_TIME_DONE, false);
        boolean splashAllTime = SessionManager.getBoolean(
                appContext, SessionManager.KEY_SPLASH_ALL_TIME, true);
        boolean hasCache = !TextUtils.isEmpty(
                SessionManager.getString(appContext, SessionManager.KEY_CACHED_ADS_CONFIG, ""));

        if (firstTimeDone && !splashAllTime) {
            AppApplicationClass.scheduleDeferredPostSplashInit(appContext);
            // Still refresh when online so SoftUpdate sees worker/server version changes
            refreshConfigThenContinue(() -> scheduleSplashInitializeComplete(true));
            return;
        }

        if (!firstTimeDone || !hasCache) {
            configFromCache = false;
            initInstallReferrerAndFetchData();
        } else {
            // Returning splash: refresh API (or use cache) before SoftUpdate
            AdUtils.logD("Splash returning launch: refresh API then SoftUpdate");
            refreshConfigThenContinue(this::InitDataAfter);
        }
    }

    /** Live fetch so SoftUpdate uses latest {@code version}; cache fallback on fail/offline. */
    private void refreshConfigThenContinue(Runnable then) {
        final Context appContext = getApplicationContext();
        if (!AdUtils.isNetworkAvailable(appContext)) {
            configFromCache = true;
            AdUtils.logD("Splash refresh skip: offline — cache SoftUpdate");
            if (then != null) {
                then.run();
            }
            return;
        }
        ApiClient.fetchServerDataAsync(appContext, new ApiClient.ApiCallback() {
            @Override
            public void onSuccess(JSONObject parsedConfig) {
                if (!AdUtils.isActivityValid(SplashActivity.this)) {
                    return;
                }
                configFromCache = false;
                AdUtils.logD("Splash refresh OK — SoftUpdate will use new prefs");
                if (then != null) {
                    then.run();
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!AdUtils.isActivityValid(SplashActivity.this)) {
                    return;
                }
                configFromCache = true;
                AdUtils.logD("Splash refresh fail — SoftUpdate uses existing prefs: " + errorMessage);
                if (then != null) {
                    then.run();
                }
            }
        });
    }

    /**
     * Priority: subclass override → SmartAdsConfig → app {@code activity_splash} → library default.
     */
    @LayoutRes
    protected int provideSplashLayoutResId() {
        int fromConfig = SmartAdsConfig.getInstance().getSplashLayoutResId();
        if (fromConfig != 0) {
            return fromConfig;
        }
        int byName = getResources().getIdentifier("activity_splash", "layout", getPackageName());
        if (byName != 0) {
            AdUtils.logD("Splash auto-detected layout/activity_splash");
            return byName;
        }
        return R.layout.activity_start_main;
    }

    private void inflateSplashContent() {
        int layoutRes = provideSplashLayoutResId();
        AdUtils.logD("Splash setContentView res=" + layoutRes);
        try {
            setContentView(layoutRes);
        } catch (Throwable t) {
            AdUtils.logE("Splash custom layout inflate failed — library default", t);
            setContentView(R.layout.activity_start_main);
        }
        // If root is still empty, force a visible fallback so we never stick on pure black
        View content = findViewById(android.R.id.content);
        if (content instanceof ViewGroup && ((ViewGroup) content).getChildCount() == 0) {
            AdUtils.logD("Splash content empty — forcing library default");
            setContentView(R.layout.activity_start_main);
        }
    }

    private void applyDefaultSplashBranding() {
        ImageView ivLogo = findSplashImage("iv_splash_logo");
        TextView tvTitle = findSplashText("tv_splash_title");
        int logoRes = SmartAdsConfig.getInstance().getSplashLogoResId();
        if (ivLogo != null && logoRes != 0) {
            try {
                ivLogo.setImageResource(logoRes);
            } catch (Throwable ignored) {
            }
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

    @Nullable
    private ImageView findSplashImage(String idName) {
        View v = findSplashView(idName);
        return v instanceof ImageView ? (ImageView) v : null;
    }

    @Nullable
    private TextView findSplashText(String idName) {
        View v = findSplashView(idName);
        return v instanceof TextView ? (TextView) v : null;
    }

    @Nullable
    private View findSplashView(String idName) {
        int appId = getResources().getIdentifier(idName, "id", getPackageName());
        if (appId != 0) {
            View v = findViewById(appId);
            if (v != null) {
                return v;
            }
        }
        try {
            if ("iv_splash_logo".equals(idName)) {
                return findViewById(R.id.iv_splash_logo);
            }
            if ("tv_splash_title".equals(idName)) {
                return findViewById(R.id.tv_splash_title);
            }
        } catch (Throwable ignored) {
        }
        return null;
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
        AdConfigWorker.scheduleNextSync(appContext, false);
        FullScreenAdPreloader.preloadAll(appContext);
        CheckAndShow();
    }

    protected void CheckAndShow() {
        boolean adsOnSplash = SessionManager.getBoolean(this, SessionManager.KEY_ADS_ON_SPLASH, true);
        if (!adsOnSplash) {
            AdUtils.logD("CheckAndShow: adsonsplash=false → IntentAhead");
            IntentAhead();
            return;
        }
        ShowSplashAd();
    }

    protected void ShowSplashAd() {
        // No dark loading dialog — host splash stays visible while ad loads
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
        scheduleSplashInitializeComplete(configFromCache);
    }

    private void scheduleSplashInitializeComplete(boolean fromCache) {
        long elapsed = splashUiShownAtMs > 0
                ? (SystemClock.elapsedRealtime() - splashUiShownAtMs)
                : 0L;
        long delay = Math.max(MIN_SPLASH_VISIBLE_MS - elapsed, 50L);
        AdUtils.logD("Splash handoff in " + delay + "ms (fromCache=" + fromCache + ")");
        mainHandler.postDelayed(() -> notifySplashInitializeComplete(fromCache), delay);
    }

    private void notifySplashInitializeComplete(boolean fromCache) {
        if (!AdUtils.isActivityValid(this)) {
            return;
        }
        // Soft update gate before host navigation (isonupdate=false + version mismatch)
        Helpers.SoftUpdateHelper.checkAndPrompt(this, () -> handOffAfterSplash(fromCache));
    }

    private void handOffAfterSplash(boolean fromCache) {
        if (!AdUtils.isActivityValid(this)) {
            return;
        }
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
        AdUtils.logD("OnSplashInitializeComplete missing — fallback MainActivity");
        Class<? extends android.app.Activity> home =
                SmartAdsConfig.getInstance().getMainActivityClass();
        if (home != null) {
            startActivity(new android.content.Intent(this, home));
            finish();
        }
    }
}
