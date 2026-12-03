package AdsClass;

import android.app.Activity;
import android.content.Intent;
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

import com.google.android.gms.ads.nativead.MediaView;
import com.google.android.gms.ads.nativead.NativeAd;
import com.google.android.gms.ads.nativead.NativeAdView;
import com.smartads.sdk.R;

import Helpers.AdUtils;
import Helpers.SessionManager;

/**
 * Full-screen Native Ad Activity consuming preloaded ads from ParallelPriorityNativeManager
 * and enforcing close delay ("closentv" / "closesec").
 */
public class FullNativeScreen extends AppCompatActivity {

    private static volatile Runnable pendingCloseCallback;

    private NativeAd nativeAd;
    private CountDownTimer closeTimer;
    private boolean canClose = false;

    public static boolean launch(Activity activity, Runnable onClosed) {
        if (!AdUtils.isActivityValid(activity)) {
            return false;
        }
        if (!ParallelPriorityNativeManager.getInstance(activity).hasReadyAd()) {
            return false;
        }
        pendingCloseCallback = onClosed;
        AppOpenManager.setAdCurrentlyShowing(true);
        activity.startActivity(new Intent(activity, FullNativeScreen.class));
        return true;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AdUtils.applyFullscreenImmersiveFlags(this);
        setContentView(R.layout.activity_full_native_screen);

        nativeAd = ParallelPriorityNativeManager.getInstance(this).consumeReadyNativeAd();
        if (nativeAd == null) {
            finishAndNotify();
            return;
        }

        NativeAdView adView = findViewById(R.id.full_native_ad_view);
        MediaView mediaView = findViewById(R.id.full_ad_media);
        ImageView iconView = findViewById(R.id.full_ad_app_icon);
        TextView headlineView = findViewById(R.id.full_ad_headline);
        TextView bodyView = findViewById(R.id.full_ad_body);
        Button ctaButton = findViewById(R.id.full_ad_call_to_action);
        TextView tvPrompt = findViewById(R.id.tv_nt_prompt);

        populateNativeAdView(nativeAd, adView, mediaView, iconView, headlineView, bodyView, ctaButton);

        boolean showNtPrompt = SessionManager.getBoolean(this, SessionManager.KEY_NT_DIALOG, false);
        String ntText = SessionManager.getString(this, SessionManager.KEY_NT_TEXT, "");
        if (showNtPrompt && !TextUtils.isEmpty(ntText) && tvPrompt != null) {
            tvPrompt.setText(ntText);
            tvPrompt.setVisibility(View.VISIBLE);
        }

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (canClose) {
                    finishAndNotify();
                }
            }
        });

        setupCloseCountdown();
    }

    private void populateNativeAdView(
            NativeAd ad,
            NativeAdView adView,
            MediaView mediaView,
            ImageView iconView,
            TextView headlineView,
            TextView bodyView,
            Button ctaButton
    ) {
        adView.setMediaView(mediaView);
        adView.setHeadlineView(headlineView);
        adView.setBodyView(bodyView);
        adView.setCallToActionView(ctaButton);
        adView.setIconView(iconView);

        headlineView.setText(ad.getHeadline() != null ? ad.getHeadline() : "");
        if (ad.getBody() != null) {
            bodyView.setVisibility(View.VISIBLE);
            bodyView.setText(ad.getBody());
        } else {
            bodyView.setVisibility(View.GONE);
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
            iconView.setVisibility(View.GONE);
        }
        adView.setNativeAd(ad);
    }

    private void setupCloseCountdown() {
        LinearLayout closeWrapper = findViewById(R.id.ll_close_wrapper);
        TextView tvCountdown = findViewById(R.id.tv_close_countdown);
        ImageView ivClose = findViewById(R.id.iv_close_btn);

        int closeSec = SessionManager.getInt(this, SessionManager.KEY_CLOSE_SEC, 0);
        int closeNtv = SessionManager.getInt(this, SessionManager.KEY_CLOSE_NTV, 0);
        int ntTime = SessionManager.getInt(this, SessionManager.KEY_NT_TIME, 0);
        int delaySeconds = closeSec > 0 ? closeSec : (closeNtv > 0 ? closeNtv : Math.max(0, ntTime));

        if (closeWrapper != null) {
            closeWrapper.setOnClickListener(v -> {
                if (canClose) {
                    finishAndNotify();
                }
            });
        }

        if (delaySeconds <= 0) {
            enableCloseButton(tvCountdown, ivClose);
            return;
        }

        canClose = false;
        if (tvCountdown != null) {
            tvCountdown.setVisibility(View.VISIBLE);
            tvCountdown.setText(String.valueOf(delaySeconds));
        }
        if (ivClose != null) {
            ivClose.setVisibility(View.GONE);
        }

        closeTimer = new CountDownTimer(delaySeconds * 1000L, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                int remaining = (int) Math.ceil(millisUntilFinished / 1000.0);
                if (tvCountdown != null) {
                    tvCountdown.setText(String.valueOf(Math.max(1, remaining)));
                }
            }

            @Override
            public void onFinish() {
                enableCloseButton(tvCountdown, ivClose);
            }
        };
        closeTimer.start();
    }

    private void enableCloseButton(TextView tvCountdown, ImageView ivClose) {
        canClose = true;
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
