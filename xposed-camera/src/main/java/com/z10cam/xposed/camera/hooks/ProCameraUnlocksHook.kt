package com.z10cam.xposed.camera.hooks

import com.z10cam.xposed.camera.HookContext

/**
 * Tier 1 Verified Hidden PD2453 Unlocks:
 * Every single method below was verified present in stock PD2453 VivoCamera 13.0.51.315 DEX
 * with active implementation callers & matching PD2453 hardware (IMX882 50MP OIS + 4-level LED torch).
 * Zero global Android framework hooks — pure constant FeatureConfig overrides with zero runtime lag!
 */
object ProCameraUnlocksHook {

    private const val GROUP_HIRES = "50MP & Motion"
    private const val GROUP_NIGHT = "Pro Night & HDR"
    private const val GROUP_FLASH = "Flash & Torch"
    private const val GROUP_UX = "Viewfinder & UX"

    fun apply(ctx: HookContext) {
        val cfg = ctx.config

        // 1. 50MP Quick High-Resolution Toggle + Motion Snapshot (IMX882 50MP sensor)
        if (cfg.highResAndMotionSnapUnlock) {
            listOf(
                "isSupportPhotoHighResolution",
                "isSupportMotionSnapPhoto",
            ).forEach { name ->
                ctx.hookFeatureConstant(GROUP_HIRES, name, true, includeManager = false, deoptimizeCallers = false)
            }
        }

        // 2. Pro Night OIS, Preview Night NR, RawExtremeNight, RawHDR >1.5x, Lens Flare Fix
        if (cfg.proNightHdrUnlock) {
            listOf(
                "isSupportSuperNightOIS",
                "isSupportPreviewNightNR",
                "isSupportRawExtremeNight",
                "isSupportRawHdrZoomGreaterThan1_5X",
                "isSupportLensFlareFix",
            ).forEach { name ->
                ctx.hookFeatureConstant(GROUP_NIGHT, name, true, includeManager = false, deoptimizeCallers = false)
            }
        }

        // 3. 4-Level Flash/Torch Brightness Control + Modern Torch UI + Night Torch
        //    Hardware backed by PD2453 /vendor/etc/camera/camxoverridesettings.txt torchCurrentTable=35,65,90,110
        if (cfg.proFlashTorchUnlock) {
            listOf(
                "isSupportFlashAdjust",
                "isUseNewFlashTorchUI",
                "isSupportNightTorch",
                "isSupportBackPortraitTorchFillAndFlash",
            ).forEach { name ->
                ctx.hookFeatureConstant(GROUP_FLASH, name, true, includeManager = false, deoptimizeCallers = false)
            }
        }

        // 4. Viewfinder, Front Camera, Teleprompter, Art Moon & Flagship Watermark UX
        if (cfg.viewfinderUxProUnlock) {
            listOf(
                "isSupportPreviewResolutionImprove",
                "isSupportZoomCircleFront",
                "isSupportPrompter",
                "isSupportArtMoon",
                "isSupportFrontVideoHDR",
                "isSupportWatermarkTmplSunset",
                "isWMV4NeedShowParameterAndSignature",
                "isSupportAcquireFpsInMoreSetting",
                "isSupportQuickStartCameraAndShoot",
            ).forEach { name ->
                ctx.hookFeatureConstant(GROUP_UX, name, true, includeManager = false, deoptimizeCallers = false)
            }
        }
    }
}
