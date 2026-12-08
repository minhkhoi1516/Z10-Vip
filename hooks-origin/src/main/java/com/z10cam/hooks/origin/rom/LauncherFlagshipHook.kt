package com.z10cam.hooks.origin.rom

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Verified PD2453 OriginOS 6 Launcher unlocks (`com.bbk.launcher2`):
 * 1. `launcherAppLaunchBlur`   -> `ro.launcher.blur.appLaunch`, dynamic blur & optimized blur algorithm
 * 2. `launcherFlagshipAnims`   -> OriginOS 6.2 / URA / folder layer / widget-break transitions & 120fps blur cap
 * 3. `launcherUnlimitedWidgets`-> Lift Atomic/widget count limit (`AppwidgetUtils` / `d9.h.e(AppWidgetProviderInfo)`)
 *    & unlock free 1×1 resize spans on `AppWidgetProviderInfo` + `com.bbk.launcher2.launcherWidget.LauncherAppWidgetProviderInfo`
 *
 * All toggles default to `false` and run in `PROTECTIVE` mode.
 */
object LauncherFlagshipHook {

    private val installed = AtomicBoolean(false)

    fun hook(module: XposedModule, classLoader: ClassLoader) {
        if (!installed.compareAndSet(false, true)) return
        installSystemPropertiesHook(module, classLoader)
        installBlurMethodHooks(module, classLoader)
        installWidgetUnlockHooks(module, classLoader)
        module.log(Log.INFO, OriginLiveConfig.TAG, "[LauncherFlagship] Hooks installed in com.bbk.launcher2")
    }

