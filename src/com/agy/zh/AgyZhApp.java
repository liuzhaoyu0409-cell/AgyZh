package com.agy.zh;

import android.app.Application;

import java.util.concurrent.CopyOnWriteArrayList;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/**
 * 模块 Application：全局持有 libxposed XposedService 绑定实例，兼容 Direct Boot 与 Activity 多次重建。
 */
public final class AgyZhApp extends Application {
    public interface ServiceCallback {
        void onServiceStateChanged(XposedService service);
    }

    private static volatile XposedService activeService;
    private static final CopyOnWriteArrayList<ServiceCallback> callbacks = new CopyOnWriteArrayList<>();

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
                @Override
                public void onServiceBind(XposedService service) {
                    activeService = service;
                    notifyCallbacks(service);
                }

                @Override
                public void onServiceDied(XposedService service) {
                    if (activeService == service) {
                        activeService = null;
                    }
                    notifyCallbacks(null);
                }
            });
        } catch (Throwable ignored) {}
    }

    public static XposedService getService() {
        return activeService;
    }

    public static void addServiceCallback(ServiceCallback cb) {
        if (cb != null) callbacks.addIfAbsent(cb);
    }

    public static void removeServiceCallback(ServiceCallback cb) {
        if (cb != null) callbacks.remove(cb);
    }

    private static void notifyCallbacks(XposedService service) {
        for (ServiceCallback cb : callbacks) {
            try {
                cb.onServiceStateChanged(service);
            } catch (Throwable ignored) {}
        }
    }
}
