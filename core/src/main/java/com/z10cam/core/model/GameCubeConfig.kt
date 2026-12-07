package com.z10cam.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class FramePreset(
    val id: String,
    val gameFps: Int,
    val depressFps: Int,
    val targetFps: Int,
) {
    BOOST_48_144("48_144", 60, 48, 144),
    BOOST_72_144("72_144", 90, 72, 144),
    BOOST_60_120("60_120", 60, 60, 120),
    BOOST_45_90("45_90", 60, 45, 90),
    BOOST_36_144("36_144", 60, 36, 144),
    BOOST_30_60("30_60", 30, 30, 60),
    CUSTOM("custom", 60, 48, 144),
    ;

    companion object {
        fun fromId(id: String?): FramePreset = entries.firstOrNull { it.id == id } ?: BOOST_48_144
    }
}

@Serializable
enum class SrMode(val id: String, val stateValue: Int) {
    OFF("off", 0),
    HIGH("high", 1),
    ULTRA_15K("ultra_15k", 2),
    ;

    companion object {
        fun fromId(id: String?): SrMode = entries.firstOrNull { it.id == id } ?: OFF
    }
}

@Serializable
enum class GameSidebarMode(val id: String) {
    DEFAULT("default"),
    MEDIA("media"),
    GLASS("glass"),
    ;

