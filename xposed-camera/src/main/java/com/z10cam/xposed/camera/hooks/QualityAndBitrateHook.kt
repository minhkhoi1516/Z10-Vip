package com.z10cam.xposed.camera.hooks

import android.hardware.camera2.CaptureRequest
import android.media.MediaFormat
import android.media.MediaRecorder
import com.z10cam.xposed.camera.HookContext
import java.lang.reflect.Modifier

/**
 * Tier 1 Safe Hooks: Video bitrate unlock (H.265 ratio + manual Mbps override),
 * Full Range 0-255 color, zero-lag CaptureRequest.JPEG_QUALITY override (via Builder.build()),
 * Google Ultra HDR (XDR -> Ultra HDR Gainmap), LivePhoto HQ/P3, and Fast Burst 100 shots.
 */
object QualityAndBitrateHook {

    private const val GROUP = "Quality & Bitrate"

    fun apply(ctx: HookContext) {
        val cfg = ctx.config

        // 1. Unlock H.265 bitrate cap (stock PD2453 = 0.5f)
        if (cfg.unlockH265Bitrate) {
            val ratio = cfg.h265BitrateRatio.coerceIn(0.5f, 1.5f)
            ctx.hookFeatureConstant(
                group = GROUP,
                methodName = "getH265BitrateRatio",
                constantValue = ratio,
                includeManager = false,
                deoptimizeCallers = true,
            )
        }

        // 2. Manual video bitrate override (40..150 Mbps)
        if (cfg.customVideoBitrateMbps > 0) {
            val targetBps = cfg.customVideoBitrateMbps.coerceIn(20, 200) * 1_000_000
            hookManualVideoBitrate(ctx, targetBps)
        }

        // 3. Full Range video color (0-255 instead of limited 16-235)
        if (cfg.fullRangeColor) {
            ctx.hookFeatureConstant(
                group = GROUP,
                methodName = "colorRangeInFullRange",
                constantValue = true,
                includeManager = false,
                deoptimizeCallers = true,
            )
        }

        // 4. Low-overhead CaptureRequest.JPEG_QUALITY override:
        //    Hooks Builder.build() (~50x fewer calls than Builder.set()) and updates JPEG_QUALITY
        //    only when a capture template actually set it (0 writes on preview frames).
        if (cfg.jpegQualityOverride) {
            val qualityByte = cfg.jpegQuality.coerceIn(85, 100).toByte()
            runCatching {
                val builderBuild = CaptureRequest.Builder::class.java.getDeclaredMethod("build")
                ctx.hookSafe(
                    group = GROUP,
                    targetLabel = "CaptureRequest.Builder.build(JPEG)",
                    executable = builderBuild,
                    detail = "quality=${qualityByte.toInt() and 0xFF}",
                ) { chain ->
                    val builder = chain.thisObject as? CaptureRequest.Builder
                    if (builder != null) {
                        val existing = builder.get(CaptureRequest.JPEG_QUALITY)
                        if (existing != null && existing != qualityByte) {
                            builder.set(CaptureRequest.JPEG_QUALITY, qualityByte)
                        }
                    }
                    chain.proceed()
                }
            }.onFailure { ctx.logWarn("CaptureRequest.Builder.build hook failed: ${it.message}") }
        }

        // 5. Google Ultra HDR (XDR -> Ultra HDR Gainmap JPEG)
        if (cfg.ultraHdrUnlock) {
            ctx.hookFeatureConstant(
                group = GROUP,
                methodName = "isSupportXdr2UltraHdr",
                constantValue = true,
                includeManager = false,
                deoptimizeCallers = false,
            )
        }

        // 6. Fast Burst 100 shots (verified PD2453 method: getMaxburstCaptureCount, stock=20)
        //    NOTE: LivePhoto HQ flags were PRUNED after live PD2453 bisect proved they hang
        //    Qualcomm CHI HAL (com.qti.chi.override.so RecoveryThread) when switching Photo -> Video!
        if (cfg.maxBurstUnlock) {
            ctx.hookFeatureConstant(
                group = GROUP,
                methodName = "getMaxburstCaptureCount",
                constantValue = 100,
                includeManager = false,
                deoptimizeCallers = false,
            )
        }
    }

    private fun hookManualVideoBitrate(ctx: HookContext, targetBps: Int) {
        // 2a. Vivo Pro Video BitRateAddition.getBitRate()
        ctx.findClassOrNull("com.android.camera.videoadvanced.addition.BitRateAddition")?.let { clazz ->
            runCatching {
                val method = clazz.getDeclaredMethod("getBitRate")
                if (!Modifier.isAbstract(method.modifiers)) {
                    ctx.hookSafe(
                        group = GROUP,
                        targetLabel = "BitRateAddition.getBitRate",
                        executable = method,
                        detail = "${targetBps / 1_000_000} Mbps",
                    ) { targetBps }
                }
            }
        }

        // 2b. MediaRecorder.setVideoEncodingBitRate(int)
        runCatching {
            val setBitrate = MediaRecorder::class.java.getDeclaredMethod(
                "setVideoEncodingBitRate",
                Int::class.javaPrimitiveType,
            )
            ctx.hookSafe(
                group = GROUP,
                targetLabel = "MediaRecorder.setVideoEncodingBitRate",
                executable = setBitrate,
                detail = "${targetBps / 1_000_000} Mbps",
            ) { chain ->
                val orig = (chain.getArg(0) as? Int) ?: 0
                if (orig >= 4_000_000) {
                    chain.proceed(arrayOf(targetBps))
                } else {
                    chain.proceed()
                }
            }
        }

        // 2c. MediaFormat.setInteger("bitrate", int) — guard >= 4 Mbps so audio encoders are untouched
        runCatching {
            val setInteger = MediaFormat::class.java.getDeclaredMethod(
                "setInteger",
                String::class.java,
                Int::class.javaPrimitiveType,
            )
            ctx.hookSafe(
                group = GROUP,
                targetLabel = "MediaFormat.setInteger(bitrate)",
                executable = setInteger,
                detail = "${targetBps / 1_000_000} Mbps",
            ) { chain ->
                val key = chain.getArg(0) as? String
                val value = (chain.getArg(1) as? Int) ?: 0
                if (key == MediaFormat.KEY_BIT_RATE && value >= 4_000_000) {
                    chain.proceed(arrayOf<Any>(key, targetBps))
                } else {
                    chain.proceed()
                }
            }
        }
    }
}
