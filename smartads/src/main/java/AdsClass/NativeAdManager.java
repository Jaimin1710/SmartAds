package AdsClass;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;

import com.bumptech.glide.Glide;
import com.facebook.shimmer.ShimmerFrameLayout;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdLoader;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.nativead.MediaView;
import com.google.android.gms.ads.nativead.NativeAd;
import com.google.android.gms.ads.nativead.NativeAdView;
import com.smartads.sdk.R;
import com.tradplus.ads.base.bean.TPAdError;
import com.tradplus.ads.base.bean.TPAdInfo;
import com.tradplus.ads.base.bean.TPBaseAd;
import com.tradplus.ads.open.nativead.NativeAdListener;
import com.tradplus.ads.open.nativead.TPNative;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import Helpers.AdUtils;
import Helpers.SessionManager;
import Models.AffiliateAdModel;

/**
 * Displays Big Native, Card Native, and Small/Inline Native ads across AdMob (1), AdX (2),
 * TradPlus Facebook TPNative (3), Custom Affiliate Native (4), and Banner fallback (5/6):
 * INLINE small → smart/adaptive; MEDIA / COMPACT / BIG → medium-rectangle so the slot stays filled.
 */
public final class NativeAdManager {

    public interface OnAdLoadStatusListener {
        void onAdLoaded();
        void onAdFailed();
    }

    /** Small native layouts — like banner's 3 size APIs. */
    public enum SmallNativeStyle {
        /** ss1 contact-list row: icon | AD+text | CTA */
        INLINE,
        /** Media small: left image/media + text + full-width CTA */
        MEDIA,
        /** Vertical: media on top → logo + text → full CTA */
        COMPACT
    }

    private static int affiliateRotationIndex = 0;
    private static int customNativeImageIndex = 0;
    /** Reels page rotate — each ad slot advances (Google / FB / Qureka / …). */
    private static final AtomicInteger REELS_NATIVE_CURSOR = new AtomicInteger(0);

    private NativeAdManager() {
    }

    public static void showBigNativeAd(Activity activity, FrameLayout container) {
        showBigNativeAd(activity, container, null);
    }

    public static void showBigNativeAd(
            Activity activity,
            FrameLayout container,
            OnAdLoadStatusListener listener
    ) {
        showNativeInternal(activity, container, true, false, false, null, null, listener, false);
    }

    /**
     * Full-bleed big native for Reels / vertical ViewPager pages.
     * Uses the shared {@code preloadnativeads} pool first (same as {@link #showBigNativeAd}).
     * Facebook/TradPlus (code 3) also uses the reels full-bleed layout.
     * Native fail → medium-rectangle banner centered on screen.
     * Host: put a {@code match_parent} {@link FrameLayout} in the reel page and call this.
     */
    public static void showBigNativeReelsView(Activity activity, FrameLayout container) {
        showBigNativeReelsView(activity, container, null);
    }

    public static void showBigNativeReelsView(
            Activity activity,
            FrameLayout container,
            OnAdLoadStatusListener listener
    ) {
        showNativeInternal(activity, container, true, false, false, null, null, listener, true);
    }

    /** Warm Google native pool before Reels tab opens. */
    public static void preloadBigNativeForReels(Context context) {
        PreLoanBigNativeAd.preloadBigNativeAdFunc(context);
    }

    public static void showCardNativeAd(
            Activity activity,
            FrameLayout container,
            OnAdLoadStatusListener listener
    ) {
        showNativeInternal(activity, container, true, true, false, null, null, listener, false);
    }

    /** Default = {@link SmallNativeStyle#MEDIA} (left media / isntvimg image). */
    public static void showSmallNativeAd(
            Activity activity,
            FrameLayout container,
            OnAdLoadStatusListener listener
    ) {
        showMediaSmallNativeAd(activity, container, listener);
    }

    public static void showSmallNativeAd(Activity activity, FrameLayout container) {
        showMediaSmallNativeAd(activity, container, null);
    }

    /** ss1 — inline list row native. */
    public static void showInlineSmallNativeAd(Activity activity, FrameLayout container) {
        showInlineSmallNativeAd(activity, container, null);
    }

    public static void showInlineSmallNativeAd(
            Activity activity,
            FrameLayout container,
            OnAdLoadStatusListener listener
    ) {
        showNativeInternal(
                activity, container, false, false, false, null, SmallNativeStyle.INLINE, listener, false);
    }

    /** Big-media small native (SAX-style left image + full CTA). */
    public static void showMediaSmallNativeAd(Activity activity, FrameLayout container) {
        showMediaSmallNativeAd(activity, container, null);
    }

    public static void showMediaSmallNativeAd(
            Activity activity,
            FrameLayout container,
            OnAdLoadStatusListener listener
    ) {
        showNativeInternal(
                activity, container, false, false, false, null, SmallNativeStyle.MEDIA, listener, false);
    }

    /** Compact — media on top → logo + text → full CTA. */
    public static void showCompactSmallNativeAd(Activity activity, FrameLayout container) {
        showCompactSmallNativeAd(activity, container, null);
    }

    public static void showCompactSmallNativeAd(
            Activity activity,
            FrameLayout container,
            OnAdLoadStatusListener listener
    ) {
        showNativeInternal(
                activity, container, false, false, false, null, SmallNativeStyle.COMPACT, listener, false);
    }

    static void showNativeWithCustomChain(
            Activity activity,
            FrameLayout container,
            boolean isBig,
            boolean isPostCallPlacement,
            List<Integer> customChain,
            OnAdLoadStatusListener listener
    ) {
        showNativeInternal(
                activity, container, isBig, false, isPostCallPlacement, customChain,
                isBig ? null : SmallNativeStyle.MEDIA, listener, false);
    }

