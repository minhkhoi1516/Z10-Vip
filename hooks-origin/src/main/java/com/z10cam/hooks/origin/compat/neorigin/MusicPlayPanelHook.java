package com.z10cam.hooks.origin.compat.neorigin;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.TextView;

import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Feeds the expanded floating Music Play Panel (`MusicPlayPanel` inside `com.vivo.musicwidgetmix`,
 * opened from the Control Center music card or Origin Island) with active third-party player info:
 * real track title (never "System UI"), artist, large rounded album art, source app icon,
 * play/pause/prev/next controls, and live seekbar progress while the panel is visible.
 *
 * Strictly event-driven with MediaSessionManager + MediaController.Callback; zero work when hidden.
 */
public final class MusicPlayPanelHook {
    private static final String TAG = "NeOrigin-MusicPanel";
    private static final String CLASS_PLAY_PANEL = "com.vivo.musicwidgetmix.view.steep.cardview.MusicPlayPanel";
    private static final String CLASS_SEEKBAR = "com.vivo.musicwidgetmix.view.SeekBarLayout";

    private static volatile boolean sHooked = false;
    private static volatile boolean sListenerRegistered = false;
    private static final Set<Object> sPanels =
            Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static final ThreadLocal<Boolean> sApplying = new ThreadLocal<>();

    private static volatile WeakReference<Context> sAppCtxRef = new WeakReference<>(null);
    private static volatile MediaSessionManager sSessionManager = null;
    private static volatile MediaController sActiveController = null;

    private static volatile String sTitle = "";
    private static volatile String sArtist = "";
    private static volatile String sPkg = "";
    private static volatile String sTrackKey = "";
    private static volatile boolean sPlaying = false;
    private static volatile long sDurationMs = 0L;
    private static volatile long sPositionMs = 0L;
    private static volatile long sPositionAt = 0L;
    private static volatile float sSpeed = 1.0f;

    private static volatile boolean sSeekScheduled = false;
    private static final Runnable sSeekTick = new Runnable() {
        @Override
        public void run() {
            sSeekScheduled = false;
            tickVisibleSeekBars();
        }
    };

