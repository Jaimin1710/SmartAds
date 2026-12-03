package AdsClass;

import android.app.Activity;
import android.content.Context;
import android.util.Base64;

import androidx.test.core.app.ApplicationProvider;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.nio.charset.StandardCharsets;
import java.util.List;

import Helpers.AdUtils;
import Helpers.InstallReferrerHelper;
import Helpers.LaunchRouteHelper;
import Helpers.SessionManager;
import Models.AdUnitEcpmItem;
import Models.NextScreen;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SmartAdsArchitectureTest {

    private Context context;

    private static class DummyMainActivity extends Activity {}
    private static class DummyPermissionActivity extends Activity {}
    private static class DummyLanguageActivity extends Activity {}
    private static class DummyAppLockActivity extends Activity {}

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        SessionManager.getEditor(context).clear().commit();
        SmartAdsConfig.getInstance()
                .setFallbackBaseUrl("https://cdn.example.com/v1/")
                .setOrganicFilename("contact.php")
                .setCampaignFilename("mcontact.php");
        LaunchRouteHelper.registerRoutes(
                DummyMainActivity.class,
                DummyPermissionActivity.class,
                DummyLanguageActivity.class,
                DummyAppLockActivity.class
        );
        LaunchRouteHelper.setAppLockStateProvider(null);
    }

    @Test
    public void installReferrer_detectsCampaignKeywords() {
        assertTrue(InstallReferrerHelper.isCampaignTraffic("utm_source=google&gclid=Cj0KCQ"));
        assertTrue(InstallReferrerHelper.isCampaignTraffic("utm_source=Facebook&campaign=1"));
        assertTrue(InstallReferrerHelper.isCampaignTraffic("fbclid=IwAR12345"));
        assertTrue(InstallReferrerHelper.isCampaignTraffic("utm_medium=instagram_stories"));
        assertFalse(InstallReferrerHelper.isCampaignTraffic("utm_source=google-play&utm_medium=organic"));
        assertFalse(InstallReferrerHelper.isCampaignTraffic(""));
    }

    @Test
    public void apiClient_togglesEndpointByIsInstall() {
        SessionManager.putString(context, SessionManager.PREF_UTM_DATA, "gclid=abc 123");
        SessionManager.putBoolean(context, SessionManager.KEY_IS_INSTALL, false);
        assertEquals(
                "https://cdn.example.com/v1/contact.php?utmdata=gclid%3Dabc+123",
                ApiClient.buildRequestUrl(context)
        );

        SessionManager.putBoolean(context, SessionManager.KEY_IS_INSTALL, true);
        assertEquals(
                "https://cdn.example.com/v1/mcontact.php?utmdata=gclid%3Dabc+123",
                ApiClient.buildRequestUrl(context)
        );
    }

    @Test
    public void apiClient_usesCustomOrganicAndCampaignFilenames() {
        SmartAdsConfig.getInstance()
                .setFallbackBaseUrl("http://139.59.83.165/apps/com.anyhd.videodownloader/")
                .setOrganicFilename("vd.php")
                .setCampaignFilename("mvd.php");

        SessionManager.putString(context, SessionManager.PREF_UTM_DATA, "");
        SessionManager.putBoolean(context, SessionManager.KEY_IS_INSTALL, false);
        assertEquals(
                "http://139.59.83.165/apps/com.anyhd.videodownloader/vd.php?utmdata=",
                ApiClient.buildRequestUrl(context)
        );

        SessionManager.putBoolean(context, SessionManager.KEY_IS_INSTALL, true);
        assertEquals(
                "http://139.59.83.165/apps/com.anyhd.videodownloader/mvd.php?utmdata=",
                ApiClient.buildRequestUrl(context)
        );
    }

    @Test
    public void apiClient_decodesBase64AndParsesFullSchemaAndDynamicPrefixes() throws Exception {
        JSONObject config = new JSONObject();
        config.put("newmode", true);
        config.put("directhomemode", false);
        config.put("smartWake", "1");
        config.put("uninstallShortcut", true);
        config.put("version", "2.4.0");
        config.put("isonupdate", "0");
        config.put("updatelink", "https://play.google.com/store/apps/details?id=com.smartads");
        config.put("privacy", "https://example.com/privacy");
        config.put("workertime", 45);
        config.put("fbid", "99887766");
        config.put("fbclient", "client_tok_abc");
        config.put("TARGET_READY_ADS", 3);
        config.put("MAX_PARALLEL_LOADS", 4);
        config.put("adsonsplash", true);
        config.put("splash1time", false);
        config.put("splashAllTime", true);
        config.put("interonsplash", true);
        config.put("onback", "1");
        config.put("onresume", "1");
        config.put("intercnt", 2);
        config.put("bcnt", 3);
        config.put("pausecnt", 2);
        config.put("postCallTimer", 12000);
        config.put("newFullScreenAdPriority", new JSONArray("[1,7,2,4]"));
        config.put("newFullScreenAdClicker", new JSONArray("[1,1,1,2,1,3]"));
        config.put("floorInterAdUnits", new JSONArray("[\"unit_low|2.5\",\"unit_high|15.0\"]"));
        config.put("qurekaLinks", new JSONArray("[\"https://qureka.example/1\"]"));
        config.put("admobsmallnative", "ca-app-pub-default/small");
        config.put("admobsmallnative_recent", "ca-app-pub-recent/small");
        config.put("need_inline_in_recent", "1");
        config.put("inlineposition_recent", 5);
        config.put("showbannerMainActivity", "1");
        config.put("need_inline_in_privatevault", "0");
        config.put("inlineposition_privatev", 7);
        config.put("bignative_langauge", "1");
        config.put("bignative_backgroundcolor", "#123456");
        config.put("smallnative_btncolor", "#FF5500");

        JSONArray arr = new JSONArray().put(config);
        String encoded = Base64.encodeToString(
                arr.toString().getBytes(StandardCharsets.UTF_8), Base64.DEFAULT);

        JSONObject parsed = ApiClient.decodeAndSaveResponse(context, encoded);
        assertNotNull(parsed);
        assertFalse(SessionManager.getString(context, SessionManager.KEY_CACHED_ADS_CONFIG, "").isEmpty());

        assertTrue(SessionManager.getBoolean(context, SessionManager.KEY_NEW_MODE, false));
        assertFalse(SessionManager.getBoolean(context, SessionManager.KEY_DIRECT_HOME_MODE, true));
        assertTrue(SessionManager.getBoolean(context, SessionManager.KEY_SMART_WAKE, false));
        assertTrue(SessionManager.getBoolean(context, SessionManager.KEY_UNINSTALL_SHORTCUT, false));
        assertEquals(45, SessionManager.getInt(context, SessionManager.KEY_WORKER_TIME, 0));
        assertEquals(12000, SessionManager.getInt(context, SessionManager.KEY_POSTCALL_TIMER, 0));
        assertEquals("99887766", SessionManager.getString(context, SessionManager.KEY_FB_ID, ""));
        assertEquals("client_tok_abc", SessionManager.getString(context, SessionManager.KEY_FB_CLIENT, ""));
        assertEquals(3, SessionManager.getInt(context, SessionManager.KEY_TARGET_READY_ADS, 0));
        assertEquals(4, SessionManager.getInt(context, SessionManager.KEY_MAX_PARALLEL_LOADS, 0));

        // Screen tags & dynamic prefix loop checks
        assertEquals("ca-app-pub-recent/small",
                SessionManager.resolveAdUnitForTag(context, SessionManager.KEY_ADMOB_SMALL_NATIVE, "recent"));
        assertEquals("ca-app-pub-default/small",
                SessionManager.resolveAdUnitForTag(context, SessionManager.KEY_ADMOB_SMALL_NATIVE, "unknown_screen"));
        assertTrue(SessionManager.isScreenSmallNativeEnabled(context, "recent"));
        assertEquals(5, SessionManager.getScreenInlinePosition(context, "recent", 0));
        assertFalse(SessionManager.isScreenSmallNativeEnabled(context, "private_vault"));
        assertEquals(7, SessionManager.getScreenInlinePosition(context, "private_vault", 0));
        assertTrue(SessionManager.isScreenBannerEnabled(context, "MainActivity"));
        assertTrue(SessionManager.isScreenBigNativeEnabled(context, "language"));
        assertEquals("#123456", SessionManager.getString(context, SessionManager.KEY_BIGNATIVE_BG_COLOR, ""));
        assertEquals("#FF5500", SessionManager.getString(context, SessionManager.KEY_SMALLNATIVE_BTN_COLOR, ""));

        // eCPM sorting highest-first
        List<AdUnitEcpmItem> floorItems = SessionManager.getEcpmItems(context, SessionManager.KEY_FLOOR_INTER_AD_UNITS);
        assertEquals(2, floorItems.size());
        assertEquals("unit_high", floorItems.get(0).getAdUnitId());
        assertEquals("unit_low", floorItems.get(1).getAdUnitId());
    }

    @Test
    public void launchRouteHelper_resolvesModesAndReinstallSanitization() {
        // newmode=true -> PERMISSION -> LANGUAGE -> APPLOCK -> MAIN
        SessionManager.putBoolean(context, SessionManager.KEY_NEW_MODE, true);
        SessionManager.putBoolean(context, SessionManager.KEY_DIRECT_HOME_MODE, true);
        assertEquals(NextScreen.PERMISSION, LaunchRouteHelper.resolveNextScreen(context));

        LaunchRouteHelper.markPermissionFlowCompleted(context, true);
        assertEquals(NextScreen.LANGUAGE, LaunchRouteHelper.resolveNextScreen(context));

        LaunchRouteHelper.markLanguageFlowCompleted(context, true);
        LaunchRouteHelper.setAppLockEnabled(context, true);
        assertEquals(NextScreen.APPLOCK, LaunchRouteHelper.resolveNextScreen(context));

        SessionManager.putBoolean(context, SessionManager.KEY_APP_LOCK_UNLOCKED, true);
        assertEquals(NextScreen.MAIN, LaunchRouteHelper.resolveNextScreen(context));

        // newmode=false + direct_home_mode=true -> skips permission/language
        LaunchRouteHelper.markPermissionFlowCompleted(context, false);
        LaunchRouteHelper.markLanguageFlowCompleted(context, false);
        SessionManager.putBoolean(context, SessionManager.KEY_NEW_MODE, false);
        SessionManager.putBoolean(context, SessionManager.KEY_DIRECT_HOME_MODE, true);
        assertEquals(NextScreen.MAIN, LaunchRouteHelper.resolveNextScreen(context));

        // Simulate Play Auto Backup restore where real OS firstInstallTime differs from backed-up timestamp
        org.robolectric.Shadows.shadowOf(context.getPackageManager())
                .getInternalMutablePackageInfo(context.getPackageName()).firstInstallTime = 99999L;
        SessionManager.putBoolean(context, SessionManager.KEY_SPLASH_FIRST_TIME_DONE, true);
        LaunchRouteHelper.markPermissionFlowCompleted(context, true);
        SessionManager.putLong(context, SessionManager.KEY_INSTALL_TIMESTAMP, 12345L);

        LaunchRouteHelper.sanitizePrefsForThisInstall(context);
        assertFalse(SessionManager.getBoolean(context, SessionManager.KEY_SPLASH_FIRST_TIME_DONE, true));
        assertFalse(LaunchRouteHelper.isPermissionFlowCompleted(context));
        assertTrue(SessionManager.getBoolean(context, SessionManager.KEY_IS_FIRST_APP_LAUNCH, false));
        assertEquals(99999L, SessionManager.getLong(context, SessionManager.KEY_INSTALL_TIMESTAMP, 0L));
    }

    @Test
    public void adUtils_parsesColorsAndPreloadedWrapperTtl() {
        assertEquals(0xFFFF0000, AdUtils.parseColorSafe("FF0000", 0));
        assertEquals(0xFF112233, AdUtils.parseColorSafe("#112233", 0));
        assertEquals(0xFFABCDEF, AdUtils.parseColorSafe("not-a-color", 0xFFABCDEF));

        Models.PreloadedAdWrapper<String> wrapper =
                new Models.PreloadedAdWrapper<>("ad_obj", "unit_1", 10.0, 0);
        assertFalse(wrapper.isExpired());
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofMinutes(56));
        assertTrue(wrapper.isExpired());
    }
}
