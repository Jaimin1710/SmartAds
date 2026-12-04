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
import Helpers.LaunchRouteHelper;

/**
 * Retention screen: generic keep-app copy, Try Again / back → host home (Main),
 * Still uninstall → Feedback. Fullscreen immersive; urgent interstitial on actions.
 */
public class UninstallRetentionActivity extends AppCompatActivity {

    private boolean navigating = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_uninstall_retention);
        AdUtils.applyFullscreenImmersiveFlags(this);

        FrameLayout nativeContainer = findViewById(R.id.fl_uninstall_retention_native);
        UninstallAdManager.showUninstallBigNative(this, nativeContainer, null);
        UninstallAdManager.preloadUninstallAds(this);

        View btnTryAgain = findViewById(R.id.btn_try_again);
        View btnStill = findViewById(R.id.btn_still_uninstall);
        View btnBack = findViewById(R.id.iv_uninstall_back);

        btnTryAgain.setOnClickListener(v ->
                runInterstitialThen(() -> goHome(UninstallRetentionActivity.this)));

        btnStill.setOnClickListener(v ->
                runInterstitialThen(() -> {
                    startActivity(new Intent(this, UninstallFeedbackActivity.class));
                    finish();
                }));

        View.OnClickListener backToHome = v ->
                runInterstitialThen(() -> goHome(UninstallRetentionActivity.this));
        btnBack.setOnClickListener(backToHome);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                runInterstitialThen(() -> goHome(UninstallRetentionActivity.this));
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

    /**
     * Opens host home / MainActivity from {@link SmartAdsConfig#setMainActivityClass} /
     * {@link LaunchRouteHelper#registerRoutes} — never Language / Permission.
     */
    static void goHome(Activity activity) {
        if (!AdUtils.isActivityValid(activity)) {
            return;
        }
        Class<? extends Activity> home = LaunchRouteHelper.getHomeActivityClass();
        if (home == null) {
            home = SmartAdsConfig.getInstance().getMainActivityClass();
        }
        Intent intent;
        if (home != null) {
            intent = new Intent(activity, home);
        } else {
            intent = activity.getPackageManager().getLaunchIntentForPackage(activity.getPackageName());
        }
        if (intent == null) {
            activity.finish();
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_NEW_TASK);
        activity.startActivity(intent);
        activity.finish();
    }

    /** @deprecated use {@link #goHome(Activity)} */
    static void goMain(Activity activity) {
        goHome(activity);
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
