package AdsClass;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.text.TextUtils;

import androidx.browser.customtabs.CustomTabsIntent;

import java.util.List;

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Manages rotating Qureka links, Custom Chrome Tabs / WebView launches, extra-ad triggers,
 * and resuming navigation callbacks when the user returns to the host Activity.
 */
public final class QurekaAdManager {

    private static int qurekaLinkIndex = 0;
    private static int extraForwardClicks = 0;
    private static int extraBackClicks = 0;
    private static long lastExtraAdTimeMs = 0L;
    private static volatile Runnable pendingResumeCallback;

    private QurekaAdManager() {
    }

    public static synchronized String getNextQurekaUrl(Context context) {
        List<String> links = SessionManager.getStringList(context, SessionManager.KEY_QUREKA_LINKS);
        if (links.isEmpty()) {
            String fallback = SessionManager.getString(context, SessionManager.KEY_AFFILIATE_AD_LINK, "");
            return SessionManager.isValidUnitId(fallback) ? fallback : "";
        }
        if (qurekaLinkIndex >= links.size()) {
            qurekaLinkIndex = 0;
        }
        String selected = links.get(qurekaLinkIndex);
        qurekaLinkIndex = (qurekaLinkIndex + 1) % links.size();
        return selected;
    }

    public static boolean openQurekaCustomTab(Activity activity, Runnable onReturn) {
        return openUrlInCustomTab(activity, getNextQurekaUrl(activity), onReturn);
    }

    public static boolean openUrlInCustomTab(Activity activity, String url, Runnable onReturn) {
        if (!AdUtils.isActivityValid(activity) || TextUtils.isEmpty(url)) {
            return false;
        }
        try {
            pendingResumeCallback = onReturn;
            AppOpenManager.setAdCurrentlyShowing(true);
            CustomTabsIntent customTabsIntent = new CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .build();
            customTabsIntent.launchUrl(activity, Uri.parse(url));
            return true;
        } catch (Exception e) {
            pendingResumeCallback = null;
            AppOpenManager.setAdCurrentlyShowing(false);
            // Never fall back to in-app WebView — open default browser instead
            return openInDefaultBrowser(activity, url, onReturn);
        }
    }

    /** External browser (Chrome / user default). No in-app WebView. */
    public static boolean openInDefaultBrowser(Activity activity, String url, Runnable onReturn) {
        if (!AdUtils.isActivityValid(activity) || TextUtils.isEmpty(url)) {
            return false;
        }
        try {
            pendingResumeCallback = onReturn;
            AppOpenManager.setAdCurrentlyShowing(true);
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url.trim()));
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            activity.startActivity(intent);
            return true;
        } catch (Exception e) {
            pendingResumeCallback = null;
            AppOpenManager.setAdCurrentlyShowing(false);
            AdUtils.logE("Default browser open failed", e);
            return false;
        }
    }

    public static boolean openQurekaWebView(Activity activity, String url, Runnable onClose) {
        // Kept for rare legacy callers — prefer Custom Tab / default browser.
        if (!AdUtils.isActivityValid(activity) || TextUtils.isEmpty(url)) {
            return false;
        }
        if (openUrlInCustomTab(activity, url, onClose)) {
            return true;
        }
        return openInDefaultBrowser(activity, url, onClose);
    }

    /**
     * Custom / Qureka native click: show interstitial, then Custom Chrome Tab.
     * If Custom Tab unavailable → user default browser. Never opens in-app WebView.
     */
    public static boolean openCustomLink(Activity activity, String url, Runnable onClose) {
        if (!AdUtils.isActivityValid(activity) || TextUtils.isEmpty(url)) {
            return false;
        }
        final String finalUrl = url.trim();
        AdsHandler.ShowFullScreenAd(activity, () -> {
            if (!AdUtils.isActivityValid(activity)) {
                if (onClose != null) {
                    onClose.run();
                }
                return;
            }
            if (!openUrlInCustomTab(activity, finalUrl, onClose)) {
                if (!openInDefaultBrowser(activity, finalUrl, onClose) && onClose != null) {
                    onClose.run();
                }
            }
        });
        return true;
    }

    /**
     * Optional extra-ad helper (Custom Tab). Prefer host {@code ExtraAdOnScreen} for resume flow.
     * Not folded into fullscreen intercnt/bcnt skips anymore.
     * {@code qintercnt}/{@code qbackcnt}: show then skip N-1. {@code extraadstimer}: optional ms cooldown.
     */
    public static boolean tryShowExtraAd(Activity activity, boolean isBackAction, Runnable onComplete) {
        if (!AdUtils.isActivityValid(activity)
                || !SessionManager.getBoolean(activity, SessionManager.KEY_EXTRA_AD, false)) {
            return false;
        }

        int threshold = isBackAction
                ? SessionManager.getInt(activity, SessionManager.KEY_Q_BACK_CNT, 0)
                : SessionManager.getInt(activity, SessionManager.KEY_Q_INTER_CNT, 0);
        if (threshold <= 0) {
            threshold = 1;
        }

        if (isBackAction) {
            if (extraBackClicks > 0) {
                extraBackClicks--;
                return false;
            }
        } else if (extraForwardClicks > 0) {
            extraForwardClicks--;
            return false;
        }

        long cooldownMs = SessionManager.getLong(activity, SessionManager.KEY_EXTRA_ADS_TIMER, 0L);
        if (cooldownMs > 0L) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastExtraAdTimeMs < cooldownMs) {
                return false;
            }
        }

        String url = getNextQurekaUrl(activity);
        if (TextUtils.isEmpty(url)) {
            return false;
        }

        // After successful open decision, apply N-1 skips
        int skips = Math.max(0, threshold - 1);
        if (isBackAction) {
            extraBackClicks = skips;
        } else {
            extraForwardClicks = skips;
        }
        lastExtraAdTimeMs = SystemClock.elapsedRealtime();
        if (!openUrlInCustomTab(activity, url, onComplete)) {
            return openInDefaultBrowser(activity, url, onComplete);
        }
        return true;
    }

    /**
     * Invoke from Activity.onResume() (automatically wired by AppOpenManager lifecycle callbacks)
     * to run pending CustomTab/WebView return callbacks.
     */
    public static void onActivityResume() {
        Runnable callback = pendingResumeCallback;
        if (callback != null) {
            pendingResumeCallback = null;
            AppOpenManager.setAdCurrentlyShowing(false);
            callback.run();
        }
    }
}
