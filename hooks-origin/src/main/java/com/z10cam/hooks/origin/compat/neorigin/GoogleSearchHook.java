package com.z10cam.hooks.origin.compat.neorigin;

import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import com.z10cam.core.model.Z10CamConstants;
import com.z10cam.hooks.origin.xcompat.XC_LoadPackage;
import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XC_MethodReplacement;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;
import java.lang.reflect.Member;
import java.lang.reflect.Method;

/**
 * Exact 1:1 port of NeOrigin GoogleSearchHook (Circle to Search + Live Translate),
 * with Power Button 0.5s -> Gemini intentionally stripped so CTS & BlueAI coexist cleanly.
 */
public class GoogleSearchHook {
    private static final String ACTION_START_CTS_LEGACY = "io.github.origincts.START_CTS";
    private static final String ACTION_START_CTS_NEORIGIN = "com.nefanizzz.neorigin.START_CTS";
    private static final String ACTION_START_CTS_Z10 = Z10CamConstants.ACTION_TRIGGER_CTS;
    private static final String GOOGLE_PACKAGE = "com.google.android.googlequicksearchbox";
    private static final String STATE_HOLD = "neorigin.cts.hold";
    private static boolean sSystemUiRegistered = false;

    private static boolean isCtsActive() {
        Bundle conf = NeOriginConfig.getConfig(null);
        return conf == null || conf.getBoolean("google_cts_enabled", true);
    }

    private static boolean isLiveTranslateActive() {
        Bundle conf = NeOriginConfig.getConfig(null);
        return conf == null || conf.getBoolean("google_live_translate_enabled", true)
                || conf.getBoolean("google_cts_enabled", true);
    }

    public static void hookFramework(XC_LoadPackage.LoadPackageParam lpparam) {
        ClassLoader cl = lpparam.classLoader;
        try {
            // Always install framework hooks unconditionally and gate dynamically at runtime
            // so toggling CTS ON/OFF takes effect reliably without depending on boot-time state.
            installCtsFramework(cl);
            installHomeKeyFramework(cl);
            // Note: installPowerAssistantFramework intentionally NOT installed so Power 0.5s remains native for BlueAI.
            XposedBridge.log("NeOrigin-GoogleSearch: Framework CTS hooks installed successfully!");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-GoogleSearch: Error installing framework hooks: " + t);
        }
    }

