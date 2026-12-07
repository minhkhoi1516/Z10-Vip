package com.z10cam.hooks.origin.compat.neorigin;

import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Icon;
import android.net.TrafficStats;
import android.os.Bundle;
import android.os.SystemClock;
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
 * Exact 1:1 port of NeOrigin DownloadIslandHook.
 */
public class DownloadIslandHook {
    private static final String CLASS_PLUGIN_NOTIFICATION_LISTENER = "com.vivo.systemuiplugin.systemui.statusbar.notification.PluginNotificationListenerImpl";
    private static final String CLASS_SUPERX_CAPSULE_CONTROLLER = "com.vivo.systemuiplugin.superx.statusbar.SuperXCapsuleDataController";
    private static final int NOTIF_ID_SPEED_PILL = 8804;
    private static final Pattern PERCENT_PATTERN = Pattern.compile("(\\d{1,3})\\s*[%％]");
    private static final Pattern SPEED_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?\\s*(?:[KMG]B|[КМГ]Б)/[sс])", Pattern.CASE_INSENSITIVE);
    private static volatile Context sContext = null;
    private static volatile ClassLoader sClassLoader = null;
    private static volatile NotificationManager sNotificationManager = null;
    private static final Set<String> sActiveDownloads = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Map<String, String> sActiveKeyToPkg = new ConcurrentHashMap<>();
    private static final Set<String> sBroadcastedActivePkgs = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Map<String, SpeedTracker> sSpeedTrackers = new ConcurrentHashMap<>();
    private static volatile boolean sSpeedPillVisible = false;
    private static volatile boolean sListenerHooked = false;
    private static volatile boolean sCapsuleControllerHooked = false;

    private static class SpeedTracker {
        long lastBytes = 0L;
        String lastFormattedSpeed = "0.0 MB/s";
        long lastTime = 0L;
    }

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName) && !"com.vivo.systemuiplugin".equals(lpparam.packageName)) {
            return;
        }
        sClassLoader = lpparam.classLoader;
        XposedBridge.log("NeOrigin-DownloadIsland: Initializing Download Island hooks in " + lpparam.packageName);
        Class<?> listenerCls = XposedHelpers.findClassIfExists(CLASS_PLUGIN_NOTIFICATION_LISTENER, lpparam.classLoader);
        if (listenerCls != null) {
            hookPluginNotificationListener(listenerCls);
        }
        Class<?> capsuleCls = XposedHelpers.findClassIfExists(CLASS_SUPERX_CAPSULE_CONTROLLER, lpparam.classLoader);
        if (capsuleCls != null) {
            hookSuperXCapsuleController(capsuleCls);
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
                    if (key != null && sActiveDownloads.remove(key)) {
                        sActiveKeyToPkg.remove(key);
                        sSpeedTrackers.remove(key);
                        postIslandRemoval(key);
                        syncPackageDownloadBroadcast(getContext(), sbn.getPackageName());
                        if (sActiveDownloads.isEmpty()) {
                            hideSpeedIslandIfVisible();
                        }
                    }
                }
            }
        });
        XposedBridge.log("NeOrigin-DownloadIsland: Hooked PluginNotificationListenerImpl successfully!");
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
                if (sContext == null) {
                    try {
                        Context c = (Context) XposedHelpers.getObjectField(param.thisObject, "mContext");
                        if (c != null) {
                            Context app = c.getApplicationContext();
                            sContext = app != null ? app : c;
                        }
                    } catch (Throwable th) {
                    }
                }
                StatusBarNotification sbn = (StatusBarNotification) param.args[0];
                if (sbn != null) {
                    handleNotificationPosted(sbn);
                }
            }
        });
        XposedBridge.log("NeOrigin-DownloadIsland: Hooked SuperXCapsuleDataController successfully!");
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
            if (isMediaNotification(notif, pkg)) {
                String key = sbn.getKey();
                if (key != null && sActiveDownloads.remove(key)) {
                    sActiveKeyToPkg.remove(key);
                    sSpeedTrackers.remove(key);
                    postIslandRemoval(key);
                    syncPackageDownloadBroadcast(getContext(), pkg);
                }
                return;
            }
            if (notif.extras.containsKey("notification.superx.island")
                    && !notif.extras.getBoolean("neorigin.synthetic.island", false)) {
                return;
            }
            Context ctx = getContext();
            Bundle config = NeOriginConfig.getConfig(ctx);
            boolean islandMaster = config == null || config.getBoolean("island_enabled", true);
            if (!islandMaster) {
                return;
            }
            boolean downloadsEnabled = config == null || config.getBoolean("island_downloads_enabled", true);
            if (!downloadsEnabled || isDownloadBlacklisted(config, pkg)) {
                return;
            }
            boolean allowAll = config == null || config.getBoolean("island_download_all", true);
            if (!allowAll && !isPackageAllowed(config, pkg)) {
                return;
            }

            Bundle extras = notif.extras;
            String key = sbn.getKey();
            int max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, -1);
            int progress = extras.getInt(Notification.EXTRA_PROGRESS, -1);
            boolean indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false);
            boolean hasProgress = max > 0 || indeterminate;

            if (!hasProgress) {
                if (sActiveDownloads.remove(key)) {
                    sActiveKeyToPkg.remove(key);
                    sSpeedTrackers.remove(key);
                    extras.putBoolean("neorigin.synthetic.island", true);
                    extras.putInt("notification.superx.displays", 0);
                    extras.putParcelable("notification.superx.island", new Bundle());
                    postIslandRemoval(key);
                    syncPackageDownloadBroadcast(ctx, pkg);
                    if (sActiveDownloads.isEmpty()) {
                        hideSpeedIslandIfVisible();
                    }
                }
                return;
            }

            sActiveDownloads.add(key);
            sActiveKeyToPkg.put(key, pkg);
            if (sBroadcastedActivePkgs.add(pkg)) {
                broadcastDownloadState(ctx, pkg, true);
            }

            int percent = -1;
            CharSequence[] texts = {
                extras.getCharSequence(Notification.EXTRA_TEXT),
                extras.getCharSequence(Notification.EXTRA_SUB_TEXT),
                extras.getCharSequence(Notification.EXTRA_TITLE)
            };
            for (CharSequence cs : texts) {
                if (cs != null) {
                    Matcher m = PERCENT_PATTERN.matcher(cs);
                    if (m.find()) {
                        try {
                            int parsed = Integer.parseInt(m.group(1));
                            if (parsed >= 0 && parsed <= 100) {
                                percent = parsed;
                                break;
                            }
                        } catch (Throwable th) {
                        }
                    }
                }
            }
            if (percent < 0 && max > 0) {
                percent = Math.min(100, Math.max(0, (int) Math.floor((progress * 100.0d) / max)));
            } else if (percent < 0) {
                percent = 0;
            }

            boolean paused = isDownloadPaused(notif, extras);
            boolean showSpeedPill = config != null && config.getBoolean("island_download_speed_pill", false);
            String speedText = (showSpeedPill && !paused) ? resolveDownloadSpeed(ctx, pkg, sbn, extras) : null;
            if (!showSpeedPill || paused) {
                hideSpeedIslandIfVisible();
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

            boolean percentOutside = config != null && config.getBoolean("island_download_percent_outside", false);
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
            islandBundle.putBoolean("neorigin.percent.outside", percentOutside);
            if (notif.contentIntent != null) {
                islandBundle.putParcelable("island.superx.clickResp", notif.contentIntent);
            }
            islandBundle.putInt("island.superx.islandClick", 1);
            islandBundle.putString("island.superx.business", "DOWNLOAD_PROGRESS");
            if (percent >= 100) {
                rightInfo.putInt("island.superx.rightCommonIconValue", 1);
                islandBundle.putBoolean("island.superx.permanent", false);
                islandBundle.putInt("island.superx.showTime", 3);
                sActiveDownloads.remove(key);
                sActiveKeyToPkg.remove(key);
                sSpeedTrackers.remove(key);
                hideSpeedIslandIfVisible();
                syncPackageDownloadBroadcast(ctx, pkg);
            } else {
                islandBundle.putBoolean("island.superx.permanent", true);
                islandBundle.putBoolean("island.superx.forceShow", true);
            }

            extras.putParcelable("notification.superx.island", islandBundle);
            extras.putInt("notification.superx.displays", 272);
            extras.putString("notification.superx.scene", "DOWNLOAD");
            extras.putBoolean("neorigin.synthetic.island", true);

            if (showSpeedPill && percent < 100 && !paused && speedText != null && !speedText.isEmpty()) {
                postSpeedIslandDataBean(speedText, false);
                sSpeedPillVisible = true;
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-DownloadIsland: handleNotificationPosted error: " + t);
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
            XposedBridge.log("NeOrigin-DownloadIsland: Failed postIslandRemoval: " + t);
        }
    }

    private static boolean isMediaNotification(Notification notif, String pkg) {
        if (notif == null) {
            return false;
        }
        if (Notification.CATEGORY_TRANSPORT.equals(notif.category)) {
            return true;
        }
        if (notif.extras != null) {
            if (notif.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
                return true;
            }
            String template = notif.extras.getString(Notification.EXTRA_TEMPLATE);
            if (template != null && template.contains("MediaStyle")) {
                return true;
            }
        }
        if (pkg != null) {
            if (NeOriginConfig.getDefaultPlayersSet().contains(pkg)) {
                return true;
            }
            String lowerPkg = pkg.toLowerCase(Locale.ROOT);
            return lowerPkg.contains("music") || lowerPkg.contains("bbkmusic") || lowerPkg.contains("audioplayer")
                    || lowerPkg.contains("spotify") || lowerPkg.contains("deezer")
                    || lowerPkg.contains("soundcloud") || lowerPkg.contains("podcast");
        }
        return false;
    }

    private static boolean isDownloadBlacklisted(Bundle config, String pkg) {
        String blacklist;
        if (config == null || pkg == null || (blacklist = config.getString("island_download_blacklist", "")) == null || blacklist.trim().isEmpty()) {
            return false;
        }
        String basePkg = pkg.contains(":") ? pkg.substring(0, pkg.indexOf(":")) : pkg;
        String lowerPkg = pkg.toLowerCase(Locale.ROOT);
        String lowerBase = basePkg.toLowerCase(Locale.ROOT);
        for (String raw : blacklist.split("[,;\\s\\n\\r]+")) {
            String token = raw.trim().replaceAll("^[\"']+|[\"']+$", "").toLowerCase(Locale.ROOT);
            if (!token.isEmpty() && (lowerPkg.equals(token) || lowerBase.equals(token) || lowerPkg.contains(token) || token.contains(lowerBase))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPackageAllowed(Bundle config, String pkg) {
        if (config == null || pkg == null) {
            return true;
        }
        String basePkg = pkg.contains(":") ? pkg.substring(0, pkg.indexOf(":")) : pkg;
        String lowerPkg = pkg.toLowerCase(Locale.ROOT);
        String lowerBase = basePkg.toLowerCase(Locale.ROOT);
        ArrayList<String> enabledList = config.getStringArrayList("island_download_packages");
        if (enabledList != null) {
            for (String allowed : enabledList) {
                if (allowed != null) {
                    String lowerAllowed = allowed.toLowerCase(Locale.ROOT);
                    if (lowerPkg.equals(lowerAllowed) || lowerBase.equals(lowerAllowed)) {
                        return true;
                    }
                }
            }
        }
        String custom = config.getString("island_download_custom", "");
        if (custom != null && !custom.trim().isEmpty()) {
            for (String raw : custom.split("[,;\\s\\n\\r]+")) {
                String token = raw.trim().replaceAll("^[\"']+|[\"']+$", "").toLowerCase(Locale.ROOT);
                if (!token.isEmpty() && (lowerPkg.equals(token) || lowerBase.equals(token) || lowerPkg.contains(token) || token.contains(lowerBase))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String resolveDownloadSpeed(Context ctx, String pkg, StatusBarNotification sbn, Bundle extras) {
        CharSequence[] texts = {
            extras.getCharSequence(Notification.EXTRA_TEXT),
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT),
            extras.getCharSequence(Notification.EXTRA_TITLE)
        };
        for (CharSequence cs : texts) {
            if (cs != null) {
                Matcher m = SPEED_PATTERN.matcher(cs);
                if (m.find()) {
                    return m.group(1);
                }
            }
        }
        int uid = sbn.getUid();
        long currentBytes = uid > 0 ? TrafficStats.getUidRxBytes(uid) : TrafficStats.getTotalRxBytes();
        long now = SystemClock.elapsedRealtime();
        SpeedTracker tracker = sSpeedTrackers.computeIfAbsent(sbn.getKey(), k -> new SpeedTracker());
        if (tracker.lastTime > 0 && now > tracker.lastTime && currentBytes >= tracker.lastBytes) {
            long deltaBytes = currentBytes - tracker.lastBytes;
            long deltaMs = now - tracker.lastTime;
            if (deltaMs >= 400) {
                double bytesPerSec = (deltaBytes * 1000.0d) / deltaMs;
                if (bytesPerSec >= 1048576.0d) {
                    tracker.lastFormattedSpeed = String.format(Locale.US, "%.1f MB/s", bytesPerSec / 1048576.0d);
                } else if (bytesPerSec >= 1024.0d) {
                    tracker.lastFormattedSpeed = String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024.0d);
                } else if (bytesPerSec > 0.0d) {
                    tracker.lastFormattedSpeed = String.format(Locale.US, "%.1f MB/s", bytesPerSec / 1048576.0d);
                }
                tracker.lastBytes = currentBytes;
                tracker.lastTime = now;
            }
        } else {
            tracker.lastBytes = currentBytes;
            tracker.lastTime = now;
        }
        return tracker.lastFormattedSpeed;
    }

    private static void postSpeedIslandDataBean(String speedText, boolean isDelete) {
        try {
            ClassLoader cl = sClassLoader;
            if (cl == null) {
                return;
            }
            Class<?> proxyCls = XposedHelpers.findClassIfExists("com.vivo.systemuiplugin.systemui.islands.IslandServiceProxy", cl);
            Class<?> beanCls = XposedHelpers.findClassIfExists("com.vivo.island.bean.IslandDataBean", cl);
            if (proxyCls != null && beanCls != null) {
                Object instance = XposedHelpers.getStaticObjectField(proxyCls, "INSTANCE");
                Object bean = XposedHelpers.callStaticMethod(beanCls, "createDefaultModel");
                XposedHelpers.callMethod(bean, "setId", "neorigin_speed_island");
                if (isDelete) {
                    XposedHelpers.callMethod(bean, "setOperation", 2);
                } else {
                    XposedHelpers.callMethod(bean, "setOperation", 0);
                    XposedHelpers.callMethod(bean, "setBusinessKey", "NEW_SUPER_X");
                    XposedHelpers.callMethod(bean, "setPriority", 2);
                    XposedHelpers.callMethod(bean, "setAtomIslandsType", 2);
                    XposedHelpers.callMethod(bean, "setPermanent", true);
                    XposedHelpers.callMethod(bean, "setForceShow", true);
                    Class<?> leftCls = XposedHelpers.findClassIfExists("com.vivo.island.bean.LeftIslandBean", cl);
                    Class<?> rightCls = XposedHelpers.findClassIfExists("com.vivo.island.bean.RightIslandBean", cl);
                    if (leftCls != null && rightCls != null) {
                        Object leftBean = XposedHelpers.callStaticMethod(leftCls, "createLeftIslandBeanModel");
                        XposedHelpers.callMethod(leftBean, "setLeftTemplate", 101);
                        Context ctx = getContext();
                        if (ctx != null) {
                            XposedHelpers.callMethod(leftBean, "setLeftIcon", Icon.createWithResource(ctx, android.R.drawable.stat_sys_download));
                        }
                        Object rightBean = XposedHelpers.callStaticMethod(rightCls, "createRightIslandBeanModel");
                        XposedHelpers.callMethod(rightBean, "setRightTemplate", 102);
                        XposedHelpers.callMethod(rightBean, "setRightContent", speedText);
                        XposedHelpers.callMethod(bean, "setLeftIsland", leftBean);
                        XposedHelpers.callMethod(bean, "setRightIsland", rightBean);
                    }
                }
                XposedHelpers.callMethod(instance, "postIslandDataBean", bean);
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-DownloadIsland: postSpeedIslandDataBean failed: " + t);
        }
    }

    private static void hideSpeedIslandIfVisible() {
        if (!sSpeedPillVisible) {
            return;
        }
        sSpeedPillVisible = false;
        postSpeedIslandDataBean("", true);
        if (sNotificationManager != null) {
            try {
                sNotificationManager.cancel("neorigin_island", NOTIF_ID_SPEED_PILL);
            } catch (Throwable th) {
            }
        }
    }

    private static void syncPackageDownloadBroadcast(Context ctx, String pkg) {
        if (pkg == null) {
            return;
        }
        if (!sActiveKeyToPkg.containsValue(pkg) && sBroadcastedActivePkgs.remove(pkg)) {
            broadcastDownloadState(ctx, pkg, false);
        }
    }

    private static void broadcastDownloadState(Context ctx, String pkg, boolean active) {
        if (ctx == null || pkg == null) {
            return;
        }
        try {
            Intent intent = new Intent("com.nefanizzz.neorigin.ACTION_DOWNLOAD_STATE");
            intent.putExtra("package", pkg);
            intent.putExtra("active", active);
            ctx.sendBroadcast(intent);
        } catch (Throwable th) {
        }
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
