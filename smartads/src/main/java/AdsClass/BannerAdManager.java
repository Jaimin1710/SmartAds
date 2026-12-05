package AdsClass;

import android.app.Activity;
import android.content.Context;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;

import com.facebook.shimmer.ShimmerFrameLayout;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.LoadAdError;
import com.smartads.sdk.R;
import com.tradplus.ads.base.bean.TPAdError;
import com.tradplus.ads.base.bean.TPAdInfo;
import com.tradplus.ads.open.banner.BannerAdListener;
import com.tradplus.ads.open.banner.TPBanner;

import java.util.List;

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Displays Banner, Adaptive Banner, and Medium Rectangle ads across AdMob (1),
 * AdX (2), and TradPlus Facebook (3) with Shimmer loading placeholders and fallback chains.
 */
public final class BannerAdManager {

    public interface OnBannerLoadListener {
        void onAdLoaded();
        void onAdFailed();
    }

    private BannerAdManager() {
    }

    public static void showBannerAd(Activity activity, FrameLayout container) {
        showBannerAd(activity, container, AdSize.BANNER, false, null);
    }

    public static void showAdaptiveBannerAd(Activity activity, FrameLayout container) {
        showBannerAd(activity, container, null, true, null);
    }

    public static void showMediumRectangleAd(Activity activity, FrameLayout container) {
        showBannerAd(activity, container, AdSize.MEDIUM_RECTANGLE, false, null);
    }

    public static void showBannerAd(
            Activity activity,
            FrameLayout container,
            AdSize explicitSize,
            boolean useAdaptive,
            OnBannerLoadListener listener
    ) {
        if (!AdUtils.isActivityValid(activity) || container == null) {
            if (listener != null) {
                listener.onAdFailed();
            }
            return;
        }
        String screenTag = container.getTag() != null ? String.valueOf(container.getTag()).trim() : "";
        if (!SessionManager.isScreenBannerEnabled(activity, screenTag)
                || !AdUtils.isNetworkAvailable(activity)) {
            container.setVisibility(View.GONE);
            if (listener != null) {
                listener.onAdFailed();
            }
            return;
        }

        List<Integer> chain = InterstitialAdManager.buildRotatedShowChain(
                activity,
                SessionManager.KEY_BANNER_PRIORITY,
                SessionManager.KEY_BANNER_FAIL_PRIORITY,
                new int[]{1, 2, 3}
        );

        showBannerWithChain(activity, container, screenTag, chain, explicitSize, useAdaptive, false, false, listener);
    }

    static void showBannerWithChain(
            Activity activity,
            FrameLayout container,
            String screenTag,
            List<Integer> chain,
            AdSize explicitSize,
            boolean useAdaptive,
            boolean isPostCallPlacement,
            OnBannerLoadListener listener
    ) {
        showBannerWithChain(activity, container, screenTag, chain, explicitSize, useAdaptive,
                isPostCallPlacement, false, listener);
    }

    static void showBannerWithChain(
            Activity activity,
            FrameLayout container,
            String screenTag,
            List<Integer> chain,
            AdSize explicitSize,
            boolean useAdaptive,
            boolean isPostCallPlacement,
            boolean centerInParent,
            OnBannerLoadListener listener
    ) {
        if (!AdUtils.isActivityValid(activity) || container == null) {
            if (listener != null) {
                listener.onAdFailed();
            }
            return;
        }
        container.setVisibility(View.VISIBLE);
        container.removeAllViews();

        View wrapper = LayoutInflater.from(activity).inflate(R.layout.put_bannerad, container, false);
        FrameLayout.LayoutParams wrapperLp;
        if (centerInParent) {
            wrapperLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER);
            // MREC / banner fill in reels/big native — taller shimmer placeholder
            View shimmerChild = wrapper.findViewById(R.id.shimmer_banner_container);
            if (shimmerChild != null && explicitSize == AdSize.MEDIUM_RECTANGLE) {
                ViewGroup.LayoutParams sp = shimmerChild.getLayoutParams();
                if (sp != null) {
                    sp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    sp.height = (int) (250 * activity.getResources().getDisplayMetrics().density);
                    shimmerChild.setLayoutParams(sp);
                }
            }
        } else {
            wrapperLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        container.addView(wrapper, wrapperLp);

        ShimmerFrameLayout shimmer = wrapper.findViewById(R.id.shimmer_banner_container);
        FrameLayout bannerSlot = wrapper.findViewById(R.id.banner_ad_container);
        if (shimmer != null) {
            shimmer.setVisibility(View.VISIBLE);
            shimmer.startShimmer();
        }

        tryNextProvider(
                activity,
                container,
                shimmer,
                bannerSlot,
                screenTag,
                chain,
                0,
                explicitSize,
                useAdaptive,
                isPostCallPlacement,
                listener
        );
    }

