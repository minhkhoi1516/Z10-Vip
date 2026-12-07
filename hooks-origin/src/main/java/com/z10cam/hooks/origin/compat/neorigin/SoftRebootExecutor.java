package com.z10cam.hooks.origin.compat.neorigin;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import com.z10cam.core.model.Z10CamConstants;
import com.z10cam.core.util.RootToolkit;
import com.z10cam.hooks.origin.xcompat.AndroidAppHelper;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import java.util.concurrent.TimeUnit;

/**
 * KernelSU / SukiSU / APatch Manager-grade Soft Reboot executor for PowerMenu++.
 *
 * Execution priority (stops immediately on first success, never shallowly crashes system_server first):
 * 1. Direct root shell (`su -c`) running detached `ksud soft-reboot` -> `apd soft-reboot` -> `stop; sleep 2; start`.
 * 2. UID-verified ContentProvider bridge to `com.arya.z10suite` (which already holds KSU/SukiSU root permission
 *    even when SystemUI uid=1000 is not in the root allowlist).
 * 3. Non-root fallback: framework `ACTION_SOFT_REBOOT` broadcast (`ctl.restart zygote` first, never shallow screen reset).
 */
public class SoftRebootExecutor {
    public static final String ACTION_SOFT_REBOOT = Z10CamConstants.ACTION_SOFT_REBOOT;

    public static void executeSoftReboot() {
        executeSoftReboot(null);
    }

    public static void executeSoftReboot(final Context ctx) {
        new Thread(() -> {
            Context context = ctx;
            if (context == null) {
                try {
                    context = AndroidAppHelper.currentApplication();
                } catch (Throwable ignored) {
                }
            }

            // Tier 1: Direct root `ksud soft-reboot` / `apd soft-reboot` / `stop; sleep 2; start`
            if (tryDirectKsuSoftReboot()) {
                XposedBridge.log("Z10Vip-SoftReboot: Triggered genuine KSU/SukiSU soft-reboot directly via su");
                return;
            }

            // Tier 2: Bridge via Z10 Vip app's already-granted KSU/SukiSU root (verified to SYSTEM_UID / SystemUI)
            if (context != null && tryBridgeViaZ10Vip(context)) {
                XposedBridge.log("Z10Vip-SoftReboot: Triggered genuine KSU/SukiSU soft-reboot via Z10 Vip root bridge");
                return;
            }

            // Tier 3: Last-resort fallback via system_server framework receiver (ctl.restart zygote)
            if (context != null) {
                try {
                    Intent intent = new Intent(ACTION_SOFT_REBOOT);
                    intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
                    context.sendBroadcast(intent);
                    XposedBridge.log("Z10Vip-SoftReboot: Root unavailable from SystemUI, broadcasted ACTION_SOFT_REBOOT fallback");
                    return;
                } catch (Throwable t) {
                    XposedBridge.log("Z10Vip-SoftReboot: Broadcast fallback failed: " + t);
                }
            }

            try {
                Process p = new ProcessBuilder("/system/bin/sh", "-c", "setprop ctl.restart zygote").start();
                p.waitFor(5, TimeUnit.SECONDS);
            } catch (Throwable ignored) {
            }
        }, "Z10Vip-SoftReboot").start();
    }

    private static boolean tryDirectKsuSoftReboot() {
        try {
            Process p = new ProcessBuilder("su", "-c", RootToolkit.KSU_SOFT_REBOOT_SHELL).start();
            boolean finished = p.waitFor(10, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean tryBridgeViaZ10Vip(Context context) {
        try {
            Uri uri = Uri.parse("content://" + Z10CamConstants.TELEMETRY_AUTHORITY);
            Bundle res = context.getContentResolver().call(
                uri,
                Z10CamConstants.TELEMETRY_METHOD_SOFT_REBOOT,
                null,
                null
            );
            return res != null && res.getBoolean("ok", false);
        } catch (Throwable t) {
            XposedBridge.log("Z10Vip-SoftReboot: Z10 Vip bridge call failed: " + t.getMessage());
            return false;
        }
    }
}
