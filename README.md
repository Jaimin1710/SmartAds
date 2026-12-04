# SmartAds — Modular Android Ads, Splash & Remote Config Library

Reusable Android library module (`:smartads`) ready for **GitHub + JitPack** distribution across multiple host apps, paired with a reference host integration in `:app`.

## 1. Publishing & Consuming via JitPack

1. Update the server Base URL in `smartads/src/main/cpp/native-lib.cpp` (`Java_AdsClass_ApiClient_baseURL`).
2. Push this repository to GitHub and create a release tag (e.g. `1.0.10`).
3. In each host app's `settings.gradle.kts`, add JitPack:
   ```kotlin
   dependencyResolutionManagement {
       repositories {
           google()
           mavenCentral()
           maven(url = "https://jitpack.io")
       }
   }
   ```
4. In the host app's `app/build.gradle.kts`, add:
   ```kotlin
   dependencies {
       implementation("com.github.Jaimin1710.SmartAds:smartads:1.0.10")
   }
   ```
5. Keep your host app's existing Firebase setup (`com.google.gms.google-services`, `com.google.firebase.crashlytics`, and `google-services.json`). `AdAnalytics` automatically shares AdX (`AD_PLATFORM="ADX"`) and TradPlus/Facebook (`AD_PLATFORM="Facebook / TradPlus"`) `AD_IMPRESSION` events to Firebase Analytics and Meta `AppEventsLogger`.

## 2. Host App `AndroidManifest.xml`

Add your app-specific AdMob and TradPlus IDs inside `<application>` (the `:smartads` manifest already bundles `FullNativeScreen`, `CustomLinkActivity`, `WebQurekaActivity`, `AudienceNetworkActivity`, `com.facebook.sdk.AutoLogAppEventsEnabled=false`, and `com.facebook.sdk.AutoInitEnabled=false`):

```xml
<application android:name=".MyAppApplication">
    <meta-data
        android:name="com.google.android.gms.ads.APPLICATION_ID"
        android:value="ca-app-pub-xxxxxxxxxxxxxxxx~yyyyyyyyyy" />
    <meta-data
        android:name="tradplus_app_id"
        android:value="YOUR_TRADPLUS_APP_ID" />
</application>
```

## 3. Host App Wiring (`Application` & `SplashActivity`)

Extend `AdsClass.AppApplicationClass` and register your host activities before `super.onCreate()`:

```java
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
                .setOnSplashInitializeComplete((splashActivity, fromCache) -> {
                    // API/cache ready + splash ads done — host opens next screen
                    splashActivity.startActivity(new Intent(splashActivity, MainActivity.class));
                    splashActivity.finish();
                });
        super.onCreate();
    }
}
```

| Flag | Meaning |
|---|---|
| `splashAllTime=true` | Splash **UI** every launch (no API every time) |
| `splashAllTime=false` | Splash UI only first time |
| `splash1time=true` | Splash **ad** only first time |
| `splash1time=false` + `splashAllTime=true` | Splash ad every launch |
| `workertime` | Minutes — background API refresh (WorkManager), even if app closed |

Use `AdsClass.SplashActivity` (or subclass it as your launcher activity) to get reinstall-safe `LaunchRouteHelper.sanitizePrefsForThisInstall`, returning-user fast-skip (`350ms` deferred initialization), InstallReferrer `utmdata` / `isinstall` endpoint toggling (`contact.php` vs `mcontact.php`), Base64 UTF-8 config parsing, offline fallback, and `ShowSplashAdSpecial`.

## 4. Screen-Tag Placement Usage

Tag any `FrameLayout` in XML (`android:tag="recent"`) and call:
- `BannerAdManager.showBannerAd(activity, bannerContainer);`
- `NativeAdManager.showSmallNativeAd(activity, smallContainer, listener);`
- `NativeAdManager.showBigNativeAd(activity, bigContainer);`
- `AdsHandler.ShowFullScreenAd(activity, () -> navigateNext());` — gated by `intercnt` (use `1` for every click), waterfalls `newFullScreenAdPriority` until one shows. Codes 1/2/3 use **preloaded** pools (`preLoadInterAdUnits` / `preLoadAppOpenAdUnits` / `fullnativeads`, else single unit IDs).
- `AdsHandler.ShowBCBAd(activity, () -> finish());` — same waterfall, gated by `bcnt`

Optional placement modules in `AdsClass`:
- `PostCallAdManager` + `AdPreloadHelper` (`postcall_*` config keys)
- `UninstallAdManager` + library Uninstall flow (`uninstall_shortcut`, `uninstall_*` keys)

### Uninstall shortcut (server-driven)

Set `'uninstall_shortcut' => true` in remote JSON. Library auto-calls `UninstallShortcutHelper.apply(context)` from:
1. `AppApplicationClass.onCreate` (last saved flag)
2. `ApiClient.parseAndSaveAdsConfigStatic` (right after config save)

No host `MainActivity.onResume` sync needed. Host only needs `setMainActivityClass(...)` so Try Again / back returns correctly.

| Flag | Behavior |
|---|---|
| `true` | Dynamic shortcut id `shortcut_uninstall`, label Uninstall, trash icon → `UninstallSplashActivity` → Retention → Feedback → `ACTION_DELETE` |
| `false` | Removes only that shortcut id (does **not** `removeAllDynamicShortcuts`) |

AppOpen is skipped on the 3 uninstall screens. Ads use `UninstallAdManager` only.