    private static void tryNextProvider(
            Activity activity,
            FrameLayout outerContainer,
            ShimmerFrameLayout shimmer,
            FrameLayout bannerSlot,
            String screenTag,
            List<Integer> chain,
            int index,
            AdSize explicitSize,
            boolean useAdaptive,
            boolean isPostCallPlacement,
            OnBannerLoadListener listener
    ) {
        if (!AdUtils.isActivityValid(activity) || index >= chain.size()) {
            stopShimmer(shimmer);
            outerContainer.setVisibility(View.GONE);
            if (listener != null) {
                listener.onAdFailed();
            }
            return;
        }

        int code = chain.get(index);
        if (code == 1 || code == 2) {
            String baseKey;
            if (isPostCallPlacement) {
                baseKey = (code == 1)
                        ? SessionManager.KEY_POSTCALL_ADMOB_BANNER
                        : SessionManager.KEY_POSTCALL_ADX_BANNER;
            } else if (useAdaptive) {
                baseKey = (code == 1)
                        ? SessionManager.KEY_ADMOB_ADAPTIVE_BANNER
                        : SessionManager.KEY_ADX_ADAPTIVE_BANNER;
            } else {
                baseKey = (code == 1)
                        ? SessionManager.KEY_ADMOB_BANNER
                        : SessionManager.KEY_ADX_BANNER;
            }
            String unitId = SessionManager.resolveAdUnitForTag(activity, baseKey, screenTag);
            if (!SessionManager.isValidUnitId(unitId) && useAdaptive) {
                String fallbackKey = (code == 1) ? SessionManager.KEY_ADMOB_BANNER : SessionManager.KEY_ADX_BANNER;
                unitId = SessionManager.resolveAdUnitForTag(activity, fallbackKey, screenTag);
            }
            if (!SessionManager.isValidUnitId(unitId)) {
                tryNextProvider(activity, outerContainer, shimmer, bannerSlot, screenTag,
                        chain, index + 1, explicitSize, useAdaptive, isPostCallPlacement, listener);
                return;
            }

            AdSize resolvedSize = resolveAdSize(activity, outerContainer, explicitSize, useAdaptive);
            // AdMob (1) + AdX (2) both need OnPaidEventListener → Firebase ad_impression
            loadGoogleBanner(activity, bannerSlot, shimmer, unitId, resolvedSize, true,
                    () -> {
                        if (listener != null) {
                            listener.onAdLoaded();
                        }
                    },
                    () -> tryNextProvider(activity, outerContainer, shimmer, bannerSlot, screenTag,
                            chain, index + 1, explicitSize, useAdaptive, isPostCallPlacement, listener));
        } else if (code == 3) {
            String baseKey = isPostCallPlacement
                    ? SessionManager.KEY_POSTCALL_FB_BANNER
                    : SessionManager.KEY_FB_BANNER;
            String unitId = SessionManager.resolveAdUnitForTag(activity, baseKey, screenTag);
            if (!SessionManager.isValidUnitId(unitId)) {
                tryNextProvider(activity, outerContainer, shimmer, bannerSlot, screenTag,
                        chain, index + 1, explicitSize, useAdaptive, isPostCallPlacement, listener);
                return;
            }
            loadTradPlusBanner(activity, bannerSlot, shimmer, unitId,
                    () -> {
                        if (listener != null) {
                            listener.onAdLoaded();
                        }
                    },
                    () -> tryNextProvider(activity, outerContainer, shimmer, bannerSlot, screenTag,
                            chain, index + 1, explicitSize, useAdaptive, isPostCallPlacement, listener));
        } else if (code == 5 || code == 6) {
            // 5 = Adaptive banner, 6 = Medium Rectangle (AdMob unit; AdX adaptive as fallback)
            boolean forceAdaptive = (code == 5);
            AdSize forceSize = (code == 6) ? AdSize.MEDIUM_RECTANGLE : explicitSize;
            String unitId = SessionManager.resolveAdUnitForTag(activity,
                    forceAdaptive
                            ? SessionManager.KEY_ADMOB_ADAPTIVE_BANNER
                            : SessionManager.KEY_ADMOB_BANNER,
                    screenTag);
            if (!SessionManager.isValidUnitId(unitId) && forceAdaptive) {
                unitId = SessionManager.resolveAdUnitForTag(
                        activity, SessionManager.KEY_ADX_ADAPTIVE_BANNER, screenTag);
            }
            if (!SessionManager.isValidUnitId(unitId)) {
                unitId = SessionManager.resolveAdUnitForTag(
                        activity, SessionManager.KEY_ADMOB_BANNER, screenTag);
            }
            if (!SessionManager.isValidUnitId(unitId)) {
                tryNextProvider(activity, outerContainer, shimmer, bannerSlot, screenTag,
                        chain, index + 1, explicitSize, useAdaptive, isPostCallPlacement, listener);
                return;
            }
            AdSize resolvedSize = resolveAdSize(activity, outerContainer, forceSize, forceAdaptive);
            loadGoogleBanner(activity, bannerSlot, shimmer, unitId, resolvedSize, false,
                    () -> {
                        if (listener != null) {
                            listener.onAdLoaded();
                        }
                    },
                    () -> tryNextProvider(activity, outerContainer, shimmer, bannerSlot, screenTag,
                            chain, index + 1, explicitSize, useAdaptive, isPostCallPlacement, listener));
        } else {
            tryNextProvider(activity, outerContainer, shimmer, bannerSlot, screenTag,
                    chain, index + 1, explicitSize, useAdaptive, isPostCallPlacement, listener);
        }
    }

