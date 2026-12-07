package com.z10cam.hooks.origin.compat.neorigin;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.RectF;
import android.os.Bundle;
import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;
import com.z10cam.hooks.origin.xcompat.XC_LoadPackage;
import java.lang.reflect.Array;
import java.util.Collections;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
/* loaded from: classes2.dex */
public class LauncherIslandHook {
    private static final String ACTION_DOWNLOAD_STATE = "com.nefanizzz.neorigin.ACTION_DOWNLOAD_STATE";
    private static final String ACTION_MUSIC_STATE = "com.nefanizzz.neorigin.ACTION_MUSIC_STATE";
    private static final String TAG = "NeOrigin-LauncherIsland";
    private static final Set<String> sActiveDownloadingPackages = Collections.newSetFromMap(new ConcurrentHashMap());
    private static volatile String sActiveMusicPackage = null;
    private static volatile Context sContext = null;
    private static volatile boolean sReceiverRegistered = false;

    static /* synthetic */ boolean access$300() {
        return isExitAnimEnabled();
    }

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.bbk.launcher2".equals(lpparam.packageName)) {
            return;
        }
        XposedBridge.log("NeOrigin-LauncherIsland: Hooking BBKLauncher2 for Island Exit Animations");
        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.LauncherIslandHook.1
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    Context unused = LauncherIslandHook.sContext = (Context) param.thisObject;
                    LauncherIslandHook.registerDownloadReceiver(LauncherIslandHook.sContext);
                }
            }});
        } catch (Throwable th) {
        }
        hookVivoIslandController(lpparam.classLoader);
        hookGestureProcessor(lpparam.classLoader);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void registerDownloadReceiver(Context context) {
        synchronized (LauncherIslandHook.class) {
            if (sReceiverRegistered || context == null) {
                return;
            }
            IntentFilter filter = new IntentFilter(ACTION_DOWNLOAD_STATE);
            filter.addAction(ACTION_MUSIC_STATE);
            BroadcastReceiver receiver = new BroadcastReceiver() { // from class: com.nefanizzz.neorigin.core.hooks.LauncherIslandHook.2
                @Override // android.content.BroadcastReceiver
                public void onReceive(Context ctx, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    String action = intent.getAction();
                    String pkg = intent.getStringExtra("package");
                    boolean active = intent.getBooleanExtra("active", false);
                    if (pkg == null || pkg.isEmpty()) {
                        return;
                    }
                    if (ACTION_MUSIC_STATE.equals(action)) {
                        if (active) {
                            LauncherIslandHook.sActiveMusicPackage = pkg;
                        } else if (pkg.equals(LauncherIslandHook.sActiveMusicPackage)) {
                            LauncherIslandHook.sActiveMusicPackage = null;
                        }
                        return;
                    }
                    if (active) {
                        LauncherIslandHook.sActiveDownloadingPackages.add(pkg);
                    } else {
                        LauncherIslandHook.sActiveDownloadingPackages.remove(pkg);
                    }
                }
            };
            context.registerReceiver(receiver, filter, 2);
            sReceiverRegistered = true;
            XposedBridge.log("NeOrigin-LauncherIsland: Successfully registered download state receiver in Launcher!");
        }
    }

    private static void hookVivoIslandController(ClassLoader cl) {
        try {
            Class<?> controllerCls = XposedHelpers.findClassIfExists("com.android.quickstep.sysytemui.VivoIslandController", cl);
            if (controllerCls == null) {
                XposedBridge.log("NeOrigin-LauncherIsland: VivoIslandController not found");
                return;
            }
            XposedBridge.hookAllConstructors(controllerCls, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.LauncherIslandHook.4
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    if (param.args != null && param.args.length > 0 && (param.args[0] instanceof Context)) {
                        Context c = (Context) param.args[0];
                        Context app = c.getApplicationContext();
                        LauncherIslandHook.sContext = app != null ? app : c;
                        LauncherIslandHook.registerDownloadReceiver(LauncherIslandHook.sContext);
                    }
                }
            });
            XposedBridge.hookAllMethods(controllerCls, "checkPackageNameEquity", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.LauncherIslandHook.5
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    if (LauncherIslandHook.access$300()) {
                        Object targets = (param.args == null || param.args.length <= 0) ? null : param.args[0];
                        if (targets != null && LauncherIslandHook.isAnyTargetDownloading(targets)) {
                            param.setResult(true);
                        } else if (param.args != null && param.args.length > 1 && (param.args[1] instanceof String)) {
                            String pkg = (String) param.args[1];
                            if (LauncherIslandHook.isActiveIslandPackage(pkg)) {
                                param.setResult(true);
                            }
                        }
                    }
                }
            });
            Class<?> innerCls = XposedHelpers.findClassIfExists("com.android.quickstep.sysytemui.VivoIslandController$1", cl);
            if (innerCls != null) {
                XposedBridge.hookAllMethods(innerCls, "isIslandAnima", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.LauncherIslandHook.6
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        Object[] objArr;
                        if (LauncherIslandHook.access$300()) {
                            if (param.args != null && param.args.length > 0 && (param.args[0] instanceof String)) {
                                String pkg = (String) param.args[0];
                                if (LauncherIslandHook.isActiveIslandPackage(pkg)) {
                                    LauncherIslandHook.ensureCurrentPackageSet(param.thisObject, pkg);
                                    param.setResult(true);
                                    return;
                                }
                            }
                            if (param.args != null) {
                                for (Object arg : param.args) {
                                    if (arg != null && arg.getClass().isArray() && LauncherIslandHook.isAnyTargetDownloading(arg)) {
                                        param.setResult(true);
                                        return;
                                    }
                                }
                            }
                        }
                    }
                });
                XposedBridge.hookAllMethods(innerCls, "isIslandAnima2", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.LauncherIslandHook.7
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        Object[] objArr;
                        if (LauncherIslandHook.access$300() && param.args != null) {
                            for (Object arg : param.args) {
                                if (arg != null && arg.getClass().isArray() && LauncherIslandHook.isAnyTargetDownloading(arg)) {
                                    param.setResult(true);
                                    return;
                                }
                            }
                        }
                    }
                });
                XposedBridge.hookAllMethods(innerCls, "isIslandExist", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.LauncherIslandHook.8
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        if (LauncherIslandHook.access$300() && LauncherIslandHook.hasAnyActiveIslandPackage()) {
                            param.setResult(true);
                        }
                    }
                });
            }
            XposedBridge.log("NeOrigin-LauncherIsland: Successfully hooked VivoIslandController!");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-LauncherIsland: Failed hooking VivoIslandController: " + t);
        }
    }

    private static void hookGestureProcessor(ClassLoader cl) {
        try {
            Class<?> processorCls = XposedHelpers.findClassIfExists("com.android.quickstep.gesture.otheractivity.VivoOtherActivityGestureProcessor", cl);
            if (processorCls == null) {
                return;
            }
            XposedBridge.hookAllMethods(processorCls, "resetForToHomeFinished", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.LauncherIslandHook.9
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    LauncherIslandHook.checkAndSetReturnToIsland(param.thisObject);
                }
            });
            XposedBridge.hookAllMethods(processorCls, "setSfAppToHomeAnimListener", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.LauncherIslandHook.10
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    LauncherIslandHook.checkAndSetReturnToIsland(param.thisObject);
                }
            });
            XposedBridge.log("NeOrigin-LauncherIsland: Successfully hooked VivoOtherActivityGestureProcessor!");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-LauncherIsland: Failed hooking VivoOtherActivityGestureProcessor: " + t);
        }
    }

    private static boolean hasAnyActiveIslandPackage() {
        return !sActiveDownloadingPackages.isEmpty() || sActiveMusicPackage != null;
    }

    private static boolean isActiveIslandPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return false;
        }
        String musicPkg = sActiveMusicPackage;
        if (musicPkg != null && (pkg.equals(musicPkg) || pkg.contains(musicPkg))) {
            return true;
        }
        return sActiveDownloadingPackages.contains(pkg);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void checkAndSetReturnToIsland(Object processor) {
        if (!isExitAnimEnabled() || !hasAnyActiveIslandPackage() || processor == null) {
            return;
        }
        try {
            Object taskInfo = XposedHelpers.getObjectField(processor, "mRunningTaskInfo");
            if (taskInfo != null) {
                Object realAct = XposedHelpers.getObjectField(taskInfo, "realActivity");
                String pkg = realAct != null ? realAct.toString() : null;
                if (pkg == null) {
                    Object baseAct = XposedHelpers.getObjectField(taskInfo, "baseActivity");
                    pkg = baseAct != null ? baseAct.toString() : null;
                }
                if (pkg != null) {
                    String musicPkg = sActiveMusicPackage;
                    if (musicPkg != null && pkg.contains(musicPkg)) {
                        XposedHelpers.setBooleanField(processor, "mIsReturnToIsland", true);
                        return;
                    }
                    for (String dlPkg : sActiveDownloadingPackages) {
                        if (pkg.contains(dlPkg)) {
                            XposedHelpers.setBooleanField(processor, "mIsReturnToIsland", true);
                            return;
                        }
                    }
                }
                return;
            }
            XposedHelpers.setBooleanField(processor, "mIsReturnToIsland", true);
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static boolean isAnyTargetDownloading(Object targetArray) {
        if (targetArray == null || !targetArray.getClass().isArray()) {
            return false;
        }
        try {
            int length = Array.getLength(targetArray);
            for (int i = 0; i < length; i++) {
                Object target = Array.get(targetArray, i);
                if (target != null) {
                    String pkg = null;
                    try {
                        pkg = (String) XposedHelpers.getObjectField(target, "packageName");
                    } catch (Throwable th) {
                    }
                    if (pkg == null) {
                        try {
                            Object comp = XposedHelpers.getObjectField(target, "component");
                            if (comp != null) {
                                pkg = comp.toString();
                            }
                        } catch (Throwable th2) {
                        }
                    }
                    if (pkg != null) {
                        String musicPkg = sActiveMusicPackage;
                        if (musicPkg != null && pkg.contains(musicPkg)) {
                            return true;
                        }
                        for (String dlPkg : sActiveDownloadingPackages) {
                            if (pkg.contains(dlPkg)) {
                                return true;
                            }
                        }
                        continue;
                    } else {
                        continue;
                    }
                }
            }
        } catch (Throwable th3) {
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void ensureCurrentPackageSet(Object innerObj, String pkg) {
        try {
            Object controller = XposedHelpers.getObjectField(innerObj, "this$0");
            if (controller != null) {
                XposedHelpers.setObjectField(controller, "mCurrentPackageName", pkg);
                RectF rect = (RectF) XposedHelpers.getObjectField(controller, "mIslandRectF");
                if (rect == null || rect.isEmpty()) {
                    RectF defaultRect = new RectF(400.0f, 30.0f, 680.0f, 120.0f);
                    XposedHelpers.setObjectField(controller, "mIslandRectF", defaultRect);
                }
            }
        } catch (Throwable th) {
        }
    }

    private static boolean isExitAnimEnabled() {
        Bundle config = NeOriginConfig.getConfig(sContext);
        boolean islandMaster = config == null || config.getBoolean("island_enabled", true);
        if (islandMaster) {
            return config == null || config.getBoolean("island_download_exit_anim", true);
        }
        return false;
    }
}
