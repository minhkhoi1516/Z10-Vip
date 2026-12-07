package com.z10cam.xposed.gallery.hooks

import com.z10cam.xposed.gallery.GalleryHookContext

/**
 * Unlocks LivePhoto Pro editing, LivePhoto AI Erase, AI Audio Eraser, Stage Noise Reduction,
 * HEIF Photo Editing, LOG Video LUT Monitor Mode, 3D Spatial Parallax Effect, Video HDR /
 * Dolby Vision / HDR2SDR, 4K60/8K Transcode, Video Bokeh Edit, Hardware Sharpness, and Timer Silhouette.
 *
 * Strictly hooks device-capability gates (never per-file `isLivePhoto()` checks) so static
 * JPEGs never enter LivePhoto pipelines.
 */
object GalleryMediaAndHdrHook {

    private const val GROUP_LIVE = "AlbumLiveAudio"
    private const val GROUP_HDR = "AlbumProVideoHdr"

    private const val CLASS_LIVE_CONFIG = "com.vivo.commonlibrary.configs.h"
    private const val CLASS_HIGH_RES = "zg.a"
    private const val CLASS_UHD_SR = "zg.e"
    private const val CLASS_PE_UTILS = "com.vivo.photoeditormodule.tools.PEUtils"
    private const val CLASS_AUDIO_ERASER = "com.vivo.commonlibrary.utils.a"
    private const val CLASS_DATA_UTILS = "com.vivo.data_api.utils.u"
    private const val CLASS_HEIF_HELPER = "h9.a"
    private const val CLASS_COMMON_BBK = "com.vivo.commonlibrary.bbk.c"
    private const val CLASS_IMAGE_HDR = "com.vivo.commonlibrary.imagehdr.c"
    private const val CLASS_BBK_UTILS = "com.android.gallery3d.bbk.d"
    private const val CLASS_CUT_SAME = "com.android.gallery3d.vivo.imagepick.d0"
    private const val CLASS_VIDEO_BOKEH = "com.android.gallery3d.app.videoplay.v"

    fun apply(ctx: GalleryHookContext) {
        val cfg = ctx.config

        if (cfg.livePhotoAndAudioAi) {
            var count = 0
            count += ctx.hookMethodConstant(GROUP_LIVE, CLASS_LIVE_CONFIG, "checkSupportLivePhotoEdit", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_LIVE, CLASS_UHD_SR, "checkSupportLivePhotoEdit", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_LIVE, CLASS_PE_UTILS, "isDeviceSupportLivePhotoErase", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_LIVE, CLASS_AUDIO_ERASER, "supportAudioEraser", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_LIVE, CLASS_DATA_UTILS, "isSupportStageNoiseReduction", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_LIVE, CLASS_HEIF_HELPER, "isSupportHeifFun", true, paramCount = 0)
            ctx.logInfo("LivePhoto Pro & AI Audio Eraser suite: $count hooks active")
        }

        if (cfg.proHdrLogAndVideo) {
            var count = 0
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_COMMON_BBK, "isSupportLOGMonitorMode", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_COMMON_BBK, "isSupportSpatialEffect", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_COMMON_BBK, "isSupportSpaceImage", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_IMAGE_HDR, "f", true, paramCount = 1, requiredReturnType = Boolean::class.javaPrimitiveType)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_IMAGE_HDR, "isSupportVideoHdr", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_BBK_UTILS, "isSupportHDR2SDR", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_BBK_UTILS, "isSupportDolby", true, paramCount = 1)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_BBK_UTILS, "isSupportUseSharpness", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_BBK_UTILS, "isSupportTimerSilhouette", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_CUT_SAME, "isSupport4k30fpsTranscode", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_CUT_SAME, "isSupport4k60fpsTranscode", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_CUT_SAME, "isSupport8kTranscode", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_CUT_SAME, "isSupport4KVideoInCamera", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_VIDEO_BOKEH, "isSupportBokehEdit", true, paramCount = 0)
            ctx.logInfo("Pro LOG Monitor, 3D Spatial, HDR & 4K60 Video suite: $count hooks active")
        }

        if (cfg.losslessExportQuality) {
            var count = 0
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_HIGH_RES, "getCompressQuality", 100, paramCount = 2, requiredReturnType = Int::class.javaPrimitiveType)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_HIGH_RES, "isXSeriesFromX100U", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_HDR, CLASS_HIGH_RES, "isSupport200MPFromCamera", true, paramCount = 0)
            ctx.logInfo("Album 100% lossless JPEG export & 200MP pipeline: $count hooks active")
        }
    }
}
