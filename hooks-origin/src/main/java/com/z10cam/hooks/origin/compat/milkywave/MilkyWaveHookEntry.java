package com.z10cam.hooks.origin.compat.milkywave;

import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Exact 1:1 port of MilkyWave HookEntry (dev.milkywave.HookEntry).
 */
public final class MilkyWaveHookEntry {
    private static final String HOOK_TAG = "MilkyWave";
    private static final String KEYGUARD = "com.vivo.systemuiplugin.keyguard.legacy.keyguard.views.keyguardstyleos5.KeyguardOsView";
    private static final String PLUGIN_PKG = "com.vivo.systemuiplugin";
    private static final String SYSTEMUI = "com.android.systemui";
    private static final int WAIT_FOR_MAIN = 3;
    static volatile XposedInterface xposed;
    private static final String[] SHADE_WINDOWS = {
        "com.android.systemui.shade.NotificationShadeWindowView",
        "com.android.systemui.statusbar.phone.NotificationShadeWindowView"
    };
    private static final AtomicBoolean WATCHING = new AtomicBoolean();
    private static final Set<Class<?>> INSTALLED = Collections.newSetFromMap(new WeakHashMap<>());
    private static final WeakHashMap<View, WaveView> VIEWS = new WeakHashMap<>();
    private static final WeakHashMap<View, WaveView> FALLBACK = new WeakHashMap<>();

    public static void init(XposedInterface x, String pkg, ClassLoader cl) {
        if (x == null || pkg == null || cl == null) {
            return;
        }
        xposed = x;
        if (SYSTEMUI.equals(pkg) || PLUGIN_PKG.equals(pkg)) {
            try {
                install(Class.forName(KEYGUARD, false, cl), false);
            } catch (Throwable th) {
            }
            if (SYSTEMUI.equals(pkg)) {
                for (String name : SHADE_WINDOWS) {
                    try {
                        install(Class.forName(name, false, cl), true);
                    } catch (Throwable th2) {
                    }
                }
            }
        }
    }

    private static void install(Class<?> type, final boolean shade) {
        synchronized (INSTALLED) {
            if (INSTALLED.add(type)) {
                XposedInterface.Hooker onView = chain -> {
                    Object result = chain.proceed();
                    Object o = chain.getThisObject();
                    if (o instanceof View) {
                        schedule((View) o, shade);
                    }
                    return result;
                };
                try {
                    interceptConstructors(type, onView);
                } catch (Throwable th) {
                }
                String[] methods = {"onFinishInflate", "onAttachedToWindow", "onWindowVisibilityChanged"};
                for (String method : methods) {
                    try {
                        interceptMethods(type, method, onView);
                    } catch (Throwable th2) {
                    }
                }
            }
        }
    }

    private static void schedule(final View root, final boolean shade) {
        root.post(() -> {
            if (!shade) {
                attach(root, 0);
            } else {
                attachFallback(root);
            }
        });
    }

    private static void attach(final View root, final int attempt) {
        try {
            ConfigStore.ensure(root.getContext());
            ViewGroup host = keyguardHost(root, attempt >= WAIT_FOR_MAIN);
            if (host == null) {
                if (attempt < 8) {
                    root.postDelayed(() -> attach(root, attempt + 1), (attempt + 1) * 250L);
                    return;
                } else {
                    Log.w(HOOK_TAG, "no lock screen host in " + root.getClass().getName());
                    return;
                }
            }
            synchronized (VIEWS) {
                WaveView wave = VIEWS.get(root);
                if (wave == null || wave.getParent() != host) {
                    if (wave != null && (wave.getParent() instanceof ViewGroup)) {
                        ((ViewGroup) wave.getParent()).removeView(wave);
                    }
                    WaveView wave2 = new WaveView(root.getContext(), false);
                    host.addView(wave2, 0, new ViewGroup.LayoutParams(-1, -1));
                    VIEWS.put(root, wave2);
                    Log.i(HOOK_TAG, "visualizer added to " + host.getClass().getName());
                }
            }
        } catch (Throwable t) {
            Log.e(HOOK_TAG, "attach", t);
        }
    }

