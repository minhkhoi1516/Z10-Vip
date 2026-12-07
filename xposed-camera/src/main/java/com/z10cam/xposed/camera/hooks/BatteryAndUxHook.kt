package com.z10cam.xposed.camera.hooks

import com.z10cam.xposed.camera.HookContext

/**
 * Tier 1 Safe Hook: Low-Battery Flash/Torch & Multi-Frame HDR/Night Restriction Unlock.
 *
 * Verified directly in PD2453 VivoCamera 13.0.51.315 bytecode:
 * - MenuStateWrapper_Flash.isLowBatteryDisableV2() calls FeatureConfig.isSupportLowBatteryFlashV2() (stock=true on PD2453)
 * - FlashPresenter.isLowBatteryDisableV1() calls FeatureConfig.isSupportLowBatteryFlash()
 * - FeatureConfig.getLowBatteryThreshold() returns 10% on stock -> lowered to 1%
 * - FeatureConfig.getLowBatteryPropertyCaptureSingleFrame() -> kept at 0 so Night/HDR never degrades to 1-frame
 * - FeatureConfig.isNeedBurstCloseWaterMark() -> false so burst shots preserve watermarks cleanly
 */
object BatteryAndUxHook {

    private const val GROUP = "Battery & UX"

    fun apply(ctx: HookContext) {
        if (!ctx.config.lowBatteryUnlock) return

        ctx.hookFeatureConstant(
            group = GROUP,
            methodName = "isSupportLowBatteryFlashV2",
            constantValue = false,
            includeManager = false,
            deoptimizeCallers = false,
        )
        ctx.hookFeatureConstant(
            group = GROUP,
            methodName = "isSupportLowBatteryFlash",
            constantValue = false,
            includeManager = false,
            deoptimizeCallers = false,
        )
        ctx.hookFeatureConstant(
            group = GROUP,
            methodName = "getLowBatteryThreshold",
            constantValue = 1,
            includeManager = false,
            deoptimizeCallers = false,
        )
        ctx.hookFeatureConstant(
            group = GROUP,
            methodName = "getLowBatteryPropertyCaptureSingleFrame",
            constantValue = 0,
            includeManager = true,
            deoptimizeCallers = false,
        )
        ctx.hookFeatureConstant(
            group = GROUP,
            methodName = "isNeedBurstCloseWaterMark",
            constantValue = false,
            includeManager = false,
            deoptimizeCallers = false,
        )
    }
}
