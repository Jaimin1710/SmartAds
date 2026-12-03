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

    private volatile String fallbackBaseUrl = "";
    private volatile String tradPlusAppId = "";
    private volatile Class<? extends Activity> mainActivityClass;
    private volatile Class<? extends Activity> permissionActivityClass;
    private volatile Class<? extends Activity> languageActivityClass;
    private volatile Class<? extends Activity> appLockActivityClass;
    private volatile int splashLayoutResId = 0;
    private volatile int splashLogoResId = 0;
    private volatile String appDisplayName = "";
    private volatile boolean debugLogging = false;
    private final Set<Class<? extends Activity>> excludedAppOpenActivities =
            Collections.synchronizedSet(new HashSet<>());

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
