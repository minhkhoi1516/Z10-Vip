package com.z10cam.hooks.origin.compat.perspective;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.BlendMode;
import android.graphics.Camera;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.text.Layout;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;
import com.z10cam.core.model.OriginSystemConfig;
import com.z10cam.hooks.origin.OriginConfigHolder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Exact 1:1 port of Perspective Tilt engine (dev.perspective.Tilt)
 * with live enable / tilt / blur bridge to OriginConfigHolder.
 */
final class Tilt implements SensorEventListener {
    static final float BLUR_MAX_DP = 3.0f;
    private static final float BLUR_MIN_PX = 0.35f;
    static final long CALM_NS = 600000000L;
    static final float CAMERA_DP = 900.0f;
    static final long CHECK_MS = 400L;
    static final float DEADZONE_DEG = 0.7f;
    static final float FADE_IN_S = 0.6f;
    static final float FOLLOW_OMEGA = 20.0f;
    static final float GAIN = 0.55f;
    static final float MAX_DEG = 7.5f;
    static final float NEUTRAL_TAU_S = 2.4f;
    static final float RETURN_OMEGA = 6.0f;
    static final int SENSOR_PERIOD_US = 10000;
    private static final float SETTLED_DEG = 0.004f;
    private static final float SETTLED_SPEED = 0.02f;
    static final float SIGN_X = 1.0f;
    static final float SIGN_Y = -1.0f;
    static final float SLEEP_OMEGA = 8.5f;
    private static final String TAG = "Perspective";
    private boolean blurOff;
    private Context ctx;
    private boolean framePosted;
    private float goalX;
    private float goalY;
    private boolean hasNeutral;
    private KeyguardManager keyguard;
    private long lastFrameNs;
    private long lastNs;
    private long neutralNs;
    private PowerManager power;
    private boolean running;
    private Sensor sensor;
    private SensorManager sensors;
    private boolean settingFx;
    private boolean sleeping;
    private float vx;
    private float vy;
    private float x;
    private float y;
    private static final float[] RAMP_AT = {0.0f, 0.25f, 0.5f, 0.75f, 1.0f};
    private static final int[] RAMP_ALPHA = {0, 0x10000000, 0x40000000, 0x90000000, 0xFF000000};
    private static final Tilt I = new Tilt();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<View> listened = weakSet();
    private final Set<View> tracked = weakSet();
    private final Set<View> touched = weakSet();
    private final List<View> targets = new ArrayList<>();
    private final Runnable check = this::check;
    private final Choreographer.FrameCallback frame = this::onFrame;
    private final float[] q = new float[4];
    private final float[] q0 = new float[4];
    private final float[] rel = new float[4];
    private final View.OnAttachStateChangeListener clockListener = listener(false);
    private final View.OnAttachStateChangeListener textClockListener = listener(true);
    private final Set<View> blurred = weakSet();
    private final Set<View> foreignFx = weakSet();
    private final Map<View, Matrix> lastTurn = new WeakHashMap<>();
    private final Map<View, float[]> lastBlur = new WeakHashMap<>();
    private final Map<View, float[]> lastLook = new WeakHashMap<>();
    private final Map<View, Long> calmUntil = new WeakHashMap<>();
    private final Camera camera = new Camera();
    private final Matrix turn = new Matrix();
    private final Matrix anim = new Matrix();
    private final Matrix comb = new Matrix();
    private final float[] pt = new float[2];
    private final float[] mv = new float[9];
    private final RectF box = new RectF();
    private final RectF part = new RectF();
    private float omega = FOLLOW_OMEGA;
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            try {
                String a = i.getAction();
                if ("android.intent.action.SCREEN_OFF".equals(a)) {
                    Tilt.this.sleep();
                } else if ("android.intent.action.SCREEN_ON".equals(a)) {
                    Tilt.this.wake();
                } else {
                    Tilt.this.kick();
                }
            } catch (Throwable t) {
                Log.e(Tilt.TAG, "screen", t);
            }
        }
    };

    private Tilt() {
        OriginConfigHolder.addListener(this::kick);
    }

    private static boolean configEnabled() {
        return OriginConfigHolder.current().getPerspectiveEnabled();
    }

    private static float configMaxDeg() {
        float v = OriginConfigHolder.current().getPerspectiveMaxTiltDeg();
        return clamp(v > 0.0f ? v : MAX_DEG, 1.5f, 16.0f);
    }

    private static float configGain() {
        float v = OriginConfigHolder.current().getPerspectiveGain();
        return clamp(v > 0.0f ? v : GAIN, 0.1f, 1.2f);
    }

    private static boolean configBlurEnabled() {
        return OriginConfigHolder.current().getPerspectiveDepthBlur();
    }

    private static <T> Set<T> weakSet() {
        return Collections.newSetFromMap(new WeakHashMap<>());
    }

    static void track(final View v, final boolean textClock) {
        if (v == null) {
            return;
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            I.main.post(() -> Tilt.track(v, textClock));
            return;
        }
        try {
            I.listen(v, textClock);
        } catch (Throwable t) {
            Log.e(TAG, "track", t);
        }
    }

    static void goingToSleep() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            I.main.post(Tilt::goingToSleep);
            return;
        }
        try {
            I.sleep();
        } catch (Throwable t) {
            Log.e(TAG, "sleep", t);
        }
    }

    static void wakingUp() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            I.main.post(Tilt::wakingUp);
            return;
        }
        try {
            I.wake();
        } catch (Throwable t) {
            Log.e(TAG, "wake", t);
        }
    }

    static void renderEffectSet(View v, Object effect) {
        if (v == null || I.settingFx || Looper.myLooper() != Looper.getMainLooper()) {
            return;
        }
        I.blurred.remove(v);
        I.lastBlur.remove(v);
        if (effect == null) {
            I.foreignFx.remove(v);
        } else {
            I.foreignFx.add(v);
        }
    }

    private View.OnAttachStateChangeListener listener(final boolean textClock) {
        return new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                Tilt.this.attached(v, textClock);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                Tilt.this.detached(v);
            }
        };
    }

    private void listen(View v, boolean textClock) {
        if (this.listened.add(v)) {
            v.addOnAttachStateChangeListener(textClock ? this.textClockListener : this.clockListener);
            if (v.isAttachedToWindow()) {
                attached(v, textClock);
            }
        }
    }

    private void attached(View v, boolean textClock) {
        try {
            if (inAod(v)) {
                return;
            }
            if (textClock && !underKeyguard(v)) {
                return;
            }
            init(v.getContext());
            this.tracked.add(v);
            kick();
        } catch (Throwable t) {
            Log.e(TAG, "attach", t);
        }
    }

    private void detached(View v) {
        try {
            this.tracked.remove(v);
            if (this.targets.remove(v)) {
                reset(v);
            }
            kick();
        } catch (Throwable t) {
            Log.e(TAG, "detach", t);
        }
    }

    private static boolean inAod(View v) {
        for (ViewParent p = v.getParent(); p != null; p = p.getParent()) {
            if (p.getClass().getName().toLowerCase(Locale.ROOT).contains("aod")) {
                return true;
            }
        }
        return false;
    }

    private static boolean underKeyguard(View v) {
        for (ViewParent p = v.getParent(); p != null; p = p.getParent()) {
            String n = p.getClass().getName().toLowerCase(Locale.ROOT);
            if (n.contains("statusbar") || n.contains("notification") || n.contains("aod")
                    || n.contains("qspanel") || n.contains("quicksetting") || n.contains("qsfragment")) {
                return false;
            }
            if (n.contains("keyguard") || n.contains("lockscreen")) {
                return true;
            }
        }
        return false;
    }

    private void init(Context c) {
        if (this.ctx != null) {
            return;
        }
        Context app = c.getApplicationContext();
        this.ctx = app != null ? app : c;
        this.sensors = this.ctx.getSystemService(SensorManager.class);
        this.power = this.ctx.getSystemService(PowerManager.class);
        this.keyguard = this.ctx.getSystemService(KeyguardManager.class);
        if (this.sensors != null) {
            this.sensor = this.sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
            if (this.sensor == null) {
                this.sensor = this.sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            }
        }
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                this.ctx.registerReceiver(this.screen, f, null, this.main, Context.RECEIVER_EXPORTED);
            } else {
                this.ctx.registerReceiver(this.screen, f, null, this.main);
            }
        } catch (Throwable t) {
            Log.e(TAG, "screen receiver (falls back to view events)", t);
        }
        Log.i(TAG, "ready in " + this.ctx.getPackageName() + ", sensor: " + (this.sensor == null ? "none" : this.sensor.getName()));
    }

    private void kick() {
        this.main.removeCallbacks(this.check);
        this.main.post(this.check);
    }

    private void sleep() {
        if (this.sleeping) {
            return;
        }
        this.sleeping = true;
        this.main.removeCallbacks(this.check);
        dropBlur();
        release(SLEEP_OMEGA);
    }

    private void wake() {
        this.sleeping = false;
        if (!this.running) {
            snapStraight();
        }
        kick();
    }

    private void check() {
        this.main.removeCallbacks(this.check);
        try {
            boolean on = interactive();
            if (this.sleeping && on && com.z10cam.hooks.origin.SystemUiPowerState.INSTANCE.isScreenOn()) {
                this.sleeping = false;
            }
            boolean lockedAndOn = on && locked();
            boolean want = configEnabled() && !this.sleeping && lockedAndOn && this.sensor != null && collect();
            if (want) {
                start();
            } else {
                release(on ? RETURN_OMEGA : SLEEP_OMEGA);
            }
            if (!lockedAndOn || this.sleeping || this.tracked.isEmpty() || !configEnabled()) {
                return;
            }
            this.main.postDelayed(this.check, CHECK_MS);
        } catch (Throwable t) {
            Log.e(TAG, "check", t);
            if (this.running && this.sensors != null) {
                this.sensors.unregisterListener(this);
            }
            this.running = false;
            snapStraight();
        }
    }

    private boolean interactive() {
        return this.power == null || this.power.isInteractive();
    }

    private boolean locked() {
        return this.keyguard == null || this.keyguard.isKeyguardLocked();
    }

    private boolean collect() {
        List<View> shown = new ArrayList<>();
        for (View v : this.tracked) {
            if (visible(v)) {
                shown.add(v);
            }
        }
        List<View> outer = new ArrayList<>();
        for (View v2 : shown) {
            if (!hasAncestorIn(v2, shown)) {
                outer.add(v2);
            }
        }
        Map<ViewParent, Integer> perParent = new HashMap<>();
        for (View v3 : outer) {
            perParent.merge(v3.getParent(), 1, Integer::sum);
        }
        Set<View> next = new LinkedHashSet<>();
        for (View v4 : outer) {
            ViewParent p = v4.getParent();
            Integer n = perParent.get(p);
            if (n == null || n <= 1 || !(p instanceof View) || screenSized((View) p)) {
                next.add(v4);
            } else {
                next.add((View) p);
            }
        }
        for (View old : this.targets) {
            if (!next.contains(old)) {
                reset(old);
            }
        }
        this.targets.clear();
        this.targets.addAll(next);
        return !this.targets.isEmpty();
    }

    private static boolean visible(View v) {
        return v.isAttachedToWindow() && v.isShown() && v.getWidth() > 0 && v.getHeight() > 0 && v.getAlpha() > 0.01f;
    }

    private static boolean hasAncestorIn(View v, List<View> views) {
        for (ViewParent p = v.getParent(); p != null; p = p.getParent()) {
            if ((p instanceof View) && views.contains(p)) {
                return true;
            }
        }
        return false;
    }

    private static boolean screenSized(View p) {
        View root = p.getRootView();
        return root != null && root.getWidth() > 0
                && p.getWidth() >= root.getWidth() * 0.9f
                && p.getHeight() >= root.getHeight() * 0.5f;
    }

    private void start() {
        this.omega = FOLLOW_OMEGA;
        if (this.running || this.sensors == null || this.sensor == null) {
            return;
        }
        this.hasNeutral = false;
        this.lastNs = 0L;
        this.goalY = 0.0f;
        this.goalX = 0.0f;
        this.running = this.sensors.registerListener(this, this.sensor, SENSOR_PERIOD_US, this.main);
        if (this.running) {
            Log.i(TAG, "3D clock tilt started on " + this.targets.size() + " view(s)");
            postFrame();
        }
    }

    private void release(float returnOmega) {
        boolean wasRunning = this.running;
        if (this.running) {
            this.sensors.unregisterListener(this);
            this.running = false;
        }
        this.hasNeutral = false;
        this.goalY = 0.0f;
        this.goalX = 0.0f;
        dropBlur();
        if (this.targets.isEmpty()) {
            snapStraight();
            return;
        }
        this.omega = wasRunning ? returnOmega : Math.max(this.omega, returnOmega);
        postFrame();
    }

    private void dropBlur() {
        if (this.blurred.isEmpty()) {
            return;
        }
        Iterator<View> it = new ArrayList<>(this.blurred).iterator();
        while (it.hasNext()) {
            View v = it.next();
            this.lastBlur.remove(v);
            setFx(v, null);
        }
    }

    private void snapStraight() {
        this.goalY = 0.0f;
        this.goalX = 0.0f;
        this.vy = 0.0f;
        this.vx = 0.0f;
        this.y = 0.0f;
        this.x = 0.0f;
        for (View v : this.targets) {
            reset(v);
        }
        this.targets.clear();
    }

    private void reset(View v) {
        if (this.touched.remove(v)) {
            v.setAnimationMatrix(null);
            this.lastTurn.remove(v);
            this.lastBlur.remove(v);
            this.lastLook.remove(v);
            this.calmUntil.remove(v);
            if (this.blurred.contains(v)) {
                setFx(v, null);
            }
        }
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (this.running) {
            try {
                SensorManager.getQuaternionFromVector(this.q, e.values);
                float dt = this.lastNs == 0 ? SETTLED_SPEED : clamp(((float) (e.timestamp - this.lastNs)) / 1.0E9f, 0.001f, 0.1f);
                this.lastNs = e.timestamp;
                if (!this.hasNeutral) {
                    System.arraycopy(this.q, 0, this.q0, 0, 4);
                    this.hasNeutral = true;
                    this.neutralNs = e.timestamp;
                    return;
                }
                if (dot(this.q0, this.q) < 0.0f) {
                    for (int i = 0; i < 4; i++) {
                        this.q[i] = -this.q[i];
                    }
                }
                float a = dt / (NEUTRAL_TAU_S + dt);
                for (int i2 = 0; i2 < 4; i2++) {
                    this.q0[i2] = this.q0[i2] + ((this.q[i2] - this.q0[i2]) * a);
                }
                normalize(this.q0);
                conjMul(this.q0, this.q, this.rel);
                if (this.rel[0] < 0.0f) {
                    for (int i3 = 0; i3 < 4; i3++) {
                        this.rel[i3] = -this.rel[i3];
                    }
                }
                float dx = (float) Math.toDegrees(Math.asin(clamp(this.rel[1], SIGN_Y, SIGN_X)) * 2.0d);
                float dy = (float) Math.toDegrees(Math.asin(clamp(this.rel[2], SIGN_Y, SIGN_X)) * 2.0d);
                float fade = smoothstep(clamp((((float) (e.timestamp - this.neutralNs)) / 1.0E9f) / FADE_IN_S, 0.0f, SIGN_X));
                float gain = configGain();
                float maxDeg = configMaxDeg();
                this.goalX = soft(gain * fade * deadzone(dx), maxDeg);
                this.goalY = soft((-gain) * fade * deadzone(dy), maxDeg);
            } catch (Throwable t) {
                Log.e(TAG, "sensor", t);
                release(RETURN_OMEGA);
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor s, int accuracy) {
    }

    private void postFrame() {
        if (this.framePosted) {
            return;
        }
        this.framePosted = true;
        this.lastFrameNs = 0L;
        Choreographer.getInstance().postFrameCallback(this.frame);
    }

    private void onFrame(long nowNs) {
        this.framePosted = false;
        try {
            float dt = this.lastFrameNs == 0 ? 0.016666668f : clamp(((float) (nowNs - this.lastFrameNs)) / 1.0E9f, 0.001f, 0.05f);
            this.lastFrameNs = nowNs;
            spring(true, this.goalX, dt);
            spring(false, this.goalY, dt);
            if (!this.running && settled()) {
                snapStraight();
                return;
            }
            apply();
            this.framePosted = true;
            Choreographer.getInstance().postFrameCallback(this.frame);
        } catch (Throwable t) {
            Log.e(TAG, "frame", t);
            snapStraight();
        }
    }

    private void spring(boolean isX, float goal, float dt) {
        float pos = (isX ? this.x : this.y) - goal;
        float vel = isX ? this.vx : this.vy;
        float e = (float) Math.exp((-this.omega) * dt);
        float c = ((this.omega * pos) + vel) * dt;
        float nPos = (pos + c) * e;
        float nVel = (vel - (this.omega * c)) * e;
        if (isX) {
            this.x = nPos + goal;
            this.vx = nVel;
            return;
        }
        this.y = nPos + goal;
        this.vy = nVel;
    }

    private boolean settled() {
        return Math.abs(this.x) < SETTLED_DEG
                && Math.abs(this.y) < SETTLED_DEG
                && Math.abs(this.vx) < SETTLED_SPEED
                && Math.abs(this.vy) < SETTLED_SPEED;
    }

    private void apply() {
        if (this.ctx == null) {
            return;
        }
        DisplayMetrics dm = this.ctx.getResources().getDisplayMetrics();
        this.camera.save();
        this.camera.setLocation(0.0f, 0.0f, (dm.density * (-CAMERA_DP)) / dm.densityDpi);
        this.camera.rotateX(this.x);
        this.camera.rotateY(this.y);
        this.camera.getMatrix(this.turn);
        this.camera.restore();
        float maxDeg = configMaxDeg();
        float strength = clamp(((float) Math.hypot(this.x, this.y)) / maxDeg, 0.0f, SIGN_X);
        float radius = dm.density * BLUR_MAX_DP * strength;
        boolean wantBlur = configBlurEnabled() && !this.blurOff;
        for (View v : this.targets) {
            this.touched.add(v);
            contentBox(v);
            Matrix own = v.getMatrix();
            this.pt[0] = this.box.centerX();
            this.pt[1] = this.box.centerY();
            own.mapPoints(this.pt);
            this.anim.set(this.turn);
            this.anim.preTranslate(-this.pt[0], -this.pt[1]);
            this.anim.postTranslate(this.pt[0], this.pt[1]);
            Matrix last = this.lastTurn.get(v);
            if (last == null || !last.equals(this.anim)) {
                v.setAnimationMatrix(this.anim);
                if (last == null) {
                    this.lastTurn.put(v, new Matrix(this.anim));
                } else {
                    last.set(this.anim);
                }
            }
            boolean calm = systemAnimating(v, this.lastFrameNs);
            if (wantBlur) {
                try {
                    if (this.running && !this.sleeping && !calm) {
                        blur(v, own, radius);
                    } else if (this.blurred.contains(v)) {
                        setFx(v, null);
                        this.lastBlur.remove(v);
                    }
                } catch (Throwable t) {
                    this.blurOff = true;
                    Log.e(TAG, "blur (off until System UI restarts)", t);
                    if (this.blurred.contains(v)) {
                        setFx(v, null);
                    }
                }
            } else if (this.blurred.contains(v)) {
                setFx(v, null);
                this.lastBlur.remove(v);
            }
        }
    }

    private boolean systemAnimating(View v, long nowNs) {
        float sx = SIGN_X;
        float sy = SIGN_X;
        float alpha = SIGN_X;
        View c = v;
        for (int depth = 0; c != null && depth < 24; depth++) {
            sx *= c.getScaleX();
            sy *= c.getScaleY();
            alpha *= c.getAlpha();
            ViewParent p = c.getParent();
            c = p instanceof View ? (View) p : null;
        }
        float h = this.box.height();
        float[] last = this.lastLook.get(v);
        boolean changed = last == null || Math.abs(last[0] - sx) > 0.001f || Math.abs(last[1] - sy) > 0.001f
                || Math.abs(last[2] - alpha) > 0.01f || Math.abs(last[3] - h) > 0.5f;
        if (last == null) {
            this.lastLook.put(v, new float[]{sx, sy, alpha, h});
        } else {
            last[0] = sx;
            last[1] = sy;
            last[2] = alpha;
            last[3] = h;
        }
        if (changed) {
            this.calmUntil.put(v, nowNs + CALM_NS);
        }
        Long until = this.calmUntil.get(v);
        return until != null && nowNs < until;
    }

    private void blur(View v, Matrix own, float radius) {
        if (this.foreignFx.contains(v)) {
            return;
        }
        float ux = 0.0f;
        float uy = 0.0f;
        if (radius >= BLUR_MIN_PX) {
            this.comb.set(own);
            this.comb.postConcat(this.anim);
            this.comb.getValues(this.mv);
            float len = (float) Math.hypot(this.mv[6], this.mv[7]);
            if (len > 1.0E-12f) {
                ux = this.mv[6] / len;
                uy = this.mv[7] / len;
            }
        }
        if (ux == 0.0f && uy == 0.0f) {
            if (this.blurred.contains(v)) {
                setFx(v, null);
            }
            this.lastBlur.remove(v);
            return;
        }
        float cx = this.box.centerX();
        float cy = this.box.centerY();
        float reach = Math.max(1.0f, ((Math.abs(ux) * this.box.width()) / 2.0f) + ((Math.abs(uy) * this.box.height()) / 2.0f));
        float ex = cx + (ux * reach);
        float ey = cy + (uy * reach);
        float[] last = this.lastBlur.get(v);
        if (last == null || !this.blurred.contains(v) || Math.abs(last[0] - radius) >= SETTLED_SPEED
                || Math.abs(last[1] - cx) >= 0.25f || Math.abs(last[2] - cy) >= 0.25f
                || Math.abs(last[3] - ex) >= 0.25f || Math.abs(last[4] - ey) >= 0.25f) {
            RenderEffect mask = RenderEffect.createShaderEffect(new LinearGradient(cx, cy, ex, ey, RAMP_ALPHA, RAMP_AT, Shader.TileMode.CLAMP));
            RenderEffect soft = RenderEffect.createBlendModeEffect(mask, RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL), BlendMode.SRC_IN);
            RenderEffect sharp = RenderEffect.createBlendModeEffect(mask, RenderEffect.createOffsetEffect(0.0f, 0.0f), BlendMode.SRC_OUT);
            setFx(v, RenderEffect.createBlendModeEffect(sharp, soft, BlendMode.PLUS));
            if (last == null) {
                this.lastBlur.put(v, new float[]{radius, cx, cy, ex, ey});
                return;
            }
            last[0] = radius;
            last[1] = cx;
            last[2] = cy;
            last[3] = ex;
            last[4] = ey;
        }
    }

    private void setFx(View v, RenderEffect fx) {
        this.settingFx = true;
        try {
            v.setRenderEffect(fx);
            if (fx == null) {
                this.blurred.remove(v);
            } else {
                this.blurred.add(v);
            }
        } finally {
            this.settingFx = false;
        }
    }

    private void contentBox(View target) {
        this.box.setEmpty();
        addContent(target, target, 0);
        if (this.box.width() <= 0.0f || this.box.height() <= 0.0f) {
            this.box.set(0.0f, 0.0f, target.getWidth(), target.getHeight());
        }
    }

    private boolean addContent(View target, View v, int depth) {
        if (v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.01f || v.getWidth() <= 0 || v.getHeight() <= 0) {
            return false;
        }
        if ((v instanceof ViewGroup) && depth < 8) {
            ViewGroup g = (ViewGroup) v;
            boolean any = false;
            int n = g.getChildCount();
            for (int i = 0; i < n; i++) {
                View c = g.getChildAt(i);
                if (c != null && addContent(target, c, depth + 1)) {
                    any = true;
                }
            }
            if (any) {
                return true;
            }
        }
        if (drawn(v, this.part)) {
            View c2 = v;
            while (c2 != target) {
                ViewParent p = c2.getParent();
                if (!(p instanceof View)) {
                    return false;
                }
                View pv = (View) p;
                this.part.offset((c2.getLeft() + c2.getTranslationX()) - pv.getScrollX(), (c2.getTop() + c2.getTranslationY()) - pv.getScrollY());
                c2 = pv;
            }
            this.box.union(this.part);
            return true;
        }
        return false;
    }

    private static boolean drawn(View v, RectF out) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            if (t.length() == 0) {
                return false;
            }
            Layout l = t.getLayout();
            int n = l == null ? 0 : l.getLineCount();
            if (n > 0) {
                float left = Float.MAX_VALUE;
                float right = -Float.MAX_VALUE;
                for (int i = 0; i < n; i++) {
                    left = Math.min(left, l.getLineLeft(i));
                    right = Math.max(right, l.getLineRight(i));
                }
                float px = t.getTotalPaddingLeft() - t.getScrollX();
                float py = t.getTotalPaddingTop() - t.getScrollY();
                out.set(px + left, l.getLineTop(0) + py, px + right, l.getLineBottom(n - 1) + py);
                if (out.width() > 0.0f && out.height() > 0.0f) {
                    return true;
                }
            }
        } else if (v.willNotDraw() && v.getBackground() == null) {
            return false;
        }
        out.set(0.0f, 0.0f, v.getWidth(), v.getHeight());
        return true;
    }

    static float soft(float deg, float maxDeg) {
        return (float) (Math.tanh(deg / maxDeg) * maxDeg);
    }

    static float deadzone(float d) {
        float d2 = d * d;
        return (d * d2) / (DEADZONE_DEG * DEADZONE_DEG + d2);
    }

    static float smoothstep(float t) {
        return t * t * (3.0f - (2.0f * t));
    }

    static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    static float dot(float[] a, float[] b) {
        return (a[0] * b[0]) + (a[1] * b[1]) + (a[2] * b[2]) + (a[3] * b[3]);
    }

    static void normalize(float[] a) {
        float n = (float) Math.sqrt(dot(a, a));
        if (n < 1.0E-6f) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            a[i] = a[i] / n;
        }
    }

    static void conjMul(float[] a, float[] b, float[] out) {
        float pw = a[0];
        float px = -a[1];
        float py = -a[2];
        float pz = -a[3];
        float qw = b[0];
        float qx = b[1];
        float qy = b[2];
        float qz = b[3];
        out[0] = (((pw * qw) - (px * qx)) - (py * qy)) - (pz * qz);
        out[1] = (((pw * qx) + (px * qw)) + (py * qz)) - (pz * qy);
        out[2] = ((pw * qy) - (px * qz)) + (py * qw) + (pz * qx);
        out[3] = (((pw * qz) + (px * qy)) - (py * qx)) + (pz * qw);
    }
}
