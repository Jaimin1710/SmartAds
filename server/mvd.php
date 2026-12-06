<?php
/**
 * Campaign / paid-install config endpoint (gclid, fbclid, facebook, instagram).
 * Upload to: http://139.59.83.165/apps/com.anyhd.videodownloader/mvd.php
 *
 * Same schema as vd.php — usually higher eCPM / different units for paid users.
 * Response MUST be Base64( JSON array with 1 object ).
 *
 * SmartAds 1.3.1 — keep this schema in sync with library.
 */
header('Content-Type: text/plain; charset=utf-8');
header('Cache-Control: no-store, no-cache, must-revalidate');

$utmdata = isset($_GET['utmdata']) ? $_GET['utmdata'] : '';

$config = [
    [
        // true = dynamic Uninstall shortcut; false = remove id shortcut_uninstall only
        'uninstall_shortcut' => true,
        'version' => '1.0.0',
        'isonupdate' => false,
        'updatelink' => '',
        'privacy' => 'https://your-privacy-policy-link.com',
        'workertime' => 60,

        // ===== Facebook SDK =====
        'fbid' => 'YOUR_FB_APP_ID',
        'fbclient' => 'YOUR_FB_CLIENT_TOKEN',

        // ===== Splash / global toggles =====
        'adsonsplash' => true,
        'splash1time' => false,
        'splashAllTime' => true,
        'interonsplash' => true,
        'onback' => true,
        'onresume' => true,
        'intercnt' => 1,
        'bcnt' => 1,
        'qintercnt' => 1,
        'qbackcnt' => 1,
        // AppOpen on pause→resume every Nth return; alternates onpauseappopen / onpauseappopen2
        'pausecnt' => 1,
        // fullscreenontime=true → cooldown by fullscreentime (SECONDS). false → use intercnt/bcnt clicks.
        'fullscreenontime' => false,
        'fullscreentime' => 0,
        // Loading dialog while fullscreen waterfall runs
        'showadDialog' => true,
        'timeshowad' => 2,
        'extraad' => false,
        'extratime' => 0,
        'extraadstimer' => 0,
        'postcalltimer' => 12000,
        'closentv' => 0,
        // FullNative close X delay (seconds). 0 = X immediate.
        'nttime' => 0,
        'ntdialog' => false,
        'nttext' => '',
        'closesec' => 0,
        'needPreloadntv' => true,
        'preloadBigNtv' => true,
        // AdMob/AdX/FB: custom image over MediaView (INVISIBLE, not GONE)
        'isntvimg' => false,
        'iscustomtabextraads' => false,
        'affilateadlink' => '',

        // ===== ALL *Priority = ROUND-ROBIN per show; *FailPriority = only if that turn fails =====

        // Fullscreen: 1=Inter 2=AppOpen 3=FullNative 4=Qureka 5=Rewarded
        // Rotate primary; fail → soft-fallback rest of list (max show-rate)
        'newFullScreenAdPriority' => [1, 2, 3, 4],

        // Banner: 1=AdMob 2=AdX 3=TradPlus 5=Adaptive 6=MREC
        'bannerPriority' => [1, 5],
        'bannerFailPriority' => [1],

        // Small native: 1=AdMob 2=AdX 3=FB 4=Qureka 5=Banner
        // code 5: INLINE→smart; MEDIA/COMPACT→MREC
        'smallNativePriority' => [1, 2, 3, 4, 5],
        'smallNativeFailPriority' => [1, 5],

        // Big native: 1=AdMob 2=AdX 3=FB 4=Qureka 5=MREC banner fill
        'bigNativePriority' => [1, 2, 3, 4, 5],
        'bigNativeFailPriority' => [1, 5],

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
        'uninstall_interonsplash' => true,

        'preLoadInterAdUnits' => [],
        'preLoadAppOpenAdUnits' => [],
        'fullnativeads' => [
            'ca-app-pub-3940256099942544/2247696110|5.0',
        ],
        'preloadnativeads' => [],

        'affilateadlogo' => [
            'https://via.placeholder.com/96',
        ],
        'affilateadheadline' => [
            'Play & Win Rewards',
        ],
        'affilateadsubtext' => [
            'Tap to continue',
        ],
        'affilateadbutton' => [
            'Play Now',
        ],
        'qurekalinks' => [
            'https://www.google.com',
        ],
        'ntvimageList' => [],

        // ===== Ad units (Google TEST IDs — replace for production) =====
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
        'bignative_backgroundcolor_dark' => '#121212',
        'bignative_btncolor_dark' => '#8AB4F8',
        'bignative_btntextcolor_dark' => '#000000',
        'bignative_headlinecolor_dark' => '#FFFFFF',
        'bignative_bodylinecolor_dark' => '#B0B0B0',
        'smallnative_backgroundcolor_dark' => '#1E1E1E',
        'smallnative_btncolor_dark' => '#8AB4F8',
        'smallnative_btntextcolor_dark' => '#000000',
        'smallnative_headlinecolor_dark' => '#FFFFFF',
        'smallnative_bodylinecolor_dark' => '#B0B0B0',
    ]
];

echo base64_encode(json_encode($config, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE));
