package com.workbuddy.yikeadblock;

import android.webkit.WebView;

import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * WebView 层：拦截加载广告/统计域名的请求。
 * 使用 beforeHookedMethod + param.result 截断原调用，
 * 不重放原方法，避免 hook 自身的无限递归。
 */
public final class WebViewHooks {

    public static void hook(ClassLoader cl) {
        if (!Config.BLOCK_AD_WEBVIEW) {
            return;
        }

        XC_MethodHook block = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object[] args = param.args;
                if (args == null || args.length == 0 || !(args[0] instanceof String)) {
                    return;
                }
                String url = ((String) args[0]).toLowerCase(Locale.US);
                if (shouldBlock(url)) {
                    MainHook.log("屏蔽 WebView 请求: " + url);
                    // 置空返回值即可阻止原方法执行（这些方法返回 void）
                    param.setResult(null);
                }
            }
        };

        try {
            XposedBridge.hookAllMethods(WebView.class, "loadUrl", block);
            XposedBridge.hookAllMethods(WebView.class, "postUrl", block);
        } catch (Throwable t) {
            MainHook.log("WebView hook 失败: " + t);
        }
    }

    static boolean shouldBlock(String urlLower) {
        for (String kw : Config.BLOCKED_URL_KEYWORDS) {
            if (urlLower.contains(kw)) {
                return true;
            }
        }
        return false;
    }
}
