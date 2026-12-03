package AdsClass;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdLoader;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.nativead.NativeAd;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.AdUtils;
import Helpers.SessionManager;
import Models.PreloadedAdWrapper;

/**
 * Helper used during active phone calls to warm Post-Call Big Native ads
 * ahead of the post-call summary screen.
 */
public final class AdPreloadHelper {

    private static volatile PreloadedAdWrapper<NativeAd> cachedPostCallNative;
    private static final AtomicBoolean LOADING_NATIVE = new AtomicBoolean(false);

    private AdPreloadHelper() {
    }

    public static void preloadPostCallBigNative(Context context) {
        if (context == null || !AdUtils.isNetworkAvailable(context)) {
            return;
        }
        Context appContext = context.getApplicationContext();
        if (cachedPostCallNative != null && !cachedPostCallNative.isExpired()) {
            return;
        }
        if (!LOADING_NATIVE.compareAndSet(false, true)) {
            return;
        }

        List<Integer> chain = SessionManager.getIntList(appContext, SessionManager.KEY_POSTCALL_BIGNATIVE_PRIORITY);
        if (chain.isEmpty()) {
            chain = SessionManager.getIntList(appContext, SessionManager.KEY_POSTCALL_PRIORITY);
        }
        if (chain.isEmpty()) {
            chain.add(1);
            chain.add(2);
        }

        String chosenUnit = "";
        boolean isAdx = false;
        for (int code : chain) {
            if (code == 1) {
                String u = SessionManager.getString(appContext, SessionManager.KEY_POSTCALL_ADMOB_BIGNATIVE, "");
                if (SessionManager.isValidUnitId(u)) {
                    chosenUnit = u;
                    isAdx = false;
                    break;
                }
            } else if (code == 2) {
                String u = SessionManager.getString(appContext, SessionManager.KEY_POSTCALL_ADX_BIGNATIVE, "");
                if (SessionManager.isValidUnitId(u)) {
                    chosenUnit = u;
                    isAdx = true;
                    break;
                }
            }
        }

        if (!SessionManager.isValidUnitId(chosenUnit)) {
            LOADING_NATIVE.set(false);
            return;
        }

        final String unitId = chosenUnit;
        final boolean attachAdx = isAdx;
        new Handler(Looper.getMainLooper()).post(() -> {
            AdLoader loader = new AdLoader.Builder(appContext, unitId)
                    .forNativeAd(nativeAd -> {
                        if (attachAdx) {
                            AdAnalytics.attachAdxPaidListener(appContext, nativeAd, unitId);
                        }
                        if (cachedPostCallNative != null && cachedPostCallNative.getAd() != null) {
                            cachedPostCallNative.getAd().destroy();
                        }
                        cachedPostCallNative = new PreloadedAdWrapper<>(nativeAd, unitId, 1.0, 0);
                        LOADING_NATIVE.set(false);
                    })
                    .withAdListener(new AdListener() {
                        @Override
                        public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                            LOADING_NATIVE.set(false);
                        }
                    })
                    .build();
            loader.loadAd(new AdRequest.Builder().build());
        });
    }

    public static NativeAd consumePreloadedPostCallNative() {
        PreloadedAdWrapper<NativeAd> wrapper = cachedPostCallNative;
        cachedPostCallNative = null;
        if (wrapper == null || wrapper.isExpired()) {
            if (wrapper != null && wrapper.getAd() != null) {
                wrapper.getAd().destroy();
            }
            return null;
        }
        return wrapper.getAd();
    }

    public static void clear() {
        PreloadedAdWrapper<NativeAd> wrapper = cachedPostCallNative;
        cachedPostCallNative = null;
        if (wrapper != null && wrapper.getAd() != null) {
            wrapper.getAd().destroy();
        }
    }
}
