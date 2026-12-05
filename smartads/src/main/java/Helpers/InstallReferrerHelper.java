package Helpers;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.RemoteException;

import com.android.installreferrer.api.InstallReferrerClient;
import com.android.installreferrer.api.InstallReferrerStateListener;
import com.android.installreferrer.api.ReferrerDetails;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import AdsClass.SmartAdsConfig;

/**
 * Fetches Google Play Install Referrer metadata ("utmdata") and marks "isinstall" = true
 * whenever traffic matches paid campaign markers ("gclid", "facebook", "fbclid", "instagram").
 * Host can force a test string via {@link SmartAdsConfig#setUTMData(String)}.
 */
public final class InstallReferrerHelper {

    private static final long REFERRER_TIMEOUT_MS = 2500L;

    public interface OnReferrerResolvedListener {
        void onResolved(boolean isCampaignInstall, String utmData);
    }

    private InstallReferrerHelper() {
    }

    public static void init(Context context) {
        fetchInstallReferrer(context, null);
    }

    public static void fetchInstallReferrer(Context context, OnReferrerResolvedListener listener) {
        if (context == null) {
            if (listener != null) {
                listener.onResolved(false, "");
            }
            return;
        }
        final Context appContext = context.getApplicationContext();
        final Handler mainHandler = new Handler(Looper.getMainLooper());

        // Force UTM from SmartAdsConfig.setUTMData("...") — skip Play referrer (API test).
        if (SmartAdsConfig.getInstance().hasUtmDataOverride()) {
            String utmData = SmartAdsConfig.getInstance().getUtmDataOverride();
            boolean isCampaignInstall = isCampaignTraffic(utmData);
            SessionManager.getEditor(appContext)
                    .putString(SessionManager.PREF_UTM_DATA, utmData)
                    .putBoolean(SessionManager.KEY_IS_INSTALL, isCampaignInstall)
                    .putBoolean(SessionManager.KEY_REFERRER_CHECKED, true)
                    .apply();
            if (listener != null) {
                mainHandler.post(() -> listener.onResolved(isCampaignInstall, utmData));
            }
            return;
        }

        if (SessionManager.getBoolean(appContext, SessionManager.KEY_REFERRER_CHECKED, false)) {
            boolean cachedIsInstall = SessionManager.getBoolean(appContext, SessionManager.KEY_IS_INSTALL, false);
            String cachedUtm = SessionManager.getString(appContext, SessionManager.PREF_UTM_DATA, "");
            if (listener != null) {
                mainHandler.post(() ->
                        listener.onResolved(cachedIsInstall, cachedUtm));
            }
            return;
        }

        final AtomicBoolean completed = new AtomicBoolean(false);
        final InstallReferrerClient referrerClient;
        try {
            referrerClient = InstallReferrerClient.newBuilder(appContext).build();
        } catch (Exception e) {
            finishWithDefaults(appContext, completed, mainHandler, listener);
            return;
        }

        final Runnable timeoutTask = () -> {
            if (completed.compareAndSet(false, true)) {
                endConnectionSafe(referrerClient);
                boolean isInstall = SessionManager.getBoolean(appContext, SessionManager.KEY_IS_INSTALL, false);
                String utm = SessionManager.getString(appContext, SessionManager.PREF_UTM_DATA, "");
                if (listener != null) {
                    listener.onResolved(isInstall, utm);
                }
            }
        };
        mainHandler.postDelayed(timeoutTask, REFERRER_TIMEOUT_MS);

        try {
            referrerClient.startConnection(new InstallReferrerStateListener() {
                @Override
                public void onInstallReferrerSetupFinished(int responseCode) {
                    mainHandler.removeCallbacks(timeoutTask);
                    if (!completed.compareAndSet(false, true)) {
                        endConnectionSafe(referrerClient);
                        return;
                    }

                    String utmData = "";
                    boolean isCampaignInstall = false;
                    if (responseCode == InstallReferrerClient.InstallReferrerResponse.OK) {
                        try {
                            ReferrerDetails details = referrerClient.getInstallReferrer();
                            if (details != null && details.getInstallReferrer() != null) {
                                utmData = details.getInstallReferrer().trim();
                                isCampaignInstall = isCampaignTraffic(utmData);
                            }
                        } catch (RemoteException | SecurityException e) {
                            AdUtils.logE("Failed to read install referrer", e);
                        }
                    }

                    boolean definitiveResult =
                            responseCode == InstallReferrerClient.InstallReferrerResponse.OK
                                    || responseCode == InstallReferrerClient.InstallReferrerResponse.FEATURE_NOT_SUPPORTED
                                    || responseCode == InstallReferrerClient.InstallReferrerResponse.DEVELOPER_ERROR;

                    SessionManager.getEditor(appContext)
                            .putString(SessionManager.PREF_UTM_DATA, utmData)
                            .putBoolean(SessionManager.KEY_IS_INSTALL, isCampaignInstall)
                            .putBoolean(SessionManager.KEY_REFERRER_CHECKED, definitiveResult)
                            .apply();

                    endConnectionSafe(referrerClient);
                    final boolean finalInstall = isCampaignInstall;
                    final String finalUtm = utmData;
                    if (listener != null) {
                        mainHandler.post(() -> listener.onResolved(finalInstall, finalUtm));
                    }
                }

                @Override
                public void onInstallReferrerServiceDisconnected() {
                    mainHandler.removeCallbacks(timeoutTask);
                    if (completed.compareAndSet(false, true)) {
                        boolean isInstall = SessionManager.getBoolean(appContext, SessionManager.KEY_IS_INSTALL, false);
                        String utm = SessionManager.getString(appContext, SessionManager.PREF_UTM_DATA, "");
                        if (listener != null) {
                            mainHandler.post(() -> listener.onResolved(isInstall, utm));
                        }
                    }
                }
            });
        } catch (Exception e) {
            mainHandler.removeCallbacks(timeoutTask);
            endConnectionSafe(referrerClient);
            finishWithDefaults(appContext, completed, mainHandler, listener);
        }
    }

    public static boolean isCampaignTraffic(String utm) {
        if (utm == null || utm.isEmpty()) {
            return false;
        }
        String lower = utm.toLowerCase(Locale.US);
        return lower.contains("gclid")
                || lower.contains("facebook")
                || lower.contains("fbclid")
                || lower.contains("instagram");
    }

    private static void finishWithDefaults(
            Context appContext,
            AtomicBoolean completed,
            Handler mainHandler,
            OnReferrerResolvedListener listener
    ) {
        if (completed.compareAndSet(false, true)) {
            SessionManager.getEditor(appContext)
                    .putBoolean(SessionManager.KEY_REFERRER_CHECKED, true)
                    .apply();
            if (listener != null) {
                mainHandler.post(() -> listener.onResolved(
                        SessionManager.getBoolean(appContext, SessionManager.KEY_IS_INSTALL, false),
                        SessionManager.getString(appContext, SessionManager.PREF_UTM_DATA, "")));
            }
        }
    }

    private static void endConnectionSafe(InstallReferrerClient client) {
        try {
            if (client != null && client.isReady()) {
                client.endConnection();
            }
        } catch (Exception ignored) {
        }
    }
}