    private static void showNativeInternal(
            Activity activity,
            FrameLayout container,
            boolean isBig,
            boolean useCardLayout,
            boolean isPostCallPlacement,
            List<Integer> overrideChain,
            SmallNativeStyle smallStyle,
            OnAdLoadStatusListener listener,
            boolean useReelsLayout
    ) {
        if (!AdUtils.isActivityValid(activity) || container == null) {
            if (listener != null) {
                listener.onAdFailed();
            }
            return;
        }

        String screenTag = container.getTag() != null ? String.valueOf(container.getTag()).trim() : "";
        boolean enabledByScreenFlag = isBig
                ? SessionManager.isScreenBigNativeEnabled(activity, screenTag)
                : SessionManager.isScreenSmallNativeEnabled(activity, screenTag);

        if (!enabledByScreenFlag || !AdUtils.isNetworkAvailable(activity)) {
            container.setVisibility(View.GONE);
            if (listener != null) {
                listener.onAdFailed();
            }
            return;
        }

        container.setVisibility(View.VISIBLE);
        container.removeAllViews();

        int layoutRes;
        if (useReelsLayout) {
            layoutRes = R.layout.put_reels_big_nativead;
        } else if (useCardLayout) {
            layoutRes = R.layout.put_card_nativead;
        } else if (isBig) {
            layoutRes = R.layout.put_big_nativead;
        } else if (smallStyle == SmallNativeStyle.INLINE) {
            layoutRes = R.layout.put_inline_small_nativead;
        } else if (smallStyle == SmallNativeStyle.COMPACT) {
            layoutRes = R.layout.put_compact_small_nativead;
        } else {
            layoutRes = R.layout.put_media_small_nativead;
        }
        View root = LayoutInflater.from(activity).inflate(layoutRes, container, false);
        if (useReelsLayout) {
            root.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }
        container.addView(root);
        flattenNativeChrome(root);

        ShimmerFrameLayout shimmer = root.findViewById(R.id.shimmer_view_container);
        NativeAdView nativeAdView = root.findViewById(R.id.native_ad_view);
        FrameLayout tpContainer = root.findViewById(R.id.tp_native_container);
        ViewGroup affiliateContainer = root.findViewById(R.id.affiliate_ad_container);

        if (shimmer != null) {
            shimmer.setVisibility(View.VISIBLE);
            shimmer.startShimmer();
        }

        // Rotate primary codes per show; fail array only if that turn fails.
        // overrideChain (uninstall/postcall) is already a rotated chain from caller.
        // Reels: dedicated rotate so each page can be Google / FB / Qureka (4), then full fail fill.
        List<Integer> chain;
        if (overrideChain != null && !overrideChain.isEmpty()) {
            chain = overrideChain;
        } else if (useReelsLayout) {
            chain = buildReelsNativeShowChain(activity);
        } else {
            chain = InterstitialAdManager.buildRotatedShowChain(
                    activity,
                    isBig ? SessionManager.KEY_BIG_NATIVE_PRIORITY : SessionManager.KEY_SMALL_NATIVE_PRIORITY,
                    isBig ? SessionManager.KEY_BIG_NATIVE_FAIL_PRIORITY : SessionManager.KEY_SMALL_NATIVE_FAIL_PRIORITY,
                    new int[]{1, 2, 3, 4}
            );
        }

        // Preload Google only when THIS page's turn is AdMob/AdX — else Qureka/FB never win a page.
        int turnCode = chain.isEmpty() ? 0 : chain.get(0);
        if (!isPostCallPlacement && (turnCode == 1 || turnCode == 2)) {
            boolean allowPreload = SessionManager.getBoolean(activity, SessionManager.KEY_NEED_PRELOAD_NTV, true)
                    || SessionManager.getBoolean(activity, SessionManager.KEY_PRELOAD_BIG_NTV, true);
            if (allowPreload) {
                NativeAd preloaded = ParallelPriorityPreloadNativeManager.getInstance(activity)
                        .consumeReadyPreloadNativeAd();
                if (preloaded != null) {
                    bindGoogleNativeAd(activity, preloaded, nativeAdView, shimmer, isBig, smallStyle);
                    ParallelPriorityPreloadNativeManager.preloadIfConfigured(activity);
                    if (listener != null) {
                        listener.onAdLoaded();
                    }
                    return;
                }
            }
        }

        tryNextNativeProvider(
                activity,
                container,
                shimmer,
                nativeAdView,
                tpContainer,
                affiliateContainer,
                screenTag,
                isBig,
                isPostCallPlacement,
                chain,
                0,
                smallStyle,
                listener,
                useReelsLayout
        );
    }

