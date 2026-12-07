package com.z10cam.hooks.origin.rom

import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight, bytecode-verified Thermal Animation & Refresh-Rate Bottleneck Unlock
 * for PD2453 (iQOO Z10 Turbo Pro, Snapdragon 8s Gen 4 / 144Hz OLED / OriginOS 6).
 *
 * Gated strictly by [com.z10cam.hooks.origin.OriginConfig.launcherAntiThermalThrottle].
 * Never touches kernel thermal daemon, charging limits, or battery emergency thermal shutdown —
 * only lifts OriginOS 6's aggressive 60/90Hz UI/animation refresh-rate & blur-FPS caps when warm.
 *
 * Bytecode targets verified against PD2453 `vivo-services.jar` (`android`) & `SystemUIPlugin.apk`:
 * 1. `com.vivo.services.rrm.scene.PowerScene.getRealFps(PhysicalDisplay, RefreshRateRequest)`:
 *    When PEM/Thermal posts a `Power` scene thermal cap (`priority == thermalPriority()` or
 *    `isThermalReason(reason)`), lifts the returned FPS from 60/90Hz back to the user's configured
 *    high refresh rate (120Hz or 144Hz; respects manual 60Hz battery choice).
 * 2. `com.vivo.services.rrm.GlobalConfigs.isAnimationHighRate()` / `isActivitySwitchHightRate()`
 *    / `getAnimationRefreshRate()`:
 *    Keeps window & activity-switch animations on the high refresh-rate tier when warm.
 * 3. `com.vivo.services.rrm.scene.AnimationScene.getRealFps(PhysicalDisplay, RefreshRateRequest)`:
 *    Prevents `AnimationScene` from dipping below the user's high refresh rate during transitions.
 * 4. `com.vivo.blur.VivoBlurView` / `VivoNativeBlurView` (`setMaxBlurFps`) in SystemUI/Plugin:
 *    Keeps real-time control-center/notification blur at full 144Hz instead of dropping to 60Hz.
 */
object ThermalAnimUnlockHook {

    private val systemServerInstalled = AtomicBoolean(false)

    private fun isEnabled(): Boolean = OriginConfigHolder.current().launcherAntiThermalThrottle

    fun hookSystemServer(module: XposedModule, classLoader: ClassLoader) {
        if (!systemServerInstalled.compareAndSet(false, true)) return
        var hooked = 0

        val clsGlobalConfigs = runCatching {
            Class.forName("com.vivo.services.rrm.GlobalConfigs", false, classLoader)
        }.getOrNull()
        val mUserMaxFps: Method? = clsGlobalConfigs?.let {
            runCatching { it.getDeclaredMethod("getUserSettingMaxRefreshRate").apply { isAccessible = true } }.getOrNull()
        }

        val clsPhysicalDisplay = runCatching {
            Class.forName("com.vivo.services.rrm.PhysicalDisplay", false, classLoader)
        }.getOrNull()
        val mDisplayMaxFps: Method? = clsPhysicalDisplay?.let {
            runCatching { it.getDeclaredMethod("getMaxRefreshRate").apply { isAccessible = true } }.getOrNull()
        }

        fun resolveDesiredHighFps(display: Any?): Int {
            val dispMax = runCatching { (mDisplayMaxFps?.invoke(display) as? Int) ?: 0 }.getOrDefault(0)
            val userMax = runCatching { (mUserMaxFps?.invoke(null) as? Int) ?: -1 }.getOrDefault(-1)
            // Respect explicit manual 60Hz setting in Display Settings
            if (userMax in 1..60) return userMax
            val ceiling = if (dispMax in 61..240) dispMax else 144
            return when {
                userMax in 61..240 -> minOf(userMax, ceiling)
                else -> ceiling // Smart/Auto mode (userMax <= 1) -> full panel peak (144Hz on PD2453)
            }
        }

        // 1. PowerScene.getRealFps(PhysicalDisplay, RefreshRateRequest)
        //    Lifts Thermal PowerScene 60/90Hz caps cleanly without breaking handle lifecycle.
        runCatching {
            val clsPower = Class.forName("com.vivo.services.rrm.scene.PowerScene", false, classLoader)
            val clsReq = Class.forName("com.vivo.services.rrm.RefreshRateRequest", false, classLoader)
            val mThermalPriority = runCatching {
                clsPower.getDeclaredMethod("thermalPriority").apply { isAccessible = true }
            }.getOrNull()
            val mIsThermalReason = runCatching {
                clsPower.getDeclaredMethod("isThermalReason", String::class.java).apply { isAccessible = true }
            }.getOrNull()
            val fPriority: Field? = runCatching {
                clsReq.getDeclaredField("priority").apply { isAccessible = true }
            }.getOrNull()
            val fReason: Field? = runCatching {
                clsReq.getDeclaredField("reason").apply { isAccessible = true }
            }.getOrNull()

            if (clsPhysicalDisplay != null) {
                val mGetRealFps = clsPower.getDeclaredMethod("getRealFps", clsPhysicalDisplay, clsReq)
                    .apply { isAccessible = true }
                module.hook(mGetRealFps).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val orig = (chain.proceed() as? Int) ?: return@intercept 0
                    if (!isEnabled() || orig <= 0) return@intercept orig

                    val display = chain.getArg(0)
                    val req = chain.getArg(1) ?: return@intercept orig
                    val thermalPrio = runCatching { (mThermalPriority?.invoke(null) as? Int) ?: 90050 }.getOrDefault(90050)
                    val reqPrio = runCatching { fPriority?.getInt(req) ?: -1 }.getOrDefault(-1)
                    val reason = runCatching { fReason?.get(req) as? String }.getOrNull()
                    val isThermal = (reqPrio == thermalPrio) ||
                        (reason != null && runCatching { mIsThermalReason?.invoke(null, reason) == true }.getOrDefault(false))

                    if (isThermal) {
                        val desired = resolveDesiredHighFps(display)
                        if (desired > 60 && orig < desired) {
                            return@intercept desired
                        }
                    }
                    orig
                }
                hooked++
            }
        }

