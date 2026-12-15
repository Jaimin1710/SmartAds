package Helpers;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import AdsClass.SmartAdsConfig;
import Models.AdUnitEcpmItem;
import Models.AdsConfigModel;

/**
 * Single source of truth for reading and writing SmartAds config, counters, and state
 * inside SharedPreferences("mysession"). All readers safely coerce mixed JSON/pref types
 * to prevent ClassCastException across dynamic server updates.
 */
public final class SessionManager {

    public static final String PREF_NAME = "mysession";
    public static final String PREF_UTM_DATA = "utmdata";
    public static final String KEY_IS_INSTALL = "isinstall";
    public static final String KEY_CACHED_ADS_CONFIG = "cached_ads_config";
    public static final String KEY_SPLASH_FIRST_TIME_DONE = "splash_first_time_done";
    public static final String KEY_IS_FIRST_APP_LAUNCH = "is_first_app_launch";
    public static final String KEY_M1_TIME = "m1time";
    public static final String KEY_INSTALL_TIMESTAMP = "app_first_install_time";
    public static final String KEY_REFERRER_CHECKED = "install_referrer_checked";
    public static final String KEY_PERMISSION_DONE = "permission_flow_done";
    public static final String KEY_LANGUAGE_DONE = "language_flow_done";
    public static final String KEY_APP_LOCK_ENABLED = "app_lock_enabled";
    public static final String KEY_APP_LOCK_UNLOCKED = "app_lock_unlocked";

    // Routing, app features, update & worker keys
    public static final String KEY_UNINSTALL_SHORTCUT = "uninstall_shortcut";
    public static final String KEY_VERSION = "version";
    public static final String KEY_IS_ON_UPDATE = "isonupdate";
    public static final String KEY_UPDATE_LINK = "updatelink";
    /** Set after worker/API parse when remote version ≠ app — SoftUpdate shows on next resume/splash. */
    public static final String KEY_SOFT_UPDATE_PENDING = "soft_update_pending";
    public static final String KEY_PRIVACY = "privacy";
    public static final String KEY_WORKER_TIME = "workertime";
    /** Wall-clock millis when AdConfigWorker should next run (survives reopen; not reset on KEEP). */
    public static final String KEY_WORKER_NEXT_AT = "worker_next_at";

    // Facebook SDK & Parallel Queue Config
    public static final String KEY_FB_ID = "fbid";
    public static final String KEY_FB_CLIENT = "fbclient";

    // Splash & Global Ad Toggles, Timers, Counters & Affiliate
    public static final String KEY_ADS_ON_SPLASH = "adsonsplash";
    public static final String KEY_SPLASH_1_TIME = "splash1time";
    public static final String KEY_SPLASH_ALL_TIME = "splashAllTime";
    public static final String KEY_INTER_ON_SPLASH = "interonsplash";
    public static final String KEY_ON_BACK = "onback";
    public static final String KEY_ON_RESUME = "onresume";
    public static final String KEY_INTER_CNT = "intercnt";
    public static final String KEY_B_CNT = "bcnt";
    public static final String KEY_Q_INTER_CNT = "qintercnt";
    public static final String KEY_Q_BACK_CNT = "qbackcnt";
    public static final String KEY_PAUSE_CNT = "pausecnt";
    public static final String KEY_FULLSCREEN_ON_TIME = "fullscreenontime";
    public static final String KEY_FULLSCREEN_TIME = "fullscreentime";
    public static final String KEY_SHOW_AD_DIALOG = "showadDialog";
    public static final String KEY_TIME_SHOW_AD = "timeshowad";
    public static final String KEY_EXTRA_AD = "extraad";
    public static final String KEY_EXTRA_TIME = "extratime";
    public static final String KEY_EXTRA_ADS_TIMER = "extraadstimer";
    public static final String KEY_POSTCALL_TIMER = "postcalltimer";
    public static final String KEY_CLOSE_NTV = "closentv";
    public static final String KEY_NT_TIME = "nttime";
    public static final String KEY_NT_DIALOG = "ntdialog";
    public static final String KEY_NT_TEXT = "nttext";
    public static final String KEY_CLOSE_SEC = "closesec";
    public static final String KEY_NEED_PRELOAD_NTV = "needPreloadntv";
    public static final String KEY_PRELOAD_BIG_NTV = "preloadBigNtv";
    public static final String KEY_IS_NTV_IMG = "isntvimg";
    public static final String KEY_IS_CUSTOM_TAB_EXTRA_ADS = "iscustomtabextraads";
    public static final String KEY_AFFILIATE_AD_LINK = "affilateadlink";

