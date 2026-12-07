package com.z10cam.hooks.origin.compat.neorigin;

import android.app.Application;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import com.z10cam.hooks.origin.xcompat.AndroidAppHelper;
import com.z10cam.hooks.origin.xcompat.XC_LoadPackage;
import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Exact 1:1 port of NeOrigin SuperXNotificationHook.
 */
public class SuperXNotificationHook {
    private static final String CLASS_PLUGIN_NOTIFICATION_LISTENER = "com.vivo.systemuiplugin.systemui.statusbar.notification.PluginNotificationListenerImpl";
    private static final String CLASS_SUPERX_CAPSULE_CONTROLLER = "com.vivo.systemuiplugin.superx.statusbar.SuperXCapsuleDataController";
    private static final Pattern TIMER_PATTERN = Pattern.compile("(\\d{1,2}:\\d{2}(?::\\d{2})?)");
    private static final Pattern OTP_PATTERN = Pattern.compile("(?<!\\d)(\\d{4,8})(?!\\d)");
    private static volatile Context sContext = null;
    private static volatile ClassLoader sClassLoader = null;
    private static final Set<String> sActiveTrackers = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Map<String, CallRecord> sCallRecords = new ConcurrentHashMap<>();
    private static volatile boolean sListenerHooked = false;
    private static volatile boolean sCapsuleControllerHooked = false;

    private static class CallRecord {
        volatile long lastSeen;
        final long startTime;

