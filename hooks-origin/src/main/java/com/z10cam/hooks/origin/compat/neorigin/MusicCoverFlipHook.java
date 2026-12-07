package com.z10cam.hooks.origin.compat.neorigin;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
/* loaded from: classes2.dex */
public class MusicCoverFlipHook {
    private static final String CLASS_ISLAND_MUSIC_GLIDE_TARGET = "com.vivo.musicwidgetmix.view.steep.island.IslandMusicWidget$h";
    private static final String CLASS_ISLAND_MUSIC_WIDGET = "com.vivo.musicwidgetmix.view.steep.island.IslandMusicWidget";
    private static final String CLASS_MUSIC_CONTROL_PANEL = "com.vivo.musicwidgetmix.view.steep.MusicControlPanelView";
    private static final int STATE_ENTERING = 3;
    private static final int STATE_EXITING = 1;
    private static final int STATE_IDLE = 0;
    private static final int STATE_WAITING_AT_90 = 2;
    private static final String TAG = "NeOrigin-MusicFlip";
    private static final Set<ClassLoader> sHookedLoaders = Collections.newSetFromMap(new ConcurrentHashMap());
    private static final Set<Class<?>> sHookedClasses = Collections.newSetFromMap(new ConcurrentHashMap());
    private static volatile WeakReference<ImageView> sCurrentCoverRef = null;
    private static volatile WeakReference<View> sCurrentWidgetRef = null;
    private static volatile WeakReference<View> sCurrentTrackTvRef = null;
    private static volatile boolean sTextViewHooked = false;
    private static volatile String sLastKnownTrackKey = null;
    private static volatile long sIslandOpenTime = 0;
    private static volatile boolean sIslandExpanded = false;
    private static volatile int sFlipState = 0;
    private static volatile int sPendingDirection = 0;
    private static volatile Bitmap sPendingBitmap = null;
    private static volatile Drawable sPendingDrawable = null;
    private static volatile int sPendingResId = 0;
    private static volatile boolean sHasPendingCover = false;
    private static volatile boolean sApplyingPendingCover = false;
    private static volatile Runnable sSafetyTimeoutRunnable = null;
    private static volatile ValueAnimator sCurrentExitAnimator = null;
    private static volatile ValueAnimator sCurrentEnterAnimator = null;
    private static volatile Runnable sFallbackCoverRunnable = null;
    private static volatile WeakReference<ImageView> sFallbackCoverRef = null;
    private static volatile long sLastTransportMs = 0L;
    private static volatile int sLastTransportAction = Integer.MIN_VALUE;
    private static final long TRANSPORT_DEBOUNCE_MS = 280L;

