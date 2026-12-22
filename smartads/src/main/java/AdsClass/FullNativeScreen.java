package AdsClass;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;

import com.bumptech.glide.Glide;
import com.google.android.gms.ads.MediaContent;
import com.google.android.gms.ads.nativead.MediaView;
import com.google.android.gms.ads.nativead.NativeAd;
import com.google.android.gms.ads.nativead.NativeAdView;
import com.smartads.sdk.R;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.AdUtils;
import Helpers.FullScreenLoadingDialog;
import Helpers.SessionManager;
import Models.AdUnitEcpmItem;

/**
 * Full-screen Native Ad Activity — prefers preloaded {@code fullnativeads}, else live-loads one.
 */
public class FullNativeScreen extends AppCompatActivity {

    private static volatile Runnable pendingCloseCallback;
    private static volatile NativeAd pendingLiveNativeAd;

    private NativeAd nativeAd;
    private CountDownTimer closeTimer;
    private boolean canClose = false;

    public static boolean launch(Activity activity, Runnable onClosed) {
        if (!AdUtils.isActivityValid(activity)) {
            return false;
        }
        if (ParallelPriorityNativeManager.getInstance(activity).hasReadyAd()) {
            pendingCloseCallback = onClosed;
            pendingLiveNativeAd = null;
            AppOpenManager.setAdCurrentlyShowing(true);
            activity.startActivity(new Intent(activity, FullNativeScreen.class));
            return true;
        }
        return false;
    }

    /**
     * Preload if ready, otherwise live-load first {@code fullnativeads} unit then open.
     * Calls {@code onFailed} if nothing can be shown.
     */
    public static void launchPreloadOrLive(Activity activity, Runnable onClosed, Runnable onFailed) {
        if (!AdUtils.isActivityValid(activity)) {
            if (onFailed != null) {
                onFailed.run();
            }
            return;
        }
        if (launch(activity, onClosed)) {
            AdUtils.logD("FullNative showing PRELOADED");
            return;
        }
        List<AdUnitEcpmItem> units = ParallelPriorityNativeManager.resolveUnits(activity);
        if (units == null || units.isEmpty()) {
            AdUtils.logD("FullNative fail: fullnativeads empty — skip (no invent from other keys)");
            ParallelPriorityNativeManager.preloadIfConfigured(activity);
            if (onFailed != null) {
                onFailed.run();
            }
            return;
        }
        AdUtils.logD("FullNative preload miss — live load units=" + units.size());
        final AtomicBoolean settled = new AtomicBoolean(false);
        final FullScreenLoadingDialog dialog = FullScreenLoadingDialog.showSafe(activity, "Ad Loading...");
        tryLoadNativeAt(activity, units, 0, settled, dialog, onClosed, onFailed);
    }

    private static void tryLoadNativeAt(
            Activity activity,
            List<AdUnitEcpmItem> units,
            int index,
            AtomicBoolean settled,
            FullScreenLoadingDialog dialog,
            Runnable onClosed,
            Runnable onFailed
    ) {
        if (!AdUtils.isActivityValid(activity) || index >= units.size()) {
            FullScreenLoadingDialog.dismissSafe(dialog, activity);
            ParallelPriorityNativeManager.preloadIfConfigured(activity);
            if (settled.compareAndSet(false, true) && onFailed != null) {
                onFailed.run();
            }
            return;
        }
        AdUnitEcpmItem item = units.get(index);
        ParallelPriorityNativeManager.loadSingleNativeAd(
                activity.getApplicationContext(),
                item,
                new ParallelAdLoaderBase.LoadCallback<NativeAd>() {
                    @Override
                    public void onLoaded(NativeAd ad) {
                        if (!settled.compareAndSet(false, true)) {
                            ad.destroy();
                            return;
                        }
                        FullScreenLoadingDialog.dismissSafe(dialog, activity);
                        if (!AdUtils.isActivityValid(activity)) {
                            ad.destroy();
                            if (onFailed != null) {
                                onFailed.run();
                            }
                            return;
                        }
                        pendingLiveNativeAd = ad;
                        pendingCloseCallback = onClosed;
                        AppOpenManager.setAdCurrentlyShowing(true);
                        activity.startActivity(new Intent(activity, FullNativeScreen.class));
                        ParallelPriorityNativeManager.preloadIfConfigured(activity);
                    }

                    @Override
                    public void onFailed(String reason) {
                        tryLoadNativeAt(activity, units, index + 1, settled, dialog, onClosed, onFailed);
                    }
                });
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_full_native_screen);
        // After setContentView so DecorView exists (API 30+ InsetsController NPE)
        AdUtils.applyFullscreenImmersiveFlags(this);