        CallRecord(long s, long l) {
            this.startTime = s;
            this.lastSeen = l;
        }
    }

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName) && !"com.vivo.systemuiplugin".equals(lpparam.packageName)) {
            return;
        }
        sClassLoader = lpparam.classLoader;
        XposedBridge.log("NeOrigin-SuperXNotification: Initializing SuperX Notification hooks in " + lpparam.packageName);
        try {
            Class<?> listenerCls = XposedHelpers.findClassIfExists(CLASS_PLUGIN_NOTIFICATION_LISTENER, lpparam.classLoader);
            if (listenerCls != null) {
                hookPluginNotificationListener(listenerCls);
            }
        } catch (Throwable th) {
        }
        try {
            Class<?> capsuleCls = XposedHelpers.findClassIfExists(CLASS_SUPERX_CAPSULE_CONTROLLER, lpparam.classLoader);
            if (capsuleCls != null) {
                hookSuperXCapsuleController(capsuleCls);
            }
        } catch (Throwable th2) {
        }
    }

    private static synchronized void hookPluginNotificationListener(Class<?> cls) {
        if (sListenerHooked) {
            return;
        }
        sListenerHooked = true;
        sClassLoader = cls.getClassLoader();
        XposedBridge.hookAllMethods(cls, "onCreate", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                if (param.args != null && param.args.length > 0 && (param.args[0] instanceof Context)) {
                    Context c = (Context) param.args[0];
                    Context app = c.getApplicationContext();
                    sContext = app != null ? app : c;
                } else if (param.args != null && param.args.length > 1 && (param.args[1] instanceof Context)) {
                    Context c = (Context) param.args[1];
                    Context app = c.getApplicationContext();
                    sContext = app != null ? app : c;
                }
            }
        });
        XposedHelpers.findAndHookMethod(cls, "onNotificationPosted", StatusBarNotification.class, NotificationListenerService.RankingMap.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                StatusBarNotification sbn = (StatusBarNotification) param.args[0];
                if (sbn != null) {
                    handleNotificationPosted(sbn);
                }
            }
        });
        XposedHelpers.findAndHookMethod(cls, "onNotificationRemoved", StatusBarNotification.class, NotificationListenerService.RankingMap.class, Integer.TYPE, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                StatusBarNotification sbn = (StatusBarNotification) param.args[0];
                if (sbn != null) {
                    String key = sbn.getKey();
                    String pkg = sbn.getPackageName();
                    CallRecord rec = sCallRecords.get(pkg);
                    if (rec != null) {
                        rec.lastSeen = System.currentTimeMillis();
                    }
                    if (key != null && sActiveTrackers.remove(key)) {
                        postIslandRemoval(key);
                    }
                }
            }
        });
        XposedBridge.log("NeOrigin-SuperXNotification: Hooked PluginNotificationListenerImpl successfully!");
    }

    private static synchronized void hookSuperXCapsuleController(Class<?> cls) {
        if (sCapsuleControllerHooked) {
            return;
        }
        sCapsuleControllerHooked = true;
        sClassLoader = cls.getClassLoader();
        XposedHelpers.findAndHookMethod(cls, "addAtomIslandElementToShow", StatusBarNotification.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                StatusBarNotification sbn = (StatusBarNotification) param.args[0];
                if (sbn != null) {
                    handleNotificationPosted(sbn);
                }
            }
        });
        XposedBridge.log("NeOrigin-SuperXNotification: Hooked SuperXCapsuleDataController successfully!");
    }

    private static void handleNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) {
            return;
        }
        try {
            Notification notif = sbn.getNotification();
            if (notif == null || notif.extras == null) {
                return;
            }
            String pkg = sbn.getPackageName();
            if (pkg == null || pkg.isEmpty()) {
                return;
            }
            if (notif.extras.containsKey("notification.superx.island")
                    && !notif.extras.getBoolean("neorigin.synthetic.island", false)) {
                return;
            }
            if (isMediaNotification(sbn, notif)) {
                String key = sbn.getKey();
                if (key != null && sActiveTrackers.remove(key)) {
                    postIslandRemoval(key);
                }
                return;
            }
            Context ctx = getContext();
            Bundle config = NeOriginConfig.getConfig(ctx);
            boolean islandEnabled = config == null || config.getBoolean("island_enabled", true);
            if (!islandEnabled) {
                return;
            }
            Bundle extras = notif.extras;
            String key = sbn.getKey();
            // Download progress is already handled cleanly by DownloadIslandHook (with blacklist & speed pill)
            if (extras.getBoolean("neorigin.synthetic.island", false)
                    && "DOWNLOAD".equals(extras.getString("notification.superx.scene"))) {
                return;
            }
            if (isSuperXBlacklisted(config, pkg)) {
                return;
            }
            if (handleTimer(ctx, config, sbn, notif, extras, key)) {
                return;
            }
            if (handleCall(ctx, config, sbn, notif, extras, key)) {
                return;
            }
            if (handleNavigation(ctx, config, sbn, notif, extras, key)) {
                return;
            }
            if (handleTaxiDelivery(ctx, config, sbn, notif, extras, key)) {
                return;
            }
            if (handleSmsOtp(ctx, config, sbn, notif, extras, key)) {
                return;
            }
            if (sActiveTrackers.remove(key)) {
                extras.putBoolean("neorigin.synthetic.island", true);
                extras.putInt("notification.superx.displays", 0);
                extras.putParcelable("notification.superx.island", new Bundle());
                postIslandRemoval(key);
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SuperXNotification: Error handling notification: " + t);
        }
    }

    private static boolean isMediaNotification(StatusBarNotification sbn, Notification notif) {
        if (sbn == null || notif == null) {
            return false;
        }
        String pkg = sbn.getPackageName();
        if (pkg != null) {
            String lower = pkg.toLowerCase();
            if (lower.equals("com.vivo.musicwidgetmix") || lower.contains("musicwidgetmix") || lower.contains("spotify")
                    || lower.contains("soundcloud") || lower.contains("deezer") || lower.contains("tidal")
                    || lower.contains("poweramp") || lower.contains("aimp") || lower.contains("youtube.music")
                    || lower.contains("youtube") || lower.contains("morphe") || lower.contains("yandex.music")
                    || lower.contains("zvuk") || lower.contains("apple.android.music") || lower.contains("stellio")
                    || lower.contains("musicolet") || lower.contains("retromusic") || lower.contains("vimusic")
                    || lower.contains("blackhole") || lower.contains("innertune")
                    || NeOriginConfig.getDefaultPlayersSet().contains(pkg)) {
                return true;
            }
        }
        if (Notification.CATEGORY_TRANSPORT.equals(notif.category)) {
            return true;
        }
        if (notif.extras != null) {
            if (notif.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
                return true;
            }
            String template = notif.extras.getString(Notification.EXTRA_TEMPLATE, "");
            if (template != null && template.contains("MediaStyle")) {
                return true;
            }
        }
        if (notif.actions != null && notif.actions.length > 0) {
            for (Notification.Action act : notif.actions) {
                if (act != null && act.title != null) {
                    String title = act.title.toString().toLowerCase();
                    if (title.contains("play") || title.contains("pause") || title.contains("next") || title.contains("prev")
                            || title.contains("воспроиз") || title.contains("пауз")
                            || title.contains("следующ") || title.contains("предыдущ")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean handleDownload(Context ctx, Bundle config, StatusBarNotification sbn, Notification notif, Bundle extras, String key) {
        boolean downloadsEnabled = config == null || config.getBoolean("island_downloads_enabled", true);
        if (!downloadsEnabled) {
            return false;
        }
        String pkg = sbn.getPackageName();
        int max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, -1);
        int progress = extras.getInt(Notification.EXTRA_PROGRESS, -1);
        boolean indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false);
        if (max <= 0 && !indeterminate) {
            return false;
        }
        sActiveTrackers.add(key);
        int percent = 0;
        if (max > 0) {
            percent = Math.min(100, Math.max(0, (int) Math.round((progress * 100.0d) / max)));
        }
        Icon leftIcon = resolveNotificationIcon(ctx, pkg, notif, extras);
        int progressColor = notif.color;
        if (progressColor == 0) {
            if ("com.android.vending".equals(pkg)) {
                progressColor = Color.parseColor("#01875F");
            } else if (pkg.contains("chrome")) {
                progressColor = Color.parseColor("#1A73E8");
            } else if (pkg.contains("firefox")) {
                progressColor = Color.parseColor("#FF7139");
            } else if (pkg.contains("yandex")) {
                progressColor = Color.parseColor("#FF3333");
            } else if (pkg.contains("opera")) {
                progressColor = Color.parseColor("#FF1B2D");
            } else if (pkg.contains("telegram")) {
                progressColor = Color.parseColor("#24A1DE");
            } else {
                progressColor = Color.parseColor("#2979FF");
            }
        }
        boolean paused = isDownloadPaused(notif, extras);
        Bundle leftInfo = new Bundle();
        leftInfo.putParcelable("island.superx.leftInfo.icon", leftIcon);
        leftInfo.putInt("island.superx.leftInfo.generatingStatus", 0);
        Bundle rightInfo = new Bundle();
        rightInfo.putInt("island.superx.rightInfo.progressValue", percent);
        rightInfo.putString("island.superx.rightInfo.progressContent", indeterminate ? "..." : (percent + "%"));
        rightInfo.putInt("island.superx.rightInfo.progressColor", progressColor);
        rightInfo.putInt("island.superx.rightInfo.progressBgColor", Color.parseColor("#33FFFFFF"));
        rightInfo.putInt("island.superx.rightInfo.progressState", paused ? 2 : 1);
        if (notif.contentIntent != null) {
            rightInfo.putParcelable("island.superx.rightInfo.clickResp", notif.contentIntent);
        }
        Bundle islandBundle = new Bundle();
        islandBundle.putInt("island.superx.leftTemplate", 101);
        islandBundle.putInt("island.superx.rightTemplate", 2);
        islandBundle.putParcelable("island.superx.leftInfo", leftInfo);
        islandBundle.putParcelable("island.superx.rightInfo", rightInfo);
        if (notif.contentIntent != null) {
            islandBundle.putParcelable("island.superx.clickResp", notif.contentIntent);
        }
        islandBundle.putInt("island.superx.islandClick", 1);
        islandBundle.putString("island.superx.business", "DOWNLOAD_PROGRESS");
        if (percent < 100) {
            islandBundle.putBoolean("island.superx.permanent", true);
            islandBundle.putBoolean("island.superx.forceShow", true);
        } else {
            rightInfo.putInt("island.superx.rightCommonIconValue", 1);
            islandBundle.putBoolean("island.superx.permanent", false);
            islandBundle.putInt("island.superx.showTime", 3);
            sActiveTrackers.remove(key);
        }
        extras.putParcelable("notification.superx.island", islandBundle);
        extras.putInt("notification.superx.displays", 272);
        extras.putString("notification.superx.scene", "DOWNLOAD");
        extras.putBoolean("neorigin.synthetic.island", true);
        return true;
    }

    private static boolean handleTimer(Context ctx, Bundle config, StatusBarNotification sbn, Notification notif, Bundle extras, String key) {
        boolean enabled = config == null || config.getBoolean("island_timers_enabled", true);
        if (!enabled) {
            return false;
        }
        String pkg = sbn.getPackageName();
        boolean isClockPkg = "com.google.android.deskclock".equals(pkg) || "com.android.bbkclock".equals(pkg)
                || "com.sec.android.app.clockpackage".equals(pkg) || pkg.contains("clock") || pkg.contains("timer");
        boolean isAlarmCategory = Notification.CATEGORY_ALARM.equals(notif.category) || "stopwatch".equals(notif.category);
        boolean hasChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false);
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = extras.getCharSequence(Notification.EXTRA_TEXT);
        String titleStr = title != null ? title.toString().toLowerCase() : "";
        String textStr = text != null ? text.toString().toLowerCase() : "";
        boolean isTimerWord = titleStr.contains("таймер") || titleStr.contains("timer") || titleStr.contains("секундомер")
                || titleStr.contains("stopwatch") || textStr.contains("таймер") || textStr.contains("timer");
        if (!isClockPkg && !isAlarmCategory && !hasChronometer && !isTimerWord) {
            return false;
        }
        String rawTime = text != null ? text.toString() : (title != null ? title.toString() : "00:00");
        Matcher m = TIMER_PATTERN.matcher(rawTime);
        String displayTime = m.find() ? m.group(1) : rawTime;
        if (displayTime.length() > 10) {
            displayTime = displayTime.substring(0, 10);
        }
        sActiveTrackers.add(key);
        Icon icon = resolveNotificationIcon(ctx, pkg, notif, extras);
        Bundle leftInfo = new Bundle();
        leftInfo.putParcelable("island.superx.leftInfo.icon", icon);
        Bundle rightInfo = new Bundle();
        rightInfo.putCharSequence("island.superx.rightInfo.content", displayTime);
        Bundle islandBundle = new Bundle();
        islandBundle.putInt("island.superx.leftTemplate", 101);
        islandBundle.putInt("island.superx.rightTemplate", 102);
        islandBundle.putParcelable("island.superx.leftInfo", leftInfo);
        islandBundle.putParcelable("island.superx.rightInfo", rightInfo);
        if (notif.contentIntent != null) {
            islandBundle.putParcelable("island.superx.clickResp", notif.contentIntent);
        }
        islandBundle.putInt("island.superx.islandClick", 1);
        islandBundle.putBoolean("island.superx.permanent", true);
        islandBundle.putString("island.superx.business", "TIMER");
        extras.putParcelable("notification.superx.island", islandBundle);
        extras.putInt("notification.superx.displays", 272);
        extras.putBoolean("neorigin.synthetic.island", true);
        return true;
    }

    private static boolean handleCall(Context ctx, Bundle config, StatusBarNotification sbn, Notification notif, Bundle extras, String key) {
        boolean enabled = config == null || config.getBoolean("island_calls_enabled", true);
        if (!enabled) {
            return false;
        }
        String pkg = sbn.getPackageName();
        boolean isCallCat = Notification.CATEGORY_CALL.equals(notif.category);
        boolean isCallApp = "org.telegram.messenger".equals(pkg) || "com.whatsapp".equals(pkg) || "com.discord".equals(pkg)
                || "com.viber.voip".equals(pkg) || "com.google.android.dialer".equals(pkg)
                || "com.zing.zalo".equals(pkg) || "com.facebook.orca".equals(pkg)
                || "jp.naver.line.android".equals(pkg) || "com.android.incallui".equals(pkg)
                || "com.android.server.telecom".equals(pkg);
        if ((!isCallCat && !isCallApp) || !sbn.isOngoing()) {
            return false;
        }
        sActiveTrackers.add(key);
        long now = System.currentTimeMillis();
        CallRecord rec = sCallRecords.get(pkg);
        long callStart;
        if (rec == null || now - rec.lastSeen >= 180000L || now - rec.startTime >= 43200000L) {
            callStart = notif.when > 0 ? notif.when : now;
            sCallRecords.put(pkg, new CallRecord(callStart, now));
        } else {
            callStart = rec.startTime;
            rec.lastSeen = now;
        }
        notif.when = callStart;
        extras.putLong(Notification.EXTRA_SHOW_WHEN, callStart);
        Icon callerIcon = resolveNotificationIcon(ctx, pkg, notif, extras);
        Bundle leftInfo = new Bundle();
        leftInfo.putParcelable("island.superx.leftInfo.icon", callerIcon);
        Bundle rightInfo = new Bundle();
        ArrayList<Integer> waveColors = new ArrayList<>();
        waveColors.add(Color.parseColor("#00E676"));
        waveColors.add(Color.parseColor("#00B0FF"));
        rightInfo.putIntegerArrayList("island.superx.rightInfo.waveColor", waveColors);
        rightInfo.putInt("island.superx.rightInfo.waveState", 1);
        Bundle islandBundle = new Bundle();
        islandBundle.putInt("island.superx.leftTemplate", 101);
        islandBundle.putInt("island.superx.rightTemplate", 5);
        islandBundle.putParcelable("island.superx.leftInfo", leftInfo);
        islandBundle.putParcelable("island.superx.rightInfo", rightInfo);
        if (notif.contentIntent != null) {
            islandBundle.putParcelable("island.superx.clickResp", notif.contentIntent);
        }
        islandBundle.putInt("island.superx.islandClick", 1);
        islandBundle.putBoolean("island.superx.permanent", true);
        islandBundle.putString("island.superx.business", "VOIP_CALL");
        extras.putParcelable("notification.superx.island", islandBundle);
        extras.putInt("notification.superx.displays", 272);
        extras.putBoolean("neorigin.synthetic.island", true);
        return true;
    }

    private static boolean handleNavigation(Context ctx, Bundle config, StatusBarNotification sbn, Notification notif, Bundle extras, String key) {
        boolean enabled = config == null || config.getBoolean("island_taxi_enabled", true);
        if (!enabled) {
            return false;
        }
        String pkg = sbn.getPackageName();
        boolean isNavCat = Notification.CATEGORY_NAVIGATION.equals(notif.category);
        boolean isMapApp = "com.google.android.apps.maps".equals(pkg)
                || "com.waze".equals(pkg)
                || "net.osmand".equals(pkg)
                || "net.osmand.plus".equals(pkg)
                || "com.vietmap.s2".equals(pkg)
                || "com.vietmap.live".equals(pkg)
                || isSuperXWhitelisted(config, pkg);
        if ((!isNavCat && !isMapApp) || !sbn.isOngoing()) {
            return false;
        }
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = extras.getCharSequence(Notification.EXTRA_TEXT);
        if (title == null && text == null) {
            return false;
        }
        String status = (title != null && title.length() > 0) ? title.toString() : text.toString();
        if (status.length() > 22) {
            status = status.substring(0, 20) + "…";
        }
        sActiveTrackers.add(key);
        Icon icon = resolveNotificationIcon(ctx, pkg, notif, extras);
        Bundle leftInfo = new Bundle();
        leftInfo.putParcelable("island.superx.leftInfo.icon", icon);
        Bundle rightInfo = new Bundle();
        rightInfo.putCharSequence("island.superx.rightInfo.content", status);
        Bundle islandBundle = new Bundle();
        islandBundle.putInt("island.superx.leftTemplate", 101);
        islandBundle.putInt("island.superx.rightTemplate", 102);
        islandBundle.putParcelable("island.superx.leftInfo", leftInfo);
        islandBundle.putParcelable("island.superx.rightInfo", rightInfo);
        if (notif.contentIntent != null) {
            islandBundle.putParcelable("island.superx.clickResp", notif.contentIntent);
        }
        islandBundle.putInt("island.superx.islandClick", 1);
        islandBundle.putBoolean("island.superx.permanent", true);
        islandBundle.putString("island.superx.business", "BUSINESS_NAVIGATION");
        extras.putParcelable("notification.superx.island", islandBundle);
        extras.putInt("notification.superx.displays", 272);
        extras.putBoolean("neorigin.synthetic.island", true);
        return true;
    }

    private static boolean handleTaxiDelivery(Context ctx, Bundle config, StatusBarNotification sbn, Notification notif, Bundle extras, String key) {
        boolean enabled = config == null || config.getBoolean("island_taxi_enabled", true);
        if (!enabled) {
            return false;
        }
        String pkg = sbn.getPackageName();
        boolean isTaxi = "ru.yandex.taxi".equals(pkg) || "com.ubercab".equals(pkg) || "com.didi.global".equals(pkg)
                || "ru.citymobile.citystar".equals(pkg) || "com.grabtaxi.passenger".equals(pkg)
                || "xyz.be.customer".equals(pkg) || "com.gsm.customer".equals(pkg) || "com.gojek.app".equals(pkg);
        boolean isDelivery = "ru.yandex.eda".equals(pkg) || "ru.samokat".equals(pkg) || "com.instamart".equals(pkg)
                || "ru.deliveryclub".equals(pkg) || "ru.cdek.client".equals(pkg) || "ru.ozon.app.android".equals(pkg)
                || "com.shopee.vn".equals(pkg) || "com.foody.vn.activity".equals(pkg) || "com.lazada.android".equals(pkg)
                || isSuperXWhitelisted(config, pkg);
        if (!isTaxi && !isDelivery) {
            return false;
        }
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = extras.getCharSequence(Notification.EXTRA_TEXT);
        if (title == null && text == null) {
            return false;
        }
        String status = (text == null || text.length() <= 0) ? title.toString() : text.toString();
        if (status.length() > 22) {
            status = status.substring(0, 20) + "…";
        }
        sActiveTrackers.add(key);
        Icon icon = resolveNotificationIcon(ctx, pkg, notif, extras);
        Bundle leftInfo = new Bundle();
        leftInfo.putParcelable("island.superx.leftInfo.icon", icon);
        Bundle rightInfo = new Bundle();
        rightInfo.putCharSequence("island.superx.rightInfo.content", status);
        Bundle islandBundle = new Bundle();
        islandBundle.putInt("island.superx.leftTemplate", 101);
        islandBundle.putInt("island.superx.rightTemplate", 102);
        islandBundle.putParcelable("island.superx.leftInfo", leftInfo);
        islandBundle.putParcelable("island.superx.rightInfo", rightInfo);
        if (notif.contentIntent != null) {
            islandBundle.putParcelable("island.superx.clickResp", notif.contentIntent);
        }
        islandBundle.putInt("island.superx.islandClick", 1);
        islandBundle.putBoolean("island.superx.permanent", true);
        islandBundle.putString("island.superx.business", isTaxi ? "BUSINESS_TAXI" : "BUSINESS_EXPRESS");
        extras.putParcelable("notification.superx.island", islandBundle);
        extras.putInt("notification.superx.displays", 272);
        extras.putBoolean("neorigin.synthetic.island", true);
        return true;
    }

    private static boolean handleSmsOtp(Context ctx, Bundle config, StatusBarNotification sbn, Notification notif, Bundle extras, String key) {
        boolean enabled = config == null || config.getBoolean("island_sms_otp_enabled", true);
        if (!enabled) {
            return false;
        }
        String pkg = sbn.getPackageName();
        CharSequence text = extras.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        String combined = ((title != null ? title : "") + " " + (text != null ? text : "")).toLowerCase();
        boolean hasKeyword = combined.contains("код") || combined.contains("code") || combined.contains("пароль")
                || combined.contains("password") || combined.contains("auth") || combined.contains("подтвержд")
                || combined.contains("otp") || combined.contains("mã") || combined.contains("xác thực") || combined.contains("xác nhận");
        if (!hasKeyword) {
            return false;
        }
        String rawContent = (title != null ? title : "") + " " + (text != null ? text : "");
        Matcher m = OTP_PATTERN.matcher(rawContent);
        if (!m.find()) {
            return false;
        }
        String code = m.group(1);
        Icon icon = resolveNotificationIcon(ctx, pkg, notif, extras);
        Bundle leftInfo = new Bundle();
        leftInfo.putParcelable("island.superx.leftInfo.icon", icon);
        Bundle rightInfo = new Bundle();
        rightInfo.putCharSequence("island.superx.rightInfo.content", CoreLocale.getOtpIslandContent(ctx, code));
        PendingIntent copyPi = SystemEventsIslandHook.createClipboardCopyIntent(ctx, code);
        Bundle islandBundle = new Bundle();
        islandBundle.putInt("island.superx.leftTemplate", 101);
        islandBundle.putInt("island.superx.rightTemplate", 102);
        islandBundle.putParcelable("island.superx.leftInfo", leftInfo);
        islandBundle.putParcelable("island.superx.rightInfo", rightInfo);
        if (copyPi != null) {
            islandBundle.putParcelable("island.superx.clickResp", copyPi);
        } else if (notif.contentIntent != null) {
            islandBundle.putParcelable("island.superx.clickResp", notif.contentIntent);
        }
        islandBundle.putInt("island.superx.islandClick", 1);
        islandBundle.putBoolean("island.superx.permanent", false);
        islandBundle.putInt("island.superx.showTime", 7);
        islandBundle.putString("island.superx.business", "SMS_OTP");
        extras.putParcelable("notification.superx.island", islandBundle);
        extras.putInt("notification.superx.displays", 272);
        extras.putBoolean("neorigin.synthetic.island", true);
        return true;
    }

    private static void postIslandRemoval(String key) {
        if (key == null) {
            return;
        }
        try {
            ClassLoader cl = sClassLoader;
            if (cl == null) {
                return;
            }
            Class<?> proxyCls = XposedHelpers.findClassIfExists("com.vivo.systemuiplugin.systemui.islands.IslandServiceProxy", cl);
            Class<?> beanCls = XposedHelpers.findClassIfExists("com.vivo.systemuiplugin.superx.bean.IslandDataBean", cl);
            if (proxyCls != null && beanCls != null) {
                Object instance = XposedHelpers.getStaticObjectField(proxyCls, "INSTANCE");
                Object bean = XposedHelpers.callStaticMethod(beanCls, "createDefaultModel");
                XposedHelpers.callMethod(bean, "setOperation", 2);
                XposedHelpers.callMethod(bean, "setId", key);
                XposedHelpers.callMethod(instance, "postIslandDataBean", bean);
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-SuperXNotification: Failed postIslandRemoval: " + t);
        }
    }

    private static Icon resolveNotificationIcon(Context ctx, String pkg, Notification notif, Bundle extras) {
        if (notif.getLargeIcon() != null) {
            return notif.getLargeIcon();
        }
        Object large = extras.get(Notification.EXTRA_LARGE_ICON);
        if (large instanceof Icon) {
            return (Icon) large;
        }
        if (large instanceof Bitmap) {
            try {
                return Icon.createWithBitmap((Bitmap) large);
            } catch (Throwable th) {
            }
        }
        if (ctx != null) {
            try {
                PackageManager pm = ctx.getPackageManager();
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                if (ai != null && ai.icon != 0) {
                    return Icon.createWithResource(pkg, ai.icon);
                }
            } catch (Throwable th2) {
            }
        }
        return notif.getSmallIcon();
    }

    private static boolean isDownloadPaused(Notification notif, Bundle extras) {
        CharSequence text = extras.getCharSequence(Notification.EXTRA_TEXT);
        if (text != null) {
            String s = text.toString().toLowerCase();
            if (s.contains("pause") || s.contains("пауз") || s.contains("приостанов")) {
                return true;
            }
        }
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        if (title != null) {
            String s2 = title.toString().toLowerCase();
            if (s2.contains("pause") || s2.contains("пауз") || s2.contains("приостанов")) {
                return true;
            }
        }
        if (notif.actions != null) {
            for (Notification.Action action : notif.actions) {
                if (action != null && action.title != null) {
                    String actionTitle = action.title.toString().toLowerCase();
                    if (actionTitle.contains("resume") || actionTitle.contains("возобнов") || actionTitle.contains("продолж")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isSuperXBlacklisted(Bundle config, String pkg) {
        if (config == null || pkg == null) {
            return false;
        }
        ArrayList<String> bl = config.getStringArrayList("island_superx_blacklist");
        return bl != null && bl.contains(pkg);
    }

    private static boolean isSuperXWhitelisted(Bundle config, String pkg) {
        if (config == null || pkg == null) {
            return false;
        }
        ArrayList<String> wl = config.getStringArrayList("island_superx_packages");
        return wl != null && wl.contains(pkg);
    }

    private static Context getContext() {
        if (sContext != null) {
            return sContext;
        }
        try {
            Application app = AndroidAppHelper.currentApplication();
            if (app != null) {
                sContext = app.getApplicationContext();
                return sContext;
            }
            return null;
        } catch (Throwable th) {
            return null;
        }
    }
}
