package com.workbuddy.yikeadblock;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 模块配置中心：所有开关与规则集中在此，改完重新构建即可生效。
 *
 * 所有类名均针对【一刻相册 6.41.3 (versionCode 521)】实测反编译验证：
 * - 实际接入 SDK：穿山甲 CSJ、百度 mobads(new sdk.api 包)、百度 nadcore、优量汇 GDT、
 *   快手、TopOn(anythink)、BeiZi倍孜、美数、海浪、Octopus、京东广告、网脉、hxad
 * - 开屏广告由应用自有 SplashActivity + CoveredSplashAdvertiseActivity 承载
 */
public final class Config {

    private Config() {
    }

    // ===== 功能开关 =====
    /** 拦截广告 SDK 的 Activity（开屏/插屏落地页等） */
    public static final boolean BLOCK_AD_ACTIVITIES = true;
    /** 额外拦截应用自有广告 Activity（如 CoveredSplashAdvertiseActivity；若启动流程异常可关掉此项） */
    public static final boolean BLOCK_APP_AD_ACTIVITIES = true;
    /** 按类名前缀阻断广告 SDK 的 View 进入视图树（开屏/横幅/信息流的核心闸门） */
    public static final boolean BLOCK_AD_VIEWS_BY_CLASS = true;
    /** 同时阻断应用自有广告包(com.baidu.youavideo.advertise)下的 View */
    public static final boolean BLOCK_APP_AD_VIEWS_BY_CLASS = true;
    /** 扫描并隐藏布局中命中广告规则的 View */
    public static final boolean HIDE_AD_VIEWS = true;
    /** 开屏页自动点击"跳过"按钮 */
    public static final boolean AUTO_CLICK_SKIP = true;
    /** 拦截主流广告 SDK 的广告加载入口方法 */
    public static final boolean BLOCK_AD_SDK_LOADERS = true;
    /** 拦截通过构造函数直接开始加载的广告类（百度新版 SDK 风格） */
    public static final boolean BLOCK_AD_CONSTRUCTORS = true;
    /** 开屏广告入口类整体短路（不加载 + 立即回调失败），解决"广告没了但等待很久" */
    public static final boolean SPLASH_FAST_FAIL = true;
    /** 广告 SDK 内部的开屏倒计时缩短到 COUNTDOWN_SHORT_MS */
    public static final boolean SHORTEN_AD_COUNTDOWN = true;
    /** 缩短后的倒计时时长（毫秒） */
    public static final long COUNTDOWN_SHORT_MS = 300L;
    /** WebView 中屏蔽广告/统计域名 */
    public static final boolean BLOCK_AD_WEBVIEW = true;

    /** 开屏广告入口类（方法名已混淆，按类整体短路） */
    public static final Set<String> SPLASH_FAST_FAIL_CLASSES = new HashSet<>(Arrays.asList(
            "com.octopus.ad.SplashAd"
    ));

    // ===== 广告 SDK Activity 拦截（前缀匹配） =====
    public static final String[] AD_SDK_PACKAGES = {
            "com.baidu.mobads",                  // 百度联盟 SSP（新版在 sdk.api 子包）
            "com.baidu.nadcore",                 // 百度 NAD 广告核心（信息流/落地页）
            "com.bytedance.sdk.openadsdk",       // 穿山甲 CSJ
            "com.qq.e",                          // 优量汇 GDT
            "com.kwad",                          // 快手磁力引擎
            "com.anythink",                      // TopOn 聚合
            "com.beizi",                         // BeiZi 倍孜
            "com.meishu.sdk",                    // 美数
            "com.hailiang.advlib",               // 海浪 advlib
            "com.octopus.ad",                    // Octopus 广告
            "com.jd.ad.sdk",                     // 京东广告
            "com.wangmai",                       // 网脉
            "com.hxad",                          // hxad
    };

    /** 应用自有广告 Activity（精确匹配，默认拦截；启动异常时关闭 BLOCK_APP_AD_ACTIVITIES） */
    public static final Set<String> APP_AD_ACTIVITIES = new HashSet<>(Arrays.asList(
            "com.baidu.youavideo.splash.ui.CoveredSplashAdvertiseActivity",
            "com.baidu.youavideo.advertise.xzadvertise.XZAdWebActivity"
    ));

    /** 应用自有广告 View 的包前缀（View 层拦截用；方法名已混淆，只能按类名拦） */
    public static final String[] APP_AD_VIEW_PREFIXES = {
            "com.baidu.youavideo.advertise.",
    };

