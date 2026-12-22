package com.agy.zh;

import io.github.libxposed.api.XposedInterface;

/**
 * 统一日志输出：在目标进程内优先走 libxposed 框架日志（LSPosed 管理器日志可见），否则回落至 Android Logcat。
 */
public final class Log {
    private static final String TAG = "AgyZh";
    private static volatile XposedInterface xposed;

    public static void attach(XposedInterface xi) {
        xposed = xi;
    }

    public static void i(String msg) {
        XposedInterface xi = xposed;
        if (xi != null) {
            try {
                xi.log(android.util.Log.INFO, TAG, msg);
                return;
            } catch (Throwable ignored) {}
        }
        try {
            android.util.Log.i(TAG, msg);
        } catch (Throwable ignored) {}
    }

    public static void w(String msg) {
        XposedInterface xi = xposed;
        if (xi != null) {
            try {
                xi.log(android.util.Log.WARN, TAG, msg);
                return;
            } catch (Throwable ignored) {}
        }
        try {
            android.util.Log.w(TAG, msg);
        } catch (Throwable ignored) {}
    }

    public static void e(String msg, Throwable t) {
        XposedInterface xi = xposed;
        if (xi != null) {
            try {
                if (t != null) {
                    xi.log(android.util.Log.ERROR, TAG, msg, t);
                } else {
                    xi.log(android.util.Log.ERROR, TAG, msg);
                }
                return;
            } catch (Throwable ignored) {}
        }
        try {
            android.util.Log.e(TAG, msg, t);
        } catch (Throwable ignored) {}
    }
}
