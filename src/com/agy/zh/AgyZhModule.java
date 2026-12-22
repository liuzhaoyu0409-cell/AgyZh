package com.agy.zh;

import android.app.Activity;
import android.app.Application;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.BoringLayout;
import android.text.Editable;
import android.text.Selection;
import android.text.Spannable;
import android.text.StaticLayout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import java.io.File;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * 现代 libxposed API 101/102 模块入口（无 legacy 废弃接口，使用官方 RemotePreferences 实时同步配置）。
 */
public final class AgyZhModule extends XposedModule {
    private static final String TARGET_PKG = "com.google.android.apps.antigravity";

    private final Translator translator = new Translator();
    private final AtomicBoolean hooked = new AtomicBoolean(false);
    private final AtomicBoolean appInited = new AtomicBoolean(false);
    private final AtomicBoolean refreshPending = new AtomicBoolean(false);
    private volatile WeakReference<Activity> currentActivityRef = new WeakReference<>(null);
    private volatile Handler mainHandler;
    private volatile SharedPreferences remotePrefs;
    private volatile File cachedExtDir;
    private final Map<TextView, String> pendingTextViews =
            Collections.synchronizedMap(new WeakHashMap<>());

    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener =
            (sp, key) -> applyRemotePrefs(sp, true);

