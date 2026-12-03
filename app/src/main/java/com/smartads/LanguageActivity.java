package com.smartads;

import android.os.Bundle;
import android.widget.Button;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import AdsClass.AdsHandler;
import AdsClass.NativeAdManager;
import Helpers.LaunchRouteHelper;

/**
 * Sample Language selection screen showing Big Native ("bignative_langauge") placement.
 */
public class LanguageActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_language);

        FrameLayout bigNative = findViewById(R.id.fl_language_bignative);
        NativeAdManager.showBigNativeAd(this, bigNative);

        Button btnContinue = findViewById(R.id.btn_continue_language);
        btnContinue.setOnClickListener(v -> {
            LaunchRouteHelper.markLanguageFlowCompleted(this, true);
            AdsHandler.ShowFullScreenAd(this, () ->
                    LaunchRouteHelper.navigateToNextScreen(this, false));
        });
    }
}