        nativeAd = pendingLiveNativeAd;
        pendingLiveNativeAd = null;
        if (nativeAd == null) {
            nativeAd = ParallelPriorityNativeManager.getInstance(this).consumeReadyNativeAd();
        }
        if (nativeAd == null) {
            finishAndNotify();
            return;
        }

        View root = findViewById(R.id.full_native_root);
        View cardBg = findViewById(R.id.full_native_card_bg);
        View bottomStrip = findViewById(R.id.full_ad_bottom);
        NativeAdView adView = findViewById(R.id.full_native_ad_view);
        MediaView mediaView = findViewById(R.id.full_ad_media);
        ImageView ambientBg = findViewById(R.id.full_ad_ambient_bg);
        ImageView customImage = findViewById(R.id.full_ad_custom_image);
        ImageView iconView = findViewById(R.id.full_ad_app_icon);
        TextView headlineView = findViewById(R.id.full_ad_headline);
        TextView bodyView = findViewById(R.id.full_ad_body);
        Button ctaButton = findViewById(R.id.full_ad_call_to_action);
        TextView tvPrompt = findViewById(R.id.tv_nt_prompt);

        populateNativeAdView(
                nativeAd, adView, mediaView, ambientBg, customImage, iconView, headlineView, bodyView, ctaButton);
        applyBigNativeColors(root, cardBg, bottomStrip, headlineView, bodyView, ctaButton);

        boolean showNtPrompt = SessionManager.getBoolean(this, SessionManager.KEY_NT_DIALOG, false);
        String ntText = SessionManager.getString(this, SessionManager.KEY_NT_TEXT, "");
        if (showNtPrompt && !TextUtils.isEmpty(ntText) && tvPrompt != null) {
            tvPrompt.setText(ntText);
            tvPrompt.setVisibility(View.VISIBLE);
        }

