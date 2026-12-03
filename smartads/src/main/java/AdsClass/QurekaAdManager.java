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
            return openQurekaWebView(activity, url, onReturn);
        }
    }

    public static boolean openQurekaWebView(Activity activity, String url, Runnable onClose) {
        if (!AdUtils.isActivityValid(activity) || TextUtils.isEmpty(url)) {
            return false;
        }
        pendingResumeCallback = onClose;
        Intent intent = new Intent(activity, WebQurekaActivity.class);
        intent.putExtra(WebQurekaActivity.EXTRA_URL, url);
        activity.startActivity(intent);
        return true;
    }

    public static boolean openCustomLink(Activity activity, String url, Runnable onClose) {
        if (!AdUtils.isActivityValid(activity) || TextUtils.isEmpty(url)) {
            return false;
        }
        if (SessionManager.getBoolean(activity, SessionManager.KEY_IS_CUSTOM_TAB_EXTRA_ADS, false)) {
            return openUrlInCustomTab(activity, url, onClose);
        }
        pendingResumeCallback = onClose;
        Intent intent = new Intent(activity, CustomLinkActivity.class);
        intent.putExtra(CustomLinkActivity.EXTRA_URL, url);
        activity.startActivity(intent);
        return true;
    }

    /**
     * Evaluates extra-ad trigger rules ("extraad", "qintercnt", "qbackcnt", "extratime",
     * "extraadstimer", "extraadsPriority", "iscustomtabextraads").
     */
    public static boolean tryShowExtraAd(Activity activity, boolean isBackAction, Runnable onComplete) {
        if (!AdUtils.isActivityValid(activity)
                || !SessionManager.getBoolean(activity, SessionManager.KEY_EXTRA_AD, false)) {
            return false;
        }

        int threshold = isBackAction
                ? SessionManager.getInt(activity, SessionManager.KEY_Q_BACK_CNT, 0)
                : SessionManager.getInt(activity, SessionManager.KEY_Q_INTER_CNT, 0);

        if (threshold > 0) {
            int currentCount = isBackAction ? (++extraBackClicks) : (++extraForwardClicks);
            if (currentCount % threshold != 0) {
                return false;
            }
        } else {
            long cooldownMs = SessionManager.getLong(activity, SessionManager.KEY_EXTRA_ADS_TIMER, 0L);
            if (cooldownMs <= 0L) {
                cooldownMs = SessionManager.getLong(activity, SessionManager.KEY_EXTRA_TIME, 0L);
            }
            if (cooldownMs > 0L) {
                long now = SystemClock.elapsedRealtime();
                if (now - lastExtraAdTimeMs < cooldownMs) {
                    return false;
                }
            }
        }

        List<Integer> priorities = SessionManager.getIntList(activity, SessionManager.KEY_EXTRA_ADS_PRIORITY);
        int selectedMode = priorities.isEmpty() ? 4 : priorities.get(0);
        boolean preferCustomTab = SessionManager.getBoolean(
                activity, SessionManager.KEY_IS_CUSTOM_TAB_EXTRA_ADS, true);
        String url = getNextQurekaUrl(activity);
        if (TextUtils.isEmpty(url)) {
            return false;
        }

        lastExtraAdTimeMs = SystemClock.elapsedRealtime();
        if (selectedMode == 5 || !preferCustomTab) {
            return openQurekaWebView(activity, url, onComplete);
        }
        return openUrlInCustomTab(activity, url, onComplete);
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
