package com.z10cam.xposed.camera.hooks

import android.view.View
import com.z10cam.core.model.HookEntryState
import com.z10cam.xposed.camera.HookContext
import java.lang.reflect.Method

/**
 * Tier 1 Safe Hook: OriginOS Native Frosted Blur for Camera UI (VBlurUtil).
 * Uses Vivo's built-in SurfaceFlinger hardware material API (com.android.camera.utils.VBlurUtil)
 * verified on PD2453 OriginOS 6 (ro.surface_flinger.supports_background_blur=1) to apply
 * zero-overhead real-time frosted glass blur to:
 *   1. ZoomCircleGroupBackground (Photo / Video / Night zoom pill bar)
 *   2. PortraitSettingZoomCircleGroupBackground (Portrait 24 · 35 · 51mm focal pill bar)
 *
 * Gracefully no-ops if VBlurUtil or SurfaceFlinger material methods are unavailable.
 */
object CameraBlurUiHook {

    private const val GROUP = "Camera UI Blur"

    @Volatile
    private var setMaterialMethod: Method? = null

    @Volatile
    private var setCornerRadiusMethod: Method? = null

    fun apply(ctx: HookContext) {
        if (!ctx.config.cameraUiBlurEnabled) return

        val vBlurUtil = ctx.findClassOrNull("com.android.camera.utils.VBlurUtil")
        if (vBlurUtil == null) {
            ctx.recordStatus(GROUP, "VBlurUtil", HookEntryState.SKIPPED, "Class not found")
            return
        }

        setMaterialMethod = runCatching {
            vBlurUtil.getDeclaredMethod(
                "setMaterial",
                View::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
            ).apply { isAccessible = true }
        }.getOrNull()

        setCornerRadiusMethod = runCatching {
            vBlurUtil.getDeclaredMethod(
                "setMaterialCornerRadius",
                View::class.java,
                Float::class.javaPrimitiveType,
            ).apply { isAccessible = true }
        }.getOrNull()

        if (setMaterialMethod == null) {
            ctx.recordStatus(GROUP, "VBlurUtil.setMaterial", HookEntryState.SKIPPED, "Method missing")
            return
        }

        // 1. Photo / Video / Pro zoom pill capsule (ZoomCircleGroupBackground)
        ctx.findClassOrNull(
            "com.android.camera.ui.commonui.zoomui.widget.circlegroup.ZoomCircleGroupBackground",
        )?.let { zoomBgClass ->
            runCatching {
                val onFinish = zoomBgClass.getDeclaredMethod("onFinishInflate")
                ctx.hookSafe(
                    group = GROUP,
                    targetLabel = "ZoomCircleGroupBackground.onFinishInflate",
                    executable = onFinish,
                    detail = "OriginOS VBlurUtil frosted zoom pill",
                ) { chain ->
                    val res = chain.proceed()
                    (chain.thisObject as? View)?.let { applyFrostedPillBlur(it, 22f) }
                    res
                }
            }
        }

        // 2. Portrait focal pill capsule (PortraitSettingZoomCircleGroupBackground)
        ctx.findClassOrNull(
            "com.android.camera.ui.settingsui.portraitzoomui.PortraitSettingZoomCircleGroupBackground",
        )?.let { portraitBgClass ->
            val ctor = runCatching {
                portraitBgClass.declaredConstructors.firstOrNull { it.parameterCount == 2 }
            }.getOrNull()
            if (ctor != null) {
                ctx.hookSafe(
                    group = GROUP,
                    targetLabel = "PortraitSettingZoomCircleGroupBackground.<init>",
                    executable = ctor,
                    detail = "OriginOS VBlurUtil frosted portrait pill",
                ) { chain ->
                    val res = chain.proceed()
                    (chain.thisObject as? View)?.let { applyFrostedPillBlur(it, 22f) }
                    res
                }
            }
        }
    }

    private fun applyFrostedPillBlur(view: View, cornerRadiusDp: Float) {
        runCatching {
            // OriginOS dark translucent frosted glass material (style=200, type=1 matches Camera MoreUI/BCamera)
            val ok = setMaterialMethod?.invoke(null, view, 200, 1) as? Boolean
            if (ok == true) {
                val radiusPx = view.resources.displayMetrics.density * cornerRadiusDp
                setCornerRadiusMethod?.invoke(null, view, radiusPx)
            }
        }
    }
}
