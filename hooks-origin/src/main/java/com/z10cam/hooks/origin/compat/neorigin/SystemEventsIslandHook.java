package com.z10cam.hooks.origin.compat.neorigin;

import android.app.AppOpsManager;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Icon;
import android.hardware.camera2.CameraManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;
import com.z10cam.hooks.origin.xcompat.AndroidAppHelper;
import com.z10cam.hooks.origin.xcompat.XC_LoadPackage;
import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;
import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.regex.Pattern;

/**
 * Exact 1:1 port of NeOrigin SystemEventsIslandHook.
 */
public class SystemEventsIslandHook {
    private static final String ACTION_COPY_OTP = "com.nefanizzz.neorigin.ACTION_COPY_OTP";
    private static final String ACTION_SHOW_LSPOSED_ISLAND = "com.nefanizzz.neorigin.ACTION_SHOW_LSPOSED_ISLAND";
    private static final String ACTION_TOGGLE_FLASHLIGHT = "com.nefanizzz.neorigin.ACTION_TOGGLE_FLASHLIGHT";
    private static final String CHANNEL_ID = "neorigin_system_island_channel";
    private static final String EXTRA_LSPOSED_INTENT = "extra_lsposed_intent";
    private static final String EXTRA_LSPOSED_TEXT = "extra_lsposed_text";
    private static final String EXTRA_OTP_CODE = "extra_otp_code";
    private static final int NOTIF_ID_BLUETOOTH = 8803;
    private static final int NOTIF_ID_CHARGING = 8802;
    private static final int NOTIF_ID_FLASHLIGHT = 8801;
    private static final int NOTIF_ID_LSPOSED = 8804;
    private static final int NOTIF_ID_PRIVACY = 8805;
    private static volatile boolean sPrivacyRegistered = false;
    private static volatile boolean sMicActive = false;
    private static volatile boolean sCamActive = false;
    private static volatile Context sContext = null;
    private static volatile NotificationManager sNotificationManager = null;
    private static volatile Object sFlashlightController = null;
    private static volatile boolean sFlashlightOn = false;
    private static volatile boolean sReceiverRegistered = false;
    private static volatile boolean sAppHooked = false;
    private static volatile boolean sIslandClickHooked = false;
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static volatile long sBtGraceUntil = 0L;
    private static volatile long sLastLsposedTime = 0L;
    private static volatile String sLastLsposedText = null;