    public AgyZhModule() {
        super();
    }

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        Log.attach(this);
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!TARGET_PKG.equals(param.getPackageName())) return;
        if (!hooked.compareAndSet(false, true)) return;

        Log.attach(this);
        Log.i("注入 v" + Prefs.VERSION_NAME + "（libxposed API " + getApiVersion()
                + " · " + getFrameworkName() + "）-> " + param.getPackageName());

        try {
            String moduleApk = getModuleApplicationInfo().sourceDir;
            int builtIn = translator.loadFromApk(moduleApk);
            Log.i("内置词典已加载：" + builtIn + " 条");
        } catch (Throwable t) {
            Log.e("加载内置词典失败", t);
        }

        initRemotePrefs();

        translator.autoTranslator.setListener((srcText, translatedText) -> {
            updateMatchingTextViews(srcText, translatedText);
            scheduleUiRefresh();
        });

        hookApplication();
        hookResources();
        hookTextView();
        hookLayouts();
    }

    private void initRemotePrefs() {
        try {
            SharedPreferences sp = getRemotePreferences(Prefs.PREFS_NAME);
            if (sp != null) {
                this.remotePrefs = sp;
                sp.registerOnSharedPreferenceChangeListener(prefListener);
                applyRemotePrefs(sp, false);
            }
        } catch (Throwable t) {
            Log.w("连接 RemotePreferences 失败（将使用默认配置）：" + t.getMessage());
        }
    }

    private void applyRemotePrefs(SharedPreferences sp, boolean isHotUpdate) {
        if (sp == null) return;
        try {
            if (!sp.getAll().isEmpty()) {
                Prefs.Config cfg = Prefs.fromSharedPreferences(sp);
                translator.applyUserConfig(cfg, cachedExtDir);
                Log.i((isHotUpdate ? "已实时热更新设置：" : "远程配置已加载：")
                        + "enabled=" + cfg.moduleEnabled
                        + " engine=" + cfg.engine
                        + " layoutHook=" + cfg.layoutHook
                        + " autoTranslate=" + cfg.autoTranslate
                        + " customDict=" + translator.getCustomCount());
            }
        } catch (Throwable t) {
            Log.w("读取远程配置异常：" + t.getMessage());
        }
    }

    private Handler getMainHandler() {
        Handler h = mainHandler;
        if (h == null) {
            Looper looper = Looper.getMainLooper();
            if (looper == null) return null;
            h = new Handler(looper);
            mainHandler = h;
        }
        return h;
    }

    private void updateMatchingTextViews(String srcText, String translatedText) {
        Handler h = getMainHandler();
        if (h == null) return;
        List<TextView> matched = new ArrayList<>();
        synchronized (pendingTextViews) {
            for (Map.Entry<TextView, String> e : pendingTextViews.entrySet()) {
                if (srcText.equals(e.getValue())) {
                    matched.add(e.getKey());
                }
            }
        }
        if (matched.isEmpty()) return;
        h.post(() -> {
            for (TextView tv : matched) {
                try {
                    CharSequence cur = tv.getText();
                    if (cur != null && srcText.equals(cur.toString().trim())) {
                        pendingTextViews.remove(tv);
                        tv.setText(translatedText);
                    }
                } catch (Throwable ignored) {}
            }
        });
    }

    private void scheduleUiRefresh() {
        Handler h = getMainHandler();
        if (h == null) return;
        if (!refreshPending.compareAndSet(false, true)) return;
        h.postDelayed(() -> {
            refreshPending.set(false);
            try {
                Activity act = currentActivityRef.get();
                if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                    View decor = act.getWindow() != null ? act.getWindow().getDecorView() : null;
                    if (decor != null) {
                        decor.requestLayout();
                        invalidateTree(decor);
                    }
                }
            } catch (Throwable ignored) {}
        }, 280);
    }

    private static void invalidateTree(View v) {
        v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                invalidateTree(vg.getChildAt(i));
            }
        }
    }

    private void hookApplication() {
        try {
            Method m = Application.class.getDeclaredMethod("onCreate");
            hook(m).intercept(chain -> {
                Object ret = chain.proceed();
                Object self = chain.getThisObject();
                if (self instanceof Application) {
                    onAppReady((Application) self);
                }
                return ret;
            });
            Log.i("hook 成功：Application");
        } catch (Throwable t) {
            Log.e("hook Application 失败", t);
        }
    }

    private void onAppReady(Application app) {
        if (!appInited.compareAndSet(false, true)) return;
        try {
            app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityCreated(Activity a, Bundle b) { currentActivityRef = new WeakReference<>(a); }
                @Override public void onActivityStarted(Activity a) { currentActivityRef = new WeakReference<>(a); }
                @Override public void onActivityResumed(Activity a) { currentActivityRef = new WeakReference<>(a); }
                @Override public void onActivityPaused(Activity a) {}
                @Override public void onActivityStopped(Activity a) {}
                @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
                @Override public void onActivityDestroyed(Activity a) {}
            });

            File extDir = app.getExternalFilesDir(null);
            cachedExtDir = extDir;
            if (extDir != null) {
                if (!extDir.exists()) extDir.mkdirs();
                File extDict = new File(extDir, "zh_CN.json");
                if (extDict.isFile()) {
                    int loaded = translator.loadFromFile(extDict);
                    Log.i("外部词典已加载：" + loaded + " 条（" + extDict.getAbsolutePath() + "）");
                }
                SharedPreferences sp = this.remotePrefs;
                if (sp != null && !sp.getAll().isEmpty()) {
                    translator.applyUserConfig(Prefs.fromSharedPreferences(sp), extDir);
                } else {
                    File dumpFlag = new File(extDir, "agy_zh_dump");
                    if (dumpFlag.exists()) {
                        File out = new File(extDir, "untranslated.txt");
                        translator.enableDump(out);
                        Log.i("已开启未翻译文本收集：" + out.getAbsolutePath());
                    }
                }
                translator.autoTranslator.initCacheFile(extDir);
                Log.i("外部目录：" + extDir.getAbsolutePath()
                        + "  layoutHook=" + translator.layoutHookEnabled
                        + "  autoTranslate=" + translator.autoTranslateEnabled);
            }
        } catch (Throwable t) {
            Log.e("初始化外部目录失败", t);
        }
    }

    private void hookResources() {
        int count = 0;
        try {
            for (Method m : Resources.class.getDeclaredMethods()) {
                int mod = m.getModifiers();
                if (Modifier.isAbstract(mod) || m.isSynthetic()) continue;
                String name = m.getName();
                if ("getString".equals(name) || "getText".equals(name) || "getQuantityText".equals(name)) {
                    hook(m).intercept(chain -> {
                        Object res = chain.proceed();
                        if (!translator.moduleEnabled) return res;
                        if (res instanceof CharSequence) {
                            CharSequence src = (CharSequence) res;
                            String zh = translator.translate(src, Translator.SRC_RES);
                            if (zh != null && !zh.equals(src.toString())) {
                                return zh;
                            }
                        }
                        return res;
                    });
                    count++;
                } else if ("getStringArray".equals(name) || "getTextArray".equals(name)) {
                    hook(m).intercept(chain -> {
                        Object res = chain.proceed();
                        if (!translator.moduleEnabled) return res;
                        if (res instanceof String[]) {
                            String[] arr = (String[]) res;
                            for (int i = 0; i < arr.length; i++) {
                                String zh = translator.translate(arr[i], Translator.SRC_RES);
                                if (zh != null && !zh.equals(arr[i])) arr[i] = zh;
                            }
                        } else if (res instanceof CharSequence[]) {
                            CharSequence[] arr = (CharSequence[]) res;
                            for (int i = 0; i < arr.length; i++) {
                                String zh = translator.translate(arr[i], Translator.SRC_RES);
                                if (zh != null && !zh.equals(arr[i].toString())) arr[i] = zh;
                            }
                        }
                        return res;
                    });
                    count++;
                }
            }
            Log.i("hook 成功：Resources（" + count + " 个重载）");
        } catch (Throwable t) {
            Log.e("hook Resources 失败", t);
        }
    }

    private void hookTextView() {
        int count = 0;
        try {
            for (Method m : TextView.class.getDeclaredMethods()) {
                int mod = m.getModifiers();
                if (Modifier.isAbstract(mod) || m.isSynthetic()) continue;
                if (!"setText".equals(m.getName())) continue;
                Class<?>[] ptypes = m.getParameterTypes();
                if (ptypes.length == 0 || !CharSequence.class.isAssignableFrom(ptypes[0])) continue;
                hook(m).intercept(chain -> {
                    if (translator.moduleEnabled && translator.viewHookEnabled) {
                        Object self = chain.getThisObject();
                        if (!(self instanceof EditText)) {
                            Object[] args = chain.getArgs().toArray();
                            if (args.length > 0 && args[0] instanceof CharSequence) {
                                CharSequence src = (CharSequence) args[0];
                                String zh = translator.translate(src, Translator.SRC_VIEW);
                                if (zh != null) {
                                    if (!zh.equals(src.toString())) {
                                        args[0] = zh;
                                        return chain.proceed(args);
                                    }
                                } else if (translator.autoTranslateEnabled && self instanceof TextView) {
                                    String trimmed = src.toString().trim();
                                    if (translator.autoTranslator.shouldConsider(trimmed)) {
                                        pendingTextViews.put((TextView) self, trimmed);
                                    }
                                }
                            }
                        }
                    }
                    return chain.proceed();
                });
                count++;
            }
            Log.i("hook 成功：TextView（" + count + " 个重载）");
        } catch (Throwable t) {
            Log.e("hook TextView 失败", t);
        }
    }

    /**
     * 精准识别可编辑输入框文本，防止开启 layoutHook 后用户输入英文时光标错位或被强行改写。
     */
    private static boolean isEditableInput(CharSequence src) {
        if (src instanceof Editable) return true;
        if (src instanceof Spannable) {
            if (Selection.getSelectionStart(src) >= 0 || Selection.getSelectionEnd(src) >= 0) {
                return true;
            }
        }
        return false;
    }

    private void hookLayouts() {
        int count = 0;
        try {
            // StaticLayout.Builder.obtain(CharSequence source, int start, int end, TextPaint paint, int width)
            for (Method m : StaticLayout.Builder.class.getDeclaredMethods()) {
                int mod = m.getModifiers();
                if (Modifier.isAbstract(mod) || m.isSynthetic()) continue;
                if (!"obtain".equals(m.getName())) continue;
                Class<?>[] ptypes = m.getParameterTypes();
                if (ptypes.length < 3 || !CharSequence.class.isAssignableFrom(ptypes[0])) continue;
                hook(m).intercept(chain -> {
                    if (translator.moduleEnabled && translator.layoutHookEnabled) {
                        Object[] args = chain.getArgs().toArray();
                        if (args.length >= 3 && args[0] instanceof CharSequence
                                && args[1] instanceof Integer && args[2] instanceof Integer) {
                            CharSequence src = (CharSequence) args[0];
                            if (!isEditableInput(src)) {
                                int start = (Integer) args[1];
                                int end = (Integer) args[2];
                                if (start == 0 && end == src.length() && end > 0) {
                                    String zh = translator.translate(src, Translator.SRC_LAYOUT);
                                    if (zh != null && !zh.equals(src.toString())) {
                                        args[0] = zh;
                                        args[2] = zh.length();
                                        return chain.proceed(args);
                                    }
                                }
                            }
                        }
                    }
                    return chain.proceed();
                });
                count++;
            }

            // BoringLayout.make
            for (Method m : BoringLayout.class.getDeclaredMethods()) {
                int mod = m.getModifiers();
                if (Modifier.isAbstract(mod) || m.isSynthetic()) continue;
                if (!"make".equals(m.getName())) continue;
                Class<?>[] ptypes = m.getParameterTypes();
                if (ptypes.length == 0 || !CharSequence.class.isAssignableFrom(ptypes[0])) continue;
                hook(m).intercept(chain -> {
                    if (translator.moduleEnabled && translator.layoutHookEnabled) {
                        Object[] args = chain.getArgs().toArray();
                        if (args.length > 0 && args[0] instanceof CharSequence) {
                            CharSequence src = (CharSequence) args[0];
                            if (src.length() > 0 && !isEditableInput(src)) {
                                String zh = translator.translate(src, Translator.SRC_LAYOUT);
                                if (zh != null && !zh.equals(src.toString())) {
                                    args[0] = zh;
                                    return chain.proceed(args);
                                }
                            }
                        }
                    }
                    return chain.proceed();
                });
                count++;
            }

            // BoringLayout constructors
            for (Constructor<?> ctor : BoringLayout.class.getDeclaredConstructors()) {
                if (ctor.isSynthetic()) continue;
                Class<?>[] ptypes = ctor.getParameterTypes();
                if (ptypes.length == 0 || !CharSequence.class.isAssignableFrom(ptypes[0])) continue;
                hook(ctor).intercept(chain -> {
                    if (translator.moduleEnabled && translator.layoutHookEnabled) {
                        Object[] args = chain.getArgs().toArray();
                        if (args.length > 0 && args[0] instanceof CharSequence) {
                            CharSequence src = (CharSequence) args[0];
                            if (src.length() > 0 && !isEditableInput(src)) {
                                String zh = translator.translate(src, Translator.SRC_LAYOUT);
                                if (zh != null && !zh.equals(src.toString())) {
                                    args[0] = zh;
                                    return chain.proceed(args);
                                }
                            }
                        }
                    }
                    return chain.proceed();
                });
                count++;
            }
            Log.i("hook 成功：Layout（" + count + " 个入口）");
        } catch (Throwable t) {
            Log.e("hook Layout 失败", t);
        }
    }
}
