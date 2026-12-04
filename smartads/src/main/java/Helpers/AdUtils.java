package Helpers;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import AdsClass.SmartAdsConfig;
import Models.AdUnitEcpmItem;

/**
 * Shared utility helpers for network checks, JSON parsing, activity lifecycle validation,
 * immersive flags, manifest metadata lookup, and safe color parsing.
 */
public final class AdUtils {

    private static final String TAG = "SmartAds";

    private AdUtils() {
    }

    public static void logD(String msg) {
        if (SmartAdsConfig.getInstance().isDebugLogging()) {
            Log.d(TAG, msg);
        }
    }

    public static void logE(String msg, Throwable tr) {
        Log.e(TAG, msg, tr);
    }

    public static boolean isActivityValid(Activity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    public static boolean isNetworkAvailable(Context context) {
        if (context == null) {
            return false;
        }
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getApplicationContext()
                    .getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            Network network = cm.getActiveNetwork();
            if (network == null) {
                return false;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            return caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN));
        } catch (Exception e) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    public static void applyFullscreenImmersiveFlags(Activity activity) {
        if (!isActivityValid(activity) || activity.getWindow() == null) {
            return;
        }
        // API 30+: getInsetsController() NPEs if DecorView not created yet
        ensureDecorView(activity);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.getWindow().setDecorFitsSystemWindows(false);
                WindowInsetsController controller = activity.getWindow().getInsetsController();
                if (controller != null) {
                    controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    controller.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                activity.getWindow().setFlags(
                        WindowManager.LayoutParams.FLAG_FULLSCREEN,
                        WindowManager.LayoutParams.FLAG_FULLSCREEN);
                View decorView = activity.getWindow().getDecorView();
                if (decorView != null) {
                    decorView.setSystemUiVisibility(
                            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                }
            }
        } catch (Throwable t) {
            logE("applyFullscreenImmersiveFlags failed", t);
        }
    }

    /** Forces PhoneWindow DecorView creation before InsetsController access. */
    public static void ensureDecorView(Activity activity) {
        if (!isActivityValid(activity) || activity.getWindow() == null) {
            return;
        }
        try {
            activity.getWindow().getDecorView();
        } catch (Throwable ignored) {
        }
    }

    /**
     * Uninstall screens: keep top notification/status bar visible, hide only bottom nav bar.
     */
    @SuppressWarnings("deprecation")
    public static void applyHideNavigationBarKeepStatusBar(Activity activity) {
        if (!isActivityValid(activity) || activity.getWindow() == null) {
            return;
        }
        ensureDecorView(activity);
        activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.getWindow().setDecorFitsSystemWindows(true);
                WindowInsetsController controller = activity.getWindow().getInsetsController();
                if (controller != null) {
                    controller.show(WindowInsets.Type.statusBars());
                    controller.hide(WindowInsets.Type.navigationBars());
                    controller.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                View decorView = activity.getWindow().getDecorView();
                if (decorView != null) {
                    decorView.setSystemUiVisibility(
                            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                }
            }
        } catch (Throwable t) {
            logE("applyHideNavigationBarKeepStatusBar failed", t);
        }
    }

    public static int parseColorSafe(String hexColor, int fallbackColor) {
        if (TextUtils.isEmpty(hexColor)) {
            return fallbackColor;
        }
        try {
            String normalized = hexColor.trim();
            if (!normalized.startsWith("#")) {
                normalized = "#" + normalized;
            }
            return Color.parseColor(normalized);
        } catch (Exception e) {
            return fallbackColor;
        }
    }

