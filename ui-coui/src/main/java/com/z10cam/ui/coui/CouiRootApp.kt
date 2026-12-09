package com.z10cam.ui.coui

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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import com.z10cam.ui.coui.liquid.CouiIosLiquidGlassNavigationBar
import com.z10cam.ui.coui.pages.CouiAppUpdateDialog
import com.z10cam.ui.coui.pages.CouiCameraPage
import com.z10cam.ui.coui.pages.CouiDiagnosticsPage
import com.z10cam.ui.coui.pages.CouiGameCubePage
import com.z10cam.ui.coui.pages.CouiHomePage
import com.z10cam.ui.coui.pages.CouiOriginPage
import com.z10cam.ui.coui.pages.CouiSettingsPage
import com.z10cam.ui.coui.studio.CouiStudioBackdropLayer
import com.z10cam.ui.coui.studio.CouiVideoFrameClock
import com.z10cam.ui.coui.studio.rememberStudioTabBitmaps
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import io.github.suqi8.coui.kmp.basic.FabPosition
import io.github.suqi8.coui.kmp.basic.FloatingActionButton
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.NavigationBar
import io.github.suqi8.coui.kmp.basic.NavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.NavigationBarDisplayMode
import io.github.suqi8.coui.kmp.basic.NavigationBarItem
import io.github.suqi8.coui.kmp.basic.NavigationItem
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.basic.SnackbarHost
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import io.github.suqi8.coui.kmp.basic.TopAppBar
import io.github.suqi8.coui.kmp.blur.BlendColorEntry
import io.github.suqi8.coui.kmp.blur.BlurBlendMode
import io.github.suqi8.coui.kmp.blur.BlurColors
import io.github.suqi8.coui.kmp.blur.BlurDefaults
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.MaterialBlendMode
import io.github.suqi8.coui.kmp.blur.MaterialBlurStyle
import io.github.suqi8.coui.kmp.blur.couiMaterialBlur
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.blur.textureBlur
import io.github.suqi8.coui.kmp.effect.LocalCOUIMaterialEffectEnabled
import io.github.suqi8.coui.kmp.effect.LocalMaterialBackdrop
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import io.github.suqi8.coui.kmp.effect.MaterialBackdropProvider
import io.github.suqi8.coui.kmp.effect.MaterialBlurBlendMode
import io.github.suqi8.coui.kmp.effect.MaterialBlurProvider
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private data class CouiSmartFabSpec(
    val key: String,
    val icon: ImageVector,
    val contentDesc: String,
    val onClick: () -> Unit,
)

