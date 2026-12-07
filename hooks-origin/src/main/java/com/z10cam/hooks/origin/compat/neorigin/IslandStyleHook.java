package com.z10cam.hooks.origin.compat.neorigin;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;
import com.z10cam.hooks.origin.xcompat.XC_LoadPackage;
import java.io.File;
import java.io.InputStream;
/* loaded from: classes2.dex */
public class IslandStyleHook {
    private static final String CLASS_ATOM_MAIN_RIGHT_TEMPLATE = "com.vivo.island.template.AtomMainIslandRightTemplate";
    private static final String CLASS_BASE_LINEAR_LAYOUT = "com.vivo.island.template.AtomIslandBaseLinearLayout";
    private static final String CLASS_CAPSULE_CONTAINER = "com.vivo.island.view.DynamicCapsuleContainer";
    private static final String CLASS_CAPSULE_CONTENT_VIEW = "com.vivo.island.view.CapsuleContentView";
    private static final String CLASS_CIRCLE_PROGRESS_BAR = "com.vivo.island.widget.CircleProgressBar";
    private static final String CLASS_CONTAINER_ANIMATOR = "com.vivo.island.animation.ContainerAnimatorCommon";
    private static final String CLASS_DISPLAY_CONTROLLER = "com.vivo.island.data.AtomIslandDisplayController";
    private static final String CLASS_ISLAND_MUSIC_WAVE_VIEW = "com.vivo.island.widget.music.IslandMusicWaveView";
    private static final String CLASS_ISLAND_MUSIC_WIDGET = "com.vivo.musicwidgetmix.view.steep.island.IslandMusicWidget";
    private static final String CLASS_REMOTE_MUSIC_MANAGER = "com.vivo.island.music.RemoteMusicManager";
    private static final String CLASS_WAVE_ANIMATOR = "com.vivo.island.widget.music.WaveAnimator";
    private static final String TAG = "NeOrigin-IslandStyle";
    private static final int[] RAINBOW_COLORS = {-58854, -30720, -256, -16711834, -16718337, -14059009, -5635841, -58854};
    private static final int[] NEON_COLORS = {-16715521, -65409, -9436929, -16715521};
    private static final int[] COMET_COLORS = {0x00FFFFFF, 0x00FFFFFF, 570484223, -2013207041, -1, -2013207041, 0x00FFFFFF};
    private static final int[] AURORA_COLORS = {-10496, -16718218, -14816842, -21760, -10496};
    private static final int[] DUAL_COLORS = {0, 570484223, -1442781697, -1, -2013207041, 0, 0, 587137151, -1426128769, -1, -1996554113, 0};
    private static final int[] CRYSTAL_COLORS = {-1, -8333057, -1408772, -11904, -5767189, -1};
    // Cached unit shaders for Edge Glow & Spot Glow (zero Skia SkShader allocations per frame)
    private static SweepGradient sEdgeCacheShader = null;
    private static int sEdgeCacheStyle = -1;
    private static int sEdgeCacheMusicCol = 0;
    private static RadialGradient sSpotGrad1 = null, sSpotGrad2 = null, sSpotGrad3 = null;
    private static int sSpotCacheStyle = -1, sSpotCacheAlpha = -1, sSpotCacheColorKey = 0;
    private static final float[] SPOT_STOPS_12 = {0.0f, 0.55f, 1.0f};
    private static final float[] SPOT_STOPS_3 = {0.0f, 0.5f, 1.0f};
    private static SweepGradient sRingCacheShader = null;
    private static int sRingCacheStyle = -1;
    private static volatile Class<?> sCachedSurfaceControlUtils = null;
    private static volatile boolean sSurfaceControlUtilsSearched = false;
    private static final RectF sDrawBoundsRect = new RectF();
    private static final RectF sBaseLayoutRect = new RectF();
    private static final Path sBaseLayoutPath = new Path();
    private static Paint sCometPaint = null;
    private static Paint sEdgeGlowPaint = null;
    private static Paint sSpotPaint = null;
    private static Paint sOutsideTextPaint = null;
    private static Paint sWavePaint = null;
    private static Paint sCrestPaint = null;
    private static Paint sStardustPaint = null;
    private static Paint sBeamPaint = null;
    private static Paint sPrismPaint = null;
    private static Paint sGlassFillPaint = null;
    private static Paint sGlassRimPaint = null;
    private static Paint sExpandedBgPaint = null;
    private static final RectF sTmpRect = new RectF();
    private static final Matrix sTmpMatrix = new Matrix();
    private static final float[] sTmpHsv1 = new float[3];
    private static final float[] sTmpHsv2 = new float[3];
    // Cached Liquid Glass shaders to avoid allocating 6 Gradient objects every frame
    private static float sGlassCacheL = Float.NaN, sGlassCacheT = Float.NaN, sGlassCacheR = Float.NaN, sGlassCacheB = Float.NaN;
    private static int sGlassCacheSkin = -1, sGlassCacheAlphaKey = -1, sGlassCacheMusicCol = 0;
    private static LinearGradient sGlassBodyGrad, sGlassTopSheen, sGlassBotSheen, sGlassRimGrad;
    private static RadialGradient sGlassRightDome, sGlassLeftDome;
    private static volatile long sLastAnimatorGlowTime = 0L;
    private static final ThreadLocal<Boolean> sInsideCustomBlur = new ThreadLocal<Boolean>() {
        @Override
        protected Boolean initialValue() {
            return Boolean.FALSE;
        }
    };
    private static volatile boolean sCustomGlassBlurActive = false;
    private static volatile float sLastBlurL = -1.0f;
    private static volatile float sLastBlurT = -1.0f;
    private static volatile float sLastBlurR = -1.0f;
    private static volatile float sLastBlurB = -1.0f;
    private static volatile float sLastBlurRadius = -1.0f;
    private static volatile int sLastBlurSkin = 0;
    private static volatile int sLastBlurContainerHash = 0;
    private static final Path sWavePath1 = new Path();
    private static final Path sWavePath2 = new Path();
    private static final Path sWaveCrest = new Path();
    private static volatile boolean sProgressHooked = false;
    private static volatile boolean sAnimatorHooked = false;
    private static volatile boolean sContainerHooked = false;
    private static volatile boolean sBaseLayoutHooked = false;
    private static volatile boolean sCapsuleContentHooked = false;
    private static volatile boolean sMusicWaveHooked = false;
    private static volatile boolean sWaveAnimatorHooked = false;
    private static volatile boolean sTemplateHooked = false;
    private static volatile boolean sDisplayControllerHooked = false;
    private static volatile long sLastCardBgDrawTime = 0;
    private static volatile boolean sMusicPlaying = false;
    private static volatile long sLastMusicBeatTime = 0;
    private static volatile float sBeatEnergy = 0.5f;
    private static volatile int sTargetMusicColor = -16718337;
    private static volatile int sCurrentMusicColor = -16718337;
    private static volatile long sLastColorFrameTime = 0;
    private static volatile Bitmap sIslandBgBitmap = null;
    private static volatile long sIslandBgLastModified = 0;
    private static volatile long sLastCheckTime = 0;

    public static synchronized void updateMusicColor(int newColor) {
        synchronized (IslandStyleHook.class) {
            if (newColor != 0 && (16777215 & newColor) != 0) {
                int opaqueColor = (-16777216) | newColor;
                if (sTargetMusicColor != opaqueColor) {
                    sTargetMusicColor = opaqueColor;
                    sLastColorFrameTime = SystemClock.uptimeMillis();
                }
            }
        }
    }

    public static int getAnimatedMusicColor() {
        int target = sTargetMusicColor;
        int current = sCurrentMusicColor;
        if (current == target) {
            return target;
        }
        long now = SystemClock.uptimeMillis();
        long dt = sLastColorFrameTime > 0 ? now - sLastColorFrameTime : 16L;
        sLastColorFrameTime = now;
        if (dt <= 0) {
            dt = 16;
        }
        if (dt > 100) {
            dt = 100;
        }
        float factor = 1.0f - ((float) Math.exp((-dt) / 250.0d));
        int blended = blendColor(current, target, Math.max(0.01f, Math.min(1.0f, factor)));
        if (Math.abs(Color.red(blended) - Color.red(target)) <= 1 && Math.abs(Color.green(blended) - Color.green(target)) <= 1 && Math.abs(Color.blue(blended) - Color.blue(target)) <= 1) {
            blended = target;
        }
        sCurrentMusicColor = blended;
        return blended;
    }

