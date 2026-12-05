package Helpers;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.provider.Settings;

import AdsClass.SmartAdsConfig;

/**
 * Init-time developer-options / VPN probes used to force organic (non-campaign) API.
 * Toggles come from {@link SmartAdsConfig} (host app) — not from PHP.
 */
public final class DeviceCheckHelper {

    private DeviceCheckHelper() {
    }

    /** Developer options screen enabled. */
    public static boolean isDeveloperModeEnabled(Context context) {
        if (context == null) {
            return false;
        }
        try {
            return Settings.Global.getInt(
                    context.getContentResolver(),
                    Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                    0) == 1;
        } catch (Exception e) {
            return false;
        }
    }

    /** Active VPN transport on any network. */
    public static boolean isVpnConnected(Context context) {
        if (context == null) {
            return false;
        }
        try {
            ConnectivityManager cm =
                    (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            Network[] networks = cm.getAllNetworks();
            if (networks == null) {
                return false;
            }
            for (Network network : networks) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /**
     * When host enables {@link SmartAdsConfig#setOnCheckDeveloper(boolean)} /
     * {@link SmartAdsConfig#setOnCheckVPNConnected(boolean)}, force organic API
     * if that condition is active — even for marketing installs.
     */
    public static boolean shouldForceOrganicApi(Context context) {
        if (context == null) {
            return false;
        }
        SmartAdsConfig config = SmartAdsConfig.getInstance();
        if (config.isOnCheckDeveloper() && isDeveloperModeEnabled(context)) {
            AdUtils.logD("Force organic API: developer options on");
            return true;
        }
        if (config.isOnCheckVPNConnected() && isVpnConnected(context)) {
            AdUtils.logD("Force organic API: VPN connected");
            return true;
        }
        return false;
    }
}
