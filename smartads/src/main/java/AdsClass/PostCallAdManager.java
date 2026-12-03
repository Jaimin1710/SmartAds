package AdsClass;

import android.app.Activity;
import android.content.Context;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import com.facebook.shimmer.ShimmerFrameLayout;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.nativead.MediaView;
import com.google.android.gms.ads.nativead.NativeAd;
import com.google.android.gms.ads.nativead.NativeAdView;
import com.smartads.sdk.R;

import java.util.Arrays;
import java.util.List;

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Optional Post-Call Placement Manager preloading and displaying Post-Call Banner and Big Native
 * ads using "postcall_priority", "postcall_banner_priority", "postcall_bignative_priority",
 * "postcalltimer", and "postcall_*" unit keys.
 */
public final class PostCallAdManager {

    private static long lastPostCallShownMs = 0L;

    private PostCallAdManager() {
    }

    public static void preloadPostCallAds(Context context) {
        AdPreloadHelper.preloadPostCallBigNative(context);
    }

    public static boolean canShowPostCallAd(Context context) {
        long cooldownMs = SessionManager.getLong(context, SessionManager.KEY_POSTCALL_TIMER, 0L);
        if (cooldownMs <= 0L) {
            return true;
        }
        return (SystemClock.elapsedRealtime() - lastPostCallShownMs) >= cooldownMs;
    }

    public static void showPostCallBanner(
            Activity activity,
            FrameLayout container,
            BannerAdManager.OnBannerLoadListener listener
    ) {
        if (!AdUtils.isActivityValid(activity) || container == null || !canShowPostCallAd(activity)) {
            if (container != null) {
                container.setVisibility(View.GONE);
            }
            if (listener != null) {
                listener.onAdFailed();
            }
            return;
        }

        List<Integer> chain = SessionManager.getIntList(activity, SessionManager.KEY_POSTCALL_BANNER_PRIORITY);
        if (chain.isEmpty()) {
            chain = SessionManager.getIntList(activity, SessionManager.KEY_POSTCALL_PRIORITY);
        }
        if (chain.isEmpty()) {
            chain = Arrays.asList(1, 2, 3);
        }

        lastPostCallShownMs = SystemClock.elapsedRealtime();
        BannerAdManager.showBannerWithChain(
                activity,
                container,
                "postcall",
                chain,
                AdSize.BANNER,
                false,
                true,
                listener
        );
    }

    public static void showPostCallBigNative(
            Activity activity,
            FrameLayout container,
            NativeAdManager.OnAdLoadStatusListener listener
    ) {
        if (!AdUtils.isActivityValid(activity) || container == null || !canShowPostCallAd(activity)) {
            if (container != null) {
                container.setVisibility(View.GONE);
            }
            if (listener != null) {
                listener.onAdFailed();
            }
            return;
        }

        NativeAd preloaded = AdPreloadHelper.consumePreloadedPostCallNative();
        if (preloaded != null) {
            lastPostCallShownMs = SystemClock.elapsedRealtime();
            renderPreloadedPostCallNative(activity, container, preloaded);
            if (listener != null) {
                listener.onAdLoaded();
            }
            return;
        }

        List<Integer> chain = SessionManager.getIntList(activity, SessionManager.KEY_POSTCALL_BIGNATIVE_PRIORITY);
        if (chain.isEmpty()) {
            chain = SessionManager.getIntList(activity, SessionManager.KEY_POSTCALL_PRIORITY);
        }
        if (chain.isEmpty()) {
            chain = Arrays.asList(1, 2, 3, 4);
        }

        lastPostCallShownMs = SystemClock.elapsedRealtime();
        NativeAdManager.showNativeWithCustomChain(activity, container, true, true, chain, listener);
    }

    private static void renderPreloadedPostCallNative(
            Activity activity,
            FrameLayout container,
            NativeAd ad
    ) {
        container.setVisibility(View.VISIBLE);
        container.removeAllViews();
        View root = LayoutInflater.from(activity).inflate(R.layout.put_big_nativead, container, false);
        container.addView(root);

        ShimmerFrameLayout shimmer = root.findViewById(R.id.shimmer_view_container);
        BannerAdManager.stopShimmer(shimmer);

        NativeAdView adView = root.findViewById(R.id.native_ad_view);
        if (adView == null) {
            ad.destroy();
            return;
        }
        adView.setVisibility(View.VISIBLE);
        MediaView media = adView.findViewById(R.id.ad_media);
        ImageView icon = adView.findViewById(R.id.ad_app_icon);
        TextView headline = adView.findViewById(R.id.ad_headline);
        TextView body = adView.findViewById(R.id.ad_body);
        Button cta = adView.findViewById(R.id.ad_call_to_action);

        adView.setMediaView(media);
        adView.setHeadlineView(headline);
        adView.setBodyView(body);
        adView.setCallToActionView(cta);
        adView.setIconView(icon);

        if (headline != null) {
            headline.setText(ad.getHeadline() != null ? ad.getHeadline() : "");
        }
        if (body != null) {
            body.setText(ad.getBody() != null ? ad.getBody() : "");
        }
        if (cta != null) {
            cta.setText(ad.getCallToAction() != null ? ad.getCallToAction() : "");
        }
        if (icon != null && ad.getIcon() != null) {
            icon.setImageDrawable(ad.getIcon().getDrawable());
        }
        adView.setNativeAd(ad);
    }
}
