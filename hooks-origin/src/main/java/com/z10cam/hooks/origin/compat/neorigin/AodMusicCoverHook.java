package com.z10cam.hooks.origin.compat.neorigin;

import com.z10cam.hooks.origin.xcompat.AndroidAppHelper;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;
import com.z10cam.hooks.origin.xcompat.XC_LoadPackage;
import java.lang.reflect.Field;
import java.util.List;
/* loaded from: classes2.dex */
public class AodMusicCoverHook {
    private static final String TAG = "NeOrigin-AODMusic";
    private static volatile Bitmap sLastAlbumArt = null;
    private static volatile int sLastDominantColor = 0;
    private static volatile String sLastTitle = null;
    private static volatile String sLastArtist = null;
    private static volatile String sLastPlayingPackage = null;
    private static volatile long sLastAnyMediaCheckMs = 0L;
    private static volatile boolean sLastAnyMediaResult = false;

    static /* synthetic */ boolean access$200() {
        return isAodCoverEnabled();
    }

    static /* synthetic */ boolean access$600() {
        return isLockscreenEnabled();
    }

    static /* synthetic */ boolean access$700() {
        return isAnyMediaPlaying();
    }

    public static int getDominantColor() {
        return sLastDominantColor;
    }

    private static boolean isAodCoverEnabled() {
        Bundle config = NeOriginConfig.getConfig(null);
        return config != null && config.getBoolean("aod_music_cover", false);
    }