    companion object {
        fun fromId(id: String?): GameSidebarMode = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

@Serializable
data class GameSidebarAppearanceConfig(
    val mode: GameSidebarMode = GameSidebarMode.DEFAULT,
    val dockMediaFile: String = "",
    val dockCropRect: String = "",
    val panelMediaFile: String = "",
    val panelCropRect: String = "",
    val mediaBlurRadius: Int = 0, // 0..60
    val mediaDimAlpha: Int = 25, // 0..80 (%)
    val mediaSaturation: Int = 100, // 0..200 (%)
    val mediaBrightness: Int = 0, // -35..35 (%)
    val mediaContrast: Int = 100, // 60..160 (%)
    val videoMuted: Boolean = true,
    val videoLoop: Boolean = true,
    val glassOnDock: Boolean = true,
    val glassOnPanel: Boolean = true,
    val glassBlurRadius: Int = 48, // 0..120 px
    val glassTintAlpha: Int = 35, // 10..85 (%)
    // GameCube 0.1.42 + Z10 Vip Gradient & Animated Border Effects
    val glassFillMode: Int = 0, // 0=Solid, 1=LinearGradient, 2=MeshGradient
    val gradientAngleDeg: Float = 45f,
    val glassColorStartArgb: Long = 0xFF1A2338L,
    val glassColorEndArgb: Long = 0xFF2B1B3DL,
    val borderStyle: Int = 0, // 0=None, 1=Solid, 2=RGB Loop, 3=Cyber Plasma, 4=Sakura Breeze, 5=Breathing Gold
    val borderWidthPx: Int = 4, // 2..12 px
    val borderSpeed: Float = 1.0f, // 0.3..2.5
    val borderSolidColorArgb: Long = 0xFF38BDF8L,
) {
    val isActive: Boolean
        get() = when (mode) {
            GameSidebarMode.DEFAULT -> false
            GameSidebarMode.MEDIA -> dockMediaFile.isNotBlank() || panelMediaFile.isNotBlank()
            GameSidebarMode.GLASS -> glassOnDock || glassOnPanel
        }

    companion object {
        fun parseCropRect(raw: String?): FloatArray? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split(',').mapNotNull { it.trim().toFloatOrNull() }
            if (parts.size != 4) return null
            val x = parts[0].coerceIn(0f, 0.99f)
            val y = parts[1].coerceIn(0f, 0.99f)
            val w = parts[2].coerceIn(0.01f, 1f - x)
            val h = parts[3].coerceIn(0.01f, 1f - y)
            return floatArrayOf(x, y, w, h)
        }

        fun formatCropRect(rect: FloatArray?): String {
            if (rect == null || rect.size != 4) return ""
            return rect.joinToString(",") { "%.4f".format(java.util.Locale.US, it) }
        }
    }
}

/**
 * 12-Tier Thermal Control Panel (from GameCube Unlock 0.1.42, verified for PD2453).
 * Hardware safety layers (`/vendor/bin/thermal-engine-v2` 115°C CPU/GPU, 90°C battery,
 * Thermal HAL SHUTDOWN, USB_OVERHEAT_ALARM, sysfs thermal nodes) are NEVER disabled.
 */
@Serializable
data class ThermalControlConfig(
    // 0=Off, 1=Basic, 2=Anti-Block & Popup (Recommended), 3=Maximum, 4=Custom
    val preset: Int = 0,
    // Group 1: System Framework (android)
    val sysRrmThermal: Boolean = false,
    val sysBrightnessHdr: Boolean = false,
    val sysSdr2Hdr: Boolean = false,
    val sysBgJob: Boolean = false,
    // Group 2: GameCube & GameWatch (user-space)
    val gcGwGlobalBypass: Boolean = true,
    // Group 3: PEM UEPP (com.vivo.pem / com.pemPieProcess)
    val pemHtpPopupBlock: Boolean = false,
    val pemHbmOutdoor: Boolean = false,
    val pemCccSafeBlock: Boolean = false,
    val pemCameraNet: Boolean = false,
    val pemCpuUclamp: Boolean = false,
    // Group 4: ThermalTypeConfig (0=ROM Default, 1=Anti-Safe !=10, 2=Perf>=3, 3=Monster>=4, 4=Force5, 5=Force25)
    val thermalTypeLevel: Int = 0,
) {
    fun activeTierCount(): Int = listOf(
        sysRrmThermal,
        sysBrightnessHdr,
        sysSdr2Hdr,
        sysBgJob,
        gcGwGlobalBypass,
        pemHtpPopupBlock,
        pemHbmOutdoor,
        pemCccSafeBlock,
        pemCameraNet,
        pemCpuUclamp,
        thermalTypeLevel > 0,
    ).count { it }

    companion object {
        fun fromPreset(preset: Int): ThermalControlConfig = when (preset) {
            0 -> ThermalControlConfig(preset = 0, gcGwGlobalBypass = false)
            1 -> ThermalControlConfig(
                preset = 1,
                sysRrmThermal = true,
                sysBrightnessHdr = true,
                sysSdr2Hdr = true,
                sysBgJob = true,
                gcGwGlobalBypass = true,
            )
            2 -> ThermalControlConfig(
                preset = 2,
                sysRrmThermal = true,
                sysBrightnessHdr = true,
                sysSdr2Hdr = true,
                sysBgJob = true,
                gcGwGlobalBypass = true,
                pemHtpPopupBlock = true,
                pemHbmOutdoor = true,
                pemCccSafeBlock = true,
            )
            3 -> ThermalControlConfig(
                preset = 3,
                sysRrmThermal = true,
                sysBrightnessHdr = true,
                sysSdr2Hdr = true,
                sysBgJob = true,
                gcGwGlobalBypass = true,
                pemHtpPopupBlock = true,
                pemHbmOutdoor = true,
                pemCccSafeBlock = true,
                pemCameraNet = true,
                pemCpuUclamp = true,
                thermalTypeLevel = 1, // Anti-Safe only; never auto-forces Monster+/Benchmark!
            )
            else -> ThermalControlConfig(preset = 4)
        }
    }
}

@Serializable
data class GameAppRule(
    val packageName: String,
    val sidebarEnabled: Boolean = true,
    val frameInterEnabled: Boolean = false,
    val framePreset: FramePreset = FramePreset.BOOST_48_144,
    val customGameFps: Int = 60,
    val customDepressFps: Int = 48,
    val customTargetFps: Int = 144,
    val srMode: SrMode = SrMode.OFF,
    val srConcurrentMemc: Boolean = false,
    val monsterPlusNoCooler: Boolean = false,
    val bypassThermal: Boolean = true,
    val unlockVisualEnhance: Boolean = false,
    val unlockTouchAndGyro: Boolean = false,
    val unlockSuperTouch: Boolean = false,
    val unlockAudioEq: Boolean = false,
    // New PD2453 GameCube 0.1.42 per-app unlocks
    val unlockGpuDriverControl: Boolean = false,
    val unlockEsportsMode: Boolean = false,
    val unlockSuperGyroscope: Boolean = false,
    val perAppRefreshHz: Int = 0, // 0=Follow Global, 60/90/120/144
) {
    val effectiveGameFps: Int
        get() = if (framePreset == FramePreset.CUSTOM) customGameFps.coerceIn(24, 144) else framePreset.gameFps

    val effectiveDepressFps: Int
        get() = if (framePreset == FramePreset.CUSTOM) customDepressFps.coerceIn(24, 144) else framePreset.depressFps

    val effectiveTargetFps: Int
        get() = if (framePreset == FramePreset.CUSTOM) customTargetFps.coerceIn(30, 144) else framePreset.targetFps

    val isAnyFeatureActive: Boolean
        get() = sidebarEnabled ||
            frameInterEnabled ||
            srMode != SrMode.OFF ||
            monsterPlusNoCooler ||
            unlockVisualEnhance ||
            unlockTouchAndGyro ||
            unlockSuperTouch ||
            unlockAudioEq ||
            unlockGpuDriverControl ||
            unlockEsportsMode ||
            unlockSuperGyroscope ||
            perAppRefreshHz > 0
}

@Serializable
data class GameCubeConfig(
    val masterEnabled: Boolean = true,
    val strictSha256Guard: Boolean = false,
    val hideGameCenter: Boolean = false,
    // PD2453 Verified Global Whitelist-Bypass Unlocks (works across all games)
    val globalTouchMax: Boolean = false, // 1,7,7,7 via vts_game_para_adjust (auto-restores 0,3,3,3 on OFF)
    val unlockVoiceChanger: Boolean = false, // All GameCube Voice Changer voices + change_voice whitelist bypass
    val unlockNightVision: Boolean = false, // Night Vision, Tyndall & Game Filter v2 across all games
    val unlockAudioEqGlobal: Boolean = false, // Game Custom Sound EQ & Super Audio across all games
    val unlockEsportsGlobal: Boolean = false, // Esports / KPL Competition Mode across all games (electronic.a.e)
    val unlockGpuControlGlobal: Boolean = false, // Adreno GPU Driver Panel & AutoVRS across all games
    // Refresh Rate & FLA
    val refreshMode: Int = 0, // 0=SystemAuto, 1=RmsRootLock
    val globalRefreshHz: Int = 144, // 60, 90, 120, 144
    val refreshPriorityTier: Int = 8, // 1..9 (Tier 8 = 104999 DC-Safe recommended, Tier 9 = 105100 Max)
    // OriginOS 6 Option 3 (High 120-144Hz) Guard:
    // 0 = Stock, 1 = Restore Option 3 (120-144Hz) when exiting games, 2 = Force Option 3 (120-144Hz) both in-game & globally
    val refreshRatePolicyMode: Int = 0,
    val disableFlaRoot: Boolean = false, // /sys/rsc/fas/fla_enable = 0 via Root
    // 12-Tier Thermal Control
    val thermal: ThermalControlConfig = ThermalControlConfig(),
    // Sidebar Appearance
    val appearance: GameSidebarAppearanceConfig = GameSidebarAppearanceConfig(),
    // Per-app GameCube rules
    val rules: Map<String, GameAppRule> = emptyMap(),
) {
    fun activeRuleCount(): Int = rules.values.count { it.isAnyFeatureActive }

    fun activeGlobalFeatureCount(): Int = listOf(
        hideGameCenter,
        globalTouchMax,
        unlockVoiceChanger,
        unlockNightVision,
        unlockAudioEqGlobal,
        unlockEsportsGlobal,
        unlockGpuControlGlobal,
        refreshMode > 0,
        refreshRatePolicyMode > 0,
        disableFlaRoot,
        thermal.activeTierCount() > 0,
        appearance.isActive,
    ).count { it }
}
