package com.z10cam.hooks.origin.compat.neorigin;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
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
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import com.z10cam.hooks.origin.SystemUiPowerState;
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
import java.util.concurrent.ConcurrentHashMap;

import kotlin.Unit;
import kotlin.jvm.functions.Function2;

/**
 * Event-driven bridge feeding both Control Center music cards inside plugin
 * `com.vivo.musicmixcard` (`com.android.systemui`):
 *   - 2x2 Control Center tile (`s1.h` + AIDL listener `s1.c`)
 *   - 4x2 Notification Center card (`s1.s` + AIDL listener `s1.n`)
 *
 * Zero background polling: uses MediaSessionManager.OnActiveSessionsChangedListener +
 * MediaController.Callback and gates all UI work on screen-on + view attached state.
 */
public final class MusicMixCardHook {
    private static final String TAG = "NeOrigin-CCMusic";
    private static final String PLUGIN_PKG = "com.vivo.musicmixcard";

    private static final Set<Class<?>> sHookedClasses =
            Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());
    private static final Set<Object> sHolders2x2 =
            Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    private static final Set<Object> sHolders4x2 =
            Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());

    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static final ThreadLocal<Boolean> sApplying = new ThreadLocal<>();

    private static volatile boolean sSessionListenerRegistered = false;
    private static volatile boolean sPowerListenerRegistered = false;
    private static volatile WeakReference<Context> sAppContextRef = new WeakReference<>(null);
    private static volatile MediaSessionManager sSessionManager = null;
    private static volatile MediaController sObservedController = null;

    private static volatile String sTitle = "";
    private static volatile String sArtist = "";
    private static volatile String sPkg = "";
    private static volatile String sTrackKey = "";
    private static volatile boolean sPlaying = false;
    private static volatile long sDurationMs = 0L;
    private static volatile long sPositionMs = 0L;
    private static volatile long sPositionUpdateTime = 0L;
    private static volatile float sPlaybackSpeed = 1.0f;

    private static volatile boolean sSeekTickScheduled = false;
    private static final Runnable sSeekTickRunnable = new Runnable() {
        @Override
        public void run() {
            sSeekTickScheduled = false;
            updateVisible4x2SeekBars();
        }
    };

    private static final MediaController.Callback sControllerCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            onMediaStateChanged();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            onMediaStateChanged();
        }

        @Override
        public void onSessionDestroyed() {
            rebindActiveController(null);
        }
    };

    private static final MediaSessionManager.OnActiveSessionsChangedListener sSessionsListener =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override
                public void onActiveSessionsChanged(List<MediaController> controllers) {
                    rebindActiveController(controllers);
                }
            };

    private MusicMixCardHook() {
    }

    public static void hook(ClassLoader cl) {
        if (cl == null) {
            return;
        }
        try {
            Class<?> holder2x2 = XposedHelpers.findClassIfExists("s1.h", cl);
            if (holder2x2 != null) {
                hookHolder2x2(holder2x2);
            }
            Class<?> listener2x2 = XposedHelpers.findClassIfExists("s1.c", cl);
            if (listener2x2 != null) {
                hookListener2x2(listener2x2);
            }
            Class<?> holder4x2 = XposedHelpers.findClassIfExists("s1.s", cl);
            if (holder4x2 != null) {
                hookHolder4x2(holder4x2);
            }
            Class<?> listener4x2 = XposedHelpers.findClassIfExists("s1.n", cl);
            if (listener4x2 != null) {
                hookListener4x2(listener4x2);
            }
            Class<?> manager = XposedHelpers.findClassIfExists("q1.g", cl);
            if (manager != null) {
                hookManager(manager);
            }
            XposedBridge.log(TAG + ": hooked music mix card plugin (2x2 + 4x2 event-driven)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook failed: " + t);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 2x2 Control Center tile (s1.h + s1.c)
    // ---------------------------------------------------------------------------------------------

    private static void hookHolder2x2(final Class<?> cls) {
        if (!sHookedClasses.add(cls)) {
            return;
        }
        try {
            XposedHelpers.findAndHookConstructor(cls, new Object[]{Context.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    registerHolder(param.thisObject, false);
                }
            }});
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": 2x2 ctor hook failed: " + t);
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "onAttachedToWindow", new Object[]{new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    registerHolder(param.thisObject, false);
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "onDetachedFromWindow", new Object[]{new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    unregisterHolder(param.thisObject, false);
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "onClick", new Object[]{View.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View v = (View) param.args[0];
                    if (v == null) {
                        return;
                    }
                    int action = actionForView(v);
                    if (action == Integer.MIN_VALUE) {
                        return;
                    }
                    if (handleTransport(v.getContext(), action)) {
                        param.setResult(null);
                    }
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "p", new Object[]{Boolean.TYPE, String.class, String.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    applyArtToHolder2x2(param.thisObject);
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "r", new Object[]{new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object holder = param.thisObject;
                    if (holder == null || sTitle == null || sTitle.isEmpty()) {
                        return;
                    }
                    if (!enterApply()) {
                        return;
                    }
                    try {
                        applyMetadataTo2x2(holder);
                    } finally {
                        exitApply();
                    }
                }
            }});
        } catch (Throwable ignored) {
        }
    }

    private static void hookListener2x2(final Class<?> cls) {
        if (!sHookedClasses.add(cls)) {
            return;
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "h", new Object[]{String.class, String.class, String.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (sTitle == null || sTitle.isEmpty()) {
                        return;
                    }
                    String incoming = (String) param.args[0];
                    if (incoming != null && !incoming.isEmpty() && !incoming.equals(sTitle)) {
                        return;
                    }
                    param.args[0] = sTitle;
                    param.args[1] = sArtist == null ? "" : sArtist;
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "f", new Object[]{Integer.TYPE, String.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (sPkg != null && !sPkg.isEmpty()) {
                        param.args[1] = sPkg;
                    }
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "j", new Object[]{Integer.TYPE, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (sObservedController != null) {
                        param.args[0] = sPlaying ? 3 : 0;
                    }
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "l", new Object[]{new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    final Object holder = holderOf(param.thisObject);
                    if (holder instanceof View) {
                        ((View) holder).post(new Runnable() {
                            @Override
                            public void run() {
                                applyTo2x2(holder, true);
                            }
                        });
                    }
                }
            }});
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 4x2 Notification Center card (s1.s + s1.n)
    // ---------------------------------------------------------------------------------------------

    private static void hookHolder4x2(final Class<?> cls) {
        if (!sHookedClasses.add(cls)) {
            return;
        }
        try {
            XposedHelpers.findAndHookConstructor(cls, new Object[]{Context.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    registerHolder(param.thisObject, true);
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "n", new Object[]{new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    unregisterHolder(param.thisObject, true);
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "setShowing", new Object[]{Boolean.TYPE, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(param.args[0])) {
                        registerHolder(param.thisObject, true);
                        applyTo4x2(param.thisObject, true);
                    }
                }
            }});
        } catch (Throwable ignored) {
        }
        // t(musicId, albumPath) resets cover to default note when path is empty; re-apply real cover after it.
        try {
            XposedHelpers.findAndHookMethod(cls, "t", new Object[]{String.class, String.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    applyArtTo4x2(param.thisObject);
                }
            }});
        } catch (Throwable ignored) {
        }
    }

    private static void hookListener4x2(final Class<?> cls) {
        if (!sHookedClasses.add(cls)) {
            return;
        }
        // s1.n.h(musicId, trackName, artistName)
        try {
            XposedHelpers.findAndHookMethod(cls, "h", new Object[]{String.class, String.class, String.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (sTitle == null || sTitle.isEmpty()) {
                        return;
                    }
                    String incomingTrack = (String) param.args[1];
                    if (incomingTrack != null && !incomingTrack.isEmpty() && !incomingTrack.equals(sTitle)) {
                        return;
                    }
                    param.args[0] = sTrackKey;
                    param.args[1] = sTitle;
                    param.args[2] = sArtist == null ? "" : sArtist;
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "f", new Object[]{Integer.TYPE, String.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (sPkg != null && !sPkg.isEmpty()) {
                        param.args[1] = sPkg;
                    }
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "j", new Object[]{Integer.TYPE, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (sObservedController != null) {
                        param.args[0] = sPlaying ? 3 : 0;
                    }
                }
            }});
        } catch (Throwable ignored) {
        }
        try {
            XposedHelpers.findAndHookMethod(cls, "l", new Object[]{new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    final Object holder = holderOf(param.thisObject);
                    if (holder instanceof View) {
                        ((View) holder).post(new Runnable() {
                            @Override
                            public void run() {
                                applyTo4x2(holder, true);
                            }
                        });
                    }
                }
            }});
        } catch (Throwable ignored) {
        }
    }

    private static void hookManager(final Class<?> cls) {
        if (!sHookedClasses.add(cls)) {
            return;
        }
        String[] names = {"v", "w", "x", "y"};
        int[] actions = {0, 0, 1, -1};
        for (int i = 0; i < names.length; i++) {
            final int action = actions[i];
            try {
                XposedHelpers.findAndHookMethod(cls, names[i], new Object[]{Context.class, String.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        Context ctx = (Context) param.args[0];
                        if (handleTransport(ctx, action)) {
                            param.setResult(null);
                        }
                    }
                }});
            } catch (Throwable ignored) {
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Event-driven session & power bookkeeping (zero polling!)
    // ---------------------------------------------------------------------------------------------

    private static void registerHolder(Object holder, boolean is4x2) {
        if (!(holder instanceof View)) {
            return;
        }
        View v = (View) holder;
        Context ctx = v.getContext();
        if (ctx != null) {
            Context app = ctx.getApplicationContext();
            sAppContextRef = new WeakReference<>(app != null ? app : ctx);
            ensureSessionListener(app != null ? app : ctx);
            ensurePowerListener();
        }
        Set<Object> set = is4x2 ? sHolders4x2 : sHolders2x2;
        synchronized (set) {
            set.add(holder);
        }
        final Object h = holder;
        final boolean f4x2 = is4x2;
        v.post(new Runnable() {
            @Override
            public void run() {
                if (f4x2) {
                    applyTo4x2(h, true);
                } else {
                    applyTo2x2(h, true);
                }
            }
        });
    }

    private static void unregisterHolder(Object holder, boolean is4x2) {
        Set<Object> set = is4x2 ? sHolders4x2 : sHolders2x2;
        synchronized (set) {
            set.remove(holder);
        }
    }

    private static synchronized void ensurePowerListener() {
        if (sPowerListenerRegistered) {
            return;
        }
        sPowerListenerRegistered = true;
        try {
            SystemUiPowerState.INSTANCE.addListener(new Function2<Boolean, Boolean, Unit>() {
                @Override
                public Unit invoke(Boolean screenOn, Boolean keyguard) {
                    if (Boolean.TRUE.equals(screenOn)) {
                        sHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                rebindActiveController(null);
                            }
                        });
                    }
                    return Unit.INSTANCE;
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static synchronized void ensureSessionListener(Context ctx) {
        if (sSessionListenerRegistered || ctx == null) {
            return;
        }
        try {
            MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) {
                return;
            }
            sSessionManager = msm;
            boolean registered = false;
            try {
                msm.addOnActiveSessionsChangedListener(
                        sSessionsListener,
                        new ComponentName(ctx, NotificationListenerService.class),
                        sHandler);
                registered = true;
            } catch (Throwable ignored) {
            }
            if (!registered) {
                try {
                    msm.addOnActiveSessionsChangedListener(sSessionsListener, null, sHandler);
                    registered = true;
                } catch (Throwable ignored) {
                }
            }
            sSessionListenerRegistered = registered;
            rebindActiveController(null);
        } catch (Throwable ignored) {
        }
    }

    private static void rebindActiveController(List<MediaController> supplied) {
        Context ctx = sAppContextRef.get();
        List<MediaController> sessions = supplied;
        if (sessions == null && ctx != null) {
            sessions = queryActiveSessions(ctx);
        }
        MediaController picked = pickThirdPartyController(sessions);
        MediaController prev = sObservedController;
        if (prev != picked) {
            if (prev != null) {
                try {
                    prev.unregisterCallback(sControllerCallback);
                } catch (Throwable ignored) {
                }
            }
            sObservedController = picked;
            if (picked != null) {
                try {
                    picked.registerCallback(sControllerCallback, sHandler);
                } catch (Throwable ignored) {
                }
            }
        }
        onMediaStateChanged();
    }

    private static void onMediaStateChanged() {
        MediaController mc = sObservedController;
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
        refreshSnapshot(mc);
        if (!SystemUiPowerState.INSTANCE.isScreenOn()) {
            return;
        }
        pushToAllHolders(false);
    }

    private static void pushToAllHolders(boolean force) {
        List<Object> snap2x2;
        synchronized (sHolders2x2) {
            snap2x2 = new ArrayList<>(sHolders2x2);
        }
        for (Object h : snap2x2) {
            try {
                applyTo2x2(h, force);
            } catch (Throwable ignored) {
            }
        }
        List<Object> snap4x2;
        synchronized (sHolders4x2) {
            snap4x2 = new ArrayList<>(sHolders4x2);
        }
        for (Object h : snap4x2) {
            try {
                applyTo4x2(h, force);
            } catch (Throwable ignored) {
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Apply to 2x2 holder (s1.h)
    // ---------------------------------------------------------------------------------------------

    private static void applyTo2x2(Object holder, boolean force) {
        if (!(holder instanceof View)) {
            return;
        }
        View view = (View) holder;
        if (!view.isAttachedToWindow() || !SystemUiPowerState.INSTANCE.isScreenOn()) {
            return;
        }
        Context ctx = view.getContext();
        if (ctx == null) {
            return;
        }
        if (sObservedController == null) {
            rebindActiveController(null);
        }
        if (sObservedController == null || sPkg.isEmpty()) {
            return;
        }
        String key = sTrackKey + "|" + sPlaying;
        String previous = (String) XposedHelpers.getAdditionalInstanceField(holder, "z10cc_key");
        if (force || !key.equals(previous)) {
            XposedHelpers.setAdditionalInstanceField(holder, "z10cc_key", key);
            XposedHelpers.setObjectField(holder, "x", sTitle);
            XposedHelpers.setObjectField(holder, "y", sArtist);
            XposedHelpers.setObjectField(holder, "z", sPkg);
            XposedHelpers.setBooleanField(holder, "u", sPlaying);
            callBindText(holder);
            try {
                XposedHelpers.callStaticMethod(holder.getClass(), "g", holder);
            } catch (Throwable ignored) {
            }
            enableSkipButtons(holder);
        }
        applyArtToImageView(holder, "s", ctx, sPkg);
    }

    private static void applyMetadataTo2x2(Object holder) {
        if (sTitle == null || sTitle.isEmpty()) {
            return;
        }
        XposedHelpers.setObjectField(holder, "x", sTitle);
        XposedHelpers.setObjectField(holder, "y", sArtist == null ? "" : sArtist);
        XposedHelpers.setBooleanField(holder, "u", sPlaying);
        callBindText(holder);
        try {
            XposedHelpers.callStaticMethod(holder.getClass(), "g", holder);
        } catch (Throwable ignored) {
        }
        enableSkipButtons(holder);
    }

    private static void applyArtToHolder2x2(Object holder) {
        if (!(holder instanceof View) || sPkg == null || sPkg.isEmpty()) {
            return;
        }
        Context ctx = ((View) holder).getContext();
        if (ctx != null) {
            applyArtToImageView(holder, "s", ctx, sPkg);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Apply to 4x2 holder (s1.s)
    // ---------------------------------------------------------------------------------------------

    private static void applyTo4x2(Object holder, boolean force) {
        if (!(holder instanceof View)) {
            return;
        }
        View view = (View) holder;
        if (!view.isAttachedToWindow() || !SystemUiPowerState.INSTANCE.isScreenOn()) {
            return;
        }
        Context ctx = view.getContext();
        if (ctx == null) {
            return;
        }
        if (sObservedController == null) {
            rebindActiveController(null);
        }
        if (sObservedController == null || sPkg.isEmpty()) {
            return;
        }
        String key = sTrackKey + "|" + sPlaying;
        String previous = (String) XposedHelpers.getAdditionalInstanceField(holder, "z10cc4x2_key");
        if (force || !key.equals(previous)) {
            XposedHelpers.setAdditionalInstanceField(holder, "z10cc4x2_key", key);
            try {
                XposedHelpers.setObjectField(holder, "z", sTitle);
                XposedHelpers.setObjectField(holder, "A", sArtist);
                XposedHelpers.setObjectField(holder, "Q", sPkg);
                XposedHelpers.setBooleanField(holder, "N", sPlaying);
                XposedHelpers.setIntField(holder, "y", sPlaying ? 3 : 0);
                XposedHelpers.setBooleanField(holder, "C", false);
            } catch (Throwable ignored) {
            }
            try {
                Object titleTv = XposedHelpers.getObjectField(holder, "q");
                if (titleTv != null && !sTitle.isEmpty()) {
                    XposedHelpers.callMethod(titleTv, "setText", sTitle);
                }
            } catch (Throwable ignored) {
            }
            try {
                Object artistTv = XposedHelpers.getObjectField(holder, "r");
                if (artistTv != null) {
                    XposedHelpers.callMethod(artistTv, "setText", sArtist);
                }
            } catch (Throwable ignored) {
            }
            try {
                Object panel = XposedHelpers.getObjectField(holder, "v");
                if (panel != null) {
                    XposedHelpers.callMethod(panel, "setPackageName", sPkg);
                    XposedHelpers.callMethod(panel, "setIsPlaying", sPlaying);
                }
            } catch (Throwable ignored) {
            }
        }
        applyArtToImageView(holder, "T", ctx, sPkg);
        applySeekBarTo4x2(holder);
        if (sPlaying && view.isShown() && !sSeekTickScheduled) {
            sSeekTickScheduled = true;
            sHandler.postDelayed(sSeekTickRunnable, 1000L);
        }
    }

    private static void applyArtTo4x2(Object holder) {
        if (!(holder instanceof View) || sPkg == null || sPkg.isEmpty()) {
            return;
        }
        Context ctx = ((View) holder).getContext();
        if (ctx != null) {
            applyArtToImageView(holder, "T", ctx, sPkg);
        }
    }

    private static void updateVisible4x2SeekBars() {
        if (!SystemUiPowerState.INSTANCE.isScreenOn() || !sPlaying || sDurationMs <= 0L) {
            return;
        }
        List<Object> snap;
        synchronized (sHolders4x2) {
            snap = new ArrayList<>(sHolders4x2);
        }
        boolean anyVisible = false;
        for (Object h : snap) {
            if (h instanceof View) {
                View v = (View) h;
                if (v.isAttachedToWindow() && v.isShown()) {
                    anyVisible = true;
                    applySeekBarTo4x2(h);
                }
            }
        }
        if (anyVisible && !sSeekTickScheduled) {
            sSeekTickScheduled = true;
            sHandler.postDelayed(sSeekTickRunnable, 1000L);
        }
    }

    private static void applySeekBarTo4x2(Object holder) {
        if (sDurationMs <= 0L) {
            return;
        }
        try {
            Object seekLayout = XposedHelpers.getObjectField(holder, "x");
            if (seekLayout == null) {
                return;
            }
            long pos = estimateCurrentPositionMs();
            XposedHelpers.setLongField(seekLayout, "k", sDurationMs);
            XposedHelpers.setLongField(seekLayout, "l", pos);
            XposedHelpers.setBooleanField(seekLayout, "q", true);
            XposedHelpers.setBooleanField(seekLayout, "r", true);
            int progress = (int) Math.min(10000L, Math.max(0L, (pos * 10000L) / sDurationMs));
            Object sb = XposedHelpers.getObjectField(seekLayout, "h");
            if (sb != null) {
                XposedHelpers.callMethod(sb, "setProgress", progress);
            }
            Object curTv = XposedHelpers.getObjectField(seekLayout, "i");
            if (curTv instanceof TextView) {
                ((TextView) curTv).setText(formatTime(pos));
            }
            Object durTv = XposedHelpers.getObjectField(seekLayout, "j");
            if (durTv instanceof TextView) {
                ((TextView) durTv).setText(formatTime(sDurationMs));
            }
        } catch (Throwable ignored) {
        }
    }

    private static long estimateCurrentPositionMs() {
        long pos = sPositionMs;
        if (sPlaying && sPositionUpdateTime > 0L) {
            long elapsed = SystemClock.elapsedRealtime() - sPositionUpdateTime;
            if (elapsed > 0L) {
                pos += (long) (elapsed * Math.max(0.5f, sPlaybackSpeed));
            }
        }
        if (sDurationMs > 0L) {
            pos = Math.min(sDurationMs, Math.max(0L, pos));
        }
        return pos;
    }

    private static String formatTime(long ms) {
        if (ms < 0L) {
            return "00:00";
        }
        long totalSec = ms / 1000L;
        long min = totalSec / 60L;
        long sec = totalSec % 60L;
        return String.format(Locale.US, "%02d:%02d", min, sec);
    }

    // ---------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------

    private static void applyArtToImageView(Object holder, String fieldName, Context ctx, String pkg) {
        if (pkg == null || pkg.isEmpty() || isRomPackage(pkg)) {
            return;
        }
        Bitmap art = MusicIslandHook.getMediaArt(ctx, pkg);
        if (art == null || art.isRecycled()) {
            return;
        }
        try {
            Object cover = XposedHelpers.getObjectField(holder, fieldName);
            if (!(cover instanceof ImageView)) {
                return;
            }
            ImageView iv = (ImageView) cover;
            Drawable current = iv.getDrawable();
            if (current instanceof BitmapDrawable && ((BitmapDrawable) current).getBitmap() == art) {
                return;
            }
            iv.setImageBitmap(art);
        } catch (Throwable ignored) {
        }
    }

    private static boolean enterApply() {
        if (Boolean.TRUE.equals(sApplying.get())) {
            return false;
        }
        sApplying.set(Boolean.TRUE);
        return true;
    }

    private static void exitApply() {
        sApplying.remove();
    }

    private static void callBindText(Object holder) {
        if (!enterApply()) {
            return;
        }
        try {
            XposedHelpers.callMethod(holder, "r");
        } catch (Throwable ignored) {
        } finally {
            exitApply();
        }
    }

    private static void enableSkipButtons(Object holder) {
        try {
            Object prev = XposedHelpers.getObjectField(holder, "F");
            if (prev instanceof ImageButton) {
                ((ImageButton) prev).setEnabled(true);
                ((ImageButton) prev).setAlpha(1.0f);
            }
            Object next = XposedHelpers.getObjectField(holder, "G");
            if (next instanceof ImageButton) {
                ((ImageButton) next).setEnabled(true);
                ((ImageButton) next).setAlpha(1.0f);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void refreshSnapshot(MediaController mc) {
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
                sPositionUpdateTime = ps.getLastPositionUpdateTime();
                sPlaybackSpeed = ps.getPlaybackSpeed() > 0f ? ps.getPlaybackSpeed() : 1.0f;
            } else {
                sPlaying = false;
                sPositionMs = 0L;
                sPositionUpdateTime = 0L;
            }
            sTrackKey = sPkg + "|" + sTitle + "|" + sArtist + "|" + sDurationMs;
        } catch (Throwable ignored) {
            sTitle = "";
            sArtist = "";
            sPkg = "";
            sTrackKey = "";
            sPlaying = false;
            sDurationMs = 0L;
        }
    }

    private static List<MediaController> queryActiveSessions(Context ctx) {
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
        List<MediaController> sessions = null;
        if (ctx != null) {
            try {
                sessions = msm.getActiveSessions(new ComponentName(ctx, NotificationListenerService.class));
            } catch (Throwable ignored) {
            }
        }
        if (sessions == null || sessions.isEmpty()) {
            try {
                sessions = msm.getActiveSessions(null);
            } catch (Throwable ignored) {
            }
        }
        return sessions;
    }

    private static MediaController pickThirdPartyController(List<MediaController> sessions) {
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

    private static boolean handleTransport(Context ctx, int action) {
        MediaController mc = sObservedController;
        if (mc == null && ctx != null) {
            rebindActiveController(null);
            mc = sObservedController;
        }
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
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": transport failed: " + t);
            return false;
        }
    }

    private static boolean isPlaying(MediaController mc) {
        try {
            PlaybackState ps = mc.getPlaybackState();
            if (ps == null) {
                return false;
            }
            int state = ps.getState();
            return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING;
        } catch (Throwable t) {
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

    private static Object holderOf(Object listener) {
        if (listener == null) {
            return null;
        }
        try {
            return XposedHelpers.getObjectField(listener, "a");
        } catch (Throwable t) {
            return null;
        }
    }

    private static int actionForView(View v) {
        int id = v.getId();
        Context ctx = v.getContext();
        if (ctx == null) {
            return Integer.MIN_VALUE;
        }
        android.content.res.Resources res = ctx.getResources();
        int play = res.getIdentifier("ib_play_pause", "id", PLUGIN_PKG);
        int prev = res.getIdentifier("ib_prev_song", "id", PLUGIN_PKG);
        int next = res.getIdentifier("ib_next_song", "id", PLUGIN_PKG);
        if (id == play) {
            return 0;
        }
        if (id == prev) {
            return -1;
        }
        if (id == next) {
            return 1;
        }
        return Integer.MIN_VALUE;
    }
}