    private static boolean isLockscreenEnabled() {
        Bundle config = NeOriginConfig.getConfig(null);
        boolean islandMaster = config == null || config.getBoolean("island_enabled", true);
        if (islandMaster) {
            return config == null || config.getBoolean("island_allow_lockscreen", true);
        }
        return false;
    }

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.vivo.aod".equals(lpparam.packageName) && !"com.android.systemui".equals(lpparam.packageName) && !"com.vivo.systemuiplugin".equals(lpparam.packageName)) {
            return;
        }
        ClassLoader cl = lpparam.classLoader;
        if ("com.vivo.aod".equals(lpparam.packageName)) {
            hookAodPackage(cl);
        } else if ("com.vivo.systemuiplugin".equals(lpparam.packageName) || "com.android.systemui".equals(lpparam.packageName)) {
            hookSystemUiKeyguardMusic(cl);
        }
    }

    private static void hookAodPackage(ClassLoader cl) {
        XposedBridge.log("NeOrigin-AODMusic: Initializing AOD music title & cover hooks in com.vivo.aod");
        try {
            XposedHelpers.findAndHookMethod(MediaSessionManager.class, "addOnActiveSessionsChangedListener", new Object[]{MediaSessionManager.OnActiveSessionsChangedListener.class, ComponentName.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.1
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    param.args[1] = null;
                }
            }});
            XposedHelpers.findAndHookMethod(MediaSessionManager.class, "getActiveSessions", new Object[]{ComponentName.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.2
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    param.args[0] = null;
                }
            }});
        } catch (Throwable th) {
        }
        try {
            Class<?> aodMediaMgr = XposedHelpers.findClassIfExists("com.vivo.aod.manager.AodMediaManager", cl);
            if (aodMediaMgr != null) {
                hookAodMediaManager(aodMediaMgr);
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-AODMusic: Failed hooking AodMediaManager: " + t);
        }
        try {
            Class<?> aodMusicView = XposedHelpers.findClassIfExists("com.vivo.aod.widget.AodMusicView", cl);
            if (aodMusicView != null) {
                hookAodMusicView(aodMusicView);
            }
        } catch (Throwable t2) {
            XposedBridge.log("NeOrigin-AODMusic: Failed hooking AodMusicView: " + t2);
        }
    }

    private static void hookAodMediaManager(Class<?> cls) {
        try {
            String[] filterMethods = {"isSupport", "isSupportMusic", "isVivoMusic", "isOfficialMusic", "checkPackage", "isMusicApp", "isAllowedPackage"};
            for (String method : filterMethods) {
                try {
                    XposedBridge.hookAllMethods(cls, method, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.3
                        protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                            param.setResult(true);
                        }
                    });
                } catch (Throwable th) {
                }
            }
            XC_MethodHook metaHook = new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.4
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    if (param.args != null && param.args.length != 0) {
                        AodMusicCoverHook.extractAndCacheMetadata(param.args[0]);
                    }
                }

                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    if (param.args != null && param.args.length > 0) {
                        AodMusicCoverHook.extractAndCacheMetadata(param.args[0]);
                    }
                }
            };
            XposedBridge.hookAllMethods(cls, "updateMediaMetadata", metaHook);
            XposedBridge.hookAllMethods(cls, "setMediaMetadata", metaHook);
            try {
                XposedBridge.hookAllMethods(cls, "onMetadataChanged", metaHook);
            } catch (Throwable th2) {
            }
            try {
                XposedBridge.hookAllMethods(cls, "onActiveSessionsChanged", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.5
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        MediaController mc;
                        PlaybackState ps;
                        if (param.args != null && param.args.length > 0 && (param.args[0] instanceof List)) {
                            List<?> controllers = (List) param.args[0];
                            for (Object obj : controllers) {
                                if ((obj instanceof MediaController) && (ps = (mc = (MediaController) obj).getPlaybackState()) != null && (ps.getState() == 3 || ps.getState() == 6)) {
                                    String unused = AodMusicCoverHook.sLastPlayingPackage = mc.getPackageName();
                                    MediaMetadata mm = mc.getMetadata();
                                    if (mm != null) {
                                        AodMusicCoverHook.extractAndCacheMetadata(mm);
                                        return;
                                    }
                                    return;
                                }
                            }
                        }
                    }
                });
            } catch (Throwable th3) {
            }
            XposedBridge.log("NeOrigin-AODMusic: Hooked AodMediaManager successfully!");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-AODMusic: Failed hooking AodMediaManager: " + t);
        }
    }

    private static void hookAodMusicView(Class<?> cls) {
        try {
            XposedBridge.hookAllMethods(cls, "setMediaArtwork", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.6
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    if (AodMusicCoverHook.access$200() && AodMusicCoverHook.sLastAlbumArt != null && param.args != null && param.args.length > 0) {
                        param.args[0] = AodMusicCoverHook.sLastAlbumArt;
                    }
                }
            });
            XC_MethodHook updateHook = new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.7
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    if (AodMusicCoverHook.access$200()) {
                        AodMusicCoverHook.applyTrackInfoToView((View) param.thisObject);
                    }
                }
            };
            String[] viewMethods = {"updateMusicInfo", "updateMediaMetadata", "setMediaMetadata", "setMediaTitle", "setTitle", "setArtist", "setTrackTitle", "onAttachedToWindow", "updateView", "updateUi"};
            for (String m : viewMethods) {
                try {
                    XposedBridge.hookAllMethods(cls, m, updateHook);
                } catch (Throwable th) {
                }
            }
            XposedBridge.hookAllMethods(cls, "setVisibility", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.8
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    if (AodMusicCoverHook.access$200()) {
                        if (AodMusicCoverHook.sLastTitle != null || AodMusicCoverHook.sLastAlbumArt != null) {
                            param.args[0] = 0;
                        }
                    }
                }
            });
            XposedBridge.log("NeOrigin-AODMusic: Hooked AodMusicView successfully!");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-AODMusic: Failed hooking AodMusicView: " + t);
        }
    }

    private static void hookSystemUiKeyguardMusic(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod(MediaSessionManager.class, "addOnActiveSessionsChangedListener", new Object[]{MediaSessionManager.OnActiveSessionsChangedListener.class, ComponentName.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.9
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    param.args[1] = null;
                }
            }});
            XposedHelpers.findAndHookMethod(MediaSessionManager.class, "getActiveSessions", new Object[]{ComponentName.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.10
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    param.args[0] = null;
                }
            }});
        } catch (Throwable th) {
        }
        try {
            Class<?> widgetMgrCls = XposedHelpers.findClassIfExists("com.vivo.systemuiplugin.keyguard.legacy.keyguard.presenter.remotewidget.KeyguardMusicWidgetManager", cl);
            if (widgetMgrCls != null) {
                XposedBridge.hookAllMethods(widgetMgrCls, "isMusicActive", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.11
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        if (AodMusicCoverHook.access$600()) {
                            boolean active = ((Boolean) param.getResult()).booleanValue();
                            if (!active && AodMusicCoverHook.access$700()) {
                                param.setResult(true);
                            }
                        }
                    }
                });
                XposedBridge.hookAllMethods(widgetMgrCls, "getPlayingPackage", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.AodMusicCoverHook.12
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        if (AodMusicCoverHook.access$600()) {
                            Object res = param.getResult();
                            if (res == null && AodMusicCoverHook.sLastPlayingPackage != null) {
                                param.setResult(AodMusicCoverHook.sLastPlayingPackage);
                            }
                        }
                    }
                });
                XposedBridge.log("NeOrigin-AODMusic: Hooked KeyguardMusicWidgetManager in SystemUIPlugin!");
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-AODMusic: Failed hooking KeyguardMusicWidgetManager: " + t);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void extractAndCacheMetadata(Object mmObj) {
        if (mmObj instanceof MediaMetadata) {
            MediaMetadata mm = (MediaMetadata) mmObj;
            String title = mm.getString("android.media.metadata.TITLE");
            if (title == null) {
                title = mm.getString("android.media.metadata.DISPLAY_TITLE");
            }
            String artist = mm.getString("android.media.metadata.ARTIST");
            if (artist == null) {
                artist = mm.getString("android.media.metadata.ALBUM_ARTIST");
            }
            if (artist == null) {
                artist = mm.getString("android.media.metadata.AUTHOR");
            }
            if (title != null && !title.isEmpty()) {
                sLastTitle = title;
            }
            if (artist != null && !artist.isEmpty()) {
                sLastArtist = artist;
            }
            Bitmap art = mm.getBitmap("android.media.metadata.ALBUM_ART");
            if (art == null) {
                art = mm.getBitmap("android.media.metadata.ART");
            }
            if (art != null) {
                sLastAlbumArt = getRoundedBitmap(art, 24.0f);
                int dom = calculateDominantColor(sLastAlbumArt);
                if (dom != 0) {
                    sLastDominantColor = dom;
                    try {
                        IslandStyleHook.updateMusicColor(dom);
                    } catch (Throwable th) {
                    }
                }
            }
        }
    }

    private static int calculateDominantColor(Bitmap bitmap) {
        int g;
        int height;
        int height2;
        int stepY;
        int y;
        Bitmap bitmap2 = bitmap;
        if (bitmap2 == null) {
            return 0;
        }
        try {
            int stepY2 = bitmap.getWidth();
            int height3 = bitmap.getHeight();
            long rSum = 0;
            long gSum = 0;
            long bSum = 0;
            long count = 0;
            int stepX = Math.max(1, stepY2 / 16);
            int stepY3 = Math.max(1, height3 / 16);
            int y2 = 0;
            while (y2 < height3) {
                int x = 0;
                while (x < stepY2) {
                    int pixel = bitmap2.getPixel(x, y2);
                    int a = Color.alpha(pixel);
                    int width = stepY2;
                    if (a < 128) {
                        height = height3;
                    } else {
                        int r = Color.red(pixel);
                        int g2 = Color.green(pixel);
                        int b = Color.blue(pixel);
                        if (r < 25) {
                            g = g2;
                            if (g < 25) {
                                height = height3;
                                height2 = b;
                                if (height2 < 25) {
                                }
                            } else {
                                height = height3;
                                height2 = b;
                            }
                        } else {
                            g = g2;
                            height = height3;
                            height2 = b;
                        }
                        if (r <= 235 || g <= 235 || height2 <= 235) {
                            stepY = stepY3;
                            y = y2;
                            rSum += r;
                            gSum += g;
                            bSum += height2;
                            count++;
                            x += stepX;
                            bitmap2 = bitmap;
                            stepY3 = stepY;
                            stepY2 = width;
                            height3 = height;
                            y2 = y;
                        }
                    }
                    stepY = stepY3;
                    y = y2;
                    x += stepX;
                    bitmap2 = bitmap;
                    stepY3 = stepY;
                    stepY2 = width;
                    height3 = height;
                    y2 = y;
                }
                int width2 = stepY2;
                int width3 = stepY3;
                y2 += width3;
                bitmap2 = bitmap;
                stepY2 = width2;
            }
            if (count > 0) {
                return Color.rgb((int) (rSum / count), (int) (gSum / count), (int) (bSum / count));
            }
            return 0;
        } catch (Throwable th) {
            return 0;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void applyTrackInfoToView(View view) {
        if (view == null || sLastTitle == null) {
            return;
        }
        boolean titleApplied = false;
        try {
            Field[] fields = view.getClass().getDeclaredFields();
            for (Field f : fields) {
                if (TextView.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    TextView tv = (TextView) f.get(view);
                    if (tv != null) {
                        String name = f.getName().toLowerCase();
                        if (!name.contains("title") && !name.contains("name") && !name.contains("song")) {
                            if ((name.contains("artist") || name.contains("singer") || name.contains("author")) && sLastArtist != null) {
                                tv.setText(sLastArtist);
                                tv.setVisibility(0);
                            }
                        }
                        tv.setText(sLastTitle);
                        tv.setVisibility(0);
                        titleApplied = true;
                    }
                } else if (ImageView.class.isAssignableFrom(f.getType()) && sLastAlbumArt != null) {
                    f.setAccessible(true);
                    ImageView iv = (ImageView) f.get(view);
                    if (iv != null) {
                        String name2 = f.getName().toLowerCase();
                        if (name2.contains("cover") || name2.contains("art") || name2.contains("album") || name2.contains("icon")) {
                            iv.setImageBitmap(sLastAlbumArt);
                            iv.setVisibility(0);
                        }
                    }
                }
            }
        } catch (Throwable th) {
        }
        if (!titleApplied && (view instanceof ViewGroup)) {
            try {
                findAndSetViews((ViewGroup) view, new int[]{0});
            } catch (Throwable th2) {
            }
        }
    }

    private static void findAndSetViews(ViewGroup vg, int[] textCount) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child instanceof TextView) {
                TextView tv = (TextView) child;
                if (textCount[0] == 0 && sLastTitle != null) {
                    tv.setText(sLastTitle);
                    tv.setVisibility(0);
                    textCount[0] = textCount[0] + 1;
                } else if (textCount[0] == 1 && sLastArtist != null) {
                    tv.setText(sLastArtist);
                    tv.setVisibility(0);
                    textCount[0] = textCount[0] + 1;
                }
            } else if ((child instanceof ImageView) && sLastAlbumArt != null) {
                ImageView iv = (ImageView) child;
                iv.setImageBitmap(sLastAlbumArt);
                iv.setVisibility(0);
            } else if (child instanceof ViewGroup) {
                findAndSetViews((ViewGroup) child, textCount);
            }
        }
    }

    private static boolean isAnyMediaPlaying() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - sLastAnyMediaCheckMs < 800L) {
            return sLastAnyMediaResult;
        }
        sLastAnyMediaCheckMs = now;
        MediaSessionManager msm = null;
        int state;
        Context ctx = null;
        try {
            Application app = AndroidAppHelper.currentApplication();
            if (app != null) {
                ctx = app.getApplicationContext();
            }
        } catch (Throwable th) {
        }
        if (ctx == null) {
            sLastAnyMediaResult = sLastTitle != null;
            return sLastAnyMediaResult;
        }
        try {
            msm = (MediaSessionManager) ctx.getSystemService("media_session");
        } catch (Throwable th2) {
        }
        if (msm == null) {
            sLastAnyMediaResult = sLastTitle != null;
            return sLastAnyMediaResult;
        }
        List<MediaController> controllers = null;
        try {
            controllers = msm.getActiveSessions(null);
        } catch (Throwable th3) {
            try {
                controllers = msm.getActiveSessions(new ComponentName(ctx, NotificationListenerService.class));
            } catch (Throwable th4) {
            }
        }
        if (controllers != null) {
            for (MediaController mc : controllers) {
                if (mc != null && mc.getPlaybackState() != null && ((state = mc.getPlaybackState().getState()) == 3 || state == 6)) {
                    sLastPlayingPackage = mc.getPackageName();
                    MediaMetadata mm = mc.getMetadata();
                    if (mm != null) {
                        extractAndCacheMetadata(mm);
                    }
                    sLastAnyMediaResult = true;
                    return true;
                }
            }
        }
        sLastAnyMediaResult = sLastTitle != null;
        return sLastAnyMediaResult;
    }

    public static Bitmap getRoundedBitmap(Bitmap bitmap, float cornerRadiusDp) {
        try {
            int width = Math.min(bitmap.getWidth(), 256);
            int height = Math.min(bitmap.getHeight(), 256);
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap, width, height, true);
            Bitmap output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(output);
            Paint paint = new Paint(3);
            Rect rect = new Rect(0, 0, width, height);
            RectF rectF = new RectF(rect);
            canvas.drawRoundRect(rectF, cornerRadiusDp, cornerRadiusDp, paint);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            canvas.drawBitmap(scaled, rect, rect, paint);
            return output;
        } catch (Throwable th) {
            return bitmap;
        }
    }
}
