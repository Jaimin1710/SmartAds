<?php
/**
 * Organic / non-campaign config endpoint.
 * Upload to: http://139.59.83.165/apps/com.anyhd.videodownloader/vd.php
 *
 * App calls: {baseUrl}vd.php?utmdata=...
 * Response MUST be Base64( JSON array with 1 object ). Do not echo raw JSON.
 */
header('Content-Type: text/plain; charset=utf-8');
header('Cache-Control: no-store, no-cache, must-revalidate');

// Optional: read utm from app (InstallReferrer)
$utmdata = isset($_GET['utmdata']) ? $_GET['utmdata'] : '';

$config = [
    [
        // ===== App features (newmode/direct_home_mode/smartwake are app-specific — not used by SDK) =====
        // true = publish dynamic "Uninstall" shortcut → UninstallSplashActivity chain
        // false = delete shortcut id shortcut_uninstall only (other shortcuts untouched)
        'uninstall_shortcut' => true,
        'version' => '1.0.0',
        'isonupdate' => false,
        'updatelink' => '',
        'privacy' => 'https://your-privacy-policy-link.com',
        'workertime' => 60,

        // ===== Facebook SDK (dynamic init) =====
        'fbid' => 'YOUR_FB_APP_ID',
        'fbclient' => 'YOUR_FB_CLIENT_TOKEN',

        // ===== Splash / global toggles =====
        'adsonsplash' => true,
        // true = splash ad only 1st time (even if splashAllTime shows UI every launch)
        'splash1time' => false,
        // true = SplashActivity UI every launch (API still only 1st time + workertime worker)
        'splashAllTime' => true,
        'interonsplash' => true,
        'onback' => true,
        'onresume' => true,
        // Gate: 1 = every click attempts ad (max show-rate). 2 = every 2nd click, etc.
        'intercnt' => 1,
        'bcnt' => 1,
        'qintercnt' => 1,
        'qbackcnt' => 1,
        'pausecnt' => 2,
        'fullscreenontime' => false,
        'fullscreentime' => 0,
        'showadDialog' => true,
        'timeshowad' => 3,
        'extraad' => false,
        'extratime' => 0,
        'extraadstimer' => 0,
        'postcalltimer' => 12000,
        'closentv' => 0,
        // Full native close X delay (seconds). 0 = X immediate. System back blocked until X.
        'nttime' => 5,
        'ntdialog' => false,
        'nttext' => '',
        'closesec' => 0,
        'needPreloadntv' => true,
        'preloadBigNtv' => true,
        'isntvimg' => false,
        'iscustomtabextraads' => false,
        'affilateadlink' => '',

        // ===== Fullscreen ROUND-ROBIN (click1=1st, click2=2nd…). Soft-fallback if that format fails.
        // 1=Interstitial, 2=AppOpen, 3=FullNative, 4=Qureka CustomTab, 5=Rewarded
        // Fill qurekalinks + fullnativeads or codes 3/4 will skip
        'newFullScreenAdPriority' => [1, 2, 3, 4],
        // ALL *Priority arrays = ROUND-ROBIN per show; *FailPriority = only if that turn fails
        // Banner: 1=AdMob 2=AdX 3=TradPlus 5=Adaptive 6=MREC
        'bannerPriority' => [1, 5],
        'bannerFailPriority' => [1],
        'smallNativePriority' => [1, 2],
        'smallNativeFailPriority' => [1],
        'bigNativePriority' => [1, 2],
        'bigNativeFailPriority' => [1],
        // interstitial/appopen/rewarded: 1=AdMob, 2=AdX, 3=TradPlus
        'interstitialPriority' => [1, 2, 3],
        'interstitialFailPriority' => [1, 2],
        'rewardedPriority' => [1, 2, 3],
        'rewardedFailPriority' => [1, 2],
        'appOpenPriority' => [1, 2],
        'appOpenFailPriority' => [1],
        'extraadsPriority' => [1],
        'postcall_priority' => [1],
        'postcall_banner_priority' => [1],
        'postcall_bignative_priority' => [1],
        'uninstall_native_priority' => [1],
        'uninstall_native_fail_priority' => [1],
        'uninstall_inter_priority' => [1],
        'uninstall_inter_fail_priority' => [1],
        // ONLY UninstallSplash: true=Interstitial, false=AppOpen. Retention/Feedback always use uninstall_inter_priority
        'uninstall_interonsplash' => true,

        // ===== Fullscreen PRELOAD pools (instant on click). Empty list → uses single unit IDs below
        'preLoadInterAdUnits' => [],
        'preLoadAppOpenAdUnits' => [],
        // REQUIRED when priority has 3 — preloaded full native
        // Example: ['ca-app-pub-xxx/yyy|5.0', 'ca-app-pub-xxx/zzz|3.0']
        // code 3 — put real native units here (or admobnative below is used as fallback)
        'fullnativeads' => [
            'ca-app-pub-3940256099942544/2247696110|5.0',
        ],
        // Shared Big+Small native preload IDs (same list + rotating index). Empty → static admobnative/adxnative via bigNativePriority
        // Example: ['ca-app-pub-xxx/aaa|5.0', 'ca-app-pub-xxx/bbb|3.0']
        'preloadnativeads' => [],
        'affilateadlogo' => [],
        'affilateadheadline' => [],
        'affilateadsubtext' => [],
        'affilateadbutton' => [],
        // code 4 — REQUIRED for Qureka Custom Tab (empty = skip, no inter steal)
        'qurekalinks' => [
            'https://www.google.com',
        ],
        'ntvimageList' => [],

        // ===== Single ad unit IDs — REPLACE with your real / test units =====
        'onpauseappopen' => 'ca-app-pub-3940256099942544/9257395921',
        'onpauseappopen2' => 'ca-app-pub-3940256099942544/9257395921',
        'admobintertitial' => 'ca-app-pub-3940256099942544/1033173712',
        'adxintertitial' => 'ca-app-pub-3940256099942544/1033173712',
        'fbintertitial' => 'YOUR_TRADPLUS_INTER_UNIT',
        'adxappopen' => 'ca-app-pub-3940256099942544/9257395921',
        'admobappopen' => 'ca-app-pub-3940256099942544/9257395921',
        'admobreward' => 'ca-app-pub-3940256099942544/5224354917',
        'adxreward' => 'ca-app-pub-3940256099942544/5224354917',
        'fbreward' => 'YOUR_TRADPLUS_REWARD_UNIT',
        'admobbanner' => 'ca-app-pub-3940256099942544/6300978111',
        'adxbanner' => 'ca-app-pub-3940256099942544/6300978111',
        'fbbanner' => 'YOUR_TRADPLUS_BANNER_UNIT',
        'admobadaptivebanner' => 'ca-app-pub-3940256099942544/6300978111',
        'adxadaptivebanner' => 'ca-app-pub-3940256099942544/6300978111',
        'admobnative' => 'ca-app-pub-3940256099942544/2247696110',
        'adxnative' => 'ca-app-pub-3940256099942544/2247696110',
        'fbnative' => 'YOUR_TRADPLUS_NATIVE_UNIT',
        'admobsmallnative' => 'ca-app-pub-3940256099942544/2247696110',
        'adxsmallnative' => 'ca-app-pub-3940256099942544/2247696110',
        'fbsmallnative' => 'YOUR_TRADPLUS_SMALL_NATIVE_UNIT',
        'admobbignative_langauge' => 'ca-app-pub-3940256099942544/2247696110',
        'adxbignative_langauge' => 'ca-app-pub-3940256099942544/2247696110',
        'fbbignative_langauge' => 'YOUR_TRADPLUS_NATIVE_UNIT',
        'postcall_admobbanner' => 'ca-app-pub-3940256099942544/6300978111',
        'postcall_adxbanner' => 'ca-app-pub-3940256099942544/6300978111',
        'postcall_fbbanner' => 'YOUR_TRADPLUS_BANNER_UNIT',
        'postcall_admob_bignative' => 'ca-app-pub-3940256099942544/2247696110',
        'postcall_adx_bignative' => 'ca-app-pub-3940256099942544/2247696110',
        'postcall_fb_bignative' => 'YOUR_TRADPLUS_NATIVE_UNIT',

        // ===== Native colors =====
        'bignative_backgroundcolor' => '#FFFFFF',
        'bignative_btncolor' => '#1A73E8',
        'bignative_btntextcolor' => '#FFFFFF',
        'bignative_headlinecolor' => '#212121',
        'bignative_bodylinecolor' => '#757575',
        'smallnative_backgroundcolor' => '#FFFFFF',
        'smallnative_btncolor' => '#1A73E8',
        'smallnative_btntextcolor' => '#FFFFFF',
        'smallnative_headlinecolor' => '#212121',
        'smallnative_bodylinecolor' => '#757575',

        // ===== App-wise params (per app — showbanner*, need_inline_*, inlineposition_*, *_home, etc.) =====
        // Add screen-tag / feature keys here per host app, e.g.:
        // 'showbannerhome' => true,
        // 'need_inline_in_home' => true,
        // 'inlineposition_home' => 0,
        // 'admobsmallnative_home' => '...',
        // 'bignative_home' => true,
        // 'my_app_feature_x' => true,
    ]
];

// Library expects Base64 UTF-8 of JSONArray (index 0 = config object)
echo base64_encode(json_encode($config, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE));