    // Priority & Fail-Fallback Integer Arrays
    public static final String KEY_NEW_FULL_SCREEN_AD_PRIORITY = "newFullScreenAdPriority";
    public static final String KEY_BANNER_PRIORITY = "bannerPriority";
    public static final String KEY_BANNER_FAIL_PRIORITY = "bannerFailPriority";
    public static final String KEY_SMALL_NATIVE_PRIORITY = "smallNativePriority";
    public static final String KEY_SMALL_NATIVE_FAIL_PRIORITY = "smallNativeFailPriority";
    public static final String KEY_BIG_NATIVE_PRIORITY = "bigNativePriority";
    public static final String KEY_BIG_NATIVE_FAIL_PRIORITY = "bigNativeFailPriority";
    public static final String KEY_INTERSTITIAL_PRIORITY = "interstitialPriority";
    public static final String KEY_INTERSTITIAL_FAIL_PRIORITY = "interstitialFailPriority";
    public static final String KEY_REWARDED_PRIORITY = "rewardedPriority";
    public static final String KEY_REWARDED_FAIL_PRIORITY = "rewardedFailPriority";
    public static final String KEY_APP_OPEN_PRIORITY = "appOpenPriority";
    public static final String KEY_APP_OPEN_FAIL_PRIORITY = "appOpenFailPriority";
    public static final String KEY_EXTRA_ADS_PRIORITY = "extraadsPriority";
    public static final String KEY_POSTCALL_PRIORITY = "postcall_priority";
    public static final String KEY_POSTCALL_BANNER_PRIORITY = "postcall_banner_priority";
    public static final String KEY_POSTCALL_BIGNATIVE_PRIORITY = "postcall_bignative_priority";
    public static final String KEY_UNINSTALL_NATIVE_PRIORITY = "uninstall_native_priority";
    public static final String KEY_UNINSTALL_NATIVE_FAIL_PRIORITY = "uninstall_native_fail_priority";
    public static final String KEY_UNINSTALL_INTER_PRIORITY = "uninstall_inter_priority";
    public static final String KEY_UNINSTALL_INTER_FAIL_PRIORITY = "uninstall_inter_fail_priority";
    public static final String KEY_UNINSTALL_INTER_ON_SPLASH = "uninstall_interonsplash";

    // Ad Unit Arrays
    public static final String KEY_PRELOAD_INTER_AD_UNITS = "preLoadInterAdUnits";
    public static final String KEY_PRELOAD_APPOPEN_AD_UNITS = "preLoadAppOpenAdUnits";
    public static final String KEY_FULL_NATIVE_ADS = "fullnativeads";
    public static final String KEY_PRELOAD_NATIVE_ADS = "preloadnativeads";
    public static final String KEY_AFFILIATE_LOGO = "affilateadlogo";
    public static final String KEY_AFFILIATE_HEADLINE = "affilateadheadline";
    public static final String KEY_AFFILIATE_SUBTEXT = "affilateadsubtext";
    public static final String KEY_AFFILIATE_BUTTON = "affilateadbutton";
    public static final String KEY_QUREKA_LINKS = "qurekalinks";
    public static final String KEY_NTV_IMAGE_LIST = "ntvimageList";

