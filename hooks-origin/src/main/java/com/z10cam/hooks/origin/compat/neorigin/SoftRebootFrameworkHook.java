package com.z10cam.hooks.origin.compat.neorigin;

import com.z10cam.hooks.origin.xcompat.AndroidAppHelper;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Process;
import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;
import com.z10cam.hooks.origin.xcompat.XC_LoadPackage;
/* loaded from: classes2.dex */
public class SoftRebootFrameworkHook {
    public static final String ACTION_SOFT_REBOOT = "com.nefanizzz.neorigin.ACTION_SOFT_REBOOT";
    private static final String TAG = "NeOrigin-SoftReboot";
    private static volatile boolean sRegistered = false;

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            tryRegister(getFrameworkContext());
        } catch (Throwable ignored) {
            // ActivityManagerService may not be ready during early system_server start; fall through to hooks below.
        }
        try {
            Class<?> ams = XposedHelpers.findClassIfExists("com.android.server.am.ActivityManagerService", lpparam.classLoader);
            if (ams != null) {
                XposedBridge.hookAllMethods(ams, "systemReady", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.SoftRebootFrameworkHook.1
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                        try {
                            Context ctx = (Context) XposedHelpers.getObjectField(param.thisObject, "mContext");
                            SoftRebootFrameworkHook.tryRegister(ctx);
                        } catch (Throwable th) {
                        }
                    }
                });
            }
        } catch (Throwable th) {
        }
        try {
            Class<?> pwm = XposedHelpers.findClassIfExists("com.android.server.policy.PhoneWindowManager", lpparam.classLoader);
            if (pwm != null) {
                XposedBridge.hookAllMethods(pwm, "init", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.SoftRebootFrameworkHook.2
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                        try {
                            if (param.args.length > 0 && (param.args[0] instanceof Context)) {
                                SoftRebootFrameworkHook.tryRegister((Context) param.args[0]);
                            }
                        } catch (Throwable th2) {
                        }
                    }
                });
            }
        } catch (Throwable th2) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void tryRegister(Context context) {
        synchronized (SoftRebootFrameworkHook.class) {
            if (sRegistered || context == null) {
                return;
            }
            try {
                IntentFilter filter = new IntentFilter();
                filter.addAction(com.z10cam.core.model.Z10CamConstants.ACTION_SOFT_REBOOT);
                filter.addAction("com.nefanizzz.neorigin.ACTION_SOFT_REBOOT");
                BroadcastReceiver receiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        XposedBridge.log("Z10Vip-SoftReboot: Received fallback ACTION_SOFT_REBOOT in system_server");
                        new Thread(() -> {
                            try {
                                Thread.sleep(120L);
                            } catch (Throwable ignored) {
                            }
                            try {
                                Class<?> sp = Class.forName("android.os.SystemProperties");
                                sp.getMethod("set", String.class, String.class).invoke(null, "ctl.restart", "zygote");
                                Thread.sleep(1500L);
                            } catch (Throwable ignored) {
                            }
                            Process.killProcess(Process.myPid());
                            System.exit(0);
                        }, "Z10Vip-SysSoftReboot").start();
                    }
                };
                if (Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(receiver, filter, "android.permission.REBOOT", null, Context.RECEIVER_EXPORTED);
                } else {
                    context.registerReceiver(receiver, filter, "android.permission.REBOOT", null);
                }
                sRegistered = true;
                XposedBridge.log("NeOrigin-SoftReboot: Successfully registered ACTION_SOFT_REBOOT receiver in system_server");
            } catch (Throwable t) {
                XposedBridge.log("NeOrigin-SoftReboot: Deferred receiver registration: " + t.getMessage());
            }
        }
    }

    private static Context getFrameworkContext() {
        try {
            Class<?> at = XposedHelpers.findClass("android.app.ActivityThread", (ClassLoader) null);
            Object cur = XposedHelpers.callStaticMethod(at, "currentActivityThread", new Object[0]);
            Context c = (Context) XposedHelpers.callMethod(cur, "getSystemContext", new Object[0]);
            if (c != null) {
                return c;
            }
        } catch (Throwable th) {
        }
        try {
            return AndroidAppHelper.currentApplication();
        } catch (Throwable th2) {
            return null;
        }
    }
}
