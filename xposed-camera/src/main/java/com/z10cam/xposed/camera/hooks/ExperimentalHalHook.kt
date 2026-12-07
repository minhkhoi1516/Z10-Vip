package com.z10cam.xposed.camera.hooks

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import com.z10cam.core.model.HookEntryState
import com.z10cam.xposed.camera.HookContext

/**
 * Tier 2 Experimental HAL Unlocks (automatically bypassed when Crash-Loop Safe Mode is active):
 * - VideoEnhanceConfiguration$EnhanceVersion (V18..V22 — installs targeted vendor-tag guard ONLY when enabled)
 * - Pro Video LOG Mode V2 (pruned non-existent isSupportVideoLogMode)
 * - ProRAW / SuperRAW & Pro Mode v3 + AF UI + Manual Focus
 * - 120fps Video
 * - Audio Focus & Advanced Video Audio Params (fixed to real isSupportAudioFocus + isSupportAdvancedVideoAudioParam)
 * - Verified Hidden HAL Modes synced cleanly between isSupportModule() and getNewMoreModuleOrder()
 *   (pruned broken movie_effect index-35 crash, dead spatial_photo, and dead under_water_photo)
 * - Extra flagship tweaks (4K60 motion track, HighFPS zoom, Starry Sky Portrait, MotionDeblur v6)
 */
object ExperimentalHalHook {

    private const val GROUP = "Experimental HAL"

    fun apply(ctx: HookContext) {
        if (ctx.safeModeActive) {
            ctx.recordStatus(GROUP, "All Tier 2 Hooks", HookEntryState.SKIPPED, "Bypassed by Safe Mode")
            ctx.logWarn("Safe Mode active — skipping all Tier 2 Experimental HAL hooks")
            return
        }

        val cfg = ctx.config

        // 1. Video Enhance Version (HDR10+ / Dolby Vision / Night Vision 2.0 4K)
        //    Only install vendor-tag crash guards when EnhanceVersion != DEFAULT (0 overhead otherwise!)
        if (cfg.videoEnhanceVersion != "DEFAULT") {
            installVendorTagGuards(ctx)
            hookVideoEnhanceVersion(ctx, cfg.videoEnhanceVersion)
        }

        // 2. Pro Video LOG Mode V2 (only real PD2453 methods)
        if (cfg.proVideoLogUnlock) {
            ctx.hookFeatureConstant(GROUP, "supportVideoAdvancedLogMode", true, deoptimizeCallers = false)
            ctx.hookFeatureConstant(GROUP, "getAdvanceLogVersion", 2, deoptimizeCallers = false)
        }

        // 3. ProRAW / SuperRAW & Pro Mode v3
        if (cfg.proRawUnlock) {
            ctx.hookFeatureConstant(GROUP, "isSupportProRawPhoto", true, deoptimizeCallers = false)
            ctx.hookFeatureConstant(GROUP, "getAdvancedModuleVersion", 3, deoptimizeCallers = false)
            ctx.hookFeatureConstant(GROUP, "isSupportAFUi", true, deoptimizeCallers = false)
            ctx.hookFeatureConstant(GROUP, "isSupportManualFocus", true, deoptimizeCallers = false)
        }

        // 4. 120fps Video
        if (cfg.video120FpsUnlock) {
            ctx.hookFeatureConstant(GROUP, "isSupportVideo120fps", true, includeManager = false, deoptimizeCallers = false)
        }

        // 5. Audio Focus & Advanced Video Audio Param (fixed to real PD2453 methods!)
        if (cfg.aiAudioZoomUnlock) {
            ctx.hookFeatureConstant(GROUP, "isSupportAudioFocus", true, includeManager = true, deoptimizeCallers = false)
            ctx.hookFeatureConstant(GROUP, "isSupportAdvancedVideoAudioParam", true, includeManager = true, deoptimizeCallers = false)
        }

        // 6. Extra Flagship Tweaks (verified active on PD2453 — dead More-tab hidden modes pruned)
        if (cfg.extraFlagshipTweaks) {
            listOf(
                "isMotionTrackSupport4k60Lite",
                "isSupportHighFpsNewZoom",
                "isSupportMotionDeblurLivePhoto",
                "isSupportFastOpenMotionDeblur",
            ).forEach { name ->
                ctx.hookFeatureConstant(GROUP, name, true, deoptimizeCallers = false)
            }
            ctx.hookFeatureConstant(GROUP, "getMotionDeblurModuleVersion", 6, deoptimizeCallers = false)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun hookVideoEnhanceVersion(ctx: HookContext, versionName: String) {
        val enumClass = ctx.findClassOrNull(
            "com.android.camera.featureconfig.configuration.videoEnhance.VideoEnhanceConfiguration\$EnhanceVersion",
        )
        if (enumClass == null || !enumClass.isEnum) {
            ctx.recordStatus(GROUP, "getSupportedVideoEnhanceVer", HookEntryState.FAILED, "EnhanceVersion enum missing")
            return
        }
        val enumValue = runCatching {
            java.lang.Enum.valueOf(enumClass as Class<out Enum<*>>, versionName)
        }.getOrNull()
        if (enumValue == null) {
            ctx.recordStatus(GROUP, "getSupportedVideoEnhanceVer", HookEntryState.FAILED, "Invalid enum: $versionName")
            return
        }
        ctx.hookFeatureConstant(
            group = GROUP,
            methodName = "getSupportedVideoEnhanceVer",
            constantValue = enumValue,
            includeManager = false,
            deoptimizeCallers = false,
        )
    }

    /**
     * Installed ONLY when VideoEnhanceVer != DEFAULT (opt-in experimental V3+ feature)
     * to prevent missing-vendor-tag crashes ("Tag (...) did not have a type") on PD2453.
     */
    private fun installVendorTagGuards(ctx: HookContext) {
        runCatching {
            val getMethod = CameraCharacteristics::class.java.getDeclaredMethod(
                "get",
                CameraCharacteristics.Key::class.java,
            )
            ctx.hookSafe(
                group = GROUP,
                targetLabel = "CameraCharacteristics.get(guard)",
                executable = getMethod,
                detail = "VideoEnhance vendor-tag guard",
            ) { chain ->
                try {
                    chain.proceed()
                } catch (e: IllegalArgumentException) {
                    val msg = e.message.orEmpty()
                    if (msg.contains("did not have a type") || msg.contains("Could not find tag")) {
                        null
                    } else {
                        throw e
                    }
                }
            }
        }
        runCatching {
            val setMethod = CaptureRequest.Builder::class.java.getDeclaredMethod(
                "set",
                CaptureRequest.Key::class.java,
                Any::class.java,
            )
            ctx.hookSafe(
                group = GROUP,
                targetLabel = "CaptureRequest.Builder.set(guard)",
                executable = setMethod,
                detail = "VideoEnhance vendor-tag guard",
            ) { chain ->
                try {
                    chain.proceed()
                } catch (e: IllegalArgumentException) {
                    val msg = e.message.orEmpty()
                    if (msg.contains("did not have a type") || msg.contains("Could not find tag")) {
                        null
                    } else {
                        throw e
                    }
                }
            }
        }
    }
}
