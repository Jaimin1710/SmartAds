package com.smartads;

import android.os.Bundle;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import AdsClass.AdsHandler;
import AdsClass.BannerAdManager;
import AdsClass.NativeAdManager;
import AdsClass.PostCallAdManager;
import AdsClass.RewardedAdManager;
import AdsClass.UninstallAdManager;

/**
 * Sample MainActivity exercising Banner, Small Native, Big Native, ShowFullScreenAd,
 * ShowBCBAd, Rewarded, Post-Call, and Uninstall ad placements.
 */
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        FrameLayout bannerContainer = findViewById(R.id.fl_banner_container);
        FrameLayout smallNative = findViewById(R.id.fl_small_native);
        FrameLayout bigNative = findViewById(R.id.fl_big_native);

        BannerAdManager.showBannerAd(this, bannerContainer);
        // Small native types: INLINE (ss1 list) / MEDIA (left image) / COMPACT (ss2 bar)
        NativeAdManager.showMediaSmallNativeAd(this, smallNative, null);
        NativeAdManager.showBigNativeAd(this, bigNative);

        Button btnFullscreen = findViewById(R.id.btn_show_fullscreen);
        btnFullscreen.setOnClickListener(v ->
                AdsHandler.ShowFullScreenAd(this, () ->
                        Toast.makeText(this, "Forward transition completed", Toast.LENGTH_SHORT).show()));

        Button btnRewarded = findViewById(R.id.btn_show_rewarded);
        btnRewarded.setOnClickListener(v ->
                RewardedAdManager.loadAndShow(this, (shown, earned) ->
                        Toast.makeText(this,
                                "Rewarded shown=" + shown + ", earned=" + earned,
                                Toast.LENGTH_SHORT).show()));

        Button btnPostCall = findViewById(R.id.btn_show_postcall);
        btnPostCall.setOnClickListener(v -> {
            PostCallAdManager.preloadPostCallAds(this);
            PostCallAdManager.showPostCallBigNative(this, bigNative, null);
        });

        Button btnUninstall = findViewById(R.id.btn_show_uninstall);
        btnUninstall.setOnClickListener(v ->
                UninstallAdManager.showUninstallFullScreenAd(this, () ->
                        UninstallAdManager.showUninstallBigNative(this, bigNative, null)));

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                AdsHandler.ShowBCBAd(MainActivity.this, () -> finish());
            }
        });
    }
}
