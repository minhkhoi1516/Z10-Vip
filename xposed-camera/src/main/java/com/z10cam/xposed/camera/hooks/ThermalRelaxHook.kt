package com.z10cam.xposed.camera.hooks

import com.z10cam.core.model.HookEntryState
import com.z10cam.xposed.camera.HookContext
import java.lang.reflect.Modifier

/**
 * Tier 1 Safe Hook:
 * Relaxes VivoCamera's early thermal throttling (43°C preview/bokeh drop, 47°C single-frame)
 * using DexCacheStore so libdexkit.so is never loaded on subsequent camera boots.
 *
 * SAFETY CEILING: Readings >= 52°C ALWAYS pass through untouched.
 */
object ThermalRelaxHook {

    private const val GROUP = "Thermal Relax"
    private const val BUCKET_THERMAL = "thermal_board_temp"
    private const val MIN_OFFSET_TEMP_C = 38
    private const val HARD_SAFETY_CEILING_C = 52
    private const val FLOOR_REPORTED_TEMP_C = 35

    fun apply(ctx: HookContext) {
        if (!ctx.config.thermalRelaxEnabled || ctx.config.thermalOffsetC <= 0) return
        val offset = ctx.config.thermalOffsetC.coerceIn(1, 8)

        val targets = ctx.resolveCachedOrDexKit(BUCKET_THERMAL) { bridge ->
            bridge.findMethod {
                searchPackages("com.strategy", "com.android.camera")
                matcher {
                    returnType = "int"
                    paramCount = 0
                    usingStrings("camera.debug.board_temp")
                }
            }.mapNotNull { md ->
                runCatching { md.getMethodInstance(ctx.classLoader) }.getOrNull()
            }.filter { !Modifier.isAbstract(it.modifiers) }
        }

        var hooked = false
        for (m in targets) {
            val ok = ctx.hookSafe(
                group = GROUP,
                targetLabel = "${m.declaringClass.name}.${m.name}",
                executable = m,
                detail = "-${offset}°C (ceiling ${HARD_SAFETY_CEILING_C}°C)",
            ) { chain ->
                val raw = (chain.proceed() as? Int) ?: return@hookSafe 0
                if (raw in MIN_OFFSET_TEMP_C until HARD_SAFETY_CEILING_C) {
                    (raw - offset).coerceAtLeast(FLOOR_REPORTED_TEMP_C)
                } else {
                    raw
                }
            }
            if (ok) hooked = true
        }

        // Direct fallback for stock PD2453 VivoCamera 13.0.51.315 (com.strategy.q.l())
        if (!hooked) {
            val qClass = ctx.findClassOrNull("com.strategy.q")
            val fallbackMethod = qClass?.declaredMethods?.firstOrNull {
                it.name == "l" &&
                    Modifier.isStatic(it.modifiers) &&
                    it.parameterCount == 0 &&
                    it.returnType == Int::class.javaPrimitiveType
            }
            if (fallbackMethod != null) {
                ctx.hookSafe(
                    group = GROUP,
                    targetLabel = "com.strategy.q.l (fallback)",
                    executable = fallbackMethod,
                    detail = "-${offset}°C (ceiling ${HARD_SAFETY_CEILING_C}°C)",
                ) { chain ->
                    val raw = (chain.proceed() as? Int) ?: return@hookSafe 0
                    if (raw in MIN_OFFSET_TEMP_C until HARD_SAFETY_CEILING_C) {
                        (raw - offset).coerceAtLeast(FLOOR_REPORTED_TEMP_C)
                    } else {
                        raw
                    }
                }
            } else {
                ctx.recordStatus(GROUP, "TemperatureUtil", HookEntryState.SKIPPED, "Target not found")
            }
        }
    }
}
