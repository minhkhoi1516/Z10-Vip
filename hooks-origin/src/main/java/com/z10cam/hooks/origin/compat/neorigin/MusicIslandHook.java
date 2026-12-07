package com.z10cam.hooks.origin.compat.neorigin;

import com.z10cam.hooks.origin.xcompat.AndroidAppHelper;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;
import com.z10cam.hooks.origin.xcompat.XC_LoadPackage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
/* loaded from: classes2.dex */
public class MusicIslandHook {
    private static final String TAG = "NeOrigin-Island";
    private static final String TARGET_PKG = "com.vivo.musicwidgetmix";
    static final String ACTION_MUSIC_STATE = "com.nefanizzz.neorigin.ACTION_MUSIC_STATE";
    private static volatile String sLastBroadcastMusicPkg = null;
    private static volatile boolean sLastBroadcastMusicActive = false;
    private static final Set<String> sAllowedPackages = Collections.newSetFromMap(new ConcurrentHashMap());
    // Packages discovered at runtime (B/v hooks). Never dropped by the 2s config reload, otherwise the
    // island loses the third-party app, gets cancelled with reason 210 and flickers/disappears.
    private static final Set<String> sRuntimePackages = Collections.newSetFromMap(new ConcurrentHashMap());
    private static final Set<String> sCustomPackages = Collections.newSetFromMap(new ConcurrentHashMap());
    private static final Set<String> sBlacklistedPackages = Collections.newSetFromMap(new ConcurrentHashMap());
    private static volatile boolean sIslandEnabled = true;
    private static volatile boolean sAllowAll = true;
    private static volatile boolean sAllowLockscreen = true;
    private static volatile long sLastConfigCheck = 0;
    private static volatile Bundle sLastAppliedBundle = null;
    private static final Set<String> sInjectedPkgs = Collections.newSetFromMap(new ConcurrentHashMap());
    private static volatile ClassLoader sClassLoader = null;
    private static volatile Class<?> sMainAppClass = null;