    private static void installCtsFramework(ClassLoader cl) throws Exception {
        try {
            for (Method m : XposedHelpers.findClass("com.android.server.SystemServer", cl).getDeclaredMethods()) {
                if ("startOtherServices".equals(m.getName())) {
                    deoptimize(m);
                }
            }
        } catch (Throwable th) {
        }
        XposedHelpers.findAndHookMethod(
            "com.android.server.contextualsearch.ContextualSearchManagerService",
            cl,
            "getContextualSearchPackageName",
            new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (isCtsActive()) {
                        param.setResult(GOOGLE_PACKAGE);
                    }
                }
            }
        );
        XposedHelpers.findAndHookMethod(
            "com.android.server.SystemServer",
            cl,
            "deviceHasConfigString",
            Context.class,
            Integer.TYPE,
            new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    if (param.hasThrowable()) {
                        return;
                    }
                    try {
                        Context ctx = (Context) param.args[0];
                        int resId = ctx.getResources().getIdentifier("config_defaultContextualSearchPackageName", "string", "android");
                        if (resId != 0 && resId == ((Integer) param.args[1])) {
                            // Always allow ContextualSearchManagerService to start at boot so dynamic toggling works.
                            param.setResult(true);
                        }
                    } catch (Throwable th2) {
                    }
                }
            }
        );
        Class<?> stubClass = XposedHelpers.findClassIfExists(
            "com.android.server.contextualsearch.ContextualSearchManagerService$ContextualSearchManagerStub",
            cl
        );
        if (stubClass != null) {
            for (Method m2 : stubClass.getDeclaredMethods()) {
                if ("startContextualSearch".equals(m2.getName()) || "startContextualSearchAsUser".equals(m2.getName())) {
                    deoptimize(m2);
                }
            }
        }
        XposedHelpers.findAndHookMethod(
            "com.android.server.contextualsearch.ContextualSearchManagerService",
            cl,
            "enforcePermission",
            String.class,
            new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    if (!isCtsActive()) {
                        return;
                    }
                    if (param.getThrowable() instanceof SecurityException) {
                        if ("startContextualSearch".equals(param.args[0])) {
                            try {
                                Context ctx = (Context) XposedHelpers.callMethod(param.thisObject, "getContext");
                                PackageManager pm = ctx.getPackageManager();
                                String[] pkgs = pm.getPackagesForUid(android.os.Binder.getCallingUid());
                                if (pkgs != null) {
                                    for (String pkg : pkgs) {
                                        if ("com.android.systemui".equals(pkg)
                                                || "com.vivo.upslide".equals(pkg)
                                                || Z10CamConstants.MODULE_PACKAGE.equals(pkg)) {
                                            param.setResult(null);
                                            return;
                                        }
                                    }
                                }
                            } catch (Throwable th2) {
                            }
                        }
                    }
                }
            }
        );
        final int ctsResId = Resources.getSystem().getIdentifier("config_defaultContextualSearchPackageName", "string", "android");
        if (ctsResId != 0) {
            XposedHelpers.findAndHookMethod(
                Resources.class,
                "getString",
                Integer.TYPE,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        if (!param.hasThrowable() && ((Integer) param.args[0]) == ctsResId) {
                            param.setResult(GOOGLE_PACKAGE);
                        }
                    }
                }
            );
        }
        if (Build.VERSION.SDK_INT >= 36) {
            try {
                Class<?> mpClass = XposedHelpers.findClassIfExists(
                    "com.android.server.media.projection.MediaProjectionManagerService$MediaProjection",
                    cl
                );
                if (mpClass != null) {
                    for (Method m3 : mpClass.getDeclaredMethods()) {
                        if (m3.getName().contains("setRecordingOverlay")) {
                            deoptimize(m3);
                        }
                    }
                }
            } catch (Throwable th2) {
            }
        }
    }

    private static void installHomeKeyFramework(final ClassLoader cl) {
        try {
            Class<?> btnHandlerClass = XposedHelpers.findClassIfExists(
                "com.android.server.policy.PhoneWindowManager$DisplayHomeButtonHandler",
                cl
            );
            if (btnHandlerClass != null) {
                for (Method m : btnHandlerClass.getDeclaredMethods()) {
                    if (m.getName().contains("handleHomeButton")) {
                        deoptimize(m);
                    }
                }
                XposedHelpers.findAndHookMethod(
                    btnHandlerClass,
                    "handleLongPressOnHome",
                    KeyEvent.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(final MethodHookParam param) throws Throwable {
                            try {
                                KeyEvent keyEvent = (KeyEvent) param.args[0];
                                if (keyEvent.getKeyCode() == KeyEvent.KEYCODE_HOME
                                        && !keyEvent.isCanceled()
                                        && XposedHelpers.getIntField(param.thisObject, "mDisplayId") == 0
                                        && !XposedHelpers.getBooleanField(param.thisObject, "mHomeConsumed")) {
                                    Context ctx = (Context) XposedHelpers.getObjectField(
                                        XposedHelpers.getObjectField(param.thisObject, "this$0"),
                                        "mContext"
                                    );
                                    Bundle conf = NeOriginConfig.getConfig(ctx);
                                    if (isCtsActive()
                                            && (conf == null || conf.getBoolean("google_cts_home_hold", true))
                                            && launchNavigationCts(ctx, cl, 2, () -> {
                                                XposedHelpers.setBooleanField(param.thisObject, "mHomeConsumed", true);
                                                param.setResult(null);
                                            })) {
                                        XposedBridge.log("NeOrigin-GoogleSearch: Home long-press CTS launched from framework");
                                    }
                                }
                            } catch (Throwable t) {
                                XposedBridge.log("NeOrigin-GoogleSearch: Home hold framework error: " + t);
                            }
                        }
                    }
                );
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-GoogleSearch: Error installing HomeKey framework hook: " + t);
        }
    }

    public static void hookSystemUi(XC_LoadPackage.LoadPackageParam lpparam) {
        final ClassLoader cl = lpparam.classLoader;
        try {
            final Handler mainHandler = new Handler(Looper.getMainLooper());
            Class<?> appCls = XposedHelpers.findClassIfExists("com.android.systemui.SystemUIApplication", cl);
            if (appCls != null) {
                XposedHelpers.findAndHookMethod(appCls, "onCreate", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        final Context ctx = (Context) param.thisObject;
                        mainHandler.post(() -> registerSystemUiReceiver(ctx, cl));
                    }
                });
            }
            mainHandler.post(() -> {
                try {
                    Context ctx = (Context) XposedHelpers.callStaticMethod(
                        XposedHelpers.findClass("android.app.ActivityThread", cl),
                        "currentApplication"
                    );
                    if (ctx != null) {
                        registerSystemUiReceiver(ctx, cl);
                    }
                } catch (Throwable th) {
                }
            });
            installSystemUiHomeKey(cl);
            XposedBridge.log("NeOrigin-GoogleSearch: SystemUI CTS bridge & Home key installed");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-GoogleSearch: SystemUI hook error: " + t);
        }
    }

    public static synchronized void registerSystemUiReceiver(final Context context, final ClassLoader cl) {
        if (sSystemUiRegistered || context == null) {
            return;
        }
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_START_CTS_NEORIGIN);
        filter.addAction(ACTION_START_CTS_LEGACY);
        filter.addAction(ACTION_START_CTS_Z10);
        context.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                String action = intent != null ? intent.getAction() : null;
                if (ACTION_START_CTS_NEORIGIN.equals(action)
                        || ACTION_START_CTS_LEGACY.equals(action)
                        || ACTION_START_CTS_Z10.equals(action)) {
                    try {
                        KeyguardManager km = context.getSystemService(KeyguardManager.class);
                        if (km != null && km.isKeyguardLocked()) {
                            setResultCode(0);
                            setResultData("Unlock the screen first.");
                            return;
                        }
                        startCts(cl, 1);
                        setResultCode(-1);
                        setResultData("CTS request sent.");
                        XposedBridge.log("NeOrigin-GoogleSearch: CTS triggered via broadcast in SystemUI");
                    } catch (Throwable t) {
                        setResultCode(0);
                        setResultData("Could not open CTS: " + t.getMessage());
                        XposedBridge.log("NeOrigin-GoogleSearch: Failed starting CTS from broadcast: " + t);
                    }
                }
            }
        }, filter, Context.RECEIVER_EXPORTED);
        sSystemUiRegistered = true;
        XposedBridge.log("NeOrigin-GoogleSearch: SystemUI CTS broadcast receiver registered");
    }

    private static void installSystemUiHomeKey(final ClassLoader cl) {
        try {
            String keyBtnPath = Build.VERSION.SDK_INT == 35
                ? "com.android.systemui.navigationbar.buttons.KeyButtonView$1"
                : "com.android.systemui.navigationbar.views.buttons.KeyButtonView$1";
            Class<?> kbClass = XposedHelpers.findClassIfExists(keyBtnPath, cl);
            if (kbClass != null) {
                XposedHelpers.findAndHookMethod(kbClass, "run", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(final MethodHookParam param) throws Throwable {
                        try {
                            final View view = (View) XposedHelpers.getObjectField(param.thisObject, "this$0");
                            if (XposedHelpers.getIntField(view, "mCode") == KeyEvent.KEYCODE_HOME
                                    && view.isPressed()
                                    && view.getDisplay() != null
                                    && view.getDisplay().getDisplayId() == 0) {
                                Bundle conf = NeOriginConfig.getConfig(view.getContext());
                                if (isCtsActive()
                                        && (conf == null || conf.getBoolean("google_cts_home_hold", true))
                                        && launchNavigationCts(view.getContext(), cl, 2, () -> {
                                            XposedHelpers.setBooleanField(view, "mLongClicked", true);
                                            XposedHelpers.callMethod(view, "abortCurrentGesture");
                                            param.setResult(null);
                                        })) {
                                    view.performHapticFeedback(0);
                                }
                            }
                        } catch (Throwable th) {
                        }
                    }
                });
            }
            String navBarPath = Build.VERSION.SDK_INT == 35
                ? "com.android.systemui.navigationbar.NavigationBar"
                : "com.android.systemui.navigationbar.views.NavigationBar";
            Class<?> navBarClass = XposedHelpers.findClassIfExists(navBarPath, cl);
            if (navBarClass != null) {
                XposedHelpers.findAndHookMethod(navBarClass, "onHomeLongClick", View.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(final MethodHookParam param) throws Throwable {
                        try {
                            View view = (View) param.args[0];
                            if (view != null
                                    && view.getDisplay() != null
                                    && view.getDisplay().getDisplayId() == 0
                                    && !XposedHelpers.getBooleanField(param.thisObject, "mScreenPinningActive")) {
                                Bundle conf = NeOriginConfig.getConfig(view.getContext());
                                if (isCtsActive()
                                        && (conf == null || conf.getBoolean("google_cts_home_hold", true))
                                        && launchNavigationCts(view.getContext(), cl, 2, () -> {
                                            param.setResult(true);
                                            Object v = XposedHelpers.getObjectField(param.thisObject, "mView");
                                            if (v != null) {
                                                XposedHelpers.callMethod(v, "abortCurrentGesture");
                                            }
                                        })) {
                                    view.performHapticFeedback(0);
                                }
                            }
                        } catch (Throwable th) {
                        }
                    }
                });
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-GoogleSearch: SystemUI HomeKey install error: " + t);
        }
    }

    public static void hookVivoUpslide(XC_LoadPackage.LoadPackageParam lpparam) {
        final ClassLoader cl = lpparam.classLoader;
        try {
            Class<?> barClass = XposedHelpers.findClassIfExists(
                "com.vivo.upslide.navigation.sideslide.view.SideSlideGestureBar",
                cl
            );
            if (barClass == null) {
                return;
            }
            final Method onTouchEventMethod = barClass.getDeclaredMethod("onTouchEvent", MotionEvent.class);
            XposedBridge.hookMethod(onTouchEventMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                    try {
                        Bundle conf = NeOriginConfig.getConfig(null);
                        if (!isCtsActive() || (conf != null && !conf.getBoolean("google_cts_gesture_hold", true))) {
                            return;
                        }
                        View view = (View) param.thisObject;
                        ViewGroup.LayoutParams lp = view.getLayoutParams();
                        if ((lp instanceof WindowManager.LayoutParams)
                                && "SideSlideGestureBar-Bottom".contentEquals(((WindowManager.LayoutParams) lp).getTitle())) {
                            HoldHandler hold = (HoldHandler) XposedHelpers.getAdditionalInstanceField(view, STATE_HOLD);
                            if (hold == null) {
                                hold = new HoldHandler(view, cl, onTouchEventMethod);
                                XposedHelpers.setAdditionalInstanceField(view, STATE_HOLD, hold);
                            }
                            if (hold.onTouch((MotionEvent) param.args[0])) {
                                param.setResult(true);
                            }
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("NeOrigin-GoogleSearch: SideSlideGestureBar beforeHook error: " + t);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    MotionEvent ev = (MotionEvent) param.args[0];
                    if (ev.getActionMasked() == MotionEvent.ACTION_UP || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                        HoldHandler hold = (HoldHandler) XposedHelpers.getAdditionalInstanceField(param.thisObject, STATE_HOLD);
                        if (hold != null) {
                            hold.clear();
                        }
                    }
                }
            });
            XposedBridge.log("NeOrigin-GoogleSearch: Vivo bottom gesture bar CTS hold installed");
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-GoogleSearch: Error hooking com.vivo.upslide: " + t);
        }
    }

    public static void hookGoogleApp(XC_LoadPackage.LoadPackageParam lpparam) {
        ClassLoader cl = lpparam.classLoader;
        try {
            Class<?> pmCls = XposedHelpers.findClassIfExists("android.app.ApplicationPackageManager", cl);
            if (pmCls != null) {
                XC_MethodHook hook = new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        if (!isLiveTranslateActive()) {
                            return;
                        }
                        if (param.args != null && param.args.length > 0 && (param.args[0] instanceof String)) {
                            String feat = (String) param.args[0];
                            if ("com.google.android.feature.ASI".equals(feat)
                                    || "com.google.android.feature.PIXEL_EXPERIENCE".equals(feat)
                                    || "com.google.android.feature.PIXEL_2021_EXPERIENCE".equals(feat)
                                    || "com.google.android.feature.PIXEL_2022_EXPERIENCE".equals(feat)
                                    || "com.google.android.feature.PIXEL_2023_EXPERIENCE".equals(feat)
                                    || "com.google.android.feature.PIXEL_2024_EXPERIENCE".equals(feat)
                                    || "com.google.android.feature.PIXEL_2025_EXPERIENCE".equals(feat)
                                    || "com.google.android.feature.GOOGLE_BUILD".equals(feat)
                                    || "com.google.android.feature.GOOGLE_EXPERIENCE".equals(feat)
                                    || feat.contains("CONTEXTUAL_SEARCH")
                                    || feat.contains("LIVE_TRANSLATE")) {
                                param.setResult(true);
                            }
                        }
                    }
                };
                XposedHelpers.findAndHookMethod(pmCls, "hasSystemFeature", String.class, hook);
                XposedHelpers.findAndHookMethod(pmCls, "hasSystemFeature", String.class, Integer.TYPE, hook);
                XposedBridge.log("NeOrigin-GoogleSearch: Unlocked Live Translate in Google App");
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-GoogleSearch: Google App hook error: " + t);
        }
    }

    public static void startCts(ClassLoader classLoader, int entrypoint) {
        IBinder iBinder = (IBinder) XposedHelpers.callStaticMethod(
            XposedHelpers.findClass("android.os.ServiceManager", classLoader),
            "getService",
            "contextual_search"
        );
        if (iBinder == null) {
            throw new IllegalStateException("contextual_search service is unavailable");
        }
        Class<?> stubClass = XposedHelpers.findClass("android.app.contextualsearch.IContextualSearchManager$Stub", classLoader);
        Object manager = XposedHelpers.callStaticMethod(stubClass, "asInterface", iBinder);
        int currentUser = (Integer) XposedHelpers.callStaticMethod(
            XposedHelpers.findClass("android.app.ActivityManager", classLoader),
            "getCurrentUser"
        );
        XposedHelpers.callMethod(manager, "startContextualSearchAsUser", entrypoint, currentUser);
    }

    public static boolean launchNavigationCts(Context context, ClassLoader classLoader, int entrypoint, Runnable onProceed) {
        try {
            KeyguardManager km = context.getSystemService(KeyguardManager.class);
            PowerManager pm = context.getSystemService(PowerManager.class);
            ActivityManager am = context.getSystemService(ActivityManager.class);
            if (km == null || km.isKeyguardLocked() || pm == null || !pm.isInteractive()
                    || am == null || am.getLockTaskModeState() != ActivityManager.LOCK_TASK_MODE_NONE) {
                return false;
            }
            int currentUser = (Integer) XposedHelpers.callStaticMethod(
                XposedHelpers.findClass("android.app.ActivityManager", classLoader),
                "getCurrentUser"
            );
            int setup = (Integer) XposedHelpers.callStaticMethod(
                Settings.Secure.class,
                "getIntForUser",
                context.getContentResolver(),
                "user_setup_complete",
                0,
                currentUser
            );
            if (setup != 1) {
                return false;
            }
            if (onProceed != null) {
                onProceed.run();
            }
            startCts(classLoader, entrypoint);
            return true;
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-GoogleSearch: launchNavigationCts error: " + t);
            return false;
        }
    }

    private static void deoptimize(Member member) {
        if (member != null) {
            XposedBridge.deoptimizeMethod(member);
        }
    }

    private static class HoldHandler implements Runnable, View.OnAttachStateChangeListener {
        private MotionEvent down;
        private float downX;
        private float downY;
        private final ClassLoader loader;
        private final int slop;
        private final Method touchMethod;
        private final View view;
        private boolean claimed = false;
        private boolean active = false;

        HoldHandler(View view, ClassLoader loader, Method touchMethod) {
            this.view = view;
            this.loader = loader;
            this.touchMethod = touchMethod;
            this.slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
            view.addOnAttachStateChangeListener(this);
        }

        boolean onTouch(MotionEvent event) throws Throwable {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                clear();
                this.downX = event.getX();
                this.downY = event.getY();
                float density = this.view.getResources().getDisplayMetrics().density;
                float halfW = this.view.getWidth() / 2.0f;
                boolean isCenter = event.getPointerCount() == 1
                        && event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER
                        && Math.abs(this.downX - halfW) <= Math.min(halfW, 80.0f * density);
                if (!isCenter) {
                    return false;
                }
                this.active = true;
                this.down = MotionEvent.obtain(event);
                this.view.postDelayed(this, ViewConfiguration.getLongPressTimeout());
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (this.active && !this.claimed) {
                    if (event.getPointerCount() != 1
                            || Math.abs(event.getX() - this.downX) > this.slop
                            || Math.abs(event.getY() - this.downY) > this.slop) {
                        MotionEvent saved = this.down;
                        this.down = null;
                        clear();
                        replayEvent(saved);
                        return false;
                    }
                    return true;
                }
                return this.claimed;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                boolean wasClaimed = this.claimed;
                MotionEvent saved = this.down;
                this.down = null;
                clear();
                if (!wasClaimed && saved != null) {
                    replayEvent(saved);
                } else if (saved != null) {
                    saved.recycle();
                }
                return wasClaimed;
            } else {
                return this.claimed;
            }
        }

        private void replayEvent(MotionEvent ev) {
            if (ev != null) {
                try {
                    XposedBridge.invokeOriginalMethod(this.touchMethod, this.view, new Object[]{ev});
                } catch (Throwable ignored) {
                } finally {
                    ev.recycle();
                }
            }
        }

        private void replayDown() {
            MotionEvent saved = this.down;
            this.down = null;
            replayEvent(saved);
        }

        @Override
        public void run() {
            if (this.active && !this.claimed) {
                if (!this.view.isAttachedToWindow() || !this.view.isShown()) {
                    clear();
                    return;
                }
                Bundle conf = NeOriginConfig.getConfig(this.view.getContext());
                if (conf != null && !conf.getBoolean("google_cts_gesture_hold", true)) {
                    clear();
                    return;
                }
                this.claimed = true;
                if (launchNavigationCts(this.view.getContext(), this.loader, 1, this::cancelVivoRecentsAnimation)) {
                    this.view.performHapticFeedback(0);
                    return;
                }
                this.claimed = false;
                replayDown();
            }
        }

        private void cancelVivoRecentsAnimation() {
            try {
                boolean is35 = Build.VERSION.SDK_INT == 35;
                Class<?> helperCls = XposedHelpers.findClass("com.vivo.upslide.dependency.VivoLauncherHelper", this.loader);
                Object helper = XposedHelpers.callStaticMethod(helperCls, is35 ? "getInstance" : "k", this.view.getContext());
                XposedHelpers.callMethod(helper, is35 ? "cancelRecentAnimation" : "j");
                XposedHelpers.callMethod(helper, is35 ? "onSideSlipStatusChanged" : "u", false);
            } catch (Throwable th) {
            }
        }

        void clear() {
            this.view.removeCallbacks(this);
            this.active = false;
            this.claimed = false;
            if (this.down != null) {
                this.down.recycle();
                this.down = null;
            }
        }

        @Override
        public void onViewAttachedToWindow(View v) {
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            clear();
        }
    }
}
