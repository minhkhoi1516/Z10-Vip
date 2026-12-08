package com.z10cam.core.model

import com.z10cam.core.util.AppIconPreset
import kotlinx.serialization.Serializable

@Serializable
enum class UiEngine {
    COUI,
    MIUIX,
}

@Serializable
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    VI("vi"),
    EN("en"),
    ZH_CN("zh-CN"),
    JA("ja"),
    ;

    companion object {
        fun fromTag(tag: String): AppLanguage = entries.find { it.tag.equals(tag, ignoreCase = true) } ?: SYSTEM
    }
}

/**
 * Full offline visual customization state shared structurally across BOTH independent
 * UI engines (COUI 2.1 and Miuix 0.9.5) — stored independently per engine so switching
 * engines never cross-contaminates styles. Zero Material 3, zero online store.
 */
@Serializable
data class StudioCustomization(
    // 1. Background (Static Image / System Wallpaper / Dynamic Video MP4)
    val bgMode: Int = 0, // 0=None, 1=SystemWallpaper, 2=CustomImage, 3=DynamicVideo
    val bgImageFile: String = "",
    val bgVideoFile: String = "",
    val bgVideoMuted: Boolean = true,
    val bgVideoScaleMode: Int = 1, // 0=Fit, 1=Fill
    val bgVideoFpsCap: Int = 0, // 0=Auto, 24, 30, 60
    val bgVideoSpeed: Float = 1.0f, // 0.5f, 1.0f, 1.5f, 2.0f
    val bgBlurRadius: Float = 12f, // 0..40 dp
    val bgDimAlpha: Float = 0.36f, // 0..0.80
    val cardOpacity: Float = 0.88f, // 0.35..1.00
    val progressiveBlur: Boolean = true,

    // 2. Background Image Effects & Custom Color Role Overrides (0L = follow theme)
    val bgBrightness: Float = 0f, // -0.35..0.35
    val bgContrast: Float = 1.0f, // 0.6..1.6
    val bgSaturation: Float = 1.0f, // 0.0..1.8
    val bgSharpen: Float = 0f, // 0.0..1.0
    val textContrastPreset: Int = 0, // 0=FollowTheme, 1=DarkBgWhiteText, 2=LightBgBlackText, 3=BoostSecondary
    val overrideAccentArgb: Long = 0L,
    val overridePrimaryTextArgb: Long = 0L,
    val overrideSecondaryTextArgb: Long = 0L,
    val overrideCardSurfaceArgb: Long = 0L,
    val overridePageSurfaceArgb: Long = 0L,
    val overrideOutlineArgb: Long = 0L,

    // 3. Home Hero Card (Classic vs Immersive + Static Image or Dynamic Video MP4)
    val heroCardStyle: Int = 0, // 0=Classic, 1=Immersive
    val heroCardBgMode: Int = 0, // 0=ThemeDefault, 1=CustomImage, 2=DynamicVideo
    val heroCardImageFile: String = "",
    val heroCardVideoFile: String = "",
    val heroCardVideoSpeed: Float = 1.0f,
    val heroCardDimAlpha: Float = 0.36f,
    val hideHeroDecoration: Boolean = false,
    val hideHeroSubtext: Boolean = false,
    val showFullDeviceStatus: Boolean = true,
    val hideHomeWarnings: Boolean = false,

    // 4. Top Bar & Bottom Bar Enhancements
    val fadeControlsOnScroll: Boolean = false,
    val customTabIcons: Map<Int, String> = emptyMap(), // tabIndex -> internal webp file in MediaBackdropStore

    // 5. Interface Details
    val descriptionMaxLines: Int = 3, // 1..6
    val keepScreenOn: Boolean = true, // Keep display awake while Z10 Vip is in foreground (toggleable in Studio)
) {
    val hasActiveBackground: Boolean
        get() = when (bgMode) {
            1 -> true
            2 -> bgImageFile.isNotBlank()
            3 -> bgVideoFile.isNotBlank()
            else -> false
        }

    val hasActiveHeroMedia: Boolean
        get() = when (heroCardBgMode) {
            1 -> heroCardImageFile.isNotBlank()
            2 -> heroCardVideoFile.isNotBlank()
            else -> false
        }
}

/**
 * Independent customization settings for COUI (ColorOS 17 UI, suqi8/coui 2.1.0).
 */
