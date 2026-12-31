package com.workbuddy.yikeadblock;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * View 层广告清理：
 * 1. Activity onResume 后扫描整棵 View 树，隐藏资源 id 命中广告规则的 View；
 * 2. 为应对异步加载的广告（信息流、横幅），onResume 后延迟 600ms / 1800ms 再扫两遍；
 * 3. hook ViewGroup.addView，动态加入的 View 实时检查；
 * 4. 开屏页自动点击"跳过"按钮。
 */
public final class ViewHooks {

    private static final int MAX_DEPTH = 30;
    private static final int MAX_NODES_PER_SCAN = 800;

    /** 已点击过"跳过"的 Activity 集合（按实例记录，防重复点击） */
    private static final WeakHashMap<Activity, Boolean> skipClicked = new WeakHashMap<>();

    public static void hook(ClassLoader cl) {
        if (!Config.HIDE_AD_VIEWS && !Config.AUTO_CLICK_SKIP) {
            return;
        }

        Class<?>[][] overloads = {
                {View.class},
                {View.class, int.class},
                {View.class, ViewGroup.LayoutParams.class},
                {View.class, int.class, ViewGroup.LayoutParams.class},
        };
        for (final Class<?>[] paramTypes : overloads) {
            try {
                // findAndHookMethod 的可变参数 = 参数类型列表 + 最后一个回调，手动拼接
                Object[] args = new Object[paramTypes.length + 1];
                System.arraycopy(paramTypes, 0, args, 0, paramTypes.length);
                args[paramTypes.length] = new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        Object child = param.args[0];
                        if (!(child instanceof View)) {
                            return;
                        }
                        View v = (View) child;
                        // 核心闸门 1：按类名前缀阻断广告 SDK / App 广告模块的 View 进入视图树。
                        // SDK 动态 new 的广告 View 没有资源 id，只有这里能拦；
                        // 在 before 阶段 setResult(null) 跳过 addView，广告永远渲染不出来。
                        if (Config.BLOCK_AD_VIEWS_BY_CLASS) {
                            String cls = v.getClass().getName();
                            if (ActivityHooks.matchesAdViewClass(cls)) {
                                MainHook.log("阻断广告 View: " + cls);
                                param.setResult(null);
                                return;
                            }
                        }
                        // 核心闸门 2：资源 id 词边界兜底（App 布局里 id 命中规则的容器）
                        int[] counter = {0};
                        scan(v, ActivityHooks.currentActivityName, 0, counter);
                    }
                };
                XposedHelpers.findAndHookMethod(ViewGroup.class, "addView", args);
            } catch (Throwable t) {
                MainHook.log("addView overload hook 失败(忽略): " + paramTypes[0].getName() + " -> " + t);
            }
        }

        // SDK 内部组装广告布局可能走 addViewInLayout，一并纳入闸门
        if (Config.BLOCK_AD_VIEWS_BY_CLASS) {
            for (String name : new String[]{"addViewInLayout"}) {
                try {
                    XposedBridge.hookAllMethods(ViewGroup.class, name, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            Object child = param.args.length > 0 ? param.args[0] : null;
                            if (child instanceof View && ActivityHooks.matchesAdViewClass(
                                    ((View) child).getClass().getName())) {
                                MainHook.log("阻断广告 View(inLayout): "
                                        + ((View) child).getClass().getName());
                                param.setResult(null);
                            }
                        }
                    });
                } catch (Throwable t) {
                    MainHook.log(name + " hook 失败(忽略): " + t);
                }
            }
        }

        // 覆盖式广告（如 Octopus 开屏）通过 WindowManager.addView 加全屏窗口，绕过 View 树。
        // WindowManagerGlobal.addView 是所有窗口的必经之路，在此拦截。
        if (Config.BLOCK_AD_VIEWS_BY_CLASS) {
            try {
                Class<?> wmGlobal = XposedHelpers.findClassIfExists(
                        "android.view.WindowManagerGlobal", cl);
                if (wmGlobal != null) {
                    XposedBridge.hookAllMethods(wmGlobal, "addView", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            Object child = param.args.length > 0 ? param.args[0] : null;
                            if (child instanceof View && ActivityHooks.matchesAdViewClass(
                                    ((View) child).getClass().getName())) {
                                MainHook.log("阻断广告 Window: "
                                        + ((View) child).getClass().getName());
                                param.setResult(null);
                            }
                        }
                    });
                    MainHook.log("WindowManagerGlobal.addView 闸门已安装");
                }
            } catch (Throwable t) {
                MainHook.log("WindowManagerGlobal hook 失败(忽略): " + t);
            }
        }
    }

    /** Activity 进入前台：扫描 decor 树，并补两遍延迟扫描应对异步加载的广告 */
    static void onActivityResumed(Activity act) {
        if (act == null || act.getWindow() == null) {
            return;
        }
        final WeakReference<Activity> ref = new WeakReference<>(act);
        int[] counter = {0};
        scan(act.getWindow().getDecorView(), act.getClass().getName(), 0, counter);

        Handler h = new Handler(Looper.getMainLooper());
        h.postDelayed(() -> {
            Activity a = ref.get();
            if (a != null && a.getWindow() != null && !a.isFinishing()) {
                scan(a.getWindow().getDecorView(), a.getClass().getName(), 0, new int[]{0});
            }
        }, 600);
        h.postDelayed(() -> {
            Activity a = ref.get();
            if (a != null && a.getWindow() != null && !a.isFinishing()) {
                scan(a.getWindow().getDecorView(), a.getClass().getName(), 0, new int[]{0});
            }
        }, 1800);
    }

    /** 递归扫描 View 树：命中广告规则的隐藏；开屏页命中"跳过"的点击。 */
    static void scan(View root, String activityName, int depth, int[] counter) {
        if (root == null || depth > MAX_DEPTH || counter[0] > MAX_NODES_PER_SCAN) {
            return;
        }
        counter[0]++;

        // 1) 隐藏广告 View
        if (Config.HIDE_AD_VIEWS && root.getId() != View.NO_ID
                && root.getVisibility() == View.VISIBLE) {
            try {
                String entry = root.getResources().getResourceEntryName(root.getId());
                if (entry != null && entry.matches(Config.HIDE_VIEW_NAME_REGEX)) {
                    root.setVisibility(View.GONE);
                    MainHook.log("隐藏广告 View: " + entry + " (in " + activityName + ")");
                    return; // 已整体隐藏，不再下钻
                }
            } catch (Throwable ignored) {
                // id 不在本包资源里，忽略
            }
        }

        // 2) 开屏页自动点击"跳过"
        Activity current = ActivityHooks.currentActivity;
        if (Config.AUTO_CLICK_SKIP && activityName != null
                && activityName.matches(Config.SPLASH_ACTIVITY_REGEX)
                && root instanceof TextView) {
            try {
                TextView tv = (TextView) root;
                CharSequence text = tv.getText();
                if (text != null && text.toString().contains("跳过")
                        && tv.isClickable() && tv.getVisibility() == View.VISIBLE
                        && !Boolean.TRUE.equals(skipClicked.get(current))) {
                    if (current != null) {
                        skipClicked.put(current, Boolean.TRUE);
                        MainHook.log("自动点击跳过按钮: " + text + " (in " + activityName + ")");
                        tv.performClick();
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        // 3) 下钻
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                scan(group.getChildAt(i), activityName, depth + 1, counter);
            }
        }
    }
}