    private static void attachFallback(View root) {
        try {
            if (root instanceof ViewGroup) {
                ViewGroup host = (ViewGroup) root;
                ConfigStore.ensure(host.getContext());
                synchronized (VIEWS) {
                    WaveView wave = FALLBACK.get(host);
                    if (wave == null || wave.getParent() != host) {
                        if (wave != null && (wave.getParent() instanceof ViewGroup)) {
                            ((ViewGroup) wave.getParent()).removeView(wave);
                        }
                        WaveView wave2 = new WaveView(host.getContext(), false);
                        wave2.setFallback(true);
                        host.addView(wave2, fallbackIndex(host), new ViewGroup.LayoutParams(-1, -1));
                        FALLBACK.put(host, wave2);
                    }
                }
            }
        } catch (Throwable t) {
            Log.e(HOOK_TAG, "fallback attach", t);
        }
    }

    private static int fallbackIndex(ViewGroup host) {
        try {
            int id = host.getResources().getIdentifier("scrim_behind", "id", SYSTEMUI);
            View scrim = id != 0 ? host.findViewById(id) : null;
            if (scrim == null || scrim.getParent() != host) {
                return 0;
            }
            return host.indexOfChild(scrim) + 1;
        } catch (Throwable th) {
            return 0;
        }
    }

    private static ViewGroup keyguardHost(View root, boolean allowRoot) {
        ViewGroup main = null;
        boolean hasField = true;
        try {
            Object o = field(root, "mMainContents");
            if (o instanceof ViewGroup) {
                main = (ViewGroup) o;
            }
        } catch (NoSuchFieldException e) {
            hasField = false;
        } catch (Exception e2) {
        }
        if (main == null || !canHost(main)) {
            if ((!hasField || allowRoot || main != null) && (root instanceof ViewGroup) && canHost((ViewGroup) root)) {
                return (ViewGroup) root;
            }
            return null;
        }
        return main;
    }

    private static boolean canHost(ViewGroup g) {
        return !(g instanceof LinearLayout)
                && !(g instanceof AdapterView)
                && !(g instanceof ScrollView)
                && !(g instanceof HorizontalScrollView)
                && !g.getClass().getName().endsWith("RecyclerView");
    }

    private static Object field(Object instance, String name) throws Exception {
        for (Class<?> c = instance.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(instance);
            } catch (NoSuchFieldException e) {
            }
        }
        throw new NoSuchFieldException(name);
    }

    static XposedInterface.HookHandle intercept(Executable target, XposedInterface.Hooker hooker) {
        XposedInterface x = xposed;
        if (x == null) {
            throw new IllegalStateException("Xposed module is not loaded");
        }
        return x.hook(target).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(hooker);
    }

    static List<XposedInterface.HookHandle> interceptMethods(Class<?> type, String name, XposedInterface.Hooker hooker) {
        List<Executable> targets = new ArrayList<>();
        for (Method m : type.getDeclaredMethods()) {
            if (m.getName().equals(name) && !Modifier.isAbstract(m.getModifiers())) {
                targets.add(m);
            }
        }
        return interceptAll(targets, hooker);
    }

    static List<XposedInterface.HookHandle> interceptConstructors(Class<?> type, XposedInterface.Hooker hooker) {
        List<Executable> targets = new ArrayList<>();
        for (Constructor<?> c : type.getDeclaredConstructors()) {
            targets.add(c);
        }
        return interceptAll(targets, hooker);
    }

    private static List<XposedInterface.HookHandle> interceptAll(List<Executable> targets, XposedInterface.Hooker hooker) {
        List<XposedInterface.HookHandle> out = new ArrayList<>(targets.size());
        Throwable failure = null;
        for (Executable e : targets) {
            try {
                out.add(intercept(e, hooker));
            } catch (Throwable t) {
                failure = t;
                hookError("hook " + e, t);
            }
        }
        if (out.isEmpty() && failure != null) {
            if (failure instanceof Error) {
                throw ((Error) failure);
            }
            if (failure instanceof RuntimeException) {
                throw ((RuntimeException) failure);
            }
            throw new RuntimeException(failure);
        }
        return out;
    }

    private static void hookError(String what, Throwable t) {
        XposedInterface x = xposed;
        if (x != null) {
            x.log(6, HOOK_TAG, what, t);
        } else {
            Log.e(HOOK_TAG, what, t);
        }
    }
}
