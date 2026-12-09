package com.z10cam.ui.miuix

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.z10cam.core.R as CoreR
import com.z10cam.core.model.AppLanguage
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.core.util.AppUpdateManager
import com.z10cam.core.util.CameraRestartOutcome
import com.z10cam.core.util.RootToolkit
import com.z10cam.core.util.SafeCameraRestarter
import com.z10cam.ui.miuix.liquid.MiuixIosLiquidGlassNavigationBar
import com.z10cam.ui.miuix.pages.MiuixAppUpdateDialog
import com.z10cam.ui.miuix.pages.MiuixCameraPage
import com.z10cam.ui.miuix.pages.MiuixDiagnosticsPage
import com.z10cam.ui.miuix.pages.MiuixGameCubePage
import com.z10cam.ui.miuix.pages.MiuixHomePage
import com.z10cam.ui.miuix.pages.MiuixOriginPage
import com.z10cam.ui.miuix.pages.MiuixSettingsPage
import com.z10cam.ui.miuix.studio.MiuixStudioBackdropLayer
import com.z10cam.ui.miuix.studio.MiuixVideoFrameClock
import com.z10cam.ui.miuix.studio.rememberMiuixStudioTabBitmaps
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.BadgedBox
import top.yukonga.miuix.kmp.basic.FabPosition
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarDefaults
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.FloatingToolbarDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarDefaults
import top.yukonga.miuix.kmp.basic.NavigationBarDisplayMode
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.EdgeStrokes
import top.yukonga.miuix.kmp.material.edgeStroke
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage

private data class MiuixSmartFabSpec(
    val key: String,
    val icon: ImageVector,
    val contentDesc: String,
    val onClick: () -> Unit,
)

