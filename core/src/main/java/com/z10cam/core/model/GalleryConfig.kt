package com.z10cam.core.model

import kotlinx.serialization.Serializable

/**
 * Modular, self-contained configuration for Vivo Album / Gallery (`com.vivo.gallery`).
 * Designed as an independent config schema so it can later be moved directly into
 * a multi-app All-in-One module without coupling to CameraConfig.
 */
@Serializable
data class GalleryConfig(
    // Master toggle for all com.vivo.gallery hooks
    val galleryEnabled: Boolean = true,

    // Flagship Watermarks (36 X-Series / ZEISS / BlueImage / Disney 2026 / Postcard / Stamp / Live 4K)
    val zeissXSeriesWatermarks: Boolean = true,
    // Optionally sync Camera's Custom Watermark Device Name into Album Exifbean model
    val syncWatermarkDeviceName: Boolean = false,
    // Suppress OriginOS 6 forced "AI Generated / AI Edited" stamp on AI-edited photos (switch 100057 -> false)
    val removeAiEditWatermark: Boolean = true,

    // Flagship Film & Leica Editor Filters (Leica, Fuji CC/NC, Ricoh GR Pos/Neg, Kodak 5207, Night Filters)
    val flagshipFilmFilters: Boolean = true,

    // AI Photo Editor Suite
    val aiEraseAndRepair: Boolean = true,       // AI Circle Erase, Glare/Reflection, Shadow, Moiré, License Privacy, Recovery
    val aiExpandAndMagicMove: Boolean = true,   // AI Expand, Magic Move, AI Style, AI Travel/Studio/Seasons, AI Best Face, Old Photo Color, AI Cutout, Stickers
    val aiUltraClearAndPortrait: Boolean = true, // AI Ultra Clear 3.0, AI Enhance, SuperRes PQE, UHD SuperRes, 200MP HD, Night Portrait, New AI Light, Custom Beauty

    // LivePhoto Pro & Audio AI
    val livePhotoAndAudioAi: Boolean = true,    // LivePhoto Pro Edit, LivePhoto AI Erase, AI Audio Eraser, Stage Audio NR, HEIF Edit

    // Pro HDR / LOG LUT Monitor / 3D Spatial / 4K60 Video & 100% Export Quality
    val proHdrLogAndVideo: Boolean = true,      // LOG LUT Monitor, 3D Spatial Effect, Video HDR/Dolby/HDR2SDR, 4K60/8K Transcode, Video Bokeh, Sharpness
    val losslessExportQuality: Boolean = true,  // Forces 100% JPEG save quality in Album Photo Editor (overrides stock 95%)
) {
    fun activeFeatureCount(): Int {
        if (!galleryEnabled) return 0
        var count = 0
        if (zeissXSeriesWatermarks) count++
        if (syncWatermarkDeviceName) count++
        if (removeAiEditWatermark) count++
        if (flagshipFilmFilters) count++
        if (aiEraseAndRepair) count++
        if (aiExpandAndMagicMove) count++
        if (aiUltraClearAndPortrait) count++
        if (livePhotoAndAudioAi) count++
        if (proHdrLogAndVideo) count++
        if (losslessExportQuality) count++
        return count
    }

    companion object {
        fun presetStock(): GalleryConfig = GalleryConfig(
            galleryEnabled = true,
            zeissXSeriesWatermarks = false,
            syncWatermarkDeviceName = false,
            removeAiEditWatermark = false,
            flagshipFilmFilters = false,
            aiEraseAndRepair = false,
            aiExpandAndMagicMove = false,
            aiUltraClearAndPortrait = false,
            livePhotoAndAudioAi = false,
            proHdrLogAndVideo = false,
            losslessExportQuality = false,
        )

        fun presetFullUnlock(): GalleryConfig = GalleryConfig(
            galleryEnabled = true,
            zeissXSeriesWatermarks = true,
            syncWatermarkDeviceName = false,
            removeAiEditWatermark = true,
            flagshipFilmFilters = true,
            aiEraseAndRepair = true,
            aiExpandAndMagicMove = true,
            aiUltraClearAndPortrait = true,
            livePhotoAndAudioAi = true,
            proHdrLogAndVideo = true,
            losslessExportQuality = true,
        )
    }
}

enum class GalleryPreset {
    STOCK,
    FULL_UNLOCK,
}