    private static int blendColor(int from, int to, float ratio) {
        int r = (int) (Color.red(from) + ((Color.red(to) - Color.red(from)) * ratio));
        int g = (int) (Color.green(from) + ((Color.green(to) - Color.green(from)) * ratio));
        int b = (int) (Color.blue(from) + ((Color.blue(to) - Color.blue(from)) * ratio));
        return Color.rgb(r, g, b);
    }

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName) && !"com.vivo.systemuiplugin".equals(lpparam.packageName)) {
            return;
        }
        ClassLoader cl = lpparam.classLoader;
        Class<?> barCls = XposedHelpers.findClassIfExists(CLASS_CIRCLE_PROGRESS_BAR, cl);
        if (barCls != null) {
            hookProgressBarClass(barCls);
        }
        Class<?> animCls = XposedHelpers.findClassIfExists(CLASS_CONTAINER_ANIMATOR, cl);
        if (animCls != null) {
            hookContainerAnimatorClass(animCls);
        }
        Class<?> contCls = XposedHelpers.findClassIfExists(CLASS_CAPSULE_CONTAINER, cl);
        if (contCls != null) {
            hookCapsuleContainerClass(contCls);
        }
        Class<?> baseCls = XposedHelpers.findClassIfExists(CLASS_BASE_LINEAR_LAYOUT, cl);
        if (baseCls != null) {
            hookBaseLayoutClass(baseCls);
        }
        Class<?> waveCls = XposedHelpers.findClassIfExists(CLASS_ISLAND_MUSIC_WAVE_VIEW, cl);
        if (waveCls != null) {
            hookMusicWaveClass(waveCls);
        }
        Class<?> waveAnimCls = XposedHelpers.findClassIfExists(CLASS_WAVE_ANIMATOR, cl);
        if (waveAnimCls != null) {
            hookWaveAnimatorClass(waveAnimCls);
        }
        Class<?> templateCls = XposedHelpers.findClassIfExists(CLASS_ATOM_MAIN_RIGHT_TEMPLATE, cl);
        if (templateCls != null) {
            hookTemplateClass(templateCls);
        }
        Class<?> displayCls = XposedHelpers.findClassIfExists(CLASS_DISPLAY_CONTROLLER, cl);
        if (displayCls != null) {
            hookDisplayControllerClass(displayCls);
        }
        Class<?> capContentCls = XposedHelpers.findClassIfExists(CLASS_CAPSULE_CONTENT_VIEW, cl);
        if (capContentCls != null) {
            hookCapsuleContentViewClass(capContentCls);
        }
        try {
            MusicCoverFlipHook.hook(cl);
            Class<?> rmmCls = XposedHelpers.findClassIfExists(CLASS_REMOTE_MUSIC_MANAGER, cl);
            if (rmmCls != null) {
                XposedHelpers.findAndHookMethod(rmmCls, "getIslandMusicWidget", new Object[]{new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.1
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        View widget = (View) param.getResult();
                        if (widget != null) {
                            MusicCoverFlipHook.hookIslandWidgetInstance(widget);
                        }
                    }
                }});
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-IslandStyle: Error hooking RemoteMusicManager: " + t);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookProgressBarClass(Class<?> cls) {
        synchronized (IslandStyleHook.class) {
            if (sProgressHooked) {
                return;
            }
            sProgressHooked = true;
            XposedHelpers.findAndHookMethod(cls, "onDraw", new Object[]{Canvas.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.3
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    boolean percentOutside;
                    View view = (View) param.thisObject;
                    Context ctx = view.getContext();
                    Bundle config = NeOriginConfig.getConfig(ctx);
                    if (config == null || config.getBoolean("island_enabled", true)) {
                        int style = config != null ? config.getInt("island_ring_style", 0) : 0;
                        int thickness = config != null ? config.getInt("island_ring_thickness", 0) : 0;
                        if (config != null && config.getBoolean("island_download_percent_outside", false)) {
                            percentOutside = true;
                        } else {
                            percentOutside = false;
                        }
                        if (percentOutside) {
                            try {
                                String content = (String) XposedHelpers.getObjectField(param.thisObject, "mProgressContent");
                                if (content != null && !content.isEmpty()) {
                                    param.setObjectExtra("saved_content", content);
                                    XposedHelpers.setObjectField(param.thisObject, "mProgressContent", "");
                                }
                                ViewParent p = view.getParent();
                                if (p instanceof ViewGroup) {
                                    ((ViewGroup) p).setClipChildren(false);
                                    ((ViewGroup) p).setClipToPadding(false);
                                    ViewParent gp = p.getParent();
                                    if (gp instanceof ViewGroup) {
                                        ((ViewGroup) gp).setClipChildren(false);
                                        ((ViewGroup) gp).setClipToPadding(false);
                                    }
                                }
                            } catch (Throwable th) {
                            }
                        }
                        Paint progressPaint = (Paint) XposedHelpers.getObjectField(param.thisObject, "mProgressPaint");
                        Paint bgPaint = (Paint) XposedHelpers.getObjectField(param.thisObject, "mBgPaint");
                        if (progressPaint == null) {
                            return;
                        }
                        float strokeW = 7.0f;
                        if (thickness == 1) {
                            strokeW = 4.5f;
                        } else if (thickness == 2) {
                            strokeW = 10.0f;
                        }
                        progressPaint.setStrokeWidth(strokeW);
                        if (bgPaint != null) {
                            bgPaint.setStrokeWidth(strokeW - 0.5f);
                        }
                        int width = view.getWidth();
                        int height = view.getHeight();
                        if (width > 0 && height > 0) {
                            float cx = width / 2.0f;
                            float cy = height / 2.0f;
                            switch (style) {
                                case 1: {
                                    float rot = (((float) SystemClock.uptimeMillis()) / 6.0f) % 360.0f;
                                    if (IslandStyleHook.sRingCacheShader == null || IslandStyleHook.sRingCacheStyle != 1) {
                                        IslandStyleHook.sRingCacheShader = new SweepGradient(0.0f, 0.0f, IslandStyleHook.RAINBOW_COLORS, (float[]) null);
                                        IslandStyleHook.sRingCacheStyle = 1;
                                    }
                                    IslandStyleHook.sTmpMatrix.setRotate(rot);
                                    IslandStyleHook.sTmpMatrix.postTranslate(cx, cy);
                                    IslandStyleHook.sRingCacheShader.setLocalMatrix(IslandStyleHook.sTmpMatrix);
                                    progressPaint.setShader(IslandStyleHook.sRingCacheShader);
                                    progressPaint.setAlpha(255);
                                    return;
                                }
                                case 2:
                                    progressPaint.setShader(null);
                                    progressPaint.setAlpha(255);
                                    return;
                                case 3: {
                                    float rot2 = (((float) SystemClock.uptimeMillis()) / 8.0f) % 360.0f;
                                    if (IslandStyleHook.sRingCacheShader == null || IslandStyleHook.sRingCacheStyle != 3) {
                                        IslandStyleHook.sRingCacheShader = new SweepGradient(0.0f, 0.0f, IslandStyleHook.NEON_COLORS, (float[]) null);
                                        IslandStyleHook.sRingCacheStyle = 3;
                                    }
                                    IslandStyleHook.sTmpMatrix.setRotate(rot2);
                                    IslandStyleHook.sTmpMatrix.postTranslate(cx, cy);
                                    IslandStyleHook.sRingCacheShader.setLocalMatrix(IslandStyleHook.sTmpMatrix);
                                    progressPaint.setShader(IslandStyleHook.sRingCacheShader);
                                    progressPaint.setAlpha(255);
                                    return;
                                }
                                case 4:
                                    float phase = (float) ((Math.sin(SystemClock.uptimeMillis() / 220.0d) + 1.0d) / 2.0d);
                                    int alpha = (int) ((115.0f * phase) + 140.0f);
                                    progressPaint.setShader(null);
                                    progressPaint.setAlpha(alpha);
                                    return;
                                default:
                                    progressPaint.setShader(null);
                                    progressPaint.setAlpha(255);
                                    return;
                            }
                        }
                    }
                }

                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    View view = (View) param.thisObject;
                    Canvas canvas = (Canvas) param.args[0];
                    Context ctx = view.getContext();
                    Bundle config = NeOriginConfig.getConfig(ctx);
                    if (config == null || config.getBoolean("island_enabled", true)) {
                        String savedContent = (String) param.getObjectExtra("saved_content");
                        if (savedContent != null && !savedContent.isEmpty()) {
                            XposedHelpers.setObjectField(param.thisObject, "mProgressContent", savedContent);
                            RectF rect = (RectF) XposedHelpers.getObjectField(param.thisObject, "mProgressRect");
                            if (rect != null && canvas != null) {
                                if (IslandStyleHook.sOutsideTextPaint == null) {
                                    Paint unused = IslandStyleHook.sOutsideTextPaint = new Paint(1);
                                    IslandStyleHook.sOutsideTextPaint.setTypeface(Typeface.create("sans-serif-medium", 1));
                                    IslandStyleHook.sOutsideTextPaint.setColor(-1);
                                }
                                float circleH = rect.height() > 0.0f ? rect.height() : view.getHeight() > 0 ? view.getHeight() : 44.0f;
                                float targetSize = 0.42f * circleH;
                                IslandStyleHook.sOutsideTextPaint.setTextSize(targetSize);
                                float textW = IslandStyleHook.sOutsideTextPaint.measureText(savedContent);
                                Paint.FontMetrics fm = IslandStyleHook.sOutsideTextPaint.getFontMetrics();
                                float baseline = rect.centerY() - ((fm.ascent + fm.descent) / 2.0f);
                                float x = (rect.left - textW) - 8.0f;
                                canvas.drawText(savedContent, x, baseline, IslandStyleHook.sOutsideTextPaint);
                            }
                        }
                        int style = config != null ? config.getInt("island_ring_style", 0) : 0;
                        if (style == 2) {
                            int width = view.getWidth();
                            int height = view.getHeight();
                            if (width > 0 && height > 0) {
                                Paint progressPaint = (Paint) XposedHelpers.getObjectField(param.thisObject, "mProgressPaint");
                                float strokeW = progressPaint != null ? progressPaint.getStrokeWidth() : 7.0f;
                                float bgW = strokeW / 2.0f;
                                RectF rect2 = new RectF(bgW, bgW, width - bgW, height - bgW);
                                float cometAngle = ((((float) (SystemClock.uptimeMillis() % 1300)) / 1300.0f) * 360.0f) - 90.0f;
                                if (IslandStyleHook.sCometPaint == null) {
                                    Paint unused2 = IslandStyleHook.sCometPaint = new Paint(1);
                                    IslandStyleHook.sCometPaint.setStyle(Paint.Style.STROKE);
                                    IslandStyleHook.sCometPaint.setStrokeCap(Paint.Cap.ROUND);
                                    IslandStyleHook.sCometPaint.setColor(-1);
                                }
                                IslandStyleHook.sCometPaint.setStrokeWidth(1.25f * strokeW);
                                canvas.drawArc(rect2, cometAngle, 40.0f, false, IslandStyleHook.sCometPaint);
                            }
                        }
                        if (style != 0
                                && com.z10cam.hooks.origin.SystemUiPowerState.INSTANCE.isScreenOn()
                                && view.isShown()
                                && view.getWidth() > 0 && view.getHeight() > 0
                                && view.getAlpha() > 0.0f) {
                            view.postInvalidateDelayed(33L);
                        }
                    }
                }
            }});
            XposedBridge.log("NeOrigin-IslandStyle: Hooked CircleProgressBar onDraw successfully!");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookContainerAnimatorClass(Class<?> cls) {
        synchronized (IslandStyleHook.class) {
            if (sAnimatorHooked) {
                return;
            }
            sAnimatorHooked = true;

            // 1. Suppress opaque #FF000000 stock pill color when Liquid Glass capsule skin is active
            try {
                XposedHelpers.findAndHookMethod(cls, "getPaintColor", new Object[]{new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        View containerView = null;
                        try {
                            containerView = (View) XposedHelpers.getObjectField(param.thisObject, "mContainer");
                        } catch (Throwable th) {
                        }
                        Context ctx = containerView != null ? containerView.getContext() : null;
                        Bundle config = NeOriginConfig.getConfig(ctx);
                        if (config != null && config.getBoolean("island_enabled", true)
                                && config.getInt("island_capsule_skin", 0) > 0) {
                            param.setResult(Color.TRANSPARENT);
                        }
                    }
                }});
            } catch (Throwable t) {
                XposedBridge.log("NeOrigin-IslandStyle: getPaintColor hook note: " + t.getMessage());
            }

            // 2. Keep Vivo native SurfaceFlinger hardware blur active on collapsed Liquid Glass pill too
            try {
                XposedHelpers.findAndHookMethod(cls, "updateBlurAppearance", new Object[]{boolean.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        if (Boolean.TRUE.equals(IslandStyleHook.sInsideCustomBlur.get())) {
                            return;
                        }
                        boolean wantVisible = param.args != null && param.args.length > 0 && Boolean.TRUE.equals(param.args[0]);
                        if (wantVisible) {
                            return;
                        }
                        View containerView = null;
                        Object mainCapsule = null;
                        try {
                            containerView = (View) XposedHelpers.getObjectField(param.thisObject, "mContainer");
                            mainCapsule = XposedHelpers.getObjectField(param.thisObject, "mMainCapsule");
                        } catch (Throwable th) {
                        }
                        if (containerView == null || mainCapsule == null) {
                            return;
                        }
                        Bundle config = NeOriginConfig.getConfig(containerView.getContext());
                        if (config == null || !config.getBoolean("island_enabled", true)
                                || config.getInt("island_capsule_skin", 0) <= 0
                                || !config.getBoolean("island_glass_blur", true)) {
                            return;
                        }
                        if (containerView.getVisibility() == View.VISIBLE && containerView.getAlpha() > 0.05f) {
                            try {
                                RectF dr = (RectF) XposedHelpers.callMethod(mainCapsule, "getDisplayRect");
                                if (dr != null && dr.width() > 24.0f && dr.height() > 16.0f) {
                                    param.args[0] = Boolean.TRUE;
                                    return;
                                }
                            } catch (Throwable th) {
                            }
                        }
                        IslandStyleHook.sCustomGlassBlurActive = false;
                    }
                }});
            } catch (Throwable t) {
                XposedBridge.log("NeOrigin-IslandStyle: updateBlurAppearance hook note: " + t.getMessage());
            }

            // 3. Draw Liquid Glass Capsule FIRST, then Expanded Wallpaper, Spot Glow, and Edge Glow cleanly ON TOP
            XposedHelpers.findAndHookMethod(cls, "drawBounds", new Object[]{Canvas.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.4
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    View containerView = null;
                    try {
                        containerView = (View) XposedHelpers.getObjectField(param.thisObject, "mContainer");
                    } catch (Throwable th) {
                    }
                    Context ctx = containerView != null ? containerView.getContext() : null;
                    Bundle config = NeOriginConfig.getConfig(ctx);
                    boolean glassActive = config != null
                            && config.getBoolean("island_enabled", true)
                            && config.getInt("island_capsule_skin", 0) > 0;
                    try {
                        Paint mPaint = (Paint) XposedHelpers.getObjectField(param.thisObject, "mPaint");
                        if (mPaint != null) {
                            if (glassActive) {
                                mPaint.setAlpha(0);
                            } else if (mPaint.getAlpha() == 0) {
                                mPaint.setAlpha(255);
                            }
                        }
                    } catch (Throwable th) {
                    }
                    try {
                        Paint mStrokePaint = (Paint) XposedHelpers.getObjectField(param.thisObject, "mStrokePaint");
                        if (mStrokePaint != null) {
                            if (glassActive) {
                                mStrokePaint.setAlpha(0);
                            } else if (mStrokePaint.getAlpha() == 0) {
                                mStrokePaint.setAlpha(255);
                            }
                        }
                    } catch (Throwable th) {
                    }
                }

                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    Canvas canvas = (Canvas) param.args[0];
                    Object mainCapsule = XposedHelpers.getObjectField(param.thisObject, "mMainCapsule");
                    View containerView = (View) XposedHelpers.getObjectField(param.thisObject, "mContainer");
                    if (mainCapsule == null || canvas == null) {
                        return;
                    }
                    Context ctx = containerView != null ? containerView.getContext() : null;
                    Bundle config = NeOriginConfig.getConfig(ctx);
                    boolean enabled = config != null && config.getBoolean("island_enabled", true);
                    int capsuleSkin = enabled ? config.getInt("island_capsule_skin", 0) : 0;
                    boolean glassBlur = enabled && config.getBoolean("island_glass_blur", true);
                    int glassAlpha = enabled ? config.getInt("island_glass_alpha", 62) : 62;
                    if (!enabled) {
                        if (IslandStyleHook.sCustomGlassBlurActive) {
                            IslandStyleHook.teardownGlassHardwareBlur(param.thisObject);
                        }
                        return;
                    }
                    int edgeStyle = config.getInt("island_edge_glow_style", 0);
                    int spotStyle = config.getInt("island_spot_glow_style", 0);
                    boolean bgEnabled = config.getBoolean("island_expanded_bg_enabled", false);
                    if (capsuleSkin <= 0 && IslandStyleHook.sCustomGlassBlurActive) {
                        IslandStyleHook.teardownGlassHardwareBlur(param.thisObject);
                    }
                    if (capsuleSkin <= 0 && edgeStyle <= 0 && spotStyle <= 0 && !bgEnabled) {
                        return;
                    }
                    Path bounds = null;
                    try {
                        bounds = (Path) XposedHelpers.getObjectField(param.thisObject, "mStrokePathMain");
                    } catch (Throwable th) {
                    }
                    if (bounds == null || bounds.isEmpty()) {
                        try {
                            bounds = (Path) XposedHelpers.getObjectField(mainCapsule, "mBounds");
                        } catch (Throwable th2) {
                        }
                    }
                    if (bounds == null || bounds.isEmpty()) {
                        try {
                            bounds = (Path) XposedHelpers.callMethod(mainCapsule, "getBoundsPath");
                        } catch (Throwable th3) {
                        }
                    }
                    if (bounds == null || bounds.isEmpty()) {
                        if (IslandStyleHook.sCustomGlassBlurActive) {
                            IslandStyleHook.teardownGlassHardwareBlur(param.thisObject);
                        }
                        return;
                    }
                    float expandFraction = 0.0f;
                    try {
                        expandFraction = (Float) XposedHelpers.callMethod(mainCapsule, "getExpandFraction");
                    } catch (Throwable th4) {
                    }
                    RectF boundsRect = IslandStyleHook.sDrawBoundsRect;
                    bounds.computeBounds(boundsRect, true);
                    float density = ctx != null ? ctx.getResources().getDisplayMetrics().density : 3.0f;

                    // Sync Vivo SurfaceFlinger hardware blur + draw Liquid Glass Capsule Skin FIRST
                    if (capsuleSkin > 0 && !boundsRect.isEmpty()) {
                        if (glassBlur && containerView != null && containerView.getVisibility() == View.VISIBLE
                                && boundsRect.width() > 20.0f && boundsRect.height() > 16.0f) {
                            float displayRadius = Math.min(boundsRect.height() * 0.5f, 28.0f * density);
                            try {
                                float r = (Float) XposedHelpers.callMethod(mainCapsule, "getDisplayRadius");
                                if (r > 1.0f) {
                                    displayRadius = r;
                                }
                            } catch (Throwable th) {
                            }
                            IslandStyleHook.syncGlassHardwareBlur(param.thisObject, containerView, boundsRect, displayRadius, capsuleSkin);
                        } else if (IslandStyleHook.sCustomGlassBlurActive) {
                            IslandStyleHook.teardownGlassHardwareBlur(param.thisObject);
                        }
                        IslandStyleHook.drawLiquidGlassCapsule(canvas, bounds, boundsRect, capsuleSkin, glassAlpha, expandFraction, density);
                    }

                    // Expanded Wallpaper layers cleanly ON TOP of Liquid Glass
                    if (bgEnabled) {
                        float expandedMinHeight = Math.max(180.0f, 72.0f * density);
                        boolean isExpanded = !boundsRect.isEmpty() && (expandFraction > 0.05f || boundsRect.height() > expandedMinHeight);
                        if (isExpanded) {
                            Bitmap bgBmp = IslandStyleHook.getIslandBgBitmap(ctx);
                            if (bgBmp != null) {
                                int alphaPercent = config.getInt("island_expanded_bg_alpha", 80);
                                IslandStyleHook.drawExpandedIslandBackground(canvas, bounds, boundsRect, bgBmp, alphaPercent, expandFraction);
                            }
                        }
                    }

                    // Spot Glow / Liquid Waves / Stardust / Aurora layer ON TOP inside the capsule
                    boolean drewSpotGlow = false;
                    if (spotStyle > 0) {
                        boolean spotPersist = config.getBoolean("island_spot_glow_expanded", true);
                        if (spotPersist || expandFraction <= 0.5f) {
                            boolean spotOnlyMusic = config.getBoolean("island_spot_glow_only_music", false);
                            boolean isMusicActive = IslandStyleHook.sMusicPlaying || (SystemClock.uptimeMillis() - IslandStyleHook.sLastMusicBeatTime < 2500L);
                            if (!spotOnlyMusic || isMusicActive) {
                                int spotSize = config.getInt("island_spot_glow_size", 0);
                                int spotSpeed = config.getInt("island_spot_glow_speed", 1);
                                int spotAlpha = config.getInt("island_spot_glow_alpha", 75);
                                IslandStyleHook.drawIslandSpotGlow(canvas, bounds, spotStyle, spotSize, spotSpeed, spotAlpha);
                                drewSpotGlow = true;
                            }
                        }
                    }

                    // Edge Glow wraps cleanly around the Liquid Glass rim
                    boolean drewEdgeGlow = false;
                    if (edgeStyle > 0) {
                        boolean persistExpanded = config.getBoolean("island_edge_glow_expanded", true);
                        if (persistExpanded || expandFraction <= 0.5f) {
                            int edgeThick = config.getInt("island_edge_glow_width", 0);
                            float strokeWidth = 7.5f;
                            if (edgeThick == 1) {
                                strokeWidth = 4.5f;
                            } else if (edgeThick == 2) {
                                strokeWidth = 12.0f;
                            }
                            int edgeAlpha = config.getInt("island_spot_glow_alpha", 75);
                            IslandStyleHook.drawEdgeGlow(canvas, bounds, edgeStyle, strokeWidth, edgeAlpha);
                            drewEdgeGlow = true;
                        }
                    }

                    if (drewSpotGlow || drewEdgeGlow) {
                        IslandStyleHook.sLastAnimatorGlowTime = SystemClock.uptimeMillis();
                    }

                    boolean adaptiveColorAnimating = capsuleSkin == 3 && IslandStyleHook.sCurrentMusicColor != IslandStyleHook.sTargetMusicColor;
                    boolean expandingTransition = expandFraction > 0.0f && expandFraction < 1.0f;
                    if (containerView != null
                            && com.z10cam.hooks.origin.SystemUiPowerState.INSTANCE.isScreenOn()
                            && containerView.isShown()
                            && containerView.getWidth() > 0
                            && containerView.getHeight() > 0
                            && containerView.getAlpha() > 0.0f) {
                        if (expandingTransition) {
                            // Full native 120-144Hz refresh rate during expand/collapse transitions
                            containerView.postInvalidateOnAnimation();
                        } else if (drewSpotGlow || drewEdgeGlow || adaptiveColorAnimating) {
                            // 30fps pacing for steady ambient glow halves GPU + SurfaceFlinger blur heat
                            containerView.postInvalidateDelayed(33L);
                        }
                    }
                }
            }});
            XposedBridge.log("NeOrigin-IslandStyle: Hooked ContainerAnimatorCommon (Liquid Glass + Glows) successfully!");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void syncGlassHardwareBlur(Object animator, View containerView, RectF boundsRect, float displayRadius, int skin) {
        if (animator == null || containerView == null || boundsRect == null || boundsRect.isEmpty()) {
            return;
        }
        int hash = System.identityHashCode(containerView);
        boolean needInit = !sCustomGlassBlurActive || sLastBlurContainerHash != hash || sLastBlurSkin != skin;
        boolean rectChanged = Math.abs(boundsRect.left - sLastBlurL) >= 0.5f
                || Math.abs(boundsRect.top - sLastBlurT) >= 0.5f
                || Math.abs(boundsRect.right - sLastBlurR) >= 0.5f
                || Math.abs(boundsRect.bottom - sLastBlurB) >= 0.5f
                || Math.abs(displayRadius - sLastBlurRadius) >= 0.5f;
        if (!needInit && !rectChanged) {
            return;
        }
        if (!sSurfaceControlUtilsSearched) {
            sCachedSurfaceControlUtils = XposedHelpers.findClassIfExists(
                    "com.vivo.systemuiplugin.common.utils.SurfaceControlUtils",
                    containerView.getClass().getClassLoader());
            sSurfaceControlUtilsSearched = true;
        }
        Class<?> scu = sCachedSurfaceControlUtils;
        sInsideCustomBlur.set(Boolean.TRUE);
        try {
            if (needInit) {
                try {
                    XposedHelpers.callMethod(animator, "updateBlurAppearance", Boolean.TRUE);
                } catch (Throwable th) {
                }
                if (scu != null) {
                    try {
                        // Slightly richer frosted blur (0.45f) with neutral clear tint so our Liquid Glass shader renders cleanly
                        float blurStrength = (skin == 2) ? 0.52f : 0.42f;
                        int tintColor = (skin == 2) ? Color.rgb(225, 232, 245) : Color.rgb(18, 22, 30);
                        Class<?>[] sig = new Class<?>[]{
                                float.class, float.class, int.class, float.class, int.class,
                                int.class, float.class, int.class, float.class, int.class
                        };
                        Object[] args = new Object[]{
                                blurStrength, 0.0f, tintColor, 0.0f, 0,
                                tintColor, 0.0f, 0, 1.0f, 0
                        };
                        XposedHelpers.callStaticMethod(scu, "invokeMethod",
                                containerView, "setMaterialCustomized", sig, args);
                    } catch (Throwable th) {
                    }
                }
                sCustomGlassBlurActive = true;
                sLastBlurContainerHash = hash;
                sLastBlurSkin = skin;
            }
            if (scu != null) {
                try {
                    Class<?>[] regSig = new Class<?>[]{RectF.class, float.class};
                    Object[] regArgs = new Object[]{new RectF(boundsRect), displayRadius};
                    XposedHelpers.callStaticMethod(scu, "invokeMethod",
                            containerView, "setMaterialRegion", regSig, regArgs);
                } catch (Throwable th) {
                }
            }
            sLastBlurL = boundsRect.left;
            sLastBlurT = boundsRect.top;
            sLastBlurR = boundsRect.right;
            sLastBlurB = boundsRect.bottom;
            sLastBlurRadius = displayRadius;
        } finally {
            sInsideCustomBlur.set(Boolean.FALSE);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void teardownGlassHardwareBlur(Object animator) {
        sCustomGlassBlurActive = false;
        sLastBlurL = -1.0f;
        sLastBlurT = -1.0f;
        sLastBlurR = -1.0f;
        sLastBlurB = -1.0f;
        sLastBlurRadius = -1.0f;
        sLastBlurSkin = 0;
        if (animator == null) {
            return;
        }
        sInsideCustomBlur.set(Boolean.TRUE);
        try {
            XposedHelpers.callMethod(animator, "updateBlurAppearance", Boolean.FALSE);
        } catch (Throwable th) {
        } finally {
            sInsideCustomBlur.set(Boolean.FALSE);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void drawLiquidGlassCapsule(
            Canvas canvas,
            Path bounds,
            RectF rect,
            int skin,
            int glassAlphaPct,
            float expandFraction,
            float density
    ) {
        if (canvas == null || bounds == null || rect == null || rect.isEmpty()) {
            return;
        }
        float w = rect.width();
        float h = rect.height();
        if (w <= 4.0f || h <= 4.0f) {
            return;
        }
        if (sGlassFillPaint == null) {
            sGlassFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            sGlassFillPaint.setStyle(Paint.Style.FILL);
        }
        if (sGlassRimPaint == null) {
            sGlassRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            sGlassRimPaint.setStyle(Paint.Style.STROKE);
            sGlassRimPaint.setStrokeCap(Paint.Cap.ROUND);
            sGlassRimPaint.setStrokeJoin(Paint.Join.ROUND);
        }

        // Slightly increase body opacity when expanded so text & media controls remain effortlessly readable
        float baseAlpha = Math.max(0.20f, Math.min(0.95f, glassAlphaPct / 100.0f));
        float effectiveAlpha = Math.min(0.92f, baseAlpha + (expandFraction * 0.14f));
        int alphaKey = Math.round(effectiveAlpha * 100.0f);
        int musicColKey = 0;
        if (skin == 3) {
            int mc = getAnimatedMusicColor();
            if (mc == 0) mc = AodMusicCoverHook.getDominantColor();
            if (mc == 0) mc = Color.rgb(72, 130, 220);
            musicColKey = mc;
        }

        boolean cacheHit = sGlassBodyGrad != null
                && sGlassCacheSkin == skin
                && sGlassCacheAlphaKey == alphaKey
                && sGlassCacheMusicCol == musicColKey
                && Math.abs(rect.left - sGlassCacheL) < 0.5f
                && Math.abs(rect.top - sGlassCacheT) < 0.5f
                && Math.abs(rect.right - sGlassCacheR) < 0.5f
                && Math.abs(rect.bottom - sGlassCacheB) < 0.5f;

        float topBand = Math.max(10.0f, h * 0.44f);
        float botBand = Math.max(8.0f, h * 0.30f);
        float capRadius = Math.max(18.0f, Math.min(h * 0.92f, w * 0.36f));

        if (!cacheHit) {
            int bodyTop, bodyMid, bodyEnd, rimTop, rimMid, rimBot;
            float topSheenAlpha, domeSheenAlpha;
            if (skin == 2) {
                bodyTop = Color.argb(Math.round(effectiveAlpha * 165.0f), 220, 232, 248);
                bodyMid = Color.argb(Math.round(effectiveAlpha * 155.0f), 46, 54, 68);
                bodyEnd = Color.argb(Math.round(effectiveAlpha * 175.0f), 196, 212, 236);
                rimTop = Color.argb(215, 255, 255, 255);
                rimMid = Color.argb(85, 210, 226, 250);
                rimBot = Color.argb(175, 240, 248, 255);
                topSheenAlpha = 0.34f;
                domeSheenAlpha = 0.24f;
            } else if (skin == 3) {
                int mr = Color.red(musicColKey);
                int mg = Color.green(musicColKey);
                int mb = Color.blue(musicColKey);
                int darkR = (int) (26 + mr * 0.28f);
                int darkG = (int) (28 + mg * 0.28f);
                int darkB = (int) (36 + mb * 0.28f);
                int hiR = Math.min(255, (int) (64 + mr * 0.44f));
                int hiG = Math.min(255, (int) (68 + mg * 0.44f));
                int hiB = Math.min(255, (int) (80 + mb * 0.44f));
                bodyTop = Color.argb(Math.round(effectiveAlpha * 205.0f), hiR, hiG, hiB);
                bodyMid = Color.argb(Math.round(effectiveAlpha * 218.0f), darkR, darkG, darkB);
                bodyEnd = Color.argb(Math.round(effectiveAlpha * 195.0f), hiR, hiG, hiB);
                rimTop = Color.argb(195, Math.min(255, 195 + mr / 4), Math.min(255, 195 + mg / 4), Math.min(255, 195 + mb / 4));
                rimMid = Color.argb(72, mr, mg, mb);
                rimBot = Color.argb(145, Math.min(255, 175 + mr / 3), Math.min(255, 175 + mg / 3), Math.min(255, 175 + mb / 3));
                topSheenAlpha = 0.24f;
                domeSheenAlpha = 0.18f;
            } else {
                bodyTop = Color.argb(Math.round(effectiveAlpha * 198.0f), 54, 60, 74);
                bodyMid = Color.argb(Math.round(effectiveAlpha * 216.0f), 22, 26, 34);
                bodyEnd = Color.argb(Math.round(effectiveAlpha * 176.0f), 82, 90, 108);
                rimTop = Color.argb(182, 255, 255, 255);
                rimMid = Color.argb(64, 185, 200, 224);
                rimBot = Color.argb(142, 232, 240, 255);
                topSheenAlpha = 0.25f;
                domeSheenAlpha = 0.20f;
            }

            sGlassBodyGrad = new LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    new int[]{bodyTop, bodyMid, bodyEnd},
                    new float[]{0.0f, 0.56f, 1.0f},
                    Shader.TileMode.CLAMP);
            sGlassTopSheen = new LinearGradient(
                    rect.centerX(), rect.top, rect.centerX(), rect.top + topBand,
                    new int[]{
                            Color.argb(Math.round(255.0f * topSheenAlpha), 255, 255, 255),
                            Color.argb(Math.round(255.0f * topSheenAlpha * 0.22f), 240, 246, 255),
                            0
                    },
                    new float[]{0.0f, 0.55f, 1.0f},
                    Shader.TileMode.CLAMP);
            sGlassBotSheen = new LinearGradient(
                    rect.centerX(), rect.bottom, rect.centerX(), rect.bottom - botBand,
                    new int[]{Color.argb(Math.round(255.0f * topSheenAlpha * 0.62f), 220, 234, 255), 0},
                    new float[]{0.0f, 1.0f},
                    Shader.TileMode.CLAMP);
            sGlassRightDome = new RadialGradient(
                    rect.right - (h * 0.24f), rect.centerY(), capRadius,
                    new int[]{
                            Color.argb(Math.round(255.0f * domeSheenAlpha), 255, 255, 255),
                            Color.argb(Math.round(255.0f * domeSheenAlpha * 0.28f), 225, 235, 255),
                            0
                    },
                    new float[]{0.0f, 0.52f, 1.0f},
                    Shader.TileMode.CLAMP);
            sGlassLeftDome = new RadialGradient(
                    rect.left + (h * 0.24f), rect.centerY(), capRadius * 0.78f,
                    new int[]{Color.argb(Math.round(255.0f * domeSheenAlpha * 0.55f), 240, 246, 255), 0},
                    new float[]{0.0f, 1.0f},
                    Shader.TileMode.CLAMP);
            sGlassRimGrad = new LinearGradient(
                    rect.left, rect.top, rect.right * 0.35f + rect.left * 0.65f, rect.bottom,
                    new int[]{rimTop, rimMid, rimBot},
                    new float[]{0.0f, 0.48f, 1.0f},
                    Shader.TileMode.CLAMP);

            sGlassCacheL = rect.left;
            sGlassCacheT = rect.top;
            sGlassCacheR = rect.right;
            sGlassCacheB = rect.bottom;
            sGlassCacheSkin = skin;
            sGlassCacheAlphaKey = alphaKey;
            sGlassCacheMusicCol = musicColKey;
        }

        canvas.save();
        try {
            canvas.clipPath(bounds);
            sGlassFillPaint.setShader(sGlassBodyGrad);
            sGlassFillPaint.setAlpha(255);
            canvas.drawRect(rect, sGlassFillPaint);

            sGlassFillPaint.setShader(sGlassTopSheen);
            canvas.drawRect(rect.left, rect.top, rect.right, rect.top + topBand, sGlassFillPaint);

            sGlassFillPaint.setShader(sGlassBotSheen);
            canvas.drawRect(rect.left, rect.bottom - botBand, rect.right, rect.bottom, sGlassFillPaint);

            sGlassFillPaint.setShader(sGlassRightDome);
            canvas.drawCircle(rect.right - (h * 0.24f), rect.centerY(), capRadius, sGlassFillPaint);

            sGlassFillPaint.setShader(sGlassLeftDome);
            canvas.drawCircle(rect.left + (h * 0.24f), rect.centerY(), capRadius * 0.78f, sGlassFillPaint);

            sGlassRimPaint.setShader(sGlassRimGrad);
            sGlassRimPaint.setStrokeWidth(Math.max(2.2f, 1.15f * density));
            canvas.drawPath(bounds, sGlassRimPaint);
        } finally {
            canvas.restore();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookMusicWaveClass(Class<?> cls) {
        synchronized (IslandStyleHook.class) {
            if (sMusicWaveHooked) {
                return;
            }
            sMusicWaveHooked = true;
            XposedHelpers.findAndHookMethod(cls, "onDraw", new Object[]{Canvas.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.5
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    boolean isStart = false;
                    try {
                        isStart = XposedHelpers.getBooleanField(param.thisObject, "mMusicStart");
                    } catch (Throwable th) {
                    }
                    float[] waveVals = null;
                    try {
                        waveVals = (float[]) XposedHelpers.getObjectField(param.thisObject, "mWaveValue");
                    } catch (Throwable th2) {
                    }
                    int[] colors = null;
                    try {
                        colors = (int[]) XposedHelpers.getObjectField(param.thisObject, "mColors");
                    } catch (Throwable th3) {
                    }
                    try {
                        IslandStyleHook.onMusicWaveDraw(isStart, waveVals, colors);
                    } catch (Throwable th4) {
                    }
                }
            }});
            XposedBridge.hookAllMethods(cls, "setColors", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.6
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    int[] colors;
                    try {
                        if (param.args != null && param.args.length > 0 && (param.args[0] instanceof int[]) && (colors = (int[]) param.args[0]) != null && colors.length > 0 && colors[0] != 0) {
                            IslandStyleHook.updateMusicColor(colors[0]);
                        }
                    } catch (Throwable th) {
                    }
                }
            });
            XposedBridge.log("NeOrigin-IslandStyle: Hooked IslandMusicWaveView onDraw & setColors successfully!");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void onMusicWaveDraw(boolean isStart, float[] waveVals, int[] colors) {
        sLastMusicBeatTime = SystemClock.uptimeMillis();
        sMusicPlaying = isStart;
        if (colors != null && colors.length > 0 && colors[0] != 0) {
            updateMusicColor(colors[0]);
        }
        if (waveVals != null && waveVals.length > 0) {
            float sum = 0.0f;
            for (float f : waveVals) {
                sum += Math.max(0.0f, f);
            }
            float avg = sum / waveVals.length;
            sBeatEnergy = (sBeatEnergy * 0.65f) + (0.35f * avg);
            return;
        }
        sBeatEnergy = (((float) Math.sin(SystemClock.uptimeMillis() / 160.0d)) * 0.3f) + 0.5f;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookCapsuleContainerClass(Class<?> cls) {
        synchronized (IslandStyleHook.class) {
            if (sContainerHooked) {
                return;
            }
            sContainerHooked = true;
            try {
                XposedHelpers.findAndHookMethod(cls, "dispatchDraw", new Object[]{Canvas.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.7
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        Context ctx;
                        Bundle config;
                        Bitmap bgBmp;
                        View view = (View) param.thisObject;
                        Canvas canvas = (Canvas) param.args[0];
                        if (view == null || canvas == null) {
                            return;
                        }
                        int width = view.getWidth();
                        int height = view.getHeight();
                        if (width > 0 && height >= 120 && SystemClock.uptimeMillis() - IslandStyleHook.sLastCardBgDrawTime >= 40 && (config = NeOriginConfig.getConfig((ctx = view.getContext()))) != null && config.getBoolean("island_enabled", true) && config.getBoolean("island_expanded_bg_enabled", false) && (bgBmp = IslandStyleHook.getIslandBgBitmap(ctx)) != null) {
                            int alphaPercent = config.getInt("island_expanded_bg_alpha", 80);
                            float density = ctx.getResources().getDisplayMetrics().density;
                            float radius = Math.min(height / 2.0f, 28.0f * density);
                            RectF rfBounds = new RectF(0.0f, 0.0f, width, height);
                            Path pathBounds = new Path();
                            pathBounds.addRoundRect(rfBounds, radius, radius, Path.Direction.CW);
                            IslandStyleHook.drawExpandedIslandBackground(canvas, pathBounds, rfBounds, bgBmp, alphaPercent, 1.0f);
                        }
                    }

                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        // ContainerAnimatorCommon.drawBounds is the single redraw owner —
                        // no duplicate 144Hz invalidation from DynamicCapsuleContainer.
                    }
                }});
            } catch (Throwable th) {
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookBaseLayoutClass(Class<?> cls) {
        synchronized (IslandStyleHook.class) {
            if (sBaseLayoutHooked) {
                return;
            }
            sBaseLayoutHooked = true;
            try {
                XposedHelpers.findAndHookMethod(cls, "dispatchDraw", new Object[]{Canvas.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.8
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        Context ctx;
                        Bundle config;
                        Bitmap bgBmp;
                        View view = (View) param.thisObject;
                        Canvas canvas = (Canvas) param.args[0];
                        if (view == null || canvas == null) {
                            return;
                        }
                        int width = view.getWidth();
                        int height = view.getHeight();
                        if (width <= 0 || height < 120 || (config = NeOriginConfig.getConfig((ctx = view.getContext()))) == null || !config.getBoolean("island_enabled", true)) {
                            return;
                        }
                        boolean bgEnabled = config.getBoolean("island_expanded_bg_enabled", false);
                        if (bgEnabled && (bgBmp = IslandStyleHook.getIslandBgBitmap(ctx)) != null) {
                            int alphaPercent = config.getInt("island_expanded_bg_alpha", 80);
                            float density = ctx.getResources().getDisplayMetrics().density;
                            float radius = density * 28.0f;
                            try {
                                Drawable bg = view.getBackground();
                                if (bg instanceof GradientDrawable) {
                                    float r = ((GradientDrawable) bg).getCornerRadius();
                                    if (r > 0.0f) {
                                        radius = r;
                                    }
                                }
                            } catch (Throwable th) {
                            }
                            float radius2 = Math.min(radius, height / 2.0f);
                            RectF rfBounds = new RectF(0.0f, 0.0f, width, height);
                            Path pathBounds = new Path();
                            pathBounds.addRoundRect(rfBounds, radius2, radius2, Path.Direction.CW);
                            IslandStyleHook.drawExpandedIslandBackground(canvas, pathBounds, rfBounds, bgBmp, alphaPercent, 1.0f);
                            long unused = IslandStyleHook.sLastCardBgDrawTime = SystemClock.uptimeMillis();
                        }
                    }

                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        String str;
                        float radius;
                        int height;
                        View view = (View) param.thisObject;
                        Canvas canvas = (Canvas) param.args[0];
                        Context ctx = view.getContext();
                        Bundle config = NeOriginConfig.getConfig(ctx);
                        if (config == null || !config.getBoolean("island_enabled", true)) {
                            return;
                        }
                        if (canvas == null) {
                            return;
                        }
                        // Skip duplicate glow rendering if ContainerAnimatorCommon already drew it this frame
                        if (SystemClock.uptimeMillis() - IslandStyleHook.sLastAnimatorGlowTime < 45L) {
                            return;
                        }
                        int edgeStyle = config.getInt("island_edge_glow_style", 0);
                        int spotStyle = config.getInt("island_spot_glow_style", 0);
                        if (edgeStyle > 0 || spotStyle > 0) {
                            int width = view.getWidth();
                            int height2 = view.getHeight();
                            if (width > 0 && height2 > 0) {
                                boolean drewSomething = false;
                                float density = ctx.getResources().getDisplayMetrics().density;
                                float radius2 = Math.min(height2 / 2.0f, 28.0f * density);
                                if (spotStyle <= 0) {
                                    str = "island_spot_glow_alpha";
                                    radius = radius2;
                                    height = height2;
                                } else {
                                    boolean spotOnlyMusic = config.getBoolean("island_spot_glow_only_music", false);
                                    boolean isMusicActive = IslandStyleHook.sMusicPlaying || SystemClock.uptimeMillis() - IslandStyleHook.sLastMusicBeatTime < 2500;
                                    if (spotOnlyMusic && !isMusicActive) {
                                        str = "island_spot_glow_alpha";
                                        radius = radius2;
                                        height = height2;
                                    } else {
                                        IslandStyleHook.sBaseLayoutRect.set(0.0f, 0.0f, width, height2);
                                        IslandStyleHook.sBaseLayoutPath.reset();
                                        IslandStyleHook.sBaseLayoutPath.addRoundRect(IslandStyleHook.sBaseLayoutRect, radius2, radius2, Path.Direction.CW);
                                        int spotSize = config.getInt("island_spot_glow_size", 0);
                                        int spotSpeed = config.getInt("island_spot_glow_speed", 1);
                                        int spotAlpha = config.getInt("island_spot_glow_alpha", 75);
                                        str = "island_spot_glow_alpha";
                                        radius = radius2;
                                        height = height2;
                                        IslandStyleHook.drawIslandSpotGlow(canvas, IslandStyleHook.sBaseLayoutPath, spotStyle, spotSize, spotSpeed, spotAlpha);
                                        drewSomething = true;
                                    }
                                }
                                if (edgeStyle > 0) {
                                    int edgeThick = config.getInt("island_edge_glow_width", 0);
                                    float strokeWidth = 7.5f;
                                    if (edgeThick == 1) {
                                        strokeWidth = 4.5f;
                                    } else if (edgeThick == 2) {
                                        strokeWidth = 12.0f;
                                    }
                                    float inset = strokeWidth / 2.0f;
                                    IslandStyleHook.sBaseLayoutRect.set(inset, inset, width - inset, height - inset);
                                    IslandStyleHook.sBaseLayoutPath.reset();
                                    IslandStyleHook.sBaseLayoutPath.addRoundRect(IslandStyleHook.sBaseLayoutRect, radius, radius, Path.Direction.CW);
                                    int spotAlpha2 = config.getInt(str, 75);
                                    IslandStyleHook.drawEdgeGlow(canvas, IslandStyleHook.sBaseLayoutPath, edgeStyle, strokeWidth, spotAlpha2);
                                    drewSomething = true;
                                }
                                if (drewSomething && com.z10cam.hooks.origin.SystemUiPowerState.INSTANCE.isScreenOn()
                                        && view.isShown()
                                        && view.getWidth() > 0 && view.getHeight() > 0
                                        && view.getAlpha() > 0.0f) {
                                    view.postInvalidateDelayed(33L);
                                }
                            }
                        }
                    }
                }});
            } catch (Throwable th) {
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookCapsuleContentViewClass(Class<?> cls) {
        synchronized (IslandStyleHook.class) {
            if (sCapsuleContentHooked) {
                return;
            }
            sCapsuleContentHooked = true;
            try {
                XposedHelpers.findAndHookMethod(cls, "dispatchDraw", new Object[]{Canvas.class, new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.9
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                        Context ctx;
                        Bundle config;
                        Bitmap bgBmp;
                        View view = (View) param.thisObject;
                        Canvas canvas = (Canvas) param.args[0];
                        if (view == null || canvas == null) {
                            return;
                        }
                        int width = view.getWidth();
                        int height = view.getHeight();
                        if (width > 0 && height >= 120 && SystemClock.uptimeMillis() - IslandStyleHook.sLastCardBgDrawTime >= 40 && (config = NeOriginConfig.getConfig((ctx = view.getContext()))) != null && config.getBoolean("island_enabled", true) && config.getBoolean("island_expanded_bg_enabled", false) && (bgBmp = IslandStyleHook.getIslandBgBitmap(ctx)) != null) {
                            int alphaPercent = config.getInt("island_expanded_bg_alpha", 80);
                            float density = ctx.getResources().getDisplayMetrics().density;
                            float radius = Math.min(height / 2.0f, 28.0f * density);
                            RectF rfBounds = new RectF(0.0f, 0.0f, width, height);
                            Path pathBounds = new Path();
                            pathBounds.addRoundRect(rfBounds, radius, radius, Path.Direction.CW);
                            IslandStyleHook.drawExpandedIslandBackground(canvas, pathBounds, rfBounds, bgBmp, alphaPercent, 1.0f);
                        }
                    }
                }});
            } catch (Throwable th) {
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookWaveAnimatorClass(Class<?> cls) {
        synchronized (IslandStyleHook.class) {
            if (sWaveAnimatorHooked) {
                return;
            }
            sWaveAnimatorHooked = true;
            XposedBridge.hookAllMethods(cls, "setColors", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.10
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    int[] colors;
                    try {
                        if (param.args != null && param.args.length > 0 && (param.args[0] instanceof int[]) && (colors = (int[]) param.args[0]) != null && colors.length > 0 && colors[0] != 0) {
                            IslandStyleHook.updateMusicColor(colors[0]);
                        }
                    } catch (Throwable th) {
                    }
                }
            });
            XposedBridge.log("NeOrigin-IslandStyle: Hooked WaveAnimator setColors successfully!");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookTemplateClass(Class<?> cls) {
        synchronized (IslandStyleHook.class) {
            if (sTemplateHooked) {
                return;
            }
            sTemplateHooked = true;
            XposedBridge.hookAllMethods(cls, "updateView", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.11
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    try {
                        if (param.args != null && param.args.length > 0 && param.args[0] != null) {
                            IslandStyleHook.extractWaveColorsFromBean(param.args[0]);
                        }
                    } catch (Throwable th) {
                    }
                }
            });
            XposedBridge.log("NeOrigin-IslandStyle: Hooked AtomMainIslandRightTemplate.updateView successfully!");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookDisplayControllerClass(Class<?> cls) {
        synchronized (IslandStyleHook.class) {
            if (sDisplayControllerHooked) {
                return;
            }
            sDisplayControllerHooked = true;
            XposedBridge.hookAllMethods(cls, "onInfoReceive", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.12
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    Object[] objArr;
                    try {
                        if (param.args != null) {
                            for (Object arg : param.args) {
                                if (arg != null) {
                                    IslandStyleHook.extractWaveColorsFromBean(arg);
                                }
                            }
                        }
                    } catch (Throwable th) {
                    }
                }
            });
            XposedBridge.hookAllMethods(cls, "updateRealToShow", new XC_MethodHook() { // from class: com.nefanizzz.neorigin.core.hooks.IslandStyleHook.13
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) throws Throwable {
                    try {
                        if (param.args != null && param.args.length > 0 && (param.args[0] instanceof Iterable)) {
                            for (Object item : (Iterable) param.args[0]) {
                                if (item != null) {
                                    IslandStyleHook.extractWaveColorsFromBean(item);
                                }
                            }
                        }
                    } catch (Throwable th) {
                    }
                }
            });
            XposedBridge.log("NeOrigin-IslandStyle: Hooked AtomIslandDisplayController successfully!");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void extractWaveColorsFromBean(Object bean) {
        int col;
        if (bean == null) {
            return;
        }
        Object waveColObj = null;
        try {
            waveColObj = XposedHelpers.callMethod(bean, "getWaveColor", new Object[0]);
        } catch (Throwable th) {
            try {
                waveColObj = XposedHelpers.getObjectField(bean, "waveColor");
            } catch (Throwable th2) {
            }
        }
        try {
            if (waveColObj instanceof Iterable) {
                for (Object c : (Iterable<?>) waveColObj) {
                    if ((c instanceof Integer) && (col = ((Integer) c).intValue()) != 0) {
                        updateMusicColor(col);
                        return;
                    }
                }
            }
        } catch (Throwable th3) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void drawEdgeGlow(Canvas canvas, Path bounds, int edgeStyle, float strokeWidth, int spotAlpha) {
        if (bounds == null || canvas == null) {
            return;
        }
        bounds.computeBounds(sTmpRect, true);
        if (sTmpRect.isEmpty()) {
            return;
        }
        float cx = sTmpRect.centerX();
        float cy = sTmpRect.centerY();
        if (sEdgeGlowPaint == null) {
            sEdgeGlowPaint = new Paint(1);
            sEdgeGlowPaint.setStyle(Paint.Style.STROKE);
            sEdgeGlowPaint.setStrokeCap(Paint.Cap.ROUND);
            sEdgeGlowPaint.setStrokeJoin(Paint.Join.ROUND);
        }
        sEdgeGlowPaint.setStrokeWidth(strokeWidth);
        float alphaScale = Math.max(0.0f, Math.min(1.0f, spotAlpha / 100.0f));
        if (alphaScale <= 0.0f) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (edgeStyle == 4) {
            float phase = (float) ((Math.sin(now / 200.0d) + 1.0d) / 2.0d);
            int alpha = (int) (((145.0f * phase) + 110.0f) * alphaScale);
            sEdgeGlowPaint.setShader(null);
            sEdgeGlowPaint.setColor(-16718337);
            sEdgeGlowPaint.setAlpha(alpha);
            canvas.drawPath(bounds, sEdgeGlowPaint);
            return;
        }
        float rotDiv;
        int musicColKey = 0;
        switch (edgeStyle) {
            case 1: rotDiv = 7.0f; break;
            case 2: rotDiv = 4.5f; break;
            case 3: rotDiv = 9.0f; break;
            case 5: rotDiv = 11.0f; break;
            case 6:
                rotDiv = 4.5f;
                musicColKey = getAnimatedMusicColor();
                break;
            case 7: rotDiv = 4.0f; break;
            case 8: rotDiv = 8.0f; break;
            default: return;
        }
        if (sEdgeCacheShader == null || sEdgeCacheStyle != edgeStyle || sEdgeCacheMusicCol != musicColKey) {
            int[] cols;
            switch (edgeStyle) {
                case 1: cols = RAINBOW_COLORS; break;
                case 2: cols = COMET_COLORS; break;
                case 3: cols = NEON_COLORS; break;
                case 5: cols = AURORA_COLORS; break;
                case 6:
                    int r = Color.red(musicColKey);
                    int g = Color.green(musicColKey);
                    int b = Color.blue(musicColKey);
                    int glowCol = Color.argb(136, r, g, b);
                    int tailCol = Color.argb(34, r, g, b);
                    int trans = Color.argb(0, r, g, b);
                    cols = new int[]{trans, trans, tailCol, glowCol, -1, glowCol, trans};
                    break;
                case 7: cols = DUAL_COLORS; break;
                case 8: cols = CRYSTAL_COLORS; break;
                default: return;
            }
            sEdgeCacheShader = new SweepGradient(0.0f, 0.0f, cols, (float[]) null);
            sEdgeCacheStyle = edgeStyle;
            sEdgeCacheMusicCol = musicColKey;
        }
        float rot = (((float) now) / rotDiv) % 360.0f;
        sTmpMatrix.setRotate(rot);
        sTmpMatrix.postTranslate(cx, cy);
        sEdgeCacheShader.setLocalMatrix(sTmpMatrix);
        sEdgeGlowPaint.setShader(sEdgeCacheShader);
        sEdgeGlowPaint.setAlpha(Math.round(255.0f * alphaScale));
        canvas.drawPath(bounds, sEdgeGlowPaint);
    }

    private static int scaleAlpha(int color, float scale) {
        int a = Math.round(Color.alpha(color) * scale);
        return (16777215 & color) | (Math.max(0, Math.min(255, a)) << 24);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void drawIslandSpotGlow(Canvas canvas, Path bounds, int spotStyle, int spotSize, int speedMode, int spotAlpha) {
        int c1Center;
        int c1Mid;
        int colA;
        int c3Mid;
        int colC;
        int c3Mid2;
        Canvas canvas2;
        if (bounds == null || canvas == null) {
            return;
        }
        if (spotStyle <= 0) {
            return;
        }
        if (spotStyle >= 7) {
            drawAdvancedIslandVisuals(canvas, bounds, spotStyle, spotSize, speedMode, spotAlpha);
            return;
        }
        bounds.computeBounds(sTmpRect, true);
        if (sTmpRect.isEmpty()) {
            return;
        }
        RectF rect = sTmpRect;
        float width = rect.width();
        float height = rect.height();
        if (width > 0.0f && height > 0.0f) {
            float alphaScale = Math.max(0.0f, Math.min(1.0f, spotAlpha / 100.0f));
            if (alphaScale <= 0.0f) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            boolean isMusicActive = sMusicPlaying || now - sLastMusicBeatTime < 2500;
            float speedMul = 1.0f;
            if (speedMode == 1) {
                speedMul = 2.8f;
            } else if (speedMode == 2) {
                speedMul = 4.2f;
            }
            float energy = isMusicActive ? Math.max(0.2f, Math.min(1.0f, sBeatEnergy)) : 0.35f;
            float beatScale = (energy * 0.4f) + 1.0f;
            float beatBounceY = (energy - 0.35f) * height * 0.4f;
            float baseRadius = spotSize == 1 ? Math.max(1.35f * height, Math.min(width * 0.42f, 220.0f)) : spotSize == 2 ? Math.max(1.8f * height, Math.min(0.55f * width, 300.0f)) : Math.max(0.95f * height, Math.min(0.32f * width, 150.0f));
            float t1 = (float) ((((float) now) * speedMul) / 1100.0d);
            float t2 = (float) ((((float) now) * speedMul) / 720.0d);
            float x1 = rect.left + (((((float) Math.sin(t1)) * 0.16f) + 0.22f + (((float) Math.cos(t2)) * 0.08f)) * width);
            float y1 = (rect.top + (((((float) Math.sin(t2)) * 0.3f) + 0.5f) * height)) - beatBounceY;
            float speedMul2 = speedMul;
            float r1 = ((((float) Math.sin((((float) now) * speedMul) / 600.0d)) * 0.18f) + 0.92f) * baseRadius * beatScale;
            float t4 = (float) ((((float) now) * speedMul2) / 1250.0d);
            float t5 = (float) ((((float) now) * speedMul2) / 840.0d);
            float x2 = rect.right - ((((((float) Math.cos(t4)) * 0.15f) + 0.2f) - (((float) Math.sin(t5)) * 0.07f)) * width);
            float y2 = rect.top + (((((float) Math.cos(t5)) * 0.3f) + 0.5f) * height) + beatBounceY;
            float r2 = baseRadius * 0.88f * beatScale * ((((float) Math.cos((((float) now) * speedMul2) / 700.0d)) * 0.2f) + 0.9f);
            float x3 = rect.centerX() + (0.1f * width * ((float) Math.sin((float) ((((float) now) * speedMul2) / 950.0d))));
            float y3 = rect.centerY() - (1.25f * beatBounceY);
            float t6 = baseRadius * 0.75f * ((0.45f * energy) + 0.85f);

            int colorKey = 0;
            if (spotStyle == 5) {
                int albumCol = getAnimatedMusicColor();
                if (albumCol == 0) albumCol = AodMusicCoverHook.getDominantColor();
                if (albumCol == 0) albumCol = -36797;
                colorKey = albumCol;
            } else if (spotStyle == 6) {
                colorKey = ((int) ((((float) now) / 28.0f) % 360.0f)) / 4;
            }

            if (sSpotGrad1 == null || sSpotCacheStyle != spotStyle || sSpotCacheAlpha != spotAlpha || sSpotCacheColorKey != colorKey) {
                switch (spotStyle) {
                    case 1:
                        c1Center = -587143562; c1Mid = 1426112421;
                        colA = -576061185; c3Mid = 1434209791;
                        colC = -587143681; c3Mid2 = 1140909686;
                        break;
                    case 2:
                        c1Center = -570462141; c1Mid = 1442810469;
                        colA = -570474367; c3Mid = 1442090929;
                        colC = -570436273; c3Mid2 = 1157597797;
                        break;
                    case 3:
                        c1Center = -587143681; c1Mid = 1426108671;
                        colA = -581734914; c3Mid = 1430084350;
                        colC = -579056129; c3Mid2 = 1140909567;
                        break;
                    case 4:
                        c1Center = -572464928; c1Mid = 1435542702;
                        colA = -573455127; c3Mid = 1437834715;
                        colC = -571083275; c3Mid2 = 1152433861;
                        break;
                    case 5: {
                        int albumCol = colorKey;
                        int red = Color.red(albumCol);
                        int green = Color.green(albumCol);
                        int blue = Color.blue(albumCol);
                        c1Center = Color.argb(221, red, green, blue);
                        c1Mid = Color.argb(85, red, green, blue);
                        Color.colorToHSV(albumCol, sTmpHsv1);
                        sTmpHsv1[0] = (sTmpHsv1[0] + 45.0f) % 360.0f;
                        sTmpHsv1[1] = Math.max(0.35f, Math.min(1.0f, sTmpHsv1[1] * 0.92f));
                        sTmpHsv1[2] = Math.max(0.4f, Math.min(1.0f, sTmpHsv1[2] * 0.88f));
                        int col2 = Color.HSVToColor(sTmpHsv1);
                        colA = Color.argb(208, Color.red(col2), Color.green(col2), Color.blue(col2));
                        c3Mid = Color.argb(80, Color.red(col2), Color.green(col2), Color.blue(col2));
                        Color.colorToHSV(albumCol, sTmpHsv2);
                        sTmpHsv2[0] = (sTmpHsv2[0] + 320.0f) % 360.0f;
                        sTmpHsv2[1] = Math.max(0.25f, Math.min(1.0f, sTmpHsv2[1] * 0.75f));
                        sTmpHsv2[2] = Math.min(1.0f, sTmpHsv2[2] * 1.15f);
                        int col3 = Color.HSVToColor(sTmpHsv2);
                        colC = Color.argb(200, Color.red(col3), Color.green(col3), Color.blue(col3));
                        c3Mid2 = Color.argb(64, Color.red(col3), Color.green(col3), Color.blue(col3));
                        break;
                    }
                    case 6: {
                        float hueA = colorKey * 4.0f;
                        sTmpHsv1[0] = hueA; sTmpHsv1[1] = 0.85f; sTmpHsv1[2] = 1.0f;
                        int colA2 = Color.HSVToColor(sTmpHsv1);
                        sTmpHsv1[0] = (hueA + 75.0f) % 360.0f;
                        int colB = Color.HSVToColor(sTmpHsv1);
                        sTmpHsv1[0] = (hueA + 150.0f) % 360.0f;
                        int colC2 = Color.HSVToColor(sTmpHsv1);
                        c1Center = Color.argb(216, Color.red(colA2), Color.green(colA2), Color.blue(colA2));
                        c1Mid = Color.argb(85, Color.red(colA2), Color.green(colA2), Color.blue(colA2));
                        colA = Color.argb(208, Color.red(colB), Color.green(colB), Color.blue(colB));
                        c3Mid = Color.argb(80, Color.red(colB), Color.green(colB), Color.blue(colB));
                        colC = Color.argb(200, Color.red(colC2), Color.green(colC2), Color.blue(colC2));
                        c3Mid2 = Color.argb(64, Color.red(colC2), Color.green(colC2), Color.blue(colC2));
                        break;
                    }
                    default:
                        return;
                }
                sSpotGrad1 = new RadialGradient(0.0f, 0.0f, 1.0f, new int[]{scaleAlpha(c1Center, alphaScale), scaleAlpha(c1Mid, alphaScale), 0}, SPOT_STOPS_12, Shader.TileMode.CLAMP);
                sSpotGrad2 = new RadialGradient(0.0f, 0.0f, 1.0f, new int[]{scaleAlpha(colA, alphaScale), scaleAlpha(c3Mid, alphaScale), 0}, SPOT_STOPS_12, Shader.TileMode.CLAMP);
                sSpotGrad3 = new RadialGradient(0.0f, 0.0f, 1.0f, new int[]{scaleAlpha(colC, alphaScale), scaleAlpha(c3Mid2, alphaScale), 0}, SPOT_STOPS_3, Shader.TileMode.CLAMP);
                sSpotCacheStyle = spotStyle;
                sSpotCacheAlpha = spotAlpha;
                sSpotCacheColorKey = colorKey;
            }
            if (sSpotPaint == null) {
                sSpotPaint = new Paint(1);
                sSpotPaint.setStyle(Paint.Style.FILL);
            }
            canvas.save();
            try {
                canvas.clipPath(bounds);
                if (r1 > 4.0f) {
                    sTmpMatrix.setScale(r1, r1);
                    sTmpMatrix.postTranslate(x1, y1);
                    sSpotGrad1.setLocalMatrix(sTmpMatrix);
                    sSpotPaint.setShader(sSpotGrad1);
                    canvas.drawCircle(x1, y1, r1, sSpotPaint);
                }
                if (r2 > 4.0f) {
                    sTmpMatrix.setScale(r2, r2);
                    sTmpMatrix.postTranslate(x2, y2);
                    sSpotGrad2.setLocalMatrix(sTmpMatrix);
                    sSpotPaint.setShader(sSpotGrad2);
                    canvas.drawCircle(x2, y2, r2, sSpotPaint);
                }
                if (t6 > 4.0f) {
                    sTmpMatrix.setScale(t6, t6);
                    sTmpMatrix.postTranslate(x3, y3);
                    sSpotGrad3.setLocalMatrix(sTmpMatrix);
                    sSpotPaint.setShader(sSpotGrad3);
                    canvas.drawCircle(x3, y3, t6, sSpotPaint);
                }
            } finally {
                canvas.restore();
            }
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r12v0 */
    /* JADX WARN: Type inference failed for: r12v1 */
    /* JADX WARN: Type inference failed for: r12v14 */
    private static void drawAdvancedIslandVisuals(Canvas canvas, Path bounds, int spotStyle, int spotSize, int speedMode, int spotAlpha) {
        float speedMul;
        int colGradTop;
        int colGradMid;
        int colGradBottom;
        int musicCol;
        int particleCount;
        int particleCount2;
        int cBot;
        int cTop;
        int cMid;
        Path path = bounds;
        long r12 = spotSize;
        if (path != null && canvas != null) {
            path.computeBounds(sTmpRect, true);
            if (sTmpRect.isEmpty()) {
                return;
            }
            RectF rect = sTmpRect;
            float width = rect.width();
            float height = rect.height();
            if (width > 0.0f && height > 0.0f) {
                long now = SystemClock.uptimeMillis();
                boolean isMusicActive = sMusicPlaying || now - sLastMusicBeatTime < 2500;
                if (speedMode == 1) {
                    speedMul = 2.2f;
                } else {
                    float speedMul2 = speedMode == 2 ? 3.6f : 1.0f;
                    speedMul = speedMul2;
                }
                float alphaScale = Math.max(0.0f, Math.min(1.0f, spotAlpha / 100.0f));
                if (alphaScale <= 0.0f) {
                    return;
                }
                float f = 0.2f;
                float energy = isMusicActive ? Math.max(0.2f, Math.min(1.0f, sBeatEnergy)) : 0.35f;
                if (sWavePaint == null) {
                    sWavePaint = new Paint(1);
                    sWavePaint.setStyle(Paint.Style.FILL);
                }
                if (sCrestPaint == null) {
                    sCrestPaint = new Paint(1);
                    sCrestPaint.setStyle(Paint.Style.STROKE);
                    sCrestPaint.setStrokeCap(Paint.Cap.ROUND);
                    sCrestPaint.setStrokeJoin(Paint.Join.ROUND);
                }
                if (sStardustPaint == null) {
                    sStardustPaint = new Paint(1);
                    sStardustPaint.setStyle(Paint.Style.FILL);
                }
                if (sBeamPaint == null) {
                    sBeamPaint = new Paint(1);
                    sBeamPaint.setStyle(Paint.Style.FILL);
                }
                if (sPrismPaint == null) {
                    sPrismPaint = new Paint(1);
                    sPrismPaint.setStyle(Paint.Style.FILL);
                }
                canvas.save();
                try {
                    canvas.clipPath(bounds);
                    switch (spotStyle) {
                        case 7:
                        case 8: {
                            if (spotStyle == 8) {
                                int musicCol2 = getAnimatedMusicColor();
                                if (musicCol2 == 0) {
                                    musicCol2 = AodMusicCoverHook.getDominantColor();
                                }
                                if (musicCol2 == 0) {
                                    musicCol2 = -16718337;
                                }
                                int r = Color.red(musicCol2);
                                int g = Color.green(musicCol2);
                                int b = Color.blue(musicCol2);
                                colGradTop = scaleAlpha(Color.argb(221, r, g, b), alphaScale);
                                colGradMid = scaleAlpha(Color.argb((int) 102, r, g, b), alphaScale);
                                colGradBottom = 0;
                                musicCol = scaleAlpha(-1, 0.9f * alphaScale);
                            } else {
                                colGradTop = scaleAlpha(-587143681, alphaScale);
                                colGradMid = scaleAlpha(2004635135, alphaScale);
                                colGradBottom = 0;
                                musicCol = scaleAlpha(-293545729, alphaScale * 0.95f);
                            }
                            float fillHeightPercent = 0.5f;
                            if (spotSize == 1) {
                                fillHeightPercent = 0.65f;
                            } else if (spotSize == 2) {
                                fillHeightPercent = 0.85f;
                            }
                            float baseY = rect.bottom - (height * fillHeightPercent);
                            float amp1 = 0.18f * height * ((0.5f * energy) + 0.8f);
                            float amp2 = amp1 * 0.65f;
                            float tWave1 = (((float) now) * speedMul) / 600.0f;
                            float tWave2 = (((float) now) * speedMul) / 450.0f;
                            sWavePath1.reset();
                            sWaveCrest.reset();
                            sWavePath1.moveTo(rect.left, rect.bottom + 5.0f);
                            int steps = 28;
                            float dx = width / 28.0f;
                            for (int i = 0; i <= steps; i++) {
                                float curX = rect.left + (i * dx);
                                float normX = i / (float) steps;
                                float curY = (((float) Math.sin((6.28f * normX * 1.5f) + tWave1)) * amp1) + baseY + (((float) Math.cos(((6.28f * normX) * 2.8f) - tWave2)) * amp1 * 0.35f);
                                if (i == 0) {
                                    sWavePath1.lineTo(curX, curY);
                                    sWaveCrest.moveTo(curX, curY);
                                } else {
                                    sWavePath1.lineTo(curX, curY);
                                    sWaveCrest.lineTo(curX, curY);
                                }
                            }
                            sWavePath1.lineTo(rect.right, rect.bottom + 5.0f);
                            sWavePath1.close();
                            LinearGradient lg = new LinearGradient(rect.left, baseY - amp1, rect.left, rect.bottom, new int[]{colGradTop, colGradMid, colGradBottom}, new float[]{0.0f, 0.55f, 1.0f}, Shader.TileMode.CLAMP);
                            sWavePaint.setShader(lg);
                            canvas.drawPath(sWavePath1, sWavePaint);
                            sCrestPaint.setShader(null);
                            sCrestPaint.setColor(musicCol);
                            sCrestPaint.setStrokeWidth(3.5f * ((0.3f * energy) + 1.0f));
                            canvas.drawPath(sWaveCrest, sCrestPaint);
                            sWavePath2.reset();
                            sWavePath2.moveTo(rect.left, rect.bottom + 5.0f);
                            for (int i2 = 0; i2 <= steps; i2++) {
                                float curX2 = rect.left + (i2 * dx);
                                float curY2 = (0.08f * height) + baseY + (((float) Math.cos(((6.28f * (i2 / (float) steps)) * 2.0f) - (tWave1 * 1.3f))) * amp2);
                                sWavePath2.lineTo(curX2, curY2);
                            }
                            sWavePath2.lineTo(rect.right, rect.bottom + 5.0f);
                            sWavePath2.close();
                            int secColor = spotStyle == 8 ? scaleAlpha(1442840575, alphaScale * 0.6f) : scaleAlpha(1727987839, alphaScale * 0.65f);
                            sWavePaint.setShader(null);
                            sWavePaint.setColor(secColor);
                            canvas.drawPath(sWavePath2, sWavePaint);
                            break;
                        }
                        case 9: {
                            int particleCount3 = 16;
                            for (int i3 = 0; i3 < particleCount3; i3++) {
                                float speedI = ((i3 % 5) * 0.22f) + 0.55f;
                                float t = (((((float) now) * speedMul) * speedI) / 1000.0f) + (i3 * 1.618f);
                                float px = rect.left + (((((((float) Math.sin((t * 0.8f) + (i3 * 1.3f))) * 0.46f) + 0.5f) * 0.84f) + 0.08f) * width);
                                float py = rect.top + (((((((float) Math.cos((1.25f * t) + (i3 * 0.7f))) * 0.42f) + 0.5f) * 0.76f) + 0.12f) * height);
                                float twinkle = (float) ((Math.abs(Math.sin((2.5f * t) + (i3 * 2.0f))) * 0.6499999761581421d) + 0.3499999940395355d);
                                int baseAlpha = Math.round(255.0f * alphaScale * twinkle);
                                float pr = (((i3 % 4) * 1.3f) + 1.8f) * ((energy * 0.35f) + 1.0f);
                                switch (i3 % 4) {
                                    case 0:
                                        particleCount2 = -16718337;
                                        break;
                                    case 1:
                                        particleCount2 = -10496;
                                        break;
                                    case 2:
                                        particleCount2 = -2080517;
                                        break;
                                    default:
                                        particleCount2 = -1;
                                        break;
                                }
                                sStardustPaint.setShader(null);
                                sStardustPaint.setColor(particleCount2);
                                sStardustPaint.setAlpha(baseAlpha / 4);
                                canvas.drawCircle(px, py, 2.6f * pr, sStardustPaint);
                                sStardustPaint.setAlpha(baseAlpha);
                                canvas.drawCircle(px, py, pr, sStardustPaint);
                            }
                            break;
                        }
                        case 10: {
                            float tScan = (((float) now) * speedMul) / 700.0f;
                            float beamY = rect.top + (((((((float) Math.sin(tScan)) * 0.5f) + 0.5f) * 0.44f) + 0.28f) * height);
                            float beamH = Math.max(14.0f, height * 0.35f);
                            LinearGradient beamGrad = new LinearGradient(rect.left, beamY - (beamH / 2.0f), rect.left, beamY + (beamH / 2.0f), new int[]{0, scaleAlpha(-1157566209, alphaScale), 0}, new float[]{0.0f, 0.5f, 1.0f}, Shader.TileMode.CLAMP);
                            sBeamPaint.setShader(beamGrad);
                            canvas.drawRect(rect.left, beamY - (beamH / 2.0f), rect.right, beamY + (beamH / 2.0f), sBeamPaint);
                            float tFlare = (((float) now) * speedMul) / 480.0f;
                            float flareX = rect.left + (((((((float) Math.sin(tFlare)) * 0.5f) + 0.5f) * 0.76f) + 0.12f) * width);
                            float flareR = Math.max(35.0f, 0.85f * height * ((0.3f * energy) + 1.0f));
                            RadialGradient flareGrad = new RadialGradient(flareX, beamY, flareR, new int[]{scaleAlpha(-1, alphaScale), scaleAlpha(-2013207041, alphaScale), 0}, new float[]{0.0f, 0.45f, 1.0f}, Shader.TileMode.CLAMP);
                            sBeamPaint.setShader(flareGrad);
                            canvas.drawCircle(flareX, beamY, flareR, sBeamPaint);
                            sBeamPaint.setShader(null);
                            sBeamPaint.setColor(scaleAlpha(-1, 0.9f * alphaScale));
                            canvas.drawRect(rect.left, beamY - 1.2f, rect.right, beamY + 1.2f, sBeamPaint);
                            break;
                        }
                        case 11: {
                            int numCurtains = 5;
                            float curtainWidth = width * 0.28f;
                            for (int k = 0; k < numCurtains; k++) {
                                float tCurtain = ((((float) now) * speedMul) / 800.0f) + (k * 1.15f);
                                float shiftX = ((float) Math.sin(tCurtain)) * width * 0.12f;
                                float cx = rect.left + (((k * 0.2f) + 0.1f) * width) + shiftX;
                                if (k % 2 == 0) {
                                    cTop = scaleAlpha(-872356234, alphaScale);
                                    cMid = scaleAlpha(-1726092874, alphaScale);
                                    cBot = scaleAlpha(581566719, alphaScale);
                                } else {
                                    cTop = scaleAlpha(-864268801, alphaScale);
                                    cMid = scaleAlpha(-1727994369, alphaScale);
                                    cBot = scaleAlpha(285271670, alphaScale);
                                }
                                LinearGradient lgCurtain = new LinearGradient(cx, rect.top, cx, rect.bottom, new int[]{cTop, cMid, cBot, 0}, new float[]{0.0f, 0.45f, 0.85f, 1.0f}, Shader.TileMode.CLAMP);
                                sWavePaint.setShader(lgCurtain);
                                float halfW = (curtainWidth / 2.0f) * ((((float) Math.cos(tCurtain * 1.3f)) * 0.25f) + 0.85f);
                                canvas.drawRoundRect(cx - halfW, rect.top, cx + halfW, rect.bottom, halfW, halfW, sWavePaint);
                            }
                            break;
                        }
                        case 12: {
                            float span = 1.4f * width;
                            float shift = (((((float) now) * speedMul) * 0.22f) % span) - (0.2f * span);
                            int[] prismColors = {0, scaleAlpha(1719720191, alphaScale), scaleAlpha(-1997897476, alphaScale), scaleAlpha(-1711282817, alphaScale), scaleAlpha(-2001078582, alphaScale), scaleAlpha(-570425345, alphaScale), scaleAlpha(1719720191, alphaScale), 0};
                            float[] positions = {0.0f, 0.18f, 0.35f, 0.5f, 0.65f, 0.78f, 0.88f, 1.0f};
                            sTmpMatrix.setRotate(32.0f, rect.centerX(), rect.centerY());
                            sTmpMatrix.postTranslate(shift - (0.3f * width), 0.0f);
                            LinearGradient prismGrad = new LinearGradient(rect.left, rect.centerY(), rect.left + span, rect.centerY(), prismColors, positions, Shader.TileMode.CLAMP);
                            prismGrad.setLocalMatrix(sTmpMatrix);
                            sPrismPaint.setShader(prismGrad);
                            canvas.drawRect(rect, sPrismPaint);
                            break;
                        }
                        case 13: {
                            int plumes = 4;
                            float plumeWidth = width * 0.26f;
                            for (int j = 0; j < plumes; j++) {
                                float tPlume = (j * 1.4f) + ((((float) now) * speedMul) / 500.0f);
                                float px2 = rect.left + (((j * 0.22f) + 0.16f) * width) + (((float) Math.sin(tPlume * 1.2f)) * 0.05f * width);
                                float plumeH = 0.78f * height * ((((float) Math.sin(tPlume)) * 0.35f) + 0.65f) * ((0.45f * energy) + 1.0f);
                                float topY = rect.bottom - plumeH;
                                LinearGradient fireGrad = new LinearGradient(px2, rect.bottom, px2, topY, new int[]{scaleAlpha(-575202276, alphaScale), scaleAlpha(-285250304, alphaScale), scaleAlpha(-10752, alphaScale), 16766464}, new float[]{0.0f, 0.45f, 0.85f, 1.0f}, Shader.TileMode.CLAMP);
                                sWavePaint.setShader(fireGrad);
                                float halfW2 = (plumeWidth / 2.0f) * ((((float) Math.cos(0.9f * tPlume)) * 0.3f) + 0.8f);
                                canvas.drawRoundRect(px2 - halfW2, topY, px2 + halfW2, rect.bottom, halfW2, halfW2, sWavePaint);
                            }
                            break;
                        }
                        default:
                            break;
                    }
                } finally {
                    canvas.restore();
                }
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    private static volatile String sLastIslandBgUriStr = "";

    public static Bitmap getIslandBgBitmap(Context context) {
        Uri uri = NeOriginConfig.islandBgUri();
        String uriStr = uri != null ? uri.toString() : "";
        if (uriStr.isEmpty()) {
            sIslandBgBitmap = null;
            sLastIslandBgUriStr = "";
            return null;
        }
        // Once decoded for the current URI, never re-decode on the SystemUI main thread!
        if (sIslandBgBitmap != null && !sIslandBgBitmap.isRecycled() && uriStr.equals(sLastIslandBgUriStr)) {
            return sIslandBgBitmap;
        }
        long now = SystemClock.uptimeMillis();
        if (uriStr.equals(sLastIslandBgUriStr) && now - sLastCheckTime < 5000L) {
            return sIslandBgBitmap;
        }
        sLastCheckTime = now;
        if (context != null) {
            try (InputStream is = context.getContentResolver().openInputStream(uri)) {
                if (is != null) {
                    Bitmap bmp = BitmapFactory.decodeStream(is);
                    if (bmp != null) {
                        sIslandBgBitmap = bmp;
                        sLastIslandBgUriStr = uriStr;
                        return bmp;
                    }
                }
            } catch (Throwable th) {
            }
        }
        return sIslandBgBitmap;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void drawExpandedIslandBackground(Canvas canvas, Path bounds, RectF boundsRect, Bitmap bmp, int alphaPercent, float expandFraction) {
        float scale;
        if (canvas == null || bounds == null || bmp == null || bmp.isRecycled() || boundsRect.width() <= 0.0f || boundsRect.height() <= 0.0f) {
            return;
        }
        canvas.save();
        try {
            canvas.clipPath(bounds);
            sTmpMatrix.reset();
            float bmpW = bmp.getWidth();
            float bmpH = bmp.getHeight();
            float dx = 0.0f;
            float dy = 0.0f;
            if (boundsRect.height() * bmpW > boundsRect.width() * bmpH) {
                scale = boundsRect.height() / bmpH;
                dx = (boundsRect.width() - (bmpW * scale)) * 0.5f;
            } else {
                scale = boundsRect.width() / bmpW;
                dy = (boundsRect.height() - (bmpH * scale)) * 0.5f;
            }
            sTmpMatrix.setScale(scale, scale);
            sTmpMatrix.postTranslate(boundsRect.left + dx, boundsRect.top + dy);
            float animFactor = expandFraction > 0.0f ? Math.min(1.0f, expandFraction) : 1.0f;
            int alpha = (int) ((alphaPercent / 100.0f) * 255.0f * animFactor);
            int alpha2 = Math.max(0, Math.min(255, alpha));
            if (sExpandedBgPaint == null) {
                sExpandedBgPaint = new Paint(3);
            }
            sExpandedBgPaint.setAlpha(alpha2);
            canvas.drawBitmap(bmp, sTmpMatrix, sExpandedBgPaint);
        } catch (Throwable th) {
        }
        canvas.restore();
    }
}
