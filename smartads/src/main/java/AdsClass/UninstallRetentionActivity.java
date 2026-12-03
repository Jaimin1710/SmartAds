package AdsClass;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.smartads.sdk.R;

import Helpers.AdUtils;

/**
 * Retention screen (ContactsNewDesign copy): title/subtitle, Try Again (green),
 * Still want to uninstall (grey), big native at bottom. Back / Try Again → Main.
 */
public class UninstallRetentionActivity extends AppCompatActivity {

    private boolean navigating = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_uninstall_retention);

        FrameLayout nativeContainer = findViewById(R.id.fl_uninstall_retention_native);
        UninstallAdManager.showUninstallBigNative(this, nativeContainer, null);
        UninstallAdManager.preloadUninstallAds(this);

        View btnTryAgain = findViewById(R.id.btn_try_again);
        View btnStill = findViewById(R.id.btn_still_uninstall);
        View btnBack = findViewById(R.id.iv_uninstall_back);

        btnTryAgain.setOnClickListener(v ->
                runInterstitialThen(() -> goMain(UninstallRetentionActivity.this)));

        btnStill.setOnClickListener(v ->
                runInterstitialThen(() -> {
                    startActivity(new Intent(this, UninstallFeedbackActivity.class));
                    finish();
                }));

        View.OnClickListener backToMain = v ->
                runInterstitialThen(() -> goMain(UninstallRetentionActivity.this));
        btnBack.setOnClickListener(backToMain);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                runInterstitialThen(() -> goMain(UninstallRetentionActivity.this));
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

    static void goMain(Activity activity) {
        if (!AdUtils.isActivityValid(activity)) {
            return;
        }
        Class<? extends Activity> main = SmartAdsConfig.getInstance().getMainActivityClass();
        Intent intent;
        if (main != null) {
            intent = new Intent(activity, main);
        } else {
            intent = activity.getPackageManager().getLaunchIntentForPackage(activity.getPackageName());
        }
        if (intent == null) {
            activity.finish();
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(intent);
        activity.finish();
    }
}
