# YikeAdBlocker — 一刻相册去广告 LSPosed 模块

针对 **一刻相册（com.baidu.youavideo）** 的 LSPosed 模块，去除开屏广告、横幅广告，
并拦截主流广告 SDK 的加载请求。纯本地 Hook，不修改 APK，不触碰应用数据。

## 功能一览

| 功能 | 实现 | 开关（Config.java） |
|------|------|---------------------|
| 广告 Activity 拦截 | hook `Instrumentation.callActivityOnCreate`，命中广告 SDK 包名的 Activity 直接 finish | `BLOCK_AD_ACTIVITIES` |
| View/Window 闸门 | `ViewGroup.addView` / `addViewInLayout` / `WindowManagerGlobal.addView` 的 before 阶段，按类名前缀阻止广告 View/全屏窗口进入渲染（覆盖 Octopus 覆盖式开屏等绕过 View 树的场景） | `BLOCK_AD_VIEWS_BY_CLASS` |
| 开屏快速失败 | 对 Octopus `SplashAd` 等开屏入口类整体短路：不发起加载、立即回调"加载失败"，宿主秒进主界面（解决"广告没了但等待很久"） | `SPLASH_FAST_FAIL` |
| 开屏倒计时缩短 | 广告 SDK 包下创建的 `CountDownTimer` 时长统一压到 300ms（兜底防残留等待） | `SHORTEN_AD_COUNTDOWN` |
| 广告 View 隐藏 | 扫描 View 树，资源 id 名称命中规则的置为 GONE（词边界匹配，不误伤 head/upload 等） | `HIDE_AD_VIEWS` |
| 开屏自动跳过 | 开屏类页面发现"跳过"按钮自动点击（每个 Activity 只点一次） | `AUTO_CLICK_SKIP` |
| SDK 加载拦截 | 对穿山甲/百度 SSP/优量汇/快手/TopOn/Octopus 等的加载入口做替换，并回调失败监听器，不卡 loading | `BLOCK_AD_SDK_LOADERS` |
| 构造即拦截 | 百度新版 SDK 等"构造函数即加载"的类，构造后立即回调失败分支 | `BLOCK_AD_CONSTRUCTORS` |
| WebView 广告域名拦截 | loadUrl/postUrl 命中广告/统计域名直接丢弃 | `BLOCK_AD_WEBVIEW` |

所有开关与规则集中在 `app/src/main/java/com/workbuddy/yikeadblock/Config.java`。

## 前置条件（重要，先排雷）

### ⚠️ 关于"临时 root"

LSPosed 需要 Zygisk 环境才能注入，而 Zygisk/LSPosed 都是以 **root 管理器的模块** 形式安装的。
**如果手机没有解锁 BootLoader，只有重启即失效的"临时 root"，那么：**

- LSPosed 即使当次刷入成功，**重启后随临时 root 一起失效**，每次开机都要重新搞，不具备日常可用性；
- 结论：**临时 root 下这个方案无法稳定工作**。要长期使用，必须先解锁 BL + 装持久 root（Magisk / KernelSU / APatch）。

红米 K90 Pro Max 解锁 BL 需在小米社区申请解锁资格（澎湃OS 对解锁政策持续收紧，审核周期较长，请自行评估）。

### 环境要求（BL 已解锁、root 已持久化的前提下）

| 组件 | 说明 |
|------|------|
| Root 管理器 | Magisk（打开 Zygisk 开关）/ KernelSU / APatch |
| Zygisk 实现 | Magisk 内置 Zygisk，或 KSU/APatch 装 **Zygisk Next** / NeoZygisk / ReZygisk |
| LSPosed | 官方 **LSPosed v2.x**（v2.2.3 起，支持 Android 16~18）或 **Vector 2.x**（JingMatrix fork，明确支持澎湃OS 3/4） |
| 一刻相册 | 建议用官方渠道版本（当前 6.43.x）；应用更新后可能需要补规则 |

## 下载

直接安装已构建好的模块（针对一刻相册 6.41.3 实测校准，含"开屏秒进"修复）：

- [`release/YikeAdBlocker-1.0.0-fixed.apk`](release/YikeAdBlocker-1.0.0-fixed.apk)

## 构建步骤

1. 安装 **Android Studio**（Hedgehog 或更新版本，需含 JDK 17）；
2. 打开本目录（`YikeAdBlocker/`）作为项目；若提示缺少 Gradle wrapper，按 IDE 提示允许其自动生成/同步即可；
3. 菜单 `Build → Build Bundle(s) / APK(s) → Build APK(s)`；
4. 产物在 `app/build/outputs/apk/debug/app-debug.apk`（debug 签名可直接安装）。

也可以命令行构建：`./gradlew assembleDebug`（首次需生成 wrapper：`gradle wrapper`）。

## 安装与启用

1. 将 APK 安装到手机（`adb install app-debug.apk` 或直接传到手机安装）；
2. 打开 LSPosed 管理器 → 模块 → 勾选「一刻相册去广告」；
3. 作用域会自动推荐「一刻相册」，确认勾选；
4. **重启手机**（或使用 LSPosed 的软重启）；
5. 打开一刻相册验证效果。

## 查看日志 / 调优

- LSPosed 管理器 → 日志，或 `adb logcat | grep YikeAdBlock`；
- 日志会打印每次命中：拦截了哪个 Activity、隐藏了哪个 View、屏蔽了哪个域名；
- 若某类广告未拦截（通常是信息流广告用了私有类名）：
  1. 用 jadx 反编译当前版本的一刻相册 APK，搜索 `mobads` / `openadsdk` / 广告位 ID 字符串，找到实际广告加载类；
  2. 把类名/方法名补进 `Config.AD_LOADER_CLASSES` / `AD_LOADER_METHODS`；
  3. 若是应用自绘广告位，把对应布局的 View id 名称补进 `HIDE_VIEW_NAME_REGEX`；
  4. 重新构建安装即可。

## 局限性（如实说明）

- 规则已针对用户提供的一刻相册 APK（**6.41.3 / versionCode 521**）离线反编译验证：
  - 已确认接入 13 个广告 SDK（穿山甲、百度 mobads 新版 `sdk.api`、百度 nadcore、优量汇、快手、TopOn、BeiZi 倍孜、美数、海浪、Octopus、京东广告、网脉、hxad），前缀与入口类名全部核对；
  - 开屏广告由应用自有 `SplashActivity` + `CoveredSplashAdvertiseActivity` 承载，已加入拦截名单（若启动流程异常，在 Config 里关闭 `BLOCK_APP_AD_ACTIVITIES`）；
  - 资源表中的真实广告 id（`ad_container`、`banner_layout`、`ad_sdk_h5_wv` 等）与隐藏正则已核对；
- 应用升级后（如 6.43.x）混淆类名可能变化，需要重新按调优流程核对；
- 极少数页面可能因广告占位被隐藏出现小布局空洞，属预期行为，可在 Config 里放宽规则。

## 免责声明

仅供个人学习与个人设备本地化定制使用，请勿用于商业用途或二次分发。广告是免费应用的开发者收入来源，若使用体验良好，建议理解并支持官方的会员去广告方案（如一刻相册随心卡）。