    private static boolean isBtStartupGrace() {
        return SystemClock.elapsedRealtime() < sBtGraceUntil;
    }

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName) && !"com.vivo.systemuiplugin".equals(lpparam.packageName)) {
            return;
        }
        sBtGraceUntil = SystemClock.elapsedRealtime() + 10000L;
        hookFlashlight(lpparam);
        hookIslandClicks(lpparam);
        hookBluetoothDirectly(lpparam);
        if (!sAppHooked) {
            sAppHooked = true;
            try {
                XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        Application app = (Application) param.thisObject;
                        initContext(app);
                    }
                });
            } catch (Throwable th) {
            }
        }
        try {
            Application app = AndroidAppHelper.currentApplication();
            if (app != null) {
                initContext(app);
            }
        } catch (Throwable th2) {
        }
    }

    private static synchronized void initContext(Context context) {
        if (sContext == null && context != null) {
            sContext = context.getApplicationContext();
            sNotificationManager = (NotificationManager) sContext.getSystemService("notification");
            if (sNotificationManager != null) {
                NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Dynamic Island Events", NotificationManager.IMPORTANCE_LOW);
                channel.enableVibration(false);
                channel.setSound(null, null);
                channel.setShowBadge(false);
                sNotificationManager.createNotificationChannel(channel);
            }
            registerReceivers();
            registerPrivacyWatcher();
        }
    }

    private static void registerReceivers() {
        if (sReceiverRegistered || sContext == null) {
            return;
        }
        sReceiverRegistered = true;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            private int mLastPlugged = -1;

            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent != null ? intent.getAction() : null;
                if (action == null) {
                    return;
                }
                Bundle config = NeOriginConfig.getConfig(context);
                boolean islandMaster = config == null || config.getBoolean("island_enabled", true);
                if (ACTION_TOGGLE_FLASHLIGHT.equals(action)) {
                    toggleFlashlightOff();
                } else if (ACTION_SHOW_LSPOSED_ISLAND.equals(action)) {
                    boolean enabled = islandMaster && (config == null || config.getBoolean("island_lsposed_enabled", true));
                    if (enabled) {
                        PendingIntent pi = intent.getParcelableExtra(EXTRA_LSPOSED_INTENT);
                        showLsposedIsland(intent.getStringExtra(EXTRA_LSPOSED_TEXT), pi);
                    }
                } else if (ACTION_COPY_OTP.equals(action)) {
                    String code = intent.getStringExtra(EXTRA_OTP_CODE);
                    if (code != null) {
                        copyToClipboard(context, code);
                    }
                } else if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
                    boolean enabled = islandMaster && (config == null || config.getBoolean("island_charging_enabled", true));
                    if (enabled) {
                        showChargingIsland(context, intent);
                    }
                } else if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                    int plugged = intent.getIntExtra("plugged", 0);
                    if (plugged > 0 && this.mLastPlugged == 0) {
                        boolean enabled = islandMaster && (config == null || config.getBoolean("island_charging_enabled", true));
                        if (enabled) {
                            showChargingIsland(context, intent);
                        }
                    }
                    this.mLastPlugged = plugged;
                } else if ("android.bluetooth.device.action.ACL_CONNECTED".equals(action)
                        || "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED".equals(action)
                        || "android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED".equals(action)
                        || "android.bluetooth.adapter.action.CONNECTION_STATE_CHANGED".equals(action)
                        || "android.bluetooth.device.extra.BATTERY_LEVEL".equals(action)
                        || "com.android.bluetooth.btservice.action.BATTERY_LEVEL_CHANGED".equals(action)
                        || "android.bluetooth.headset.action.VENDOR_SPECIFIC_HEADSET_EVENT".equals(action)) {
                    if (islandMaster && (config == null || config.getBoolean("island_bluetooth_enabled", true)) && !isBtStartupGrace()) {
                        int state = intent.getIntExtra("android.bluetooth.profile.extra.STATE", -1);
                        if ("android.bluetooth.device.action.ACL_CONNECTED".equals(action) || state == 2) {
                            showBluetoothIsland(context, intent);
                        }
                    }
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction("android.bluetooth.device.action.ACL_CONNECTED");
        filter.addAction("android.bluetooth.device.action.ACL_DISCONNECTED");
        filter.addAction("android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED");
        filter.addAction("android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED");
        filter.addAction("android.bluetooth.adapter.action.CONNECTION_STATE_CHANGED");
        filter.addAction("android.bluetooth.device.extra.BATTERY_LEVEL");
        filter.addAction("com.android.bluetooth.btservice.action.BATTERY_LEVEL_CHANGED");
        filter.addAction("android.bluetooth.headset.action.VENDOR_SPECIFIC_HEADSET_EVENT");
        filter.addAction(ACTION_TOGGLE_FLASHLIGHT);
        filter.addAction(ACTION_COPY_OTP);
        filter.addAction(ACTION_SHOW_LSPOSED_ISLAND);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                sContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                sContext.registerReceiver(receiver, filter);
            }
            XposedBridge.log("NeOrigin-SystemEventsIsland: Successfully registered system event receivers");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SystemEventsIsland: Error registering broadcast receiver: " + t);
        }
    }

    private static void hookFlashlight(XC_LoadPackage.LoadPackageParam lpparam) {
        String[] controllerClasses = {
            "com.vivo.systemuiplugin.android.systemui.statusbar.policy.FlashlightControllerImpl",
            "com.vivo.systemuiplugin.systemui.statusbar.policy.VivoFlashlightControllerImpl",
            "com.android.systemui.statusbar.policy.FlashlightControllerImpl"
        };
        for (String clsName : controllerClasses) {
            Class<?> cls = XposedHelpers.findClassIfExists(clsName, lpparam.classLoader);
            if (cls != null) {
                hookFlashlightClass(cls);
            }
        }
    }

    private static synchronized void hookFlashlightClass(Class<?> cls) {
        try {
            XposedBridge.hookAllMethods(cls, "dispatchModeChanged", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    sFlashlightController = param.thisObject;
                    boolean enabled = (Boolean) param.args[0];
                    sFlashlightOn = enabled;
                    Context ctx = sContext;
                    if (ctx == null && param.thisObject != null) {
                        try {
                            ctx = (Context) XposedHelpers.getObjectField(param.thisObject, "mContext");
                        } catch (Throwable th) {
                        }
                    }
                    if (ctx != null) {
                        initContext(ctx);
                    }
                    Bundle config = NeOriginConfig.getConfig(ctx != null ? ctx : sContext);
                    boolean islandMaster = config == null || config.getBoolean("island_enabled", true);
                    boolean islandEnabled = islandMaster && (config == null || config.getBoolean("island_flashlight_enabled", true));
                    if (!enabled || !islandEnabled) {
                        hideFlashlightIsland();
                    } else {
                        showFlashlightIsland();
                    }
                }
            });
            XposedBridge.log("NeOrigin-SystemEventsIsland: Hooked dispatchModeChanged in " + cls.getName());
        } catch (Throwable th) {
        }
    }

    private static void hookIslandClicks(XC_LoadPackage.LoadPackageParam lpparam) {
        if (sIslandClickHooked) {
            return;
        }
        ClassLoader cl = lpparam.classLoader;
        try {
            Class<?> utilsCls = XposedHelpers.findClassIfExists("com.vivo.island.utils.IslandUtils", cl);
            if (utilsCls != null) {
                sIslandClickHooked = true;
                XposedHelpers.findAndHookMethod(utilsCls, "startPendingIntent", Context.class, PendingIntent.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        if (sFlashlightOn) {
                            toggleFlashlightOff();
                            param.setResult(null);
                        }
                    }
                });
            }
        } catch (Throwable th) {
        }
    }

    private static void showFlashlightIsland() {
        if (sNotificationManager == null || sContext == null) {
            return;
        }
        try {
            Icon flashIcon = createColorCircleIcon(-13312, "🔦");
            Intent toggleIntent = new Intent(ACTION_TOGGLE_FLASHLIGHT);
            PendingIntent pi = PendingIntent.getBroadcast(sContext, 100, toggleIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Bundle leftInfo = new Bundle();
            leftInfo.putParcelable("island.superx.leftInfo.icon", flashIcon);
            Bundle rightInfo = new Bundle();
            rightInfo.putCharSequence("island.superx.rightInfo.content", CoreLocale.getFlashlightIslandContent(sContext));
            rightInfo.putParcelable("island.superx.rightInfo.clickResp", pi);
            Bundle islandBundle = new Bundle();
            islandBundle.putInt("island.superx.leftTemplate", 101);
            islandBundle.putInt("island.superx.rightTemplate", 102);
            islandBundle.putParcelable("island.superx.leftInfo", leftInfo);
            islandBundle.putParcelable("island.superx.rightInfo", rightInfo);
            islandBundle.putParcelable("island.superx.clickResp", pi);
            islandBundle.putInt("island.superx.islandClick", 1);
            islandBundle.putBoolean("island.superx.permanent", true);
            islandBundle.putString("island.superx.business", "FLASHLIGHT");
            Notification.Builder nb = new Notification.Builder(sContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle(CoreLocale.getFlashlightTitle(sContext))
                .setContentText(CoreLocale.getFlashlightDesc(sContext))
                .setContentIntent(pi)
                .setOngoing(true);
            Bundle extras = nb.getExtras();
            extras.putParcelable("notification.superx.island", islandBundle);
            extras.putInt("notification.superx.displays", 272);
            extras.putBoolean("neorigin.synthetic.island", true);
            sNotificationManager.notify("neorigin_island", NOTIF_ID_FLASHLIGHT, nb.build());
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SystemEventsIsland: Error showFlashlightIsland: " + t);
        }
    }

    private static void hideFlashlightIsland() {
        if (sNotificationManager != null) {
            try {
                sNotificationManager.cancel("neorigin_island", NOTIF_ID_FLASHLIGHT);
            } catch (Throwable th) {
            }
        }
    }

    public static void hookLsposedFramework(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            Class<?> nms = XposedHelpers.findClassIfExists("com.android.server.notification.NotificationManagerService", lpparam.classLoader);
            if (nms == null) {
                return;
            }
            XposedBridge.hookAllMethods(nms, "enqueueNotificationInternal", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Notification notif = null;
                        for (Object o : param.args) {
                            if (o instanceof Notification) {
                                notif = (Notification) o;
                                break;
                            }
                        }
                        if (notif == null) {
                            return;
                        }
                        String channel = null;
                        try {
                            channel = notif.getChannelId();
                        } catch (Throwable th) {
                        }
                        String substName = null;
                        try {
                            if (notif.extras != null) {
                                substName = notif.extras.getString("android.substName");
                            }
                        } catch (Throwable th2) {
                        }
                        boolean isLsposed = (channel != null && channel.toLowerCase().contains("lsposed"))
                                || "LSPosed".equalsIgnoreCase(substName);
                        if (!isLsposed) {
                            return;
                        }
                        if (channel != null && channel.contains("status")) {
                            return;
                        }
                        if ((notif.flags & Notification.FLAG_ONGOING_EVENT) != 0) {
                            return;
                        }
                        CharSequence titleCs = null;
                        CharSequence textCs = null;
                        try {
                            if (notif.extras != null) {
                                titleCs = notif.extras.getCharSequence(Notification.EXTRA_TITLE);
                                textCs = notif.extras.getCharSequence(Notification.EXTRA_TEXT);
                            }
                        } catch (Throwable th3) {
                        }
                        String moduleName = extractModuleName(titleCs, textCs);
                        long now = SystemClock.elapsedRealtime();
                        if (now - sLastLsposedTime < 3000L && moduleName != null && moduleName.equals(sLastLsposedText)) {
                            param.setResult(null);
                            return;
                        }
                        sLastLsposedTime = now;
                        sLastLsposedText = moduleName;
                        Context ctx = getFrameworkContext();
                        if (ctx == null) {
                            return;
                        }
                        Bundle config = NeOriginConfig.getConfig(ctx);
                        boolean islandMaster = config == null || config.getBoolean("island_enabled", true);
                        boolean lsposedEnabled = islandMaster && (config == null || config.getBoolean("island_lsposed_enabled", true));
                        if (!lsposedEnabled) {
                            return;
                        }
                        Intent i = new Intent(ACTION_SHOW_LSPOSED_ISLAND);
                        i.putExtra(EXTRA_LSPOSED_TEXT, moduleName);
                        if (notif.contentIntent != null) {
                            i.putExtra(EXTRA_LSPOSED_INTENT, notif.contentIntent);
                        }
                        i.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
                        ctx.sendBroadcast(i);
                        param.setResult(null);
                    } catch (Throwable th) {
                    }
                }
            });
            XposedBridge.log("NeOrigin-SystemEventsIsland: Hooked NMS for LSPosed module notifications");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SystemEventsIsland: Failed hooking NMS: " + t);
        }
    }

    private static String extractModuleName(CharSequence titleCs, CharSequence textCs) {
        String title = titleCs != null ? titleCs.toString().trim() : "";
        String text = textCs != null ? textCs.toString().trim() : "";
        if (title.isEmpty() && text.isEmpty()) {
            return "";
        }
        String candidate = title;
        String lowerTitle = title.toLowerCase();
        if (lowerTitle.contains("lsposed") || lowerTitle.contains("модуль") || lowerTitle.contains("module")
                || lowerTitle.contains("mô-đun") || lowerTitle.contains("mô đun") || lowerTitle.contains("обновлен")
                || lowerTitle.contains("установлен") || lowerTitle.contains("активирован") || lowerTitle.contains("activated")
                || lowerTitle.contains("kích hoạt") || lowerTitle.contains("cài đặt")) {
            if (title.contains(":")) {
                candidate = title.substring(title.indexOf(":") + 1).trim();
            } else if (!text.isEmpty()) {
                candidate = text;
            }
        }
        if (candidate.contains(":")) {
            candidate = candidate.substring(candidate.indexOf(":") + 1).trim();
        }
        String[] stripPhrases = {
            "не активирован", "не активировано", "активируйте", "нажмите для активации",
            "нажмите, чтобы активировать", "модуль xposed", "xposed модуль", "модуль",
            "tap to activate and configure", "tap to activate", "is not activated",
            "not activated", "xposed module", "module", "chưa được kích hoạt",
            "chưa kích hoạt", "nhấn để kích hoạt và định cấu hình", "nhấn để kích hoạt",
            "mô-đun xposed", "mô đun xposed", "mô-đun", "mô đun", "kích hoạt"
        };
        for (String phrase : stripPhrases) {
            if (candidate.toLowerCase().contains(phrase)) {
                candidate = candidate.replaceAll("(?i)" + Pattern.quote(phrase), "").trim();
            }
        }
        String candidate2 = candidate.replace("«", "").replace("»", "").replace("\"", "").replace("'", "").trim();
        if (candidate2.endsWith(".") || candidate2.endsWith(":")) {
            candidate2 = candidate2.substring(0, candidate2.length() - 1).trim();
        }
        if (candidate2.isEmpty()) {
            return !title.isEmpty() ? title : text;
        }
        return candidate2;
    }

    private static Context getFrameworkContext() {
        try {
            Class<?> at = XposedHelpers.findClass("android.app.ActivityThread", null);
            Object cur = XposedHelpers.callStaticMethod(at, "currentActivityThread");
            Context c = (Context) XposedHelpers.callMethod(cur, "getSystemContext");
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

    private static void showLsposedIsland(String moduleName, PendingIntent contentIntent) {
        if (sNotificationManager == null || sContext == null) {
            return;
        }
        try {
            Icon icon = createColorCircleIcon(-8497214, "🧩");
            String content = CoreLocale.getModuleInstalledText(sContext, moduleName);
            if (content.length() > 28) {
                content = content.substring(0, 27) + "…";
            }
            Bundle leftInfo = new Bundle();
            leftInfo.putParcelable("island.superx.leftInfo.icon", icon);
            Bundle rightInfo = new Bundle();
            rightInfo.putCharSequence("island.superx.rightInfo.content", content);
            Bundle islandBundle = new Bundle();
            islandBundle.putInt("island.superx.leftTemplate", 101);
            islandBundle.putInt("island.superx.rightTemplate", 102);
            islandBundle.putParcelable("island.superx.leftInfo", leftInfo);
            islandBundle.putParcelable("island.superx.rightInfo", rightInfo);
            if (contentIntent != null) {
                islandBundle.putParcelable("island.superx.clickResp", contentIntent);
                islandBundle.putInt("island.superx.islandClick", 1);
            }
            islandBundle.putBoolean("island.superx.permanent", false);
            islandBundle.putInt("island.superx.showTime", 5);
            islandBundle.putString("island.superx.business", "LSPOSED");
            Notification.Builder nb = new Notification.Builder(sContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("LSPosed")
                .setContentText(content)
                .setAutoCancel(true);
            if (contentIntent != null) {
                nb.setContentIntent(contentIntent);
            }
            Bundle extras = nb.getExtras();
            extras.putParcelable("notification.superx.island", islandBundle);
            extras.putInt("notification.superx.displays", 256);
            extras.putBoolean("neorigin.synthetic.island", true);
            sNotificationManager.notify("neorigin_island", NOTIF_ID_LSPOSED, nb.build());
            sHandler.postDelayed(() -> {
                try {
                    if (sNotificationManager != null) {
                        sNotificationManager.cancel("neorigin_island", NOTIF_ID_LSPOSED);
                    }
                } catch (Throwable th) {
                }
            }, 5000L);
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SystemEventsIsland: Error showLsposedIsland: " + t);
        }
    }

    public static void toggleFlashlightOff() {
        sFlashlightOn = false;
        if (sFlashlightController != null) {
            try {
                XposedHelpers.callMethod(sFlashlightController, "setFlashlight", false);
            } catch (Throwable t) {
                XposedBridge.log("NeOrigin-SystemEventsIsland: Error turning flashlight off via controller: " + t);
            }
        }
        if (sContext != null) {
            try {
                CameraManager cm = (CameraManager) sContext.getSystemService("camera");
                if (cm != null) {
                    for (String id : cm.getCameraIdList()) {
                        try {
                            cm.setTorchMode(id, false);
                        } catch (Throwable th) {
                        }
                    }
                }
            } catch (Throwable th2) {
            }
        }
        hideFlashlightIsland();
        if (sContext != null) {
            sHandler.post(() -> Toast.makeText(sContext, CoreLocale.getFlashlightOffToast(sContext), Toast.LENGTH_SHORT).show());
        }
    }

    private static void registerPrivacyWatcher() {
        if (sPrivacyRegistered || sContext == null || Build.VERSION.SDK_INT < 30) {
            return;
        }
        try {
            AppOpsManager aom = (AppOpsManager) sContext.getSystemService("appops");
            if (aom == null) {
                return;
            }
            String[] ops = {"android:record_audio", "android:camera"};
            aom.startWatchingActive(ops, sContext.getMainExecutor(), (op, uid, packageName, active) -> {
                try {
                    if ("android:record_audio".equals(op)) {
                        sMicActive = active;
                    } else if ("android:camera".equals(op)) {
                        sCamActive = active;
                    }
                    Bundle config = NeOriginConfig.getConfig(sContext);
                    boolean islandMaster = config == null || config.getBoolean("island_enabled", true);
                    boolean enabled = islandMaster && (config == null || config.getBoolean("island_privacy_enabled", true));
                    if (!enabled) {
                        hidePrivacyIsland();
                        return;
                    }
                    if (sMicActive || sCamActive) {
                        showPrivacyIsland(sMicActive, sCamActive);
                    } else {
                        hidePrivacyIsland();
                    }
                } catch (Throwable th) {
                }
            });
            sPrivacyRegistered = true;
            XposedBridge.log("NeOrigin-SystemEventsIsland: Privacy appops watcher registered");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SystemEventsIsland: Failed privacy watcher: " + t);
        }
    }

    private static void showPrivacyIsland(boolean mic, boolean cam) {
        if (sNotificationManager == null || sContext == null) {
            return;
        }
        try {
            String text = CoreLocale.getPrivacyText(sContext, mic, cam);
            String emoji = cam ? "📷" : "🎤";
            Icon icon = createColorCircleIcon(-13315175, emoji);
            Bundle leftInfo = new Bundle();
            leftInfo.putParcelable("island.superx.leftInfo.icon", icon);
            Bundle rightInfo = new Bundle();
            rightInfo.putCharSequence("island.superx.rightInfo.content", text);
            Bundle islandBundle = new Bundle();
            islandBundle.putInt("island.superx.leftTemplate", 101);
            islandBundle.putInt("island.superx.rightTemplate", 102);
            islandBundle.putParcelable("island.superx.leftInfo", leftInfo);
            islandBundle.putParcelable("island.superx.rightInfo", rightInfo);
            islandBundle.putBoolean("island.superx.permanent", true);
            islandBundle.putString("island.superx.business", "PRIVACY");
            Notification.Builder nb = new Notification.Builder(sContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("Z10 Vip")
                .setContentText(text)
                .setOngoing(true);
            Bundle extras = nb.getExtras();
            extras.putParcelable("notification.superx.island", islandBundle);
            extras.putInt("notification.superx.displays", 272);
            extras.putBoolean("neorigin.synthetic.island", true);
            sNotificationManager.notify("neorigin_island", NOTIF_ID_PRIVACY, nb.build());
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SystemEventsIsland: Error showPrivacyIsland: " + t);
        }
    }

    private static void hidePrivacyIsland() {
        if (sNotificationManager != null) {
            try {
                sNotificationManager.cancel("neorigin_island", NOTIF_ID_PRIVACY);
            } catch (Throwable th) {
            }
        }
    }

    private static void hookBluetoothDirectly(XC_LoadPackage.LoadPackageParam lpparam) {
        ClassLoader cl = lpparam.classLoader;
        try {
            Class<?> managerCls = XposedHelpers.findClassIfExists("com.android.settingslib.bluetooth.BluetoothEventManager", cl);
            if (managerCls != null) {
                XposedBridge.hookAllMethods(managerCls, "dispatchActiveDeviceChanged", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        if (param.args != null && param.args.length > 0 && param.args[0] != null) {
                            handleCachedBluetoothDevice(param.args[0]);
                        }
                    }
                });
                XposedBridge.hookAllMethods(managerCls, "dispatchDeviceAdded", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        if (param.args != null && param.args.length > 0 && param.args[0] != null) {
                            handleCachedBluetoothDevice(param.args[0]);
                        }
                    }
                });
                XposedBridge.log("NeOrigin-SystemEventsIsland: Hooked BluetoothEventManager successfully");
            }
        } catch (Throwable th) {
        }
        String[] btControllers = {
            "com.android.systemui.statusbar.policy.BluetoothControllerImpl",
            "com.vivo.systemuiplugin.systemui.qs.controllers.impl.VivoBluetoothControllerImpl"
        };
        for (String clsName : btControllers) {
            Class<?> cls = XposedHelpers.findClassIfExists(clsName, cl);
            if (cls != null) {
                try {
                    XposedBridge.hookAllMethods(cls, "onActiveDeviceChanged", new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                            if (param.args != null && param.args.length > 0 && (param.args[0] instanceof BluetoothDevice)) {
                                handleRawBluetoothDevice((BluetoothDevice) param.args[0]);
                            }
                        }
                    });
                } catch (Throwable th2) {
                }
            }
        }
    }

    private static void handleCachedBluetoothDevice(Object cachedDevice) {
        if (cachedDevice == null || sContext == null) {
            return;
        }
        try {
            Bundle config = NeOriginConfig.getConfig(sContext);
            boolean islandMaster = config == null || config.getBoolean("island_enabled", true);
            if (!islandMaster) {
                return;
            }
            boolean btEnabled = config == null || config.getBoolean("island_bluetooth_enabled", true);
            if (!btEnabled) {
                return;
            }
            String name = (String) XposedHelpers.callMethod(cachedDevice, "getName");
            int battery = -1;
            try {
                battery = (Integer) XposedHelpers.callMethod(cachedDevice, "getBatteryLevel");
            } catch (Throwable th) {
            }
            boolean connected = false;
            try {
                connected = (Boolean) XposedHelpers.callMethod(cachedDevice, "isConnected");
            } catch (Throwable th2) {
            }
            if (connected && !isBtStartupGrace()) {
                showBluetoothIslandDirect(name, battery);
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SystemEventsIsland: Error handleCachedBluetoothDevice: " + t);
        }
    }

    private static void handleRawBluetoothDevice(BluetoothDevice device) {
        if (device == null || sContext == null) {
            return;
        }
        try {
            Bundle config = NeOriginConfig.getConfig(sContext);
            boolean islandMaster = config == null || config.getBoolean("island_enabled", true);
            if (!islandMaster) {
                return;
            }
            boolean btEnabled = config == null || config.getBoolean("island_bluetooth_enabled", true);
            if (!btEnabled || isBtStartupGrace()) {
                return;
            }
            boolean connected = false;
            try {
                Method m = device.getClass().getMethod("isConnected");
                Object res = m.invoke(device);
                if (res instanceof Boolean) {
                    connected = (Boolean) res;
                }
            } catch (Throwable th) {
            }
            if (!connected) {
                return;
            }
            String name = device.getName();
            int battery = -1;
            try {
                Method m2 = device.getClass().getMethod("getBatteryLevel");
                battery = (Integer) m2.invoke(device);
            } catch (Throwable th2) {
            }
            showBluetoothIslandDirect(name, battery);
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SystemEventsIsland: Error handleRawBluetoothDevice: " + t);
        }
    }

    private static void showChargingIsland(Context ctx, Intent batteryIntent) {
        if (sNotificationManager == null || ctx == null) {
            return;
        }
        try {
            int level = batteryIntent.getIntExtra("level", -1);
            int scale = batteryIntent.getIntExtra("scale", 100);
            int percent = (level >= 0 && scale > 0) ? (level * 100) / scale : 75;
            int status = batteryIntent.getIntExtra("status", -1);
            boolean isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
            if (!isCharging) {
                return;
            }
            int chargePlug = batteryIntent.getIntExtra("plugged", -1);
            int color = Color.parseColor("#00E676");
            String title;
            if (chargePlug == BatteryManager.BATTERY_PLUGGED_AC) {
                title = "FlashCharge • " + percent + "%";
                color = Color.parseColor("#00E5FF");
            } else if (chargePlug == BatteryManager.BATTERY_PLUGGED_WIRELESS) {
                title = CoreLocale.getChargingWirelessTitle(ctx, percent);
                color = Color.parseColor("#7C4DFF");
            } else {
                title = CoreLocale.getChargingNormalTitle(ctx, percent);
            }
            Icon boltIcon = createColorCircleIcon(color, "⚡");
            Bundle leftInfo = new Bundle();
            leftInfo.putParcelable("island.superx.leftInfo.icon", boltIcon);
            Bundle rightInfo = new Bundle();
            rightInfo.putInt("island.superx.rightInfo.progressValue", percent);
            rightInfo.putString("island.superx.rightInfo.progressContent", percent + "%");
            rightInfo.putInt("island.superx.rightInfo.progressColor", color);
            rightInfo.putInt("island.superx.rightInfo.progressBgColor", Color.parseColor("#33FFFFFF"));
            rightInfo.putInt("island.superx.rightInfo.progressState", 1);
            Bundle islandBundle = new Bundle();
            islandBundle.putInt("island.superx.leftTemplate", 101);
            islandBundle.putInt("island.superx.rightTemplate", 2);
            islandBundle.putParcelable("island.superx.leftInfo", leftInfo);
            islandBundle.putParcelable("island.superx.rightInfo", rightInfo);
            islandBundle.putBoolean("island.superx.permanent", false);
            islandBundle.putInt("island.superx.showTime", 4);
            islandBundle.putString("island.superx.business", "CHARGING");
            Notification.Builder nb = new Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                .setContentTitle(title)
                .setContentText(CoreLocale.getChargingPercentText(ctx, percent));
            Bundle extras = nb.getExtras();
            extras.putParcelable("notification.superx.island", islandBundle);
            extras.putInt("notification.superx.displays", 272);
            extras.putBoolean("neorigin.synthetic.island", true);
            sNotificationManager.notify("neorigin_island", NOTIF_ID_CHARGING, nb.build());
            sHandler.postDelayed(() -> {
                try {
                    if (sNotificationManager != null) {
                        sNotificationManager.cancel("neorigin_island", NOTIF_ID_CHARGING);
                    }
                } catch (Throwable th) {
                }
            }, 4200L);
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SystemEventsIsland: Error showChargingIsland: " + t);
        }
    }

    private static void showBluetoothIsland(Context ctx, Intent btIntent) {
        if (sNotificationManager == null || ctx == null) {
            return;
        }
        try {
            BluetoothDevice device = btIntent.getParcelableExtra("android.bluetooth.device.extra.DEVICE");
            if (device == null) {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter != null) {
                    Iterator<BluetoothDevice> it = adapter.getBondedDevices().iterator();
                    if (it.hasNext()) {
                        device = it.next();
                    }
                }
            }
            if (device == null) {
                return;
            }
            String devName = device.getName();
            int battery = btIntent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1);
            if (battery < 0) {
                try {
                    Method m = device.getClass().getMethod("getBatteryLevel");
                    battery = (Integer) m.invoke(device);
                } catch (Throwable th) {
                }
            }
            showBluetoothIslandDirect(devName, battery);
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SystemEventsIsland: Error showBluetoothIsland: " + t);
        }
    }

    private static void showBluetoothIslandDirect(String devName, int battery) {
        if (sNotificationManager == null || sContext == null) {
            return;
        }
        try {
            String displayName;
            if (devName == null || devName.trim().isEmpty()) {
                displayName = CoreLocale.getBluetoothDefaultName(sContext);
            } else {
                displayName = devName.trim();
                if (displayName.length() > 8) {
                    displayName = displayName.substring(0, 7) + "…";
                }
            }
            String content = battery >= 0 ? (battery + "%") : "OK";
            int color = Color.parseColor("#2979FF");
            Icon icon = createColorCircleIcon(color, "🎧");
            Bundle leftInfo = new Bundle();
            leftInfo.putParcelable("island.superx.leftInfo.icon", icon);
            Bundle rightInfo = new Bundle();
            if (battery >= 0) {
                rightInfo.putCharSequence("island.superx.rightInfo.content", battery + "%");
                rightInfo.putInt("island.superx.rightInfo.color", color);
            } else {
                rightInfo.putCharSequence("island.superx.rightInfo.content", CoreLocale.getBluetoothConnectedText(sContext));
            }
            Bundle islandBundle = new Bundle();
            islandBundle.putInt("island.superx.leftTemplate", 101);
            islandBundle.putInt("island.superx.rightTemplate", 102);
            islandBundle.putParcelable("island.superx.leftInfo", leftInfo);
            islandBundle.putParcelable("island.superx.rightInfo", rightInfo);
            islandBundle.putBoolean("island.superx.permanent", false);
            islandBundle.putInt("island.superx.showTime", 4);
            islandBundle.putString("island.superx.business", "BLUETOOTH");
            Notification.Builder nb = new Notification.Builder(sContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle(displayName)
                .setContentText(content);
            Bundle extras = nb.getExtras();
            extras.putParcelable("notification.superx.island", islandBundle);
            extras.putInt("notification.superx.displays", 272);
            extras.putBoolean("neorigin.synthetic.island", true);
            sNotificationManager.notify("neorigin_island", NOTIF_ID_BLUETOOTH, nb.build());
            sHandler.postDelayed(() -> {
                try {
                    if (sNotificationManager != null) {
                        sNotificationManager.cancel("neorigin_island", NOTIF_ID_BLUETOOTH);
                    }
                } catch (Throwable th) {
                }
            }, 4200L);
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SystemEventsIsland: Error showBluetoothIslandDirect: " + t);
        }
    }

    public static PendingIntent createClipboardCopyIntent(Context ctx, String code) {
        if (ctx == null || code == null) {
            return null;
        }
        try {
            Intent intent = new Intent(ACTION_COPY_OTP);
            intent.putExtra(EXTRA_OTP_CODE, code);
            return PendingIntent.getBroadcast(ctx, code.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        } catch (Throwable th) {
            return null;
        }
    }

    private static void copyToClipboard(final Context ctx, final String text) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService("clipboard");
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("OTP Code", text));
                sHandler.post(() -> Toast.makeText(ctx, CoreLocale.getOtpCopiedToast(ctx, text), Toast.LENGTH_SHORT).show());
            }
        } catch (Throwable th) {
        }
    }

    private static Icon createColorCircleIcon(int color, String emoji) {
        try {
            Bitmap bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bgPaint.setColor(color);
            canvas.drawCircle(48.0f, 48.0f, 48.0f, bgPaint);
            Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            textPaint.setTextSize(48.0f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            canvas.drawText(emoji, 48.0f, 48.0f - ((fm.top + fm.bottom) / 2.0f), textPaint);
            return Icon.createWithBitmap(bmp);
        } catch (Throwable th) {
            return null;
        }
    }
}
