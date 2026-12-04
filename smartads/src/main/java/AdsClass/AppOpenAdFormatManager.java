package AdsClass;

import android.app.Activity;
import android.content.Context;

import androidx.annotation.NonNull;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.appopen.AppOpenAd;

import java.util.List;

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Live AppOpen format manager executing "appOpenPriority" and "appOpenFailPriority"
 * chains across AdMob (1) and AdX (2).
 */
public final class AppOpenAdFormatManager {

    public interface Callback {
        void onComplete(boolean adShown);

        default void onAdShown() {
        }
    }

    private AppOpenAdFormatManager() {
    }

    public static void loadAndShow(Activity activity, Callback callback) {
        if (!AdUtils.isActivityValid(activity) || !AdUtils.isNetworkAvailable(activity)) {
            if (callback != null) {
                callback.onComplete(false);
            }
            return;
        }
        List<Integer> chain = InterstitialAdManager.buildRotatedShowChain(
                activity,
                SessionManager.KEY_APP_OPEN_PRIORITY,
                SessionManager.KEY_APP_OPEN_FAIL_PRIORITY,
                new int[]{1, 2}
        );
        tryNextProvider(activity, chain, 0, callback);
    }

    private static void tryNextProvider(
            Activity activity,
            List<Integer> chain,
            int index,
            Callback callback
    ) {
        if (!AdUtils.isActivityValid(activity) || index >= chain.size()) {
            if (callback != null) {
                callback.onComplete(false);
            }
            return;
        }
        int code = chain.get(index);
        if (code != 1 && code != 2) {
            tryNextProvider(activity, chain, index + 1, callback);
            return;
        }
        String key = (code == 1) ? SessionManager.KEY_ADMOB_APPOPEN : SessionManager.KEY_ADX_APPOPEN;
        String unitId = SessionManager.getString(activity, key, "");
        if (!SessionManager.isValidUnitId(unitId)) {
            tryNextProvider(activity, chain, index + 1, callback);
            return;
        }
        boolean isAdx = (code == 2);
        final Context appContext = activity.getApplicationContext();

        AppOpenAd.load(appContext, unitId, new AdRequest.Builder().build(), new AppOpenAd.AppOpenAdLoadCallback() {
            @Override
            public void onAdLoaded(@NonNull AppOpenAd appOpenAd) {
                if (!AdUtils.isActivityValid(activity)) {
                    if (callback != null) {
                        callback.onComplete(false);
                    }
                    return;
                }
                if (isAdx) {
                    AdAnalytics.attachAdxPaidListener(appContext, appOpenAd, unitId);
                }
                appOpenAd.setFullScreenContentCallback(new FullScreenContentCallback() {
                    @Override
                    public void onAdShowedFullScreenContent() {
                        AppOpenManager.setAdCurrentlyShowing(true);
                        if (callback != null) {
                            callback.onAdShown();
                        }
                    }

                    @Override
                    public void onAdDismissedFullScreenContent() {
                        AppOpenManager.setAdCurrentlyShowing(false);
                        if (callback != null) {
                            callback.onComplete(true);
                        }
                    }

                    @Override
                    public void onAdFailedToShowFullScreenContent(@NonNull AdError adError) {
                        AppOpenManager.setAdCurrentlyShowing(false);
                        tryNextProvider(activity, chain, index + 1, callback);
                    }
                });
                appOpenAd.show(activity);
            }

            @Override
            public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                tryNextProvider(activity, chain, index + 1, callback);
            }
        });
    }
}
