package com.workbuddy.yikeadblock;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * 各广告 SDK 的通用"加载拦截器"。
 *
 * 策略：对一批已知的广告加载入口方法做 replaceHookedMethod ——
 * 1. 不再真正向广告平台发起加载；
 * 2. 反射找到调用方传入的监听器（listener），尽力回调一次 "onAdFailed/onError" 类方法，
 *    让宿主认为"加载失败"，从而走正常失败分支，不卡 loading、不闪退。
 *
 * 所有 hook 均通过 findClassOrNull 容错：宿主当前版本没用到某个 SDK 时自动跳过。
 * 扩展方式：往 Config.AD_LOADER_CLASSES / AD_LOADER_METHODS 里补类名与方法名即可。
 */
public final class AdSdkHooks {

    public static void hook(ClassLoader cl) {
        // 1) 拦截已知 SDK 的广告加载入口
        for (String className : Config.AD_LOADER_CLASSES) {
            Class<?> clazz = XposedHelpers.findClassIfExists(className, cl);
            if (clazz == null) {
                continue; // 该 SDK 未被宿主集成，静默跳过
            }
            for (Method m : clazz.getDeclaredMethods()) {
                if (!Config.AD_LOADER_METHODS.contains(m.getName())) {
                    continue;
                }
                if (Modifier.isAbstract(m.getModifiers())) {
                    continue;
                }
                try {
                    XposedBridge.hookMethod(m, new XC_MethodReplacementSafe(m));
                    MainHook.log("已拦截广告加载: " + className + "." + m.getName());
                } catch (Throwable t) {
                    MainHook.log("拦截失败(忽略): " + className + "." + m.getName() + " -> " + t);
                }
            }
        }

        // 2) 百度/优量汇横幅 AdView：构造出来直接隐藏
        for (String className : Config.AD_VIEW_CLASSES) {
            Class<?> clazz = XposedHelpers.findClassIfExists(className, cl);
            if (clazz == null || !android.view.View.class.isAssignableFrom(clazz)) {
                continue;
            }
            try {
                XposedBridge.hookAllConstructors(clazz, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Object self = param.thisObject;
                        if (self instanceof android.view.View) {
                            ((android.view.View) self).setVisibility(android.view.View.GONE);
                            MainHook.log("已隐藏横幅广告 View: " + className);
                        }
                    }
                });
            } catch (Throwable t) {
                MainHook.log("横幅 View 隐藏失败(忽略): " + className + " -> " + t);
            }
        }

        // 3) 构造函数即发起加载的类（百度新版 SDK 风格）：
        //    构造完成后立即回调 listener 的失败分支，让宿主走正常失败逻辑
        if (Config.BLOCK_AD_CONSTRUCTORS) {
            for (String className : Config.AD_CONSTRUCTOR_CLASSES) {
                Class<?> clazz = XposedHelpers.findClassIfExists(className, cl);
                if (clazz == null) {
                    continue;
                }
                try {
                    XposedBridge.hookAllConstructors(clazz, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            invokeFailureOnListeners(param.args);
                            MainHook.log("已拦截广告构造加载: " + className);
                        }
                    });
                    MainHook.log("已 hook 广告构造: " + className);
                } catch (Throwable t) {
                    MainHook.log("广告构造 hook 失败(忽略): " + className + " -> " + t);
                }
            }
        }
    }

    /** 替换原方法：直接"失败"返回，并尽力回调监听器。 */
    private static final class XC_MethodReplacementSafe extends de.robv.android.xposed.XC_MethodReplacement {

        private final Method target;

        XC_MethodReplacementSafe(Method target) {
            this.target = target;
        }

        @Override
        protected Object replaceHookedMethod(MethodHookParam param) {
            // 1) 对参数里的监听器尽力回调一次失败
            invokeFailureOnListeners(param.args);

            // 2) 按原返回类型给出默认值，避免自动拆箱 NPE
            Class<?> r = target.getReturnType();
            if (r == boolean.class) return Boolean.FALSE;
            if (r == int.class) return 0;
            if (r == long.class) return 0L;
            if (r == float.class) return 0f;
            if (r == double.class) return 0d;
            if (r == short.class) return (short) 0;
            if (r == byte.class) return (byte) 0;
            if (r == char.class) return (char) 0;
            return null;
        }
    }

    /** 扫描方法参数，找到所有像"广告监听器"的对象并回调其失败方法。 */
    static void invokeFailureOnListeners(Object[] args) {
        if (args == null) {
            return;
        }
        for (Object arg : args) {
            if (arg == null) continue;
            if (arg instanceof String || arg instanceof Number || arg instanceof Boolean
                    || arg instanceof Character || arg instanceof android.view.View
                    || arg instanceof android.app.Activity || arg instanceof android.view.ViewGroup) {
                continue;
            }
            tryCallbackFailure(arg, 0);
        }
    }

    static void tryCallbackFailure(Object listener, int depth) {
        if (depth > 3) {
            return;
        }
        List<Method> candidates = new ArrayList<>();
        Class<?> c = listener.getClass();
        while (c != null && c != Object.class) {
            for (Method m : c.getDeclaredMethods()) {
                String name = m.getName();
                if (name.matches(Config.FAILBACK_METHOD_REGEX) && m.getParameterCount() <= 3) {
                    candidates.add(m);
                }
            }
            c = c.getSuperclass();
        }
        for (Method m : candidates) {
            try {
                Class<?>[] pts = m.getParameterTypes();
                Object[] callArgs = new Object[pts.length];
                for (int i = 0; i < pts.length; i++) {
                    callArgs[i] = defaultValueFor(pts[i]);
                }
                m.setAccessible(true);
                m.invoke(listener, callArgs);
                MainHook.log("已回调广告失败: " + listener.getClass().getName() + "." + m.getName());
                return; // 回调一次即可
            } catch (Throwable t) {
                // 换下一个候选
            }
        }
        // 没有匹配方法时，尝试内部字段中的嵌套 listener
        if (candidates.isEmpty()) {
            try {
                Field[] fields = listener.getClass().getDeclaredFields();
                for (Field f : fields) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    f.setAccessible(true);
                    Object v = f.get(listener);
                    if (v != null && v != listener && !isSimpleType(v)) {
                        tryCallbackFailure(v, depth + 1);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean isSimpleType(Object v) {
        return v instanceof String || v instanceof Number || v instanceof Boolean
                || v instanceof Character || v instanceof android.view.View;
    }

    private static Object defaultValueFor(Class<?> t) {
        if (!t.isPrimitive()) return null;
        if (t == boolean.class) return false;
        if (t == char.class) return (char) 0;
        if (t == long.class) return 0L;
        if (t == float.class) return 0f;
        if (t == double.class) return 0d;
        return 0;
    }
}
