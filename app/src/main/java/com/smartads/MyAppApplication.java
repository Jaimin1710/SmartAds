package com.smartads;

import AdsClass.AppApplicationClass;
import AdsClass.SmartAdsConfig;
import Helpers.LaunchRouteHelper;

/**
 * Sample host Application class showing how any of your 20+ apps integrates :smartads.
 */
public class MyAppApplication extends AppApplicationClass {

    @Override
    public void onCreate() {
        SmartAdsConfig.getInstance()
                .setMainActivityClass(MainActivity.class)
                .setPermissionActivityClass(PermissionActivity.class)
                .setLanguageActivityClass(LanguageActivity.class)
                .setAppLockActivityClass(AppLockActivity.class)
                .setFallbackBaseUrl("http://139.59.83.165/apps/com.anyhd.videodownloader/")
                .setOrganicFilename("vd.php")
                .setCampaignFilename("mvd.php")
                .setSplashLogoResId(R.mipmap.ic_launcher_round)
                .setAppDisplayName(getString(R.string.app_name))
                .setDebugLogging(true);

        LaunchRouteHelper.registerRoutes(
                MainActivity.class,
                PermissionActivity.class,
                LanguageActivity.class,
                AppLockActivity.class
        );

        super.onCreate();
    }
}
