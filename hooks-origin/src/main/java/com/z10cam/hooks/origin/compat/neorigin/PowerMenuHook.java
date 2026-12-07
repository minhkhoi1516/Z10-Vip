package com.z10cam.hooks.origin.compat.neorigin;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.os.Bundle;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;
import com.z10cam.hooks.origin.xcompat.XC_LoadPackage;
/* loaded from: classes2.dex */
public class PowerMenuHook {
    private static final String TAG = "NeOrigin-PowerMenu";
    private static final String TARGET_DIALOG_CLASS = "com.vivo.systemuiplugin.systemui.statusbar.globalactions.VivoShutdownActionDialog";
    private static volatile boolean sIsDialogHooked = false;

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName) && !"com.vivo.systemuiplugin".equals(lpparam.packageName)) {
            return;
        }
        Class<?> dialogCls = XposedHelpers.findClassIfExists(TARGET_DIALOG_CLASS, lpparam.classLoader);
        if (dialogCls != null) {
            hookShutdownDialog(dialogCls);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static synchronized void hookShutdownDialog(Class<?> dialogCls) {
        synchronized (PowerMenuHook.class) {
            if (sIsDialogHooked) {
                return;
            }
            sIsDialogHooked = true;
            XposedBridge.log("NeOrigin-PowerMenu: VivoShutdownActionDialog detected. Installing Power Menu hooks...");

            try {
                XposedBridge.hookAllMethods(dialogCls, "checkForUpdate", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                        applyShowUpdateFlag(param.thisObject);
                    }
                });
            } catch (Throwable ignored) {
            }

            XposedHelpers.findAndHookMethod(dialogCls, "enterAnimator", new Object[]{new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    applyShowUpdateFlag(param.thisObject);
                }

                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    scheduleSliderPositionSync(param.thisObject);
                }
            }});

            XposedHelpers.findAndHookMethod(dialogCls, "initDialogView", new Object[]{new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    applyShowUpdateFlag(param.thisObject);
                }

                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    Bundle conf = NeOriginConfig.getConfig(null);
                    boolean powerMaster = conf != null && conf.getBoolean("power_menu_enabled", false);
                    if (!powerMaster) {
                        return;
                    }
                    boolean sliderEnabled = conf.getBoolean("power_slider_enabled", true);
                    boolean longPressEnabled = conf.getBoolean("power_long_press_enabled", true);
                    String sliderText = conf.getString("power_slider_text", "Soft Reboot");
                    boolean tintEnabled = conf.getBoolean("power_tint_enabled", true);

                    LinearLayout updateRoot = (LinearLayout) getFieldSafe(param.thisObject, "mUpdateRoot");
                    TextView updateDesc = (TextView) getFieldSafe(param.thisObject, "mUpdateDesc");
                    ImageView updateImg = (ImageView) getFieldSafe(param.thisObject, "mUpdateImageView");

                    if (sliderEnabled) {
                        if (updateDesc != null) {
                            updateDesc.setText(sliderText);
                        }
                        if (tintEnabled && updateImg != null) {
                            updateImg.setColorFilter(Color.parseColor("#00E5FF"), PorterDuff.Mode.SRC_ATOP);
                        }
                        if (updateRoot != null) {
                            updateRoot.setVisibility(View.VISIBLE);
                        }
                        attachSliderLayoutListener(param.thisObject);
                        scheduleSliderPositionSync(param.thisObject);
                    } else {
                        XposedHelpers.setBooleanField(param.thisObject, "mShowUpdate", false);
                        if (updateRoot != null) {
                            updateRoot.setVisibility(View.GONE);
                        }
                    }

                    if (longPressEnabled) {
                        View.OnLongClickListener softRebootLongClick = v -> {
                            Toast.makeText(v.getContext(), "Z10 Vip: Soft Reboot...", Toast.LENGTH_SHORT).show();
                            SoftRebootExecutor.executeSoftReboot(v.getContext());
                            return true;
                        };
                        ImageView rebootImg = (ImageView) getFieldSafe(param.thisObject, "mRebootImageView");
                        if (rebootImg != null) {
                            rebootImg.setLongClickable(true);
                            rebootImg.setOnLongClickListener(softRebootLongClick);
                        }
                        LinearLayout rebootRoot = (LinearLayout) getFieldSafe(param.thisObject, "mRebootRoot");
                        if (rebootRoot != null) {
                            rebootRoot.setLongClickable(true);
                            rebootRoot.setOnLongClickListener(softRebootLongClick);
                        }
                    }
                }
            }});

            try {
                XposedBridge.hookAllMethods(dialogCls, "onLongClick", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                        Bundle conf = NeOriginConfig.getConfig(null);
                        if (conf == null || !conf.getBoolean("power_menu_enabled", false)
                                || !conf.getBoolean("power_long_press_enabled", true)) {
                            return;
                        }
                        View v = (param.args != null && param.args.length > 0 && param.args[0] instanceof View)
                                ? (View) param.args[0] : null;
                        if (v == null) {
                            return;
                        }
                        Object rebootImg = getFieldSafe(param.thisObject, "mRebootImageView");
                        Object rebootRoot = getFieldSafe(param.thisObject, "mRebootRoot");
                        if (v == rebootImg || v == rebootRoot) {
                            Toast.makeText(v.getContext(), "Z10 Vip: Soft Reboot...", Toast.LENGTH_SHORT).show();
                            SoftRebootExecutor.executeSoftReboot(v.getContext());
                            param.setResult(true);
                        }
                    }
                });
            } catch (Throwable ignored) {
            }

            XposedHelpers.findAndHookMethod(dialogCls, "updateAndShutdown", new Object[]{new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                    Bundle conf = NeOriginConfig.getConfig(null);
                    boolean powerMaster = conf != null && conf.getBoolean("power_menu_enabled", false);
                    boolean sliderEnabled = conf != null && conf.getBoolean("power_slider_enabled", true);
                    if (!powerMaster || !sliderEnabled) {
                        return;
                    }
                    param.setResult(null);
                    XposedBridge.log("NeOrigin-PowerMenu: Soft Reboot slider pulled!");
                    Context srCtx = null;
                    try {
                        Dialog dialog = (Dialog) param.thisObject;
                        srCtx = dialog.getContext();
                        dialog.dismiss();
                    } catch (Throwable ignored) {
                    }
                    SoftRebootExecutor.executeSoftReboot(srCtx);
                }
            }});
            XposedBridge.log("NeOrigin-PowerMenu: Power Menu hooks successfully installed!");
        }
    }

    private static void applyShowUpdateFlag(Object dialogObj) {
        try {
            Bundle conf = NeOriginConfig.getConfig(null);
            boolean powerMaster = conf != null && conf.getBoolean("power_menu_enabled", false);
            if (!powerMaster) {
                return;
            }
            boolean sliderEnabled = conf.getBoolean("power_slider_enabled", true);
            XposedHelpers.setBooleanField(dialogObj, "mShowUpdate", sliderEnabled);
        } catch (Throwable ignored) {
        }
    }

    private static void attachSliderLayoutListener(final Object dialogObj) {
        try {
            View rootView = (View) getFieldSafe(dialogObj, "mRootView");
            if (rootView == null) {
                return;
            }
            rootView.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {
                    applySliderPosition(dialogObj);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void scheduleSliderPositionSync(final Object dialogObj) {
        try {
            View rootView = (View) getFieldSafe(dialogObj, "mRootView");
            if (rootView == null) {
                return;
            }
            Runnable sync = () -> applySliderPosition(dialogObj);
            rootView.post(sync);
            rootView.postDelayed(sync, 180L);
            rootView.postDelayed(sync, 420L);
        } catch (Throwable ignored) {
        }
    }

    private static void applySliderPosition(Object dialogObj) {
        try {
            Bundle conf = NeOriginConfig.getConfig(null);
            if (conf == null || !conf.getBoolean("power_menu_enabled", false)
                    || !conf.getBoolean("power_slider_enabled", true)) {
                return;
            }
            boolean belowReboot = conf.getBoolean("power_slider_below_reboot", false);
            boolean spacingEnabled = conf.getBoolean("power_spacing_enabled", true);
            LinearLayout updateRoot = (LinearLayout) getFieldSafe(dialogObj, "mUpdateRoot");
            LinearLayout shutdownRoot = (LinearLayout) getFieldSafe(dialogObj, "mShutdownRoot");
            LinearLayout rebootRoot = (LinearLayout) getFieldSafe(dialogObj, "mRebootRoot");
            TextView updateDesc = (TextView) getFieldSafe(dialogObj, "mUpdateDesc");
            if (updateRoot == null || shutdownRoot == null || rebootRoot == null) {
                return;
            }
            if (shutdownRoot.getHeight() <= 0 || rebootRoot.getHeight() <= 0 || updateRoot.getHeight() <= 0) {
                return;
            }
            // Ensure we never double-translate updateDesc if it is a child inside updateRoot
            boolean descIsSeparate = updateDesc != null && updateDesc.getParent() != updateRoot;
            int rebootGap = rebootRoot.getTop() - shutdownRoot.getBottom();
            if (rebootGap <= 0) {
                rebootGap = Math.round(updateRoot.getResources().getDisplayMetrics().density * 24f);
            }
            if (belowReboot) {
                float deltaY = (rebootRoot.getBottom() + rebootGap) - updateRoot.getTop();
                updateRoot.setTranslationY(deltaY);
                if (descIsSeparate) {
                    updateDesc.setTranslationY(deltaY);
                }
            } else if (spacingEnabled) {
                int currentUpdateGap = shutdownRoot.getTop() - updateRoot.getBottom();
                float deltaY = currentUpdateGap - rebootGap;
                if (deltaY > 0.0f) {
                    updateRoot.setTranslationY(deltaY);
                    if (descIsSeparate) {
                        updateDesc.setTranslationY(deltaY);
                    }
                } else {
                    updateRoot.setTranslationY(0.0f);
                    if (descIsSeparate) {
                        updateDesc.setTranslationY(0.0f);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object getFieldSafe(Object obj, String field) {
        try {
            return XposedHelpers.getObjectField(obj, field);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
