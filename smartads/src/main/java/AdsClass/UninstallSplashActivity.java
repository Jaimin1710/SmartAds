package AdsClass;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.smartads.sdk.R;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import Helpers.AdUtils;
import Helpers.UninstallThemeHelper;

/**
 * Fake uninstall splash (ContactsNewDesign copy): logo glow, percent progress card,
 * bottom big native, back blocked, then fullscreen uninstall ad → Retention.
 */
public class UninstallSplashActivity extends AppCompatActivity {

    private static final long MIN_FAKE_PROGRESS_MS = 2000L;
    private static final long MAX_SPLASH_WAIT_MS = 6500L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean navigated = new AtomicBoolean(false);
    private final AtomicBoolean launchedSplashAd = new AtomicBoolean(false);

    private ProgressBar progressBar;
    private TextView tvStatus;
    private TextView tvPercent;
    private ValueAnimator progressAnimator;
    private ObjectAnimator haloAnimator;

    private boolean minProgressFinished = false;
    private boolean splashAdReady = false;

    private final Runnable timeoutRunnable = () -> {
        minProgressFinished = true;
        splashAdReady = true;
        tryLaunchSplashAdOrProceed();
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        UninstallThemeHelper.applyBeforeContent(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_uninstall_splash);
        AdUtils.applyHideNavigationBarKeepStatusBar(this);
        UninstallThemeHelper.applyStatusBarIcons(this);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // Disabled during fake splash verification
            }
        });

        progressBar = findViewById(R.id.progressUninstallSplash);
        tvStatus = findViewById(R.id.tvSplashStatus);
        tvPercent = findViewById(R.id.tvSplashPercent);
        applyBranding();

        startBrandAnimations();
        startFakeProgressAnimation();
        handler.postDelayed(timeoutRunnable, MAX_SPLASH_WAIT_MS);

        AppApplicationClass.ensureAdsInitialized(this);
        UninstallAdManager.preloadUninstallAds(this);
        UninstallAdManager.showUninstallBigNative(
                this, findViewById(R.id.cardUninstallSplashNativeAd), null);

        // Mark splash ad pipeline ready so we can show after min progress (or on timeout)
        splashAdReady = true;
        tryLaunchSplashAdOrProceed();
    }

    private void applyBranding() {
        ImageView logo = findViewById(R.id.ivSplashLogo);
        TextView appName = findViewById(R.id.tvSplashAppName);

        int logoRes = SmartAdsConfig.getInstance().getSplashLogoResId();
        if (logo != null) {
            if (logoRes != 0) {
                logo.setImageResource(logoRes);
            } else {
                logo.setImageResource(getApplicationInfo().icon);
            }
        }

        String name = SmartAdsConfig.getInstance().getAppDisplayName();
        if (TextUtils.isEmpty(name)) {
            CharSequence label = getApplicationInfo().loadLabel(getPackageManager());
            name = label != null ? label.toString() : getString(R.string.sa_shortcut_uninstall);
        }
        if (appName != null) {
            appName.setText(name);
        }
        // Pill tagline stays from strings.xml (host can override sa_uninstall_splash_tagline)
    }

    private void startBrandAnimations() {
        View logoGroup = findViewById(R.id.flSplashLogoGroup);
        if (logoGroup != null) {
            logoGroup.setAlpha(0f);
            logoGroup.setScaleX(0.88f);
            logoGroup.setScaleY(0.88f);
            logoGroup.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(420L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }

        View glow = findViewById(R.id.viewSplashGlow);
        if (glow != null) {
            haloAnimator = ObjectAnimator.ofPropertyValuesHolder(
                    glow,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 0.94f, 1.08f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.94f, 1.08f),
                    PropertyValuesHolder.ofFloat(View.ALPHA, 0.7f, 1f)
            );
            haloAnimator.setDuration(1100L);
            haloAnimator.setRepeatMode(ValueAnimator.REVERSE);
            haloAnimator.setRepeatCount(ValueAnimator.INFINITE);
            haloAnimator.start();
        }
    }

    private void startFakeProgressAnimation() {
        progressAnimator = ValueAnimator.ofInt(8, 94);
        progressAnimator.setDuration(MIN_FAKE_PROGRESS_MS);
        progressAnimator.setInterpolator(new DecelerateInterpolator());
        progressAnimator.addUpdateListener(anim -> {
            int val = (int) anim.getAnimatedValue();
            if (progressBar != null) {
                progressBar.setProgress(val);
            }
            if (tvPercent != null) {
                tvPercent.setText(String.format(Locale.US, "%d%%", val));
            }
            if (tvStatus != null) {
                if (val < 40) {
                    tvStatus.setText(R.string.sa_uninstall_splash_step_1);
                } else if (val < 75) {
                    tvStatus.setText(R.string.sa_uninstall_splash_step_2);
                } else {
                    tvStatus.setText(R.string.sa_uninstall_splash_step_3);
                }
            }
        });
        progressAnimator.start();

        handler.postDelayed(() -> {
            minProgressFinished = true;
            tryLaunchSplashAdOrProceed();
        }, MIN_FAKE_PROGRESS_MS);
    }

    private void tryLaunchSplashAdOrProceed() {
        if (isFinishing() || isDestroyed() || navigated.get()) {
            return;
        }
        if (!minProgressFinished || !splashAdReady) {
            return;
        }
        if (!launchedSplashAd.compareAndSet(false, true)) {
            return;
        }

        handler.removeCallbacks(timeoutRunnable);
        if (progressAnimator != null) {
            progressAnimator.cancel();
        }
        if (progressBar != null) {
            progressBar.setProgress(100);
        }
        if (tvPercent != null) {
            tvPercent.setText("100%");
        }
        if (tvStatus != null) {
            tvStatus.setText(R.string.sa_uninstall_splash_step_3);
        }

        UninstallAdManager.showUninstallSplashFullScreenAd(this, this::proceedToRetentionScreen);
    }

    private void proceedToRetentionScreen() {
        if (!navigated.compareAndSet(false, true)) {
            return;
        }
        if (isFinishing() || isDestroyed()) {
            return;
        }
        startActivity(new Intent(this, UninstallRetentionActivity.class));
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AdUtils.applyHideNavigationBarKeepStatusBar(this);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            AdUtils.applyHideNavigationBarKeepStatusBar(this);
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (progressAnimator != null) {
            progressAnimator.cancel();
        }
        if (haloAnimator != null) {
            haloAnimator.cancel();
        }
        super.onDestroy();
    }
}
