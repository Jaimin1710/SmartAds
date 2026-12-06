package AdsClass;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import Helpers.AdUtils;
import Helpers.DeviceCheckHelper;
import Helpers.SessionManager;
import Helpers.UninstallShortcutHelper;

/**
 * Remote config network client with JNI baseURL(), campaign endpoint routing,
 * Base64 UTF-8 JSON array decoding, and shared static schema parsing.
 */
public final class ApiClient {

    private static final String DEFAULT_FALLBACK_BASE_URL = "https://your-server-domain.com/api/";
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 15000;
    private static final ExecutorService NETWORK_EXECUTOR = Executors.newSingleThreadExecutor();
    private static volatile boolean nativeLoaded = false;

    static {
        try {
            System.loadLibrary("smartads_native");
            nativeLoaded = true;
        } catch (UnsatisfiedLinkError e) {
            nativeLoaded = false;
            AdUtils.logE("Failed to load smartads_native JNI library; using fallback base URL", e);
        }
    }

    public static native String baseURL();

    public interface ApiCallback {
        void onSuccess(JSONObject parsedConfig);
        void onError(String errorMessage);
    }

    private ApiClient() {
    }

    public static String getEffectiveBaseUrl() {
        // Host app sets production URL (ideally from app JNI) via SmartAdsConfig
        String configuredFallback = SmartAdsConfig.getInstance().getFallbackBaseUrl();
        if (!TextUtils.isEmpty(configuredFallback)) {
            return ensureTrailingSlash(configuredFallback);
        }
        if (nativeLoaded) {
            try {
                String jniUrl = baseURL();
                if (!TextUtils.isEmpty(jniUrl)) {
                    return ensureTrailingSlash(jniUrl.trim());
                }
            } catch (UnsatisfiedLinkError | Exception e) {
                AdUtils.logE("Native baseURL() call failed", e);
            }
        }
        return ensureTrailingSlash(DEFAULT_FALLBACK_BASE_URL);
    }

    private static String ensureTrailingSlash(String url) {
        return url.endsWith("/") ? url : (url + "/");
    }

    public static String buildRequestUrl(Context context) {
        boolean isInstall = SessionManager.getBoolean(context, SessionManager.KEY_IS_INSTALL, false);
        // onCheckDeveloper / onCheckVPNConnected (PHP) → force organic even for marketing UTM
        if (DeviceCheckHelper.shouldForceOrganicApi(context)) {
            isInstall = false;
        }
        String utmData = SessionManager.getString(context, SessionManager.PREF_UTM_DATA, "");
        String encodedUtm = "";
        try {
            encodedUtm = URLEncoder.encode(utmData, "UTF-8");
        } catch (Exception ignored) {
            encodedUtm = utmData;
        }
        SmartAdsConfig config = SmartAdsConfig.getInstance();
        String endpoint = isInstall ? config.getCampaignFilename() : config.getOrganicFilename();
        return getEffectiveBaseUrl() + endpoint + "?utmdata=" + encodedUtm;
    }