@Serializable
data class CouiAppearanceState(
    // Theme: 0=System, 1=Light, 2=Dark, 3=MonetSystem, 4=MonetLight, 5=MonetDark, 6=AMOLED
    val colorMode: Int = 0,
    val seedIndex: Int = 0, // 0=Default, 1..7=KeyColors
    val paletteStyle: Int = 0,
    val colorSpec: Int = 0,
    // Visual & Layout
    val showFPSMonitor: Boolean = false,
    val showTopAppBar: Boolean = true,
    val topBarStyle: Int = 0, // 0=Standard Blur, 1=Floating, 2=Floating Glass
    val showNavigationBar: Boolean = true,
    val showNavigationBarBadge: Boolean = true,
    val navigationBarMode: Int = 0, // 0=IconAndText, 1=IconOnly, 2=TextOnly, 3=IconWithSelectedLabel
    val useFloatingNavigationBar: Boolean = true,
    val floatingNavigationBarPosition: Int = 0, // 0=Center, 1=Start, 2=End
    val floatingNavigationBarStyle: Int = 1, // 0=Default Floating, 1=iOS-like Liquid Glass (AGSL)
    val showFloatingToolbar: Boolean = false,
    val floatingToolbarPosition: Int = 1,
    val floatingToolbarOrientation: Int = 1, // 0=Horizontal, 1=Vertical
    val showFloatingActionButton: Boolean = false,
    val floatingActionButtonPosition: Int = 2, // 0=Start, 1=Center, 2=End, 3=EndOverlay
    val enablePageUserScroll: Boolean = true,
    val enableScrollEndHaptic: Boolean = true,
    val enablePredictiveBack: Boolean = true,
    val enableSquircle: Boolean = true,
    val enableBlur: Boolean = true,
    val densityScale: Float = 1.0f, // 0.85f..1.15f
    val studio: StudioCustomization = StudioCustomization(),
)

/**
 * Independent customization settings for Miuix (HyperOS UI, compose-miuix-ui/miuix 0.9.5-rc02).
 */
@Serializable
data class MiuixAppearanceState(
    // Theme: 0=System, 1=Light, 2=Dark, 3=MonetSystem, 4=MonetLight, 5=MonetDark, 6=AMOLED
    val colorMode: Int = 0,
    val seedIndex: Int = 0,
    val paletteStyle: Int = 0,
    val colorSpec: Int = 0,
    // Visual & Layout
    val showFPSMonitor: Boolean = false,
    val showTopAppBar: Boolean = true,
    val topAppBarStyle: Int = 1, // 0=Original Blur, 1=HyperOS Glass, 2=Floating Glass
    val showNavigationBar: Boolean = true,
    val showNavigationBarBadge: Boolean = true,
    val navigationBarMode: Int = 0, // 0=IconAndText, 1=IconOnly, 2=IconWithSelectedLabel
    val useFloatingNavigationBar: Boolean = true,
    val floatingNavigationBarPosition: Int = 0, // 0=Center, 1=Start, 2=End
    val floatingNavigationBarStyle: Int = 2, // 0=Original Floating, 1=HyperOS Glass, 2=iOS-like Liquid Glass (AGSL)
    val showFloatingToolbar: Boolean = false,
    val floatingToolbarPosition: Int = 1,
    val floatingToolbarOrientation: Int = 1,
    val floatingToolbarStyle: Int = 1, // 0=Original, 1=Glass
    val showFloatingActionButton: Boolean = false,
    val floatingActionButtonPosition: Int = 2,
    val floatingActionButtonStyle: Int = 1, // 0=Original, 1=Glass
    val enablePageUserScroll: Boolean = true,
    val enableScrollEndHaptic: Boolean = true,
    val enablePredictiveBack: Boolean = true,
    val enableSquircle: Boolean = true,
    val enableBlur: Boolean = true,
    val densityScale: Float = 1.0f, // 0.85f..1.15f
    val studio: StudioCustomization = StudioCustomization(),
)

@Serializable
data class AppPreferencesBundle(
    val uiEngine: UiEngine = UiEngine.COUI,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val appIconId: String = AppIconPreset.ARYA.id,
    val customHomeTitle: String = "",
    val customHomeSubtitle: String = "",
    val dismissedVivoToolNotice: Boolean = false,
    // In-app OTA updater preferences (optional, non-forced, gh-proxy accelerated)
    val autoCheckUpdate: Boolean = true,
    val updateChannel: String = "STABLE", // "STABLE" | "NIGHTLY"
    val useGhProxy: Boolean = true,
    val skippedUpdateTag: String = "",
    // Unified studio media & visual assets shared across COUI and Miuix so switching UI engines
    // preserves wallpaper, hero card media, and bottom bar custom icons with zero duplication.
    val sharedStudio: StudioCustomization = StudioCustomization(),
    val coui: CouiAppearanceState = CouiAppearanceState(),
    val miuix: MiuixAppearanceState = MiuixAppearanceState(),
)

/**
 * Offline local theme package exported/imported as `.z10theme` JSON (no external store).
 */
@Serializable
data class LocalThemePackage(
    val formatVersion: Int = 2,
    val engine: UiEngine = UiEngine.COUI,
    val customHomeTitle: String = "",
    val customHomeSubtitle: String = "",
    val sharedStudio: StudioCustomization = StudioCustomization(),
    val coui: CouiAppearanceState = CouiAppearanceState(),
    val miuix: MiuixAppearanceState = MiuixAppearanceState(),
)

@Serializable
data class FullBackupPayload(
    val schemaVersion: Int = 5,
    val deviceModel: String = "",
    val cameraConfig: CameraConfig = CameraConfig(),
    val galleryConfig: GalleryConfig = GalleryConfig(),
    val gameCubeConfig: GameCubeConfig = GameCubeConfig(),
    val originConfig: OriginSystemConfig = OriginSystemConfig(),
    val appPreferences: AppPreferencesBundle = AppPreferencesBundle(),
)
