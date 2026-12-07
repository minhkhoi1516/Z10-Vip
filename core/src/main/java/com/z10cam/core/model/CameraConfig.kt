package com.z10cam.core.model

import kotlinx.serialization.Serializable

@Serializable
data class FeatureOverrideValue(
    val target: String, // "FeatureConfig" | "FeatureConfigMeat" | "FeatureManager"
    val methodName: String,
    val returnType: String, // "boolean" | "int" | "float" | "string" | "enum"
    val value: String,
)

@Serializable
data class CameraConfig(
    // Master & Auto Crash-Loop Safe Mode
    val masterEnabled: Boolean = true,
    val autoSafeModeEnabled: Boolean = true,
    val safeModeResetNonce: Int = 0,

    // Tier 1: Verified Image & Video Quality Optimizations
    val unlockH265Bitrate: Boolean = true,
    val h265BitrateRatio: Float = 0.85f,
    val customVideoBitrateMbps: Int = 0, // 0 = Auto (uses ratio); 40..150 Mbps = manual override
    val fullRangeColor: Boolean = true,
    val jpegQualityOverride: Boolean = true,
    val jpegQuality: Int = 99,
    val ultraHdrUnlock: Boolean = true, // isSupportXdr2UltraHdr (XDR -> Ultra HDR Gainmap)
    val thermalRelaxEnabled: Boolean = false,
    val thermalOffsetC: Int = 6,

    // Tier 1: Verified PD2453 Hidden Flagship Unlocks
    val zeissUnlock: Boolean = false,
    val horizonEisUnlock: Boolean = false,
    val horizonStableVersion: Int = 4, // 4 (safe) or 7 (flagship)
    val highResAndMotionSnapUnlock: Boolean = true, // 50MP quick toggle + Motion Snapshot
    val proNightHdrUnlock: Boolean = true, // SuperNight OIS + Preview Night NR + RawExtremeNight + RawHDR >1.5x + LensFlareFix
    val proFlashTorchUnlock: Boolean = true, // 4-level Flash/Torch brightness + New Torch UI + Night Torch
    val proPortraitStudioUnlock: Boolean = false, // Portrait 3D Light + Soft Light Studio + Blur Level + Sunset + High-Res Portrait
    val viewfinderUxProUnlock: Boolean = true, // Sharp preview + Front zoom dots + Teleprompter + Art Moon + Front Video HDR + Sunset/EXIF Watermarks

    // Zoom Shortcuts & Focal Length Presets (0.6 · 1x · 2 · 4 · 10)
    val zoomShortcuts4x10x: Boolean = true,
    val zoomPresetProfile: Int = 1, // 0=Stock, 1=0.6·1·2·4·10, 2=0.6·1·1.5·2·4·10, 3=0.6·1·2·3·5·10
    val zoomFocalLengthSwitch: Boolean = false,

    // 3D Color LUT Studio (1024x32 hardware GL LUT + Custom .cube importer)
    val leicaColorProfile: Int = 0, // 0=Off, 1=Leica Authentic, 2=Leica Vibrant, 3=Leica Mono HC, 4=Ricoh GR Positive, 5=Kodak Portra 400, 6=Custom .cube
    val leicaTargetSlot: Int = 0, // 0=Positive/ClassicFilm, 1=Fuji NC, 2=Clear Blue, 3=Classic Movie, 4=B&W
    val customLutName: String = "",

    // Custom Watermark Studio & Flagship Templates
    val watermarkFlagshipTemplates: Boolean = true, // Humanities, X-series Border/Master, Polaroid Paper, 3-Color, Video Sign
    val customWatermarkEnabled: Boolean = false,
    val customWatermarkDevice: String = "",
    val customWatermarkSlogan: String = "",

    // Shutter Sound Mod & Pro Video Audio Bitrate
    val shutterSoundMode: Int = 0, // 0=Stock, 1=Force Silent, 2=Leica M11, 3=Hasselblad Leaf, 4=Canon 1DX, 5=Nikon F3
    val videoAudioBitrateKbps: Int = 0, // 0=Stock (128k), 192, 256, 320 kbps @ 48 kHz

    // Low-Battery Flash/Torch & Multi-Frame HDR Unlock
    val lowBatteryUnlock: Boolean = true,

    // OriginOS Native Camera UI Blur (VBlurUtil frosted glass pill — Photo/Video + Portrait)
    val cameraUiBlurEnabled: Boolean = false,

    // Shutter Button & UX Enhancements (incl. iQOO Z11 Turbo Sound Wave Shutter)
    val shutterWaveVisualOnly: Boolean = false,
    val shutterWaveColorArgb: Int = 0xFFFFFFFF.toInt(),
    val shutterWaveBarCount: Int = 0, // 0 = native default, 3..9 = custom
    val floatShutterUnlock: Boolean = false,
    val maxBurstUnlock: Boolean = false, // Fixed to real getMaxburstCaptureCount -> 100

    // Tier 2: Experimental HAL Unlocks (auto-bypassed in Safe Mode)
    val videoEnhanceVersion: String = "DEFAULT", // DEFAULT, V18, V19, V20, V21, V22
    val proVideoLogUnlock: Boolean = false,
    val proRawUnlock: Boolean = false,
    val video120FpsUnlock: Boolean = false,
    val aiAudioZoomUnlock: Boolean = false, // Verified: isSupportAudioFocus + isSupportAdvancedVideoAudioParam
    val extraFlagshipTweaks: Boolean = false,

    // Tier 3: Raw Feature Explorer Overrides
    val rawOverrides: Map<String, FeatureOverrideValue> = emptyMap(),
) {
    fun activeSafeFeatureCount(): Int {
        var count = 0
        if (unlockH265Bitrate) count++
        if (customVideoBitrateMbps > 0) count++
        if (fullRangeColor) count++
        if (jpegQualityOverride) count++
        if (ultraHdrUnlock) count++
        if (zeissUnlock) count++
        if (horizonEisUnlock) count++
        if (highResAndMotionSnapUnlock) count++
        if (proNightHdrUnlock) count++
        if (proFlashTorchUnlock) count++
        if (proPortraitStudioUnlock) count++
        if (viewfinderUxProUnlock) count++
        if (thermalRelaxEnabled) count++
        if (zoomShortcuts4x10x || zoomPresetProfile > 0) count++
        if (zoomFocalLengthSwitch) count++
        if (leicaColorProfile > 0) count++
        if (watermarkFlagshipTemplates) count++
        if (customWatermarkEnabled && (customWatermarkDevice.isNotBlank() || customWatermarkSlogan.isNotBlank())) count++
        if (shutterSoundMode > 0) count++
        if (videoAudioBitrateKbps > 0) count++
        if (lowBatteryUnlock) count++
        if (cameraUiBlurEnabled) count++
        if (shutterWaveVisualOnly) count++
        if (floatShutterUnlock) count++
        if (maxBurstUnlock) count++
        return count
    }

    fun activeExperimentalFeatureCount(): Int {
        var count = 0
        if (videoEnhanceVersion != "DEFAULT") count++
        if (proVideoLogUnlock) count++
        if (proRawUnlock) count++
        if (video120FpsUnlock) count++
        if (aiAudioZoomUnlock) count++
        if (extraFlagshipTweaks) count++
        return count + rawOverrides.size
    }

    /**
     * Compact hash signature of config flags that affect DexKit lookup / ART deopt targets.
     * Used by DexCacheStore so unchanged configs skip libdexkit.so completely.
     */
    fun dexCacheSignature(): String = buildString {
        append("v5|")
        append(masterEnabled)
        append('|').append(unlockH265Bitrate)
        append('|').append(fullRangeColor)
        append('|').append(ultraHdrUnlock)
        append('|').append(zeissUnlock)
        append('|').append(horizonEisUnlock)
        append('|').append(highResAndMotionSnapUnlock)
        append('|').append(proNightHdrUnlock)
        append('|').append(proFlashTorchUnlock)
        append('|').append(proPortraitStudioUnlock)
        append('|').append(viewfinderUxProUnlock)
        append('|').append(thermalRelaxEnabled)
        append('|').append(zoomShortcuts4x10x)
        append('|').append(zoomPresetProfile)
        append('|').append(zoomFocalLengthSwitch)
        append('|').append(leicaColorProfile > 0)
        append('|').append(cameraUiBlurEnabled)
        append('|').append(shutterWaveVisualOnly)
        append('|').append(videoEnhanceVersion)
        append('|').append(proVideoLogUnlock)
        append('|').append(proRawUnlock)
        append('|').append(rawOverrides.keys.sorted().joinToString(","))
    }

    companion object {
        val ENHANCE_VERSIONS = listOf("DEFAULT", "V18", "V19", "V20", "V21", "V22")

        val SHUTTER_WAVE_COLORS: List<Pair<String, Int>> = listOf(
            "iQOO Orange" to 0xFFFF6B00.toInt(),
            "Pure White" to 0xFFFFFFFF.toInt(),
            "Zeiss Blue" to 0xFF2979FF.toInt(),
            "Golden Glow" to 0xFFFFC107.toInt(),
            "Neon Cyan" to 0xFF00E5FF.toInt(),
            "Emerald" to 0xFF00E676.toInt(),
            "Cyber Purple" to 0xFFB388FF.toInt(),
            "Crimson Red" to 0xFFFF1744.toInt(),
        )

        val WATERMARK_BRAND_PRESETS: List<Triple<String, String, String>> = listOf(
            Triple("LEICA Q3", "LEICA Q3", "SUMMICRON 1:1.79/25 ASPH"),
            Triple("X200 Ultra", "vivo X200 Ultra", "ZEISS VARIO-TESSAR"),
            Triple("Z10 · ZEISS", "iQOO Z10 Turbo Pro", "ZEISS Co-engineered"),
            Triple("Hasselblad", "HASSELBLAD X2D", "NATURAL COLOR SOLUTION"),
        )

        val VIDEO_AUDIO_BITRATES = listOf(0, 192, 256, 320)

        fun presetStock(): CameraConfig = CameraConfig(
            masterEnabled = true,
            autoSafeModeEnabled = true,
            unlockH265Bitrate = false,
            h265BitrateRatio = 0.5f,
            customVideoBitrateMbps = 0,
            fullRangeColor = false,
            jpegQualityOverride = false,
            jpegQuality = 95,
            ultraHdrUnlock = false,
            zeissUnlock = false,
            horizonEisUnlock = false,
            highResAndMotionSnapUnlock = false,
            proNightHdrUnlock = false,
            proFlashTorchUnlock = false,
            proPortraitStudioUnlock = false,
            viewfinderUxProUnlock = false,
            thermalRelaxEnabled = false,
            zoomShortcuts4x10x = false,
            zoomPresetProfile = 0,
            zoomFocalLengthSwitch = false,
            leicaColorProfile = 0,
            watermarkFlagshipTemplates = false,
            customWatermarkEnabled = false,
            shutterSoundMode = 0,
            videoAudioBitrateKbps = 0,
            lowBatteryUnlock = false,
            cameraUiBlurEnabled = false,
            shutterWaveVisualOnly = false,
            floatShutterUnlock = false,
            maxBurstUnlock = false,
            videoEnhanceVersion = "DEFAULT",
            proVideoLogUnlock = false,
            proRawUnlock = false,
            video120FpsUnlock = false,
            aiAudioZoomUnlock = false,
            extraFlagshipTweaks = false,
            rawOverrides = emptyMap(),
        )

        fun presetSafeBoost(): CameraConfig = CameraConfig(
            masterEnabled = true,
            autoSafeModeEnabled = true,
            unlockH265Bitrate = true,
            h265BitrateRatio = 0.85f,
            customVideoBitrateMbps = 0,
            fullRangeColor = true,
            jpegQualityOverride = true,
            jpegQuality = 99,
            ultraHdrUnlock = true,
            zeissUnlock = true,
            horizonEisUnlock = true,
            horizonStableVersion = 4,
            highResAndMotionSnapUnlock = true,
            proNightHdrUnlock = true,
            proFlashTorchUnlock = true,
            proPortraitStudioUnlock = true,
            viewfinderUxProUnlock = true,
            thermalRelaxEnabled = true,
            thermalOffsetC = 6,
            zoomShortcuts4x10x = true,
            zoomPresetProfile = 1,
            zoomFocalLengthSwitch = true,
            leicaColorProfile = 1,
            leicaTargetSlot = 0,
            watermarkFlagshipTemplates = true,
            customWatermarkEnabled = false,
            shutterSoundMode = 0,
            videoAudioBitrateKbps = 256,
            lowBatteryUnlock = true,
            cameraUiBlurEnabled = true,
            shutterWaveVisualOnly = true,
            shutterWaveColorArgb = 0xFFFFFFFF.toInt(),
            floatShutterUnlock = true,
            maxBurstUnlock = true,
        )

        fun presetProCreator(): CameraConfig = presetSafeBoost().copy(
            h265BitrateRatio = 1.0f,
            jpegQuality = 100,
            videoAudioBitrateKbps = 320,
            videoEnhanceVersion = "DEFAULT", // Keep NONE by default to avoid V3+ vendor tag queries on PD2453
            proVideoLogUnlock = true,
            proRawUnlock = true,
            video120FpsUnlock = true,
            aiAudioZoomUnlock = true,
            extraFlagshipTweaks = true,
        )
    }
}

enum class CameraPreset {
    STOCK,
    SAFE_BOOST,
    PRO_CREATOR,
}
