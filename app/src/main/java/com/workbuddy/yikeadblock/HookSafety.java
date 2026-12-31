package com.workbuddy.yikeadblock;

/** hook 异常隔离工具：任何 hook 出错只写日志，绝不把异常抛回宿主进程。 */
public final class HookSafety {

    private HookSafety() {
    }

    public interface HookBody {
        void run() throws Throwable;
    }

    public static void run(String name, HookBody body) {
        try {
            body.run();
        } catch (Throwable t) {
            MainHook.log("[" + name + "] 安装失败(已隔离): " + t);
        }
    }
}
