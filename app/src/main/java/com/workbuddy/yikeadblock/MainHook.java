package com.workbuddy.yikeadblock;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * LSPosed 模块入口。
 * 仅注入目标应用：一刻相册 com.baidu.youavideo。
 */
public final class MainHook implements IXposedHookLoadPackage {

    public static final String TAG = "YikeAdBlock";
    public static final String TARGET_APP = "com.baidu.youavideo";

    @Override
    public void handleLoadPackage(final LoadPackageParam lpp) {
        if (!TARGET_APP.equals(lpp.packageName)) {
            return;
        }
        if (!lpp.isFirstApplication) {
            return;
        }

        log("模块已注入，目标进程: " + lpp.processName + "，appVersion=" + getAppVersion());

        // 每组 hook 独立隔离：一组失败不影响其他组，也绝不让宿主崩溃
        HookSafety.run("ActivityHooks", () -> ActivityHooks.hook(lpp.classLoader));
        HookSafety.run("ViewHooks", () -> ViewHooks.hook(lpp.classLoader));
        HookSafety.run("AdSdkHooks", () -> AdSdkHooks.hook(lpp.classLoader));
        HookSafety.run("SplashFastForward", () -> SplashFastForward.hook(lpp.classLoader));
        HookSafety.run("WebViewHooks", () -> WebViewHooks.hook(lpp.classLoader));
    }

    private static String getAppVersion() {
        try {
            // android.app.ActivityThread 是隐藏 API，编译期不可见，用反射获取
            Object ctx = Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            if (ctx instanceof android.content.Context) {
                return ((android.content.Context) ctx).getPackageManager()
                        .getPackageInfo(TARGET_APP, 0).versionName;
            }
        } catch (Throwable t) {
            // 忽略，仅用于日志
        }
        return "unknown";
    }

    public static void log(String msg) {
        XposedBridge.log("[" + TAG + "] " + msg);
    }
}
