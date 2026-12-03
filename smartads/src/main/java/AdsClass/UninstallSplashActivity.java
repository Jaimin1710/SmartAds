package AdsClass;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.FrameLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.smartads.sdk.R;

import Helpers.AdUtils;

/**
 * Fake uninstall splash: progress UI, big native + uninstall full-screen ad, then retention.
 * Back is blocked. AppOpen is skipped for this screen.
 */
public class UninstallSplashActivity extends AppCompatActivity {

    private static final long MIN_PROGRESS_MS = 2000L;
    private static final long MAX_WAIT_MS = 6500L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean finished = false;
    private boolean minTimeElapsed = false;
    private boolean fullscreenDone = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_uninstall_splash);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // Back blocked during fake uninstall splash
            }
        });

        AppApplicationClass.ensureAdsInitialized(this);
        UninstallAdManager.preloadUninstallAds(this);

        FrameLayout nativeContainer = findViewById(R.id.fl_uninstall_splash_native);
        UninstallAdManager.showUninstallBigNative(this, nativeContainer, null);

        handler.postDelayed(() -> {
            minTimeElapsed = true;
            tryFinishToRetention();
        }, MIN_PROGRESS_MS);

        handler.postDelayed(() -> {
            fullscreenDone = true;
            tryFinishToRetention();
        }, MAX_WAIT_MS);

        UninstallAdManager.showUninstallFullScreenAd(this, () -> {
            fullscreenDone = true;
            tryFinishToRetention();
        });
    }

    private void tryFinishToRetention() {
        if (finished || !AdUtils.isActivityValid(this)) {
            return;
        }
        if (!minTimeElapsed || !fullscreenDone) {
            return;
        }
        finished = true;
        handler.removeCallbacksAndMessages(null);
        startActivity(new Intent(this, UninstallRetentionActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
