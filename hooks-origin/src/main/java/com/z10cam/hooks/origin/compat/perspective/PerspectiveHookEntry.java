package com.z10cam.hooks.origin.compat.perspective;

import android.util.Log;
import android.view.View;
import android.widget.TextClock;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Exact 1:1 port of Perspective HookEntry (dev.perspective.HookEntry).
 */
public final class PerspectiveHookEntry {
    static final String PLUGIN = "com.vivo.systemuiplugin";
    static final String SYSTEMUI = "com.android.systemui";
    static final String TAG = "Perspective";
    private static final String VIVO_KEYGUARD = "com.vivo.systemuiplugin.keyguard.";
    static volatile XposedInterface xposed;
    private static final String[] AOSP_CLOCKS = {
        "com.android.keyguard.KeyguardClockSwitch",
        "com.android.systemui.shared.clocks.AnimatableClockView"
    };
    private static final String[] NOT_A_CLOCK = {
        "aod", "preview", "setting", "edit", "adapter", "picker", "recycler",
        "dialog", "timer", "stopwatch", "timeout", "worldclock", "calendar", "weather"
    };
    private static final String[] VIVO_CLOCK_VIEWS = {
        "com.vivo.systemuiplugin.keyguard.time.TimeView",
        "com.vivo.systemuiplugin.keyguard.time.container.TimeContainer",
        "com.vivo.systemuiplugin.keyguard.deformer.time.KeyguardDeformTimeWidgetView",
        "com.vivo.systemuiplugin.keyguard.time.style.s8.S8TimeViewConstraintLayout",
        "com.vivo.systemuiplugin.keyguard.time.style.s9.S9DateRelativelayout"
    };
    private static final String VIVO_TIME_COMPONENT = "com.vivo.systemuiplugin.keyguard.time.style.TimeComponent";
    private static final String VIVO_KEYGUARD_OS_VIEW = "com.vivo.systemuiplugin.keyguard.legacy.keyguard.views.keyguardstyleos5.KeyguardOsView";
    private static final AtomicBoolean TEXT_CLOCK = new AtomicBoolean();
    private static final AtomicBoolean RENDER_EFFECT = new AtomicBoolean();
    private static final Set<Class<?>> INSTALLED = Collections.newSetFromMap(new WeakHashMap<>());

    public static void init(XposedInterface x, String pkg, ClassLoader cl) {
        if (x == null || pkg == null || cl == null) {
            return;
        }
        xposed = x;
        if (SYSTEMUI.equals(pkg) || PLUGIN.equals(pkg)) {
            for (String name : AOSP_CLOCKS) {
                try {
                    install(Class.forName(name, false, cl));
                } catch (Throwable th) {
                }
            }
            for (String name : VIVO_CLOCK_VIEWS) {
                try {
                    install(Class.forName(name, false, cl));
                } catch (Throwable th) {
                }
            }
            try {
                hookTimeComponent(Class.forName(VIVO_TIME_COMPONENT, false, cl));
            } catch (Throwable th) {
            }
            try {
                hookKeyguardOsView(Class.forName(VIVO_KEYGUARD_OS_VIEW, false, cl));
            } catch (Throwable th) {
            }
            hookTextClock();
            hookRenderEffect();
            if (SYSTEMUI.equals(pkg)) {
                hookSleep(cl);
            }
        }
    }

    private static void hookTimeComponent(Class<?> type) {
        if (type == null) {
            return;
        }
        synchronized (INSTALLED) {
            if (!INSTALLED.add(type)) {
                return;
            }
        }
        XposedInterface.Hooker afterInit = chain -> {
            Object result = chain.proceed();
            Object comp = chain.getThisObject();
            if (comp != null && !isComponentPreview(comp)) {
                trackFieldView(comp, "timeView");
                trackFieldView(comp, "timeViewDof");
            }
            return result;
        };
        try {
            interceptMethods(type, "initView", afterInit);
        } catch (Throwable th) {
        }
        try {
            interceptMethods(type, "initDofView", afterInit);
        } catch (Throwable th) {
        }
        Log.i(TAG, "hooked TimeComponent: " + type.getName());
    }

    private static void hookKeyguardOsView(Class<?> type) {
        if (type == null) {
            return;
        }
        synchronized (INSTALLED) {
            if (!INSTALLED.add(type)) {
                return;
            }
        }
        XposedInterface.Hooker extract = chain -> {
            Object result = chain.proceed();
            Object osView = chain.getThisObject();
            if (osView instanceof View) {
                ((View) osView).post(() -> {
                    trackFieldView(osView, "mTimeContainer");
                    trackFieldView(osView, "mTimeContainerDeep");
                    Object comp = readField(osView, "currentComponent");
                    if (comp != null && !isComponentPreview(comp)) {
                        trackFieldView(comp, "timeView");
                        trackFieldView(comp, "timeViewDof");
                    }
                });
            }
            return result;
        };
        for (String m : new String[]{"onFinishInflate", "onAttachedToWindow", "onWindowVisibilityChanged"}) {
            try {
                interceptMethods(type, m, extract);
            } catch (Throwable th) {
            }
        }
        Log.i(TAG, "hooked KeyguardOsView: " + type.getName());
    }

