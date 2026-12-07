package com.z10cam.xposed.camera.hooks

import com.z10cam.core.model.FeatureOverrideValue
import com.z10cam.core.model.HookEntryState
import com.z10cam.xposed.camera.HookContext
import java.lang.reflect.Modifier

/**
 * Tier 3 Feature Lab / Raw Explorer Overrides (automatically bypassed in Safe Mode).
 * Supports boolean, int, float, String, and Enum overrides across FeatureConfig,
 * FeatureConfigMeat ($$MEAT), and FeatureManager, with ART caller deoptimization.
 */
object RawFeatureOverrideHook {

    private const val GROUP = "Feature Lab"

    fun apply(ctx: HookContext) {
        val overrides = ctx.config.rawOverrides
        if (overrides.isEmpty()) return

        if (ctx.safeModeActive) {
            ctx.recordStatus(
                GROUP,
                "${overrides.size} Raw Overrides",
                HookEntryState.SKIPPED,
                "Bypassed by Safe Mode",
            )
            return
        }

        for ((_, override) in overrides) {
            applySingle(ctx, override)
        }
    }

    private fun applySingle(ctx: HookContext, override: FeatureOverrideValue) {
        val targetClasses = when (override.target) {
            "FeatureConfigMeat" -> listOfNotNull(
                ctx.featureConfigMeatDelegateClass,
                ctx.featureConfigMeatBaseClass,
            )
            "FeatureManager" -> listOfNotNull(ctx.featureManagerClass)
            else -> ctx.allFeatureConfigClasses
        }

        var hookedAny = false
        for (clazz in targetClasses) {
            val declared = runCatching { clazz.declaredMethods }.getOrNull() ?: continue
            for (method in declared) {
                if (method.name != override.methodName) continue
                if (Modifier.isAbstract(method.modifiers)) continue

                val parsedValue = parseReturnValue(method.returnType, override.value)
                if (parsedValue == PARSE_FAILED) {
                    ctx.recordStatus(
                        GROUP,
                        "${clazz.simpleName}.${override.methodName}",
                        HookEntryState.FAILED,
                        "Type mismatch: '${override.value}' -> ${method.returnType.simpleName}",
                    )
                    continue
                }
                val ok = ctx.hookSafe(
                    group = GROUP,
                    targetLabel = "${clazz.simpleName}.${override.methodName}",
                    executable = method,
                    detail = "-> ${override.value}",
                ) { parsedValue }
                if (ok) hookedAny = true
            }
        }
        if (hookedAny) {
            ctx.queueDeoptMethodName(override.methodName)
        } else {
            ctx.recordStatus(GROUP, "${override.target}:${override.methodName}", HookEntryState.SKIPPED, "Method not found")
        }
    }

    private val PARSE_FAILED = Any()

    @Suppress("UNCHECKED_CAST")
    private fun parseReturnValue(returnType: Class<*>, raw: String): Any? {
        val trimmed = raw.trim()
        return when {
            returnType == Boolean::class.javaPrimitiveType || returnType == java.lang.Boolean::class.java -> {
                when (trimmed.lowercase()) {
                    "true", "1" -> true
                    "false", "0" -> false
                    else -> PARSE_FAILED
                }
            }
            returnType == Int::class.javaPrimitiveType || returnType == java.lang.Integer::class.java -> {
                trimmed.toIntOrNull() ?: PARSE_FAILED
            }
            returnType == Float::class.javaPrimitiveType || returnType == java.lang.Float::class.java -> {
                trimmed.toFloatOrNull() ?: PARSE_FAILED
            }
            returnType == String::class.java -> trimmed
            returnType.isEnum -> {
                runCatching {
                    java.lang.Enum.valueOf(returnType as Class<out Enum<*>>, trimmed)
                }.getOrDefault(PARSE_FAILED)
            }
            else -> PARSE_FAILED
        }
    }
}
