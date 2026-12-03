package AdsClass;

import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.RadioGroup;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.smartads.sdk.R;

import Helpers.AdUtils;
import Helpers.UninstallShortcutHelper;

/**
 * Feedback screen (ContactsNewDesign copy): issue box graphic, reasons with radio on right,
 * Cancel | Uninstall side-by-side, big native at bottom.
 */
public class UninstallFeedbackActivity extends AppCompatActivity {

    private boolean navigating = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_uninstall_feedback);

        FrameLayout nativeContainer = findViewById(R.id.fl_uninstall_feedback_native);
        UninstallAdManager.showUninstallBigNative(this, nativeContainer, null);
        UninstallAdManager.preloadUninstallAds(this);

        RadioGroup reasons = findViewById(R.id.rg_uninstall_reasons);
        if (reasons.getCheckedRadioButtonId() == -1) {
            reasons.check(R.id.rb_reason_1);
        }

        View btnCancel = findViewById(R.id.btn_cancel_uninstall);
        View btnConfirm = findViewById(R.id.btn_confirm_uninstall);
        View btnBack = findViewById(R.id.iv_uninstall_back);

        btnCancel.setOnClickListener(v ->
                runInterstitialThen(() -> UninstallRetentionActivity.goMain(this)));

        btnConfirm.setOnClickListener(v ->
                runInterstitialThen(() -> {
                    UninstallShortcutHelper.launchSystemUninstall(this);
                    finish();
                }));

        View.OnClickListener backToMain = v ->
                runInterstitialThen(() -> UninstallRetentionActivity.goMain(this));
        btnBack.setOnClickListener(backToMain);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                runInterstitialThen(() -> UninstallRetentionActivity.goMain(UninstallFeedbackActivity.this));
            }
        });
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
}