    // Single Unit Keys
    public static final String KEY_ON_PAUSE_APP_OPEN = "onpauseappopen";
    public static final String KEY_ON_PAUSE_APP_OPEN_2 = "onpauseappopen2";
    public static final String KEY_ADMOB_INTER = "admobintertitial";
    public static final String KEY_ADX_INTER = "adxintertitial";
    public static final String KEY_FB_INTER = "fbintertitial";
    public static final String KEY_ADX_APPOPEN = "adxappopen";
    public static final String KEY_ADMOB_APPOPEN = "admobappopen";
    public static final String KEY_ADMOB_REWARD = "admobreward";
    public static final String KEY_ADX_REWARD = "adxreward";
    public static final String KEY_FB_REWARD = "fbreward";
    public static final String KEY_ADMOB_BANNER = "admobbanner";
    public static final String KEY_ADX_BANNER = "adxbanner";
    public static final String KEY_FB_BANNER = "fbbanner";
    public static final String KEY_ADMOB_ADAPTIVE_BANNER = "admobadaptivebanner";
    public static final String KEY_ADX_ADAPTIVE_BANNER = "adxadaptivebanner";
    public static final String KEY_ADMOB_NATIVE = "admobnative";
    public static final String KEY_ADX_NATIVE = "adxnative";
    public static final String KEY_FB_NATIVE = "fbnative";
    public static final String KEY_ADMOB_SMALL_NATIVE = "admobsmallnative";
    public static final String KEY_ADX_SMALL_NATIVE = "adxsmallnative";
    public static final String KEY_FB_SMALL_NATIVE = "fbsmallnative";
    public static final String KEY_ADMOB_BIG_NATIVE_LANGUAGE = "admobbignative_langauge";
    public static final String KEY_ADX_BIG_NATIVE_LANGUAGE = "adxbignative_langauge";
    public static final String KEY_FB_BIG_NATIVE_LANGUAGE = "fbbignative_langauge";
    public static final String KEY_POSTCALL_ADMOB_BANNER = "postcall_admobbanner";
    public static final String KEY_POSTCALL_ADX_BANNER = "postcall_adxbanner";
    public static final String KEY_POSTCALL_FB_BANNER = "postcall_fbbanner";
    public static final String KEY_POSTCALL_ADMOB_BIGNATIVE = "postcall_admob_bignative";
    public static final String KEY_POSTCALL_ADX_BIGNATIVE = "postcall_adx_bignative";
    public static final String KEY_POSTCALL_FB_BIGNATIVE = "postcall_fb_bignative";

    // Native styling keys
    public static final String KEY_BIGNATIVE_BG_COLOR = "bignative_backgroundcolor";
    public static final String KEY_BIGNATIVE_BTN_COLOR = "bignative_btncolor";
    public static final String KEY_BIGNATIVE_BTN_TEXT_COLOR = "bignative_btntextcolor";
    public static final String KEY_BIGNATIVE_HEADLINE_COLOR = "bignative_headlinecolor";
    public static final String KEY_BIGNATIVE_BODY_COLOR = "bignative_bodylinecolor";

    public static final String KEY_SMALLNATIVE_BG_COLOR = "smallnative_backgroundcolor";
    public static final String KEY_SMALLNATIVE_BTN_COLOR = "smallnative_btncolor";
    public static final String KEY_SMALLNATIVE_BTN_TEXT_COLOR = "smallnative_btntextcolor";
    public static final String KEY_SMALLNATIVE_HEADLINE_COLOR = "smallnative_headlinecolor";
    public static final String KEY_SMALLNATIVE_BODY_COLOR = "smallnative_bodylinecolor";

    // Dark-mode native styling (used when SmartAdsConfig.isHaveDarkMode() + night UI)
    public static final String KEY_BIGNATIVE_BG_COLOR_DARK = "bignative_backgroundcolor_dark";
    public static final String KEY_BIGNATIVE_BTN_COLOR_DARK = "bignative_btncolor_dark";
    public static final String KEY_BIGNATIVE_BTN_TEXT_COLOR_DARK = "bignative_btntextcolor_dark";
    public static final String KEY_BIGNATIVE_HEADLINE_COLOR_DARK = "bignative_headlinecolor_dark";
    public static final String KEY_BIGNATIVE_BODY_COLOR_DARK = "bignative_bodylinecolor_dark";
    public static final String KEY_SMALLNATIVE_BG_COLOR_DARK = "smallnative_backgroundcolor_dark";
    public static final String KEY_SMALLNATIVE_BTN_COLOR_DARK = "smallnative_btncolor_dark";
    public static final String KEY_SMALLNATIVE_BTN_TEXT_COLOR_DARK = "smallnative_btntextcolor_dark";
    public static final String KEY_SMALLNATIVE_HEADLINE_COLOR_DARK = "smallnative_headlinecolor_dark";
    public static final String KEY_SMALLNATIVE_BODY_COLOR_DARK = "smallnative_bodylinecolor_dark";

