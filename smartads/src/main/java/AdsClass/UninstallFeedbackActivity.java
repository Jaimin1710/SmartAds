package AdsClass;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;
import com.smartads.sdk.R;

import Helpers.AdUtils;
import Helpers.UninstallShortcutHelper;

/**
 * Feedback screen (ContactsNewDesign copy): selectable MaterialCardView reason rows,
 * Cancel / Uninstall actions, bottom big native (no CardView wrapper around ad).
 */
public class UninstallFeedbackActivity extends AppCompatActivity {

    private MaterialCardView[] optionCards;
    private TextView[] optionLabels;
    private ImageView[] radioViews;
    private String selectedReason = "";
    private boolean navigating = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_uninstall_feedback);
        AdUtils.applyFullscreenImmersiveFlags(this);

        FrameLayout nativeContainer = findViewById(R.id.cardUninstallFeedbackNativeAd);
        UninstallAdManager.showUninstallBigNative(this, nativeContainer, null);
        UninstallAdManager.preloadUninstallAds(this);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackAction();
            }
        });

        findViewById(R.id.btnBack).setOnClickListener(v -> handleBackAction());

        optionCards = new MaterialCardView[]{
                findViewById(R.id.rowReasonNotWorking),
                findViewById(R.id.rowReasonTooManyAds),
                findViewById(R.id.rowReasonDontNeed),
                findViewById(R.id.rowReasonOther)
        };

        optionLabels = new TextView[]{
                findViewById(R.id.tvReasonNotWorking),
                findViewById(R.id.tvReasonTooManyAds),
                findViewById(R.id.tvReasonDontNeed),
                findViewById(R.id.tvReasonOther)
        };

        radioViews = new ImageView[]{
                findViewById(R.id.radioNotWorking),
                findViewById(R.id.radioTooManyAds),
                findViewById(R.id.radioDontNeed),
                findViewById(R.id.radioOther)
        };

        String[] reasonTags = new String[]{
                "feature_not_working",
                "too_many_ads",
                "dont_need_it",
                "other"
        };

        for (int i = 0; i < optionCards.length; i++) {
            final int index = i;
            MaterialCardView card = optionCards[i];
            if (card != null) {
                card.setOnClickListener(v -> selectReason(index, reasonTags[index]));
            }
        }

        // Default select first reason
        selectReason(0, reasonTags[0]);

        findViewById(R.id.btnCancelUninstall).setOnClickListener(v ->
                runInterstitialThen(() -> UninstallRetentionActivity.goMain(this)));

        findViewById(R.id.btnConfirmUninstall).setOnClickListener(v ->
                runInterstitialThen(() -> {
                    UninstallShortcutHelper.launchSystemUninstall(this);
                    finish();
                }));
    }

    private void handleBackAction() {
        runInterstitialThen(() -> UninstallRetentionActivity.goMain(this));
    }

    private void selectReason(int selectedIndex, String reasonTag) {
        selectedReason = reasonTag;
        float density = getResources().getDisplayMetrics().density;
        int strokeDefault = Math.max(1, Math.round(1f * density));
        int strokeSelected = Math.max(2, Math.round(1.6f * density));

        int selectedBg = Color.parseColor("#EAF2FF");
        int defaultBg = Color.WHITE;
        int selectedStroke = Color.parseColor("#1280FF");
        int defaultStroke = Color.parseColor("#E2E8F0");
        int selectedText = Color.parseColor("#0B1F3A");
        int defaultText = Color.BLACK;

        for (int i = 0; i < optionCards.length; i++) {
            boolean isSelected = (i == selectedIndex);
            if (optionCards[i] != null) {
                optionCards[i].setCardBackgroundColor(isSelected ? selectedBg : defaultBg);
                optionCards[i].setStrokeColor(isSelected ? selectedStroke : defaultStroke);
                optionCards[i].setStrokeWidth(isSelected ? strokeSelected : strokeDefault);
            }
            if (optionLabels[i] != null) {
                optionLabels[i].setTextColor(isSelected ? selectedText : defaultText);
                Typeface current = optionLabels[i].getTypeface();
                optionLabels[i].setTypeface(
                        Typeface.create(current, isSelected ? Typeface.BOLD : Typeface.NORMAL));
            }
            if (radioViews[i] != null) {
                radioViews[i].setSelected(isSelected);
            }
        }
    }

    private void runInterstitialThen(Runnable next) {
        if (navigating || !AdUtils.isActivityValid(this)) {
            return;
        }
        navigating = true;
        UninstallAdManager.showUninstallFullScreenAd(this, () -> {
            navigating = false;
            if (next != null && AdUtils.isActivityValid(this)) {
                next.run();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        AdUtils.applyFullscreenImmersiveFlags(this);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            AdUtils.applyFullscreenImmersiveFlags(this);
        }
    }
}