@Composable
fun CouiRootApp(
    repository: ConfigRepository,
    onLanguageSelected: (AppLanguage) -> Unit,
) {
    val appPrefs by repository.appPrefs.collectAsState()
    val config by repository.cameraConfig.collectAsState()
    val galleryConfig by repository.galleryConfig.collectAsState()
    val gameCubeConfig by repository.gameCubeConfig.collectAsState()
    val originConfig by repository.originConfig.collectAsState()
    val status by repository.runtimeStatus.collectAsState()
    val telemetry by repository.telemetry.collectAsState()
    val galleryTelemetry by repository.galleryTelemetry.collectAsState()
    val appearance = remember(appPrefs.coui, appPrefs.sharedStudio) {
        appPrefs.coui.copy(studio = appPrefs.sharedStudio)
    }

    CouiAppTheme(appearance = appearance) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }
        val pagerState = rememberPagerState(pageCount = { 5 })
        var showDiagnosticsOverlay by remember { mutableStateOf(false) }
        var showSmartSearch by rememberSaveable { mutableStateOf(false) }

        // Lifted active sub-segments so Smart FAB adapts dynamically per tab & sub-tab
        var cameraSegment by rememberSaveable { mutableIntStateOf(0) } // 0=Camera, 1=Album, 2=Lab
        var gameCubeSegment by rememberSaveable { mutableIntStateOf(0) } // 0=Global, 1=Apps, 2=Thermal, 3=Sidebar
        var originSegment by rememberSaveable { mutableIntStateOf(0) } // 0=Island, 1=Lockscreen, 2=System

        val sb0 = COUIScrollBehavior()
        val sb1 = COUIScrollBehavior()
        val sb2 = COUIScrollBehavior()
        val sb3 = COUIScrollBehavior()
        val sb4 = COUIScrollBehavior()
        val scrollBehaviors = remember(sb0, sb1, sb2, sb3, sb4) { listOf(sb0, sb1, sb2, sb3, sb4) }
        LaunchedEffect(appearance.topBarStyle, scrollBehaviors) {
            if (appearance.topBarStyle in 1..2) {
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
                scope.launch { pagerState.animateScrollToPage(0) }
            }
        }

        val tabHome = stringResource(CoreR.string.tab_home)
        val tabCamera = stringResource(CoreR.string.tab_camera)
        val tabGameCube = stringResource(CoreR.string.tab_gamecube)
        val tabOrigin = stringResource(CoreR.string.tab_origin)
        val tabSettings = stringResource(CoreR.string.tab_settings)

        val navItems = remember(tabHome, tabCamera, tabGameCube, tabOrigin, tabSettings) {
            listOf(
                NavigationItem(tabHome, CouiZ10Icons.Home),
                NavigationItem(tabCamera, CouiZ10Icons.Camera),
                NavigationItem(tabGameCube, CouiZ10Icons.Gamepad),
                NavigationItem(tabOrigin, CouiZ10Icons.OriginIsland),
                NavigationItem(tabSettings, CouiZ10Icons.Settings),
            )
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

        // Smart Dirty-Tracked Quick-Restart FAB: stays visible until restart actually succeeds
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

        // Context-Aware Dirty-Only Smart FAB: stays visible until restart actually succeeds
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

        val smartFabSpec: CouiSmartFabSpec? = if (showDiagnosticsOverlay) null else when (currentPage) {
            1 -> when (cameraSegment) {
                0 -> if ("cam" in dirtyKeys) CouiSmartFabSpec("cam", CouiZ10Icons.Camera, fabCameraDesc) {
                    if (fabBusy) return@CouiSmartFabSpec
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
                1 -> if ("album" in dirtyKeys) CouiSmartFabSpec("album", CouiZ10Icons.Album, fabAlbumDesc) {
                    if (fabBusy) return@CouiSmartFabSpec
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
                    CouiSmartFabSpec("lab", CouiZ10Icons.Lab, fabLabDesc) {
                        runFabRestart(setOf("cam", "album", "lab"), msgLabRestarted) {
                            RootToolkit.restartCameraAndGallery().ok
                        }
                    }
                } else null
            }
            2 -> if ("gc" in dirtyKeys) CouiSmartFabSpec("gc_$gameCubeSegment", CouiZ10Icons.Gamepad, fabGcDesc) {
                val includePem = "gc_thermal" in dirtyKeys || gameCubeSegment == 2
                runFabRestart(setOf("gc", "gc_thermal"), msgGameCubeRestarted) {
                    RootToolkit.restartGameCube(includePem = includePem).ok
                }
            } else null
            3 -> when (originSegment) {
                0 -> if ("ori_island" in dirtyKeys) CouiSmartFabSpec("ori_island", CouiZ10Icons.OriginIsland, fabIslandDesc) {
                    runFabRestart(setOf("ori_island"), msgIslandRestarted) {
                        RootToolkit.restartOriginIsland().ok
                    }
                } else null
                1 -> if ("ori_lock" in dirtyKeys) CouiSmartFabSpec("ori_lock", CouiZ10Icons.Lockscreen, fabLockDesc) {
                    runFabRestart(setOf("ori_lock"), msgLockRestarted) {
                        RootToolkit.restartOriginLockscreen().ok
                    }
                } else null
                2 -> if ("ori_sys" in dirtyKeys) CouiSmartFabSpec("ori_sys", CouiZ10Icons.SystemTune, fabSysDesc) {
                    runFabRestart(setOf("ori_sys"), msgSystemRestarted) {
                        val ok1 = RootToolkit.restartOriginSystem().ok
                        val ok2 = if (originConfig.fcmPushFixEnabled) RootToolkit.restartPem().ok else true
                        ok1 && ok2
                    }
                } else null
                else -> if ("ori_rom" in dirtyKeys) CouiSmartFabSpec("ori_rom", CouiZ10Icons.SystemTune, fabSysDesc) {
                    runFabRestart(setOf("ori_rom"), msgSystemRestarted) {
                        val ok1 = RootToolkit.restartMediaAndRecorder().ok
                        val ok2 = RootToolkit.restartOriginSystem().ok
                        ok1 && ok2
                    }
                } else null
            }
            else -> null
        }

        val rootBackdrop = rememberCouiRootBackdrop()
        val blurActive = appearance.enableBlur && rootBackdrop != null
        val isDark = isCouiDarkTheme()
        val hasCustomBg = appearance.studio.hasActiveBackground
        val topBarColor = if (blurActive || hasCustomBg) Color.Transparent else COUITheme.colorScheme.background
        val customTabBitmaps = rememberStudioTabBitmaps(appearance.studio.customTabIcons)
        val activeCamCount = config.activeSafeFeatureCount() + config.activeExperimentalFeatureCount() + galleryConfig.activeFeatureCount()
        val activeGcCount = gameCubeConfig.activeRuleCount() + gameCubeConfig.activeGlobalFeatureCount()
        val activeOriCount = originConfig.activeFeatureCount()
        val couiBadges = remember(appearance.showNavigationBarBadge, activeCamCount, activeGcCount, activeOriCount) {
            if (!appearance.showNavigationBarBadge) emptyMap()
            else buildMap {
                if (activeCamCount > 0) put(1, activeCamCount)
                if (activeGcCount > 0) put(2, activeGcCount)
                if (activeOriCount > 0) put(3, activeOriCount)
            }
        }
        val materialBackdropProvider = remember(rootBackdrop, blurActive) {
            if (!blurActive || rootBackdrop == null) {
                null
            } else {
                MaterialBackdropProvider { spec, shape ->
                    Modifier.textureBlur(
                        backdrop = rootBackdrop,
                        shape = shape,
                        blurRadius = spec.blurRadiusPx,
                        colors = BlurColors(
                            blendColors = listOf(
                                BlendColorEntry(color = spec.layer1, mode = spec.mode1.toCouiBlurBlendMode()),
                                BlendColorEntry(color = spec.layer2, mode = spec.mode2.toCouiBlurBlendMode()),
                            ),
                        ),
                    )
                }
            }
        }
        val popupMaterialBlurProvider = remember(rootBackdrop, blurActive) {
            if (!blurActive || rootBackdrop == null) {
                null
            } else {
                MaterialBlurProvider { spec, shape ->
                    Modifier.couiMaterialBlur(
                        backdrop = rootBackdrop,
                        style = MaterialBlurStyle(
                            blurRadiusPx = spec.blurRadiusPx,
                            mixColor = spec.mixColor,
                            blendColor = spec.blendColor,
                            blendMode = spec.blendMode.toCouiMaterialBlendMode(),
                        ),
                        shape = shape,
                    )
                }
            }
        }
        var sliderDragLock by remember { mutableStateOf(false) }

        val activeScrollBehavior = scrollBehaviors[currentPage]
        val topBarFadeAlpha by remember(activeScrollBehavior, appearance.studio.fadeControlsOnScroll) {
            derivedStateOf {
                if (!appearance.studio.fadeControlsOnScroll) {
                    1f
                } else {
                    val offset = kotlin.math.abs(activeScrollBehavior.state.contentOffset)
                    (1f - (offset / 320f).coerceIn(0f, 0.38f))
                }
            }
        }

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
                else -> stringResource(CoreR.string.ui_engine_coui)
            }
        }

        CompositionLocalProvider(
            LocalCouiSliderDragLock provides { locked -> sliderDragLock = locked },
            LocalCOUIMaterialEffectEnabled provides blurActive,
            LocalMaterialBackdrop provides materialBackdropProvider,
            LocalPopupMaterialBlur provides popupMaterialBlurProvider,
        ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = if (hasCustomBg) Color.Transparent else COUITheme.colorScheme.background,
                topBar = {
                    if (appearance.showTopAppBar) {
                        val searchAction: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                            Box(
                                modifier = Modifier
                                    .padding(end = if (appearance.topBarStyle in 1..2) 4.dp else 12.dp)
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
                                    imageVector = CouiZ10Icons.Search,
                                    contentDescription = stringResource(CoreR.string.search_open_desc),
                                    tint = COUITheme.colorScheme.labelPrimary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                        if (appearance.topBarStyle in 1..2) {
                            CouiFloatingTopBar(
                                title = topTitle,
                                subtitle = topSubtitle,
                                backdrop = rootBackdrop,
                                blurEnabled = blurActive,
                                glassStyle = appearance.topBarStyle == 2,
                                scrollFadeAlpha = topBarFadeAlpha,
                                actions = searchAction,
                            )
                        } else {
                            CouiBlurredBar(
                                backdrop = rootBackdrop,
                                blurEnabled = blurActive,
                                topBarStyle = 0,
                                scrollFadeAlpha = topBarFadeAlpha,
                            ) {
                                TopAppBar(
                                    title = topTitle,
                                    subtitle = topSubtitle,
                                    color = topBarColor,
                                    scrollBehavior = activeScrollBehavior,
                                    actions = searchAction,
                                )
                            }
                        }
                    }
                },
                bottomBar = {
                    CouiBottomNavigation(
                        items = navItems,
                        selectedIndex = currentPage,
                        onSelect = { idx ->
                            showDiagnosticsOverlay = false
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        },
                        backdrop = rootBackdrop,
                        customTabBitmaps = customTabBitmaps,
                        badgeCounts = couiBadges,
                    )
                },
                floatingActionButton = {
                    AnimatedVisibility(
                        visible = appearance.showFloatingActionButton && smartFabSpec != null,
                        enter = fadeIn() + scaleIn(initialScale = 0.8f),
                        exit = fadeOut() + scaleOut(targetScale = 0.8f),
                    ) {
                        smartFabSpec?.let { spec ->
                            FloatingActionButton(onClick = spec.onClick) {
                                AnimatedContent(
                                    targetState = spec.key,
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    label = "couiSmartFabIcon",
                                ) {
                                    Icon(
                                        imageVector = spec.icon,
                                        tint = COUITheme.colorScheme.onPrimary,
                                        contentDescription = spec.contentDesc,
                                    )
                                }
                            }
                        }
                    }
                },
                floatingActionButtonPosition = appearance.floatingActionButtonPosition.toCouiFabPos(),
                snackbarHost = { SnackbarHost(state = snackbarHostState) },
            ) { innerPadding ->
                val needsVideoBackdropSync = rootBackdrop != null && appearance.studio.bgMode == 3
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (rootBackdrop != null) Modifier.layerBackdrop(rootBackdrop) else Modifier)
                        .then(
                            if (needsVideoBackdropSync) {
                                Modifier.drawWithContent {
                                    CouiVideoFrameClock.frameTick
                                    drawContent()
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (hasCustomBg) {
                        CouiStudioBackdropLayer(
                            studio = appearance.studio,
                            isDark = isDark,
                            backdropActive = rootBackdrop != null,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (showDiagnosticsOverlay) {
                        CouiDiagnosticsPage(
                            repository = repository,
                            outerPadding = innerPadding,
                            scrollBehavior = sb0,
                        )
                    } else {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxSize()
                                .imePadding(),
                            userScrollEnabled = appearance.enablePageUserScroll && !sliderDragLock,
                            beyondViewportPageCount = 0,
                            verticalAlignment = Alignment.Top,
                        ) { page ->
                            val pageScroll = scrollBehaviors[page]
                            when (page) {
                                0 -> CouiHomePage(
                                    repository = repository,
                                    outerPadding = innerPadding,
                                    scrollBehavior = pageScroll,
                                    onNavigateTab = { tabIdx ->
                                        scope.launch { pagerState.animateScrollToPage(tabIdx) }
                                    },
                                    onOpenDiagnostics = { showDiagnosticsOverlay = true },
                                )
                                1 -> CouiCameraPage(
                                    repository = repository,
                                    outerPadding = innerPadding,
                                    scrollBehavior = pageScroll,
                                    selectedSegment = cameraSegment,
                                    onSegmentChange = { cameraSegment = it },
                                    onRestartGallery = triggerGalleryRestart,
                                )
                                2 -> CouiGameCubePage(
                                    repository = repository,
                                    outerPadding = innerPadding,
                                    scrollBehavior = pageScroll,
                                    segment = gameCubeSegment,
                                    onSegmentChange = { gameCubeSegment = it },
                                )
                                3 -> CouiOriginPage(
                                    repository = repository,
                                    outerPadding = innerPadding,
                                    scrollBehavior = pageScroll,
                                    segment = originSegment,
                                    onSegmentChange = { originSegment = it },
                                )
                                else -> CouiSettingsPage(
                                    repository = repository,
                                    outerPadding = innerPadding,
                                    scrollBehavior = pageScroll,
                                    onLanguageSelected = onLanguageSelected,
                                )
                            }
                        }
                    }
                }
            }

            CouiSmartSearchOverlay(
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
                        scope.launch { pagerState.animateScrollToPage(dest.tabIndex.coerceIn(0, 4)) }
                    }
                },
            )

            CouiAppUpdateDialog(repository = repository)

            AnimatedVisibility(
                visible = appearance.showFPSMonitor,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                CouiFPSMonitor(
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
private fun CouiBottomNavigation(
    items: List<NavigationItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: LayerBackdrop?,
    customTabBitmaps: Map<Int, ImageBitmap>,
    badgeCounts: Map<Int, Int>,
) {
    val appearance = LocalCouiAppearance.current
    val blurActive = appearance.enableBlur && backdrop != null
    val barColor = if (blurActive) Color.Transparent else COUITheme.colorScheme.background
    val isDark = isCouiDarkTheme()
    val navMode = NavigationBarDisplayMode.entries.getOrElse(appearance.navigationBarMode) {
        NavigationBarDisplayMode.IconAndText
    }

    AnimatedVisibility(
        visible = appearance.showNavigationBar,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        if (!appearance.useFloatingNavigationBar) {
            val tintAlpha = if (isDark) 0.72f else 0.62f
            val baseBarBg = COUITheme.colorScheme.background.opaqueOver(if (isDark) Color.Black else Color.White)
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
                                        BlendColorEntry(color = baseBarBg.copy(alpha = tintAlpha)),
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
                        val showCustomIcon = customBmp != null && navMode != NavigationBarDisplayMode.TextOnly
                        val centerVertically = navMode == NavigationBarDisplayMode.IconOnly ||
                            (navMode == NavigationBarDisplayMode.IconWithSelectedLabel && selectedIndex != index)
                        NavigationBarItem(
                            selected = selectedIndex == index,
                            onClick = { onSelect(index) },
                            icon = if (showCustomIcon) CouiTransparentNavIcon else item.icon,
                            label = item.label,
                            badge = badgeCounts[index],
                            modifier = if (showCustomIcon && customBmp != null) {
                                Modifier.drawCouiNavAvatar(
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
        } else if (appearance.floatingNavigationBarStyle == 1) {
            CouiIosLiquidGlassNavigationBar(
                items = items,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                backdrop = backdrop,
                enableBlur = appearance.enableBlur,
                displayMode = navMode,
                customTabBitmaps = customTabBitmaps,
                badgeCounts = badgeCounts,
            )
        } else {
            val opaqueCard = COUITheme.colorScheme.card.opaqueOver(COUITheme.colorScheme.background)
            FloatingNavigationBar(
                modifier = Modifier,
                materialEffect = blurActive,
                color = if (blurActive) Color.Transparent else opaqueCard,
                cornerRadius = FloatingNavigationBarDefaults.CornerRadius,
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
                        icon = if (customBmp != null) CouiTransparentNavIcon else item.icon,
                        label = item.label,
                        badge = badgeCounts[index],
                        modifier = if (customBmp != null) {
                            Modifier.drawCouiNavAvatar(
                                bitmap = customBmp,
                                iconSize = FloatingNavigationBarDefaults.IconSize,
                                topPadding = FloatingNavigationBarDefaults.IconTopPadding,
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

private val CouiTransparentNavIcon: ImageVector = ImageVector.Builder(
    name = "Z10CouiTransparentNavIcon",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).build()

private fun Modifier.drawCouiNavAvatar(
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

private fun BlendMode.toCouiBlurBlendMode(): BlurBlendMode = when (this) {
    BlendMode.ColorDodge -> BlurBlendMode.ColorDodge
    BlendMode.ColorBurn -> BlurBlendMode.ColorBurn
    BlendMode.Overlay -> BlurBlendMode.Overlay
    BlendMode.Luminosity -> BlurBlendMode.Luminosity
    BlendMode.Softlight -> BlurBlendMode.SoftLight
    BlendMode.Hardlight -> BlurBlendMode.HardLight
    BlendMode.Multiply -> BlurBlendMode.Multiply
    BlendMode.Screen -> BlurBlendMode.Screen
    BlendMode.Plus -> BlurBlendMode.Plus
    BlendMode.Darken -> BlurBlendMode.Darken
    BlendMode.Lighten -> BlurBlendMode.Lighten
    else -> BlurBlendMode.SrcOver
}

private fun MaterialBlurBlendMode.toCouiMaterialBlendMode(): MaterialBlendMode = when (this) {
    MaterialBlurBlendMode.Overlay -> MaterialBlendMode.Overlay
    MaterialBlurBlendMode.ColorDodge -> MaterialBlendMode.ColorDodge
    MaterialBlurBlendMode.GlowOverlay -> MaterialBlendMode.GlowOverlay
    MaterialBlurBlendMode.GlowColorDodge -> MaterialBlendMode.GlowColorDodge
}

private fun Int.toCouiFabPos(): FabPosition = when (this) {
    0 -> FabPosition.Start
    1 -> FabPosition.Center
    2 -> FabPosition.End
    else -> FabPosition.EndOverlay
}