    public static void hook(ClassLoader classLoader) {
        if (classLoader == null || !sHookedLoaders.add(classLoader)) {
            return;
        }
        try {
            hookImageViewSetters(ImageView.class);
            Class<?> widgetCls = XposedHelpers.findClassIfExists(CLASS_ISLAND_MUSIC_WIDGET, classLoader);
            if (widgetCls != null) {
                hookIslandMusicWidget(widgetCls);
            }
            Class<?> targetCls = XposedHelpers.findClassIfExists(CLASS_ISLAND_MUSIC_GLIDE_TARGET, classLoader);
            if (targetCls != null) {
                hookGlideTarget(targetCls);
            }
            Class<?> panelCls = XposedHelpers.findClassIfExists(CLASS_MUSIC_CONTROL_PANEL, classLoader);
            if (panelCls != null) {
                hookControlPanel(panelCls);
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-MusicFlip: hook error: " + t);
        }
    }

    public static void hookIslandWidgetInstance(View widgetView) {
        if (widgetView == null) {
            return;
        }
        sCurrentWidgetRef = new WeakReference<>(widgetView);
        hook(widgetView.getClass().getClassLoader());
        try {
            ImageView cover = getCoverView(widgetView);
            if (cover != null) {
                sCurrentCoverRef = new WeakReference<>(cover);
                hookImageViewSetters(ImageView.class);
            }
        } catch (Throwable th) {
        }
    }

    private static synchronized void hookIslandMusicWidget(Class<?> cls) {
        synchronized (MusicCoverFlipHook.class) {
            if (sHookedClasses.add(cls)) {
                XposedHelpers.findAndHookMethod(cls, "onPlayPauseClicked", new Object[]{new XC_MethodHook() {
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        if (MusicCoverFlipHook.redirectTransportStatus(param.thisObject, 0) != 0) {
                            param.setResult((Object) null);
                        }
                    }
                }});
                XposedHelpers.findAndHookMethod(cls, "onPlayNextClicked", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.1
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        int st = MusicCoverFlipHook.redirectTransportStatus(param.thisObject, 1);
                        if (st != 0) {
                            param.setResult((Object) null);
                        }
                        if (st != 2) {
                            MusicCoverFlipHook.handleButtonTrackSwitch(param.thisObject, 1);
                        }
                    }
                }});
                XposedHelpers.findAndHookMethod(cls, "onPlayPrevClicked", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.2
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        int st = MusicCoverFlipHook.redirectTransportStatus(param.thisObject, -1);
                        if (st != 0) {
                            param.setResult((Object) null);
                        }
                        if (st != 2) {
                            MusicCoverFlipHook.handleButtonTrackSwitch(param.thisObject, -1);
                        }
                    }
                }});
                try {
                    XposedHelpers.findAndHookMethod(cls, "updateAlbumPath", new Object[]{String.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.3
                        protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                            String newPath = (String) param.args[0];
                            MusicCoverFlipHook.onTrackOrAlbumChanged(param.thisObject, newPath);
                        }
                        protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                            MusicCoverFlipHook.scheduleFallbackCover(param.thisObject);
                        }
                    }});
                } catch (Throwable th) {
                }
                try {
                    XposedHelpers.findAndHookMethod(cls, "onMusicCardShowingStateChange", new Object[]{Boolean.TYPE, Integer.TYPE, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.4
                        protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                            boolean isShow = ((Boolean) param.args[0]).booleanValue();
                            if (isShow) {
                                MusicCoverFlipHook.onIslandCardOpened(param.thisObject);
                                MusicCoverFlipHook.scheduleFallbackCover(param.thisObject);
                            } else {
                                if (MusicCoverFlipHook.sIslandExpanded && param.thisObject instanceof View) {
                                    com.z10cam.hooks.origin.rom.CustomHapticAndSpringHook.triggerIslandHaptic((View) param.thisObject, false);
                                }
                                MusicCoverFlipHook.sIslandExpanded = false;
                                MusicCoverFlipHook.resetFlipState(param.thisObject);
                            }
                        }
                    }});
                } catch (Throwable th2) {
                }
                try {
                    XposedHelpers.findAndHookMethod(cls, "initView", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.5
                        protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                            try {
                                final Object widgetObj = param.thisObject;
                                if (widgetObj instanceof View) {
                                    MusicCoverFlipHook.sCurrentWidgetRef = new WeakReference<>((View) widgetObj);
                                }
                                ImageView cover = (ImageView) XposedHelpers.getObjectField(widgetObj, "albumImageView");
                                if (cover != null) {
                                    WeakReference unused = MusicCoverFlipHook.sCurrentCoverRef = new WeakReference(cover);
                                    MusicCoverFlipHook.hookImageViewSetters(ImageView.class);
                                }
                                View trackTv = (View) XposedHelpers.getObjectField(widgetObj, "trackNameText");
                                if (trackTv != null) {
                                    MusicCoverFlipHook.sCurrentTrackTvRef = new WeakReference<>(trackTv);
                                    MusicCoverFlipHook.hookTextViewSetText();
                                }
                            } catch (Throwable th3) {
                            }
                        }
                    }});
                } catch (Throwable th3) {
                }
                XposedBridge.log("NeOrigin-MusicFlip: Successfully hooked IslandMusicWidget for instant 3D cover flip");
            }
        }
    }

    private static synchronized void hookGlideTarget(Class<?> cls) {
        synchronized (MusicCoverFlipHook.class) {
            if (sHookedClasses.add(cls)) {
                try {
                    XposedHelpers.findAndHookMethod(cls, "d", new Object[]{Bitmap.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.6
                        protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                            Bitmap bmp = (Bitmap) param.args[0];
                            ImageView cover = MusicCoverFlipHook.sCurrentCoverRef != null ? (ImageView) MusicCoverFlipHook.sCurrentCoverRef.get() : null;
                            if (cover != null && MusicCoverFlipHook.handleIncomingCover(cover, bmp, null, 0)) {
                                param.setResult((Object) null);
                            }
                        }
                    }});
                } catch (Throwable th) {
                }
                try {
                    XposedHelpers.findAndHookMethod(cls, "c", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.7
                        protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                            ImageView cover = MusicCoverFlipHook.sCurrentCoverRef != null ? (ImageView) MusicCoverFlipHook.sCurrentCoverRef.get() : null;
                            if (cover != null && MusicCoverFlipHook.sFlipState != 1) {
                                int unused = MusicCoverFlipHook.sFlipState;
                            }
                        }
                    }});
                } catch (Throwable th2) {
                }
                XposedBridge.log("NeOrigin-MusicFlip: Successfully hooked IslandMusicWidget$h Glide target");
            }
        }
    }

    private static synchronized void hookControlPanel(Class<?> cls) {
        synchronized (MusicCoverFlipHook.class) {
            if (sHookedClasses.add(cls)) {
                XposedHelpers.findAndHookMethod(cls, "onNextItemClick", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.8
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        View panel = (View) param.thisObject;
                        Object widget = MusicCoverFlipHook.findParentWidget(panel);
                        int st = widget != null ? MusicCoverFlipHook.redirectTransportStatus(widget, 1) : 0;
                        if (st != 0) {
                            param.setResult((Object) null);
                        }
                        if (st != 2) {
                            MusicCoverFlipHook.handleButtonTrackSwitch(widget, 1);
                        }
                    }
                }});
                XposedHelpers.findAndHookMethod(cls, "onPreItemClick", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.9
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        View panel = (View) param.thisObject;
                        Object widget = MusicCoverFlipHook.findParentWidget(panel);
                        int st = widget != null ? MusicCoverFlipHook.redirectTransportStatus(widget, -1) : 0;
                        if (st != 0) {
                            param.setResult((Object) null);
                        }
                        if (st != 2) {
                            MusicCoverFlipHook.handleButtonTrackSwitch(widget, -1);
                        }
                    }
                }});
                try {
                    XposedHelpers.findAndHookMethod(cls, "onPlayControlClick", new Object[]{new XC_MethodHook() {
                        protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                            View panel = (View) param.thisObject;
                            Object widget = MusicCoverFlipHook.findParentWidget(panel);
                            if (widget != null && MusicCoverFlipHook.redirectTransportStatus(widget, 0) != 0) {
                                param.setResult((Object) null);
                            }
                        }
                    }});
                } catch (Throwable ignored) {
                }
                XposedBridge.log("NeOrigin-MusicFlip: Successfully hooked MusicControlPanelView");
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookTextViewSetText() {
        if (sTextViewHooked) {
            return;
        }
        sTextViewHooked = true;
        try {
            XposedHelpers.findAndHookMethod(android.widget.TextView.class, "setText", new Object[]{CharSequence.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam textParam) throws Throwable {
                    View trackedTv = sCurrentTrackTvRef != null ? sCurrentTrackTvRef.get() : null;
                    if (trackedTv == null || textParam.thisObject != trackedTv) {
                        return;
                    }
                    View widgetObj = sCurrentWidgetRef != null ? sCurrentWidgetRef.get() : null;
                    if (widgetObj != null) {
                        MusicCoverFlipHook.onTrackOrAlbumChanged(widgetObj, null);
                    }
                }
            }});
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookImageViewSetters(Class<?> cls) {
        synchronized (MusicCoverFlipHook.class) {
            if (sHookedClasses.add(cls)) {
                XposedHelpers.findAndHookMethod(cls, "setImageBitmap", new Object[]{Bitmap.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.10
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        if (MusicCoverFlipHook.sFlipState == 0) {
                            return;
                        }
                        if (MusicCoverFlipHook.handleIncomingCover(param.thisObject, (Bitmap) param.args[0], null, 0)) {
                            param.setResult((Object) null);
                        }
                    }
                }});
                XposedHelpers.findAndHookMethod(cls, "setImageDrawable", new Object[]{Drawable.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.11
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        if (MusicCoverFlipHook.sFlipState == 0) {
                            return;
                        }
                        if (MusicCoverFlipHook.handleIncomingCover(param.thisObject, null, (Drawable) param.args[0], 0)) {
                            param.setResult((Object) null);
                        }
                    }
                }});
                XposedHelpers.findAndHookMethod(cls, "setImageResource", new Object[]{Integer.TYPE, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.12
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        if (MusicCoverFlipHook.sFlipState == 0) {
                            return;
                        }
                        int resId = ((Integer) param.args[0]).intValue();
                        if (MusicCoverFlipHook.handleIncomingCover(param.thisObject, null, null, resId)) {
                            param.setResult((Object) null);
                        }
                    }
                }});
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static boolean handleIncomingCover(Object targetView, Bitmap bitmap, Drawable drawable, int resId) {
        if (sApplyingPendingCover) {
            return false;
        }
        ImageView coverView = sCurrentCoverRef != null ? sCurrentCoverRef.get() : null;
        if (coverView == null || targetView != coverView) {
            return false;
        }
        if (sFlipState == 1) {
            sPendingBitmap = bitmap;
            sPendingDrawable = drawable;
            sPendingResId = resId;
            sHasPendingCover = true;
            return true;
        } else if (sFlipState == 2) {
            sPendingBitmap = bitmap;
            sPendingDrawable = drawable;
            sPendingResId = resId;
            sHasPendingCover = true;
            coverView.post(new Runnable() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.13
                @Override // java.lang.Runnable
                public void run() {
                    MusicCoverFlipHook.applyPendingCoverAndLaunchEnter();
                }
            });
            return true;
        } else {
            return false;
        }
    }

    /** 3rd-party apps give no album path, so the big card keeps the default note: paint the real art instead. */
    public static void scheduleFallbackCover(final Object widgetObj) {
        try {
            final ImageView cover = (ImageView) XposedHelpers.getObjectField(widgetObj, "albumImageView");
            if (cover == null) {
                return;
            }
            // The widget lives in the systemuiplugin process where MusicIslandHook never sees the
            // package, so read it from the widget itself and only fall back to the shared field.
            String pkg = null;
            try {
                pkg = (String) XposedHelpers.getObjectField(widgetObj, "mPackageName");
            } catch (Throwable ignored) {
            }
            if (pkg == null || pkg.isEmpty()) {
                pkg = MusicIslandHook.sLastIslandPkg;
            }
            if (pkg == null || pkg.isEmpty() || pkg.startsWith("com.android.bbkmusic") || pkg.startsWith("com.vivo.")) {
                return;
            }
            final String artPkg = pkg;
            Runnable old = sFallbackCoverRunnable;
            ImageView oldCover = sFallbackCoverRef != null ? sFallbackCoverRef.get() : null;
            if (old != null && oldCover != null) {
                oldCover.removeCallbacks(old);
            }
            final int[] attempts = {0};
            final Runnable r = new Runnable() {
                @Override
                public void run() {
                    try {
                        if (!cover.isAttachedToWindow()) {
                            return;
                        }
                        // A cover flip is running: wait for it instead of dropping the new artwork.
                        if (sFlipState != 0) {
                            if (attempts[0]++ < 12) {
                                cover.postDelayed(this, 150L);
                            }
                            return;
                        }
                        Bitmap art = MusicIslandHook.getMediaArt(cover.getContext(), artPkg);
                        if (art == null || art.isRecycled()) {
                            return;
                        }
                        Drawable current = cover.getDrawable();
                        if (current instanceof android.graphics.drawable.BitmapDrawable) {
                            Bitmap shown = ((android.graphics.drawable.BitmapDrawable) current).getBitmap();
                            if (shown == art || (shown != null && !shown.isRecycled()
                                    && MusicIslandHook.bitmapFingerprint(shown) == MusicIslandHook.bitmapFingerprint(art))) {
                                return;
                            }
                        }
                        sApplyingPendingCover = true;
                        try {
                            cover.setImageBitmap(art);
                        } finally {
                            sApplyingPendingCover = false;
                        }
                    } catch (Throwable th) {
                    }
                }
            };
            sFallbackCoverRunnable = r;
            sFallbackCoverRef = new WeakReference<>(cover);
            cover.postDelayed(r, 150L);
            cover.postDelayed(r, 850L);
            cover.postDelayed(r, 1900L);
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void handleButtonTrackSwitch(Object widgetObj, int direction) {
        if (widgetObj == null) {
            return;
        }
        try {
            View widgetView = (View) widgetObj;
            Context ctx = widgetView.getContext();
            Bundle config = NeOriginConfig.getConfig(ctx);
            if (config == null || config.getBoolean("island_enabled", true)) {
                if (config == null || config.getBoolean("island_cover_flip_animation", true)) {
                    sCurrentWidgetRef = new WeakReference<>(widgetView);
                    ImageView coverView = getCoverView(widgetObj);
                    if (coverView == null) {
                        return;
                    }
                    sCurrentCoverRef = new WeakReference<>(coverView);
                    sPendingDirection = direction;
                    start3DFlipWithWobble(coverView, direction);
                }
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-MusicFlip: handleButtonTrackSwitch error: " + t);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void onIslandCardOpened(Object widgetObj) {
        sIslandExpanded = true;
        sIslandOpenTime = SystemClock.uptimeMillis();
        sPendingDirection = 0;
        sLastKnownTrackKey = getTrackKey(widgetObj);
        if (widgetObj != null && (widgetObj instanceof View)) {
            sCurrentWidgetRef = new WeakReference<>((View) widgetObj);
            com.z10cam.hooks.origin.rom.CustomHapticAndSpringHook.triggerIslandHaptic((View) widgetObj, true);
        }
        resetFlipState(widgetObj);
        schedulePlayStateSync(widgetObj, 250L);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void onTrackOrAlbumChanged(Object widgetObj, String newAlbumPath) {
        ImageView coverView;
        if (widgetObj == null) {
            return;
        }
        try {
            String currentKey = getTrackKey(widgetObj);
            if (newAlbumPath != null && !newAlbumPath.isEmpty()) {
                currentKey = currentKey + "|||p:" + newAlbumPath;
            }
            if (sLastKnownTrackKey == null) {
                sLastKnownTrackKey = currentKey;
            } else if (currentKey.equals(sLastKnownTrackKey)) {
            } else {
                sLastKnownTrackKey = currentKey;
                if (sFlipState == 0) {
                    long now = SystemClock.uptimeMillis();
                    if (sIslandExpanded && now - sIslandOpenTime >= 3500 && isWidgetExpandedAndVisible(widgetObj) && (coverView = getCoverView(widgetObj)) != null) {
                        start3DFlipWithWobble(coverView, 1);
                    }
                }
            }
            // Refresh the big card with the new track's artwork even when no album path is provided.
            MusicCoverFlipHook.scheduleFallbackCover(widgetObj);
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-MusicFlip: onTrackOrAlbumChanged error: " + t);
        }
    }

    /** Package whose media session the island currently shows. */
    private static String getWidgetPackage(Object widgetObj) {
        try {
            Object v = XposedHelpers.getObjectField(widgetObj, "mPackageName");
            if (v instanceof String && !((String) v).isEmpty()) {
                return (String) v;
            }
        } catch (Throwable ignored) {
        }
        return MusicIslandHook.sLastIslandPkg;
    }

    private static boolean isRomMusicPackage(String pkg) {
        return pkg == null || pkg.isEmpty()
                || pkg.startsWith("com.android.bbkmusic")
                || pkg.startsWith("com.vivo.");
    }

    private static MediaController findLiveController(Object widgetObj, String pkg) {
        Context ctx = widgetObj instanceof View ? ((View) widgetObj).getContext() : null;
        return MusicIslandHook.findMediaControllerForPackage(ctx, pkg);
    }

    private static boolean isControllerPlaying(MediaController mc) {
        try {
            PlaybackState ps = mc.getPlaybackState();
            if (ps == null) {
                return false;
            }
            int state = ps.getState();
            return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
                    || state == PlaybackState.STATE_FAST_FORWARDING || state == PlaybackState.STATE_REWINDING;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * The ROM forwards transport commands to its own music service (t4.d0), which ignores
     * third-party apps. Route them to the MediaController of the app actually shown on the island.
     *
     * @return 0 = let ROM handle, 1 = redirected cleanly, 2 = debounced duplicate (swallow).
     */
    private static int redirectTransportStatus(Object widgetObj, int action) {
        try {
            String pkg = getWidgetPackage(widgetObj);
            if (isRomMusicPackage(pkg)) {
                return 0;
            }
            long now = SystemClock.uptimeMillis();
            if (action == sLastTransportAction && now - sLastTransportMs < TRANSPORT_DEBOUNCE_MS) {
                return 2;
            }
            MediaController mc = findLiveController(widgetObj, pkg);
            if (mc == null) {
                return 0;
            }
            MediaController.TransportControls tc = mc.getTransportControls();
            if (tc == null) {
                return 0;
            }
            sLastTransportMs = now;
            sLastTransportAction = action;
            if (action > 0) {
                tc.skipToNext();
            } else if (action < 0) {
                tc.skipToPrevious();
            } else if (isControllerPlaying(mc)) {
                tc.pause();
            } else {
                tc.play();
            }
            schedulePlayStateSync(widgetObj, 400L);
            return 1;
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-MusicFlip: redirectTransport error: " + t);
            return 0;
        }
    }

    /** Mirrors the real playback state into the ROM control panel so the icon stops lying. */
    private static void syncPlayState(Object widgetObj) {
        try {
            String pkg = getWidgetPackage(widgetObj);
            if (isRomMusicPackage(pkg)) {
                return;
            }
            Object panel;
            try {
                panel = XposedHelpers.getObjectField(widgetObj, "musicControlPanelView");
            } catch (Throwable t) {
                return;
            }
            if (panel == null) {
                return;
            }
            MediaController mc = findLiveController(widgetObj, pkg);
            if (mc == null) {
                return;
            }
            boolean playing = isControllerPlaying(mc);
            Object white = XposedHelpers.getObjectField(panel, "isTextWhite");
            boolean textWhite = white instanceof Boolean && ((Boolean) white).booleanValue();
            java.lang.reflect.Method m = panel.getClass().getMethod(
                    "setIsPlayingForCard", boolean.class, boolean.class);
            m.invoke(panel, Boolean.valueOf(playing), Boolean.valueOf(textWhite));
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-MusicFlip: syncPlayState error: " + t);
        }
    }

    private static void schedulePlayStateSync(Object widgetObj, long delayMs) {
        if (!(widgetObj instanceof View)) {
            return;
        }
        final Object ref = widgetObj;
        ((View) widgetObj).postDelayed(new Runnable() {
            @Override
            public void run() {
                MusicCoverFlipHook.syncPlayState(ref);
            }
        }, delayMs);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static Object findParentWidget(View childView) {
        if (childView == null) {
            if (sCurrentWidgetRef != null) {
                return sCurrentWidgetRef.get();
            }
            return null;
        }
        for (ViewParent p = childView.getParent(); p != null; p = p.getParent()) {
            if (p.getClass().getName().contains("IslandMusicWidget")) {
                return p;
            }
        }
        return sCurrentWidgetRef != null ? sCurrentWidgetRef.get() : childView.getRootView();
    }

    private static ImageView getCoverView(Object widgetObj) {
        if (widgetObj == null) {
            if (sCurrentCoverRef != null) {
                return sCurrentCoverRef.get();
            }
            return null;
        }
        try {
            ImageView cover = (ImageView) XposedHelpers.getObjectField(widgetObj, "albumImageView");
            if (cover != null) {
                sCurrentCoverRef = new WeakReference<>(cover);
                return cover;
            }
        } catch (Throwable th) {
        }
        if (widgetObj instanceof View) {
            View v = (View) widgetObj;
            ImageView cover2 = (ImageView) v.findViewById(0x7f090052);
            if (cover2 != null) {
                sCurrentCoverRef = new WeakReference<>(cover2);
                return cover2;
            }
        }
        if (sCurrentCoverRef != null) {
            return sCurrentCoverRef.get();
        }
        return null;
    }

    private static String getTrackKey(Object widgetObj) {
        if (widgetObj == null) {
            return "";
        }
        try {
            String track = (String) XposedHelpers.getObjectField(widgetObj, "mTrackName");
            String artist = (String) XposedHelpers.getObjectField(widgetObj, "mArtistName");
            String path = (String) XposedHelpers.getObjectField(widgetObj, "albumImagePath");
            String id = (String) XposedHelpers.getObjectField(widgetObj, "mMusicId");
            return (track != null ? track : "") + ":::" + (artist != null ? artist : "") + ":::" + (path != null ? path : "") + ":::" + (id != null ? id : "");
        } catch (Throwable th) {
            return "";
        }
    }

    private static boolean isWidgetExpandedAndVisible(Object widgetObj) {
        if (widgetObj == null) {
            return false;
        }
        try {
            View v = (View) widgetObj;
            if (v.isShown()) {
                if (v.getVisibility() == 0) {
                    try {
                        Boolean isShow = (Boolean) XposedHelpers.getObjectField(widgetObj, "mIsShow");
                        if (isShow != null) {
                            if (!isShow.booleanValue()) {
                                return false;
                            }
                            return true;
                        }
                        return true;
                    } catch (Throwable th) {
                        return true;
                    }
                }
            }
            return false;
        } catch (Throwable th2) {
            return false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void cancelActiveAnimators() {
        if (sCurrentExitAnimator != null) {
            sCurrentExitAnimator.cancel();
            sCurrentExitAnimator = null;
        }
        if (sCurrentEnterAnimator != null) {
            sCurrentEnterAnimator.cancel();
            sCurrentEnterAnimator = null;
        }
    }

    public static void start3DFlipWithWobble(final ImageView coverView, final int direction) {
        if (coverView == null) {
            return;
        }
        coverView.post(new Runnable() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.14
            @Override // java.lang.Runnable
            public void run() {
                try {
                    MusicCoverFlipHook.cancelActiveAnimators();
                    if (MusicCoverFlipHook.sSafetyTimeoutRunnable != null) {
                        coverView.removeCallbacks(MusicCoverFlipHook.sSafetyTimeoutRunnable);
                        Runnable unused = MusicCoverFlipHook.sSafetyTimeoutRunnable = null;
                    }
                    float density = coverView.getResources().getDisplayMetrics().density;
                    if (density <= 0.0f) {
                        density = 1.0f;
                    }
                    coverView.setCameraDistance(4800.0f * density);
                    coverView.setRotation(0.0f);
                    ViewParent parent = coverView.getParent();
                    if (parent instanceof ViewGroup) {
                        ((ViewGroup) parent).setClipChildren(false);
                        ((ViewGroup) parent).setClipToPadding(false);
                    }
                    int w = coverView.getWidth();
                    int h = coverView.getHeight();
                    if (w > 0 && h > 0) {
                        coverView.setPivotX(w * 0.5f);
                        coverView.setPivotY(h * 0.5f);
                    }
                    WeakReference unused2 = MusicCoverFlipHook.sCurrentCoverRef = new WeakReference(coverView);
                    int unused3 = MusicCoverFlipHook.sPendingDirection = direction;
                    Bitmap unused4 = MusicCoverFlipHook.sPendingBitmap = null;
                    Drawable unused5 = MusicCoverFlipHook.sPendingDrawable = null;
                    int unused6 = MusicCoverFlipHook.sPendingResId = 0;
                    boolean unused7 = MusicCoverFlipHook.sHasPendingCover = false;
                    int unused8 = MusicCoverFlipHook.sFlipState = 1;
                    float dirFactor = direction > 0 ? 1.0f : -1.0f;
                    final float exitTargetRotationY = 90.0f * dirFactor;
                    ValueAnimator exitAnim = ValueAnimator.ofFloat(0.0f, 1.0f);
                    exitAnim.setDuration(200L);
                    exitAnim.setInterpolator(new AccelerateInterpolator(1.2f));
                    exitAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.14.1
                        @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                        public void onAnimationUpdate(ValueAnimator animation) {
                            float t = ((Float) animation.getAnimatedValue()).floatValue();
                            coverView.setRotationY(exitTargetRotationY * t);
                            float scale = 1.0f - (0.08f * t);
                            coverView.setScaleX(scale);
                            coverView.setScaleY(scale);
                            coverView.setAlpha(1.0f - (0.15f * t));
                        }
                    });
                    exitAnim.addListener(new AnimatorListenerAdapter() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.14.2
                        @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
                        public void onAnimationEnd(Animator animation) {
                            ValueAnimator unused9 = MusicCoverFlipHook.sCurrentExitAnimator = null;
                            coverView.setRotationY(exitTargetRotationY);
                            if (MusicCoverFlipHook.sHasPendingCover) {
                                MusicCoverFlipHook.applyPendingCoverAndLaunchEnter();
                                return;
                            }
                            int unused10 = MusicCoverFlipHook.sFlipState = 2;
                            Runnable unused11 = MusicCoverFlipHook.sSafetyTimeoutRunnable = new Runnable() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.14.2.1
                                @Override // java.lang.Runnable
                                public void run() {
                                    if (MusicCoverFlipHook.sFlipState == 2) {
                                        MusicCoverFlipHook.applyPendingCoverAndLaunchEnter();
                                    }
                                }
                            };
                            coverView.postDelayed(MusicCoverFlipHook.sSafetyTimeoutRunnable, 900L);
                        }
                    });
                    ValueAnimator unused9 = MusicCoverFlipHook.sCurrentExitAnimator = exitAnim;
                    exitAnim.start();
                } catch (Throwable t) {
                    XposedBridge.log("NeOrigin-MusicFlip: start3DFlipWithWobble run error: " + t);
                }
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Type inference failed for: r1v0, types: [android.graphics.Bitmap, android.graphics.drawable.Drawable] */
    public static void applyPendingCoverAndLaunchEnter() {
        float f;
        ImageView coverView = sCurrentCoverRef != null ? sCurrentCoverRef.get() : null;
        if (coverView == null) {
            sFlipState = 0;
            return;
        }
        if (sSafetyTimeoutRunnable != null) {
            coverView.removeCallbacks(sSafetyTimeoutRunnable);
            sSafetyTimeoutRunnable = null;
        }
        sApplyingPendingCover = true;
        try {
            if (sPendingBitmap != null) {
                coverView.setImageBitmap(sPendingBitmap);
            } else if (sPendingDrawable != null) {
                coverView.setImageDrawable(sPendingDrawable);
            } else if (sPendingResId != 0) {
                coverView.setImageResource(sPendingResId);
            }
        } finally {
            sApplyingPendingCover = false;
            sPendingBitmap = null;
            sPendingDrawable = null;
            sPendingResId = 0;
            sHasPendingCover = false;
        }
        float dirFactor2 = (sPendingDirection != 0 && sPendingDirection <= 0) ? -1.0f : 1.0f;
        float enterStartRotationY2 = (-dirFactor2) * 90.0f;
        completeEnterWithWobble(coverView, enterStartRotationY2, dirFactor2);
    }

    public static void completeEnterWithWobble(final ImageView coverView, final float startAngleY, float dirFactor) {
        if (coverView == null) {
            sFlipState = 0;
        } else {
            coverView.post(new Runnable() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.15
                @Override // java.lang.Runnable
                public void run() {
                    try {
                        int unused = MusicCoverFlipHook.sFlipState = 3;
                        coverView.setRotationY(startAngleY);
                        coverView.setRotation(0.0f);
                        coverView.setScaleX(0.92f);
                        coverView.setScaleY(0.92f);
                        coverView.setAlpha(0.85f);
                        final float overshootY = (-startAngleY) * 0.052f;
                        ValueAnimator enterAnim = ValueAnimator.ofFloat(0.0f, 1.0f);
                        enterAnim.setDuration(340L);
                        enterAnim.setInterpolator(new LinearInterpolator());
                        enterAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.15.1
                            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                            public void onAnimationUpdate(ValueAnimator animation) {
                                float scale;
                                float alpha;
                                float rotY;
                                float t = ((Float) animation.getAnimatedValue()).floatValue();
                                if (t < 0.45f) {
                                    float ease = 1.0f - ((float) Math.pow(1.0f - (t / 0.45f), 2.2d));
                                    rotY = (startAngleY * (1.0f - ease)) + (overshootY * ease);
                                    scale = (0.1f * ease) + 0.92f;
                                    alpha = (0.15f * ease) + 0.85f;
                                } else {
                                    float p = (t - 0.45f) / 0.55f;
                                    float decay = (float) Math.exp(p * (-4.5d));
                                    float wave = (float) Math.cos(p * 2.2d * 3.141592653589793d);
                                    float rotY2 = overshootY * decay * wave;
                                    scale = (0.02f * decay * ((float) Math.cos(p * 2.5d * 3.141592653589793d))) + 1.0f;
                                    alpha = 1.0f;
                                    rotY = rotY2;
                                }
                                coverView.setRotationY(rotY);
                                coverView.setRotation(0.0f);
                                coverView.setScaleX(scale);
                                coverView.setScaleY(scale);
                                coverView.setAlpha(alpha);
                            }
                        });
                        enterAnim.addListener(new AnimatorListenerAdapter() { // from class: com.nefanizzz.neorigin.core.hooks.MusicCoverFlipHook.15.2
                            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
                            public void onAnimationEnd(Animator animation) {
                                ValueAnimator unused2 = MusicCoverFlipHook.sCurrentEnterAnimator = null;
                                int unused3 = MusicCoverFlipHook.sFlipState = 0;
                                coverView.setRotationY(0.0f);
                                coverView.setRotation(0.0f);
                                coverView.setScaleX(1.0f);
                                coverView.setScaleY(1.0f);
                                coverView.setAlpha(1.0f);
                            }
                        });
                        ValueAnimator unused2 = MusicCoverFlipHook.sCurrentEnterAnimator = enterAnim;
                        enterAnim.start();
                    } catch (Throwable t) {
                        XposedBridge.log("NeOrigin-MusicFlip: completeEnterWithWobble error: " + t);
                        int unused3 = MusicCoverFlipHook.sFlipState = 0;
                    }
                }
            });
        }
    }

    public static void resetFlipState(Object widgetObj) {
        try {
            cancelActiveAnimators();
            if (sSafetyTimeoutRunnable != null) {
                ImageView coverView = sCurrentCoverRef != null ? sCurrentCoverRef.get() : null;
                if (coverView != null) {
                    coverView.removeCallbacks(sSafetyTimeoutRunnable);
                }
                sSafetyTimeoutRunnable = null;
            }
            ImageView cover = getCoverView(widgetObj);
            if (cover != null) {
                cover.setRotationY(0.0f);
                cover.setRotation(0.0f);
                cover.setScaleX(1.0f);
                cover.setScaleY(1.0f);
                cover.setAlpha(1.0f);
            }
            sFlipState = 0;
            sPendingBitmap = null;
            sPendingDrawable = null;
            sPendingResId = 0;
            sHasPendingCover = false;
            sPendingDirection = 0;
        } catch (Throwable th) {
        }
    }
}
