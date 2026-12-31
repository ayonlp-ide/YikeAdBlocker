package com.workbuddy.yikeadblock;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 广告 Activity 拦截 + 当前 Activity 记录。
 *
 * 选择 hook Instrumentation.callActivityOnCreate / callActivityOnResume，
 * 而不是 hook Activity.onCreate：前者对每个 Activity 子类都必然经过，
 * 不依赖子类是否重写方法、是否调用 super。
 */
public final class ActivityHooks {

    /** 最近一次进入前台的 Activity（弱引用，避免泄漏） */
    static volatile Activity currentActivity = null;
    static volatile String currentActivityName = "";

    public static void hook(ClassLoader cl) {
        if (!Config.BLOCK_AD_ACTIVITIES && !Config.HIDE_AD_VIEWS) {
            return;
        }

        XC_MethodHook onCreateHook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Activity act = (Activity) param.args[0];
                String cls = act.getClass().getName();
                if (Config.BLOCK_AD_ACTIVITIES && matchesAdActivity(cls)) {
                    MainHook.log("拦截广告 Activity: " + cls);
                    try {
                        act.finish();
                    } catch (Throwable t) {
                        MainHook.log("finish 广告 Activity 失败: " + t);
                    }
                    return;
                }
                currentActivity = act;
                currentActivityName = cls;
            }
        };

        try {
            XposedBridge.hookAllMethods(Instrumentation.class,
                    "callActivityOnCreate", onCreateHook);
        } catch (Throwable t) {
            MainHook.log("callActivityOnCreate hook 失败: " + t);
        }

        if (Config.HIDE_AD_VIEWS || Config.AUTO_CLICK_SKIP) {
            try {
                XposedBridge.hookAllMethods(Instrumentation.class,
                        "callActivityOnResume", new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                Activity act = (Activity) param.args[0];
                                currentActivity = act;
                                currentActivityName = act.getClass().getName();
                                ViewHooks.onActivityResumed(act);
                            }
                        });
            } catch (Throwable t) {
                MainHook.log("callActivityOnResume hook 失败: " + t);
            }
        }
    }

    static boolean matchesAdActivity(String className) {
        for (String prefix : Config.AD_SDK_PACKAGES) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        // 应用自有广告 Activity（精确名单，可单独关闭）
        if (Config.BLOCK_APP_AD_ACTIVITIES && Config.APP_AD_ACTIVITIES.contains(className)) {
            return true;
        }
        return false;
    }

    /** 判断 View 类名是否属于广告 SDK / App 广告模块（用于 addView 阻断） */
    static boolean matchesAdViewClass(String className) {
        for (String prefix : Config.AD_SDK_PACKAGES) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        if (Config.BLOCK_APP_AD_VIEWS_BY_CLASS) {
            for (String prefix : Config.APP_AD_VIEW_PREFIXES) {
                if (className.startsWith(prefix)) {
                    return true;
                }
            }
        }
        return false;
    }
}
