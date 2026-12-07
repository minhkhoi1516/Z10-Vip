package com.z10cam.xposed.gallery.hooks

import com.z10cam.xposed.gallery.GalleryHookContext

/**
 * Unlocks Vivo X-Series flagship watermarks (36 bundled frames: ZEISS, BlueImage, Tone,
 * Live 4K, Postcard, Stamp, and Disney 2026 Cooperation — a strict superset of iQOO's 27 frames),
 * optional custom device model sync from Z10 Cam's Watermark Studio, and ALL bundled flagship
 * film/Leica/Fuji/Ricoh GR/Kodak 5207 editor LUT filters.
 */
object GalleryWatermarkAndFilterHook {

    private const val GROUP_WM = "AlbumWatermark"
    private const val GROUP_FILTER = "AlbumFilters"

    private const val CLASS_PE_UTILS = "com.vivo.photoeditormodule.tools.PEUtils"
    private const val CLASS_WM_7 = "com.vivo.photoeditormodule.watermark.util.WatermarkTemplatesUtils7_0"
    private const val CLASS_WM_LEGACY = "com.vivo.photoeditormodule.watermark.util.WatermarkTemplatesUtils"
    private const val CLASS_EXIF_BEAN = "com.vivo.photoeditormodule.frame.Exifbean"
    private const val CLASS_AI_EDITOR_UTIL = "com.vivo.commonlibrary.utils.c"
    private const val CLASS_FILTER_CONFIG = "com.vivo.photoeditormodule.filters.FilterConfig"
    private const val CLASS_BBK_UTILS = "com.android.gallery3d.bbk.d"

    private const val X_WATERMARK_JSON_ASSET = "watermark/x_watermark_build_in_config_7_0.json"

    fun apply(ctx: GalleryHookContext) {
        val cfg = ctx.config

        if (cfg.zeissXSeriesWatermarks) {
            var count = 0
            // 1. Switch built-in Watermark 7.0 catalog from iQOO (27) to X-Series (36, strict superset)
            count += ctx.hookMethodConstant(
                group = GROUP_WM,
                fqcn = CLASS_WM_7,
                methodName = "h",
                constantValue = X_WATERMARK_JSON_ASSET,
                paramCount = 0,
                requiredReturnType = String::class.java,
            )
            // 2. Bypass per-template PD2547/PD2548 project whitelist, expiry time, and 4K Live gate
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_WM_7, "n", true, paramCount = 1, requiredReturnType = Boolean::class.javaPrimitiveType)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_WM_7, "q", true, paramCount = 1, requiredReturnType = Boolean::class.javaPrimitiveType)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_WM_7, "j", true, paramCount = 1, requiredReturnType = Boolean::class.javaPrimitiveType)

            // 3. Legacy Watermark 5.0/6.0 template gates
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_WM_LEGACY, "n", true, paramCount = 1, requiredReturnType = Boolean::class.javaPrimitiveType)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_WM_LEGACY, "i", true, paramCount = 2, requiredReturnType = Boolean::class.javaPrimitiveType)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_WM_LEGACY, "s", true, paramCount = 2, requiredReturnType = Boolean::class.javaPrimitiveType)

            // 4. PEUtils ZEISS & New Frame capability checks
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_PE_UTILS, "isCurrentProjectSupportZeiss", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_PE_UTILS, "isPicSupportZeiss", true, paramCount = 1)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_PE_UTILS, "isDevProjectSupportZeissWatermark", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_PE_UTILS, "isDevProjectSupportXFrame", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_PE_UTILS, "getZeissSupportType", 1, paramCount = 0, requiredReturnType = Int::class.javaPrimitiveType)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_PE_UTILS, "supportWatermark5_0", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_PE_UTILS, "supportNewFrame", true, paramCount = 0)

            // 5. Exifbean ZEISS flag so any photo can apply ZEISS borders in Album Editor
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_EXIF_BEAN, "isSupportZeiss", true, paramCount = 0)
            ctx.logInfo("ZEISS & X-Series watermarks (36 frames): $count hooks active")
        }

        val customDevice = ctx.customWatermarkDevice.trim()
        if (cfg.syncWatermarkDeviceName && customDevice.isNotEmpty()) {
            var count = 0
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_EXIF_BEAN, "getModelForShow", customDevice, paramCount = 0, requiredReturnType = String::class.java)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_EXIF_BEAN, "getModel", customDevice, paramCount = 0, requiredReturnType = String::class.java)
            ctx.logInfo("Album watermark custom model synced ('$customDevice'): $count hooks active")
        }

        if (cfg.removeAiEditWatermark) {
            var count = 0
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_AI_EDITOR_UTIL, "b", false, paramCount = 1, requiredReturnType = Boolean::class.javaPrimitiveType)
            count += ctx.hookMethodConstant(GROUP_WM, CLASS_AI_EDITOR_UTIL, "c", false, paramCount = 1, requiredReturnType = Boolean::class.javaPrimitiveType)
            ctx.logInfo("Remove forced AI-Edit watermark: $count hooks active")
        }

        if (cfg.flagshipFilmFilters) {
            var count = 0
            // Prevent filterExclusiveStylesIfNeeded() from stripping Leica/Fuji/Ricoh GR/Kodak 5207
            count += ctx.hookMethodConstant(GROUP_FILTER, CLASS_FILTER_CONFIG, "isSupportAllBitStyle", true, paramCount = 0)
            count += ctx.hookMethodConstant(
                group = GROUP_FILTER,
                fqcn = CLASS_FILTER_CONFIG,
                methodName = "isExclusiveStyle",
                constantValue = false,
                paramCount = 1,
                requiredReturnType = Boolean::class.javaPrimitiveType,
                requiredFirstParam = Int::class.javaPrimitiveType,
            )
            count += ctx.hookMethodConstant(GROUP_FILTER, CLASS_BBK_UTILS, "isSupportFilterNight", true, paramCount = 0)
            count += ctx.hookMethodConstant(GROUP_FILTER, CLASS_BBK_UTILS, "isSupportFilterPopupWindow", true, paramCount = 0)
            ctx.logInfo("Flagship Film & Leica Editor Filters: $count hooks active")
        }
    }
}