    private static final MediaController.Callback sMcCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            onSessionUpdated();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            onSessionUpdated();
        }

        @Override
        public void onSessionDestroyed() {
            rebindSession(null);
        }
    };

    private static final MediaSessionManager.OnActiveSessionsChangedListener sSessionsListener =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override
                public void onActiveSessionsChanged(List<MediaController> controllers) {
                    rebindSession(controllers);
                }
            };

    private MusicPlayPanelHook() {
    }

    public static synchronized void hook(ClassLoader cl) {
        if (sHooked || cl == null) {
            return;
        }
        Class<?> panelCls = XposedHelpers.findClassIfExists(CLASS_PLAY_PANEL, cl);
        if (panelCls == null) {
            return;
        }
        sHooked = true;
        try {
            XposedBridge.hookAllConstructors(panelCls, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    registerPanel(param.thisObject);
                }
            });
            XposedBridge.hookAllMethods(panelCls, "initState", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    registerPanel(param.thisObject);
                    applyToPanel(param.thisObject, true);
                }
            });
            XposedBridge.hookAllMethods(panelCls, "panelVisibilityChanged", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args != null && param.args.length > 0 && Boolean.TRUE.equals(param.args[0])) {
                        registerPanel(param.thisObject);
                        rebindSession(null);
                        applyToPanel(param.thisObject, true);
                    }
                }
            });
            XposedBridge.hookAllMethods(panelCls, "onMusicCardStateChanged", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args != null && param.args.length > 0 && Boolean.TRUE.equals(param.args[0])) {
                        registerPanel(param.thisObject);
                        rebindSession(null);
                        applyToPanel(param.thisObject, true);
                    }
                }
            });
            XposedBridge.hookAllMethods(panelCls, "releaseView", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    unregisterPanel(param.thisObject);
                }
            });
            XposedBridge.hookAllMethods(panelCls, "onMusicInfoChanged", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (sActiveController == null || sTitle.isEmpty()) {
                        return;
                    }
                    if (param.args != null && param.args.length >= 3) {
                        String incoming = param.args[1] instanceof String ? (String) param.args[1] : "";
                        if (incoming.isEmpty() || incoming.equals(sTitle)) {
                            param.args[0] = sTrackKey;
                            param.args[1] = sTitle;
                            param.args[2] = sArtist;
                        }
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    applyCoverAndSeek(param.thisObject);
                }
            });
            XposedBridge.hookAllMethods(panelCls, "refreshMusicInfo", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!Boolean.TRUE.equals(sApplying.get()) && sActiveController != null && !sTitle.isEmpty()) {
                        applyToPanel(param.thisObject, false);
                    }
                }
            });
            XposedBridge.hookAllMethods(panelCls, "updateDefaltImage", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    applyCoverToPanel(param.thisObject);
                }
            });
            XposedBridge.hookAllMethods(panelCls, "updateImage", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    String path = (param.args != null && param.args.length > 0 && param.args[0] instanceof String)
                            ? (String) param.args[0] : "";
                    if (path.isEmpty()) {
                        applyCoverToPanel(param.thisObject);
                    }
                }
            });
            XposedBridge.hookAllMethods(panelCls, "onPlayStateChanged", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (sActiveController != null && param.args != null && param.args.length > 0) {
                        param.args[0] = sPlaying ? 3 : 0;
                    }
                }
            });
            XposedBridge.hookAllMethods(panelCls, "onPlayPauseClicked", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (dispatchTransport(param.thisObject, 0)) {
                        param.setResult(null);
                    }
                }
            });
            XposedBridge.hookAllMethods(panelCls, "onPlayNextClicked", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (dispatchTransport(param.thisObject, 1)) {
                        param.setResult(null);
                    }
                }
            });
            XposedBridge.hookAllMethods(panelCls, "onPlayPrevClicked", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (dispatchTransport(param.thisObject, -1)) {
                        param.setResult(null);
                    }
                }
            });
            hookSeekBar(cl);
            XposedBridge.log(TAG + ": hooked MusicPlayPanel successfully");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook error: " + t);
        }
    }

    private static void hookSeekBar(ClassLoader cl) {
        Class<?> sbCls = XposedHelpers.findClassIfExists(CLASS_SEEKBAR, cl);
        if (sbCls == null) {
            return;
        }
        try {
            XposedBridge.hookAllMethods(sbCls, "musicInfoChanged", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    applySeekBar(param.thisObject);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Registration & MediaSession tracking
    // ---------------------------------------------------------------------------------------------

    private static void registerPanel(Object panel) {
        if (!(panel instanceof View)) {
            return;
        }
        Context ctx = ((View) panel).getContext();
        if (ctx != null) {
            Context app = ctx.getApplicationContext();
            Context target = app != null ? app : ctx;
            sAppCtxRef = new WeakReference<>(target);
            ensureSessionListener(target);
        }
        synchronized (sPanels) {
            sPanels.add(panel);
        }
    }

    private static void unregisterPanel(Object panel) {
        synchronized (sPanels) {
            sPanels.remove(panel);
        }
    }

    private static synchronized void ensureSessionListener(Context ctx) {
        if (sListenerRegistered || ctx == null) {
            return;
        }
        try {
            MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) {
                return;
            }
            sSessionManager = msm;
            boolean ok = false;
            try {
                msm.addOnActiveSessionsChangedListener(
                        sSessionsListener,
                        new ComponentName(ctx, NotificationListenerService.class),
                        sHandler);
                ok = true;
            } catch (Throwable ignored) {
            }
            if (!ok) {
                try {
                    msm.addOnActiveSessionsChangedListener(sSessionsListener, null, sHandler);
                    ok = true;
                } catch (Throwable ignored) {
                }
            }
            sListenerRegistered = ok;
            rebindSession(null);
        } catch (Throwable ignored) {
        }
    }

    private static void rebindSession(List<MediaController> supplied) {
        List<MediaController> sessions = supplied;
        Context ctx = sAppCtxRef.get();
        if (sessions == null && ctx != null) {
            sessions = querySessions(ctx);
        }
        MediaController picked = pickThirdParty(sessions);
        MediaController prev = sActiveController;
        if (prev != picked) {
            if (prev != null) {
                try {
                    prev.unregisterCallback(sMcCallback);
                } catch (Throwable ignored) {
                }
            }
            sActiveController = picked;
            if (picked != null) {
                try {
                    picked.registerCallback(sMcCallback, sHandler);
                } catch (Throwable ignored) {
                }
            }
        }
        onSessionUpdated();
    }

    private static void onSessionUpdated() {
        MediaController mc = sActiveController;
        if (mc == null) {
            sTitle = "";
            sArtist = "";
            sPkg = "";
            sTrackKey = "";
            sPlaying = false;
            sDurationMs = 0L;
            sPositionMs = 0L;
            return;
        }
        snapshot(mc);
        List<Object> snap;
        synchronized (sPanels) {
            snap = new ArrayList<>(sPanels);
        }
        for (Object p : snap) {
            if (p instanceof View && ((View) p).isShown()) {
                applyToPanel(p, false);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Binding UI onto MusicPlayPanel
    // ---------------------------------------------------------------------------------------------

    private static void applyToPanel(Object panel, boolean force) {
        if (!(panel instanceof View)) {
            return;
        }
        if (sActiveController == null) {
            Context ctx = ((View) panel).getContext();
            if (ctx != null) {
                sAppCtxRef = new WeakReference<>(ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx);
                rebindSession(null);
            }
        }
        if (sActiveController == null || sPkg.isEmpty()) {
            return;
        }
        if (Boolean.TRUE.equals(sApplying.get())) {
            return;
        }
        sApplying.set(Boolean.TRUE);
        try {
            String key = sTrackKey + "|" + sPlaying;
            String prev = (String) XposedHelpers.getAdditionalInstanceField(panel, "z10mp_key");
            if (force || !key.equals(prev)) {
                XposedHelpers.setAdditionalInstanceField(panel, "z10mp_key", key);
                try {
                    XposedHelpers.setObjectField(panel, "mTrackName", sTitle);
                    XposedHelpers.setObjectField(panel, "mArtistName", sArtist);
                    XposedHelpers.setObjectField(panel, "playPackageName", sPkg);
                    XposedHelpers.setBooleanField(panel, "isPlaying", sPlaying);
                    XposedHelpers.setIntField(panel, "currentPlayState", sPlaying ? 3 : 0);
                    XposedHelpers.setBooleanField(panel, "isNotAuth", false);
                } catch (Throwable ignored) {
                }
                try {
                    Object titleTv = XposedHelpers.getObjectField(panel, "mTrackNameTv");
                    if (titleTv != null && !sTitle.isEmpty()) {
                        XposedHelpers.callMethod(titleTv, "setText", sTitle);
                    }
                } catch (Throwable ignored) {
                }
                try {
                    Object artistTv = XposedHelpers.getObjectField(panel, "mArtistNameTv");
                    if (artistTv != null) {
                        XposedHelpers.callMethod(artistTv, "setText", sArtist);
                        if (artistTv instanceof View) {
                            ((View) artistTv).setVisibility(sArtist.isEmpty() ? View.INVISIBLE : View.VISIBLE);
                        }
                    }
                } catch (Throwable ignored) {
                }
                try {
                    Object ctrl = XposedHelpers.getObjectField(panel, "musicControlPanelView");
                    if (ctrl != null) {
                        XposedHelpers.callMethod(ctrl, "setPackageName", sPkg);
                        XposedHelpers.callMethod(ctrl, "setMusicAppInfo", sPkg);
                        XposedHelpers.callMethod(ctrl, "setIsPlaying", sPlaying);
                    }
                } catch (Throwable ignored) {
                }
            }
            applyCoverAndSeek(panel);
            if (sPlaying && ((View) panel).isShown() && !sSeekScheduled) {
                sSeekScheduled = true;
                sHandler.postDelayed(sSeekTick, 1000L);
            }
        } finally {
            sApplying.remove();
        }
    }

    private static void applyCoverAndSeek(Object panel) {
        applyCoverToPanel(panel);
        try {
            Object sb = XposedHelpers.getObjectField(panel, "mSeekbarLayout");
            if (sb != null) {
                applySeekBar(sb);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applyCoverToPanel(Object panel) {
        if (!(panel instanceof View) || sPkg == null || sPkg.isEmpty() || isRomPackage(sPkg)) {
            return;
        }
        Context ctx = ((View) panel).getContext();
        Bitmap art = MusicIslandHook.getMediaArt(ctx, sPkg);
        if (art == null || art.isRecycled()) {
            return;
        }
        try {
            Object cover = XposedHelpers.getObjectField(panel, "mIvSongCover");
            if (!(cover instanceof ImageView)) {
                return;
            }
            ImageView iv = (ImageView) cover;
            Drawable cur = iv.getDrawable();
            if (cur instanceof BitmapDrawable && ((BitmapDrawable) cur).getBitmap() == art) {
                return;
            }
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(art);
            final float radiusPx = (ctx != null ? ctx.getResources().getDisplayMetrics().density : 3.0f) * 18.0f;
            iv.setClipToOutline(true);
            iv.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void tickVisibleSeekBars() {
        if (!sPlaying || sDurationMs <= 0L) {
            return;
        }
        List<Object> snap;
        synchronized (sPanels) {
            snap = new ArrayList<>(sPanels);
        }
        boolean anyVisible = false;
        for (Object panel : snap) {
            if (panel instanceof View && ((View) panel).isAttachedToWindow() && ((View) panel).isShown()) {
                anyVisible = true;
                try {
                    Object sb = XposedHelpers.getObjectField(panel, "mSeekbarLayout");
                    if (sb != null) {
                        applySeekBar(sb);
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        if (anyVisible && !sSeekScheduled) {
            sSeekScheduled = true;
            sHandler.postDelayed(sSeekTick, 1000L);
        }
    }

    private static void applySeekBar(Object seekLayout) {
        if (seekLayout == null || sDurationMs <= 0L) {
            return;
        }
        try {
            long pos = estimatePosMs();
            XposedHelpers.setLongField(seekLayout, "mDuration", sDurationMs);
            XposedHelpers.setBooleanField(seekLayout, "isSupportTimeInfo", true);
            XposedHelpers.setBooleanField(seekLayout, "isSupportSeek", true);
            XposedHelpers.setObjectField(seekLayout, "currentPkgName", sPkg);
            int progress = (int) Math.min(10000L, Math.max(0L, (pos * 10000L) / sDurationMs));
            Object sb = XposedHelpers.getObjectField(seekLayout, "mSeekbar");
            if (sb != null) {
                XposedHelpers.callMethod(sb, "setProgress", progress);
            }
            Object curTv = XposedHelpers.getObjectField(seekLayout, "mCurTv");
            if (curTv instanceof TextView) {
                ((TextView) curTv).setText(formatTime(pos));
            }
            Object durTv = XposedHelpers.getObjectField(seekLayout, "mDurationTv");
            if (durTv instanceof TextView) {
                ((TextView) durTv).setText(formatTime(sDurationMs));
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean dispatchTransport(Object panel, int action) {
        if (sActiveController == null && panel instanceof View) {
            Context ctx = ((View) panel).getContext();
            if (ctx != null) {
                sAppCtxRef = new WeakReference<>(ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx);
                rebindSession(null);
            }
        }
        MediaController mc = sActiveController;
        if (mc == null) {
            return false;
        }
        try {
            MediaController.TransportControls tc = mc.getTransportControls();
            if (tc == null) {
                return false;
            }
            if (action > 0) {
                tc.skipToNext();
            } else if (action < 0) {
                tc.skipToPrevious();
            } else if (isPlaying(mc)) {
                tc.pause();
            } else {
                tc.play();
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void snapshot(MediaController mc) {
        try {
            MediaMetadata md = mc.getMetadata();
            String title = pick(md, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            String artist = pick(md, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                    MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
            if ((title == null || title.isEmpty()) && md != null) {
                MediaDescription d = md.getDescription();
                if (d != null) {
                    if (title == null || title.isEmpty()) {
                        title = d.getTitle() == null ? "" : d.getTitle().toString();
                    }
                    if (artist == null || artist.isEmpty()) {
                        artist = d.getSubtitle() == null ? "" : d.getSubtitle().toString();
                    }
                }
            }
            sTitle = title == null ? "" : title;
            sArtist = artist == null ? "" : artist;
            sPkg = mc.getPackageName() == null ? "" : mc.getPackageName();
            long dur = 0L;
            if (md != null) {
                try {
                    dur = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
                } catch (Throwable ignored) {
                }
            }
            sDurationMs = Math.max(0L, dur);
            PlaybackState ps = mc.getPlaybackState();
            if (ps != null) {
                int st = ps.getState();
                sPlaying = (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING);
                sPositionMs = Math.max(0L, ps.getPosition());
                sPositionAt = ps.getLastPositionUpdateTime();
                sSpeed = ps.getPlaybackSpeed() > 0f ? ps.getPlaybackSpeed() : 1.0f;
            } else {
                sPlaying = false;
                sPositionMs = 0L;
                sPositionAt = 0L;
            }
            sTrackKey = sPkg + "|" + sTitle + "|" + sArtist + "|" + sDurationMs;
        } catch (Throwable ignored) {
        }
    }

    private static long estimatePosMs() {
        long pos = sPositionMs;
        if (sPlaying && sPositionAt > 0L) {
            long elapsed = SystemClock.elapsedRealtime() - sPositionAt;
            if (elapsed > 0L) {
                pos += (long) (elapsed * Math.max(0.5f, sSpeed));
            }
        }
        if (sDurationMs > 0L) {
            pos = Math.min(sDurationMs, Math.max(0L, pos));
        }
        return pos;
    }

    private static String formatTime(long ms) {
        long sec = Math.max(0L, ms) / 1000L;
        return String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L);
    }

    private static List<MediaController> querySessions(Context ctx) {
        MediaSessionManager msm = sSessionManager;
        if (msm == null && ctx != null) {
            try {
                msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
                sSessionManager = msm;
            } catch (Throwable ignored) {
            }
        }
        if (msm == null) {
            return null;
        }
        List<MediaController> list = null;
        try {
            list = msm.getActiveSessions(new ComponentName(ctx, NotificationListenerService.class));
        } catch (Throwable ignored) {
        }
        if (list == null || list.isEmpty()) {
            try {
                list = msm.getActiveSessions(null);
            } catch (Throwable ignored) {
            }
        }
        return list;
    }

    private static MediaController pickThirdParty(List<MediaController> sessions) {
        if (sessions == null || sessions.isEmpty()) {
            return null;
        }
        for (MediaController mc : sessions) {
            if (mc != null && isRomPackage(mc.getPackageName()) && isPlaying(mc)) {
                return null;
            }
        }
        MediaController fallback = null;
        for (MediaController mc : sessions) {
            if (mc == null || isRomPackage(mc.getPackageName())) {
                continue;
            }
            if (isPlaying(mc)) {
                return mc;
            }
            if (fallback == null && mc.getMetadata() != null) {
                fallback = mc;
            }
        }
        return fallback;
    }

    private static boolean isPlaying(MediaController mc) {
        try {
            PlaybackState ps = mc.getPlaybackState();
            if (ps == null) {
                return false;
            }
            int st = ps.getState();
            return st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isRomPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return true;
        }
        String p = pkg.toLowerCase(Locale.ROOT);
        return p.startsWith("com.android.bbkmusic")
                || p.startsWith("com.vivo.")
                || p.startsWith("com.android.systemui")
                || p.startsWith("com.z10cam");
    }

    private static String pick(MediaMetadata md, String... keys) {
        if (md == null) {
            return null;
        }
        for (String key : keys) {
            try {
                CharSequence cs = md.getText(key);
                if (cs != null && cs.length() > 0) {
                    return cs.toString();
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
