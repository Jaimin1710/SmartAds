package AdsClass;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;

import com.facebook.FacebookSdk;
import com.facebook.appevents.AppEventsLogger;
import com.google.android.gms.ads.AdValue;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.AdapterResponseInfo;
import com.google.android.gms.ads.OnPaidEventListener;
import com.google.android.gms.ads.ResponseInfo;
import com.google.android.gms.ads.appopen.AppOpenAd;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.nativead.NativeAd;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.firebase.FirebaseApp;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.tradplus.ads.base.bean.TPAdInfo;
import com.tradplus.ads.core.GlobalImpressionManager;

import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.AdUtils;

/**
 * Unified revenue and impression analytics for AdX (OnPaidEventListener) and TradPlus/Facebook
 * (TPAdInfo eCPM / 1000.0), dispatching events to both Firebase Analytics and Meta AppEventsLogger.
 */
public final class AdAnalytics {

    private static final AtomicBoolean GLOBAL_TP_LISTENER_INSTALLED = new AtomicBoolean(false);

    private AdAnalytics() {
    }

    public static void initGlobalTradPlusListener(Context context) {
        if (context == null || !GLOBAL_TP_LISTENER_INSTALLED.compareAndSet(false, true)) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        try {
            GlobalImpressionManager.getInstance().setGlobalImpressionListener(tpAdInfo -> {
                if (tpAdInfo != null) {
                    logTradPlusImpression(appContext, tpAdInfo, tpAdInfo.format);
                }
            });
        } catch (Throwable t) {
            AdUtils.logE("Failed to install TradPlus global impression listener", t);
        }
    }

