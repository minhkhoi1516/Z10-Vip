package com.z10cam.xposed.camera.hooks

import com.z10cam.xposed.camera.HookContext
import java.lang.reflect.Modifier

/**
 * Tier 1 Safe Hooks:
 * - ZEISS color/portrait/humanities unlock with automatic ColorfulButton mutex disable
 *   (FeatureManager.isZEISSBlurLight auto-activates from isCameraSignedByZeiss + getBlurLightVersion;
 *   FeatureManager.isSupportPortraitZeiss hooked directly so 0 SKIPPED hooks!).
 * - Pro Portrait Studio (3D Light, Soft Light Studio, Blur Levels, Sunset Portrait, High-Res Portrait).
 * - Horizon EIS 360° (recordStableVersion 4 or 7) + cached DexKit HelpTips crash guard.
 */
object ZeissAndHorizonHook {

    private const val GROUP_ZEISS = "ZEISS & Color"
    private const val GROUP_PORTRAIT = "Portrait Studio"
    private const val GROUP_EIS = "Horizon EIS"
    private const val BUCKET_HORIZON_TIPS = "horizon_help_tips"

    fun apply(ctx: HookContext) {
        if (ctx.config.zeissUnlock) {
            applyZeiss(ctx)
        }
        if (ctx.config.proPortraitStudioUnlock) {
            applyPortraitStudio(ctx)
        }
        if (ctx.config.horizonEisUnlock) {
            applyHorizonEis(ctx)
        }
    }

    private fun applyZeiss(ctx: HookContext) {
        listOf(
            "isCameraSignedByZeiss",
            "isSupportZeissColor",
            "isSupportPortraitFormulaConfig",
            "isSupportRefocusLight",
            "isHumanitiesColorfulFilter",
            "isHumanitiesSupportFilmColorStyle",
            "isSupportHumanitiesBAWDarkFilterType",
            "isSupportColorMergeStyle",
        ).forEach { methodName ->
            ctx.hookFeatureConstant(
                group = GROUP_ZEISS,
                methodName = methodName,
                constantValue = true,
                includeManager = false,
                deoptimizeCallers = methodName == "isSupportZeissColor" || methodName == "isCameraSignedByZeiss",
            )
        }

        // FeatureManager-only getter (verified in PD2453 DEX)
        ctx.hookFeatureConstant(
            group = GROUP_ZEISS,
            methodName = "isSupportPortraitZeiss",
            constantValue = true,
            includeManager = true,
            deoptimizeCallers = false,
        )

        // AUTO-MUTEX: Disable ColorfulButton so ZEISS Natural/Vivid/Textured selector does not clash
        ctx.hookFeatureConstant(
            group = GROUP_ZEISS,
            methodName = "isSupportColorfulButton",
            constantValue = false,
            includeManager = false,
            deoptimizeCallers = true,
        )

        ctx.hookFeatureConstant(GROUP_ZEISS, "getHumanitiesVersion", 2, deoptimizeCallers = false)
        ctx.hookFeatureConstant(GROUP_ZEISS, "getBlurLightVersion", 3, deoptimizeCallers = false)
        ctx.hookFeatureConstant(GROUP_ZEISS, "getCCVBStyleLutVersion", 3, deoptimizeCallers = false)
        ctx.hookFeatureConstant(GROUP_ZEISS, "getNCStyleLutVersion", 2, deoptimizeCallers = false)

        // Zero-GC watermark check: on PD2453 orig is already false so stackTrace is NEVER allocated!
        val deviceUtilCandidates = listOf(
            "com.android.camera.utils.DeviceUtil",
            "com.android.camera.utils.commonutils.DeviceUtil",
        )
        for (fqcn in deviceUtilCandidates) {
            val clazz = ctx.findClassOrNull(fqcn) ?: continue
            listOf("isYSeries", "isTSeries").forEach { methodName ->
                runCatching {
                    val m = clazz.getDeclaredMethod(methodName)
                    if (!Modifier.isAbstract(m.modifiers)) {
                        ctx.hookSafe(
                            group = GROUP_ZEISS,
                            targetLabel = "${clazz.simpleName}.$methodName",
                            executable = m,
                            detail = "zero-alloc watermark bypass",
                        ) { chain ->
                            val orig = chain.proceed()
                            if (orig != true) return@hookSafe orig
                            val isWatermarkCaller = Thread.currentThread().stackTrace.any { frame ->
                                val cn = frame.className
                                cn.contains("watermark", ignoreCase = true) || cn.contains("WM")
                            }
                            if (isWatermarkCaller) false else true
                        }
                    }
                }
            }
            break
        }
    }

    private fun applyPortraitStudio(ctx: HookContext) {
        listOf(
            "isSupportPortraitModeBlurLevel",
            "isSupport3DLight",
            "isSupportSoftLightStudio",
            "isSupportPortraitSunset",
            "isSupportPortraitHighResolution",
            "isSupportRefocusLight",
        ).forEach { methodName ->
            ctx.hookFeatureConstant(
                group = GROUP_PORTRAIT,
                methodName = methodName,
                constantValue = true,
                includeManager = false,
                deoptimizeCallers = false,
            )
        }
    }

    private fun applyHorizonEis(ctx: HookContext) {
        val version = ctx.config.horizonStableVersion.coerceIn(4, 7)
        // NOTE: isSupportVideoEisSuperForZoom was PRUNED after live PD2453 binary search proved
        // it forces multi-lens SAT+SuperEIS onto Qualcomm CHI HAL, aborting com.qti.chi.override.so!
        // recordStableVersion alone unlocks Horizon Lock cleanly with 0 HAL errors.
        ctx.hookFeatureConstant(
            group = GROUP_EIS,
            methodName = "recordStableVersion",
            constantValue = version,
            includeManager = false,
            deoptimizeCallers = true,
        )

        suppressHorizonHelpTipsCrash(ctx)
    }

    private fun suppressHorizonHelpTipsCrash(ctx: HookContext) {
        val targets = ctx.resolveCachedOrDexKit(BUCKET_HORIZON_TIPS) { bridge ->
            bridge.findMethod {
                searchPackages("com.android.camera")
                matcher {
                    usingStrings("video_horizon_stable_help", "horizon_stable")
                }
            }.take(6).mapNotNull { md ->
                runCatching { md.getMethodInstance(ctx.classLoader) }.getOrNull()
            }.filter { !Modifier.isAbstract(it.modifiers) }
        }

        for (exec in targets) {
            val method = exec as? java.lang.reflect.Method ?: continue
            val retType = method.returnType
            ctx.hookSafe(
                group = GROUP_EIS,
                targetLabel = "${method.declaringClass.simpleName}.${method.name}",
                executable = method,
                detail = "HelpTips crash guard",
            ) { chain ->
                try {
                    chain.proceed()
                } catch (_: Throwable) {
                    defaultReturnValue(retType)
                }
            }
        }
    }

    private fun defaultReturnValue(returnType: Class<*>): Any? = when (returnType) {
        Void.TYPE -> null
        Boolean::class.javaPrimitiveType -> false
        Int::class.javaPrimitiveType -> 0
        Long::class.javaPrimitiveType -> 0L
        Float::class.javaPrimitiveType -> 0f
        Double::class.javaPrimitiveType -> 0.0
        else -> null
    }
}