    private static AdSize resolveAdSize(
            Activity activity,
            FrameLayout container,
            AdSize explicitSize,
            boolean useAdaptive
    ) {
        if (explicitSize != null && !useAdaptive) {
            return explicitSize;
        }
        DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        int widthPx = container.getWidth() > 0 ? container.getWidth() : metrics.widthPixels;
        int adWidthDp = Math.max(320, Math.round(widthPx / metrics.density));
        return AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, adWidthDp);
    }

    private static void loadGoogleBanner(
            Activity activity,
            FrameLayout slot,
            ShimmerFrameLayout shimmer,
            String unitId,
            AdSize adSize,
            boolean attachAdxAnalytics,
            Runnable onSuccess,
            Runnable onFailure
    ) {
        final Context appContext = activity.getApplicationContext();
        AdView adView = new AdView(activity);
        adView.setAdUnitId(unitId);
        adView.setAdSize(adSize);

        slot.removeAllViews();
        slot.addView(adView);

        adView.setAdListener(new AdListener() {
            @Override
            public void onAdLoaded() {
                if (!AdUtils.isActivityValid(activity)) {
                    return;
                }
                if (attachAdxAnalytics) {
                    AdAnalytics.attachAdxPaidListener(appContext, adView, unitId);
                }
                stopShimmer(shimmer);
                slot.setVisibility(View.VISIBLE);
                onSuccess.run();
            }

            @Override
            public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                slot.removeAllViews();
                onFailure.run();
            }
        });
        adView.loadAd(new AdRequest.Builder().build());
    }

    private static void loadTradPlusBanner(
            Activity activity,
            FrameLayout slot,
            ShimmerFrameLayout shimmer,
            String unitId,
            Runnable onSuccess,
            Runnable onFailure
    ) {
        final Context appContext = activity.getApplicationContext();
        try {
            TPBanner tpBanner = new TPBanner(activity);
            slot.removeAllViews();
            slot.addView(tpBanner);

            tpBanner.setAdListener(new BannerAdListener() {
                @Override
                public void onAdLoaded(TPAdInfo tpAdInfo) {
                    stopShimmer(shimmer);
                    slot.setVisibility(View.VISIBLE);
                    onSuccess.run();
                }

                @Override
                public void onAdClicked(TPAdInfo tpAdInfo) {
                }

                @Override
                public void onAdImpression(TPAdInfo tpAdInfo) {
                    // Firebase/Meta: AdAnalytics GlobalImpressionManager only (no double entry)
                }

                @Override
                public void onAdShowFailed(TPAdError tpAdError, TPAdInfo tpAdInfo) {
                    slot.removeAllViews();
                    onFailure.run();
                }

                @Override
                public void onAdLoadFailed(TPAdError tpAdError) {
                    slot.removeAllViews();
                    onFailure.run();
                }

                @Override
                public void onAdClosed(TPAdInfo tpAdInfo) {
                }

                @Override
                public void onBannerRefreshed() {
                }
            });
            tpBanner.loadAd(unitId);
        } catch (Throwable t) {
            AdUtils.logE("TradPlus banner error", t);
            slot.removeAllViews();
            onFailure.run();
        }
    }

    static void stopShimmer(ShimmerFrameLayout shimmer) {
        if (shimmer != null) {
            shimmer.stopShimmer();
            shimmer.setVisibility(View.GONE);
        }
    }
}
