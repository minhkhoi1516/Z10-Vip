package com.z10cam.hooks.origin.rom

import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight, bytecode-verified Thermal Animation, CPU/UClamp Bottleneck & 144Hz Unlock
 * for PD2453 (iQOO Z10 Turbo Pro, Snapdragon 8s Gen 4 / 144Hz OLED / OriginOS 6).
 *
 * Gated strictly by [com.z10cam.hooks.origin.OriginConfig.launcherAntiThermalThrottle].
 *
 * SAFETY GUARANTEE: Never touches `/vendor/bin/thermal-engine-v2` (115C CPU/GPU / 90C battery
 * emergency shutdown), Thermal HAL SHUTDOWN, USB overheat alarm, or charging limits —
 * only lifts OriginOS 6's aggressive 34-38C software UI/CPU/FPS throttling during hot app-spam.
 *
 * Verified live PD2453 targets:
 * 1. `system_server` (`vivo-services.jar`):
 *    - `PowerScene.getRealFps` & `AnimationScene.getRealFps` -> keep 120/144Hz during warm transitions
 *    - `GlobalConfigs.isAnimationHighRate` / `isActivitySwitchHightRate` / `getAnimationRefreshRate`
 *      / `getAppRequestRefreshRate` -> lift 120Hz ceiling cleanly to panel peak (144Hz on PD2453)
 * 2. `com.pemPieProcess` / `com.vivo.pem` (`PowerEffectManager.apk`):
 *    - `ThermalTypeConfig` (`a()I`, `f(I)V`, `g(I)V`) -> lift 34C normal wall (`1`) & safe mode (`10`)
 *      to Performance ceiling (`3`) without ever downgrading higher GameCube thermal tiers (`4`/`5`/`25`)
 *    - `Cgroups.executeCgroupAction` (`*_set`), `ActiveLoadReductionPlugin.execute`
 *      (`active_load_temp_update`, `start_load_tracking`), `OverloadThread.execute`
 *      (`overload_thread_*`), `PowerTuningPlugin.execute` (`scene_tuning`) -> return primitive `false`
 *      so software CPU/uclamp throttling never chokes app-spam animations while `*_clr` cleanup runs normally.
 * 3. `com.android.systemui` & `com.vivo.systemuiplugin`:
 *    - `VivoBlurView` / `VivoNativeBlurView` (`setMaxBlurFps`) -> 144Hz real-time blur.
 */
object ThermalAnimUnlockHook {

    private val systemServerInstalled = AtomicBoolean(false)
    private val pemHookedLoaders = ConcurrentHashMap.newKeySet<Int>()
    private val blurFpsHookedLoaders = ConcurrentHashMap.newKeySet<Int>()

