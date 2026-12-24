package AdsClass;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.ump.ConsentForm;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.AdUtils;

/**
 * Google UMP (GDPR / EEA / UK) consent manager for SmartAds.
 * Runs automatically on splash before ad preload/display, with a fail-safe timeout
 * so splash never hangs on slow or offline networks.
 */
public final class ConsentManager {

    private static final long CONSENT_TIMEOUT_MS = 5000L;

    public interface OnConsentCompleteListener {
        void onConsentComplete(boolean canRequestAds);
    }

    private ConsentManager() {
    }

    /**
     * Requests updated consent info from Google UMP and shows the GDPR form if required.
     * Always invokes {@code listener} exactly once on the main thread.
     */
    public static void gatherConsent(
            @Nullable Activity activity,
            @Nullable OnConsentCompleteListener listener
    ) {
        if (!AdUtils.isActivityValid(activity)) {
            if (listener != null) {
                listener.onConsentComplete(false);
            }
            return;
        }

        final Context appContext = activity.getApplicationContext();
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final AtomicBoolean settled = new AtomicBoolean(false);

        if (!AdUtils.isNetworkAvailable(appContext)) {
            boolean cachedCanRequest = canRequestAds(appContext);
            AdUtils.logD("UMP skip (offline): canRequestAds=" + cachedCanRequest);
            if (listener != null) {
                listener.onConsentComplete(cachedCanRequest);
            }
            return;
        }

        final Runnable timeoutRunnable = () -> {
            if (settled.compareAndSet(false, true)) {
                boolean allowed = canRequestAds(appContext);
                AdUtils.logD("UMP timeout — proceeding (canRequestAds=" + allowed + ")");
                if (listener != null) {
                    listener.onConsentComplete(allowed || !isConsentRequiredStatus(appContext));
                }
            }
        };
        mainHandler.postDelayed(timeoutRunnable, CONSENT_TIMEOUT_MS);

        try {
            ConsentRequestParameters params = new ConsentRequestParameters.Builder()
                    .setTagForUnderAgeOfConsent(false)
                    .build();

            ConsentInformation consentInfo = UserMessagingPlatform.getConsentInformation(appContext);
            consentInfo.requestConsentInfoUpdate(
                    activity,
                    params,
                    () -> {
                        if (!AdUtils.isActivityValid(activity)) {
                            mainHandler.removeCallbacks(timeoutRunnable);
                            settled.set(true);
                            return;
                        }
                        UserMessagingPlatform.loadAndShowConsentFormIfRequired(
                                activity,
                                formError -> {
                                    mainHandler.removeCallbacks(timeoutRunnable);
                                    if (!settled.compareAndSet(false, true)) {
                                        return;
                                    }
                                    if (formError != null) {
                                        AdUtils.logD("UMP form error " + formError.getErrorCode()
                                                + ": " + formError.getMessage());
                                    }
                                    boolean allowed = consentInfo.canRequestAds();
                                    AdUtils.logD("UMP complete: canRequestAds=" + allowed
                                            + " status=" + consentInfo.getConsentStatus());
                                    if (listener != null) {
                                        listener.onConsentComplete(allowed);
                                    }
                                }
                        );
                    },
                    requestError -> {
                        mainHandler.removeCallbacks(timeoutRunnable);
                        if (!settled.compareAndSet(false, true)) {
                            return;
                        }
                        AdUtils.logD("UMP update failed " + requestError.getErrorCode()
                                + ": " + requestError.getMessage());
                        // Do not block non-EEA users if UMP endpoint fails transiently
                        boolean allowed = consentInfo.canRequestAds()
                                || consentInfo.getConsentStatus() != ConsentInformation.ConsentStatus.REQUIRED;
                        if (listener != null) {
                            listener.onConsentComplete(allowed);
                        }
                    }
            );
        } catch (Throwable t) {
            mainHandler.removeCallbacks(timeoutRunnable);
            if (settled.compareAndSet(false, true)) {
                AdUtils.logE("UMP gatherConsent exception", t);
                if (listener != null) {
                    listener.onConsentComplete(true);
                }
            }
        }
    }

    /** True if UMP allows requesting ads (e.g., NOT_REQUIRED or OBTAINED). */
    public static boolean canRequestAds(@Nullable Context context) {
        if (context == null) {
            return false;
        }
        try {
            return UserMessagingPlatform
                    .getConsentInformation(context.getApplicationContext())
                    .canRequestAds();
        } catch (Throwable t) {
            return true;
        }
    }

    /** True if host Settings screen should show a "Privacy Options" entry (EEA/UK). */
    public static boolean isPrivacyOptionsRequired(@Nullable Context context) {
        if (context == null) {
            return false;
        }
        try {
            return UserMessagingPlatform
                    .getConsentInformation(context.getApplicationContext())
                    .getPrivacyOptionsRequirementStatus()
                    == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Shows Google UMP privacy options form (call from Settings when required). */
    public static void showPrivacyOptionsForm(
            @NonNull Activity activity,
            @Nullable ConsentForm.OnConsentFormDismissedListener listener
    ) {
        if (!AdUtils.isActivityValid(activity)) {
            return;
        }
        try {
            UserMessagingPlatform.showPrivacyOptionsForm(
                    activity,
                    formError -> {
                        if (listener != null) {
                            listener.onConsentFormDismissed(formError);
                        }
                    }
            );
        } catch (Throwable t) {
            AdUtils.logE("UMP showPrivacyOptionsForm error", t);
            if (listener != null) {
                listener.onConsentFormDismissed(null);
            }
        }
    }

    private static boolean isConsentRequiredStatus(@NonNull Context appContext) {
        try {
            return UserMessagingPlatform.getConsentInformation(appContext).getConsentStatus()
                    == ConsentInformation.ConsentStatus.REQUIRED;
        } catch (Throwable t) {
            return false;
        }
    }
}
