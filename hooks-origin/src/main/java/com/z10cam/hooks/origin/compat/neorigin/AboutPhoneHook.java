package com.z10cam.hooks.origin.compat.neorigin;

import android.app.Application;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.View;
import android.widget.ImageView;
import com.z10cam.core.model.OriginSystemConfig;
import com.z10cam.hooks.origin.OriginConfigHolder;
import com.z10cam.hooks.origin.xcompat.AndroidAppHelper;
import com.z10cam.hooks.origin.xcompat.XC_LoadPackage;
import com.z10cam.hooks.origin.xcompat.XC_MethodHook;
import com.z10cam.hooks.origin.xcompat.XposedBridge;
import com.z10cam.hooks.origin.xcompat.XposedHelpers;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * About Phone Banner++ and exact per-controller 8-row spec customization for PD2453 OriginOS 6.
 * Independent from Origin Island's master toggle so Settings About Phone always reflects its own switches.
 */
public class AboutPhoneHook {
    private static volatile int targetIdRom16 = 0;
    private static volatile int targetIdRom16Bg = 0;
    private static volatile int targetIdBqd = 0;
    private static final Map<String, String> specFields = new HashMap<>();
    private static volatile OriginSystemConfig lastSpecSource = null;
    private static volatile Class<?> cachedBaseCtrlCls = null;

    private static boolean isBannerEnabled() {
        return OriginConfigHolder.current().getAboutBannerEnabled();
    }

