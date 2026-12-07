package com.z10cam.hooks.origin.rom

import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Universal Floating Window & Split-Screen Unlocker verified against PD2453 OriginOS 6
 * (`vivo-services.jar` + `services.jar`):
 *
 * Complements [MultiFreeformUnlockHook] (which unlocks 1 -> 10 concurrent floating windows) by
 * lifting Vivo's per-app blacklists, GameCube freeform blocklist, compatibility warning toasts,
 * non-resizable split-screen blocks, and restricted aspect-ratio window resize levels — while
 * strictly excluding system UI, launcher, lockscreen, camera, and in-call overlays so core
 * system surfaces can never get stuck inside a floating/split container.
 */
object UniversalMultiWindowHook {

    private val installed = AtomicBoolean(false)

    private const val ACTIVITY_TYPE_STANDARD = 1

    private val EXCLUDED_PACKAGES = setOf(
        "android",
        "com.bbk.launcher2",
        "com.android.launcher3",
        "com.android.systemui",
        "com.vivo.systemuiplugin",
        "com.android.incallui",
        "com.android.dialer",
        "com.android.phone",
        "com.android.permissioncontroller",
        "com.vivo.permissionmanager",
        "com.vivo.upslide",
        "com.android.camera",
        "com.vivo.fingerprintui",
        "com.vivo.faceui",
        "com.vivo.aod",
        "com.vivo.lockscreen",
        "com.android.keyguard",
    )

    private fun isSafeTargetPackage(pkg: String?): Boolean =
        !pkg.isNullOrBlank() && pkg !in EXCLUDED_PACKAGES

    fun hookSystemServer(module: XposedModule, classLoader: ClassLoader) {
        if (!installed.compareAndSet(false, true)) return

        var hookedCount = 0

        // 1. VivoFreeformActivityManager: isVivoFreeFormSupportsApp, isNeedCompatibilityToast, isSupportWindowLevel
        runCatching {
            val freeformCls = Class.forName("com.android.server.wm.VivoFreeformActivityManager", false, classLoader)
            freeformCls.declaredMethods.forEach { m ->
                if (m.returnType != Boolean::class.javaPrimitiveType) return@forEach
                when (m.name) {
                    "isVivoFreeFormSupportsApp" -> {
                        if (m.parameterCount == 1) {
                            m.isAccessible = true
                            module.hook(m)
                                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                                .intercept { chain ->
                                    val cfg = OriginConfigHolder.current()
                                    if (cfg.universalMultiWindowUnlock) {
                                        val pkg = chain.getArg(0) as? String
                                        if (isSafeTargetPackage(pkg)) {
                                            return@intercept true
                                        }
                                    }
                                    chain.proceed()
                                }
                            hookedCount++
                        }
                    }

                    "isNeedCompatibilityToast" -> {
                        if (m.parameterCount == 1) {
                            m.isAccessible = true
                            module.hook(m)
                                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                                .intercept { chain ->
                                    val cfg = OriginConfigHolder.current()
                                    if (cfg.universalMultiWindowUnlock) {
                                        return@intercept false
                                    }
                                    chain.proceed()
                                }
                            hookedCount++
                        }
                    }

                    "isSupportWindowLevel" -> {
                        if (m.parameterCount == 2) {
                            m.isAccessible = true
                            module.hook(m)
                                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                                .intercept { chain ->
                                    val cfg = OriginConfigHolder.current()
                                    if (cfg.universalMultiWindowUnlock) {
                                        val pkg = chain.getArg(1) as? String
                                        if (isSafeTargetPackage(pkg)) {
                                            return@intercept true
                                        }
                                    }
                                    chain.proceed()
                                }
                            hookedCount++
                        }
                    }
                }
            }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[UniversalMultiWindow] VivoFreeformActivityManager hook failed: ${t.message}")
        }

        // 2. VivoMultiWindowConfig: isNotAllowSplitApp, isUnsupportedNoResizeableCompatApp
        runCatching {
            val mwCfgCls = Class.forName("com.android.server.wm.VivoMultiWindowConfig", false, classLoader)
            mwCfgCls.declaredMethods.forEach { m ->
                if (m.returnType != Boolean::class.javaPrimitiveType || m.parameterCount != 1) return@forEach
                if (m.name == "isNotAllowSplitApp" || m.name == "isUnsupportedNoResizeableCompatApp") {
                    m.isAccessible = true
                    module.hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val cfg = OriginConfigHolder.current()
                            if (cfg.universalMultiWindowUnlock) {
                                val pkg = chain.getArg(0) as? String
                                if (isSafeTargetPackage(pkg)) {
                                    return@intercept false
                                }
                            }
                            chain.proceed()
                        }
                    hookedCount++
                }
            }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[UniversalMultiWindow] VivoMultiWindowConfig hook failed: ${t.message}")
        }

        // 3. Task.isResizeableForVivoSplitScreen(): unlock non-resizable apps ONLY for ACTIVITY_TYPE_STANDARD tasks
        runCatching {
            val taskCls = Class.forName("com.android.server.wm.Task", false, classLoader)
            val mGetActivityType = runCatching {
                taskCls.getMethod("getActivityType").apply { isAccessible = true }
            }.getOrNull()
            val fRealActivity = findFieldInHierarchy(taskCls, "realActivity")

            taskCls.declaredMethods
                .filter { it.name == "isResizeableForVivoSplitScreen" && it.returnType == Boolean::class.javaPrimitiveType }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val cfg = OriginConfigHolder.current()
                            if (cfg.universalMultiWindowUnlock) {
                                val self = chain.thisObject
                                if (self != null && mGetActivityType != null) {
                                    val actType = runCatching { mGetActivityType.invoke(self) as? Int }.getOrNull()
                                    if (actType == ACTIVITY_TYPE_STANDARD) {
                                        val realComp = runCatching { fRealActivity?.get(self) as? android.content.ComponentName }.getOrNull()
                                        val pkg = realComp?.packageName
                                        if (pkg == null || isSafeTargetPackage(pkg)) {
                                            return@intercept true
                                        }
                                    }
                                }
                            }
                            chain.proceed()
                        }
                    hookedCount++
                }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[UniversalMultiWindow] Task hook failed: ${t.message}")
        }

        module.log(Log.INFO, OriginLiveConfig.TAG, "[UniversalMultiWindow] Installed $hookedCount hooks in system_server")
    }

    private fun findFieldInHierarchy(start: Class<*>, name: String): java.lang.reflect.Field? {
        var cur: Class<*>? = start
        while (cur != null && cur != Any::class.java) {
            runCatching { cur.getDeclaredField(name).apply { isAccessible = true } }.getOrNull()?.let { return it }
            cur = cur.superclass
        }
        return null
    }
}
