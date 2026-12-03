package com.smartads;

import android.os.Bundle;
import android.widget.Button;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import AdsClass.AdsHandler;
import AdsClass.AppOpenManager;
import AdsClass.NativeAdManager;
import Helpers.LaunchRouteHelper;

/**
 * Sample Permission screen demonstrating AppOpenManager.suppressForPermissionFlow
 * and LaunchRouteHelper transition.
 */
public class PermissionActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_permission);

        FrameLayout nativeContainer = findViewById(R.id.fl_permission_native);
        NativeAdManager.showSmallNativeAd(this, nativeContainer, null);

        Button btnContinue = findViewById(R.id.btn_continue_permission);
        btnContinue.setOnClickListener(v -> {
            AppOpenManager.setSuppressForPermissionFlow(true);
            LaunchRouteHelper.markPermissionFlowCompleted(this, true);
            AppOpenManager.setSuppressForPermissionFlow(false);
            AdsHandler.ShowFullScreenAd(this, () ->
                    LaunchRouteHelper.navigateToNextScreen(this, false));
        });
    }
}