    private val PEM_CPU_THROTTLE_ACTIONS = setOf(
        "overload_thread_temp_update",
        "overload_thread_process_state_set",
        "overload_thread_system_state_set",
        "active_load_temp_update",
        "start_load_tracking",
    )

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
            // Respect explicit manual 60Hz battery-saver setting in Display Settings
            if (userMax in 1..60) return userMax
            val ceiling = if (dispMax in 61..240) dispMax else 144
            return when {
                // In Smart/Auto (<=1) or High (>=120 on a 144Hz panel), allow full panel peak during animations
                userMax >= 120 || userMax <= 1 -> ceiling
                userMax in 61..119 -> minOf(userMax, ceiling)
                else -> ceiling
            }
        }

        // 1. PowerScene.getRealFps(PhysicalDisplay, RefreshRateRequest)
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

        // 2. GlobalConfigs: always allow high-rate animations & lift 120Hz public cap to 144Hz panel max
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
                    val target = if (userMax in 61..119) userMax else 144
                    if (orig < target) target else orig
                }
                hooked++
            }
            if (clsPhysicalDisplay != null) {
                runCatching {
                    val mAppReq = clsGlobalConfigs.getDeclaredMethod(
                        "getAppRequestRefreshRate",
                        clsPhysicalDisplay,
                        Int::class.javaPrimitiveType,
                    ).apply { isAccessible = true }
                    module.hook(mAppReq).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        val orig = (chain.proceed() as? Int) ?: return@intercept 0
                        if (!isEnabled()) return@intercept orig
                        val reqFps = (chain.getArg(1) as? Int) ?: return@intercept orig
                        if (reqFps <= orig) return@intercept orig
                        val desired = resolveDesiredHighFps(chain.getArg(0))
                        if (desired > orig) minOf(reqFps, desired) else orig
                    }
                    hooked++
                }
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

    /**
     * Hooks `com.pemPieProcess` (`PowerEffectManager.apk`) when `launcherAntiThermalThrottle` is ON:
     * - Safely lifts 34C normal thermal wall (`1`) & safe mode (`10`) -> Performance (`3`), never
     *   downgrading higher GameCube thermal profiles (`4`/`5`/`25`).
     * - Blocks software CPU/uclamp/cgroup throttling (`*_set`, `start_load_tracking`, `scene_tuning`)
     *   returning primitive `false` (matching `boolean` return type so PROTECTIVE never falls back!).
     */
    fun hookPem(module: XposedModule, classLoader: ClassLoader) {
        if (!pemHookedLoaders.add(System.identityHashCode(classLoader))) return
        var hooked = 0

        fun blockedResult(m: Method): Any? =
            if (m.returnType == Boolean::class.javaPrimitiveType) false else null

        fun extractAction(args: List<Any?>): String {
            for (a in args) {
                if (a is String && a.isNotBlank()) return a
            }
            return ""
        }

        // 1. ThermalTypeConfig: lift type 1 (34C wall) / 10 (safe mode) -> 3 (Perf floor)
        runCatching {
            val cls = Class.forName("com.ueppp.misc.temperature.ThermalTypeConfig", false, classLoader)
            cls.declaredMethods.forEach { m ->
                when {
                    m.parameterTypes.size == 1 && m.parameterTypes[0] == Int::class.javaPrimitiveType -> {
                        m.isAccessible = true
                        module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                            if (isEnabled() && chain.args.size == 1 && chain.args[0] is Int) {
                                val raw = chain.args[0] as Int
                                if (raw == 1 || raw == 10) {
                                    return@intercept chain.proceed(arrayOf<Any?>(3))
                                }
                            }
                            chain.proceed()
                        }
                        hooked++
                    }
                    m.parameterTypes.isEmpty() && m.returnType == Int::class.javaPrimitiveType -> {
                        m.isAccessible = true
                        module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                            val res = chain.proceed()
                            if (isEnabled() && res is Int && (res == 1 || res == 10)) {
                                return@intercept 3
                            }
                            res
                        }
                        hooked++
                    }
                }
            }
        }

        // 2. Cgroups.executeCgroupAction: block *_set CPU/uclamp/freq caps, allow *_clr cleanup
        runCatching {
            val cls = Class.forName("com.ueppp.misc.cpu.Cgroups", false, classLoader)
            val m = (
                cls.declaredMethods.firstOrNull { it.name == "executeCgroupAction" }
                    ?: cls.declaredMethods.firstOrNull { it.name == "execute" }
                )?.apply { isAccessible = true }
            if (m != null) {
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (isEnabled() && extractAction(chain.args).endsWith("_set")) {
                        return@intercept blockedResult(m)
                    }
                    chain.proceed()
                }
                hooked++
            }
        }

        // 3. OverloadThread & ActiveLoadReductionPlugin: block software CPU/uclamp load throttling
        for (clsName in listOf(
            "com.ueppp.misc.cpu.OverloadThread",
            "com.ueppp.misc.cpu.ActiveLoadReductionPlugin",
        )) {
            runCatching {
                val cls = Class.forName(clsName, false, classLoader)
                val m = cls.declaredMethods.firstOrNull { it.name == "execute" }?.apply { isAccessible = true }
                if (m != null) {
                    module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                        if (isEnabled() && extractAction(chain.args) in PEM_CPU_THROTTLE_ACTIONS) {
                            return@intercept blockedResult(m)
                        }
                        chain.proceed()
                    }
                    hooked++
                }
            }
        }

        // 4. PowerTuningPlugin: block scene_tuning CPU frequency reduction
        runCatching {
            val cls = Class.forName("com.ueppp.misc.cpu.PowerTuningPlugin", false, classLoader)
            val m = cls.declaredMethods.firstOrNull { it.name == "execute" }?.apply { isAccessible = true }
            if (m != null) {
                module.hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                    if (isEnabled() && extractAction(chain.args) == "scene_tuning") {
                        return@intercept blockedResult(m)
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
                "[ThermalAnimUnlock] Installed $hooked PEM CPU/uclamp/thermalType hooks in com.pemPieProcess",
            )
        }
    }

    fun hookSystemUiBlurFps(module: XposedModule, classLoader: ClassLoader) {
        if (!blurFpsHookedLoaders.add(System.identityHashCode(classLoader))) return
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