        // 2. GlobalConfigs: always allow high-rate animations & activity switches
        if (clsGlobalConfigs != null) {
            for (name in listOf("isAnimationHighRate", "isActivitySwitchHightRate")) {
                runCatching {
                    val m = clsGlobalConfigs.getDeclaredMethod(name).apply { isAccessible = true }
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        if (isEnabled()) return@intercept true
                        chain.proceed()
                    }
                    hooked++
                }
            }
            runCatching {
                val mAnimFps = clsGlobalConfigs.getDeclaredMethod("getAnimationRefreshRate")
                    .apply { isAccessible = true }
                module.hook(mAnimFps).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val orig = (chain.proceed() as? Int) ?: return@intercept 0
                    if (!isEnabled() || orig <= 0) return@intercept orig
                    val userMax = runCatching { (mUserMaxFps?.invoke(null) as? Int) ?: -1 }.getOrDefault(-1)
                    if (userMax in 1..60) return@intercept orig
                    val target = if (userMax in 61..240) userMax else 144
                    if (orig < target) target else orig
                }
                hooked++
            }
        }

        // 3. AnimationScene.getRealFps(PhysicalDisplay, RefreshRateRequest)
        runCatching {
            val clsAnim = Class.forName("com.vivo.services.rrm.scene.AnimationScene", false, classLoader)
            val clsReq = Class.forName("com.vivo.services.rrm.RefreshRateRequest", false, classLoader)
            if (clsPhysicalDisplay != null) {
                val mGetRealFps = clsAnim.getDeclaredMethod("getRealFps", clsPhysicalDisplay, clsReq)
                    .apply { isAccessible = true }
                module.hook(mGetRealFps).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    val orig = (chain.proceed() as? Int) ?: return@intercept 0
                    if (!isEnabled() || orig <= 0) return@intercept orig
                    val desired = resolveDesiredHighFps(chain.getArg(0))
                    if (desired > 60 && orig < desired) desired else orig
                }
                hooked++
            }
        }

        module.log(
            Log.INFO,
            OriginLiveConfig.TAG,
            "[ThermalAnimUnlock] Installed $hooked RRM thermal/animation FPS hooks in system_server",
        )
    }

    fun hookSystemUiBlurFps(module: XposedModule, classLoader: ClassLoader) {
        var hooked = 0
        for (clsName in listOf("com.vivo.blur.VivoBlurView", "com.vivo.blur.VivoNativeBlurView")) {
            runCatching {
                val cls = Class.forName(clsName, false, classLoader)
                val m = cls.getDeclaredMethod("setMaxBlurFps", Int::class.javaPrimitiveType)
                    .apply { isAccessible = true }
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (isEnabled()) {
                        val fps = chain.getArg(0) as? Int ?: 0
                        if (fps in 1..143) {
                            return@intercept chain.proceed(arrayOf<Any?>(144))
                        }
                    }
                    chain.proceed()
                }
                hooked++
            }
        }
        if (hooked > 0) {
            module.log(
                Log.INFO,
                OriginLiveConfig.TAG,
                "[ThermalAnimUnlock] Installed $hooked VivoBlurView 144Hz hooks in SystemUI/Plugin",
            )
        }
    }
}