    private static boolean isSpecEnabled() {
        return OriginConfigHolder.current().getAboutSpecSpoofEnabled();
    }

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.settings".equals(lpparam.packageName)) {
            return;
        }
        ClassLoader cl = lpparam.classLoader;

        // 1A. Direct PD2453 OriginOS 6 banner controller hook (VivoDeviceInfoOriginImageController.bindView)
        try {
            Class<?> imgCtrlCls = XposedHelpers.findClassIfExists(
                "com.vivo.settings.aboutphone.deviceinfo.VivoDeviceInfoOriginImageController",
                cl
            );
            if (imgCtrlCls != null) {
                XposedBridge.hookAllMethods(imgCtrlCls, "bindView", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!isBannerEnabled() || param.args == null || param.args.length == 0 || !(param.args[0] instanceof View)) {
                            return;
                        }
                        try {
                            View root = (View) param.args[0];
                            Bitmap bmp = loadBannerBitmap();
                            if (bmp == null) {
                                return;
                            }
                            ImageView fg = findBannerImageView(root, "origin_os_image", 0x7f0a0906);
                            ImageView bg = findBannerImageView(root, "origin_os_image_bg", 0x7f0a0907);
                            if (fg != null) {
                                fg.setImageBitmap(bmp);
                                fg.setScaleType(ImageView.ScaleType.CENTER_CROP);
                            }
                            if (bg != null) {
                                bg.setImageDrawable(null);
                                bg.setVisibility(View.GONE);
                            }
                        } catch (Throwable t) {
                            XposedBridge.log("NeOrigin-AboutPhone: bindView banner error: " + t.getMessage());
                        }
                    }
                });
                XposedBridge.log("NeOrigin-AboutPhone: Hooked VivoDeviceInfoOriginImageController.bindView");
            }
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-AboutPhone: Failed hooking VivoDeviceInfoOriginImageController: " + t);
        }

        // 1B. ResourcesImpl.loadDrawable fallback for both rom16 foreground & bg drawables
        try {
            Class<?> implCls = XposedHelpers.findClass("android.content.res.ResourcesImpl", cl);
            XposedHelpers.findAndHookMethod(
                implCls,
                "loadDrawable",
                Resources.class,
                TypedValue.class,
                Integer.TYPE,
                Integer.TYPE,
                Resources.Theme.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!isBannerEnabled()) {
                            return;
                        }
                        try {
                            int id = (Integer) param.args[2];
                            if ((id >>> 24) != 0x7f) {
                                return;
                            }
                            Resources res = (Resources) param.args[0];
                            if (targetIdRom16 == 0) {
                                int f1 = res.getIdentifier("about_phone_origin_os_rom16", "drawable", "com.android.settings");
                                targetIdRom16 = f1 != 0 ? f1 : -1;
                            }
                            if (targetIdRom16Bg == 0) {
                                int fbg = res.getIdentifier("about_phone_origin_os_rom16_bg", "drawable", "com.android.settings");
                                targetIdRom16Bg = fbg != 0 ? fbg : -1;
                            }
                            if (targetIdBqd == 0) {
                                int f2 = res.getIdentifier("bqd", "drawable", "com.android.settings");
                                targetIdBqd = f2 != 0 ? f2 : -1;
                            }
                            if (id != targetIdRom16 && id != targetIdRom16Bg && id != targetIdBqd) {
                                return;
                            }
                            Drawable d = loadBanner(res);
                            if (d != null) {
                                param.setResult(d);
                            }
                        } catch (Throwable th) {
                        }
                    }
                }
            );
        } catch (Throwable t) {
            XposedBridge.log("NeOrigin-AboutPhone: Failed hooking loadDrawable: " + t);
        }

        // 2. Base controller hook with STRICT per-class isolation + CACHE invalidation
        final Class<?> chipBaseCls = XposedHelpers.findClassIfExists(
            "com.vivo.settings.aboutphone.deviceinfo.chip.VivoDeviceInfoChipBaseController",
            cl
        );
        try {
            Class<?> baseCtrlCls = XposedHelpers.findClassIfExists(
                "com.vivo.settings.aboutphone.deviceinfo.VivoDeviceInfoBaseController",
                cl
            );
            cachedBaseCtrlCls = baseCtrlCls;
            if (baseCtrlCls != null) {
                XposedBridge.hookAllMethods(baseCtrlCls, "getSummary", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        loadSpecsIfNeeded();
                        if (!isSpecEnabled() || param.thisObject == null) {
                            return;
                        }
                        String clsName = param.thisObject.getClass().getSimpleName();
                        if ("VivoDeviceInfoProductModelController".equals(clsName)) {
                            applyIfPresent(param, "model");
                        } else if ("VivoDeviceInfoCpuController".equals(clsName)) {
                            applyIfPresent(param, "cpu");
                        } else if ("VivoDeviceInfoStorageController".equals(clsName)) {
                            applyIfPresent(param, "storage");
                        } else if ("VivoDeviceInfoRamController".equals(clsName)) {
                            applyIfPresent(param, "ram");
                        } else if ("VivoDeviceInfoBatteryController".equals(clsName)) {
                            applyIfPresent(param, "battery");
                        } else if (isChipController(param.thisObject, clsName, chipBaseCls)) {
                            applyIfPresent(param, "chip");
                        }
                    }
                });
                XposedBridge.log("NeOrigin-AboutPhone: Hooked VivoDeviceInfoBaseController (exact 8-row isolation)");
            }
        } catch (Throwable t2) {
            XposedBridge.log("NeOrigin-AboutPhone: Failed hooking VivoDeviceInfoBaseController: " + t2);
        }

        // 3. Dedicated hook for VivoDeviceInfoStorageCompressController.getSummary()
        //    (Overrides base getSummary and appends " " + GB unit; hooking directly avoids duplicate "GB GB")
        try {
            Class<?> compressCls = XposedHelpers.findClassIfExists(
                "com.vivo.settings.aboutphone.deviceinfo.VivoDeviceInfoStorageCompressController",
                cl
            );
            if (compressCls != null) {
                XposedBridge.hookAllMethods(compressCls, "getSummary", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!isSpecEnabled()) {
                            return;
                        }
                        loadSpecsIfNeeded();
                        applyIfPresent(param, "storage_compress");
                    }
                });
            }
        } catch (Throwable t3) {
            XposedBridge.log("NeOrigin-AboutPhone: Failed hooking StorageCompressController: " + t3);
        }

        // 4. Dedicated hook for VivoDeviceInfoModifiedDeviceNameController.getSummary()
        //    (Overrides base getSummary directly; leaves stock Device Name untouched when blank)
        try {
            Class<?> devNameCls = XposedHelpers.findClassIfExists(
                "com.vivo.settings.aboutphone.deviceinfo.VivoDeviceInfoModifiedDeviceNameController",
                cl
            );
            if (devNameCls != null) {
                XposedBridge.hookAllMethods(devNameCls, "getSummary", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!isSpecEnabled()) {
                            return;
                        }
                        loadSpecsIfNeeded();
                        applyIfPresent(param, "device_name");
                    }
                });
            }
        } catch (Throwable t4) {
            XposedBridge.log("NeOrigin-AboutPhone: Failed hooking ModifiedDeviceNameController: " + t4);
        }

        // 5. SystemProperties fallback for hero product model consistency inside Settings
        try {
            Class<?> sysPropCls = XposedHelpers.findClass("android.os.SystemProperties", cl);
            XposedBridge.hookAllMethods(sysPropCls, "get", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!isSpecEnabled() || param.args == null || param.args.length == 0 || !(param.args[0] instanceof String)) {
                        return;
                    }
                    String key = (String) param.args[0];
                    loadSpecsIfNeeded();
                    if (("ro.product.model".equals(key) || "ro.vivo.market.name".equals(key)
                            || "ro.vivo.product.model".equals(key) || "ro.product.device".equals(key))
                            && specFields.containsKey("model")) {
                        param.setResult(specFields.get("model"));
                    }
                }
            });
        } catch (Throwable th2) {
        }
    }

    private static boolean isChipController(Object target, String clsName, Class<?> chipBaseCls) {
        if (chipBaseCls != null && chipBaseCls.isInstance(target)) {
            return true;
        }
        return "VivoDeviceInfoSelfInnovateChipController".equals(clsName)
            || "VivoDeviceInfoBlueImageChipController".equals(clsName)
            || "VivoDeviceInfoIrisDisplayChipController".equals(clsName)
            || "VivoDeviceInfoV1ChipController".equals(clsName)
            || "VivoDeviceInfoImageCapabilitiesController".equals(clsName)
            || clsName.endsWith("ChipController");
    }

    private static void applyIfPresent(XC_MethodHook.MethodHookParam param, String key) {
        String value = specFields.get(key);
        if (value != null) {
            param.setResult(value);
        }
    }

    private static synchronized void loadSpecsIfNeeded() {
        OriginSystemConfig cfg = OriginConfigHolder.current();
        if (cfg == lastSpecSource) {
            return;
        }
        lastSpecSource = cfg;
        specFields.clear();
        clearVivoDeviceInfoCache();
        if (!cfg.getAboutSpecSpoofEnabled()) {
            return;
        }
        putIfNotBlank("model", cfg.getSpoofDeviceModel());
        putIfNotBlank("device_name", cfg.getSpoofDeviceName());
        putIfNotBlank("cpu", cfg.getSpoofProcessor());
        putIfNotBlank("storage", cfg.getSpoofStorage());
        putIfNotBlank("ram", cfg.getSpoofRam());
        putIfNotBlank("storage_compress", cfg.getSpoofStorageCompress());
        putIfNotBlank("chip", cfg.getSpoofSecondaryChip());
        putIfNotBlank("battery", cfg.getSpoofBattery());
    }

    private static void clearVivoDeviceInfoCache() {
        try {
            Class<?> cls = cachedBaseCtrlCls;
            if (cls != null) {
                Object cache = XposedHelpers.getStaticObjectField(cls, "CACHE");
                if (cache instanceof Map) {
                    ((Map<?, ?>) cache).clear();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static ImageView findBannerImageView(View root, String nameHint, int fallbackId) {
        if (root == null) {
            return null;
        }
        try {
            int resId = root.getResources().getIdentifier(nameHint, "id", "com.android.settings");
            if (resId != 0) {
                View v = root.findViewById(resId);
                if (v instanceof ImageView) {
                    return (ImageView) v;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            View v = root.findViewById(fallbackId);
            if (v instanceof ImageView) {
                return (ImageView) v;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void putIfNotBlank(String key, String value) {
        if (value != null && !value.trim().isEmpty()) {
            specFields.put(key, value.trim());
        }
    }

    private static Bitmap loadBannerBitmap() {
        try {
            Uri uri = NeOriginConfig.aboutBannerUri();
            if (uri == null) {
                return null;
            }
            Application app = AndroidAppHelper.currentApplication();
            if (app != null) {
                try (InputStream is = app.getContentResolver().openInputStream(uri)) {
                    if (is != null) {
                        return BitmapFactory.decodeStream(is);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Drawable loadBanner(Resources res) {
        Bitmap bmp = loadBannerBitmap();
        return bmp != null ? new BitmapDrawable(res, bmp) : null;
    }
}