    public static String optStringFallback(JSONObject json, String defaultValue, String... keys) {
        if (json == null || keys == null) {
            return defaultValue;
        }
        for (String key : keys) {
            if (json.has(key) && !json.isNull(key)) {
                Object val = json.opt(key);
                if (val != null) {
                    String s = String.valueOf(val).trim();
                    if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) {
                        return s;
                    }
                }
            }
        }
        return defaultValue;
    }

    public static boolean optBooleanFallback(JSONObject json, boolean defaultValue, String... keys) {
        if (json == null || keys == null) {
            return defaultValue;
        }
        for (String key : keys) {
            if (json.has(key) && !json.isNull(key)) {
                Object val = json.opt(key);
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
                    if ("0".equals(s) || "false".equalsIgnoreCase(s) || "no".equalsIgnoreCase(s)) {
                        return false;
                    }
                }
            }
        }
        return defaultValue;
    }

    public static int optIntFallback(JSONObject json, int defaultValue, String... keys) {
        if (json == null || keys == null) {
            return defaultValue;
        }
        for (String key : keys) {
            if (json.has(key) && !json.isNull(key)) {
                Object val = json.opt(key);
                if (val instanceof Number) {
                    return ((Number) val).intValue();
                }
                if (val instanceof Boolean) {
                    return ((Boolean) val) ? 1 : 0;
                }
                if (val instanceof String) {
                    try {
                        String s = ((String) val).trim();
                        if (!s.isEmpty()) {
                            return Integer.parseInt(s);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return defaultValue;
    }

    public static String readJsonArrayAsString(JSONObject json, String... keys) {
        if (json == null || keys == null) {
            return "";
        }
        for (String key : keys) {
            if (!json.has(key) || json.isNull(key)) {
                continue;
            }
            JSONArray array = json.optJSONArray(key);
            if (array != null) {
                return array.toString();
            }
            String s = json.optString(key, "").trim();
            if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) {
                return s;
            }
        }
        return "";
    }

    /**
     * Parses parallel ad unit arrays supporting plain strings ("unitId"),
     * delimited scores ("unitId|ecpm" or "unitId:ecpm"), or objects ({"adUnitId":"...","ecpm":...}).
     * Sorted highest eCPM first.
     */
    public static List<AdUnitEcpmItem> parseEcpmItems(String raw) {
        List<AdUnitEcpmItem> items = new ArrayList<>();
        if (TextUtils.isEmpty(raw)) {
            return items;
        }
        try {
            if (raw.trim().startsWith("[")) {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    Object entry = array.opt(i);
                    AdUnitEcpmItem parsed = parseSingleEcpmEntry(entry, i);
                    if (parsed != null) {
                        items.add(parsed);
                    }
                }
            } else {
                String[] parts = raw.split(",");
                for (int i = 0; i < parts.length; i++) {
                    AdUnitEcpmItem parsed = parseSingleEcpmEntry(parts[i], i);
                    if (parsed != null) {
                        items.add(parsed);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        Collections.sort(items);
        return items;
    }

    private static AdUnitEcpmItem parseSingleEcpmEntry(Object entry, int index) {
        if (entry == null || JSONObject.NULL.equals(entry)) {
            return null;
        }
        double syntheticEcpm = 100000.0 - index;
        if (entry instanceof JSONObject) {
            JSONObject obj = (JSONObject) entry;
            String id = optStringFallback(obj, "", "adUnitId", "unitId", "adunit", "id");
            if (!SessionManager.isValidUnitId(id)) {
                return null;
            }
            double ecpm = obj.has("ecpm") ? obj.optDouble("ecpm", syntheticEcpm) : syntheticEcpm;
            return new AdUnitEcpmItem(id, ecpm, index);
        }
        String raw = String.valueOf(entry).trim();
        if (!SessionManager.isValidUnitId(raw)) {
            return null;
        }
        if (raw.contains("|")) {
            String[] split = raw.split("\\|", 2);
            String id = split[0].trim();
            double ecpm = syntheticEcpm;
            try {
                ecpm = Double.parseDouble(split[1].trim());
            } catch (NumberFormatException ignored) {
            }
            return SessionManager.isValidUnitId(id) ? new AdUnitEcpmItem(id, ecpm, index) : null;
        }
        return new AdUnitEcpmItem(raw, syntheticEcpm, index);
    }

    public static String readManifestMetaData(Context context, String metaKey) {
        if (context == null || TextUtils.isEmpty(metaKey)) {
            return "";
        }
        try {
            ApplicationInfo ai = context.getPackageManager().getApplicationInfo(
                    context.getPackageName(), PackageManager.GET_META_DATA);
            Bundle meta = ai.metaData;
            if (meta != null && meta.containsKey(metaKey)) {
                Object value = meta.get(metaKey);
                return value != null ? String.valueOf(value).trim() : "";
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    public static int dpToPx(Context context, int dp) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }
}
