package com.z10cam.hooks.origin.compat.milkywave;

import android.app.KeyguardManager;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;

/**
 * Exact 1:1 port of MilkyWave WaveView (dev.milkywave.WaveView).
 */
final class WaveView extends View {
    private static final int N = 48;
    private static int primaryAttached;
    private static long primaryHiddenSince;
    private boolean active;
    private final AudioManager audio;
    private Shader backShader;
    private Shader barShader;
    private Config cfg;
    private boolean colorsInit;
    private boolean colorsMoving;
    private int cp;
    private final Path crest;
    private int cs;
    private int ct;
    private final boolean demo;
    private int demoSystemColor;
    private final float density;
    private long drawnAt;
    private boolean fallback;
    private final Path fill;
    private Shader frontShader;
    private final KeyguardManager keyguard;
    private long lastFrame;
    private int lastSeed;
    private final float[] lvl;
    private final float[] lvlSlow;
    private final Runnable onWallpaperAverage;
    private final Paint paint;
    private final Runnable poll;
    private final PowerManager power;
    private float presence;
    private final float[] raw;
    private final RectF rect;
    private float sA;
    private int sCp;
    private int sCs;
    private int sCt;
    private float sH;
    private float sW;
    private final Paint strokePaint;
    private final AudioTap tap;
    private int tp;
    private int ts;
    private int tt;
    private final WallpaperManager.OnColorsChangedListener wallpaperListener;
    private WallpaperManager wallpaperManager;

    private void onWallpaperAverageChanged() {
        if (this.cfg.colorSource != 1) {
            if (this.cfg.colorSource == 0) {
                if (!this.demo && MediaColors.seed() != 0) {
                    return;
                }
            } else {
                return;
            }
        }
        rebuildScheme();
        invalidate();
    }

    private void onWallpaperColorsChanged(WallpaperColors colors, int which) {
        if (this.demo) {
            this.onWallpaperAverage.run();
        } else {
            WallpaperAverage.invalidate(getContext(), this.onWallpaperAverage);
        }
    }

    WaveView(Context c, boolean demo) {
        super(c);
        this.tap = AudioTap.get();
        this.paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        this.strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        this.crest = new Path();
        this.fill = new Path();
        this.rect = new RectF();
        this.raw = new float[N];
        this.lvl = new float[N];
        this.lvlSlow = new float[N];
        this.cfg = new Config();
        this.onWallpaperAverage = this::onWallpaperAverageChanged;
        this.wallpaperListener = this::onWallpaperColorsChanged;
        this.sW = -1.0f;
        this.sH = -1.0f;
        this.sA = -1.0f;
        this.poll = new Runnable() {
            @Override
            public void run() {
                if (WaveView.this.isAttachedToWindow()) {
                    boolean was = WaveView.this.active;
                    boolean z = false;
                    if (WaveView.this.demo) {
                        if (WaveView.this.cfg.enabled && WaveView.this.cfg.alphaPct > 0) {
                            z = true;
                        }
                        WaveView.this.active = z;
                    } else {
                        Config c2 = ConfigStore.get();
                        if (c2 != WaveView.this.cfg) {
                            WaveView.this.cfg = c2;
                            WaveView.this.rebuildScheme();
                            WaveView.this.invalidate();
                        }
                        boolean screenOn = com.z10cam.hooks.origin.SystemUiPowerState.INSTANCE.isScreenOn()
                                && WaveView.this.power != null && WaveView.this.power.isInteractive();
                        if (!c2.enabled || !screenOn) {
                            WaveView.this.active = false;
                            WaveView.this.tap.request(WaveView.this, false, WaveView.this.getContext());
                            if (was) {
                                WaveView.this.presence = 0.0f;
                                WaveView.this.lastFrame = 0L;
                                WaveView.this.invalidate();
                            }
                            WaveView.this.postDelayed(this, !screenOn ? 3000L : 2000L);
                            return;
                        }
                        boolean music = WaveView.this.audio != null && WaveView.this.audio.isMusicActive();
                        boolean locked = WaveView.this.keyguard != null && WaveView.this.keyguard.isKeyguardLocked();
                        boolean shown = WaveView.this.isShown() && WaveView.this.getWindowVisibility() == View.VISIBLE;
                        long now = SystemClock.uptimeMillis();
                        if (!WaveView.this.fallback) {
                            if (!locked || shown) {
                                WaveView.primaryHiddenSince = 0L;
                            } else if (WaveView.primaryHiddenSince == 0L) {
                                WaveView.primaryHiddenSince = now;
                            }
                        }
                        boolean slot = !WaveView.this.fallback || WaveView.primaryAttached == 0
                                || (WaveView.primaryHiddenSince != 0L && now - WaveView.primaryHiddenSince > 2000L);
                        if (c2.alphaPct > 0 && music && shown && locked && slot) {
                            z = true;
                        }
                        WaveView.this.active = z;
                        WaveView.this.tap.request(WaveView.this, WaveView.this.active, WaveView.this.getContext());
                        if (WaveView.this.active && now - WaveView.this.drawnAt > 300L) {
                            WaveView.this.invalidate();
                        }
                    }
                    if (WaveView.this.active && !was && WaveView.this.cfg.colorSource == 1) {
                        WaveView.this.rebuildScheme();
                    }
                    if (WaveView.this.active != was) {
                        WaveView.this.invalidate();
                    }
                    long nextDelay = (!WaveView.this.demo && !WaveView.this.cfg.enabled) ? 2000L : 500L;
                    WaveView.this.postDelayed(this, nextDelay);
                }
            }
        };
        this.demo = demo;
        this.density = c.getResources().getDisplayMetrics().density;
        this.audio = (AudioManager) c.getSystemService("audio");
        this.keyguard = (KeyguardManager) c.getSystemService("keyguard");
        this.power = (PowerManager) c.getSystemService("power");
        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        this.strokePaint.setStyle(Paint.Style.STROKE);
        this.strokePaint.setStrokeCap(Paint.Cap.ROUND);
        this.strokePaint.setStrokeJoin(Paint.Join.ROUND);
        this.strokePaint.setStrokeWidth(this.density * 2.5f);
        rebuildScheme();
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent event) {
        return false;
    }