@Composable
fun MiuixRootApp(
    repository: ConfigRepository,
    onLanguageSelected: (AppLanguage) -> Unit,
) {
    val appPrefs by repository.appPrefs.collectAsState()
    val config by repository.cameraConfig.collectAsState()
    val galleryConfig by repository.galleryConfig.collectAsState()
    val gameCubeConfig by repository.gameCubeConfig.collectAsState()
    val originConfig by repository.originConfig.collectAsState()
    val status by repository.runtimeStatus.collectAsState()
    val appearance = remember(appPrefs.miuix, appPrefs.sharedStudio) {
        appPrefs.miuix.copy(studio = appPrefs.sharedStudio)
    }

    MiuixAppTheme(appearance = appearance) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val pagerState = rememberPagerState(pageCount = { 5 })
        var showDiagnosticsOverlay by remember { mutableStateOf(false) }
        var showSmartSearch by rememberSaveable { mutableStateOf(false) }

        var cameraSegment by rememberSaveable { mutableIntStateOf(0) }
        var gameCubeSegment by rememberSaveable { mutableIntStateOf(0) }
        var originSegment by rememberSaveable { mutableIntStateOf(0) }

        val sb0 = MiuixScrollBehavior()
        val sb1 = MiuixScrollBehavior()
        val sb2 = MiuixScrollBehavior()
        val sb3 = MiuixScrollBehavior()
        val sb4 = MiuixScrollBehavior()
        val scrollBehaviors = remember(sb0, sb1, sb2, sb3, sb4) { listOf(sb0, sb1, sb2, sb3, sb4) }
        LaunchedEffect(appearance.topAppBarStyle, scrollBehaviors) {
            if (appearance.topAppBarStyle == 2) {
                scrollBehaviors.forEach { sb ->
                    sb.state.heightOffsetLimit = 0f
                    sb.state.heightOffset = 0f
                }
            }
        }

        LaunchedEffect(Unit) {
            AppUpdateManager.maybeAutoCheckOnLaunch(
                context = context,
                autoCheckEnabled = appPrefs.autoCheckUpdate,
                channel = appPrefs.updateChannel,
                skippedTag = appPrefs.skippedUpdateTag,
                useGhProxy = appPrefs.useGhProxy,
            )
        }

        BackHandler(enabled = showDiagnosticsOverlay || pagerState.currentPage != 0) {
            if (showDiagnosticsOverlay) {
                showDiagnosticsOverlay = false
            } else {
                scope.launch { pagerState.springAnimateToPage(0) }
            }
        }

        val tabHome = stringResource(CoreR.string.tab_home)
        val tabCamera = stringResource(CoreR.string.tab_camera)
        val tabGameCube = stringResource(CoreR.string.tab_gamecube)
        val tabOrigin = stringResource(CoreR.string.tab_origin)
        val tabSettings = stringResource(CoreR.string.tab_settings)

        val navItems = remember(tabHome, tabCamera, tabGameCube, tabOrigin, tabSettings) {
            listOf(
                NavigationItem(tabHome, MiuixZ10Icons.Home),
                NavigationItem(tabCamera, MiuixZ10Icons.Camera),
                NavigationItem(tabGameCube, MiuixZ10Icons.Gamepad),
                NavigationItem(tabOrigin, MiuixZ10Icons.OriginIsland),
                NavigationItem(tabSettings, MiuixZ10Icons.Settings),
            )
        }

        val activeCount = config.activeSafeFeatureCount() + config.activeExperimentalFeatureCount() + galleryConfig.activeFeatureCount()
        val activeGcCount = gameCubeConfig.activeRuleCount() + gameCubeConfig.activeGlobalFeatureCount()
        val activeOriCount = originConfig.activeFeatureCount()

        val badgeCounts = remember(appearance.showNavigationBarBadge, activeCount, activeGcCount, activeOriCount) {
            if (!appearance.showNavigationBarBadge) emptyMap()
            else buildMap {
                if (activeCount > 0) put(1, activeCount)
                if (activeGcCount > 0) put(2, activeGcCount)
                if (activeOriCount > 0) put(3, activeOriCount)
            }
        }

        val badgeProvider: (Int) -> (@Composable () -> Unit)? = { index ->
            val count = badgeCounts[index] ?: 0
            if (count > 0) ({ Badge { Text(count.toString()) } }) else null
        }

        val msgRestartRoot = stringResource(CoreR.string.toast_camera_restarted_root)
        val msgOpenInfo = stringResource(CoreR.string.toast_camera_open_info)
        val msgNotFound = stringResource(CoreR.string.toast_camera_not_found)
        val msgGalleryRestartRoot = stringResource(CoreR.string.toast_gallery_restarted_root)
        val msgGalleryOpenInfo = stringResource(CoreR.string.toast_gallery_open_info)
        val msgGalleryNotFound = stringResource(CoreR.string.toast_gallery_not_found)
        val msgLabRestarted = stringResource(CoreR.string.toast_lab_restarted)
        val msgGameCubeRestarted = stringResource(CoreR.string.toast_gamecube_restarted)
        val msgIslandRestarted = stringResource(CoreR.string.toast_island_restarted)
        val msgLockRestarted = stringResource(CoreR.string.toast_lockscreen_restarted)
        val msgSystemRestarted = stringResource(CoreR.string.toast_system_restarted)
        val msgRootFail = stringResource(CoreR.string.toast_root_fail)

        val triggerCameraRestart: () -> Unit = {
            scope.launch {
                val outcome = SafeCameraRestarter.forceStopAndLaunchCamera(context)
                val msg = when (outcome) {
                    CameraRestartOutcome.RESTARTED_WITH_ROOT -> msgRestartRoot
                    CameraRestartOutcome.OPENED_APP_INFO_FALLBACK -> msgOpenInfo
                    CameraRestartOutcome.CAMERA_NOT_FOUND -> msgNotFound
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }

        val triggerGalleryRestart: () -> Unit = {
            scope.launch {
                val outcome = SafeCameraRestarter.forceStopAndLaunchGallery(context)
                val msg = when (outcome) {
                    CameraRestartOutcome.RESTARTED_WITH_ROOT -> msgGalleryRestartRoot
                    CameraRestartOutcome.OPENED_APP_INFO_FALLBACK -> msgGalleryOpenInfo
                    CameraRestartOutcome.CAMERA_NOT_FOUND -> msgGalleryNotFound
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }

        val fabCameraDesc = stringResource(CoreR.string.fab_restart_camera)
        val fabAlbumDesc = stringResource(CoreR.string.fab_restart_album)
        val fabLabDesc = stringResource(CoreR.string.fab_restart_lab)
        val fabGcDesc = stringResource(CoreR.string.fab_restart_gamecube)
        val fabIslandDesc = stringResource(CoreR.string.fab_restart_island)
        val fabLockDesc = stringResource(CoreR.string.fab_restart_lockscreen)
        val fabSysDesc = stringResource(CoreR.string.fab_restart_system)

        val currentPage = pagerState.currentPage.coerceIn(0, 4)

        // Smart Dirty-Tracked Quick-Restart FAB: ONLY appears after user changes a toggle/value in that section
        var dirtyKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
        var fabBusy by remember { mutableStateOf(false) }
        var prevCam by remember { mutableStateOf(config) }
        var prevGal by remember { mutableStateOf(galleryConfig) }
        var prevGc by remember { mutableStateOf(gameCubeConfig) }
        var prevOri by remember { mutableStateOf(originConfig) }

        LaunchedEffect(config) {
            if (config != prevCam) {
                dirtyKeys = dirtyKeys + setOf("cam", "lab")
                prevCam = config
            }
        }
        LaunchedEffect(galleryConfig) {
            if (galleryConfig != prevGal) {
                dirtyKeys = dirtyKeys + setOf("album", "lab")
                prevGal = galleryConfig
            }
        }
        LaunchedEffect(gameCubeConfig) {
            if (gameCubeConfig != prevGc) {
                val add = mutableSetOf("gc")
                if (gameCubeConfig.thermal != prevGc.thermal) add += "gc_thermal"
                dirtyKeys = dirtyKeys + add
                prevGc = gameCubeConfig
            }
        }
        LaunchedEffect(originConfig) {
            if (originConfig != prevOri) {
                val old = prevOri
                val cur = originConfig
                val add = mutableSetOf<String>()
                if (cur.masterEnabled != old.masterEnabled ||
                    cur.islandCapsuleSkin != old.islandCapsuleSkin ||
                    cur.islandGlassAlpha != old.islandGlassAlpha ||
                    cur.islandGlassBlurEnabled != old.islandGlassBlurEnabled ||
                    cur.islandRingStyle != old.islandRingStyle ||
                    cur.islandRingThickness != old.islandRingThickness ||
                    cur.islandEdgeGlowStyle != old.islandEdgeGlowStyle ||
                    cur.islandEdgeGlowWidth != old.islandEdgeGlowWidth ||
                    cur.islandEdgeGlowExpanded != old.islandEdgeGlowExpanded ||
                    cur.islandSpotGlowStyle != old.islandSpotGlowStyle ||
                    cur.islandSpotGlowSize != old.islandSpotGlowSize ||
                    cur.islandSpotGlowSpeed != old.islandSpotGlowSpeed ||
                    cur.islandSpotGlowAlpha != old.islandSpotGlowAlpha ||
                    cur.islandSpotGlowOnlyMusic != old.islandSpotGlowOnlyMusic ||
                    cur.islandSpotGlowExpanded != old.islandSpotGlowExpanded ||
                    cur.islandExpandedWallpaperFile != old.islandExpandedWallpaperFile ||
                    cur.islandExpandedBgAlpha != old.islandExpandedBgAlpha ||
                    cur.islandDownloadProgress != old.islandDownloadProgress ||
                    cur.islandDownloadPercentOutside != old.islandDownloadPercentOutside ||
                    cur.islandDownloadSpeedPill != old.islandDownloadSpeedPill ||
                    cur.islandDownloadExitAnim != old.islandDownloadExitAnim ||
                    cur.islandSuperXNoti != old.islandSuperXNoti ||
                    cur.islandSystemEvents != old.islandSystemEvents ||
                    cur.islandMusicAllApps != old.islandMusicAllApps ||
                    cur.islandAllowLockscreenMusic != old.islandAllowLockscreenMusic ||
                    cur.islandHideDuplicateMusicNoti != old.islandHideDuplicateMusicNoti ||
                    cur.islandMusicCoverFlip3d != old.islandMusicCoverFlip3d ||
                    cur.islandAodAlbumArt != old.islandAodAlbumArt ||
                    cur.islandLiveLyricsEnabled != old.islandLiveLyricsEnabled ||
                    cur.customHapticEnabled != old.customHapticEnabled ||
                    cur.islandSpringPreset != old.islandSpringPreset
                ) {
                    add += "ori_island"
                }
                if (cur.milkyWaveEnabled != old.milkyWaveEnabled ||
                    cur.milkyWaveStyle != old.milkyWaveStyle ||
                    cur.milkyWaveColorSource != old.milkyWaveColorSource ||
                    cur.milkyWaveCustomColorArgb != old.milkyWaveCustomColorArgb ||
                    cur.milkyWaveHeightPct != old.milkyWaveHeightPct ||
                    cur.milkyWaveGainPct != old.milkyWaveGainPct ||
                    cur.milkyWaveAlphaPct != old.milkyWaveAlphaPct ||
                    cur.milkyWaveBars != old.milkyWaveBars ||
                    cur.perspectiveEnabled != old.perspectiveEnabled ||
                    cur.perspectiveMaxTiltDeg != old.perspectiveMaxTiltDeg ||
                    cur.perspectiveGain != old.perspectiveGain ||
                    cur.perspectiveDepthBlur != old.perspectiveDepthBlur
                ) {
                    add += "ori_lock"
                }
                if (cur.instantAppDrawerEnabled != old.instantAppDrawerEnabled ||
                    cur.powerMenuSoftRebootEnabled != old.powerMenuSoftRebootEnabled ||
                    cur.powerMenuSoftRebootMode != old.powerMenuSoftRebootMode ||
                    cur.aboutBannerEnabled != old.aboutBannerEnabled ||
                    cur.aboutBannerImageFile != old.aboutBannerImageFile ||
                    cur.aboutSpecSpoofEnabled != old.aboutSpecSpoofEnabled ||
                    cur.spoofDeviceModel != old.spoofDeviceModel ||
                    cur.spoofDeviceName != old.spoofDeviceName ||
                    cur.spoofProcessor != old.spoofProcessor ||
                    cur.spoofStorage != old.spoofStorage ||
                    cur.spoofRam != old.spoofRam ||
                    cur.spoofStorageCompress != old.spoofStorageCompress ||
                    cur.spoofSecondaryChip != old.spoofSecondaryChip ||
                    cur.spoofBattery != old.spoofBattery ||
                    cur.circleToSearchEnabled != old.circleToSearchEnabled ||
                    cur.circleToSearchGestureHold != old.circleToSearchGestureHold ||
                    cur.circleToSearchHomeHold != old.circleToSearchHomeHold ||
                    cur.googleLiveTranslateUnlock != old.googleLiveTranslateUnlock ||
                    cur.fcmPushFixEnabled != old.fcmPushFixEnabled
                ) {
                    add += "ori_sys"
                }
                if (cur.multiFloatingWindowsEnabled != old.multiFloatingWindowsEnabled ||
                    cur.maxFloatingWindows != old.maxFloatingWindows ||
                    cur.universalMultiWindowUnlock != old.universalMultiWindowUnlock ||
                    cur.q1VideoEnhanceAllApps != old.q1VideoEnhanceAllApps ||
                    cur.disableFlagSecure != old.disableFlagSecure ||
                    cur.flagSecureWhitelistPackages != old.flagSecureWhitelistPackages ||
                    cur.disableSafeMediaVolume != old.disableSafeMediaVolume ||
                    cur.bypassRestrictedSettings != old.bypassRestrictedSettings ||
                    cur.launcherAppLaunchBlur != old.launcherAppLaunchBlur ||
                    cur.launcherFlagshipAnims != old.launcherFlagshipAnims ||
                    cur.launcherUnlimitedWidgets != old.launcherUnlimitedWidgets ||
                    cur.launcherAnimPreset != old.launcherAnimPreset ||
                    cur.launcherAntiThermalThrottle != old.launcherAntiThermalThrottle ||
                    cur.videoEditor4k60Hdr != old.videoEditor4k60Hdr ||
                    cur.videoEditorProLocalEffects != old.videoEditorProLocalEffects ||
                    cur.audioUniversalSpatialEq != old.audioUniversalSpatialEq ||
                    cur.audioBtNoResample != old.audioBtNoResample ||
                    cur.audioMultiFocusFloating != old.audioMultiFocusFloating ||
                    cur.recorderVoipAndAiUnlock != old.recorderVoipAndAiUnlock ||
                    cur.audioSpeakerBuffEnabled != old.audioSpeakerBuffEnabled ||
                    cur.audioSpeakerProfile != old.audioSpeakerProfile ||
                    cur.audioSpeakerCrossTalkSurround != old.audioSpeakerCrossTalkSurround ||
                    cur.audioSpeakerBoostUnlock != old.audioSpeakerBoostUnlock ||
                    cur.audioSpeakerDspPreset != old.audioSpeakerDspPreset
                ) {
                    add += "ori_rom"
                }
                if (add.isNotEmpty()) dirtyKeys = dirtyKeys + add
                prevOri = cur
            }
        }

        fun runFabRestart(keysToClear: Set<String>, successMsg: String, action: suspend () -> Boolean) {
            if (fabBusy) return
            fabBusy = true
            scope.launch {
                try {
                    val ok = action()
                    if (ok) {
                        dirtyKeys = dirtyKeys - keysToClear
                    }
                    Toast.makeText(context, if (ok) successMsg else msgRootFail, Toast.LENGTH_SHORT).show()
                } finally {
                    fabBusy = false
                }
            }
        }

        val smartFabSpec: MiuixSmartFabSpec? = if (showDiagnosticsOverlay) null else when (currentPage) {
            1 -> when (cameraSegment) {
                0 -> if ("cam" in dirtyKeys) MiuixSmartFabSpec("cam", MiuixZ10Icons.Camera, fabCameraDesc) {
                    if (fabBusy) return@MiuixSmartFabSpec
                    fabBusy = true
                    scope.launch {
                        try {
                            val outcome = SafeCameraRestarter.forceStopAndLaunchCamera(context)
                            if (outcome == CameraRestartOutcome.RESTARTED_WITH_ROOT) {
                                dirtyKeys = dirtyKeys - setOf("cam", "lab")
                            }
                            val msg = when (outcome) {
                                CameraRestartOutcome.RESTARTED_WITH_ROOT -> msgRestartRoot
                                CameraRestartOutcome.OPENED_APP_INFO_FALLBACK -> msgOpenInfo
                                CameraRestartOutcome.CAMERA_NOT_FOUND -> msgNotFound
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        } finally {
                            fabBusy = false
                        }
                    }
                } else null
                1 -> if ("album" in dirtyKeys) MiuixSmartFabSpec("album", MiuixZ10Icons.Album, fabAlbumDesc) {
                    if (fabBusy) return@MiuixSmartFabSpec
                    fabBusy = true
                    scope.launch {
                        try {
                            val outcome = SafeCameraRestarter.forceStopAndLaunchGallery(context)
                            if (outcome == CameraRestartOutcome.RESTARTED_WITH_ROOT) {
                                dirtyKeys = dirtyKeys - setOf("album", "lab")
                            }
                            val msg = when (outcome) {
                                CameraRestartOutcome.RESTARTED_WITH_ROOT -> msgGalleryRestartRoot
                                CameraRestartOutcome.OPENED_APP_INFO_FALLBACK -> msgGalleryOpenInfo
                                CameraRestartOutcome.CAMERA_NOT_FOUND -> msgGalleryNotFound
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        } finally {
                            fabBusy = false
                        }
                    }
                } else null
                else -> if ("lab" in dirtyKeys || "cam" in dirtyKeys || "album" in dirtyKeys) {
                    MiuixSmartFabSpec("lab", MiuixZ10Icons.Lab, fabLabDesc) {
                        runFabRestart(setOf("cam", "album", "lab"), msgLabRestarted) {
                            RootToolkit.restartCameraAndGallery().ok
                        }
                    }
                } else null
            }
            2 -> if ("gc" in dirtyKeys) MiuixSmartFabSpec("gc_$gameCubeSegment", MiuixZ10Icons.Gamepad, fabGcDesc) {
                val includePem = "gc_thermal" in dirtyKeys || gameCubeSegment == 2
                runFabRestart(setOf("gc", "gc_thermal"), msgGameCubeRestarted) {
                    RootToolkit.restartGameCube(includePem = includePem).ok
                }
            } else null
            3 -> when (originSegment) {
                0 -> if ("ori_island" in dirtyKeys) MiuixSmartFabSpec("ori_island", MiuixZ10Icons.OriginIsland, fabIslandDesc) {
                    runFabRestart(setOf("ori_island"), msgIslandRestarted) {
                        RootToolkit.restartOriginIsland().ok
                    }
                } else null
                1 -> if ("ori_lock" in dirtyKeys) MiuixSmartFabSpec("ori_lock", MiuixZ10Icons.Lockscreen, fabLockDesc) {
                    runFabRestart(setOf("ori_lock"), msgLockRestarted) {
                        RootToolkit.restartOriginLockscreen().ok
                    }
                } else null
                2 -> if ("ori_sys" in dirtyKeys) MiuixSmartFabSpec("ori_sys", MiuixZ10Icons.SystemTune, fabSysDesc) {
                    runFabRestart(setOf("ori_sys"), msgSystemRestarted) {
                        val ok1 = RootToolkit.restartOriginSystem().ok
                        val ok2 = if (originConfig.fcmPushFixEnabled) RootToolkit.restartPem().ok else true
                        ok1 && ok2
                    }
                } else null
                else -> if ("ori_rom" in dirtyKeys) MiuixSmartFabSpec("ori_rom", MiuixZ10Icons.SystemTune, fabSysDesc) {
                    runFabRestart(setOf("ori_rom"), msgSystemRestarted) {
                        val ok1 = RootToolkit.restartMediaAndRecorder().ok
                        val ok2 = RootToolkit.restartOriginSystem().ok
                        ok1 && ok2
                    }
                } else null
            }
            else -> null
        }

        val rootBackdrop = rememberMiuixBlurBackdrop()
        val isDark = isMiuixDarkTheme()
        val hasCustomBg = appearance.studio.hasActiveBackground
        val customTabBitmaps = rememberMiuixStudioTabBitmaps(appearance.studio.customTabIcons)
        var sliderDragLock by remember { mutableStateOf(false) }

        val defaultAppName = stringResource(CoreR.string.app_name)
        val topTitle = if (showDiagnosticsOverlay) {
            stringResource(CoreR.string.diag_title)
        } else {
            when (currentPage) {
                0 -> appPrefs.customHomeTitle.ifBlank { defaultAppName }
                1 -> tabCamera
                2 -> tabGameCube
                3 -> tabOrigin
                else -> tabSettings
            }
        }
        val topSubtitle = if (showDiagnosticsOverlay) {
            stringResource(CoreR.string.topbar_scopes_fmt, status.deviceProduct, status.activeScopeCount)
        } else {
            when (currentPage) {
                0 -> appPrefs.customHomeSubtitle.ifBlank { status.deviceProduct }
                1 -> if (cameraSegment == 1) stringResource(CoreR.string.segment_album) else if (cameraSegment == 2) stringResource(CoreR.string.tab_cam_lab) else stringResource(CoreR.string.segment_camera)
                2 -> "Q1 · ${stringResource(CoreR.string.gc_seg_apps)} (${gameCubeConfig.activeRuleCount()})"
                3 -> when (originSegment) {
                    0 -> stringResource(CoreR.string.ori_seg_island)
                    1 -> stringResource(CoreR.string.ori_seg_lockscreen)
                    2 -> stringResource(CoreR.string.ori_seg_system)
                    else -> stringResource(CoreR.string.ori_seg_rom)
                }
                else -> stringResource(CoreR.string.ui_engine_miuix)
            }
        }

        CompositionLocalProvider(LocalMiuixSliderDragLock provides { locked -> sliderDragLock = locked }) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = if (hasCustomBg) Color.Transparent else MiuixTheme.colorScheme.surface,
                topBar = {
                    MiuixAdaptiveTopBar(
                        title = topTitle,
                        subtitle = topSubtitle,
                        scrollBehavior = scrollBehaviors[currentPage],
                        backdrop = rootBackdrop,
                        actions = {
                            Box(
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isDark) Color.White.copy(alpha = 0.11f)
                                        else Color.Black.copy(alpha = 0.06f),
                                    )
                                    .clickable { showSmartSearch = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = MiuixZ10Icons.Search,
                                    contentDescription = stringResource(CoreR.string.search_open_desc),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        },
                    )
                },
                bottomBar = {
                    MiuixBottomNavigation(
                        items = navItems,
                        selectedIndex = currentPage,
                        onSelect = { idx ->
                            showDiagnosticsOverlay = false
                            scope.launch { pagerState.springAnimateToPage(idx) }
                        },
                        backdrop = rootBackdrop,
                        badgeProvider = badgeProvider,
                        badgeCounts = badgeCounts,
                        customTabBitmaps = customTabBitmaps,
                    )
                },
                floatingActionButton = {
                    AnimatedVisibility(
                        visible = appearance.showFloatingActionButton && smartFabSpec != null,
                        enter = fadeIn() + scaleIn(initialScale = 0.8f),
                        exit = fadeOut() + scaleOut(targetScale = 0.8f),
                    ) {
                        smartFabSpec?.let { spec ->
                            if (appearance.floatingActionButtonStyle == 1) {
                                GlassFloatingActionButton(
                                    onClick = spec.onClick,
                                    backdrop = rootBackdrop,
                                ) {
                                    AnimatedContent(
                                        targetState = spec.key,
                                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                                        label = "mxGlassFabIcon",
                                    ) {
                                        Icon(
                                            imageVector = spec.icon,
                                            tint = MiuixTheme.colorScheme.onPrimary,
                                            contentDescription = spec.contentDesc,
                                        )
                                    }
                                }
                            } else {
                                FloatingActionButton(onClick = spec.onClick) {
                                    AnimatedContent(
                                        targetState = spec.key,
                                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                                        label = "mxFabIcon",
                                    ) {
                                        Icon(
                                            imageVector = spec.icon,
                                            tint = MiuixTheme.colorScheme.onPrimary,
                                            contentDescription = spec.contentDesc,
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                floatingActionButtonPosition = appearance.floatingActionButtonPosition.toMiuixFabPos(),
            ) { innerPadding ->
                val needsVideoBackdropSync = rootBackdrop != null && appearance.studio.bgMode == 3
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (rootBackdrop != null) Modifier.layerBackdrop(rootBackdrop) else Modifier)
                        .then(
                            if (needsVideoBackdropSync) {
                                Modifier.drawWithContent {
                                    MiuixVideoFrameClock.frameTick
                                    drawContent()
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (hasCustomBg) {
                        MiuixStudioBackdropLayer(
                            studio = appearance.studio,
                            isDark = isDark,
                            backdropActive = rootBackdrop != null,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (showDiagnosticsOverlay) {
                        MiuixDiagnosticsPage(
                            repository = repository,
                            outerPadding = innerPadding,
                            scrollBehavior = sb0,
                        )
                    } else {
                        val flingBehavior = PagerDefaults.flingBehavior(
                            state = pagerState,
                            snapAnimationSpec = PagerNavigationSpringSpec,
                        )
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxSize()
                                .imePadding(),
                            userScrollEnabled = appearance.enablePageUserScroll && !sliderDragLock,
                            flingBehavior = flingBehavior,
                            beyondViewportPageCount = 0,
                            verticalAlignment = Alignment.Top,
                        ) { page ->
                            val pageScroll = scrollBehaviors[page]
                            when (page) {
                                0 -> MiuixHomePage(
                                    repository = repository,
                                    outerPadding = innerPadding,
                                    scrollBehavior = pageScroll,
                                    onNavigateTab = { tabIdx ->
                                        scope.launch { pagerState.springAnimateToPage(tabIdx) }
                                    },
                                    onOpenDiagnostics = { showDiagnosticsOverlay = true },
                                )
                                1 -> MiuixCameraPage(
                                    repository = repository,
                                    outerPadding = innerPadding,
                                    scrollBehavior = pageScroll,
                                    backdrop = rootBackdrop,
                                    selectedSegment = cameraSegment,
                                    onSegmentChange = { cameraSegment = it },
                                    onRestartGallery = triggerGalleryRestart,
                                )
                                2 -> MiuixGameCubePage(
                                    repository = repository,
                                    outerPadding = innerPadding,
                                    scrollBehavior = pageScroll,
                                    backdrop = rootBackdrop,
                                    segment = gameCubeSegment,
                                    onSegmentChange = { gameCubeSegment = it },
                                )
                                3 -> MiuixOriginPage(
                                    repository = repository,
                                    outerPadding = innerPadding,
                                    scrollBehavior = pageScroll,
                                    backdrop = rootBackdrop,
                                    segment = originSegment,
                                    onSegmentChange = { originSegment = it },
                                )
                                else -> MiuixSettingsPage(
                                    repository = repository,
                                    outerPadding = innerPadding,
                                    scrollBehavior = pageScroll,
                                    backdrop = rootBackdrop,
                                    onLanguageSelected = onLanguageSelected,
                                )
                            }
                        }
                    }
                }
            }

            MiuixSmartSearchOverlay(
                visible = showSmartSearch,
                onDismiss = { showSmartSearch = false },
                onNavigate = { dest ->
                    if (dest.openDiagnostics) {
                        showDiagnosticsOverlay = true
                    } else {
                        showDiagnosticsOverlay = false
                        when (dest.tabIndex) {
                            1 -> cameraSegment = dest.subSegment
                            2 -> gameCubeSegment = dest.subSegment
                            3 -> originSegment = dest.subSegment
                        }
                        scope.launch { pagerState.springAnimateToPage(dest.tabIndex.coerceIn(0, 4)) }
                    }
                },
            )

            MiuixAppUpdateDialog(repository = repository)

            AnimatedVisibility(
                visible = appearance.showFPSMonitor,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                MiuixFPSMonitor(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                )
            }
        }
        }
    }
}

@Composable
private fun MiuixBottomNavigation(
    items: List<NavigationItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: LayerBackdrop?,
    badgeProvider: (Int) -> (@Composable () -> Unit)?,
    badgeCounts: Map<Int, Int>,
    customTabBitmaps: Map<Int, ImageBitmap>,
) {
    val appearance = LocalMiuixAppearance.current
    val blurActive = appearance.enableBlur && backdrop != null && isRuntimeShaderSupported()
    val barColor = if (blurActive) Color.Transparent else MiuixTheme.colorScheme.surface
    val isDark = isMiuixDarkTheme()
    val navMode = NavigationBarDisplayMode.entries.getOrElse(appearance.navigationBarMode) {
        NavigationBarDisplayMode.IconAndText
    }

    AnimatedVisibility(
        visible = appearance.showNavigationBar,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        if (!appearance.useFloatingNavigationBar) {
            val tintAlpha = if (isDark) 0.66f else 0.62f
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (blurActive) {
                            Modifier.textureBlur(
                                backdrop = backdrop,
                                shape = RectangleShape,
                                blurRadius = 24f,
                                colors = BlurDefaults.blurColors(
                                    blendColors = listOf(
                                        BlendColorEntry(color = MiuixTheme.colorScheme.surface.copy(alpha = tintAlpha)),
                                    ),
                                ),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .background(barColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                NavigationBar(
                    color = barColor,
                    mode = navMode,
                ) {
                    items.forEachIndexed { index, item ->
                        val customBmp = customTabBitmaps[index]
                        val centerVertically = navMode == NavigationBarDisplayMode.IconOnly ||
                            (navMode == NavigationBarDisplayMode.IconWithSelectedLabel && selectedIndex != index)
                        NavigationBarItem(
                            selected = selectedIndex == index,
                            onClick = { onSelect(index) },
                            icon = if (customBmp != null) MiuixTransparentNavIcon else item.icon,
                            label = item.label,
                            badge = badgeProvider(index),
                            modifier = if (customBmp != null) {
                                Modifier.drawMiuixNavAvatar(
                                    bitmap = customBmp,
                                    iconSize = NavigationBarDefaults.IconSize,
                                    topPadding = if (centerVertically) null else NavigationBarDefaults.IconTopPadding,
                                )
                            } else {
                                Modifier
                            },
                        )
                    }
                }
            }
        } else {
            val stroke: EdgeStroke = remember(isDark) {
                if (isDark) EdgeStrokes.MiddleDark else EdgeStrokes.MiddleLight
            }

            when (appearance.floatingNavigationBarStyle) {
                2 -> {
                    MiuixIosLiquidGlassNavigationBar(
                        items = items,
                        selectedIndex = selectedIndex,
                        onSelect = onSelect,
                        backdrop = backdrop,
                        enableBlur = appearance.enableBlur,
                        displayMode = navMode,
                        badge = badgeProvider,
                        customTabBitmaps = customTabBitmaps,
                    )
                }

                1 -> {
                    val density = LocalDensity.current
                    val systemBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
                    val glassBottomMargin = when {
                        systemBottom <= 16.dp -> 16.dp
                        systemBottom >= 26.dp -> systemBottom
                        else -> 12.dp + systemBottom
                    }
                    val glassLabelSp = with(density) { GlassNavigationBarDefaults.LabelSize.toSp() }
                    val glassItems = remember(items, navMode, selectedIndex, appearance.showNavigationBarBadge, badgeCounts, customTabBitmaps) {
                        items.mapIndexed { index, item ->
                            val hasCustom = customTabBitmaps[index] != null
                            val resolvedLabel = when (navMode) {
                                NavigationBarDisplayMode.IconOnly -> null
                                NavigationBarDisplayMode.IconWithSelectedLabel -> if (index == selectedIndex) item.label else null
                                NavigationBarDisplayMode.IconAndText -> item.label
                            }
                            GlassNavigationItem(
                                icon = if (hasCustom) MiuixTransparentNavIcon else item.icon,
                                label = resolvedLabel,
                                badge = if (hasCustom) null else badgeProvider(index),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                            .padding(bottom = glassBottomMargin, start = 20.dp, end = 20.dp),
                    ) {
                        GlassNavigationBar(
                            items = glassItems,
                            selectedIndex = selectedIndex,
                            onSelect = onSelect,
                            backdrop = if (blurActive) backdrop else null,
                            defaultWindowInsetsPadding = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (customTabBitmaps.isNotEmpty()) {
                            // Zero-touch-interception pass-through overlay aligned 1:1 with GlassNavigationBarItemContent
                            Row(
                                modifier = Modifier
                                    .matchParentSize()
                                    .padding(horizontal = GlassNavigationBarDefaults.ContentPaddingHorizontal),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items.forEachIndexed { index, item ->
                                    val customBmp = customTabBitmaps[index]
                                    if (customBmp == null) {
                                        Spacer(Modifier.weight(1f))
                                    } else {
                                        val showLabel = when (navMode) {
                                            NavigationBarDisplayMode.IconOnly -> false
                                            NavigationBarDisplayMode.IconWithSelectedLabel -> index == selectedIndex
                                            NavigationBarDisplayMode.IconAndText -> true
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .padding(
                                                    horizontal = GlassNavigationBarDefaults.IndicatorOverhang,
                                                    vertical = GlassNavigationBarDefaults.ContentPaddingVertical,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(GlassNavigationBarDefaults.LabelSpacing),
                                            ) {
                                                BadgedBox(badge = { badgeProvider(index)?.invoke() }) {
                                                    Image(
                                                        bitmap = customBmp,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(GlassNavigationBarDefaults.IconSize)
                                                            .clip(CircleShape),
                                                    )
                                                }
                                                if (showLabel) {
                                                    Text(
                                                        text = item.label,
                                                        fontSize = glassLabelSp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.alpha(0f),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    val floatingShape = RoundedCornerShape(FloatingToolbarDefaults.CornerRadius)
                    val floatingColor = if (blurActive) Color.Transparent else MiuixTheme.colorScheme.surfaceContainer
                    FloatingNavigationBar(
                        modifier = if (blurActive) {
                            Modifier
                                .textureBlur(
                                    backdrop = backdrop,
                                    shape = floatingShape,
                                    blurRadius = 24f,
                                    colors = BlurDefaults.blurColors(
                                        blendColors = listOf(
                                            BlendColorEntry(
                                                color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.60f),
                                            ),
                                        ),
                                    ),
                                )
                                .edgeStroke(shape = floatingShape, stroke = stroke)
                        } else {
                            Modifier
                        },
                        color = floatingColor,
                        cornerRadius = FloatingToolbarDefaults.CornerRadius,
                        horizontalAlignment = when (appearance.floatingNavigationBarPosition) {
                            1 -> Alignment.Start
                            2 -> Alignment.End
                            else -> Alignment.CenterHorizontally
                        },
                    ) {
                        items.forEachIndexed { index, item ->
                            val customBmp = customTabBitmaps[index]
                            FloatingNavigationBarItem(
                                selected = selectedIndex == index,
                                onClick = { onSelect(index) },
                                icon = if (customBmp != null) MiuixTransparentNavIcon else item.icon,
                                label = item.label,
                                badge = badgeProvider(index),
                                modifier = if (customBmp != null) {
                                    Modifier.drawMiuixNavAvatar(
                                        bitmap = customBmp,
                                        iconSize = FloatingNavigationBarDefaults.IconSize,
                                        topPadding = null,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private val MiuixTransparentNavIcon: ImageVector = ImageVector.Builder(
    name = "Z10MiuixTransparentNavIcon",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).build()

private fun Modifier.drawMiuixNavAvatar(
    bitmap: ImageBitmap,
    iconSize: Dp,
    topPadding: Dp?,
): Modifier = drawWithContent {
    val iconPx = iconSize.toPx().coerceAtMost(minOf(size.width, size.height))
    val left = (size.width - iconPx) / 2f
    val top = topPadding?.toPx() ?: ((size.height - iconPx) / 2f)
    val srcMin = minOf(bitmap.width, bitmap.height)
    if (iconPx > 1f && srcMin > 0) {
        val srcOffset = IntOffset((bitmap.width - srcMin) / 2, (bitmap.height - srcMin) / 2)
        val srcSize = IntSize(srcMin, srcMin)
        val oval = Path().apply {
            addOval(Rect(left, top, left + iconPx, top + iconPx))
        }
        clipPath(oval) {
            drawImage(
                image = bitmap,
                srcOffset = srcOffset,
                srcSize = srcSize,
                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                dstSize = IntSize(iconPx.roundToInt(), iconPx.roundToInt()),
                filterQuality = FilterQuality.High,
            )
        }
    }
    drawContent()
}

private fun Int.toMiuixFabPos(): FabPosition = when (this) {
    0 -> FabPosition.Start
    1 -> FabPosition.Center
    2 -> FabPosition.End
    else -> FabPosition.EndOverlay
}
