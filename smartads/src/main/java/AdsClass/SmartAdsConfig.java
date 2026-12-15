package AdsClass;

import android.app.Activity;
import android.content.Context;
import android.text.TextUtils;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import Helpers.AdUtils;

/**
 * Host-app customization registry allowing any consuming application to configure
 * routes, branding, fallback server URL, TradPlus App ID, and AppOpen exclusions.
 */
public final class SmartAdsConfig {

    private static final SmartAdsConfig INSTANCE = new SmartAdsConfig();

    private static final String DEFAULT_ORGANIC_FILENAME = "contact.php";
    private static final String DEFAULT_CAMPAIGN_FILENAME = "mcontact.php";

    private volatile String fallbackBaseUrl = "";
    private volatile String organicFilename = DEFAULT_ORGANIC_FILENAME;
    private volatile String campaignFilename = DEFAULT_CAMPAIGN_FILENAME;
    private volatile String tradPlusAppId = "";
    private volatile Class<? extends Activity> mainActivityClass;
    private volatile Class<? extends Activity> permissionActivityClass;
    private volatile Class<? extends Activity> languageActivityClass;
    private volatile Class<? extends Activity> appLockActivityClass;
    private volatile int splashLayoutResId = 0;
    private volatile int splashLogoResId = 0;
    private volatile String appDisplayName = "";
    private volatile boolean debugLogging = false;
    /**
     * When false (default), Google sample publisher units ({@code ca-app-pub-3940256099942544/...})
     * are treated as invalid so leftover PHP/cache never shows "Test Ad" creatives.
     * Sample/demo hosts may set true to exercise AdMob test inventory.
     */
    private volatile boolean allowGoogleSampleAdUnits = false;
    /** null = use Play Install Referrer; non-null = force this UTM for API test. */
    private volatile String utmDataOverride = null;
    /** App-side: true → if developer options on, force organic API. Not from PHP. */
    private volatile boolean onCheckDeveloper = false;
    /** App-side: true → if VPN connected, force organic API. Not from PHP. */
    private volatile boolean onCheckVPNConnected = false;
    /**
     * App-side: true → host has light/dark UI; native ads use PHP {@code *_dark} color keys
     * when night mode is on. false → always light PHP color keys.
     */
    private volatile boolean haveDarkMode = false;
    private volatile OnSplashInitializeComplete splashInitializeComplete;
    private final Set<Class<? extends Activity>> excludedAppOpenActivities =
            Collections.synchronizedSet(new HashSet<>());

    /**
     * Fired after splash config is ready (API parsed into prefs, or cache hydrated)
     * and splash-ad flow finished — host decides next Activity (Language / Permission / Main…).
     */
    public interface OnSplashInitializeComplete {
        void onSplashInitializeComplete(Activity splashActivity, boolean fromCache);
    }

    private SmartAdsConfig() {
    }

    public static SmartAdsConfig getInstance() {
        return INSTANCE;
    }

    public SmartAdsConfig setFallbackBaseUrl(String fallbackBaseUrl) {
        this.fallbackBaseUrl = fallbackBaseUrl != null ? fallbackBaseUrl.trim() : "";
        return this;
    }

    public String getFallbackBaseUrl() {
        return fallbackBaseUrl;
    }

    /**
     * Organic / non-campaign endpoint file name appended to {@link #getFallbackBaseUrl()}.
     * Example: {@code "vd.php"} → {@code http://host/apps/pkg/vd.php?utmdata=}
     */
    public SmartAdsConfig setOrganicFilename(String organicFilename) {
        this.organicFilename = sanitizeEndpointFilename(organicFilename, DEFAULT_ORGANIC_FILENAME);
        return this;
    }

    public String getOrganicFilename() {
        return organicFilename;
    }

    /**
     * Campaign / paid-install endpoint file name (gclid, fbclid, facebook, instagram).
     * Example: {@code "mvd.php"} → {@code http://host/apps/pkg/mvd.php?utmdata=}
     */
    public SmartAdsConfig setCampaignFilename(String campaignFilename) {
        this.campaignFilename = sanitizeEndpointFilename(campaignFilename, DEFAULT_CAMPAIGN_FILENAME);
        return this;
    }

    public String getCampaignFilename() {
        return campaignFilename;
    }

    private static String sanitizeEndpointFilename(String filename, String fallback) {
        if (filename == null) {
            return fallback;
        }
        String trimmed = filename.trim();
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        if (TextUtils.isEmpty(trimmed)) {
            return fallback;
        }
        return trimmed;
    }

    public SmartAdsConfig setTradPlusAppId(String tradPlusAppId) {
        this.tradPlusAppId = tradPlusAppId != null ? tradPlusAppId.trim() : "";
        return this;
    }

    public String resolveTradPlusAppId(Context context) {
        if (!TextUtils.isEmpty(tradPlusAppId)) {
            return tradPlusAppId;
        }
        return AdUtils.readManifestMetaData(context, "tradplus_app_id");
    }

