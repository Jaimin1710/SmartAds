package com.smartads;

import android.app.Activity;
import android.content.Intent;

import AdsClass.AppApplicationClass;
import AdsClass.SmartAdsConfig;

/**
 * Sample host Application — init SmartAdsConfig only.
 * After splash API/cache + splash ads, OnSplashInitializeComplete opens host screens.
 */
public class MyAppApplication extends AppApplicationClass {

    @Override
    public void onCreate() {
        SmartAdsConfig.getInstance()
                .setMainActivityClass(MainActivity.class)
                .setFallbackBaseUrl("http://139.59.83.165/apps/com.anyhd.videodownloader/")
                .setOrganicFilename("vd.php")
                .setCampaignFilename("mvd.php")
                .setSplashLogoResId(R.mipmap.ic_launcher_round)
                .setAppDisplayName(getString(R.string.app_name))
                .setDebugLogging(true)
                // Sample host + sample PHP units only — production apps must omit this.
                .setAllowGoogleSampleAdUnits(true)
                .setOnSplashInitializeComplete(new SmartAdsConfig.OnSplashInitializeComplete() {
                    @Override
                    public void onSplashInitializeComplete(Activity splashActivity, boolean fromCache) {
                        // Host decides next: Language / Permission / Main…
                        // Example: go Main (replace with your app-wise flow)
                        Intent intent = new Intent(splashActivity, MainActivity.class);
                        splashActivity.startActivity(intent);
                        splashActivity.finish();
                    }
                });

        super.onCreate();
    }
}