    private fun installSystemPropertiesHook(module: XposedModule, classLoader: ClassLoader) {
        val spClass = runCatching { Class.forName("android.os.SystemProperties", false, classLoader) }.getOrNull()
            ?: return

        fun overrideValue(key: String?): Boolean? {
            if (key == null) return null
            val cfg = OriginConfigHolder.current()
            if (cfg.launcherAppLaunchBlur) {
                when (key) {
                    "ro.launcher.blur.appLaunch",
                    "persist.anim.support.frame_blur",
                    "open.persist.island.support.dyblur",
                    "persist.debug.blurlevel_3",
                    -> return true
                }
            }
            if (cfg.launcherFlagshipAnims) {
                when (key) {
                    "persist.anim.support.app_transition_os6",
                    "persist.anim.support.app_transition_os6_2",
                    "persist.anim.support.ura_launcher",
                    "persist.anim.support.ura_support",
                    "persist.anim.support.widget_break_anim",
                    "persist.anim.support.one_widget_shot",
                    "persist.anim.support.async_start",
                    "persist.folder.anim.support.layer.anim",
                    "persist.folder.layer.anim.overlay.doAnim",
                    -> return true
                    "ro.vivo.unlock_anim.disable" -> return false
                }
            }
            return null
        }

        runCatching {
            val get1 = spClass.getDeclaredMethod("get", String::class.java)
            module.hook(get1).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                val v = overrideValue(chain.getArg(0) as? String)
                if (v != null) return@intercept if (v) "1" else "0"
                chain.proceed()
            }
        }
        runCatching {
            val get2 = spClass.getDeclaredMethod("get", String::class.java, String::class.java)
            module.hook(get2).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                val key = chain.getArg(0) as? String
                val def = chain.getArg(1) as? String
                val v = overrideValue(key)
                if (v != null) {
                    val boolStyle = def == "true" || def == "false"
                    return@intercept if (boolStyle) v.toString() else if (v) "1" else "0"
                }
                chain.proceed()
            }
        }
        runCatching {
            val getBool = spClass.getDeclaredMethod("getBoolean", String::class.java, Boolean::class.javaPrimitiveType)
            module.hook(getBool).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                val v = overrideValue(chain.getArg(0) as? String)
                if (v != null) return@intercept v
                chain.proceed()
            }
        }
        runCatching {
            val getInt = spClass.getDeclaredMethod("getInt", String::class.java, Int::class.javaPrimitiveType)
            module.hook(getInt).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                val v = overrideValue(chain.getArg(0) as? String)
                if (v != null) return@intercept if (v) 1 else 0
                chain.proceed()
            }
        }
    }

    private fun installBlurMethodHooks(module: XposedModule, classLoader: ClassLoader) {
        // Dynamic blur support queries
        val boolTrueTargets = listOf(
            "com.android.quickstep.recents.plugin.LauncherServer" to "isSupportDynamicBlur",
            "com.bbk.launcher2.ui.indicator.IndicatorSearchView\$IndicatorSearchBg" to "isSupportBlur",
        )
        boolTrueTargets.forEach { (clsName, methodName) ->
            runCatching {
                val cls = Class.forName(clsName, false, classLoader)
                cls.declaredMethods.filter { it.name == methodName }.forEach { m ->
                    m.isAccessible = true
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val cfg = OriginConfigHolder.current()
                        if (cfg.launcherAppLaunchBlur) {
                            return@intercept true
                        }
                        chain.proceed()
                    }
                }
            }
        }

        // Optimized blur algorithm setters
        val optBlurClasses = listOf(
            "com.vivo.blur.VivoBlurView" to "enableOptimizedBlurAlgorithm",
            "com.vivo.blur.VivoNativeBlurView" to "enableOptimizedBlurAlgorithm",
            "com.android.quickstep.views.VivoDynamicBlurView" to "setEnableOptimizedBlurAlgorithm",
            "com.android.quickstep.views.VivoDynamicNativeBlurView" to "setEnableOptimizedBlurAlgorithm",
            "com.bbk.launcher2.ui.blur.NewVivoDynamicNativeBlurView" to "setEnableOptimizedBlurAlgorithm",
        )
        optBlurClasses.forEach { (clsName, methodName) ->
            runCatching {
                val cls = Class.forName(clsName, false, classLoader)
                val m = cls.getDeclaredMethod(methodName, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val cfg = OriginConfigHolder.current()
                    if (cfg.launcherAppLaunchBlur) {
                        return@intercept chain.proceed(arrayOf<Any?>(true))
                    }
                    chain.proceed()
                }
            }
        }

        // Consolidated 144Hz blur FPS unlock for VivoBlurView + VivoNativeBlurView in Launcher
        for (blurCls in listOf("com.vivo.blur.VivoBlurView", "com.vivo.blur.VivoNativeBlurView")) {
            runCatching {
                val cls = Class.forName(blurCls, false, classLoader)
                val m = cls.getDeclaredMethod("setMaxBlurFps", Int::class.javaPrimitiveType).apply { isAccessible = true }
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val cfg = OriginConfigHolder.current()
                    val fps = chain.getArg(0) as? Int ?: 0
                    if ((cfg.launcherFlagshipAnims || cfg.launcherAntiThermalThrottle) && fps in 1..143) {
                        return@intercept chain.proceed(arrayOf<Any?>(144))
                    }
                    chain.proceed()
                }
            }
        }
    }

    private fun installWidgetUnlockHooks(module: XposedModule, classLoader: ClassLoader) {
        // 1. Free 1×1 widget resize spans directly on AppWidgetProviderInfo returned inside BBKLauncher2
        runCatching {
            val awmCls = AppWidgetManager::class.java
            awmCls.declaredMethods
                .filter {
                    it.name == "getInstalledProviders" ||
                        it.name == "getInstalledProvidersForProfile" ||
                        it.name == "getInstalledProvidersForPackage"
                }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val res = chain.proceed()
                        val cfg = OriginConfigHolder.current()
                        if (cfg.launcherUnlimitedWidgets && res is List<*>) {
                            res.forEach { item ->
                                if (item is AppWidgetProviderInfo) relaxWidgetResizeBounds(item)
                            }
                        }
                        res
                    }
                }
            awmCls.declaredMethods
                .filter { it.name == "getAppWidgetInfo" && it.returnType == AppWidgetProviderInfo::class.java }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val res = chain.proceed()
                        val cfg = OriginConfigHolder.current()
                        if (cfg.launcherUnlimitedWidgets && res is AppWidgetProviderInfo) {
                            relaxWidgetResizeBounds(res)
                        }
                        res
                    }
                }
        }

        // 2. Verified PD2453 BBKLauncher2 widget wrapper: com.bbk.launcher2.launcherWidget.LauncherAppWidgetProviderInfo
        runCatching {
            val cls = Class.forName(
                "com.bbk.launcher2.launcherWidget.LauncherAppWidgetProviderInfo",
                false,
                classLoader,
            )
            // Setter accepting AppWidgetProviderInfo (PD2453: U4(AppWidgetProviderInfo)V)
            cls.declaredMethods
                .filter {
                    it.parameterTypes.size == 1 &&
                        it.parameterTypes[0] == AppWidgetProviderInfo::class.java &&
                        it.returnType == Void.TYPE
                }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val cfg = OriginConfigHolder.current()
                        if (cfg.launcherUnlimitedWidgets) {
                            (chain.getArg(0) as? AppWidgetProviderInfo)?.let { relaxWidgetResizeBounds(it) }
                        }
                        chain.proceed()
                    }
                }
            // Getter returning AppWidgetProviderInfo (getInfo())
            cls.declaredMethods
                .filter { it.name == "getInfo" && it.returnType == AppWidgetProviderInfo::class.java }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val res = chain.proceed()
                        val cfg = OriginConfigHolder.current()
                        if (cfg.launcherUnlimitedWidgets && res is AppWidgetProviderInfo) {
                            relaxWidgetResizeBounds(res)
                        }
                        res
                    }
                }
        }

        // 3. Fallback standard Launcher3/unobfuscated initSpans (for non-obfuscated builds)
        listOf(
            "com.bbk.launcher2.widget.LauncherAppWidgetProviderInfo",
            "com.android.launcher3.widget.LauncherAppWidgetProviderInfo",
        ).forEach { clsName ->
            runCatching {
                val cls = Class.forName(clsName, false, classLoader)
                cls.declaredMethods.filter { it.name == "initSpans" }.forEach { m ->
                    m.isAccessible = true
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val res = chain.proceed()
                        val cfg = OriginConfigHolder.current()
                        if (cfg.launcherUnlimitedWidgets) {
                            chain.thisObject?.let { obj ->
                                setIntFieldIfExists(obj, "minSpanX", 1)
                                setIntFieldIfExists(obj, "minSpanY", 1)
                                setIntFieldIfExists(obj, "resizeMode", AppWidgetProviderInfo.RESIZE_BOTH)
                            }
                        }
                        res
                    }
                }
            }
        }

        // 4. Verified PD2453 AppwidgetUtils.checkWidgetReachMaximum(AppWidgetProviderInfo): Boolean
        //    Exact live PD2453 class: d9.h.e(AppWidgetProviderInfo)Z — verified structurally by static ComponentName fields!
        runCatching {
            val cls = Class.forName("d9.h", false, classLoader)
            val hasComponentFields = cls.declaredFields.count {
                Modifier.isStatic(it.modifiers) && it.type == ComponentName::class.java
            } >= 5
            if (hasComponentFields) {
                val checkMax = cls.getDeclaredMethod("e", AppWidgetProviderInfo::class.java)
                if (Modifier.isStatic(checkMax.modifiers) && checkMax.returnType == Boolean::class.javaPrimitiveType) {
                    checkMax.isAccessible = true
                    module.hook(checkMax).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val cfg = OriginConfigHolder.current()
                        if (cfg.launcherUnlimitedWidgets) {
                            return@intercept false
                        }
                        chain.proceed()
                    }
                    module.log(Log.INFO, OriginLiveConfig.TAG, "[LauncherFlagship] Hooked AppwidgetUtils checkWidgetReachMaximum (d9.h.e)")
                }
            }
        }

        // Unobfuscated fallback if Vivo exposes checkWidgetReachMaximum directly
        listOf(
            "com.bbk.launcher2.Launcher",
            "com.bbk.launcher2.ui.Workspace",
        ).forEach { clsName ->
            runCatching {
                val cls = Class.forName(clsName, false, classLoader)
                cls.declaredMethods
                    .filter { it.name == "checkWidgetReachMaximum" && it.returnType == Boolean::class.javaPrimitiveType }
                    .forEach { m ->
                        m.isAccessible = true
                        module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                            val cfg = OriginConfigHolder.current()
                            if (cfg.launcherUnlimitedWidgets) {
                                return@intercept false
                            }
                            chain.proceed()
                        }
                    }
            }
        }
    }

    private fun relaxWidgetResizeBounds(info: AppWidgetProviderInfo) {
        info.resizeMode = AppWidgetProviderInfo.RESIZE_BOTH
        if (info.minResizeWidth > 1) info.minResizeWidth = 1
        if (info.minResizeHeight > 1) info.minResizeHeight = 1
    }

    private fun setIntFieldIfExists(target: Any, fieldName: String, value: Int) {
        var c: Class<*>? = target.javaClass
        while (c != null && c != Any::class.java) {
            val f = runCatching { c.getDeclaredField(fieldName).apply { isAccessible = true } }.getOrNull()
            if (f != null && f.type == Int::class.javaPrimitiveType) {
                runCatching { f.setInt(target, value) }
                return
            }
            c = c.superclass
        }
    }
}