    public static JSONObject fetchServerDataSync(Context context) {
        if (context == null) {
            return null;
        }
        Context appContext = context.getApplicationContext();
        HttpURLConnection connection = null;
        try {
            String requestUrl = buildRequestUrl(appContext);
            URL url = new URL(requestUrl);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json, text/plain, */*");

            int code = connection.getResponseCode();
            if (code >= 200 && code < 300) {
                String rawResponse = readStream(connection.getInputStream());
                return decodeAndSaveResponse(appContext, rawResponse);
            } else {
                AdUtils.logE("Config endpoint returned HTTP " + code, null);
                return null;
            }
        } catch (Exception e) {
            AdUtils.logE("fetchServerDataSync failed", e);
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    public static void fetchServerDataAsync(Context context, ApiCallback callback) {
        if (context == null) {
            if (callback != null) {
                callback.onError("Context is null");
            }
            return;
        }
        final Context appContext = context.getApplicationContext();
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        NETWORK_EXECUTOR.execute(() -> {
            JSONObject result = fetchServerDataSync(appContext);
            mainHandler.post(() -> {
                if (callback == null) {
                    return;
                }
                if (result != null) {
                    callback.onSuccess(result);
                } else {
                    callback.onError("Failed to fetch or decode remote ad config");
                }
            });
        });
    }

    /**
     * Decodes Base64 UTF-8 JSON array string, extracts index 0 JSONObject, caches raw JSON
     * in "cached_ads_config", and invokes shared static parser.
     */
    public static JSONObject decodeAndSaveResponse(Context context, String rawResponse) {
        if (context == null || TextUtils.isEmpty(rawResponse)) {
            return null;
        }
        try {
            byte[] decodedBytes = Base64.decode(rawResponse.trim(), Base64.DEFAULT);
            String decodedJson = new String(decodedBytes, StandardCharsets.UTF_8);
            JSONArray jsonArray = new JSONArray(decodedJson);
            if (jsonArray.length() == 0) {
                return null;
            }
            JSONObject configObj = jsonArray.getJSONObject(0);
            SessionManager.putString(context, SessionManager.KEY_CACHED_ADS_CONFIG, configObj.toString());
            parseAndSaveAdsConfigStatic(context, configObj);
            return configObj;
        } catch (Exception e) {
            AdUtils.logE("Failed to Base64-decode or parse server config JSON", e);
            return null;
        }
    }

    private static String readStream(InputStream stream) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    /**
     * Shared static remote config parser invoked by SplashActivity, AppApplicationClass, and AdConfigWorker.
     * Persists every documented routing, SDK, ad toggle, timer, counter, priority array, unit list,
     * single unit ID, screen flag, and dynamic prefix key into SharedPreferences("mysession").
     */
    public static void parseAndSaveAdsConfigStatic(Context context, JSONObject json) {
        if (context == null || json == null) {
            return;
        }
        SharedPreferences.Editor editor = SessionManager.getEditor(context);

        // 1. App Features, Update & Worker
        // Note: newmode / direct_home_mode / smartwake are app-specific — not parsed by the SDK.
        putBoolFallbackIfPresent(json, editor, SessionManager.KEY_UNINSTALL_SHORTCUT,
                "uninstall_shortcut", "uninstallShortcut");
        putStringIfPresent(json, editor, SessionManager.KEY_VERSION, "version");
        putBoolIfPresent(json, editor, SessionManager.KEY_IS_ON_UPDATE, "isonupdate");
        putStringIfPresent(json, editor, SessionManager.KEY_UPDATE_LINK, "updatelink");
        putStringIfPresent(json, editor, SessionManager.KEY_PRIVACY, "privacy");
        putIntIfPresent(json, editor, SessionManager.KEY_WORKER_TIME, "workertime");

        // 2. Facebook SDK & Parallel Queue Config
        putStringIfPresent(json, editor, SessionManager.KEY_FB_ID, "fbid");
        putStringIfPresent(json, editor, SessionManager.KEY_FB_CLIENT, "fbclient");

        // 3. Splash & Global Ad Toggles, Timers, Counters & Affiliate
        putBoolIfPresent(json, editor, SessionManager.KEY_ADS_ON_SPLASH, "adsonsplash");
        putBoolIfPresent(json, editor, SessionManager.KEY_SPLASH_1_TIME, "splash1time");
        putBoolIfPresent(json, editor, SessionManager.KEY_SPLASH_ALL_TIME, "splashAllTime");
        putBoolIfPresent(json, editor, SessionManager.KEY_INTER_ON_SPLASH, "interonsplash");
        putBoolIfPresent(json, editor, SessionManager.KEY_ON_BACK, "onback");
        putBoolIfPresent(json, editor, SessionManager.KEY_ON_RESUME, "onresume");
        putIntIfPresent(json, editor, SessionManager.KEY_INTER_CNT, "intercnt");
        putIntIfPresent(json, editor, SessionManager.KEY_B_CNT, "bcnt");
        putIntIfPresent(json, editor, SessionManager.KEY_Q_INTER_CNT, "qintercnt");
        putIntIfPresent(json, editor, SessionManager.KEY_Q_BACK_CNT, "qbackcnt");
        putIntIfPresent(json, editor, SessionManager.KEY_PAUSE_CNT, "pausecnt");
        putBoolIfPresent(json, editor, SessionManager.KEY_FULLSCREEN_ON_TIME, "fullscreenontime");
        putIntIfPresent(json, editor, SessionManager.KEY_FULLSCREEN_TIME, "fullscreentime");
        putBoolIfPresent(json, editor, SessionManager.KEY_SHOW_AD_DIALOG, "showadDialog");
        putIntIfPresent(json, editor, SessionManager.KEY_TIME_SHOW_AD, "timeshowad");
        putBoolIfPresent(json, editor, SessionManager.KEY_EXTRA_AD, "extraad");
        putIntIfPresent(json, editor, SessionManager.KEY_EXTRA_TIME, "extratime");
        putIntIfPresent(json, editor, SessionManager.KEY_EXTRA_ADS_TIMER, "extraadstimer");
        putIntFallbackIfPresent(json, editor, SessionManager.KEY_POSTCALL_TIMER,
                "postcalltimer", "postcall_timer", "postCallTimer");
        putIntIfPresent(json, editor, SessionManager.KEY_CLOSE_NTV, "closentv");
        putIntIfPresent(json, editor, SessionManager.KEY_NT_TIME, "nttime");
        putBoolIfPresent(json, editor, SessionManager.KEY_NT_DIALOG, "ntdialog");
        putStringIfPresent(json, editor, SessionManager.KEY_NT_TEXT, "nttext");
        putIntIfPresent(json, editor, SessionManager.KEY_CLOSE_SEC, "closesec");
        putBoolIfPresent(json, editor, SessionManager.KEY_NEED_PRELOAD_NTV, "needPreloadntv");
        putBoolIfPresent(json, editor, SessionManager.KEY_PRELOAD_BIG_NTV, "preloadBigNtv");
        putBoolIfPresent(json, editor, SessionManager.KEY_IS_NTV_IMG, "isntvimg");
        putBoolIfPresent(json, editor, SessionManager.KEY_IS_CUSTOM_TAB_EXTRA_ADS, "iscustomtabextraads");
        putStringIfPresent(json, editor, SessionManager.KEY_AFFILIATE_AD_LINK, "affilateadlink");

        // 4. Priority & Fail-Fallback Integer Arrays
        putArrayIfPresent(json, editor, SessionManager.KEY_NEW_FULL_SCREEN_AD_PRIORITY, "newFullScreenAdPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_BANNER_PRIORITY, "bannerPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_BANNER_FAIL_PRIORITY, "bannerFailPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_SMALL_NATIVE_PRIORITY, "smallNativePriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_SMALL_NATIVE_FAIL_PRIORITY, "smallNativeFailPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_BIG_NATIVE_PRIORITY, "bigNativePriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_BIG_NATIVE_FAIL_PRIORITY, "bigNativeFailPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_INTERSTITIAL_PRIORITY, "interstitialPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_INTERSTITIAL_FAIL_PRIORITY, "interstitialFailPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_REWARDED_PRIORITY, "rewardedPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_REWARDED_FAIL_PRIORITY, "rewardedFailPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_APP_OPEN_PRIORITY, "appOpenPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_APP_OPEN_FAIL_PRIORITY, "appOpenFailPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_EXTRA_ADS_PRIORITY, "extraadsPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_POSTCALL_PRIORITY,
                "postcall_priority", "postcallPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_POSTCALL_BANNER_PRIORITY,
                "postcall_banner_priority", "postcallBannerPriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_POSTCALL_BIGNATIVE_PRIORITY,
                "postcall_bignative_priority", "postcallBigNativePriority");
        putArrayIfPresent(json, editor, SessionManager.KEY_UNINSTALL_NATIVE_PRIORITY, "uninstall_native_priority");
        putArrayIfPresent(json, editor, SessionManager.KEY_UNINSTALL_NATIVE_FAIL_PRIORITY, "uninstall_native_fail_priority");
        putArrayIfPresent(json, editor, SessionManager.KEY_UNINSTALL_INTER_PRIORITY, "uninstall_inter_priority");
        putArrayIfPresent(json, editor, SessionManager.KEY_UNINSTALL_INTER_FAIL_PRIORITY, "uninstall_inter_fail_priority");
        putBoolIfPresent(json, editor, SessionManager.KEY_UNINSTALL_INTER_ON_SPLASH, "uninstall_interonsplash");

        // 5. Ad Unit Arrays (fullscreen preload pools)
        putArrayIfPresent(json, editor, SessionManager.KEY_PRELOAD_INTER_AD_UNITS, "preLoadInterAdUnits");
        putArrayIfPresent(json, editor, SessionManager.KEY_PRELOAD_APPOPEN_AD_UNITS, "preLoadAppOpenAdUnits");
        putArrayIfPresent(json, editor, SessionManager.KEY_FULL_NATIVE_ADS, "fullnativeads");
        putArrayIfPresent(json, editor, SessionManager.KEY_PRELOAD_NATIVE_ADS, "preloadnativeads");
        putArrayIfPresent(json, editor, SessionManager.KEY_AFFILIATE_LOGO, "affilateadlogo");
        putArrayIfPresent(json, editor, SessionManager.KEY_AFFILIATE_HEADLINE, "affilateadheadline");
        putArrayIfPresent(json, editor, SessionManager.KEY_AFFILIATE_SUBTEXT, "affilateadsubtext");
        putArrayIfPresent(json, editor, SessionManager.KEY_AFFILIATE_BUTTON, "affilateadbutton");
        putArrayIfPresent(json, editor, SessionManager.KEY_QUREKA_LINKS, "qurekalinks", "qurekaLinks");
        // SAX apps used "ntvimage"; library also accepts ntvimageList
        putArrayIfPresent(json, editor, SessionManager.KEY_NTV_IMAGE_LIST,
                "ntvimageList", "ntvimage", "ntvImageList", "ntvimagelist");

        // 6. Single Ad Unit IDs
        String[] singleUnitKeys = new String[]{
                SessionManager.KEY_ON_PAUSE_APP_OPEN,
                SessionManager.KEY_ON_PAUSE_APP_OPEN_2,
                SessionManager.KEY_ADMOB_INTER,
                SessionManager.KEY_ADX_INTER,
                SessionManager.KEY_FB_INTER,
                SessionManager.KEY_ADX_APPOPEN,
                SessionManager.KEY_ADMOB_APPOPEN,
                SessionManager.KEY_ADMOB_REWARD,
                SessionManager.KEY_ADX_REWARD,
                SessionManager.KEY_FB_REWARD,
                SessionManager.KEY_ADMOB_BANNER,
                SessionManager.KEY_ADX_BANNER,
                SessionManager.KEY_FB_BANNER,
                SessionManager.KEY_ADMOB_ADAPTIVE_BANNER,
                SessionManager.KEY_ADX_ADAPTIVE_BANNER,
                SessionManager.KEY_ADMOB_NATIVE,
                SessionManager.KEY_ADX_NATIVE,
                SessionManager.KEY_FB_NATIVE,
                SessionManager.KEY_ADMOB_SMALL_NATIVE,
                SessionManager.KEY_ADX_SMALL_NATIVE,
                SessionManager.KEY_FB_SMALL_NATIVE,
                SessionManager.KEY_ADMOB_BIG_NATIVE_LANGUAGE,
                SessionManager.KEY_ADX_BIG_NATIVE_LANGUAGE,
                SessionManager.KEY_FB_BIG_NATIVE_LANGUAGE,
                SessionManager.KEY_POSTCALL_ADMOB_BANNER,
                SessionManager.KEY_POSTCALL_ADX_BANNER,
                SessionManager.KEY_POSTCALL_FB_BANNER,
                SessionManager.KEY_POSTCALL_ADMOB_BIGNATIVE,
                SessionManager.KEY_POSTCALL_ADX_BIGNATIVE,
                SessionManager.KEY_POSTCALL_FB_BIGNATIVE
        };
        for (String unitKey : singleUnitKeys) {
            putStringIfPresent(json, editor, unitKey, unitKey);
        }

        // Language spelling aliases
        putStringFallbackIfPresent(json, editor, SessionManager.KEY_ADMOB_BIG_NATIVE_LANGUAGE,
                "admobbignative_langauge", "admobbignative_language");
        putStringFallbackIfPresent(json, editor, SessionManager.KEY_ADX_BIG_NATIVE_LANGUAGE,
                "adxbignative_langauge", "adxbignative_language");
        putStringFallbackIfPresent(json, editor, SessionManager.KEY_FB_BIG_NATIVE_LANGUAGE,
                "fbbignative_langauge", "fbbignative_language");

        // 7. Native Styling Colors
        String[] colorKeys = new String[]{
                SessionManager.KEY_BIGNATIVE_BG_COLOR,
                SessionManager.KEY_BIGNATIVE_BTN_COLOR,
                SessionManager.KEY_BIGNATIVE_BTN_TEXT_COLOR,
                SessionManager.KEY_BIGNATIVE_HEADLINE_COLOR,
                SessionManager.KEY_BIGNATIVE_BODY_COLOR,
                SessionManager.KEY_SMALLNATIVE_BG_COLOR,
                SessionManager.KEY_SMALLNATIVE_BTN_COLOR,
                SessionManager.KEY_SMALLNATIVE_BTN_TEXT_COLOR,
                SessionManager.KEY_SMALLNATIVE_HEADLINE_COLOR,
                SessionManager.KEY_SMALLNATIVE_BODY_COLOR,
                SessionManager.KEY_BIGNATIVE_BG_COLOR_DARK,
                SessionManager.KEY_BIGNATIVE_BTN_COLOR_DARK,
                SessionManager.KEY_BIGNATIVE_BTN_TEXT_COLOR_DARK,
                SessionManager.KEY_BIGNATIVE_HEADLINE_COLOR_DARK,
                SessionManager.KEY_BIGNATIVE_BODY_COLOR_DARK,
                SessionManager.KEY_SMALLNATIVE_BG_COLOR_DARK,
                SessionManager.KEY_SMALLNATIVE_BTN_COLOR_DARK,
                SessionManager.KEY_SMALLNATIVE_BTN_TEXT_COLOR_DARK,
                SessionManager.KEY_SMALLNATIVE_HEADLINE_COLOR_DARK,
                SessionManager.KEY_SMALLNATIVE_BODY_COLOR_DARK
        };
        for (String colorKey : colorKeys) {
            putStringIfPresent(json, editor, colorKey, colorKey);
        }

        // 8. Save ALL host keys: scalars + arrays (btn1, custom lists, …).
        // Nested JSONObject skipped. Known SDK arrays also re-saved under same JSON key name.
        Iterator<String> keys = json.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (key == null || json.isNull(key)) {
                continue;
            }
            Object val = json.opt(key);
            if (val instanceof JSONObject) {
                continue;
            }
            if (val instanceof JSONArray) {
                editor.putString(key, ((JSONArray) val).toString());
                continue;
            }
            SessionManager.saveJsonScalar(editor, key, val);
        }

        // commit so Splash can read adsonsplash / unit IDs immediately after parse
        editor.commit();
        // Soft update: mark pending when remote version ≠ installed (worker + splash API)
        Helpers.SoftUpdateHelper.markPendingIfNeeded(context);
        // Re-arm worker with latest workertime (CLAMP if default 60 was set before API)
        AdConfigWorker.scheduleNextSync(context, false);
        // Publish/remove dynamic Uninstall shortcut immediately after server flag save
        UninstallShortcutHelper.apply(context);
        // Warm fullscreen pools + shared big/small native preload (not splash-only)
        FullScreenAdPreloader.preloadAll(context);
        ParallelPriorityPreloadNativeManager.preloadIfConfigured(context);
        // Pause/resume AppOpen units (onpauseappopen / onpauseappopen2)
        AppOpenManager.preloadAfterConfig(context);
    }

    private static boolean matchesDynamicPrefix(String key) {
        return key.startsWith("admob")
                || key.startsWith("adx")
                || key.startsWith("fb")
                || key.startsWith("bignative_")
                || key.startsWith("need_")
                || key.startsWith("smallnative_")
                || key.startsWith("smallnativeshow_")
                || key.startsWith("inlineposition_")
                || key.startsWith("inlineadsshow_")
                || key.startsWith("showbanner");
    }

    private static void putBoolIfPresent(JSONObject json, SharedPreferences.Editor editor, String prefKey, String jsonKey) {
        if (json.has(jsonKey) && !json.isNull(jsonKey)) {
            editor.putBoolean(prefKey, AdUtils.optBooleanFallback(json, false, jsonKey));
        }
    }

    private static void putBoolFallbackIfPresent(JSONObject json, SharedPreferences.Editor editor, String prefKey, String... keys) {
        for (String k : keys) {
            if (json.has(k) && !json.isNull(k)) {
                editor.putBoolean(prefKey, AdUtils.optBooleanFallback(json, false, keys));
                return;
            }
        }
    }

    private static void putIntIfPresent(JSONObject json, SharedPreferences.Editor editor, String prefKey, String jsonKey) {
        if (json.has(jsonKey) && !json.isNull(jsonKey)) {
            editor.putInt(prefKey, AdUtils.optIntFallback(json, 0, jsonKey));
        }
    }

    private static void putIntFallbackIfPresent(JSONObject json, SharedPreferences.Editor editor, String prefKey, String... keys) {
        for (String k : keys) {
            if (json.has(k) && !json.isNull(k)) {
                editor.putInt(prefKey, AdUtils.optIntFallback(json, 0, keys));
                return;
            }
        }
    }

    private static void putStringIfPresent(JSONObject json, SharedPreferences.Editor editor, String prefKey, String jsonKey) {
        if (json.has(jsonKey) && !json.isNull(jsonKey)) {
            String value = AdUtils.optStringFallback(json, "", jsonKey);
            editor.putString(prefKey, value);
        }
    }

    private static void putStringFallbackIfPresent(JSONObject json, SharedPreferences.Editor editor, String prefKey, String... keys) {
        for (String k : keys) {
            if (json.has(k) && !json.isNull(k)) {
                editor.putString(prefKey, AdUtils.optStringFallback(json, "", keys));
                return;
            }
        }
    }

    private static void putArrayIfPresent(JSONObject json, SharedPreferences.Editor editor, String prefKey, String... keys) {
        for (String k : keys) {
            if (json.has(k) && !json.isNull(k)) {
                String value = AdUtils.readJsonArrayAsString(json, keys);
                editor.putString(prefKey, value);
                return;
            }
        }
    }
}