        // System back blocked until X is visible (canClose)
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (canClose) {
                    finishAndNotify();
                }
                // else consume — no close
            }
        });

        setupCloseCountdown();
    }

    private void populateNativeAdView(
            NativeAd ad,
            NativeAdView adView,
            MediaView mediaView,
            ImageView ambientBg,
            ImageView customImage,
            ImageView iconView,
            TextView headlineView,
            TextView bodyView,
            Button ctaButton
    ) {
        adView.setHeadlineView(headlineView);
        adView.setBodyView(bodyView);
        adView.setCallToActionView(ctaButton);
        adView.setIconView(iconView);

        headlineView.setText(ad.getHeadline() != null ? ad.getHeadline() : "");

        // SAX FullNativeScreen: isntvimg → custom Glide image, MediaView INVISIBLE (never GONE)
        boolean isNtvImg = SessionManager.getBoolean(this, SessionManager.KEY_IS_NTV_IMG, false);
        String customUrl = isNtvImg ? NativeAdManager.takeNextNtvImageUrl(this) : "";
        if (isNtvImg && customImage != null && mediaView != null) {
            if (ambientBg != null) {
                ambientBg.setVisibility(View.GONE);
            }
            customImage.setVisibility(View.VISIBLE);
            mediaView.setVisibility(View.INVISIBLE);
            if (!isDestroyed() && !isFinishing() && !TextUtils.isEmpty(customUrl)) {
                Glide.with(this).load(customUrl).into(customImage);
            }
        } else if (mediaView != null) {
            if (customImage != null) {
                customImage.setVisibility(View.INVISIBLE);
            }
            mediaView.setVisibility(View.VISIBLE);
            adView.setMediaView(mediaView);
            MediaContent mediaContent = ad.getMediaContent();
            if (mediaContent != null) {
                float aspect = mediaContent.getAspectRatio();
                boolean isPortrait = aspect > 0f && aspect < 0.85f;
                // Landscape / square creatives: FIT_CENTER avoids 3x-4x zoom blur & cropping
                mediaView.setImageScaleType(
                        isPortrait ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
                mediaView.setMediaContent(mediaContent);
                if (!isPortrait && ambientBg != null && mediaContent.getMainImage() != null) {
                    Drawable.ConstantState cs = mediaContent.getMainImage().getConstantState();
                    if (cs != null) {
                        ambientBg.setImageDrawable(cs.newDrawable(getResources()).mutate());
                        ambientBg.setVisibility(View.VISIBLE);
                    } else {
                        ambientBg.setVisibility(View.GONE);
                    }
                } else if (ambientBg != null) {
                    ambientBg.setVisibility(View.GONE);
                }
            } else if (ambientBg != null) {
                ambientBg.setVisibility(View.GONE);
            }
        }

        if (ad.getBody() != null) {
            bodyView.setVisibility(View.VISIBLE);
            bodyView.setText(ad.getBody());
        } else {
            bodyView.setVisibility(View.INVISIBLE);
        }
        if (ad.getCallToAction() != null) {
            ctaButton.setVisibility(View.VISIBLE);
            ctaButton.setText(ad.getCallToAction());
        } else {
            ctaButton.setVisibility(View.INVISIBLE);
        }
        if (ad.getIcon() != null) {
            iconView.setVisibility(View.VISIBLE);
            iconView.setImageDrawable(ad.getIcon().getDrawable());
        } else {
            iconView.setVisibility(View.INVISIBLE);
        }
        adView.setNativeAd(ad);

        if (isNtvImg && customImage != null && mediaView != null) {
            mediaView.setVisibility(View.INVISIBLE);
            customImage.setVisibility(View.VISIBLE);
            if (!isDestroyed() && !isFinishing() && !TextUtils.isEmpty(customUrl)) {
                Glide.with(this).load(customUrl).into(customImage);
            }
        }
    }

    /** Apply API colors: bignative_backgroundcolor / btn / headline / body */
    private void applyBigNativeColors(
            View root,
            View cardBg,
            View bottomStrip,
            TextView headlineView,
            TextView bodyView,
            Button ctaButton
    ) {
        int bg = AdUtils.parseColorSafe(
                SessionManager.getNativeThemeColor(this, SessionManager.KEY_BIGNATIVE_BG_COLOR, "#FFFFFF"),
                Color.WHITE);
        int btn = AdUtils.parseColorSafe(
                SessionManager.getNativeThemeColor(this, SessionManager.KEY_BIGNATIVE_BTN_COLOR, "#1A73E8"),
                Color.parseColor("#1A73E8"));
        int btnTxt = AdUtils.parseColorSafe(
                SessionManager.getNativeThemeColor(this, SessionManager.KEY_BIGNATIVE_BTN_TEXT_COLOR, "#FFFFFF"),
                Color.WHITE);
        int head = AdUtils.parseColorSafe(
                SessionManager.getNativeThemeColor(this, SessionManager.KEY_BIGNATIVE_HEADLINE_COLOR, "#212121"),
                Color.parseColor("#212121"));
        int body = AdUtils.parseColorSafe(
                SessionManager.getNativeThemeColor(this, SessionManager.KEY_BIGNATIVE_BODY_COLOR, "#757575"),
                Color.parseColor("#757575"));

        // Immersive: keep media stage dark; apply API colors on sheet + CTA only
        if (root != null) {
            root.setBackgroundColor(Color.parseColor("#0B0B0F"));
        }
        if (cardBg != null) {
            cardBg.setBackgroundColor(Color.parseColor("#0B0B0F"));
        }
        if (bottomStrip != null) {
            float radius = AdUtils.dpToPx(this, 28);
            GradientDrawable sheet = new GradientDrawable();
            sheet.setColor(bg);
            sheet.setCornerRadii(new float[]{
                    radius, radius, radius, radius, 0f, 0f, 0f, 0f
            });
            bottomStrip.setBackground(sheet);
        }
        if (headlineView != null) {
            headlineView.setTextColor(head);
        }
        if (bodyView != null) {
            bodyView.setTextColor(body);
        }
        if (ctaButton != null) {
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(btn);
            shape.setCornerRadius(AdUtils.dpToPx(this, 16));
            ctaButton.setBackground(shape);
            ctaButton.setTextColor(btnTxt);
            ViewCompat.setBackgroundTintList(ctaButton, null);
        }
    }

    /**
     * Close X appears after {@code nttime} seconds (fallback: closentv / closesec).
     * Until then system back is disabled.
     */
    private void setupCloseCountdown() {
        LinearLayout closeWrapper = findViewById(R.id.ll_close_wrapper);
        TextView tvCountdown = findViewById(R.id.tv_close_countdown);
        ImageView ivClose = findViewById(R.id.iv_close_btn);

        // Prefer nttime (seconds) as requested
        int ntTime = SessionManager.getInt(this, SessionManager.KEY_NT_TIME, 0);
        int closeNtv = SessionManager.getInt(this, SessionManager.KEY_CLOSE_NTV, 0);
        int closeSec = SessionManager.getInt(this, SessionManager.KEY_CLOSE_SEC, 0);
        int delaySeconds = ntTime > 0 ? ntTime : (closeNtv > 0 ? closeNtv : Math.max(0, closeSec));

        if (closeWrapper != null) {
            closeWrapper.setOnClickListener(v -> {
                if (canClose) {
                    finishAndNotify();
                }
            });
        }

        if (delaySeconds <= 0) {
            enableCloseButton(closeWrapper, tvCountdown, ivClose);
            return;
        }

        // No timer digits — keep close control invisible until nttime, then show X only
        canClose = false;
        if (tvCountdown != null) {
            tvCountdown.setVisibility(View.GONE);
        }
        if (ivClose != null) {
            ivClose.setVisibility(View.GONE);
        }
        if (closeWrapper != null) {
            closeWrapper.setVisibility(View.INVISIBLE);
        }

        closeTimer = new CountDownTimer(delaySeconds * 1000L, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                // silent wait — no countdown UI
            }

            @Override
            public void onFinish() {
                enableCloseButton(closeWrapper, tvCountdown, ivClose);
            }
        };
        closeTimer.start();
    }

    private void enableCloseButton(View closeWrapper, TextView tvCountdown, ImageView ivClose) {
        canClose = true;
        if (closeWrapper != null) {
            closeWrapper.setVisibility(View.VISIBLE);
        }
        if (tvCountdown != null) {
            tvCountdown.setVisibility(View.GONE);
        }
        if (ivClose != null) {
            ivClose.setVisibility(View.VISIBLE);
        }
    }

    private void finishAndNotify() {
        AppOpenManager.setAdCurrentlyShowing(false);
        Runnable cb = pendingCloseCallback;
        pendingCloseCallback = null;
        finish();
        if (cb != null) {
            cb.run();
        }
    }

    @Override
    protected void onDestroy() {
        if (closeTimer != null) {
            closeTimer.cancel();
            closeTimer = null;
        }
        if (nativeAd != null) {
            nativeAd.destroy();
            nativeAd = null;
        }
        if (isFinishing() && pendingCloseCallback != null) {
            AppOpenManager.setAdCurrentlyShowing(false);
            Runnable cb = pendingCloseCallback;
            pendingCloseCallback = null;
            cb.run();
        }
        super.onDestroy();
    }
}
