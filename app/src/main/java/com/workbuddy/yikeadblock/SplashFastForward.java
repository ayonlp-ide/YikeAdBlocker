package com.workbuddy.yikeadblock;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * 开屏快速放行：
 *
 * 之前的方案在"渲染层"拦截（View/Window），广告 View 是没了，但 SDK 自己
 * 认为广告已正常展示，内部 5 秒倒计时照跑，宿主要等 onAdDismiss 才放行。
 *
 * 本类把拦截提前到"加载层 + 计时层"：
 * 1. 对开屏广告入口类（如 Octopus SplashAd）的实例方法整体短路：
 *    不发起网络加载，并尽力对参数/字段中的 listener 回调失败分支，
 *    宿主立即走"加载失败→直接进主界面"。
 * 2. 广告 SDK 包下创建的 CountDownTimer 一律把时长缩短到几百毫秒，
 *    即使某条路径漏拦，倒计时也几乎瞬间结束。
 */
public final class SplashFastForward {

    private SplashFastForward() {
    }

    public static void hook(ClassLoader cl) {
        // 1) 开屏广告入口类整体短路
        if (Config.SPLASH_FAST_FAIL) {
            for (String className : Config.SPLASH_FAST_FAIL_CLASSES) {
                Class<?> clazz = XposedHelpers.findClassIfExists(className, cl);
                if (clazz == null) {
                    continue;
                }
                for (Method m : clazz.getDeclaredMethods()) {
                    // 跳过合成方法和静态工厂（返回本类实例的静态方法短路会返回 null 引发 NPE）
                    if (m.isSynthetic() || m.isBridge()) {
                        continue;
                    }
                    if (Modifier.isStatic(m.getModifiers())
                            && !m.getReturnType().isPrimitive()
                            && m.getReturnType() != void.class) {
                        continue;
                    }
                    try {
                        XposedBridge.hookMethod(m, new FastFailReplacement(m));
                    } catch (Throwable t) {
                        MainHook.log("开屏短路失败(忽略): " + className + "." + m.getName() + " -> " + t);
                    }
                }
                MainHook.log("开屏快速失败已启用: " + className);
            }
        }

        // 2) 广告 SDK 内部的 CountDownTimer 缩短（兜底，防任何残留等待）
        if (Config.SHORTEN_AD_COUNTDOWN) {
            try {
                XposedBridge.hookAllConstructors(android.os.CountDownTimer.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Object self = param.thisObject;
                        if (self == null) {
                            return;
                        }
                        String clsName = self.getClass().getName();
                        if (!isAdOwnedClass(clsName)) {
                            return;
                        }
                        long original = (param.args != null && param.args.length > 0
                                && param.args[0] instanceof Long)
                                ? (Long) param.args[0] : -1;
                        int changed = shortenLongFields(self, original, Config.COUNTDOWN_SHORT_MS);
                        if (changed > 0) {
                            MainHook.log("已缩短广告倒计时: " + clsName
                                    + " (" + original + "ms -> " + Config.COUNTDOWN_SHORT_MS + "ms)");
                        }
                    }
                });
                MainHook.log("CountDownTimer 缩短闸门已安装");
            } catch (Throwable t) {
                MainHook.log("CountDownTimer hook 失败(忽略): " + t);
            }
        }
    }

    /** 类名是否属于广告 SDK 或应用自有广告包。 */
    static boolean isAdOwnedClass(String name) {
        if (name == null) {
            return false;
        }
        for (String p : Config.AD_SDK_PACKAGES) {
            if (name.startsWith(p)) {
                return true;
            }
        }
        for (String p : Config.APP_AD_VIEW_PREFIXES) {
            if (name.startsWith(p)) {
                return true;
            }
        }
        return false;
    }

    /** 把对象中值等于 expected 的 long 字段改成 target；返回改动字段数。 */
    private static int shortenLongFields(Object obj, long expected, long target) {
        int count = 0;
        for (Class<?> c = obj.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getType() != long.class || Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    if (expected >= 0 && f.getLong(obj) == expected) {
                        f.setLong(obj, target);
                        count++;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return count;
    }

    private static final ThreadLocal<Boolean> IN_CALLBACK = new ThreadLocal<>();

    /** 短路替换：不执行原方法，尽力通知失败。 */
    private static final class FastFailReplacement extends XC_MethodReplacement {

        private final Method target;

        FastFailReplacement(Method target) {
            this.target = target;
        }

        @Override
        protected Object replaceHookedMethod(MethodHookParam param) {
            // 按返回类型给默认值
            Class<?> r = target.getReturnType();
            Object def = null;
            if (r == boolean.class) def = Boolean.FALSE;
            else if (r == int.class) def = 0;
            else if (r == long.class) def = 0L;
            else if (r == float.class) def = 0f;
            else if (r == double.class) def = 0d;
            else if (r == short.class) def = (short) 0;
            else if (r == byte.class) def = (byte) 0;
            else if (r == char.class) def = (char) 0;

            // 重入保护：失败回调内部再触发的广告方法调用直接放默认值，避免回调风暴
            if (Boolean.TRUE.equals(IN_CALLBACK.get())) {
                return def;
            }

            IN_CALLBACK.set(Boolean.TRUE);
            try {
                // 1) 参数里的 listener
                AdSdkHooks.invokeFailureOnListeners(param.args);
                // 2) 对象字段里存的 listener（listener 常在构造时注册而非随调用传入）
                if (param.thisObject != null) {
                    scanFieldsForListeners(param.thisObject, 0);
                }
            } finally {
                IN_CALLBACK.set(Boolean.FALSE);
            }
            return def;
        }
    }

    /** 递归扫描对象字段，找到 listener 并回调失败。 */
    private static void scanFieldsForListeners(Object holder, int depth) {
        if (holder == null || depth > 2) {
            return;
        }
        for (Class<?> c = holder.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                Object v;
                try {
                    f.setAccessible(true);
                    v = f.get(holder);
                } catch (Throwable ignored) {
                    continue;
                }
                if (v == null || v == holder || isSimple(v)) {
                    continue;
                }
                AdSdkHooks.tryCallbackFailure(v, depth + 1);
                scanFieldsForListeners(v, depth + 1);
            }
        }
    }

    private static boolean isSimple(Object v) {
        return v instanceof String || v instanceof Number || v instanceof Boolean
                || v instanceof Character || v instanceof android.view.View
                || v instanceof android.app.Activity || v instanceof android.view.ViewGroup
                || v instanceof android.content.Context;
    }
}