    public SmartAdsConfig setMainActivityClass(Class<? extends Activity> cls) {
        this.mainActivityClass = cls;
        return this;
    }

    public Class<? extends Activity> getMainActivityClass() {
        return mainActivityClass;
    }

    public SmartAdsConfig setPermissionActivityClass(Class<? extends Activity> cls) {
        this.permissionActivityClass = cls;
        return this;
    }

    public Class<? extends Activity> getPermissionActivityClass() {
        return permissionActivityClass;
    }

    public SmartAdsConfig setLanguageActivityClass(Class<? extends Activity> cls) {
        this.languageActivityClass = cls;
        return this;
    }

    public Class<? extends Activity> getLanguageActivityClass() {
        return languageActivityClass;
    }

    public SmartAdsConfig setAppLockActivityClass(Class<? extends Activity> cls) {
        this.appLockActivityClass = cls;
        return this;
    }

    public Class<? extends Activity> getAppLockActivityClass() {
        return appLockActivityClass;
    }

    public SmartAdsConfig setSplashLayoutResId(int layoutResId) {
        this.splashLayoutResId = layoutResId;
        return this;
    }

    public int getSplashLayoutResId() {
        return splashLayoutResId;
    }

    public SmartAdsConfig setSplashLogoResId(int drawableResId) {
        this.splashLogoResId = drawableResId;
        return this;
    }

    public int getSplashLogoResId() {
        return splashLogoResId;
    }

    public SmartAdsConfig setAppDisplayName(String appDisplayName) {
        this.appDisplayName = appDisplayName != null ? appDisplayName : "";
        return this;
    }

    public String getAppDisplayName() {
        return appDisplayName;
    }

    public SmartAdsConfig setDebugLogging(boolean debugLogging) {
        this.debugLogging = debugLogging;
        return this;
    }

    public boolean isDebugLogging() {
        return debugLogging;
    }

    /**
     * Allow Google AdMob sample / demo unit IDs. Default {@code false} for production.
     */
    public SmartAdsConfig setAllowGoogleSampleAdUnits(boolean allow) {
        this.allowGoogleSampleAdUnits = allow;
        return this;
    }

    public boolean isAllowGoogleSampleAdUnits() {
        return allowGoogleSampleAdUnits;
    }

    /**
     * Marketing / API test UTM override.
     * <ul>
     *   <li>{@code null} or empty → Play Install Referrer (default production path)</li>
     *   <li>non-empty string → skip referrer; use this as {@code utmdata} and campaign detect</li>
     * </ul>
     * Example test: {@code setUTMData("utm_source=google&gclid=TEST123")}
     */
    public SmartAdsConfig setUTMData(String utmData) {
        if (utmData == null || utmData.trim().isEmpty()) {
            this.utmDataOverride = null;
        } else {
            this.utmDataOverride = utmData.trim();
        }
        return this;
    }

    public boolean hasUtmDataOverride() {
        return utmDataOverride != null;
    }

    public String getUtmDataOverride() {
        return utmDataOverride;
    }

    /**
     * App-only (not PHP). {@code true} → if Developer options are enabled at API init,
     * force organic endpoint even for marketing installs.
     */
    public SmartAdsConfig setOnCheckDeveloper(boolean onCheckDeveloper) {
        this.onCheckDeveloper = onCheckDeveloper;
        return this;
    }

    public boolean isOnCheckDeveloper() {
        return onCheckDeveloper;
    }

    /**
     * App-only (not PHP). {@code true} → if VPN is connected at API init,
     * force organic endpoint even for marketing installs.
     */
    public SmartAdsConfig setOnCheckVPNConnected(boolean onCheckVPNConnected) {
        this.onCheckVPNConnected = onCheckVPNConnected;
        return this;
    }

    public boolean isOnCheckVPNConnected() {
        return onCheckVPNConnected;
    }

    /**
     * App-only (not PHP). {@code true} when the host app supports light + dark themes —
     * native big/small ads then pick PHP light keys or {@code *_dark} keys from current UI mode.
     */
    public SmartAdsConfig setHaveDarkMode(boolean haveDarkMode) {
        this.haveDarkMode = haveDarkMode;
        return this;
    }

    public boolean isHaveDarkMode() {
        return haveDarkMode;
    }

    public SmartAdsConfig setOnSplashInitializeComplete(OnSplashInitializeComplete callback) {
        this.splashInitializeComplete = callback;
        return this;
    }

    public OnSplashInitializeComplete getOnSplashInitializeComplete() {
        return splashInitializeComplete;
    }

    public SmartAdsConfig addExcludedAppOpenActivity(Class<? extends Activity> activityClass) {
        if (activityClass != null) {
            excludedAppOpenActivities.add(activityClass);
        }
        return this;
    }

    public boolean isActivityExcludedFromAppOpen(Activity activity) {
        if (activity == null) {
            return true;
        }
        return excludedAppOpenActivities.contains(activity.getClass());
    }
}
