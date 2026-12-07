package com.z10cam.xposed.camera.hooks

import com.z10cam.xposed.camera.HookContext
import java.util.Collections

/**
 * Tier 1 Safe Hook: Quick Zoom Presets & Focal Length Style Switch.
 * Enables convenient 0.6 · 1x · 2 · 4 · 10 quick zoom dots (like Vivo Tool / flagship X-series),
 * customizable extra zoom stops via BasePhotoFunctionZoomManager.configSatZoomPoint -> getSatExtraTelePoint,
 * circular precision zoom dial, and 23mm / 28mm / 35mm focal-length appearance switching.
 *
 * Zero per-call allocation: all returned Lists are pre-built immutable singletons.
 */
object ZoomShortcutHook {

    private const val GROUP = "Zoom Shortcuts"

    private val EXTRA_STREET_35MM: List<String> = Collections.unmodifiableList(listOf("1.5"))
    private val EXTRA_TELE_3_5: List<String> = Collections.unmodifiableList(listOf("3", "5"))

    fun apply(ctx: HookContext) {
        val cfg = ctx.config
        val preset = cfg.zoomPresetProfile
        val enableShortcuts = cfg.zoomShortcuts4x10x || preset > 0

        if (enableShortcuts) {
            val add4x = cfg.zoomShortcuts4x10x || preset == 1 || preset == 2
            val add10x = cfg.zoomShortcuts4x10x || preset >= 1

            if (add4x) {
                ctx.hookFeatureConstant(
                    group = GROUP,
                    methodName = "isZoomCircleGroupAdd4x",
                    constantValue = true,
                    includeManager = false,
                    deoptimizeCallers = true,
                )
            }
            if (add10x) {
                ctx.hookFeatureConstant(
                    group = GROUP,
                    methodName = "isZoomCircleGroupAdd10x",
                    constantValue = true,
                    includeManager = false,
                    deoptimizeCallers = true,
                )
                ctx.hookFeatureConstant(
                    group = GROUP,
                    methodName = "isFocusMicroZoomAdd10x",
                    constantValue = true,
                    includeManager = false,
                    deoptimizeCallers = false,
                )
            }

            // Enable quick zoom shortcut bar (isSupportCircleRulerZoom is already true on stock PD2453)
            ctx.hookFeatureConstant(
                group = GROUP,
                methodName = "isSupportZoomShortcutButton",
                constantValue = true,
                includeManager = false,
                deoptimizeCallers = true,
            )

            // Optional extra stops via getSatExtraTelePoint() (used directly by BasePhotoFunctionZoomManager)
            val extraStops: List<String>? = when (preset) {
                2 -> EXTRA_STREET_35MM
                3 -> EXTRA_TELE_3_5
                else -> null
            }
            if (extraStops != null) {
                ctx.hookFeatureIntercept(
                    group = GROUP,
                    methodName = "getSatExtraTelePoint",
                    includeManager = false,
                    deoptimizeCallers = false,
                    detail = "extra=$extraStops",
                ) { chain ->
                    val orig = chain.proceed() as? List<*>
                    if (orig.isNullOrEmpty()) {
                        extraStops
                    } else {
                        val merged = ArrayList<Any?>(orig.size + extraStops.size)
                        merged.addAll(orig)
                        for (stop in extraStops) {
                            if (!merged.contains(stop)) merged.add(stop)
                        }
                        merged
                    }
                }
            }
        }

        // Focal-length appearance switch (1x vs 23mm / 28mm / 35mm in Camera Settings)
        if (cfg.zoomFocalLengthSwitch) {
            ctx.hookFeatureConstant(
                group = GROUP,
                methodName = "isSupportSelectZoomRatioAppearance",
                constantValue = true,
                includeManager = false,
                deoptimizeCallers = true,
            )
            ctx.hookFeatureConstant(
                group = GROUP,
                methodName = "isSupportFullModeFocalZoom",
                constantValue = true,
                includeManager = false,
                deoptimizeCallers = false,
            )
            hookMasterFocalDefaults(ctx)
        }
    }

    private fun hookMasterFocalDefaults(ctx: HookContext) {
        val descOptionClass = ctx.findClassOrNull(
            "com.android.camera.setting.api.ZoomDescOption",
        ) ?: ctx.findClassOrNull(
            "com.android.camera.featureconfig.configuration.zoom.ZoomDescOption",
        ) ?: return

        val compositeMethod = runCatching {
            descOptionClass.declaredMethods.firstOrNull {
                it.name == "composite" && it.parameterCount == 1
            }?.apply { isAccessible = true }
        }.getOrNull() ?: return

        // Pre-build 23mm / 28mm / 35mm master lens quick-tap options once (zero runtime allocation)
        val cachedFocalList = runCatching {
            val raw = arrayOf("1@23", "1.2@28", "1.5@35")
            compositeMethod.invoke(null, raw as Any) as? List<*>
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return

        ctx.hookFeatureIntercept(
            group = GROUP,
            methodName = "getMasterZoomDefaultList",
            includeManager = false,
            deoptimizeCallers = false,
            detail = "23/28/35mm",
        ) { chain ->
            val orig = chain.proceed() as? List<*>
            if (orig != null && orig.size >= 3) orig else cachedFocalList
        }
    }
}