    // ===== 广告加载入口拦截（方法级，类名已逐一验证存在） =====
    public static final Set<String> AD_LOADER_CLASSES = new HashSet<>(Arrays.asList(
            // 穿山甲 CSJ（3794 个类，入口 API）
            "com.bytedance.sdk.openadsdk.TTAdNative",
            // 百度 mobads 新版 SDK：com.baidu.mobads.sdk.api
            "com.baidu.mobads.sdk.api.SplashAd",
            "com.baidu.mobads.sdk.api.InterstitialAd",
            "com.baidu.mobads.sdk.api.BaiduNativeManager",
            "com.baidu.mobads.sdk.api.NativeCPUManager",
            "com.baidu.mobads.sdk.api.ExpressInterstitialAd",
            "com.baidu.mobads.sdk.api.PatchVideoNative",
            "com.baidu.mobads.sdk.api.BaiduNativeH5AdView",
            "com.baidu.mobads.sdk.api.BaiduNativeH5AdViewManager",
            "com.baidu.mobads.sdk.api.XNativeViewManager",
            "com.baidu.mobads.sdk.api.BaiduNativeFeedSession",
            // 优量汇 GDT
            "com.qq.e.ads.splash.SplashAD",
            "com.qq.e.ads.interstitial2.UnifiedInterstitialAD",
            // 快手
            "com.kwad.sdk.api.KsNativeAd",
            // TopOn（实际路径为 banner/interstitial/nativead/splashad.api）
            "com.anythink.banner.api.ATBannerView",
            "com.anythink.interstitial.api.ATInterstitial",
            "com.anythink.nativead.api.ATNative",
            "com.anythink.splashad.api.ATSplashAd",
            // Octopus 八爪鱼聚合（实测为当前开屏广告的主要来源）
            "com.octopus.ad.SplashAd",
            "com.octopus.ad.NativeAd",
            "com.octopus.ad.BannerAd",
            "com.octopus.ad.InterstitialAd",
            "com.octopus.ad.RewardVideoAd",
            "com.octopus.ad.FullScreenVideoAd",
            "com.octopus.ad.DrawAd",
            "com.octopus.ad.AdRequest"
    ));

    /** 通过构造函数直接发起加载的类（百度新版 SDK 风格，构造时即绑定 listener 开始请求） */
    public static final Set<String> AD_CONSTRUCTOR_CLASSES = new HashSet<>(Arrays.asList(
            "com.baidu.mobads.sdk.api.SplashAd",
            "com.baidu.mobads.sdk.api.InterstitialAd",
            "com.baidu.mobads.sdk.api.AdView",
            "com.baidu.mobads.sdk.api.BaiduNativeManager",
            "com.baidu.mobads.sdk.api.NativeCPUManager",
            "com.qq.e.ads.splash.SplashAD",
            "com.anythink.splashad.api.ATSplashAd"
    ));

    public static final Set<String> AD_LOADER_METHODS = new HashSet<>(Arrays.asList(
            "loadAd", "loadFeedAd", "loadBannerAd", "loadNativeAd", "loadNativeAdExpress",
            "loadInteractionAd", "loadFullScreenVideoAd", "loadRewardVideoAd",
            "loadSplashAd", "loadBidAd", "showAd", "showSplashAd", "load"
    ));

    /** 监听器"失败"回调方法名的匹配正则 */
    public static final String FAILBACK_METHOD_REGEX =
            "onAdFailed|onAdFailedLoad|onAdError|onError|onAdLoadFailed|onFailed"
                    + "|onAdLoadedExc|onSplashAdLoadFail|onAdFail|onLoadFailed|onAdLoadError";

    // ===== 横幅/信息流广告 View 直接隐藏（构造出来就 GONE） =====
    public static final String[] AD_VIEW_CLASSES = {
            "com.baidu.mobads.sdk.api.AdView",
            "com.baidu.mobads.sdk.api.FeedNativeView",
            "com.baidu.mobads.sdk.api.CpuAdView",
            "com.baidu.mobads.sdk.api.XNativeView",
            "com.qq.e.ads.banner2.UnifiedBannerView",
            "com.baidu.nadcore.widget.feed.AdFeedBaseView",          // 百度 nadcore 信息流广告基类
            "com.baidu.nadcore.widget.uitemplate.SimpleFeedAdInfoView",
            "com.baidu.nadcore.business.uitemplate.NadCarouselDownloadView",
            "com.baidu.nadcore.business.uitemplate.NadEnhanceButtonDownloadView",
            "com.baidu.nadcore.business.uitemplate.NadMiniVideoDownloadView",
            "com.anythink.nativead.api.ATNativeAdView",
    };

    // ===== View 名称隐藏规则 =====
    /**
     * 按 View 的资源 id 名称隐藏。已验证本版本真实 id 如：
     * ad_container / ad_image / ad_close / banner_layout / banner_ad_view / ad_sdk_h5_wv 等。
     * 词边界匹配，不误伤 head / upload 等正常 View。
     */
    public static final String HIDE_VIEW_NAME_REGEX =
            "(?i)(^|[._\\-])(ad|ads|adv|advert|advertisement|banner|splash|feedad|nativead"
                    + "|interstitial|reward|cpm|commercial|promotion|gg)([._\\-]|$)";

    /** 开屏页 Activity 类名特征（用于自动点"跳过"） */
    public static final String SPLASH_ACTIVITY_REGEX = "(?i)(splash|launch|welcome|ad)";

    // ===== WebView 广告域名拦截（contains 匹配，小写比较） =====
    public static final String[] BLOCKED_URL_KEYWORDS = {
            // 百度联盟/统计
            "mobads.baidu.com", "cpro.baidu.com", "pos.baidu.com", "union.baidu.com",
            "duclick.baidu.com", "hmma.baidu.com",
            // 穿山甲
            "snssdk.com/api/ad", "log.snssdk.com", "ads.toutiao.com", "pangolin-sdk-toutiao",
            // 优量汇
            "gdt.qq.com", "mi.gdt.qq.com",
            // BeiZi / 美数 / Octopus / 网脉等
            "beizi", "meishu", "octopusad", "wangmai", "hxad",
            // 通用监测
            "miaozhen.com", "googleads.g.doubleclick.net", "pagead2.googlesyndication.com",
    };
}
