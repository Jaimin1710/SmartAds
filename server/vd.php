<?php
/**
 * Organic / non-campaign config endpoint.
 * Upload to: http://139.59.83.165/apps/com.anyhd.videodownloader/vd.php
 *
 * App calls: {baseUrl}vd.php?utmdata=...
 * Response MUST be Base64( JSON array with 1 object ). Do not echo raw JSON.
 *
 * SmartAds 1.3.1 — keep this schema in sync with library.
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
        // Soft update (splash): isonupdate=true → skip check. false → compare to app versionName
        // (or versionCode if this value is digits-only). Mismatch → soft dialog (Update / Continue).
        'version' => '1.0.0',
        'isonupdate' => false,
        'updatelink' => 'https://play.google.com/store/apps/details?id=com.anyhd.videodownloader',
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
        // Gate (click mode when fullscreenontime=false):
        // N = show 1, then skip (N-1), repeat. 1=every, 2=show/skip/show/skip, 5=show+4 skips.
        // Fail/miss → next click retries (skips not applied until successful show).
        'intercnt' => 1,
        'bcnt' => 1,
        // extraad screen-visit gate (host ExtraAdOnScreen): N = show, then skip N-1 visits
        'qintercnt' => 1,
        'qbackcnt' => 1,
        // AppOpen on app pause→resume: every Nth return (2 = 2nd, 4th…). Needs onresume=true
        // Alternates onpauseappopen ↔ onpauseappopen2 each load
        'pausecnt' => 2,
        // fullscreenontime=true → cooldown by fullscreentime (SECONDS). false → use intercnt/bcnt clicks.
        'fullscreenontime' => false,
        'fullscreentime' => 0,
        // Loading dialog while fullscreen waterfall runs
        'showadDialog' => true,
        'timeshowad' => 3,
        // extraad: on Activity resume (not tied to intercnt skips). extratime = link count per hit
        'extraad' => false,
        'extratime' => 1,
        'extraadstimer' => 0,
        'postcalltimer' => 12000,
        'closentv' => 0,
        // FullNative close X delay (seconds). 0 = X immediate. System back blocked until X shows.
        'nttime' => 5,
        'ntdialog' => false,
        'nttext' => '',
        'closesec' => 0,
        // Shared big+small native preload (uses preloadnativeads pool when set)
        'needPreloadntv' => true,
        'preloadBigNtv' => true,
        // AdMob/AdX/FB only: custom Glide image over MediaView (MediaView stays INVISIBLE, not GONE)
        'isntvimg' => false,
        'iscustomtabextraads' => false,
        'affilateadlink' => '',

        // ===== ALL *Priority = ROUND-ROBIN per show; *FailPriority = only if that turn fails =====

        // Fullscreen: 1=Interstitial, 2=AppOpen, 3=FullNative, 4=Qureka CustomTab, 5=Rewarded
        // Rotate which format is tried FIRST; on fail soft-fallback walks rest of list (max show-rate)
        // Fill qurekalinks + fullnativeads or codes 3/4 will skip to next
        'newFullScreenAdPriority' => [1, 2, 3, 4],

        // Banner (standalone): 1=AdMob 2=AdX 3=TradPlus 5=Adaptive 6=MREC
        'bannerPriority' => [1, 5],
        'bannerFailPriority' => [1],

        // Small native (inline / media / compact share this):
        // 1=AdMob 2=AdX 3=FB/TradPlus 4=Qureka/affiliate 5=Banner fill
        // code 5 size: INLINE → smart/adaptive; MEDIA + COMPACT → medium-rectangle
        'smallNativePriority' => [1, 2, 3, 4, 5],
        'smallNativeFailPriority' => [1, 5],

        // Big native:
        // 1=AdMob 2=AdX 3=FB 4=Qureka 5=Banner fill (medium-rectangle so slot not empty)
        // 6=MREC also supported (same MREC fill)
        'bigNativePriority' => [1, 2, 3, 4, 5],
        'bigNativeFailPriority' => [1, 5],

        // Network waterfall inside each format: 1=AdMob, 2=AdX, 3=TradPlus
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
        // REQUIRED when fullscreen priority has 3 — preloaded full native
        // Example: ['ca-app-pub-xxx/yyy|5.0', 'ca-app-pub-xxx/zzz|3.0']
        'fullnativeads' => [
            'ca-app-pub-3940256099942544/2247696110|5.0',
        ],
        // Shared Big+Small native preload IDs (same list + rotating index).
        // Empty → static admobnative/adxnative / admobsmallnative via priority
        // Example: ['ca-app-pub-xxx/aaa|5.0', 'ca-app-pub-xxx/bbb|3.0']
        'preloadnativeads' => [],

        // code 4 Qureka/affiliate native — REQUIRED arrays when priority has 4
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
        // code 4 fullscreen Qureka Custom Tab (empty = skip)
        'qurekalinks' => [
            'https://www.google.com',
        ],
        // Used when isntvimg=true (AdMob/AdX/FB) OR always for Qureka native media
        // Also accepts key alias: ntvimage
        'ntvimageList' => [
            // 'https://your-cdn.com/native1.jpg',
            // 'https://your-cdn.com/native2.jpg',
        ],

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
        // Light theme native colors (default). Used always when setHaveDarkMode(false).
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
        // Dark theme (*_dark) — used only if host setHaveDarkMode(true) + night UI on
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
        // Screen-tag keys (showbanner*, need_inline_*, bignative_*, *_home, …) = host-app PHP only — not here.
    ]
];

// Library expects Base64 UTF-8 of JSONArray (index 0 = config object)
echo base64_encode(json_encode($config, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE));