    private static void tryNextNativeProvider(
            Activity activity,
            FrameLayout outerContainer,
            ShimmerFrameLayout shimmer,
            NativeAdView nativeAdView,
            FrameLayout tpContainer,
            ViewGroup affiliateContainer,
            String screenTag,
            boolean isBig,
            boolean isPostCallPlacement,
            List<Integer> chain,
            int index,
            SmallNativeStyle smallStyle,
            OnAdLoadStatusListener listener,
            boolean useReelsLayout
    ) {
        if (!AdUtils.isActivityValid(activity) || index >= chain.size()) {
            BannerAdManager.stopShimmer(shimmer);
            outerContainer.setVisibility(View.GONE);
            if (listener != null) {
                listener.onAdFailed();
            }
            return;
        }

        int code = chain.get(index);
        if (code == 1 || code == 2) {
            String unitId;
            // Shared preloadnativeads IDs + rotating index for big & small; else static / tag units
            if (!isPostCallPlacement
                    && ParallelPriorityPreloadNativeManager.hasPreloadNativeAdsArray(activity)) {
                unitId = ParallelPriorityPreloadNativeManager.takeNextLiveUnitId(activity);
            } else {
                unitId = resolveNativeUnitId(activity, code == 1, isBig, isPostCallPlacement, screenTag);
            }
            // Show-rate: preload array miss / invalid → fall back to static / tag unit
            if (!SessionManager.isValidUnitId(unitId)) {
                unitId = resolveNativeUnitId(activity, code == 1, isBig, isPostCallPlacement, screenTag);
            }
            if (!SessionManager.isValidUnitId(unitId)) {
                tryNextNativeProvider(activity, outerContainer, shimmer, nativeAdView, tpContainer,
                        affiliateContainer, screenTag, isBig, isPostCallPlacement, chain, index + 1,
                        smallStyle, listener, useReelsLayout);
                return;
            }
            AdUtils.logD("Reels/Native Google code=" + code + " unit=" + unitId
                    + " reels=" + useReelsLayout);
            // AdMob (1) + AdX (2) both need OnPaidEventListener → Firebase ad_impression
            loadGoogleNativeAd(activity, unitId, true,
                    ad -> {
                        if (!AdUtils.isActivityValid(activity)) {
                            ad.destroy();
                            return;
                        }
                        bindGoogleNativeAd(activity, ad, nativeAdView, shimmer, isBig, smallStyle);
                        ParallelPriorityPreloadNativeManager.preloadIfConfigured(activity);
                        if (listener != null) {
                            listener.onAdLoaded();
                        }
                    },
                    () -> tryNextNativeProvider(activity, outerContainer, shimmer, nativeAdView, tpContainer,
                            affiliateContainer, screenTag, isBig, isPostCallPlacement, chain, index + 1,
                            smallStyle, listener, useReelsLayout));
        } else if (code == 3) {
            String fbUnitId = resolveFacebookNativeUnitId(activity, isBig, isPostCallPlacement, screenTag);
            if (!SessionManager.isValidUnitId(fbUnitId)) {
                tryNextNativeProvider(activity, outerContainer, shimmer, nativeAdView, tpContainer,
                        affiliateContainer, screenTag, isBig, isPostCallPlacement, chain, index + 1,
                        smallStyle, listener, useReelsLayout);
                return;
            }
            // FB via TradPlus TPNative — reels uses full-bleed layout
            loadTradPlusNativeAd(activity, fbUnitId, tpContainer, shimmer, isBig, useReelsLayout,
                    () -> {
                        if (listener != null) {
                            listener.onAdLoaded();
                        }
                    },
                    () -> tryNextNativeProvider(activity, outerContainer, shimmer, nativeAdView, tpContainer,
                            affiliateContainer, screenTag, isBig, isPostCallPlacement, chain, index + 1,
                            smallStyle, listener, useReelsLayout));
        } else if (code == 4) {
            if (bindAffiliateNative(activity, affiliateContainer, shimmer, isBig)) {
                if (listener != null) {
                    listener.onAdLoaded();
                }
            } else {
                tryNextNativeProvider(activity, outerContainer, shimmer, nativeAdView, tpContainer,
                        affiliateContainer, screenTag, isBig, isPostCallPlacement, chain, index + 1,
                        smallStyle, listener, useReelsLayout);
            }
        } else if (code == 5 || code == 6) {
            // 5/6 banner fill so native slot is never blank:
            // INLINE → smart/adaptive; MEDIA / COMPACT / BIG / REELS → medium rectangle (centered)
            final boolean useSmartBanner = code == 5
                    && !isBig
                    && smallStyle == SmallNativeStyle.INLINE;
            final AdSize size = useSmartBanner ? null : AdSize.MEDIUM_RECTANGLE;
            final boolean useAdaptive = useSmartBanner;
            final boolean centerBanner = useReelsLayout || isBig;
            BannerAdManager.stopShimmer(shimmer);
            if (nativeAdView != null) {
                nativeAdView.setVisibility(View.GONE);
            }
            if (affiliateContainer != null) {
                affiliateContainer.setVisibility(View.GONE);
            }
            if (tpContainer != null) {
                tpContainer.setVisibility(View.VISIBLE);
                if (centerBanner) {
                    FrameLayout.LayoutParams tpLp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT);
                    tpContainer.setLayoutParams(tpLp);
                }
                List<Integer> bannerChain = InterstitialAdManager.buildRotatedShowChain(
                        activity,
                        SessionManager.KEY_BANNER_PRIORITY,
                        SessionManager.KEY_BANNER_FAIL_PRIORITY,
                        new int[]{1, 2, 3}
                );
                BannerAdManager.showBannerWithChain(
                        activity,
                        tpContainer,
                        screenTag,
                        bannerChain,
                        size,
                        useAdaptive,
                        false,
                        centerBanner,
                        new BannerAdManager.OnBannerLoadListener() {
                            @Override
                            public void onAdLoaded() {
                                if (listener != null) {
                                    listener.onAdLoaded();
                                }
                            }

                            @Override
                            public void onAdFailed() {
                                tpContainer.setVisibility(View.GONE);
                                tryNextNativeProvider(activity, outerContainer, shimmer, nativeAdView,
                                        tpContainer, affiliateContainer, screenTag, isBig,
                                        isPostCallPlacement, chain, index + 1, smallStyle,
                                        listener, useReelsLayout);
                            }
                        });
            } else {
                tryNextNativeProvider(activity, outerContainer, shimmer, nativeAdView, tpContainer,
                        affiliateContainer, screenTag, isBig, isPostCallPlacement, chain, index + 1,
                        smallStyle, listener, useReelsLayout);
            }
        } else {
            tryNextNativeProvider(activity, outerContainer, shimmer, nativeAdView, tpContainer,
                    affiliateContainer, screenTag, isBig, isPostCallPlacement, chain, index + 1,
                    smallStyle, listener, useReelsLayout);
        }
    }

    /**
     * Each reels ad page advances primary (incl. Qureka/4 when creatives exist),
     * then fail waterfall, then hard append 1→2→3→4→5 so the page still fills.
     */
    private static List<Integer> buildReelsNativeShowChain(Context context) {
        ArrayList<Integer> primary = new ArrayList<>(
                SessionManager.getIntList(context, SessionManager.KEY_BIG_NATIVE_PRIORITY));
        if (primary.isEmpty()) {
            Collections.addAll(primary, 1, 2, 3, 4);
        }
        if (hasQurekaOrAffiliateCreative(context) && !primary.contains(4)) {
            primary.add(4);
        }
        int idx = Math.floorMod(REELS_NATIVE_CURSOR.getAndIncrement(), primary.size());
        int turn = primary.get(idx);
        ArrayList<Integer> chain = new ArrayList<>();
        chain.add(turn);
        for (Integer fail : SessionManager.getIntList(context, SessionManager.KEY_BIG_NATIVE_FAIL_PRIORITY)) {
            if (fail != null && !chain.contains(fail)) {
                chain.add(fail);
            }
        }
        AdUtils.logD("Reels native turn=" + turn + " chain=" + ensureReelsMaxFillChain(chain));
        return ensureReelsMaxFillChain(chain);
    }

    private static boolean hasQurekaOrAffiliateCreative(Context context) {
        if (!SessionManager.getStringList(context, SessionManager.KEY_AFFILIATE_HEADLINE).isEmpty()) {
            return true;
        }
        if (!SessionManager.getStringList(context, SessionManager.KEY_NTV_IMAGE_LIST).isEmpty()) {
            return true;
        }
        if (!SessionManager.getStringList(context, SessionManager.KEY_QUREKA_LINKS).isEmpty()) {
            return true;
        }
        String link = SessionManager.getString(context, SessionManager.KEY_AFFILIATE_AD_LINK, "");
        return !TextUtils.isEmpty(link);
    }

    /** Reels pages must fill: keep rotate order, then append any missing of 1→2→3→4→5 (MREC last). */
    private static List<Integer> ensureReelsMaxFillChain(List<Integer> chain) {
        ArrayList<Integer> out = new ArrayList<>();
        if (chain != null) {
            for (Integer code : chain) {
                if (code != null && !out.contains(code)) {
                    out.add(code);
                }
            }
        }
        for (int code : new int[]{1, 2, 3, 4, 5}) {
            if (!out.contains(code)) {
                out.add(code);
            }
        }
        return Collections.unmodifiableList(out);
    }

    private static String resolveNativeUnitId(
            Context context,
            boolean isAdMob,
            boolean isBig,
            boolean isPostCall,
            String screenTag
    ) {
        if (isPostCall) {
            String key = isAdMob
                    ? SessionManager.KEY_POSTCALL_ADMOB_BIGNATIVE
                    : SessionManager.KEY_POSTCALL_ADX_BIGNATIVE;
            return SessionManager.resolveAdUnitForTag(context, key, screenTag);
        }
        if (isBig) {
            String bigTagPrefix = isAdMob ? "admobbignative" : "adxbignative";
            String fromBigTag = SessionManager.resolveAdUnitForTag(context, bigTagPrefix, screenTag);
            if (SessionManager.isValidUnitId(fromBigTag)) {
                return fromBigTag;
            }
            String baseKey = isAdMob ? SessionManager.KEY_ADMOB_NATIVE : SessionManager.KEY_ADX_NATIVE;
            return SessionManager.resolveAdUnitForTag(context, baseKey, screenTag);
        } else {
            String baseKey = isAdMob ? SessionManager.KEY_ADMOB_SMALL_NATIVE : SessionManager.KEY_ADX_SMALL_NATIVE;
            return SessionManager.resolveAdUnitForTag(context, baseKey, screenTag);
        }
    }

    private static String resolveFacebookNativeUnitId(
            Context context,
            boolean isBig,
            boolean isPostCall,
            String screenTag
    ) {
        if (isPostCall) {
            return SessionManager.resolveAdUnitForTag(context, SessionManager.KEY_POSTCALL_FB_BIGNATIVE, screenTag);
        }
        if (isBig) {
            String fromBigTag = SessionManager.resolveAdUnitForTag(context, "fbbignative", screenTag);
            if (SessionManager.isValidUnitId(fromBigTag)) {
                return fromBigTag;
            }
            return SessionManager.resolveAdUnitForTag(context, SessionManager.KEY_FB_NATIVE, screenTag);
        }
        return SessionManager.resolveAdUnitForTag(context, SessionManager.KEY_FB_SMALL_NATIVE, screenTag);
    }

    private interface GoogleNativeSuccess {
        void onLoaded(NativeAd ad);
    }

    private static void loadGoogleNativeAd(
            Context context,
            String unitId,
            boolean attachAdxAnalytics,
            GoogleNativeSuccess onSuccess,
            Runnable onFailure
    ) {
        final Context appContext = context.getApplicationContext();
        final AtomicBoolean settled = new AtomicBoolean(false);
        AdLoader loader = new AdLoader.Builder(appContext, unitId)
                .forNativeAd(nativeAd -> {
                    if (settled.compareAndSet(false, true)) {
                        if (attachAdxAnalytics) {
                            AdAnalytics.attachAdxPaidListener(appContext, nativeAd, unitId);
                        }
                        onSuccess.onLoaded(nativeAd);
                    } else {
                        nativeAd.destroy();
                    }
                })
                .withAdListener(new AdListener() {
                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError loadAdError) {
                        if (settled.compareAndSet(false, true)) {
                            onFailure.run();
                        }
                    }
                })
                .build();
        loader.loadAd(new AdRequest.Builder().build());
    }

    private static void bindGoogleNativeAd(
            Activity activity,
            NativeAd nativeAd,
            NativeAdView adView,
            ShimmerFrameLayout shimmer,
            boolean isBig,
            SmallNativeStyle smallStyle
    ) {
        BannerAdManager.stopShimmer(shimmer);
        if (adView == null) {
            nativeAd.destroy();
            return;
        }
        adView.setVisibility(View.VISIBLE);

        View cardRoot = adView.findViewById(R.id.ad_card_root);
        MediaView mediaView = adView.findViewById(R.id.ad_media);
        ImageView customImgView = adView.findViewById(R.id.iv_custom_ntv_img);
        ImageView iconView = adView.findViewById(R.id.ad_app_icon);
        TextView headlineView = adView.findViewById(R.id.ad_headline);
        TextView bodyView = adView.findViewById(R.id.ad_body);
        Button ctaButton = adView.findViewById(R.id.ad_call_to_action);

        adView.setHeadlineView(headlineView);
        adView.setBodyView(bodyView);
        adView.setCallToActionView(ctaButton);

        final boolean isNtvImg = SessionManager.getBoolean(activity, SessionManager.KEY_IS_NTV_IMG, false);
        final String customImageUrl = isNtvImg ? takeNextNtvImageUrl(activity) : "";
        final boolean mediaStyleSmall = !isBig && smallStyle == SmallNativeStyle.MEDIA;
        final boolean compactStyleSmall = !isBig && smallStyle == SmallNativeStyle.COMPACT;
        // MEDIA: left slot = isntvimg Glide / native icon. COMPACT/BIG: top media + real logo.
        final boolean glideIntoIconSlot = isNtvImg && mediaStyleSmall && iconView != null
                && !TextUtils.isEmpty(customImageUrl);
        final boolean topMediaOverlay = isBig || compactStyleSmall;

        if (headlineView != null) {
            headlineView.setText(nativeAd.getHeadline() != null ? nativeAd.getHeadline() : "");
        }
        if (bodyView != null) {
            if (nativeAd.getBody() != null) {
                bodyView.setVisibility(View.VISIBLE);
                bodyView.setText(nativeAd.getBody());
            } else {
                bodyView.setVisibility(View.INVISIBLE);
            }
        }
        if (ctaButton != null) {
            if (nativeAd.getCallToAction() != null) {
                ctaButton.setVisibility(View.VISIBLE);
                ctaButton.setText(nativeAd.getCallToAction());
            } else {
                ctaButton.setVisibility(View.INVISIBLE);
            }
        }

        if (topMediaOverlay) {
            // Big OR compact: media on top + app logo below
            adView.setIconView(iconView);
            applyNativeIconDrawable(iconView, nativeAd);
            if (isNtvImg && customImgView != null && mediaView != null) {
                customImgView.setVisibility(View.VISIBLE);
                mediaView.setVisibility(View.INVISIBLE);
                if (AdUtils.isActivityValid(activity) && !TextUtils.isEmpty(customImageUrl)) {
                    Glide.with(activity).load(customImageUrl).into(customImgView);
                }
            } else if (mediaView != null) {
                if (customImgView != null) {
                    customImgView.setVisibility(View.INVISIBLE);
                }
                mediaView.setVisibility(View.VISIBLE);
                adView.setMediaView(mediaView);
                if (nativeAd.getMediaContent() != null) {
                    mediaView.setMediaContent(nativeAd.getMediaContent());
                }
            }
        } else if (mediaStyleSmall) {
            // Left image = isntvimg Glide OR native icon; MediaView INVISIBLE
            if (mediaView != null) {
                mediaView.setVisibility(View.INVISIBLE);
            }
            if (glideIntoIconSlot) {
                if (customImgView != null) {
                    customImgView.setVisibility(View.INVISIBLE);
                }
                iconView.setVisibility(View.VISIBLE);
                if (AdUtils.isActivityValid(activity)) {
                    Glide.with(activity).load(customImageUrl).into(iconView);
                }
            } else {
                adView.setIconView(iconView);
                if (customImgView != null) {
                    customImgView.setVisibility(View.INVISIBLE);
                }
                if (iconView != null) {
                    if (hasNativeIconDrawable(nativeAd)) {
                        iconView.setVisibility(View.VISIBLE);
                        iconView.setImageDrawable(nativeAd.getIcon().getDrawable());
                    } else if (mediaView != null && nativeAd.getMediaContent() != null) {
                        iconView.setVisibility(View.INVISIBLE);
                        mediaView.setVisibility(View.VISIBLE);
                        adView.setMediaView(mediaView);
                        mediaView.setMediaContent(nativeAd.getMediaContent());
                    } else {
                        iconView.setVisibility(View.INVISIBLE);
                    }
                }
            }
        } else {
            // INLINE only — list row, real app logo, no media strip
            adView.setIconView(iconView);
            applyNativeIconDrawable(iconView, nativeAd);
            if (mediaView != null) {
                mediaView.setVisibility(View.GONE);
            }
            if (customImgView != null) {
                customImgView.setVisibility(View.GONE);
            }
        }

        applyNativeServerColors(activity, isBig, cardRoot, headlineView, bodyView, ctaButton);
        try {
            adView.setNativeAd(nativeAd);
        } catch (Throwable t) {
            AdUtils.logE("setNativeAd failed", t);
            nativeAd.destroy();
            return;
        }

        // Re-assert after setNativeAd
        if (topMediaOverlay && isNtvImg && customImgView != null && mediaView != null) {
            mediaView.setVisibility(View.INVISIBLE);
            customImgView.setVisibility(View.VISIBLE);
            if (AdUtils.isActivityValid(activity) && !TextUtils.isEmpty(customImageUrl)) {
                Glide.with(activity).load(customImageUrl).into(customImgView);
            }
        } else if (glideIntoIconSlot && iconView != null) {
            iconView.setVisibility(View.VISIBLE);
            if (mediaView != null) {
                mediaView.setVisibility(View.INVISIBLE);
            }
            if (AdUtils.isActivityValid(activity)) {
                Glide.with(activity).load(customImageUrl).into(iconView);
            }
        } else if (!isBig && smallStyle == SmallNativeStyle.INLINE && hasNativeIconDrawable(nativeAd)) {
            applyNativeIconDrawable(iconView, nativeAd);
        } else if (topMediaOverlay && hasNativeIconDrawable(nativeAd)) {
            applyNativeIconDrawable(iconView, nativeAd);
        }
    }

    /** Square, borderless, zero-padding card + media (big & small). */
    private static void flattenNativeChrome(View root) {
        if (root == null) {
            return;
        }
        if (root instanceof ViewGroup) {
            ((ViewGroup) root).setClipChildren(false);
            ((ViewGroup) root).setClipToPadding(false);
        }
        View card = root.findViewById(R.id.ad_card_root);
        if (card != null) {
            card.setPadding(0, 0, 0, 0);
            card.setClipToOutline(false);
        }
        MediaView mediaView = root.findViewById(R.id.ad_media);
        if (mediaView != null) {
            mediaView.setPadding(0, 0, 0, 0);
            mediaView.setClipToOutline(false);
        }
        View affiliate = root.findViewById(R.id.affiliate_ad_container);
        if (affiliate != null) {
            affiliate.setPadding(0, 0, 0, 0);
            affiliate.setClipToOutline(false);
        }
    }

    /**
     * After TradPlus binds FB media into {@code tp_native_main_image}, FAN often injects an extra
     * CTA button inside the media container (covers our bottom sheet). Hide those extras and
     * force MediaView to fill the media region only.
     */
    private static void sanitizeTradPlusReelsLayout(ViewGroup root) {
        if (root == null) {
            return;
        }
        View bottom = root.findViewById(R.id.tp_reels_bottom_sheet);
        if (bottom != null) {
            bottom.bringToFront();
            bottom.setElevation(24f);
        }
        View media = root.findViewById(R.id.tp_native_main_image);
        if (media instanceof ViewGroup) {
            pinMediaViewsAndHideInjectedCtas((ViewGroup) media);
        }
        Button ourCta = root.findViewById(R.id.tp_native_cta_btn);
        if (ourCta != null) {
            ourCta.bringToFront();
            ourCta.setElevation(28f);
        }
    }

    private static void pinMediaViewsAndHideInjectedCtas(ViewGroup mediaRoot) {
        for (int i = 0; i < mediaRoot.getChildCount(); i++) {
            View child = mediaRoot.getChildAt(i);
            if (child == null) {
                continue;
            }
            int id = child.getId();
            if (id == R.id.tp_ad_choices_container || id == R.id.tp_native_ad_choice) {
                continue;
            }
            if (id == R.id.tp_mopub_native_main_image || id == R.id.iv_tp_custom_ntv_img) {
                ViewGroup.LayoutParams lp = child.getLayoutParams();
                if (lp != null) {
                    lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    child.setLayoutParams(lp);
                }
                continue;
            }
            String cls = child.getClass().getName();
            boolean isMediaSurface = cls.contains("MediaView")
                    || cls.contains("media.Media")
                    || cls.contains("TextureView")
                    || cls.contains("Video");
            if (isMediaSurface) {
                ViewGroup.LayoutParams lp = child.getLayoutParams();
                if (lp == null) {
                    lp = new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT);
                } else {
                    lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                }
                child.setLayoutParams(lp);
                child.setElevation(0f);
                continue;
            }
            // FB injects Install CTA / labels inside media — hide so only our bottom CTA shows
            if (child instanceof Button
                    || child instanceof android.widget.Button
                    || (child instanceof TextView && !(child instanceof ImageView))) {
                CharSequence text = child instanceof TextView ? ((TextView) child).getText() : null;
                if (child instanceof Button
                        || (text != null && text.length() > 0
                        && (String.valueOf(text).toLowerCase(java.util.Locale.US).contains("install")
                        || String.valueOf(text).toLowerCase(java.util.Locale.US).contains("download")
                        || String.valueOf(text).toLowerCase(java.util.Locale.US).contains("open")
                        || String.valueOf(text).toLowerCase(java.util.Locale.US).contains("learn")))) {
                    child.setVisibility(View.GONE);
                    continue;
                }
            }
            if (child instanceof ViewGroup) {
                pinMediaViewsAndHideInjectedCtas((ViewGroup) child);
            }
        }
    }

    private static boolean hasNativeIconDrawable(NativeAd nativeAd) {
        return nativeAd != null
                && nativeAd.getIcon() != null
                && nativeAd.getIcon().getDrawable() != null;
    }

    private static void applyNativeIconDrawable(ImageView iconView, NativeAd nativeAd) {
        if (iconView == null) {
            return;
        }
        if (hasNativeIconDrawable(nativeAd)) {
            iconView.setVisibility(View.VISIBLE);
            iconView.setImageDrawable(nativeAd.getIcon().getDrawable());
        } else {
            iconView.setVisibility(View.INVISIBLE);
        }
    }

    private static void loadTradPlusNativeAd(
            Activity activity,
            String unitId,
            FrameLayout tpContainer,
            ShimmerFrameLayout shimmer,
            boolean isBig,
            boolean useReelsLayout,
            Runnable onSuccess,
            Runnable onFailure
    ) {
        if (tpContainer == null) {
            onFailure.run();
            return;
        }
        final Context appContext = activity.getApplicationContext();
        try {
            // Facebook native via TradPlus TPNative (priority code 3)
            TPNative tpNative = new TPNative(appContext, unitId);
            tpNative.setAdListener(new NativeAdListener() {
                @Override
                public void onAdLoaded(TPAdInfo tpAdInfo, TPBaseAd tpBaseAd) {
                    if (!AdUtils.isActivityValid(activity) || !tpNative.isReady()) {
                        tpNative.onDestroy();
                        onFailure.run();
                        return;
                    }
                    BannerAdManager.stopShimmer(shimmer);
                    tpContainer.setVisibility(View.VISIBLE);
                    if (useReelsLayout) {
                        FrameLayout.LayoutParams tpLp = new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT);
                        tpContainer.setLayoutParams(tpLp);
                    }
                    int layoutId = useReelsLayout
                            ? R.layout.tp_reels_big_native
                            : (isBig ? R.layout.tp_big_native : R.layout.tp_native_banner_ad);
                    tpNative.showAd(tpContainer, layoutId);
                    applyNativeServerColorsToTradPlus(activity, isBig, tpContainer);
                    // FB/TradPlus: same isntvimg gate as AdMob/AdX
                    applyNetworkCustomNativeImage(activity, tpContainer);
                    if (useReelsLayout) {
                        // FB MediaView often injects CTA asynchronously after bind — sanitize twice.
                        tpContainer.post(() -> sanitizeTradPlusReelsLayout(tpContainer));
                        tpContainer.postDelayed(() -> sanitizeTradPlusReelsLayout(tpContainer), 400);
                    }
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
                    tpContainer.setVisibility(View.GONE);
                    onFailure.run();
                }

                @Override
                public void onAdLoadFailed(TPAdError tpAdError) {
                    tpNative.onDestroy();
                    onFailure.run();
                }

                @Override
                public void onAdClosed(TPAdInfo tpAdInfo) {
                }
            });
            tpNative.loadAd();
        } catch (Throwable t) {
            AdUtils.logE("TradPlus native error", t);
            onFailure.run();
        }
    }

    private static boolean bindAffiliateNative(
            Activity activity,
            ViewGroup affiliateContainer,
            ShimmerFrameLayout shimmer,
            boolean isBig
    ) {
        if (affiliateContainer == null) {
            return false;
        }
        AffiliateAdModel model = getNextAffiliateAd(activity);
        if (model == null || !model.isValid()) {
            return false;
        }
        BannerAdManager.stopShimmer(shimmer);
        affiliateContainer.setVisibility(View.VISIBLE);

        ImageView ivMedia = affiliateContainer.findViewById(R.id.iv_aff_media);
        ImageView ivLogo = affiliateContainer.findViewById(R.id.iv_aff_logo);
        TextView tvHeadline = affiliateContainer.findViewById(R.id.tv_aff_headline);
        TextView tvSubtext = affiliateContainer.findViewById(R.id.tv_aff_subtext);
        Button btnCta = affiliateContainer.findViewById(R.id.btn_aff_cta);

        if (tvHeadline != null) {
            tvHeadline.setText(model.getHeadline());
        }
        if (tvSubtext != null) {
            tvSubtext.setText(model.getSubtext());
        }
        if (btnCta != null) {
            btnCta.setText(TextUtils.isEmpty(model.getButtonText())
                    ? activity.getString(R.string.sa_sponsored)
                    : model.getButtonText());
        }
        // Qureka/affiliate: ALWAYS use ntvimageList when present — never gate on isntvimg
        String bannerUrl = getNextQurekaNativeImage(activity);
        if (!AdUtils.isActivityValid(activity)) {
            return false;
        }
        if (ivMedia != null) {
            if (!TextUtils.isEmpty(bannerUrl)) {
                ivMedia.setVisibility(View.VISIBLE);
                Glide.with(activity).load(bannerUrl).into(ivMedia);
            } else {
                ivMedia.setVisibility(View.GONE);
            }
        }
        if (ivLogo != null) {
            if (ivMedia == null && !TextUtils.isEmpty(bannerUrl)) {
                // Small Qureka: no hero slot — show ntvimageList in logo
                Glide.with(activity).load(bannerUrl).into(ivLogo);
            } else if (!TextUtils.isEmpty(model.getLogoUrl())) {
                Glide.with(activity).load(model.getLogoUrl()).into(ivLogo);
            }
        }

        applyNativeServerColors(activity, isBig, affiliateContainer, tvHeadline, tvSubtext, btnCta);

        View.OnClickListener clickListener = v ->
                QurekaAdManager.openCustomLink(activity, model.getLinkUrl(), null);
        affiliateContainer.setOnClickListener(clickListener);
        if (btnCta != null) {
            btnCta.setOnClickListener(clickListener);
        }
        if (ivMedia != null) {
            ivMedia.setOnClickListener(clickListener);
        }
        return true;
    }

    private static synchronized AffiliateAdModel getNextAffiliateAd(Context context) {
        List<String> headlines = SessionManager.getStringList(context, SessionManager.KEY_AFFILIATE_HEADLINE);
        List<String> logos = SessionManager.getStringList(context, SessionManager.KEY_AFFILIATE_LOGO);
        List<String> subtexts = SessionManager.getStringList(context, SessionManager.KEY_AFFILIATE_SUBTEXT);
        List<String> buttons = SessionManager.getStringList(context, SessionManager.KEY_AFFILIATE_BUTTON);
        String link = SessionManager.getString(context, SessionManager.KEY_AFFILIATE_AD_LINK, "");
        if (TextUtils.isEmpty(link)) {
            link = QurekaAdManager.getNextQurekaUrl(context);
        }

        // Qureka image-only (no affiliate headlines) still valid for reels full-bleed
        if (headlines.isEmpty()) {
            if (TextUtils.isEmpty(link)
                    && SessionManager.getStringList(context, SessionManager.KEY_NTV_IMAGE_LIST).isEmpty()
                    && SessionManager.getStringList(context, SessionManager.KEY_QUREKA_LINKS).isEmpty()) {
                return null;
            }
            if (TextUtils.isEmpty(link)) {
                link = QurekaAdManager.getNextQurekaUrl(context);
            }
            if (TextUtils.isEmpty(link)) {
                return null;
            }
            return new AffiliateAdModel("", "Sponsored", "", "Open", link);
        }

        int idx = affiliateRotationIndex % headlines.size();
        affiliateRotationIndex = (affiliateRotationIndex + 1) % headlines.size();

        String logo = logos.isEmpty() ? "" : logos.get(idx % logos.size());
        String headline = headlines.get(idx);
        String subtext = subtexts.isEmpty() ? "" : subtexts.get(idx % subtexts.size());
        String button = buttons.isEmpty() ? "" : buttons.get(idx % buttons.size());
        return new AffiliateAdModel(logo, headline, subtext, button, link);
    }

    /**
     * AdMob / AdX / FB only — requires {@code isntvimg=true} + {@code ntvimageList}/{@code ntvimage}.
     * Qureka/affiliate must NOT call this.
     */
    private static synchronized String getNextNetworkCustomNativeImage(Context context) {
        if (!SessionManager.getBoolean(context, SessionManager.KEY_IS_NTV_IMG, false)) {
            return "";
        }
        String url = takeNextNtvImageUrl(context);
        if (TextUtils.isEmpty(url)) {
            AdUtils.logD("isntvimg=true but ntvimageList/ntvimage empty");
        }
        return url;
    }

    /** Qureka/affiliate (code 4) — no isntvimg check. */
    private static synchronized String getNextQurekaNativeImage(Context context) {
        return takeNextNtvImageUrl(context);
    }

    private static void applyNetworkCustomNativeImage(Activity activity, ViewGroup root) {
        if (activity == null || root == null) {
            return;
        }
        String url = getNextNetworkCustomNativeImage(activity);
        if (TextUtils.isEmpty(url)) {
            return;
        }
        ImageView overlay = root.findViewById(R.id.iv_tp_custom_ntv_img);
        if (overlay != null) {
            overlay.setVisibility(View.VISIBLE);
            Glide.with(activity).load(url).into(overlay);
            return;
        }
        ImageView main = root.findViewById(R.id.tp_mopub_native_main_image);
        if (main != null) {
            Glide.with(activity).load(url).into(main);
        }
    }

    /** Shared rotate for AdMob/AdX/FB native + FullNativeScreen (SAX GetNativeImageLink). */
    static String takeNextNtvImageUrl(Context context) {
        List<String> urls = SessionManager.getStringList(context, SessionManager.KEY_NTV_IMAGE_LIST);
        if (urls.isEmpty()) {
            return "";
        }
        String url = urls.get(customNativeImageIndex % urls.size());
        customNativeImageIndex = (customNativeImageIndex + 1) % urls.size();
        return url;
    }

    private static void applyNativeServerColors(
            Context context,
            boolean isBig,
            View bgView,
            TextView headlineView,
            TextView bodyView,
            Button ctaButton
    ) {
        String bgKey = isBig ? SessionManager.KEY_BIGNATIVE_BG_COLOR : SessionManager.KEY_SMALLNATIVE_BG_COLOR;
        String btnKey = isBig ? SessionManager.KEY_BIGNATIVE_BTN_COLOR : SessionManager.KEY_SMALLNATIVE_BTN_COLOR;
        String btnTxtKey = isBig
                ? SessionManager.KEY_BIGNATIVE_BTN_TEXT_COLOR
                : SessionManager.KEY_SMALLNATIVE_BTN_TEXT_COLOR;
        String headKey = isBig
                ? SessionManager.KEY_BIGNATIVE_HEADLINE_COLOR
                : SessionManager.KEY_SMALLNATIVE_HEADLINE_COLOR;
        String bodyKey = isBig ? SessionManager.KEY_BIGNATIVE_BODY_COLOR : SessionManager.KEY_SMALLNATIVE_BODY_COLOR;

        String bgHex = SessionManager.getNativeThemeColor(context, bgKey, "");
        if (bgView != null && !TextUtils.isEmpty(bgHex)) {
            int color = AdUtils.parseColorSafe(bgHex, Color.WHITE);
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setShape(GradientDrawable.RECTANGLE);
            cardBg.setColor(color);
            cardBg.setCornerRadius(0f);
            // No stroke — border-less full-width native
            bgView.setBackground(cardBg);
        }

        String btnHex = SessionManager.getNativeThemeColor(context, btnKey, "");
        if (ctaButton != null && !TextUtils.isEmpty(btnHex)) {
            int btnColor = AdUtils.parseColorSafe(btnHex, Color.parseColor("#1A73E8"));
            ViewCompat.setBackgroundTintList(ctaButton, ColorStateList.valueOf(btnColor));
        }

        String btnTxtHex = SessionManager.getNativeThemeColor(context, btnTxtKey, "");
        if (ctaButton != null && !TextUtils.isEmpty(btnTxtHex)) {
            ctaButton.setTextColor(AdUtils.parseColorSafe(btnTxtHex, Color.WHITE));
        }

        String headHex = SessionManager.getNativeThemeColor(context, headKey, "");
        if (headlineView != null && !TextUtils.isEmpty(headHex)) {
            headlineView.setTextColor(AdUtils.parseColorSafe(headHex, Color.BLACK));
        }

        String bodyHex = SessionManager.getNativeThemeColor(context, bodyKey, "");
        if (bodyView != null && !TextUtils.isEmpty(bodyHex)) {
            bodyView.setTextColor(AdUtils.parseColorSafe(bodyHex, Color.DKGRAY));
        }
    }

    private static void applyNativeServerColorsToTradPlus(Context context, boolean isBig, ViewGroup root) {
        if (root == null) {
            return;
        }
        View card = root.findViewById(R.id.tp_native_card_root);
        TextView title = root.findViewById(R.id.tp_native_title);
        TextView body = root.findViewById(R.id.tp_native_text);
        Button cta = root.findViewById(R.id.tp_native_cta_btn);
        applyNativeServerColors(context, isBig, card, title, body, cta);
    }
}