    static {
        sAllowedPackages.addAll(NeOriginConfig.getDefaultPlayersSet());
    }

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!TARGET_PKG.equals(lpparam.packageName)) {
            return;
        }
        sClassLoader = lpparam.classLoader;
        sMainAppClass = XposedHelpers.findClassIfExists("com.vivo.musicwidgetmix.MainApplication", lpparam.classLoader);
        reloadConfigIfNeeded(null);
        XposedBridge.log("NeOrigin-Island: Initializing Dynamic Island hooks in " + lpparam.packageName);
        hookWhitelistClass(lpparam.classLoader);
        hookAppUtilsClass(lpparam.classLoader);
        hookCommonUtilsClass(lpparam.classLoader);
        hookMusicWidgetMixService(lpparam.classLoader);
        hookMainApplication(lpparam.classLoader);
        hookControllerFactory(lpparam.classLoader);
        hookCorporationMsController(lpparam.classLoader);
        hookIslandNotificationManager(lpparam.classLoader);
        hookMediaSessionManager();
        try {
            MusicCoverFlipHook.hook(lpparam.classLoader);
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-Island: MusicCoverFlipHook failed: " + t);
        }
        try {
            MusicPlayPanelHook.hook(lpparam.classLoader);
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-Island: MusicPlayPanelHook failed: " + t);
        }
    }

    private static void hookWhitelistClass(ClassLoader cl) {
        try {
            Class<?> m0Class = XposedHelpers.findClassIfExists("t4.m0", cl);
            if (m0Class == null) {
                return;
            }
            XposedBridge.hookAllConstructors(m0Class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicIslandHook.1
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    MusicIslandHook.injectIntoM0Instance(param.thisObject);
                }
            });
            XposedHelpers.findAndHookMethod(m0Class, "b", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicIslandHook.2
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    List<?> list = (List) param.getResult();
                    if (list != null) {
                        MusicIslandHook.ensureAllPackagesInList(list);
                    }
                }
            }});
            XposedHelpers.findAndHookMethod(m0Class, "c", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicIslandHook.3
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    List<?> list = (List) param.getResult();
                    if (list != null) {
                        MusicIslandHook.ensureAllPackagesInList(list);
                    }
                }
            }});
            XposedHelpers.findAndHookMethod(m0Class, "d", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicIslandHook.4
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    List<?> list = (List) param.getResult();
                    if (list != null) {
                        MusicIslandHook.ensureAllPackagesInList(list);
                    }
                }
            }});
            try {
                XposedHelpers.findAndHookMethod(m0Class, "e", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicIslandHook.5
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        List<?> list = (List) param.getResult();
                        if (list != null) {
                            MusicIslandHook.ensureAllPackagesInList(list);
                        }
                    }
                }});
            } catch (Throwable th) {
            }
            XposedBridge.log("NeOrigin-Island: Hooked t4.m0 whitelist");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-Island: Failed hooking t4.m0: " + t);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void injectIntoM0Instance(Object m0Instance) {
        if (m0Instance == null) {
            return;
        }
        String[] fieldNames = {"a", "b", "c", "d", "e", "f", "f17955a", "f17956b", "f17957c", "f17958d"};
        for (String fieldName : fieldNames) {
            try {
                Object val = XposedHelpers.getObjectField(m0Instance, fieldName);
                if (val instanceof List) {
                    ensureAllPackagesInList((List) val);
                }
            } catch (Throwable th) {
            }
        }
    }

    private static void hookAppUtilsClass(ClassLoader cl) {
        try {
            Class<?> dClass = XposedHelpers.findClassIfExists("com.vivo.musicwidgetmix.utils.d", cl);
            if (dClass == null) {
                return;
            }
            int hooked = 0;

            // (Context, String): boolean — support / whitelist checks (PD2453: W, Z, a0, e; legacy: X, Y, U, d)
            XC_MethodHook allowCtxPkg = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    Context ctx = (Context) param.args[0];
                    String pkg = (String) param.args[1];
                    if (MusicIslandHook.isAllowedMusicPackage(ctx, pkg)) {
                        param.setResult(true);
                    }
                }
            };
            for (String mName : new String[]{"W", "Z", "a0", "e", "X", "Y", "U", "d"}) {
                if (tryHookTyped(dClass, mName, Boolean.TYPE, allowCtxPkg, Context.class, String.class)) {
                    hooked++;
                }
            }

            // (Context, String): boolean — lockscreen music whitelist (PD2453: d0; legacy: b0)
            XC_MethodHook lockscreenCtxPkg = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    if (MusicIslandHook.sAllowLockscreen) {
                        Context ctx = (Context) param.args[0];
                        String pkg = (String) param.args[1];
                        if (MusicIslandHook.isAllowedMusicPackage(ctx, pkg)) {
                            param.setResult(true);
                        }
                    }
                }
            };
            for (String mName : new String[]{"d0", "b0"}) {
                if (tryHookTyped(dClass, mName, Boolean.TYPE, lockscreenCtxPkg, Context.class, String.class)) {
                    hooked++;
                }
            }

            // (Context, String): int — active playback state (PD2453: w; legacy: O)
            XC_MethodHook playStateCtxPkg = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    Context ctx = (Context) param.args[0];
                    String pkg = (String) param.args[1];
                    if (MusicIslandHook.isAllowedMusicPackage(ctx, pkg) && param.getResult() instanceof Integer) {
                        int state = (Integer) param.getResult();
                        if (state < 2) {
                            MediaController mc = MusicIslandHook.findMediaControllerForPackage(ctx, pkg);
                            if (mc != null && mc.getPlaybackState() != null) {
                                int s = mc.getPlaybackState().getState();
                                if (s == 3 || s == 6) {
                                    param.setResult(3);
                                }
                            }
                        }
                    }
                }
            };
            for (String mName : new String[]{"w", "O"}) {
                if (tryHookTyped(dClass, mName, Integer.TYPE, playStateCtxPkg, Context.class, String.class)) {
                    hooked++;
                }
            }

            // (String): boolean — package allow check (PD2453: i0; legacy: g0)
            XC_MethodHook allowPkgOnly = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    String pkg = (String) param.args[0];
                    if (MusicIslandHook.isAllowedMusicPackage(null, pkg)) {
                        param.setResult(true);
                    }
                }
            };
            for (String mName : new String[]{"i0", "g0"}) {
                if (tryHookTyped(dClass, mName, Boolean.TYPE, allowPkgOnly, String.class)) {
                    hooked++;
                }
            }

            // (Context): List — support & installed lists (PD2453: s, t, x, y, R; legacy: r, q, v, w)
            XC_MethodHook listCtxHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    Object res = param.getResult();
                    if (res instanceof List) {
                        MusicIslandHook.ensureAllPackagesInList((List<?>) res);
                    }
                }
            };
            for (String mName : new String[]{"s", "t", "x", "y", "R", "r", "q", "v", "w"}) {
                if (tryHookTyped(dClass, mName, List.class, listCtxHook, Context.class)) {
                    hooked++;
                }
            }

            // (Context): List — lockscreen whitelists (PD2453: H, I; legacy: G, F)
            XC_MethodHook lockListCtxHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    if (MusicIslandHook.sAllowLockscreen && param.getResult() instanceof List) {
                        MusicIslandHook.ensureAllPackagesInList((List<?>) param.getResult());
                    }
                }
            };
            for (String mName : new String[]{"H", "I", "G", "F"}) {
                if (tryHookTyped(dClass, mName, List.class, lockListCtxHook, Context.class)) {
                    hooked++;
                }
            }

            XposedBridge.log("NeOrigin-Island: Hooked com.vivo.musicwidgetmix.utils.d (" + hooked + " methods)");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-Island: Failed hooking utils.d: " + t);
        }
    }

    private static boolean tryHookTyped(Class<?> cls, String methodName, Class<?> expectedRet, XC_MethodHook hook, Class<?>... params) {
        try {
            java.lang.reflect.Method m = cls.getDeclaredMethod(methodName, params);
            if (expectedRet != null && !expectedRet.isAssignableFrom(m.getReturnType())) {
                return false;
            }
            m.setAccessible(true);
            XposedBridge.hookMethod(m, hook);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void hookCommonUtilsClass(ClassLoader cl) {
        try {
            Class<?> uClass = XposedHelpers.findClassIfExists("com.vivo.musicwidgetmix.utils.u", cl);
            if (uClass == null) {
                return;
            }
            int hooked = 0;
            if (tryHookTyped(uClass, "c", null, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    Context ctx = (Context) param.args[0];
                    String pkg = (String) param.args[1];
                    if (pkg == null) {
                        return;
                    }
                    Object existing = param.getResult();
                    if (existing == null || MusicIslandHook.isAllowedMusicPackage(ctx, pkg)) {
                        MediaController mc = MusicIslandHook.findMediaControllerForPackage(ctx, pkg);
                        if (mc != null) {
                            param.setResult(mc);
                        }
                    }
                }
            }, Context.class, String.class)) {
                hooked++;
            }
            if (tryHookTyped(uClass, "d", Integer.TYPE, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    Context ctx = (Context) param.args[0];
                    String pkg = (String) param.args[1];
                    if (MusicIslandHook.isAllowedMusicPackage(ctx, pkg) && param.getResult() instanceof Integer) {
                        int state = (Integer) param.getResult();
                        if (state == 0) {
                            MediaController mc = MusicIslandHook.findMediaControllerForPackage(ctx, pkg);
                            if (mc != null && mc.getPlaybackState() != null) {
                                int s = mc.getPlaybackState().getState();
                                if (s == 3 || s == 6) {
                                    param.setResult(3);
                                }
                            }
                        }
                    }
                }
            }, Context.class, String.class)) {
                hooked++;
            }
            XposedBridge.log("NeOrigin-Island: Hooked com.vivo.musicwidgetmix.utils.u (" + hooked + " methods)");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-Island: Failed hooking utils.u: " + t);
        }
    }

    private static void hookMusicWidgetMixService(ClassLoader cl) {
        try {
            Class<?> serviceClass = XposedHelpers.findClassIfExists("com.vivo.musicwidgetmix.service.MusicWidgetMixService", cl);
            if (serviceClass == null) {
                return;
            }
            int hooked = 0;
            XC_MethodHook isBlockedHook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    String pkg = (String) param.args[0];
                    if (MusicIslandHook.isAllowedMusicPackage(null, pkg)) {
                        param.setResult(false);
                    }
                }
            };
            // PD2453: l0(String):boolean; legacy: i0(String):boolean
            for (String mName : new String[]{"l0", "i0"}) {
                if (tryHookTyped(serviceClass, mName, Boolean.TYPE, isBlockedHook, String.class)) {
                    hooked++;
                }
            }

            XC_MethodHook switchHook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    String pkg = (String) param.args[1];
                    int thirdPlayState = (Integer) param.args[2];
                    if (MusicIslandHook.isAllowedMusicPackage(null, pkg) && thirdPlayState < 2) {
                        MediaController mc = MusicIslandHook.findMediaControllerForPackage(null, pkg);
                        if (mc != null && mc.getPlaybackState() != null) {
                            int s = mc.getPlaybackState().getState();
                            if (s == 3 || s == 6) {
                                param.args[2] = 3;
                            }
                        }
                    }
                }
            };
            // PD2453: k1(int, String, int, String); legacy: h1(int, String, int, String)
            for (String mName : new String[]{"k1", "h1"}) {
                if (tryHookTyped(serviceClass, mName, Void.TYPE, switchHook, Integer.TYPE, String.class, Integer.TYPE, String.class)) {
                    hooked++;
                }
            }
            XposedBridge.log("NeOrigin-Island: Hooked MusicWidgetMixService (" + hooked + " methods)");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-Island: Failed hooking MusicWidgetMixService: " + t);
        }
    }

    private static void hookMainApplication(ClassLoader cl) {
        try {
            final Class<?> appClass = XposedHelpers.findClassIfExists("com.vivo.musicwidgetmix.MainApplication", cl);
            if (appClass == null) {
                return;
            }
            int hooked = 0;
            if (tryHookTyped(appClass, "onCreate", Void.TYPE, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    MusicIslandHook.injectIntoMainApplicationLists(appClass);
                }
            })) {
                hooked++;
            }
            // PD2453: V0(List); legacy: initWhiteList(List)
            for (String mName : new String[]{"V0", "initWhiteList"}) {
                if (tryHookTyped(appClass, mName, Void.TYPE, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                        MusicIslandHook.injectIntoMainApplicationLists(appClass);
                    }
                }, List.class)) {
                    hooked++;
                }
            }
            XposedBridge.log("NeOrigin-Island: Hooked MainApplication (" + hooked + " methods)");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-Island: Failed hooking MainApplication: " + t);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void injectIntoMainApplicationLists(Class<?> appClass) {
        if (appClass == null) {
            return;
        }
        try {
            // Includes both PD2453 fields (g0..m0, d0, l0) and legacy fields (f0..j0, c0, k0)
            String[] listFieldNames = {"f0", "g0", "h0", "i0", "j0", "k0", "m0", "f9357f0", "f9358g0", "f9359h0", "f9361j0"};
            for (String fieldName : listFieldNames) {
                try {
                    Object obj = XposedHelpers.getStaticObjectField(appClass, fieldName);
                    if (obj instanceof List) {
                        ensureAllPackagesInList((List<?>) obj);
                    }
                } catch (Throwable th) {
                }
            }
            String[] mapFieldNames = {"c0", "d0", "k0", "l0", "f9354c0"};
            for (String fieldName2 : mapFieldNames) {
                try {
                    Object obj = XposedHelpers.getStaticObjectField(appClass, fieldName2);
                    if (obj instanceof Map) {
                        @SuppressWarnings("unchecked")
                        Map<String, Boolean> map = (Map<String, Boolean>) obj;
                        for (String pkg : sAllowedPackages) {
                            map.put(pkg, Boolean.TRUE);
                        }
                    }
                } catch (Throwable th2) {
                }
            }
        } catch (Throwable th3) {
        }
    }

    private static void hookControllerFactory(final ClassLoader cl) {
        try {
            Class<?> b3Class = XposedHelpers.findClassIfExists("com.vivo.musicwidgetmix.controller.b3", cl);
            Class<?> aVarClass = XposedHelpers.findClassIfExists("com.vivo.musicwidgetmix.controller.b3$a", cl);
            if (aVarClass == null) {
                aVarClass = XposedHelpers.findClassIfExists("com.vivo.musicwidgetmix.controller.a3$a", cl);
            }
            final Class<?> appClass = XposedHelpers.findClassIfExists("com.vivo.musicwidgetmix.MainApplication", cl);
            if (b3Class == null) {
                return;
            }
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    if (param.args == null || param.args.length < 3 || !(param.args[0] instanceof Context) || !(param.args[2] instanceof String)) {
                        return;
                    }
                    Context ctx = (Context) param.args[0];
                    String pkg = (String) param.args[2];
                    if (MusicIslandHook.isAllowedMusicPackage(ctx, pkg) && appClass != null) {
                        MusicIslandHook.injectPkgIntoVivo(pkg);
                    }
                }

                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    if (param.args == null || param.args.length < 4 || !(param.args[0] instanceof Context) || !(param.args[2] instanceof String)) {
                        return;
                    }
                    Context ctx = (Context) param.args[0];
                    String pkg = (String) param.args[2];
                    Object result = param.getResult();
                    if (result != null && (result.getClass().getName().contains("CorporationMsController")
                            || hasMediaControllerField(result.getClass()))) {
                        return;
                    }
                    if (MusicIslandHook.isAllowedMusicPackage(ctx, pkg)) {
                        Class<?> corpCls = findCorporationMsControllerClass(cl);
                        if (corpCls != null) {
                            try {
                                Object inst = XposedHelpers.newInstance(corpCls, new Object[]{ctx, pkg, param.args[3]});
                                param.setResult(inst);
                                XposedBridge.log("NeOrigin-Island: Created CorporationMsController (" + corpCls.getSimpleName() + ") for " + pkg);
                            } catch (Throwable t) {
                                XposedBridge.log("NeOrigin-Island: Failed creating CorporationMsController for " + pkg + ": " + t);
                            }
                        }
                    }
                }
            };
            if (aVarClass != null) {
                tryHookTyped(b3Class, "a", null, hook, Context.class, Integer.TYPE, String.class, aVarClass);
            } else {
                XposedBridge.hookAllMethods(b3Class, "a", hook);
            }
            XposedBridge.log("NeOrigin-Island: Hooked controller factory b3");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-Island: Failed hooking b3: " + t);
        }
    }

    private static boolean hasMediaControllerField(Class<?> cls) {
        if (cls == null) {
            return false;
        }
        try {
            for (java.lang.reflect.Field f : cls.getDeclaredFields()) {
                if (f.getType() == MediaController.class) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static volatile Class<?> sCachedCorpMsClass = null;
    private static volatile boolean sCorpMsSearched = false;

    private static Class<?> findCorporationMsControllerClass(ClassLoader cl) {
        if (sCorpMsSearched) {
            return sCachedCorpMsClass;
        }
        sCorpMsSearched = true;
        String[] candidates = {
            "com.vivo.musicwidgetmix.controller.n0",
            "com.vivo.musicwidgetmix.controller.o0",
            "com.vivo.musicwidgetmix.controller.p0",
            "com.vivo.musicwidgetmix.controller.q0",
            "com.vivo.musicwidgetmix.controller.m0",
            "com.vivo.musicwidgetmix.controller.l0",
            "com.vivo.musicwidgetmix.controller.r0",
            "com.vivo.musicwidgetmix.controller.s0",
            "com.vivo.musicwidgetmix.controller.k0",
            "com.vivo.musicwidgetmix.controller.j0"
        };
        for (String name : candidates) {
            Class<?> c = XposedHelpers.findClassIfExists(name, cl);
            if (c != null && hasMediaControllerField(c)) {
                sCachedCorpMsClass = c;
                return c;
            }
        }
        return null;
    }

    private static void hookCorporationMsController(ClassLoader cl) {
        try {
            Class<?> corpCls = findCorporationMsControllerClass(cl);
            if (corpCls == null) {
                XposedBridge.log("NeOrigin-Island: CorporationMsController class not found in candidate list, skipping optional n0 fallback");
                return;
            }
            if (!tryHookTyped(corpCls, "a", null, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    Object obj = param.thisObject;
                    MediaController mc = null;
                    java.lang.reflect.Field mcField = null;
                    java.lang.reflect.Field cbField = null;
                    String pkg = null;
                    Context ctx = null;
                    try {
                        for (java.lang.reflect.Field f : obj.getClass().getDeclaredFields()) {
                            f.setAccessible(true);
                            Class<?> ft = f.getType();
                            if (ft == MediaController.class) {
                                mcField = f;
                                mc = (MediaController) f.get(obj);
                            } else if (ft == MediaController.Callback.class) {
                                cbField = f;
                            } else if (ft == Context.class && ctx == null) {
                                ctx = (Context) f.get(obj);
                            } else if (ft == String.class && pkg == null) {
                                String s = (String) f.get(obj);
                                if (s != null && s.contains(".")) {
                                    pkg = s;
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    if (mc == null && mcField != null && pkg != null) {
                        MediaController fallback = MusicIslandHook.findMediaControllerForPackage(ctx, pkg);
                        if (fallback != null) {
                            try {
                                mcField.set(obj, fallback);
                            } catch (Throwable ignored) {
                            }
                            if (cbField != null) {
                                try {
                                    MediaController.Callback cb = (MediaController.Callback) cbField.get(obj);
                                    if (cb != null) {
                                        fallback.registerCallback(cb);
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                            try {
                                XposedHelpers.callMethod(obj, "d0", new Object[0]);
                            } catch (Throwable ignored) {
                            }
                            XposedBridge.log("NeOrigin-Island: Injected fallback MediaController for " + pkg);
                        }
                    }
                }
            })) {
                XposedBridge.log("NeOrigin-Island: CorporationMsController " + corpCls.getSimpleName() + " has no a(), skipping");
                return;
            }
            XposedBridge.log("NeOrigin-Island: Hooked CorporationMsController " + corpCls.getSimpleName());
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-Island: Failed hooking CorporationMsController: " + t);
        }
    }

    private static void hookIslandNotificationManager(ClassLoader cl) {
        try {
            Class<?> eClass = XposedHelpers.findClassIfExists("t4.e", cl);
            if (eClass == null) {
                return;
            }
            // Keep a handle to t4.e so debounced track-change artwork refreshes can re-post v(1, 202).
            XposedHelpers.findAndHookMethod(eClass, "B", new Object[]{String.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicIslandHook.27
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    sIslandNotifMgr = param.thisObject;
                    String pkg = (String) param.args[0];
                    MusicIslandHook.sLastIslandPkg = pkg;
                    if (MusicIslandHook.isAllowedMusicPackage(null, pkg)) {
                        MusicIslandHook.rememberAllowed(pkg);
                        MusicIslandHook.injectPkgIntoVivo(pkg);
                    }
                }
            }});
            // A(Z) resets icon to default silver note and waveColor to [-1, -1], then calls v(1, 202).
            try {
                XposedHelpers.findAndHookMethod(eClass, "A", new Object[]{Boolean.TYPE, new XC_MethodHook() {
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        sIslandNotifMgr = param.thisObject;
                        MusicIslandHook.applyArtAndWaveToIsland(param.thisObject);
                    }
                }});
            } catch (Throwable th0) {
            }
            // z(path, force, op) rebuilds the left-info & waveColor bundles right before v() posts.
            try {
                XposedHelpers.findAndHookMethod(eClass, "z", new Object[]{String.class, Boolean.TYPE, Integer.TYPE, new XC_MethodHook() {
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        sIslandNotifMgr = param.thisObject;
                        MusicIslandHook.applyArtAndWaveToIsland(param.thisObject);
                    }
                }});
            } catch (Throwable th0) {
            }
            // D(songName) fires on track change; Spotify/YTM often push album art 150-2000ms after title,
            // so ensure our MediaController.Callback watcher is attached and schedule a fallback refresh.
            try {
                XposedHelpers.findAndHookMethod(eClass, "D", new Object[]{String.class, new XC_MethodHook() {
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        sIslandNotifMgr = param.thisObject;
                        sMcCacheAt = 0L;
                        MusicIslandHook.ensureMediaArtWatcher(null);
                        MusicIslandHook.scheduleDelayedArtRefresh(param.thisObject);
                    }
                }});
            } catch (Throwable th0) {
            }
            // The ROM cancels the island on transient pause/whitelist races (204/206/210) even while a
            // third-party player is still audible. Suppress those cancels so the island stops vanishing.
            try {
                XposedHelpers.findAndHookMethod(eClass, "l", new Object[]{Integer.TYPE, new XC_MethodHook() {
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        int reason = (Integer) param.args[0];
                        if ((reason == 204 || reason == 206 || reason == 210) && MusicIslandHook.isThirdPartyPlaying()) {
                            param.setResult(null);
                        }
                    }
                }});
            } catch (Throwable th0) {
            }
            XposedHelpers.findAndHookMethod(eClass, "v", new Object[]{Integer.TYPE, Integer.TYPE, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicIslandHook.28
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    sIslandNotifMgr = param.thisObject;
                    String pkg = null;
                    try {
                        pkg = (String) XposedHelpers.getObjectField(param.thisObject, "f17873l");
                    } catch (Throwable th) {
                    }
                    if (pkg == null) {
                        try {
                            pkg = (String) XposedHelpers.getObjectField(param.thisObject, "l");
                        } catch (Throwable th2) {
                        }
                    }
                    if (pkg != null) {
                        try {
                            if (MusicIslandHook.isAllowedMusicPackage(null, pkg)) {
                                MusicIslandHook.rememberAllowed(pkg);
                                MusicIslandHook.injectPkgIntoVivo(pkg);
                            }
                        } catch (Throwable th3) {
                        }
                    }
                    // Critical: A(Z) invokes v(1, 202) internally before A's afterHook runs, so we MUST
                    // inject the real album art, album-matched waveColor & waveState RIGHT HERE before notify().
                    MusicIslandHook.ensureMediaArtWatcher(pkg);
                    MusicIslandHook.applyArtAndWaveToIsland(param.thisObject);
                }
            }});
            XposedBridge.log("NeOrigin-Island: Hooked IslandNotificationManager t4.e");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-Island: Failed hooking t4.e: " + t);
        }
    }

    private static void hookMediaSessionManager() {
        try {
            XposedHelpers.findAndHookMethod(MediaSessionManager.class, "addOnActiveSessionsChangedListener", new Object[]{MediaSessionManager.OnActiveSessionsChangedListener.class, ComponentName.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicIslandHook.29
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    param.args[1] = null;
                }
            }});
            XposedBridge.log("NeOrigin-Island: Hooked MediaSessionManager");
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void injectPkgIntoVivo(String pkg) {
        if (pkg == null || pkg.isEmpty() || !sInjectedPkgs.add(pkg)) {
            return;
        }
        makeSureM0Contains(sClassLoader, pkg);
        if (sMainAppClass != null) {
            String[] listFieldNames = {"f0", "g0", "h0", "i0", "j0", "k0", "m0", "f9357f0", "f9358g0", "f9359h0", "f9361j0"};
            for (String f : listFieldNames) {
                try {
                    Object obj = XposedHelpers.getStaticObjectField(sMainAppClass, f);
                    if (obj instanceof List) {
                        @SuppressWarnings("unchecked")
                        List<String> list = (List<String>) obj;
                        if (!list.contains(pkg)) {
                            list.add(pkg);
                        }
                    }
                } catch (Throwable th) {
                }
            }
            String[] mapFieldNames = {"c0", "d0", "k0", "l0", "f9354c0"};
            for (String f2 : mapFieldNames) {
                try {
                    Object obj = XposedHelpers.getStaticObjectField(sMainAppClass, f2);
                    if (obj instanceof Map) {
                        @SuppressWarnings("unchecked")
                        Map<String, Boolean> map = (Map<String, Boolean>) obj;
                        map.put(pkg, Boolean.TRUE);
                    }
                } catch (Throwable th2) {
                }
            }
        }
    }

    private static void makeSureM0Contains(ClassLoader cl, String pkg) {
        ClassLoader loader;
        Class<?> m0Class;
        Object m0Instance;
        if (cl != null) {
            loader = cl;
        } else {
            try {
                loader = sClassLoader;
            } catch (Throwable th) {
                return;
            }
        }
        if (loader != null && (m0Class = XposedHelpers.findClassIfExists("t4.m0", loader)) != null && (m0Instance = XposedHelpers.callStaticMethod(m0Class, "a", new Object[0])) != null) {
            injectIntoM0Instance(m0Instance);
            String[] listMethodNames = {"b", "c", "d", "e"};
            for (String m : listMethodNames) {
                try {
                    List<String> l = (List) XposedHelpers.callMethod(m0Instance, m, new Object[0]);
                    if (l != null && !l.contains(pkg)) {
                        l.add(pkg);
                    }
                } catch (Throwable th2) {
                }
            }
        }
    }

    private static boolean isMusicBlacklisted(String pkg, String basePkg) {
        if (sBlacklistedPackages.isEmpty()) {
            return false;
        }
        String lowerPkg = pkg != null ? pkg.toLowerCase(Locale.ROOT) : "";
        String lowerBase = basePkg != null ? basePkg.toLowerCase(Locale.ROOT) : "";
        for (String bl : sBlacklistedPackages) {
            if (bl != null && !bl.isEmpty() && (lowerPkg.equals(bl) || lowerBase.equals(bl) || lowerPkg.contains(bl) || bl.contains(lowerBase))) {
                return true;
            }
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static boolean isAllowedMusicPackage(Context context, String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return false;
        }
        String basePkg = pkg.contains(":") ? pkg.substring(0, pkg.indexOf(":")) : pkg;
        reloadConfigIfNeeded(context);
        if (!sIslandEnabled || isMusicBlacklisted(pkg, basePkg)) {
            return false;
        }
        String lowerPkg = pkg.toLowerCase(Locale.ROOT);
        String lowerBase = basePkg.toLowerCase(Locale.ROOT);
        for (String custom : sCustomPackages) {
            if (custom != null && !custom.isEmpty()) {
                String lowerCustom = custom.toLowerCase(Locale.ROOT);
                if (lowerPkg.equals(lowerCustom) || lowerBase.equals(lowerCustom) || lowerPkg.contains(lowerCustom) || lowerCustom.contains(lowerBase)) {
                    rememberAllowed(pkg);
                    rememberAllowed(basePkg);
                    injectPkgIntoVivo(pkg);
                    injectPkgIntoVivo(basePkg);
                    return true;
                }
            }
        }
        for (String allowed : sAllowedPackages) {
            if (allowed != null && !allowed.isEmpty()) {
                String lowerAllowed = allowed.toLowerCase(Locale.ROOT);
                if (lowerPkg.equals(lowerAllowed) || lowerBase.equals(lowerAllowed) || lowerPkg.contains(lowerAllowed) || lowerAllowed.contains(lowerBase)) {
                    rememberAllowed(pkg);
                    rememberAllowed(basePkg);
                    injectPkgIntoVivo(pkg);
                    injectPkgIntoVivo(basePkg);
                    return true;
                }
            }
        }
        if (sAllowAll) {
            if (lowerPkg.contains("youtube") || lowerBase.contains("youtube") || lowerPkg.contains("morphe") || lowerBase.contains("morphe") || lowerPkg.contains("revanced") || lowerBase.contains("revanced") || lowerPkg.contains("vanced") || lowerBase.contains("vanced") || lowerPkg.contains("music") || lowerBase.contains("music") || lowerPkg.contains("player") || lowerBase.contains("player") || lowerPkg.contains("audio") || lowerBase.contains("audio") || lowerPkg.contains("sound") || lowerBase.contains("sound") || lowerPkg.contains("radio") || lowerBase.contains("radio") || lowerPkg.contains("podcast") || lowerBase.contains("podcast")) {
                rememberAllowed(pkg);
                rememberAllowed(basePkg);
                injectPkgIntoVivo(pkg);
                injectPkgIntoVivo(basePkg);
                return true;
            }
            MediaController mc = findMediaControllerForPackage(context, basePkg);
            if (mc != null) {
                rememberAllowed(pkg);
                rememberAllowed(basePkg);
                injectPkgIntoVivo(pkg);
                injectPkgIntoVivo(basePkg);
                return true;
            }
        }
        return false;
    }

    static volatile String sLastIslandPkg = null;
    private static volatile Object sIslandNotifMgr = null;
    private static final android.os.Handler sMainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private static Runnable sArtRefreshRunnable = null;
    private static Runnable sArtRefreshRetryRunnable = null;
    private static Runnable sCallbackRefreshRunnable = null;
    private static volatile MediaController sWatchedMc = null;
    private static volatile String sWatchedMcPkg = null;
    private static volatile boolean sSessionsListenerRegistered = false;
    private static final MediaController.Callback sMediaArtCallback = new MediaController.Callback() {
        @Override
        public void onMetadataChanged(android.media.MediaMetadata metadata) {
            scheduleCallbackArtRefresh();
        }

        @Override
        public void onPlaybackStateChanged(android.media.session.PlaybackState state) {
            scheduleCallbackArtRefresh();
        }
    };
    private static volatile android.graphics.drawable.Icon sArtIcon = null;
    private static volatile String sArtIconKey = null;
    private static volatile int[] sWaveColors = null;
    private static volatile String sWaveColorsKey = null;
    private static volatile MediaController sMcCache = null;
    private static volatile String sMcCachePkg = null;
    private static volatile long sMcCacheAt = 0L;

    /** Fast 9-pixel content fingerprint (<0.01ms) so identical track titles with newly loaded artwork always refresh. */
    static long bitmapFingerprint(android.graphics.Bitmap b) {
        if (b == null || b.isRecycled()) {
            return 0L;
        }
        int w = b.getWidth();
        int h = b.getHeight();
        if (w <= 0 || h <= 0) {
            return 0L;
        }
        long hash = 0x9E3779B97F4A7C15L ^ (((long) w << 32) | (h & 0xFFFFFFFFL));
        try {
            int[] xs = {Math.min(w - 1, w / 5), w / 2, Math.max(0, (w * 4) / 5)};
            int[] ys = {Math.min(h - 1, h / 5), h / 2, Math.max(0, (h * 4) / 5)};
            for (int y : ys) {
                for (int x : xs) {
                    hash = (hash * 0x100000001B3L) ^ (b.getPixel(x, y) & 0xFFFFFFFFL);
                }
            }
        } catch (Throwable ignored) {
            return (((long) w << 32) | (h & 0xFFFFFFFFL)) ^ System.identityHashCode(b);
        }
        return hash == 0L ? 1L : hash;
    }

    private static void scheduleCallbackArtRefresh() {
        final Object mgr = sIslandNotifMgr;
        if (mgr == null) {
            return;
        }
        sMainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (sCallbackRefreshRunnable != null) {
                    sMainHandler.removeCallbacks(sCallbackRefreshRunnable);
                }
                sCallbackRefreshRunnable = new Runnable() {
                    @Override
                    public void run() {
                        Object cur = sIslandNotifMgr;
                        if (cur != null) {
                            repostIslandArtIfPlaying(cur, false);
                        }
                    }
                };
                sMainHandler.postDelayed(sCallbackRefreshRunnable, 90L);
            }
        });
    }

    private static void ensureMediaArtWatcher(String pkgHint) {
        try {
            String pkg = (pkgHint != null && !pkgHint.isEmpty()) ? pkgHint : sLastIslandPkg;
            if (pkg == null || pkg.isEmpty() || pkg.startsWith("com.android.bbkmusic") || pkg.startsWith("com.vivo.")) {
                return;
            }
            if (!sSessionsListenerRegistered) {
                Application app = AndroidAppHelper.currentApplication();
                Context ctx = app != null ? app.getApplicationContext() : null;
                if (ctx != null) {
                    MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService("media_session");
                    if (msm != null) {
                        sSessionsListenerRegistered = true;
                        try {
                            msm.addOnActiveSessionsChangedListener(new MediaSessionManager.OnActiveSessionsChangedListener() {
                                @Override
                                public void onActiveSessionsChanged(List<MediaController> controllers) {
                                    sMcCacheAt = 0L;
                                    attachMediaArtController(sLastIslandPkg);
                                    scheduleCallbackArtRefresh();
                                }
                            }, null, sMainHandler);
                        } catch (Throwable ignored) {
                            sSessionsListenerRegistered = false;
                        }
                    }
                }
            }
            attachMediaArtController(pkg);
        } catch (Throwable ignored) {
        }
    }

    private static void attachMediaArtController(String pkg) {
        if (pkg == null || pkg.isEmpty() || pkg.startsWith("com.android.bbkmusic") || pkg.startsWith("com.vivo.")) {
            return;
        }
        try {
            MediaController mc = findMediaControllerCached(null, pkg);
            if (mc == null) {
                return;
            }
            if (mc == sWatchedMc && pkg.equals(sWatchedMcPkg)) {
                return;
            }
            MediaController prev = sWatchedMc;
            if (prev != null) {
                try {
                    prev.unregisterCallback(sMediaArtCallback);
                } catch (Throwable ignored) {
                }
            }
            mc.registerCallback(sMediaArtCallback, sMainHandler);
            sWatchedMc = mc;
            sWatchedMcPkg = pkg;
        } catch (Throwable ignored) {
        }
    }

    /** Track-keyed artwork lookup result: the key always describes the track currently playing. */
    static final class ArtResult {
        final String key;
        final android.graphics.Bitmap art;

        ArtResult(String key, android.graphics.Bitmap art) {
            this.key = key;
            this.art = art;
        }
    }

    private static MediaController findMediaControllerCached(Context context, String pkg) {
        long now = SystemClock.uptimeMillis();
        MediaController cached = sMcCache;
        if (cached != null && pkg != null && pkg.equals(sMcCachePkg) && now - sMcCacheAt < 1500L) {
            return cached;
        }
        MediaController mc = findMediaControllerForPackage(context, pkg);
        if (mc != null) {
            sMcCache = mc;
            sMcCachePkg = pkg;
            sMcCacheAt = now;
        }
        return mc;
    }

    private static String buildTrackKey(String pkg, android.media.MediaMetadata md) {
        String title = "";
        String album = "";
        String artist = "";
        long duration = 0L;
        try {
            android.media.MediaDescription d = md.getDescription();
            if (d != null) {
                title = charSeq(d.getTitle());
                album = charSeq(d.getSubtitle());
                artist = charSeq(d.getDescription());
            }
        } catch (Throwable ignored) {
        }
        try {
            duration = md.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION);
        } catch (Throwable ignored) {
        }
        return pkg + "|" + title + "|" + album + "|" + artist + "|" + duration;
    }

    private static String charSeq(CharSequence cs) {
        return cs == null ? "" : cs.toString();
    }

    private static android.graphics.Bitmap extractArt(android.media.MediaMetadata md, Context context) {
        String[] keys = {"android.media.metadata.ALBUM_ART", "android.media.metadata.ART", "android.media.metadata.DISPLAY_ICON"};
        for (String k : keys) {
            android.graphics.Bitmap b = md.getBitmap(k);
            if (b != null && !b.isRecycled() && b.getWidth() > 8) {
                return b;
            }
        }
        Context ctx = context;
        if (ctx == null) {
            Application app = AndroidAppHelper.currentApplication();
            ctx = app != null ? app.getApplicationContext() : null;
        }
        if (ctx == null) {
            return null;
        }
        String[] uriKeys = {"android.media.metadata.ALBUM_ART_URI", "android.media.metadata.ART_URI", "android.media.metadata.DISPLAY_ICON_URI"};
        for (String k : uriKeys) {
            String u = md.getString(k);
            if (u == null || u.isEmpty()) {
                continue;
            }
            android.net.Uri uri = android.net.Uri.parse(u);
            String sch = uri.getScheme();
            if (sch == null || (!sch.equals("content") && !sch.equals("file") && !sch.equals("android.resource"))) {
                continue;
            }
            try (java.io.InputStream in = ctx.getContentResolver().openInputStream(uri)) {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inSampleSize = 2;
                android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeStream(in, null, o);
                if (b != null) {
                    return b;
                }
            } catch (Throwable th) {
            }
        }
        return null;
    }

    /** Best available artwork of the given (or last island) package; null when the app exposes none. */
    public static android.graphics.Bitmap getMediaArt(Context context, String pkg) {
        ArtResult r = getMediaArtResult(context, pkg);
        return r == null ? null : r.art;
    }

    /**
     * Same as {@link #getMediaArt} but also returns the track key, so callers can tell whether the
     * artwork really belongs to the song that is playing right now.
     */
    static ArtResult getMediaArtResult(Context context, String pkg) {
        try {
            String p = pkg != null ? pkg : sLastIslandPkg;
            if (p == null || p.isEmpty()) {
                return null;
            }
            MediaController mc = findMediaControllerCached(context, p);
            if (mc == null) {
                return null;
            }
            android.media.MediaMetadata md = mc.getMetadata();
            if (md == null) {
                return null;
            }
            android.graphics.Bitmap art = extractArt(md, context);
            String key = buildTrackKey(p, md) + "#" + bitmapFingerprint(art);
            return new ArtResult(key, art);
        } catch (Throwable th) {
        }
        return null;
    }

    private static android.graphics.Bitmap roundedSquare(android.graphics.Bitmap src, int size) {
        int s = Math.min(src.getWidth(), src.getHeight());
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(out);
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
        android.graphics.Rect from = new android.graphics.Rect((src.getWidth() - s) / 2, (src.getHeight() - s) / 2, (src.getWidth() + s) / 2, (src.getHeight() + s) / 2);
        c.drawRoundRect(new android.graphics.RectF(0, 0, size, size), size * 0.22f, size * 0.22f, paint);
        paint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN));
        c.drawBitmap(src, from, new android.graphics.Rect(0, 0, size, size), paint);
        return out;
    }

    /**
     * Extracts a vivid 2-color gradient [primary, secondary] from album artwork for the Origin Island
     * 5-bar music waveform (`island.superx.rightInfo.waveColor`). Samples a 16x16 grid (<0.1ms).
     */
    public static int[] extractWaveColors(android.graphics.Bitmap src) {
        if (src == null || src.isRecycled() || src.getWidth() <= 4 || src.getHeight() <= 4) {
            return new int[]{0xFF64B5F6, 0xFFBA68C8};
        }
        try {
            int w = src.getWidth();
            int h = src.getHeight();
            int steps = 16;
            float[] bucketWeight = new float[12];
            double[] bucketR = new double[12];
            double[] bucketG = new double[12];
            double[] bucketB = new double[12];
            double totalR = 0, totalG = 0, totalB = 0;
            int totalCount = 0;
            float[] hsv = new float[3];

            for (int yi = 0; yi < steps; yi++) {
                int y = Math.min(h - 1, (int) ((yi + 0.5f) * h / steps));
                for (int xi = 0; xi < steps; xi++) {
                    int x = Math.min(w - 1, (int) ((xi + 0.5f) * w / steps));
                    int px = src.getPixel(x, y);
                    int a = (px >>> 24) & 0xFF;
                    if (a < 128) continue;
                    int r = (px >>> 16) & 0xFF;
                    int g = (px >>> 8) & 0xFF;
                    int b = px & 0xFF;
                    totalR += r;
                    totalG += g;
                    totalB += b;
                    totalCount++;

                    android.graphics.Color.RGBToHSV(r, g, b, hsv);
                    float s = hsv[1];
                    float v = hsv[2];
                    if (s < 0.14f || v < 0.12f) continue;
                    int idx = Math.min(11, Math.max(0, (int) (hsv[0] / 30.0f)));
                    float weight = (0.35f + s * s * 1.4f) * (0.35f + v * 0.9f);
                    bucketWeight[idx] += weight;
                    bucketR[idx] += r * weight;
                    bucketG[idx] += g * weight;
                    bucketB[idx] += b * weight;
                }
            }

            int bestIdx = -1;
            float bestW = 0f;
            for (int i = 0; i < 12; i++) {
                if (bucketWeight[i] > bestW) {
                    bestW = bucketWeight[i];
                    bestIdx = i;
                }
            }
            int primary;
            if (bestIdx >= 0 && bestW > 0f) {
                int r = (int) Math.round(bucketR[bestIdx] / bestW);
                int g = (int) Math.round(bucketG[bestIdx] / bestW);
                int b = (int) Math.round(bucketB[bestIdx] / bestW);
                primary = boostWaveColor(android.graphics.Color.rgb(r, g, b), true);
            } else if (totalCount > 0) {
                int r = (int) Math.round(totalR / totalCount);
                int g = (int) Math.round(totalG / totalCount);
                int b = (int) Math.round(totalB / totalCount);
                primary = boostWaveColor(android.graphics.Color.rgb(r, g, b), false);
            } else {
                primary = 0xFF64B5F6;
            }

            // Pick a second distinct vibrant bucket (>= 60 deg away) for a lively 5-bar gradient
            int secondIdx = -1;
            float secondW = 0f;
            if (bestIdx >= 0) {
                for (int i = 0; i < 12; i++) {
                    int dist = Math.min(Math.abs(i - bestIdx), 12 - Math.abs(i - bestIdx));
                    if (dist >= 2 && bucketWeight[i] > secondW && bucketWeight[i] >= bestW * 0.18f) {
                        secondW = bucketWeight[i];
                        secondIdx = i;
                    }
                }
            }
            int secondary;
            if (secondIdx >= 0 && secondW > 0f) {
                int r = (int) Math.round(bucketR[secondIdx] / secondW);
                int g = (int) Math.round(bucketG[secondIdx] / secondW);
                int b = (int) Math.round(bucketB[secondIdx] / secondW);
                secondary = boostWaveColor(android.graphics.Color.rgb(r, g, b), true);
            } else {
                android.graphics.Color.colorToHSV(primary, hsv);
                hsv[0] = (hsv[0] + 24.0f) % 360.0f;
                hsv[1] = Math.min(1.0f, Math.max(0.45f, hsv[1] * 0.92f));
                hsv[2] = Math.min(1.0f, Math.max(0.84f, hsv[2] + 0.08f));
                secondary = android.graphics.Color.HSVToColor(0xFF, hsv);
            }
            return new int[]{primary, secondary};
        } catch (Throwable ignored) {
            return new int[]{0xFF64B5F6, 0xFFBA68C8};
        }
    }

    private static int boostWaveColor(int color, boolean chromatic) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(color, hsv);
        if (chromatic) {
            hsv[1] = Math.max(0.58f, Math.min(0.95f, hsv[1] * 1.18f));
            hsv[2] = Math.max(0.82f, Math.min(1.0f, Math.max(hsv[2], 0.85f)));
        } else {
            hsv[2] = Math.max(0.78f, Math.min(0.96f, hsv[2] + 0.25f));
        }
        return android.graphics.Color.HSVToColor(0xFF, hsv);
    }

    private static void scheduleDelayedArtRefresh(final Object eInstance) {
        if (eInstance == null) {
            return;
        }
        if (sArtRefreshRunnable != null) {
            sMainHandler.removeCallbacks(sArtRefreshRunnable);
        }
        if (sArtRefreshRetryRunnable != null) {
            sMainHandler.removeCallbacks(sArtRefreshRetryRunnable);
        }
        final String beforeKey = sArtIconKey;
        sArtRefreshRunnable = new Runnable() {
            @Override
            public void run() {
                repostIslandArtIfPlaying(eInstance, false);
            }
        };
        sArtRefreshRetryRunnable = new Runnable() {
            @Override
            public void run() {
                String cur = sArtIconKey;
                if (cur == null || cur.endsWith("#0") || (beforeKey != null && beforeKey.equals(cur))) {
                    repostIslandArtIfPlaying(eInstance, true);
                }
            }
        };
        sMainHandler.postDelayed(sArtRefreshRunnable, 220L);
        sMainHandler.postDelayed(sArtRefreshRetryRunnable, 1200L);
    }

    private static volatile String sLastRepostKey = null;
    private static volatile int sLastRepostPlaying = -1;

    private static void repostIslandArtIfPlaying(Object eInstance, boolean forceFreshMc) {
        try {
            if (forceFreshMc) {
                sMcCacheAt = 0L;
            }
            boolean showing = false;
            try {
                showing = XposedHelpers.getBooleanField(eInstance, "i");
            } catch (Throwable ignored) {
            }
            boolean playing = isThirdPartyPlaying();
            if (!showing && !playing) {
                return;
            }
            String beforeKey = sArtIconKey;
            applyArtAndWaveToIsland(eInstance);
            String afterKey = sArtIconKey;
            int playFlag = playing ? 1 : 0;
            if (!forceFreshMc && afterKey != null && afterKey.equals(sLastRepostKey) && playFlag == sLastRepostPlaying) {
                return;
            }
            sLastRepostKey = afterKey != null ? afterKey : beforeKey;
            sLastRepostPlaying = playFlag;
            XposedHelpers.callMethod(eInstance, "v", 1, 202);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Replaces the default note icon and plain white waveColor of t4.e with the real album art,
     * album-matched 2-color waveform gradient, and active waveState so the 5-bar right-side audio
     * waveform animates smoothly in sync with the album cover.
     */
    @SuppressWarnings("unchecked")
    public static void applyArtAndWaveToIsland(Object eInstance) {
        if (eInstance == null) {
            return;
        }
        try {
            String pkg = null;
            for (String field : new String[]{"l", "f17873l"}) {
                try {
                    Object v = XposedHelpers.getObjectField(eInstance, field);
                    if (v instanceof String && !((String) v).isEmpty()) {
                        pkg = (String) v;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (pkg == null || pkg.isEmpty()) {
                pkg = sLastIslandPkg;
            }
            if (pkg == null || pkg.isEmpty() || pkg.startsWith("com.android.bbkmusic") || pkg.startsWith("com.vivo.")) {
                return;
            }
            ArtResult res = getMediaArtResult(null, pkg);
            android.os.Bundle left = (android.os.Bundle) XposedHelpers.getObjectField(eInstance, "e");
            android.os.Bundle right = (android.os.Bundle) XposedHelpers.getObjectField(eInstance, "f");
            android.os.Bundle island = (android.os.Bundle) XposedHelpers.getObjectField(eInstance, "d");
            if (right == null) {
                right = new android.os.Bundle();
                XposedHelpers.setObjectField(eInstance, "f", right);
            }
            boolean liveLyrics = com.z10cam.hooks.origin.OriginConfigHolder.current().getIslandLiveLyricsEnabled();
            String lyricLine = liveLyrics ? extractLiveLyricOrTrack(pkg) : null;
            // Verified in SystemUIPlugin AtomIslandDisplayController:
            // MAIN_LAND_LEFT_TEMPLATE_IMAGE_TEXT = 1 (4 was ROUND_IMAGE_ONLY — no text!)
            // MAIN_LAND_RIGHT_TEMPLATE_RHYTHM = 1
            if (island != null) {
                island.putInt("island.superx.leftTemplate", 1);
                island.putInt("island.superx.rightTemplate", 1);
            }
            if (left != null) {
                if (liveLyrics && lyricLine != null) {
                    left.putString("island.superx.leftInfo.content", lyricLine);
                } else {
                    left.remove("island.superx.leftInfo.content");
                }
            }

            boolean playing = isThirdPartyPlayingFor(pkg);
            if (!playing) {
                try {
                    playing = XposedHelpers.getBooleanField(eInstance, "i");
                } catch (Throwable ignored) {
                }
            }
            right.putInt("island.superx.rightInfo.waveState", playing ? 1 : 0);
            notifyLauncherMusicState(pkg, playing);

            if (res == null || res.art == null) {
                return;
            }
            String iconKey = res.key;
            android.graphics.drawable.Icon icon = sArtIcon;
            if (icon == null || !iconKey.equals(sArtIconKey)) {
                icon = android.graphics.drawable.Icon.createWithBitmap(roundedSquare(res.art, 144));
                sArtIcon = icon;
                sArtIconKey = iconKey;
            }
            if (left != null) {
                left.putParcelable("island.superx.leftInfo.icon", icon);
            }
            XposedHelpers.setObjectField(eInstance, "n", icon);

            int[] waveCols = sWaveColors;
            if (waveCols == null || !iconKey.equals(sWaveColorsKey)) {
                waveCols = extractWaveColors(res.art);
                sWaveColors = waveCols;
                sWaveColorsKey = iconKey;
            }
            ArrayList<Integer> waveList = null;
            try {
                Object mObj = XposedHelpers.getObjectField(eInstance, "m");
                if (mObj instanceof ArrayList) {
                    waveList = (ArrayList<Integer>) mObj;
                }
            } catch (Throwable ignored) {
            }
            if (waveList == null) {
                waveList = new ArrayList<>(2);
                try {
                    XposedHelpers.setObjectField(eInstance, "m", waveList);
                } catch (Throwable ignored) {
                }
            }
            waveList.clear();
            waveList.add(waveCols[0]);
            waveList.add(waveCols[1]);
            right.putIntegerArrayList("island.superx.rightInfo.waveColor", new ArrayList<>(waveList));
        } catch (Throwable th) {
        }
    }

    private static String extractLiveLyricOrTrack(String pkg) {
        try {
            MediaController mc = findMediaControllerCached(null, pkg);
            if (mc == null) return null;
            android.media.MediaMetadata md = mc.getMetadata();
            if (md == null) return null;
            // Check player-pushed lyric keys first, then fall back to clean track title
            for (String lk : new String[]{"android.media.metadata.LYRIC", "LYRIC", "lyric"}) {
                String l = charSeq(md.getString(lk)).trim();
                if (!l.isEmpty()) {
                    return l.length() > 30 ? l.substring(0, 29) + "…" : l;
                }
            }
            String title = charSeq(md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)).trim();
            if (title.isEmpty()) {
                android.media.MediaDescription d = md.getDescription();
                if (d != null) {
                    title = charSeq(d.getTitle()).trim();
                }
            }
            if (title.isEmpty()) return null;
            return title.length() > 26 ? title.substring(0, 25) + "…" : title;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void notifyLauncherMusicState(String pkg, boolean active) {
        if (pkg == null || pkg.isEmpty()) {
            return;
        }
        if (active == sLastBroadcastMusicActive && pkg.equals(sLastBroadcastMusicPkg)) {
            return;
        }
        sLastBroadcastMusicPkg = pkg;
        sLastBroadcastMusicActive = active;
        try {
            Application app = AndroidAppHelper.currentApplication();
            Context ctx = app != null ? app.getApplicationContext() : null;
            if (ctx != null) {
                android.content.Intent intent = new android.content.Intent(ACTION_MUSIC_STATE);
                intent.setPackage("com.bbk.launcher2");
                intent.putExtra("package", pkg);
                intent.putExtra("active", active);
                ctx.sendBroadcast(intent);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Backwards-compatible alias kept for any existing caller. */
    public static void applyArtToLeftIcon(Object eInstance) {
        applyArtAndWaveToIsland(eInstance);
    }

    private static boolean isThirdPartyPlayingFor(String pkg) {
        try {
            if (pkg == null || pkg.isEmpty() || pkg.startsWith("com.android.bbkmusic") || pkg.startsWith("com.vivo.")) {
                return false;
            }
            MediaController mc = findMediaControllerCached(null, pkg);
            if (mc == null) {
                return false;
            }
            android.media.session.PlaybackState ps = mc.getPlaybackState();
            if (ps == null) {
                return false;
            }
            int state = ps.getState();
            return state == 3 || state == 6;
        } catch (Throwable th) {
            return false;
        }
    }

    /** True when the tracked third-party session is really audible (not a stale/transient state). */
    static boolean isThirdPartyPlaying() {
        return isThirdPartyPlayingFor(sLastIslandPkg);
    }

    public static MediaController findMediaControllerForPackage(Context context, String targetPkg) {
        MediaSessionManager msm = null;
        MediaController single;
        int state;
        Context ctx = context;
        if (ctx == null) {
            try {
                Application app = AndroidAppHelper.currentApplication();
                if (app != null) {
                    ctx = app.getApplicationContext();
                }
            } catch (Throwable th) {
            }
        }
        if (ctx == null) {
            return null;
        }
        try {
            msm = (MediaSessionManager) ctx.getSystemService("media_session");
        } catch (Throwable th2) {
        }
        if (msm == null) {
            return null;
        }
        List<MediaController> controllers = null;
        try {
            controllers = msm.getActiveSessions(null);
        } catch (Throwable th3) {
        }
        if (controllers == null || controllers.isEmpty()) {
            try {
                controllers = msm.getActiveSessions(new ComponentName(ctx, NotificationListenerService.class));
            } catch (Throwable th5) {
            }
        }
        if (controllers != null && !controllers.isEmpty()) {
            String basePkg = (targetPkg == null || !targetPkg.contains(":")) ? targetPkg : targetPkg.substring(0, targetPkg.indexOf(":"));
            String lowerTarget = targetPkg != null ? targetPkg.toLowerCase(Locale.ROOT) : null;
            String lowerBase = basePkg != null ? basePkg.toLowerCase(Locale.ROOT) : null;
            for (MediaController mc : controllers) {
                if (mc != null && mc.getPackageName() != null && lowerTarget != null && lowerTarget.equalsIgnoreCase(mc.getPackageName())) {
                    return mc;
                }
            }
            if (lowerBase != null) {
                for (MediaController mc2 : controllers) {
                    if (mc2 != null && mc2.getPackageName() != null && lowerBase.equalsIgnoreCase(mc2.getPackageName())) {
                        return mc2;
                    }
                }
            }
            if (lowerBase != null) {
                for (MediaController mc3 : controllers) {
                    if (mc3 != null && mc3.getPackageName() != null) {
                        String mcPkg = mc3.getPackageName().toLowerCase(Locale.ROOT);
                        if (!mcPkg.contains(lowerBase) && !lowerBase.contains(mcPkg)) {
                            if (mc3.getTag() != null) {
                                String tag = mc3.getTag().toLowerCase(Locale.ROOT);
                                if (tag.contains(lowerBase) || lowerBase.contains(tag)) {
                                    return mc3;
                                }
                            } else {
                                continue;
                            }
                        }
                        return mc3;
                    }
                }
            }
            for (MediaController mc4 : controllers) {
                if (mc4 != null && mc4.getPackageName() != null && !isMusicBlacklisted(mc4.getPackageName(), mc4.getPackageName()) && mc4.getPlaybackState() != null && (((state = mc4.getPlaybackState().getState()) == 3 || state == 6) && (sAllowAll || isAllowedMusicPackage(ctx, mc4.getPackageName()) || (targetPkg != null && isAllowedMusicPackage(ctx, targetPkg))))) {
                    return mc4;
                }
            }
            if (controllers.size() == 1 && (single = controllers.get(0)) != null && single.getPackageName() != null && !isMusicBlacklisted(single.getPackageName(), single.getPackageName())) {
                if (!sAllowAll) {
                    if (isAllowedMusicPackage(ctx, single.getPackageName())) {
                    }
                }
                return single;
            }
            return null;
        }
        return null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void ensureAllPackagesInList(List list) {
        if (list == null) {
            return;
        }
        for (String pkg : sAllowedPackages) {
            if (!list.contains(pkg)) {
                list.add(pkg);
            }
        }
    }

    /** Adds a package to the live whitelist and to the persistent runtime set. */
    static void rememberAllowed(String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return;
        }
        sAllowedPackages.add(pkg);
        sRuntimePackages.add(pkg);
    }

    private static void reloadConfigIfNeeded(Context context) {
        String[] split;
        String[] split2;
        long now = SystemClock.elapsedRealtime();
        if (now - sLastConfigCheck < 2000) {
            return;
        }
        sLastConfigCheck = now;
        Bundle bundle = NeOriginConfig.getConfig(context);
        if (bundle == null || bundle == sLastAppliedBundle) {
            return;
        }
        sLastAppliedBundle = bundle;
        if (bundle != null) {
            sIslandEnabled = bundle.getBoolean("island_enabled", true);
            sAllowAll = bundle.getBoolean("island_allow_all", true);
            sAllowLockscreen = bundle.getBoolean("island_allow_lockscreen", true);
            Set<String> newBlacklist = new HashSet<>();
            String blacklist = bundle.getString("island_music_blacklist", "");
            if (blacklist != null && !blacklist.trim().isEmpty()) {
                for (String p : blacklist.split("[,;\\s\\n\\r]+")) {
                    String clean = p.trim().replaceAll("^[\"']+|[\"']+$", "").toLowerCase(Locale.ROOT);
                    if (!clean.isEmpty()) {
                        newBlacklist.add(clean);
                    }
                }
            }
            HashSet<String> hashSet = new HashSet();
            String custom = bundle.getString("island_custom_packages", "");
            if (custom != null && !custom.trim().isEmpty()) {
                for (String p2 : custom.split("[,;\\s\\n\\r]+")) {
                    String clean2 = p2.trim().replaceAll("^[\"']+|[\"']+$", "");
                    if (!clean2.isEmpty()) {
                        hashSet.add(clean2);
                    }
                }
            }
            Set<String> newAllowed = new HashSet<>();
            if (sAllowAll) {
                newAllowed.addAll(NeOriginConfig.getDefaultPlayersSet());
            }
            ArrayList<String> list = bundle.getStringArrayList("island_enabled_packages");
            if (list != null) {
                newAllowed.addAll(list);
            }
            newAllowed.addAll(hashSet);
            sBlacklistedPackages.clear();
            sBlacklistedPackages.addAll(newBlacklist);
            sCustomPackages.clear();
            sCustomPackages.addAll(hashSet);
            sAllowedPackages.clear();
            sAllowedPackages.addAll(newAllowed);
            sAllowedPackages.addAll(sRuntimePackages);
            // A package the user later blacklisted must not stay whitelisted just because it was
            // discovered at runtime earlier in this process.
            sAllowedPackages.removeAll(newBlacklist);
            for (String cp : hashSet) {
                injectPkgIntoVivo(cp);
            }
        }
    }
}