    void setFallback(boolean f) {
        this.fallback = f;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!this.demo && !this.fallback) {
            primaryAttached++;
        }
        if (!this.demo) {
            ConfigStore.ensure(getContext());
        }
        try {
            this.wallpaperManager = WallpaperManager.getInstance(getContext());
            this.wallpaperManager.addOnColorsChangedListener(this.wallpaperListener, new Handler(Looper.getMainLooper()));
        } catch (RuntimeException e) {
            this.wallpaperManager = null;
        }
        rebuildScheme();
        removeCallbacks(this.poll);
        post(this.poll);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(this.poll);
        if (this.wallpaperManager != null) {
            this.wallpaperManager.removeOnColorsChangedListener(this.wallpaperListener);
            this.wallpaperManager = null;
        }
        if (!this.demo && !this.fallback && primaryAttached > 0) {
            primaryAttached--;
        }
        if (!this.demo) {
            this.tap.request(this, false, null);
        }
        this.active = false;
        this.presence = 0.0f;
        this.lastFrame = 0L;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        rebuildScheme();
        invalidate();
    }

    private void rebuildScheme() {
        if (this.cfg.colorSource == 2) {
            setTargets(this.cfg.customColor | (-16777216));
        } else if (this.cfg.colorSource == 0 && !this.demo && MediaColors.seed() != 0) {
            MaterialYou.Scheme s = MaterialYou.fromSeed(MediaColors.seed(), true);
            setTargets(s.primary, s.secondary, s.tertiary);
        } else {
            setTargets(MaterialYou.forLockScreen(systemColor()));
        }
    }

    private int systemColor() {
        Context c = getContext();
        int avg = this.demo ? this.demoSystemColor : WallpaperAverage.get(c, this.onWallpaperAverage);
        if (avg == 0) {
            avg = WallpaperAverage.cached();
        }
        if (avg == 0) {
            avg = WallpaperAverage.fromWallpaperColors(c);
        }
        return avg != 0 ? avg : -5855578;
    }

    private void setTargets(int solid) {
        setTargets(solid, solid, solid);
    }

    private void setTargets(int primary, int secondary, int tertiary) {
        this.tp = primary;
        this.ts = secondary;
        this.tt = tertiary;
        if (!this.colorsInit) {
            this.cp = this.tp;
            this.cs = this.ts;
            this.ct = this.tt;
            this.colorsInit = true;
        }
    }

    private void animateColors(float dt) {
        if (this.cp == this.tp && this.cs == this.ts && this.ct == this.tt) {
            this.colorsMoving = false;
            return;
        }
        float k = 1.0f - ((float) Math.exp((-dt) / 260.0f));
        this.cp = step(this.cp, this.tp, k);
        this.cs = step(this.cs, this.ts, k);
        this.ct = step(this.ct, this.tt, k);
        this.colorsMoving = true;
    }

    private static int step(int cur, int target, float k) {
        int next = MaterialYou.lerp(cur, target, k);
        return next == cur ? target : next;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int seed;
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0.0f || h <= 0.0f) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        float dt = this.lastFrame == 0 ? 16.0f : Math.min(50.0f, (float) (now - this.lastFrame));
        this.lastFrame = now;
        this.drawnAt = now;
        if (!this.demo) {
            if (!com.z10cam.hooks.origin.SystemUiPowerState.INSTANCE.isScreenOn()) {
                this.active = false;
                this.presence = 0.0f;
                this.lastFrame = 0L;
                return;
            }
            Config c = ConfigStore.get();
            if (c != this.cfg) {
                this.cfg = c;
                rebuildScheme();
            }
            if (!this.cfg.enabled && this.presence <= 0.0f) {
                this.lastFrame = 0L;
                return;
            }
            if (this.cfg.colorSource == 0 && (seed = MediaColors.seed()) != this.lastSeed) {
                this.lastSeed = seed;
                rebuildScheme();
            }
        }
        this.presence += ((this.active ? 1.0f : 0.0f) - this.presence) * (1.0f - ((float) Math.exp((-dt) / 160.0f)));
        if (!this.active && this.presence < 0.01f) {
            this.presence = 0.0f;
        }
        fillSource(now);
        smooth(dt);
        animateColors(dt);
        if (this.presence > 0.0f) {
            float alpha = (this.presence * this.cfg.alphaPct) / 100.0f;
            if (this.cfg.style == 1) {
                drawWave(canvas, w, h, alpha);
            } else {
                drawBars(canvas, w, h, alpha);
            }
        }
        if (this.active || this.presence > 0.0f || this.colorsMoving) {
            postInvalidateOnAnimation();
        } else {
            this.lastFrame = 0L;
        }
    }

    private void fillSource(long now) {
        if (this.demo) {
            synthetic(this.raw, now, 0.9f);
        } else {
            this.tap.copyBands(this.raw);
        }
    }

    private void smooth(float dt) {
        float gain = this.cfg.gainPct / 100.0f;
        float aFast = 1.0f - ((float) Math.exp((-dt) / 40.0f));
        float dFast = 1.0f - ((float) Math.exp((-dt) / 220.0f));
        float aSlow = 1.0f - ((float) Math.exp((-dt) / 110.0f));
        float dSlow = 1.0f - ((float) Math.exp((-dt) / 420.0f));
        for (int i = 0; i < N; i++) {
            float target = Math.min(1.0f, this.raw[i] * gain);
            this.lvl[i] += (target - this.lvl[i]) * (target > this.lvl[i] ? aFast : dFast);
            this.lvlSlow[i] += (target - this.lvlSlow[i]) * (target > this.lvlSlow[i] ? aSlow : dSlow);
        }
    }

    private void ensureShaders(float w, float h, float areaH, float margin) {
        if (w == this.sW && h == this.sH && areaH == this.sA && this.cp == this.sCp
                && this.cs == this.sCs && this.ct == this.sCt && this.barShader != null) {
            return;
        }
        this.sW = w;
        this.sH = h;
        this.sA = areaH;
        this.sCp = this.cp;
        this.sCs = this.cs;
        this.sCt = this.ct;
        this.barShader = new LinearGradient(margin, 0.0f, w - margin, 0.0f, this.cp, this.ct, Shader.TileMode.CLAMP);
        float top = (h - areaH) - (this.density * 16.0f);
        this.frontShader = new LinearGradient(
            0.0f, top, 0.0f, h,
            new int[]{this.cp, MaterialYou.withAlpha(this.cs, 112), MaterialYou.withAlpha(this.cs, 0)},
            new float[]{0.0f, 0.6f, 1.0f},
            Shader.TileMode.CLAMP
        );
        this.backShader = new LinearGradient(
            0.0f, top, 0.0f, h,
            new int[]{this.ct, MaterialYou.withAlpha(this.ct, 0)},
            null,
            Shader.TileMode.CLAMP
        );
    }

    private void drawBars(Canvas c, float w, float h, float alpha) {
        int n = this.cfg.bars;
        float margin = this.density * 20.0f;
        float bottom = h - (this.density * 28.0f);
        float areaH = (this.cfg.heightPct * h) / 100.0f;
        float slot = (w - (margin * 2.0f)) / n;
        float barW = Math.min(0.62f * slot, this.density * 16.0f);
        ensureShaders(w, h, areaH, margin);
        this.paint.setStyle(Paint.Style.FILL);
        this.paint.setShader(this.barShader);
        this.paint.setAlpha(Math.round(Math.min(1.0f, alpha) * 255.0f));
        for (int i = 0; i < n; i++) {
            float pos = n == 1 ? 0.0f : (i * 47.0f) / (n - 1.0f);
            float bh = ((areaH - barW) * sample(this.lvl, pos)) + barW;
            float x = (i * slot) + margin + ((slot - barW) / 2.0f);
            this.rect.set(x, bottom - bh, x + barW, bottom);
            c.drawRoundRect(this.rect, barW / 2.0f, barW / 2.0f, this.paint);
        }
        this.paint.setShader(null);
    }

    private void drawWave(Canvas c, float w, float h, float alpha) {
        float margin = this.density * 20.0f;
        float base = h - (this.density * 16.0f);
        float areaH = (this.cfg.heightPct * h) / 100.0f;
        ensureShaders(w, h, areaH, margin);
        this.paint.setStyle(Paint.Style.FILL);
        buildCrest(this.crest, this.lvlSlow, w, base, 0.85f * areaH);
        closeFill(w, h);
        this.paint.setShader(this.backShader);
        this.paint.setAlpha(Math.round(Math.min(1.0f, 0.6f * alpha) * 255.0f));
        c.drawPath(this.fill, this.paint);
        buildCrest(this.crest, this.lvl, w, base, areaH);
        closeFill(w, h);
        this.paint.setShader(this.frontShader);
        this.paint.setAlpha(Math.round(Math.min(1.0f, alpha) * 255.0f));
        c.drawPath(this.fill, this.paint);
        this.paint.setShader(null);
        this.strokePaint.setColor(this.cp);
        this.strokePaint.setAlpha(Math.round(Math.min(1.0f, alpha) * 255.0f));
        c.drawPath(this.crest, this.strokePaint);
    }

    private void closeFill(float w, float h) {
        this.fill.set(this.crest);
        this.fill.lineTo(w, h);
        this.fill.lineTo(0.0f, h);
        this.fill.close();
    }

    private static void buildCrest(Path p, float[] src, float w, float base, float amp) {
        p.reset();
        float px = 0.0f;
        float py = 0.0f;
        for (int i = 0; i < N; i++) {
            float x = (i * w) / 47.0f;
            float env = (((float) Math.sin((i * Math.PI) / 47.0d)) * 0.55f) + 0.45f;
            float y = base - ((src[i] * amp) * env);
            if (i == 0) {
                p.moveTo(x, y);
            } else {
                p.quadTo(px, py, (px + x) / 2.0f, (py + y) / 2.0f);
            }
            px = x;
            py = y;
        }
        p.lineTo(px, py);
    }

    private static float sample(float[] a, float pos) {
        int i = Math.max(0, Math.min(a.length - 1, (int) pos));
        int j = Math.min(a.length - 1, i + 1);
        float f = pos - i;
        return a[i] + ((a[j] - a[i]) * f);
    }

    private static void synthetic(float[] out, long ms, float amp) {
        float t = ((float) ms) / 1000.0f;
        for (int i = 0; i < out.length; i++) {
            float x = i / (out.length - 1.0f);
            float a = (((float) Math.sin((1.9f * t) + (6.5f * x))) * 0.5f) + 0.5f;
            float b = (((float) Math.sin(((3.1f * t) - (11.0f * x)) + 1.3f)) * 0.5f) + 0.5f;
            float c = (((float) Math.sin((0.7f * t) + (2.3f * x) + 2.0f)) * 0.5f) + 0.5f;
            float v = ((0.45f * a) + (b * 0.35f) + (0.2f * c)) * (1.0f - (0.35f * x));
            out[i] = Math.max(0.0f, Math.min(1.0f, v * amp));
        }
    }
}