    public static void attachAdxPaidListener(Context context, InterstitialAd ad, String adUnitId) {
        if (context == null || ad == null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        ad.setOnPaidEventListener(createAdxListener(appContext, adUnitId, "interstitial", ad.getResponseInfo()));
    }

    public static void attachAdxPaidListener(Context context, AppOpenAd ad, String adUnitId) {
        if (context == null || ad == null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        ad.setOnPaidEventListener(createAdxListener(appContext, adUnitId, "app_open", ad.getResponseInfo()));
    }

    public static void attachAdxPaidListener(Context context, RewardedAd ad, String adUnitId) {
        if (context == null || ad == null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        ad.setOnPaidEventListener(createAdxListener(appContext, adUnitId, "rewarded", ad.getResponseInfo()));
    }

    public static void attachAdxPaidListener(Context context, NativeAd ad, String adUnitId) {
        if (context == null || ad == null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        ad.setOnPaidEventListener(createAdxListener(appContext, adUnitId, "native", ad.getResponseInfo()));
    }

    public static void attachAdxPaidListener(Context context, AdView adView, String adUnitId) {
        if (context == null || adView == null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        adView.setOnPaidEventListener(adValue ->
                logAdxPaidEvent(appContext, adValue, adUnitId, "banner", adView.getResponseInfo()));
    }

    private static OnPaidEventListener createAdxListener(
            Context appContext,
            String adUnitId,
            String format,
            ResponseInfo responseInfo
    ) {
        return adValue -> logAdxPaidEvent(appContext, adValue, adUnitId, format, responseInfo);
    }

    public static void logAdxPaidEvent(
            Context context,
            AdValue adValue,
            String adUnitId,
            String adFormat,
            ResponseInfo responseInfo
    ) {
        if (context == null || adValue == null) {
            return;
        }
        double value = adValue.getValueMicros() / 1_000_000.0;
        String currency = TextUtils.isEmpty(adValue.getCurrencyCode()) ? "USD" : adValue.getCurrencyCode();
        String adSource = "ADX";
        if (responseInfo != null) {
            AdapterResponseInfo loaded = responseInfo.getLoadedAdapterResponseInfo();
            if (loaded != null && !TextUtils.isEmpty(loaded.getAdSourceName())) {
                adSource = loaded.getAdSourceName();
            }
        }
        String safeUnit = adUnitId != null ? adUnitId : "";
        String safeFormat = adFormat != null ? adFormat : "unknown";

        Bundle firebaseBundle = new Bundle();
        firebaseBundle.putString(FirebaseAnalytics.Param.AD_PLATFORM, "ADX");
        firebaseBundle.putString(FirebaseAnalytics.Param.AD_SOURCE, adSource);
        firebaseBundle.putString(FirebaseAnalytics.Param.AD_FORMAT, safeFormat);
        firebaseBundle.putString(FirebaseAnalytics.Param.AD_UNIT_NAME, safeUnit);
        firebaseBundle.putDouble(FirebaseAnalytics.Param.VALUE, value);
        firebaseBundle.putString(FirebaseAnalytics.Param.CURRENCY, currency);
        logFirebaseEvent(context, FirebaseAnalytics.Event.AD_IMPRESSION, firebaseBundle);

        Bundle fbBundle = new Bundle();
        fbBundle.putString("ad_platform", "ADX");
        fbBundle.putString("ad_source", adSource);
        fbBundle.putString("ad_format", safeFormat);
        fbBundle.putString("ad_unit_name", safeUnit);
        fbBundle.putString("currency", currency);
        fbBundle.putDouble("value", value);
        logFacebookEvent(context, "ad_impression", value, fbBundle);
    }

    public static void logTradPlusImpression(Context context, TPAdInfo tpAdInfo, String fallbackFormat) {
        if (context == null || tpAdInfo == null) {
            return;
        }
        double ecpm = 0.0;
        if (!TextUtils.isEmpty(tpAdInfo.ecpm)) {
            try {
                ecpm = Double.parseDouble(tpAdInfo.ecpm.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        double revenue = ecpm / 1000.0;
        String adSource = !TextUtils.isEmpty(tpAdInfo.adSourceName) ? tpAdInfo.adSourceName : "Facebook";
        String adFormat = !TextUtils.isEmpty(tpAdInfo.format)
                ? tpAdInfo.format
                : (fallbackFormat != null ? fallbackFormat : "unknown");
        String unitId = !TextUtils.isEmpty(tpAdInfo.tpAdUnitId)
                ? tpAdInfo.tpAdUnitId
                : (tpAdInfo.adUnitId != null ? tpAdInfo.adUnitId : "");
        String currency = !TextUtils.isEmpty(tpAdInfo.currencyName) ? tpAdInfo.currencyName : "USD";

        Bundle firebaseBundle = new Bundle();
        firebaseBundle.putString(FirebaseAnalytics.Param.AD_PLATFORM, "Facebook / TradPlus");
        firebaseBundle.putString(FirebaseAnalytics.Param.AD_SOURCE, adSource);
        firebaseBundle.putString(FirebaseAnalytics.Param.AD_FORMAT, adFormat);
        firebaseBundle.putString(FirebaseAnalytics.Param.AD_UNIT_NAME, unitId);
        firebaseBundle.putDouble(FirebaseAnalytics.Param.VALUE, revenue);
        firebaseBundle.putString(FirebaseAnalytics.Param.CURRENCY, currency);
        logFirebaseEvent(context, FirebaseAnalytics.Event.AD_IMPRESSION, firebaseBundle);

        Bundle fbBundle = new Bundle();
        fbBundle.putString("ad_platform", "Facebook / TradPlus");
        fbBundle.putString("ad_source", adSource);
        fbBundle.putString("ad_format", adFormat);
        fbBundle.putString("ad_unit_name", unitId);
        fbBundle.putString("currency", currency);
        fbBundle.putDouble("value", revenue);
        logFacebookEvent(context, "fb_ad_impression", revenue, fbBundle);
    }

    private static void logFirebaseEvent(Context context, String eventName, Bundle params) {
        try {
            Context appContext = context.getApplicationContext();
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                if (FirebaseApp.initializeApp(appContext) == null) {
                    AdUtils.logD("Firebase not configured in host app; skipping analytics event: " + eventName);
                    return;
                }
            }
            FirebaseAnalytics.getInstance(appContext).logEvent(eventName, params);
        } catch (Throwable t) {
            AdUtils.logE("Firebase event logging failed for " + eventName, t);
        }
    }

    private static void logFacebookEvent(Context context, String eventName, double valueToSum, Bundle params) {
        try {
            if (!FacebookSdk.isInitialized()) {
                return;
            }
            AppEventsLogger logger = AppEventsLogger.newLogger(context.getApplicationContext());
            logger.logEvent(eventName, valueToSum, params);
        } catch (Throwable t) {
            AdUtils.logE("Facebook AppEvents logging failed for " + eventName, t);
        }
    }
}