    private static boolean isComponentPreview(Object comp) {
        return readBoolField(comp, "isPreview")
                || readBoolField(comp, "isAodPreview")
                || readBoolField(comp, "isSettingsPreview")
                || readBoolField(comp, "isUpperPreview");
    }

    private static boolean readBoolField(Object obj, String name) {
        Object val = readField(obj, name);
        return (val instanceof Boolean) && ((Boolean) val);
    }

    private static void trackFieldView(Object obj, String fieldName) {
        Object val = readField(obj, fieldName);
        if (val instanceof View) {
            Tilt.track((View) val, false);
        }
    }

    private static Object readField(Object obj, String name) {
        if (obj == null) {
            return null;
        }
        for (Class<?> c = obj.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (NoSuchFieldException ignored) {
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    static boolean isVivoClock(Class<?> type) {
        String name = type.getName();
        if (name.startsWith(VIVO_KEYGUARD)) {
            String n = name.toLowerCase(Locale.ROOT);
            if (n.contains("clock") || n.contains("time")) {
                for (String bad : NOT_A_CLOCK) {
                    if (n.contains(bad)) {
                        return false;
                    }
                }
                return View.class.isAssignableFrom(type);
            }
            return false;
        }
        return false;
    }

    private static void install(Class<?> type) {
        if (type == null || !View.class.isAssignableFrom(type)) {
            return;
        }
        synchronized (INSTALLED) {
            if (INSTALLED.add(type)) {
                try {
                    interceptConstructors(type, chain -> {
                        Object result = chain.proceed();
                        Object v = chain.getThisObject();
                        if (v instanceof View) {
                            Tilt.track((View) v, false);
                        }
                        return result;
                    });
                    Log.i(TAG, "clock class " + type.getName());
                } catch (Throwable t) {
                    hookError("hook " + type.getName(), t);
                }
            }
        }
    }

    private static void hookTextClock() {
        if (TEXT_CLOCK.compareAndSet(false, true)) {
            try {
                interceptConstructors(TextClock.class, chain -> {
                    Object result = chain.proceed();
                    Object v = chain.getThisObject();
                    if (v instanceof View) {
                        Tilt.track((View) v, true);
                    }
                    return result;
                });
            } catch (Throwable t) {
                hookError("TextClock", t);
            }
        }
    }

    private static void hookRenderEffect() {
        if (RENDER_EFFECT.compareAndSet(false, true)) {
            try {
                interceptMethods(View.class, "setRenderEffect", chain -> {
                    try {
                        Object v = chain.getThisObject();
                        if (v instanceof View) {
                            Tilt.renderEffectSet((View) v, chain.getArg(0));
                        }
                    } catch (Throwable t) {
                        Log.e(TAG, "render effect", t);
                    }
                    return chain.proceed();
                });
            } catch (Throwable t) {
                hookError("setRenderEffect (the blur may then cover an effect of System UI)", t);
            }
        }
    }

    private static void hookSleep(ClassLoader cl) {
        String[][] sleepPoints = {
            {"com.android.systemui.keyguard.WakefulnessLifecycle", "dispatchStartedGoingToSleep"},
            {"com.android.systemui.keyguard.KeyguardViewMediator", "onStartedGoingToSleep"}
        };
        for (String[] p : sleepPoints) {
            try {
                interceptMethods(Class.forName(p[0], false, cl), p[1], chain -> {
                    Object result = chain.proceed();
                    Tilt.goingToSleep();
                    return result;
                });
            } catch (Throwable th) {
            }
        }
        String[][] wakePoints = {
            {"com.android.systemui.keyguard.WakefulnessLifecycle", "dispatchStartedWakingUp"},
            {"com.android.systemui.keyguard.WakefulnessLifecycle", "dispatchFinishedWakingUp"}
        };
        for (String[] p : wakePoints) {
            try {
                interceptMethods(Class.forName(p[0], false, cl), p[1], chain -> {
                    Object result = chain.proceed();
                    Tilt.wakingUp();
                    return result;
                });
            } catch (Throwable th) {
            }
        }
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

    static void hookError(String what, Throwable t) {
        XposedInterface x = xposed;
        if (x != null) {
            x.log(6, TAG, what, t);
        } else {
            Log.e(TAG, what, t);
        }
    }
}