    private SessionManager() {
    }

    /**
     * Native color from PHP: light keys by default; if {@code setHaveDarkMode(true)} and UI is night,
     * prefer {@code lightKey + "_dark"} when non-empty, else fall back to light.
     */
    public static String getNativeThemeColor(Context context, String lightKey, String defaultHex) {
        if (context == null || TextUtils.isEmpty(lightKey)) {
            return defaultHex != null ? defaultHex : "";
        }
        if (AdsClass.SmartAdsConfig.getInstance().isHaveDarkMode() && isNightModeUi(context)) {
            String darkVal = getString(context, lightKey + "_dark", "");
            if (!TextUtils.isEmpty(darkVal)) {
                return darkVal;
            }
        }
        String lightVal = getString(context, lightKey, "");
        if (!TextUtils.isEmpty(lightVal)) {
            return lightVal;
        }
        return defaultHex != null ? defaultHex : "";
    }

    public static boolean isNightModeUi(Context context) {
        if (context == null) {
            return false;
        }
        int night = context.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return night == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    public static SharedPreferences getPrefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static SharedPreferences.Editor getEditor(Context context) {
        return getPrefs(context).edit();
    }

    public static void putString(Context context, String key, String value) {
        getEditor(context).putString(key, value == null ? "" : value).apply();
    }

    public static void putBoolean(Context context, String key, boolean value) {
        getEditor(context).putBoolean(key, value).apply();
    }

    public static void putInt(Context context, String key, int value) {
        getEditor(context).putInt(key, value).apply();
    }

    public static void putLong(Context context, String key, long value) {
        getEditor(context).putLong(key, value).apply();
    }

    public static boolean contains(Context context, String key) {
        return getPrefs(context).contains(key);
    }

    public static String getString(Context context, String key, String defaultValue) {
        Object val = getPrefs(context).getAll().get(key);
        if (val == null) {
            return defaultValue;
        }
        if (val instanceof String) {
            return (String) val;
        }
        if (val instanceof Boolean) {
            return ((Boolean) val) ? "1" : "0";
        }
        return String.valueOf(val);
    }

    public static boolean getBoolean(Context context, String key, boolean defaultValue) {
        Object val = getPrefs(context).getAll().get(key);
        if (val == null) {
            return defaultValue;
        }
        if (val instanceof Boolean) {
            return (Boolean) val;
        }
        if (val instanceof Number) {
            return ((Number) val).intValue() != 0;
        }
        if (val instanceof String) {
            String s = ((String) val).trim();
            if ("1".equals(s) || "true".equalsIgnoreCase(s) || "yes".equalsIgnoreCase(s)) {
                return true;
            }
            if ("0".equals(s) || "false".equalsIgnoreCase(s) || "no".equalsIgnoreCase(s) || s.isEmpty()) {
                return false;
            }
        }
        return defaultValue;
    }

    public static int getInt(Context context, String key, int defaultValue) {
        Object val = getPrefs(context).getAll().get(key);
        if (val == null) {
            return defaultValue;
        }
        if (val instanceof Number) {
            return ((Number) val).intValue();
        }
        if (val instanceof Boolean) {
            return ((Boolean) val) ? 1 : 0;
        }
        if (val instanceof String) {
            try {
                String s = ((String) val).trim();
                if (s.isEmpty()) {
                    return defaultValue;
                }
                return Integer.parseInt(s);
            } catch (NumberFormatException ignored) {
            }
        }
        return defaultValue;
    }

    public static long getLong(Context context, String key, long defaultValue) {
        Object val = getPrefs(context).getAll().get(key);
        if (val == null) {
            return defaultValue;
        }
        if (val instanceof Number) {
            return ((Number) val).longValue();
        }
        if (val instanceof Boolean) {
            return ((Boolean) val) ? 1L : 0L;
        }
        if (val instanceof String) {
            try {
                String s = ((String) val).trim();
                if (s.isEmpty()) {
                    return defaultValue;
                }
                return Long.parseLong(s);
            } catch (NumberFormatException ignored) {
            }
        }
        return defaultValue;
    }

    public static List<Integer> getIntList(Context context, String key) {
        List<Integer> list = new ArrayList<>();
        String raw = getString(context, key, "");
        if (TextUtils.isEmpty(raw)) {
            return list;
        }
        try {
            if (raw.trim().startsWith("[")) {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    list.add(array.optInt(i));
                }
                return list;
            }
        } catch (Exception ignored) {
        }
        String[] parts = raw.split(",");
        for (String part : parts) {
            try {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    list.add(Integer.parseInt(trimmed));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return list;
    }

    public static List<String> getStringList(Context context, String key) {
        List<String> list = new ArrayList<>();
        String raw = getString(context, key, "");
        if (TextUtils.isEmpty(raw)) {
            return list;
        }
        try {
            if (raw.trim().startsWith("[")) {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    String item = array.optString(i, "").trim();
                    if (!item.isEmpty()) {
                        list.add(item);
                    }
                }
                return list;
            }
        } catch (Exception ignored) {
        }
        String[] parts = raw.split(",");
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                list.add(trimmed);
            }
        }
        return list;
    }

    public static List<AdUnitEcpmItem> getEcpmItems(Context context, String key) {
        return AdUtils.parseEcpmItems(getString(context, key, ""));
    }

    /**
     * Resolves a screen-specific ad unit ID via FrameLayout tag (e.g., admobsmallnative_recent)
     * and falls back to the base unit key (e.g., admobsmallnative).
     */
    public static String resolveAdUnitForTag(Context context, String baseKey, String screenTag) {
        if (!TextUtils.isEmpty(screenTag)) {
            String cleanTag = screenTag.trim();
            String tagged = getString(context, baseKey + "_" + cleanTag, "");
            if (isValidUnitId(tagged)) {
                return tagged;
            }
            String lowerTagged = getString(context, baseKey + "_" + cleanTag.toLowerCase(), "");
            if (isValidUnitId(lowerTagged)) {
                return lowerTagged;
            }
            // Support spelling alias for language/langauge
            if ("language".equalsIgnoreCase(cleanTag)) {
                String typoAlias = getString(context, baseKey + "_langauge", "");
                if (isValidUnitId(typoAlias)) {
                    return typoAlias;
                }
            }
        }
        String base = getString(context, baseKey, "");
        return isValidUnitId(base) ? base : "";
    }

    /** Google AdMob sample / demo publisher — blocked unless host opts in. */
    private static final String GOOGLE_SAMPLE_PUBLISHER = "ca-app-pub-3940256099942544";

    public static boolean isValidUnitId(String value) {
        if (value == null) {
            return false;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()
                || "0".equals(trimmed)
                || "false".equalsIgnoreCase(trimmed)
                || "null".equalsIgnoreCase(trimmed)) {
            return false;
        }
        // Reject Google sample units (leftover PHP/cache) unless demo host allows them.
        if (trimmed.startsWith(GOOGLE_SAMPLE_PUBLISHER)
                && !SmartAdsConfig.getInstance().isAllowGoogleSampleAdUnits()) {
            return false;
        }
        return true;
    }

    public static boolean isScreenBannerEnabled(Context context, String screenTag) {
        if (TextUtils.isEmpty(screenTag)) {
            return true;
        }
        String keyExact = "showbanner" + screenTag;
        if (contains(context, keyExact)) {
            return getBoolean(context, keyExact, true);
        }
        String keyUnder = "showbanner_" + screenTag.toLowerCase();
        if (contains(context, keyUnder)) {
            return getBoolean(context, keyUnder, true);
        }
        return true;
    }

    public static boolean isScreenSmallNativeEnabled(Context context, String screenTag) {
        if (TextUtils.isEmpty(screenTag)) {
            return true;
        }
        String lower = screenTag.toLowerCase();
        String[] candidateKeys = new String[]{
                "smallnativeshow_" + lower,
                "need_inline_in_" + lower,
                "inlineadsshow_" + lower,
                "smallnativeshow_" + screenTag,
                "need_inline_in_" + screenTag,
                "inlineadsshow_" + screenTag
        };
        for (String key : candidateKeys) {
            if (contains(context, key)) {
                return getBoolean(context, key, true);
            }
        }
        return true;
    }

    public static boolean isScreenBigNativeEnabled(Context context, String screenTag) {
        if (TextUtils.isEmpty(screenTag)) {
            return true;
        }
        String lower = screenTag.toLowerCase();
        String[] candidateKeys = new String[]{
                "bignative_" + lower,
                "bignative_" + screenTag
        };
        for (String key : candidateKeys) {
            if (contains(context, key)) {
                return getBoolean(context, key, true);
            }
        }
        return true;
    }

    public static int getScreenInlinePosition(Context context, String screenTag, int defaultPosition) {
        if (TextUtils.isEmpty(screenTag)) {
            return defaultPosition;
        }
        String lower = screenTag.toLowerCase();
        String[] candidateKeys = new String[]{
                "inlineposition_" + lower,
                "inlineposition_" + screenTag
        };
        for (String key : candidateKeys) {
            if (contains(context, key)) {
                return getInt(context, key, defaultPosition);
            }
        }
        return defaultPosition;
    }

    public static AdsConfigModel getConfigSnapshot(Context context) {
        AdsConfigModel model = new AdsConfigModel();
        model.uninstallShortcut = getBoolean(context, KEY_UNINSTALL_SHORTCUT, false);
        model.version = getString(context, KEY_VERSION, "");
        model.isOnUpdate = getBoolean(context, KEY_IS_ON_UPDATE, false);
        model.updateLink = getString(context, KEY_UPDATE_LINK, "");
        model.privacyUrl = getString(context, KEY_PRIVACY, "");
        model.workerTimeMinutes = getInt(context, KEY_WORKER_TIME, 60);
        model.fbId = getString(context, KEY_FB_ID, "");
        model.fbClientToken = getString(context, KEY_FB_CLIENT, "");
        model.adsOnSplash = getBoolean(context, KEY_ADS_ON_SPLASH, true);
        model.splash1Time = getBoolean(context, KEY_SPLASH_1_TIME, false);
        model.splashAllTime = getBoolean(context, KEY_SPLASH_ALL_TIME, true);
        model.interOnSplash = getBoolean(context, KEY_INTER_ON_SPLASH, true);
        model.onBack = getBoolean(context, KEY_ON_BACK, true);
        model.onResume = getBoolean(context, KEY_ON_RESUME, true);
        return model;
    }

    /**
     * Save any dynamic JSON scalar value cleanly without throwing on mixed boolean/number/string inputs.
     */
    public static void saveJsonScalar(SharedPreferences.Editor editor, String key, Object val) {
        if (val == null || org.json.JSONObject.NULL.equals(val)) {
            return;
        }
        if (val instanceof Boolean) {
            editor.putBoolean(key, (Boolean) val);
        } else if (val instanceof Integer) {
            editor.putInt(key, (Integer) val);
        } else if (val instanceof Long) {
            long l = (Long) val;
            if (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
                editor.putInt(key, (int) l);
            } else {
                editor.putLong(key, l);
            }
        } else if (val instanceof Number) {
            editor.putString(key, String.valueOf(val));
        } else {
            String s = String.valueOf(val).trim();
            if ("true".equalsIgnoreCase(s)) {
                editor.putBoolean(key, true);
            } else if ("false".equalsIgnoreCase(s)) {
                editor.putBoolean(key, false);
            } else if (("1".equals(s) || "0".equals(s)) && isLikelyToggleKey(key)) {
                editor.putBoolean(key, "1".equals(s));
            } else {
                editor.putString(key, s);
            }
        }
    }

    private static boolean isLikelyToggleKey(String key) {
        if (key == null) {
            return false;
        }
        String lower = key.toLowerCase();
        if (lower.contains("color") || lower.contains("position") || lower.contains("cnt") || lower.contains("time")
                || lower.contains("fbid") || lower.contains("fbclient") || lower.contains("version")) {
            return false;
        }
        return lower.startsWith("need_")
                || lower.startsWith("smallnativeshow_")
                || lower.startsWith("inlineadsshow_")
                || lower.startsWith("showbanner")
                || lower.startsWith("bignative_")
                || lower.startsWith("is")
                || lower.startsWith("on")
                || lower.startsWith("ads");
    }

    public static Map<String, ?> getAll(Context context) {
        return getPrefs(context).getAll();
    }
}
