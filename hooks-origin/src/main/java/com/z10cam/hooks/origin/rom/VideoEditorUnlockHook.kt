package com.z10cam.hooks.origin.rom

import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Verified PD2453 Vivo Video Editor unlocks (`com.vivo.videoeditor`):
 * 1. `videoEditor4k60Hdr`        -> 4K 60fps & HDR/XDR export (`vivo.control.movie_videoeditor4K`,
 *                                   `vivo.hardware.display.xdr_video`, `CommonSwitchDataManager`,
 *                                   `ExportParamsPanelView`)
 * 2. `videoEditorProLocalEffects`-> Unlock flagship-model local LUTs, Portrait LUTs & filters
 *                                   (`vivo.control.portrait*Lut*`, `CommonSwitchDataManager`)
 *
 * All toggles default to `false` and run in `PROTECTIVE` mode.
 */
object VideoEditorUnlockHook {

    private val installed = AtomicBoolean(false)

    fun hook(module: XposedModule, classLoader: ClassLoader) {
        if (!installed.compareAndSet(false, true)) return
        installSystemPropertiesHook(module, classLoader)
        installSwitchManagerHooks(module, classLoader)
        installExportPanelHooks(module, classLoader)
        module.log(Log.INFO, OriginLiveConfig.TAG, "[VideoEditorUnlock] Hooks installed in com.vivo.videoeditor")
    }

    private fun installSystemPropertiesHook(module: XposedModule, classLoader: ClassLoader) {
        val spClass = runCatching { Class.forName("android.os.SystemProperties", false, classLoader) }.getOrNull()
            ?: return

        fun overrideValue(key: String?): Boolean? {
            if (key == null) return null
            val cfg = OriginConfigHolder.current()
            if (cfg.videoEditor4k60Hdr) {
                when (key) {
                    "vivo.control.movie_videoeditor4K",
                    "vivo.hardware.display.xdr_video",
                    -> return true
                }
            }
            if (cfg.videoEditorProLocalEffects) {
                when (key) {
                    "vivo.control.portraitBackgroundLut",
                    "vivo.control.portraitForegroundLut",
                    "vivo.control.portraitLutPreview",
                    -> return true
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

    private fun installSwitchManagerHooks(module: XposedModule, classLoader: ClassLoader) {
        val mgrCls = runCatching {
            Class.forName("com.vivo.videoeditor.config.CommonSwitchDataManager", false, classLoader)
        }.getOrNull() ?: return

        val positiveSupportMethods = setOf(
            "isInSupportProject",
            "isInSupportSeries",
            "isInSupportPlatform",
        )
        mgrCls.declaredMethods
            .filter { it.name in positiveSupportMethods && it.returnType == Boolean::class.javaPrimitiveType }
            .forEach { m ->
                m.isAccessible = true
                runCatching {
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val cfg = OriginConfigHolder.current()
                        if (cfg.videoEditor4k60Hdr || cfg.videoEditorProLocalEffects) {
                            return@intercept true
                        }
                        chain.proceed()
                    }
                }
            }
    }

    private fun installExportPanelHooks(module: XposedModule, classLoader: ClassLoader) {
        val panelCls = runCatching {
            Class.forName("com.vivo.videoeditor.videotrim.viewcontainer.ExportParamsPanelView", false, classLoader)
        }.getOrNull() ?: return

        // Force HDR switch enabled in export panel
        runCatching {
            panelCls.declaredMethods
                .filter { it.name == "setHdrSwitchEnabled" && it.parameterTypes.size == 1 && it.parameterTypes[0] == Boolean::class.javaPrimitiveType }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val cfg = OriginConfigHolder.current()
                        if (cfg.videoEditor4k60Hdr) {
                            return@intercept chain.proceed(arrayOf<Any?>(true))
                        }
                        chain.proceed()
                    }
                }
        }

        // Lift FPS seekbar tick count if artificially capped below 60fps tier
        runCatching {
            panelCls.declaredMethods
                .filter { it.name == "setFpsSeekbarTickCount" && it.parameterTypes.size == 1 && it.parameterTypes[0] == Int::class.javaPrimitiveType }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val cfg = OriginConfigHolder.current()
                        val count = chain.getArg(0) as? Int ?: 0
                        if (cfg.videoEditor4k60Hdr && count in 1..3) {
                            return@intercept chain.proceed(arrayOf<Any?>(4))
                        }
                        chain.proceed()
                    }
                }
        }

        // Lift max export resolution / fps parameters when passed as integers
        runCatching {
            panelCls.declaredMethods
                .filter { it.name == "setMaxSupportExportInformation" }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val cfg = OriginConfigHolder.current()
                        if (cfg.videoEditor4k60Hdr) {
                            val args = chain.args.toTypedArray()
                            var changed = false
                            for (i in args.indices) {
                                val v = args[i]
                                if (v is Int) {
                                    when {
                                        v == 30 -> { args[i] = 60; changed = true }
                                        v == 1080 -> { args[i] = 2160; changed = true }
                                        v == 1920 -> { args[i] = 3840; changed = true }
                                    }
                                }
                            }
                            if (changed) {
                                return@intercept chain.proceed(args)
                            }
                        }
                        chain.proceed()
                    }
                }
        }
    }
}
