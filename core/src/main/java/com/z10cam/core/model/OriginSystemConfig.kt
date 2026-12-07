package com.z10cam.core.model

import androidx.annotation.StringRes
import com.z10cam.core.R
import kotlinx.serialization.Serializable

/**
 * Unified configuration for OriginOS 6 SystemUI, Origin Island, Lockscreen Visuals
 * (MilkyWave + Perspective 3D), Launcher/Noti enhancements, PowerMenu++, AboutPhone,
 * Google Circle to Search, and verified PD2453 ROM unlocks.
 */
@Serializable
data class OriginSystemConfig(
    val masterEnabled: Boolean = true,

    // ── 1. Origin Island Visuals (exact 1:1 NeOrigin IslandStyleHook + Liquid Glass Skin) ──
    val islandCapsuleSkin: Int = 0, // 0=Stock Black, 1=Liquid Glass Frosted, 2=Crystal Clear Glass, 3=Adaptive Music Glass
    val islandGlassAlpha: Int = 62, // 20..95 tint opacity over native hardware blur
    val islandGlassBlurEnabled: Boolean = true, // Vivo SurfaceFlinger hardware backdrop blur behind capsule
    val islandRingStyle: Int = 0, // 0=Off, 1=Rainbow, 2=White Comet, 3=Neon, 4=Breathing Pulse
    val islandRingThickness: Int = 0, // 0=Medium, 1=Thin, 2=Thick
    val islandEdgeGlowStyle: Int = 2, // 0=Off, 1=Rainbow, 2=Comet, 3=Neon, 4=Cyan Pulse, 5=Aurora, 6=Music Comet, 7=Dual Comets, 8=Crystal
    val islandEdgeGlowWidth: Int = 0, // 0=Medium, 1=Thin, 2=Thick
    val islandEdgeGlowExpanded: Boolean = true,
    val islandSpotGlowStyle: Int = 1, // 0=Off, 1..13 exact NeOrigin spot & advanced visuals
    val islandSpotGlowSize: Int = 0, // 0=Compact, 1=Medium, 2=Large
    val islandSpotGlowSpeed: Int = 1, // 0=Slow, 1=Normal, 2=Fast
    val islandSpotGlowAlpha: Int = 75, // 10..100
    val islandSpotGlowOnlyMusic: Boolean = false,
    val islandSpotGlowExpanded: Boolean = true,
    val islandExpandedWallpaperFile: String = "",
    val islandExpandedBgAlpha: Int = 80, // 15..100

    // ── 2. Origin Island Downloads, SuperX & System Events (exact 1:1 NeOrigin) ──
    val islandDownloadProgress: Boolean = true,
    val islandDownloadAllApps: Boolean = true,
    val islandDownloadWhitelist: Set<String> = emptySet(),
    val islandDownloadBlacklist: Set<String> = setOf("com.ss.android.ugc.trill", "com.zhiliaoapp.musically"),
    val islandDownloadPercentOutside: Boolean = false,
    val islandDownloadSpeedPill: Boolean = true,
    val islandDownloadExitAnim: Boolean = true,
    val islandSuperXNoti: Boolean = true,
    val islandSuperXWhitelist: Set<String> = emptySet(),
    val islandSuperXBlacklist: Set<String> = emptySet(),
    val islandSystemEvents: Boolean = true,

    // ── 3. Music Island, AOD Cover & Duplicate Noti Fix (exact 1:1 NeOrigin + OriTweaks) ──
    val islandMusicAllApps: Boolean = true,
    val islandMusicWhitelist: Set<String> = emptySet(),
    val islandMusicBlacklist: Set<String> = emptySet(),
    val islandAllowLockscreenMusic: Boolean = true,
    val islandHideDuplicateMusicNoti: Boolean = true,
    val islandMusicCoverFlip3d: Boolean = true,
    val islandAodAlbumArt: Boolean = true,

    // ── 4. MilkyWave Lockscreen Audio Visualizer (exact 1:1 MilkyWave) ──
    val milkyWaveEnabled: Boolean = true,
    val milkyWaveStyle: Int = 0, // 0=Bars, 1=Wave
    val milkyWaveColorSource: Int = 0, // 0=Album Art, 1=System Wallpaper, 2=Custom Color
    val milkyWaveCustomColorArgb: Long = 0xFF6750A4L,
    val milkyWaveHeightPct: Int = 30, // 10..60
    val milkyWaveGainPct: Int = 100, // 30..300
    val milkyWaveAlphaPct: Int = 75, // 0..100
    val milkyWaveBars: Int = 32, // 8..64

    // ── 5. Perspective 3D Lockscreen Clock (exact 1:1 Perspective) ──
    val perspectiveEnabled: Boolean = false,
    val perspectiveMaxTiltDeg: Float = 7.5f, // 2..16 deg
    val perspectiveGain: Float = 0.55f, // 0.15..1.0
    val perspectiveDepthBlur: Boolean = true, // Far-edge RenderEffect blur

    // ── 6. Launcher Instant Drawer (exact 1:1 OriTweaks) ──
    val instantAppDrawerEnabled: Boolean = true,

    // ── 7. PowerMenu++ Soft Reboot (exact 1:1 NeOrigin PowerMenuHook + SoftRebootFrameworkHook) ──
    val powerMenuSoftRebootEnabled: Boolean = true,
    val powerMenuSoftRebootMode: Int = 0, // 0=4th Symmetric Slider, 1=Below Reboot, 2=Long-press Reboot

    // ── 8. AboutPhone Banner++ & 8-Row Separated Spec Customization (PD2453 exact controllers) ──
    val aboutBannerEnabled: Boolean = false,
    val aboutBannerImageFile: String = "",
    val aboutSpecSpoofEnabled: Boolean = false,
    val spoofDeviceModel: String = "iQOO Z10 Turbo Pro · VIP",
    val spoofDeviceName: String = "",
    val spoofProcessor: String = "Snapdragon 8s Gen 4",
    val spoofStorage: String = "",
    val spoofRam: String = "",
    val spoofStorageCompress: String = "",
    val spoofSecondaryChip: String = "",
    val spoofBattery: String = "",

    // ── 9. Google Circle to Search, Live Translate & CN FCM Push Fix ──
    val circleToSearchEnabled: Boolean = true,
    val circleToSearchGestureHold: Boolean = true,
    val circleToSearchHomeHold: Boolean = true,
    val googleLiveTranslateUnlock: Boolean = true,
    val fcmPushFixEnabled: Boolean = false, // Prevent CN OriginOS PEM & FrozenConfig from freezing/blocking GMS FCM push
    val unlockAllAppBadges: Boolean = false, // Lift CN OriginOS 6 notification icon badge whitelist so every app gets Badge option & unread dots

    // ── 10. Verified PD2453 ROM Unlocks (Multi-Window / Launcher / VideoEditor / Audio / Display / Privacy) ──
    val multiFloatingWindowsEnabled: Boolean = false,
    val maxFloatingWindows: Int = 10, // 2..10 simultaneous visible floating windows (native task cap = 12)
    val universalMultiWindowUnlock: Boolean = false, // Lift Vivo freeform/split-screen app blacklist & compat toast
    val q1VideoEnhanceAllApps: Boolean = false, // Unlock iQOO0301 Q1 Video MEMC + AISR + SDR2HDR beyond 4 CN apps
    val disableFlagSecure: Boolean = false, // Per-app whitelist FLAG_SECURE bypass (never global!)
    val flagSecureWhitelistPackages: Set<String> = emptySet(), // Strict app allowlist for FLAG_SECURE bypass
    val disableSafeMediaVolume: Boolean = false, // Remove BT/USB-C headphone safe volume warning & auto-lowering cap
    val bypassRestrictedSettings: Boolean = false, // Bypass Android 16 ECM / Vivo Restricted Settings for sideloaded APKs
    val launcherAppLaunchBlur: Boolean = false,
    val launcherFlagshipAnims: Boolean = false,
    val launcherUnlimitedWidgets: Boolean = false,
    val videoEditor4k60Hdr: Boolean = false,
    val videoEditorProLocalEffects: Boolean = false,
    val audioUniversalSpatialEq: Boolean = false,
    val audioBtNoResample: Boolean = false,
    val audioMultiFocusFloating: Boolean = false,
    val recorderVoipAndAiUnlock: Boolean = false,
    // Dual-SmartPA AW87565 real speaker DSP (runs conflict-free alongside stock Audio Super Resolution)
    val audioSpeakerBuffEnabled: Boolean = false,
    val audioSpeakerProfile: Int = 0, // 0=Smart (Stock), 1=Movies (Surround), 2=Games, 3=Music (Bass), 4=Master (idx 7)
    val audioSpeakerCrossTalkSurround: Boolean = true, // vafx_stereospkr_set_cc_en=1 (3D Stereo Speaker Widening)
    val audioSpeakerBoostUnlock: Boolean = true, // spkboost_exist / SPKBVM SmartPA-safe music volume boost
    val audioSpeakerDspPreset: Int = 0, // 0=Off (Vivo DSP only), 1=Warm Bass, 2=Wide Surround, 3=Vocal Clear, 4=Gaming Footsteps
    // ── 11. Phase 2 Creative Hooks (App Animation Presets, Anti-Thermal Throttle, Live Lyrics, Haptic & Spring) ──
    val launcherAnimPreset: Int = 0, // 0=OriginOS 6 (Stock), 1=iOS 26/27, 2=ColorOS 17, 3=HyperOS 4
    val launcherAntiThermalThrottle: Boolean = false, // Prevent OriginOS from cutting launcher animations/blur when warm
    val islandLiveLyricsEnabled: Boolean = false, // Show live synced lyrics on Origin Island pill when player exposes lyrics
    val customHapticEnabled: Boolean = false, // Crisp X-axis linear motor haptic on island expand/collapse & key gestures
    val islandSpringPreset: Int = 0, // 0=Stock, 1=iOS 26/27 Snappy, 2=Silky Soft, 3=Alive Bounce
) {
    /** Maps UI profile index to native Vivo `vafx_stereospkr_set_idx` value verified in `AudioEffect.apk`. */
    fun speakerVafxIdx(): Int = when (audioSpeakerProfile) {
        1 -> 1 // Movies Surround
        2 -> 2 // Games Directional
        3 -> 3 // Music Bass & Detail
        4 -> 7 // Master Mode (KEY_SUPER_AUDIO_MASTER)
        else -> 0 // Smart
    }

    fun activeFeatureCount(): Int = listOf(
        islandCapsuleSkin > 0,
        islandRingStyle > 0,
        islandEdgeGlowStyle > 0,
        islandSpotGlowStyle > 0,
        islandDownloadProgress,
        islandSuperXNoti,
        islandSystemEvents,
        islandMusicAllApps,
        islandHideDuplicateMusicNoti,
        islandMusicCoverFlip3d,
        islandAodAlbumArt,
        milkyWaveEnabled,
        perspectiveEnabled,
        instantAppDrawerEnabled,
        powerMenuSoftRebootEnabled,
        aboutBannerEnabled,
        aboutSpecSpoofEnabled,
        circleToSearchEnabled,
        fcmPushFixEnabled,
        unlockAllAppBadges,
        multiFloatingWindowsEnabled,
        universalMultiWindowUnlock,
        q1VideoEnhanceAllApps,
        disableFlagSecure && flagSecureWhitelistPackages.isNotEmpty(),
        disableSafeMediaVolume,
        bypassRestrictedSettings,
        launcherAppLaunchBlur,
        launcherFlagshipAnims,
        launcherUnlimitedWidgets,
        videoEditor4k60Hdr,
        videoEditorProLocalEffects,
        audioUniversalSpatialEq,
        audioBtNoResample,
        audioMultiFocusFloating,
        recorderVoipAndAiUnlock,
        audioSpeakerBuffEnabled,
        launcherAnimPreset > 0,
        launcherAntiThermalThrottle,
        islandLiveLyricsEnabled,
        customHapticEnabled,
        islandSpringPreset > 0,
    ).count { it }

    companion object {
        @StringRes
        val ISLAND_CAPSULE_SKIN_RES = listOf(
            R.string.ori_capsule_skin_0,
            R.string.ori_capsule_skin_1,
            R.string.ori_capsule_skin_2,
            R.string.ori_capsule_skin_3,
        )

        @StringRes
        val ISLAND_RING_STYLE_RES = listOf(
            R.string.ori_ring_0,
            R.string.ori_ring_1,
            R.string.ori_ring_2,
            R.string.ori_ring_3,
            R.string.ori_ring_4,
        )

        @StringRes
        val ISLAND_EDGE_GLOW_RES = listOf(
            R.string.ori_edge_0,
            R.string.ori_edge_1,
            R.string.ori_edge_2,
            R.string.ori_edge_3,
            R.string.ori_edge_4,
            R.string.ori_edge_5,
            R.string.ori_edge_6,
            R.string.ori_edge_7,
            R.string.ori_edge_8,
        )

        @StringRes
        val ISLAND_SPOT_GLOW_RES = listOf(
            R.string.ori_spot_0,
            R.string.ori_spot_1,
            R.string.ori_spot_2,
            R.string.ori_spot_3,
            R.string.ori_spot_4,
            R.string.ori_spot_5,
            R.string.ori_spot_6,
            R.string.ori_spot_7,
            R.string.ori_spot_8,
            R.string.ori_spot_9,
            R.string.ori_spot_10,
            R.string.ori_spot_11,
            R.string.ori_spot_12,
            R.string.ori_spot_13,
        )

        @StringRes
        val MILKY_WAVE_STYLE_RES = listOf(
            R.string.ori_milky_style_bars,
            R.string.ori_milky_style_wave,
        )

        @StringRes
        val MILKY_WAVE_COLOR_SOURCE_RES = listOf(
            R.string.ori_milky_color_album,
            R.string.ori_milky_color_wallpaper,
            R.string.ori_milky_color_custom,
        )

        fun presetCleanMinimal(): OriginSystemConfig = OriginSystemConfig(
            masterEnabled = true,
            islandRingStyle = 0,
            islandEdgeGlowStyle = 2,
            islandSpotGlowStyle = 0,
            islandDownloadProgress = true,
            islandSuperXNoti = true,
            islandSystemEvents = true,
            islandMusicAllApps = true,
            islandHideDuplicateMusicNoti = true,
            islandMusicCoverFlip3d = true,
            islandAodAlbumArt = true,
            milkyWaveEnabled = false,
            perspectiveEnabled = false,
            instantAppDrawerEnabled = true,
            powerMenuSoftRebootEnabled = true,
            circleToSearchEnabled = true,
            circleToSearchGestureHold = true,
            circleToSearchHomeHold = true,
            googleLiveTranslateUnlock = true,
        )

        fun presetFullOriginVip(): OriginSystemConfig = OriginSystemConfig(
            masterEnabled = true,
            islandRingStyle = 3,
            islandEdgeGlowStyle = 7,
            islandSpotGlowStyle = 8,
            islandDownloadProgress = true,
            islandDownloadSpeedPill = true,
            islandDownloadExitAnim = true,
            islandSuperXNoti = true,
            islandSystemEvents = true,
            islandMusicAllApps = true,
            islandAllowLockscreenMusic = true,
            islandHideDuplicateMusicNoti = true,
            islandMusicCoverFlip3d = true,
            islandAodAlbumArt = true,
            milkyWaveEnabled = true,
            milkyWaveStyle = 1,
            milkyWaveColorSource = 0,
            perspectiveEnabled = true,
            perspectiveMaxTiltDeg = 7.5f,
            perspectiveGain = 0.55f,
            perspectiveDepthBlur = true,
            instantAppDrawerEnabled = true,
            powerMenuSoftRebootEnabled = true,
            circleToSearchEnabled = true,
            circleToSearchGestureHold = true,
            circleToSearchHomeHold = true,
            googleLiveTranslateUnlock = true,
            launcherAppLaunchBlur = true,
            launcherFlagshipAnims = true,
            launcherUnlimitedWidgets = true,
            videoEditor4k60Hdr = true,
            audioUniversalSpatialEq = true,
            recorderVoipAndAiUnlock = true,
        )
    }
}
