@file:OptIn(ExperimentalScrollBarApi::class)

package com.z10cam.ui.coui.pages

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.z10cam.core.R as CoreR
import com.z10cam.core.model.OriginSystemConfig
import com.z10cam.core.model.Z10CamConstants
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.core.util.CachedAppEntry
import com.z10cam.core.util.InstalledAppsCache
import com.z10cam.core.util.MediaBackdropStore
import com.z10cam.core.util.RootToolkit
import com.z10cam.ui.coui.CouiActionPill
import com.z10cam.ui.coui.CouiPillChip
import com.z10cam.ui.coui.CouiTextInputField
import com.z10cam.ui.coui.LocalCouiAppearance
import com.z10cam.ui.coui.couiPageNestedScroll
import com.z10cam.ui.coui.studio.CouiAboutPhonePreview
import com.z10cam.ui.coui.studio.CouiLockscreenPreview
import com.z10cam.ui.coui.studio.CouiOriginIslandPreview
import com.z10cam.ui.coui.studio.rememberStudioFileBitmap
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.ScrollBehavior
import io.github.suqi8.coui.kmp.basic.SmallTitle
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.VerticalScrollBar
import io.github.suqi8.coui.kmp.basic.rememberScrollBarAdapter
import io.github.suqi8.coui.kmp.interfaces.ExperimentalScrollBarApi
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference
import io.github.suqi8.coui.kmp.preference.SliderPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
private fun CouiPickerAppIcon(
    packageName: String,
    label: String,
) {
    val context = LocalContext.current
    val bmp by produceState<ImageBitmap?>(
        initialValue = InstalledAppsCache.peekIcon(packageName)?.asImageBitmap(),
        key1 = packageName,
    ) {
        if (value == null) {
            value = InstalledAppsCache.loadIcon(context, packageName)?.asImageBitmap()
        }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp!!,
            contentDescription = label,
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
    } else {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(COUITheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.take(1).uppercase(),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = COUITheme.colorScheme.primary,
            )
        }
    }
}

@Composable
fun CouiOriginPage(
    repository: ConfigRepository,
    outerPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    segment: Int = 0,
    onSegmentChange: (Int) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appearance = LocalCouiAppearance.current
    val ori by repository.originConfig.collectAsState()
    val listState = rememberLazyListState()

    val msgRootOk = stringResource(CoreR.string.toast_root_ok)
    val msgRootFail = stringResource(CoreR.string.toast_root_fail)
    val msgMediaSaved = stringResource(CoreR.string.studio_media_saved)
    val msgMediaFail = stringResource(CoreR.string.studio_media_failed)
    val msgSoftReboot = stringResource(CoreR.string.toast_soft_reboot_needed)
    val notifySoftReboot = { Toast.makeText(context, msgSoftReboot, Toast.LENGTH_LONG).show() }

    var showFlagSecurePicker by remember { mutableStateOf(false) }
    var flagSecureSearch by remember { mutableStateOf("") }
    var flagSecureSelectedOnly by remember { mutableStateOf(false) }
    var showIslandAppsPicker by remember { mutableStateOf(false) }
    var islandAppsTab by remember { mutableIntStateOf(0) } // 0=Music, 1=Downloads, 2=Maps&SuperX
    var islandAppsSearch by remember { mutableStateOf("") }
    var cachedApps by remember { mutableStateOf(InstalledAppsCache.peekCached()) }

    LaunchedEffect(showFlagSecurePicker, showIslandAppsPicker) {
        if (showFlagSecurePicker || showIslandAppsPicker) {
            cachedApps = InstalledAppsCache.getInstalledApps(context)
        }
    }

    val islandWallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) { MediaBackdropStore.importImage(context, uri, "island_bg", 1080) }
            if (saved != null) {
                repository.updateOriginConfig { it.copy(islandExpandedWallpaperFile = saved) }
                Toast.makeText(context, msgMediaSaved, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, msgMediaFail, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) { MediaBackdropStore.importImage(context, uri, "about_banner", 1440) }
            if (saved != null) {
                repository.updateOriginConfig { it.copy(aboutBannerEnabled = true, aboutBannerImageFile = saved) }
                Toast.makeText(context, msgMediaSaved, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, msgMediaFail, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val contentPadding = PaddingValues(
        top = outerPadding.calculateTopPadding() + 10.dp,
        bottom = outerPadding.calculateBottomPadding() + 20.dp,
    )

    val thicknessLabels = listOf(
        stringResource(CoreR.string.ori_level_medium),
        stringResource(CoreR.string.ori_level_thin),
        stringResource(CoreR.string.ori_level_thick),
    )
    val sizeLabels = listOf(
        stringResource(CoreR.string.ori_size_compact),
        stringResource(CoreR.string.ori_size_medium),
        stringResource(CoreR.string.ori_size_large),
    )
    val speedLabels = listOf(
        stringResource(CoreR.string.ori_speed_slow),
        stringResource(CoreR.string.ori_speed_normal),
        stringResource(CoreR.string.ori_speed_fast),
    )
    val capsuleSkinLabels = OriginSystemConfig.ISLAND_CAPSULE_SKIN_RES.map { stringResource(it) }
    val ringStyleLabels = OriginSystemConfig.ISLAND_RING_STYLE_RES.map { stringResource(it) }
    val edgeGlowLabels = OriginSystemConfig.ISLAND_EDGE_GLOW_RES.map { stringResource(it) }
    val spotGlowLabels = OriginSystemConfig.ISLAND_SPOT_GLOW_RES.map { stringResource(it) }
    val milkyStyleLabels = OriginSystemConfig.MILKY_WAVE_STYLE_RES.map { stringResource(it) }
    val milkyColorLabels = OriginSystemConfig.MILKY_WAVE_COLOR_SOURCE_RES.map { stringResource(it) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (appearance.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
                .overScrollVertical()
                .couiPageNestedScroll(scrollBehavior),
            contentPadding = contentPadding,
        ) {
            // 4-Segment Strip (Soft COUI pill spacing)
            item(key = "ori_segments") {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val segs = listOf(
                        0 to CoreR.string.ori_seg_island,
                        1 to CoreR.string.ori_seg_lockscreen,
                        2 to CoreR.string.ori_seg_system,
                        3 to CoreR.string.ori_seg_rom,
                    )
                    items(segs, key = { it.first }) { (idx, titleRes) ->
                        CouiPillChip(
                            label = stringResource(titleRes),
                            selected = segment == idx,
                            onClick = { onSegmentChange(idx) },
                        )
                    }
                }
            }

            when (segment) {
                // ── SEGMENT 0: ORIGIN ISLAND (1:1 NeOrigin + OriTweaks) ──
                0 -> {
                    item(key = "ori_island_preview") {
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            CouiOriginIslandPreview(cfg = ori)
                        }
                    }

                    item(key = "ori_master_presets") {
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_master_title),
                                summary = stringResource(CoreR.string.ori_master_desc),
                                checked = ori.masterEnabled,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(masterEnabled = v) } },
                            )
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CouiActionPill(
                                    label = stringResource(CoreR.string.ori_preset_minimal),
                                    onClick = {
                                        repository.updateOriginConfig { cur ->
                                            cur.copy(
                                                masterEnabled = true,
                                                islandCapsuleSkin = 0,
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
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                CouiActionPill(
                                    label = stringResource(CoreR.string.ori_preset_full),
                                    primary = true,
                                    onClick = {
                                        repository.updateOriginConfig { cur ->
                                            cur.copy(
                                                masterEnabled = true,
                                                islandCapsuleSkin = 1,
                                                islandGlassBlurEnabled = true,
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
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    item(key = "ori_island_visuals") {
                        SmallTitle(text = stringResource(CoreR.string.ori_section_island_visuals))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            OverlayDropdownPreference(
                                title = stringResource(CoreR.string.ori_capsule_skin),
                                summary = stringResource(CoreR.string.ori_capsule_skin_desc),
                                items = capsuleSkinLabels,
                                selectedIndex = ori.islandCapsuleSkin.coerceIn(0, capsuleSkinLabels.lastIndex),
                                onSelectedIndexChange = { idx -> repository.updateOriginConfig { it.copy(islandCapsuleSkin = idx) } },
                            )
                            AnimatedVisibility(visible = ori.islandCapsuleSkin > 0) {
                                Column {
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.ori_glass_blur_title),
                                        summary = stringResource(CoreR.string.ori_glass_blur_desc),
                                        checked = ori.islandGlassBlurEnabled,
                                        onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandGlassBlurEnabled = v) } },
                                    )
                                    HorizontalDivider()
                                    SliderPreference(
                                        title = "${stringResource(CoreR.string.ori_glass_alpha_title)} · ${ori.islandGlassAlpha}%",
                                        value = ori.islandGlassAlpha.toFloat(),
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(islandGlassAlpha = v.roundToInt().coerceIn(20, 95)) } },
                                        valueRange = 20f..95f,
                                    )
                                }
                            }
                            HorizontalDivider()
                            OverlayDropdownPreference(
                                title = stringResource(CoreR.string.ori_ring_style),
                                items = ringStyleLabels,
                                selectedIndex = ori.islandRingStyle.coerceIn(0, ringStyleLabels.lastIndex),
                                onSelectedIndexChange = { idx -> repository.updateOriginConfig { it.copy(islandRingStyle = idx) } },
                            )
                            AnimatedVisibility(visible = ori.islandRingStyle > 0) {
                                Column {
                                    HorizontalDivider()
                                    CouiChipSelectorRow(
                                        label = stringResource(CoreR.string.ori_ring_thickness),
                                        options = thicknessLabels,
                                        selectedIndex = ori.islandRingThickness.coerceIn(0, 2),
                                        onSelect = { idx -> repository.updateOriginConfig { it.copy(islandRingThickness = idx) } },
                                    )
                                }
                            }
                            HorizontalDivider()
                            OverlayDropdownPreference(
                                title = stringResource(CoreR.string.ori_edge_glow_style),
                                items = edgeGlowLabels,
                                selectedIndex = ori.islandEdgeGlowStyle.coerceIn(0, edgeGlowLabels.lastIndex),
                                onSelectedIndexChange = { idx -> repository.updateOriginConfig { it.copy(islandEdgeGlowStyle = idx) } },
                            )
                            AnimatedVisibility(visible = ori.islandEdgeGlowStyle > 0) {
                                Column {
                                    HorizontalDivider()
                                    CouiChipSelectorRow(
                                        label = stringResource(CoreR.string.ori_edge_glow_width),
                                        options = thicknessLabels,
                                        selectedIndex = ori.islandEdgeGlowWidth.coerceIn(0, 2),
                                        onSelect = { idx -> repository.updateOriginConfig { it.copy(islandEdgeGlowWidth = idx) } },
                                    )
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.ori_edge_glow_expanded),
                                        checked = ori.islandEdgeGlowExpanded,
                                        onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandEdgeGlowExpanded = v) } },
                                    )
                                }
                            }
                            HorizontalDivider()
                            OverlayDropdownPreference(
                                title = stringResource(CoreR.string.ori_spot_glow_style),
                                items = spotGlowLabels,
                                selectedIndex = ori.islandSpotGlowStyle.coerceIn(0, spotGlowLabels.lastIndex),
                                onSelectedIndexChange = { idx -> repository.updateOriginConfig { it.copy(islandSpotGlowStyle = idx) } },
                            )
                            AnimatedVisibility(visible = ori.islandSpotGlowStyle > 0) {
                                Column {
                                    HorizontalDivider()
                                    CouiChipSelectorRow(
                                        label = stringResource(CoreR.string.ori_spot_glow_size),
                                        options = sizeLabels,
                                        selectedIndex = ori.islandSpotGlowSize.coerceIn(0, 2),
                                        onSelect = { idx -> repository.updateOriginConfig { it.copy(islandSpotGlowSize = idx) } },
                                    )
                                    HorizontalDivider()
                                    CouiChipSelectorRow(
                                        label = stringResource(CoreR.string.ori_spot_glow_speed),
                                        options = speedLabels,
                                        selectedIndex = ori.islandSpotGlowSpeed.coerceIn(0, 2),
                                        onSelect = { idx -> repository.updateOriginConfig { it.copy(islandSpotGlowSpeed = idx) } },
                                    )
                                    HorizontalDivider()
                                    SliderPreference(
                                        title = "${stringResource(CoreR.string.ori_spot_glow_alpha)} · ${ori.islandSpotGlowAlpha}%",
                                        value = ori.islandSpotGlowAlpha.toFloat(),
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(islandSpotGlowAlpha = v.roundToInt().coerceIn(10, 100)) } },
                                        valueRange = 10f..100f,
                                    )
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.ori_spot_glow_only_music),
                                        checked = ori.islandSpotGlowOnlyMusic,
                                        onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandSpotGlowOnlyMusic = v) } },
                                    )
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.ori_spot_glow_expanded),
                                        checked = ori.islandSpotGlowExpanded,
                                        onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandSpotGlowExpanded = v) } },
                                    )
                                }
                            }
                            HorizontalDivider()
                            val expandedPreviewBmp = rememberStudioFileBitmap(ori.islandExpandedWallpaperFile)
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (expandedPreviewBmp != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(104.dp)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(Color(0xFF07090D)),
                                    ) {
                                        Image(
                                            bitmap = expandedPreviewBmp,
                                            contentDescription = stringResource(CoreR.string.ori_expanded_bg_preview),
                                            contentScale = ContentScale.Crop,
                                            alpha = (ori.islandExpandedBgAlpha / 100f).coerceIn(0.15f, 1f),
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        Text(
                                            text = "${stringResource(CoreR.string.ori_expanded_bg_preview)} · ${ori.islandExpandedBgAlpha}%",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White.copy(alpha = 0.90f),
                                            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
                                        )
                                    }
                                    SliderPreference(
                                        title = stringResource(CoreR.string.ori_expanded_bg_alpha),
                                        value = ori.islandExpandedBgAlpha.toFloat(),
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(islandExpandedBgAlpha = v.roundToInt().coerceIn(15, 100)) } },
                                        valueRange = 15f..100f,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CouiActionPill(
                                        label = stringResource(CoreR.string.ori_expanded_bg),
                                        primary = ori.islandExpandedWallpaperFile.isNotBlank(),
                                        onClick = { islandWallpaperPicker.launch(arrayOf("image/*")) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (ori.islandExpandedWallpaperFile.isNotBlank()) {
                                        CouiActionPill(
                                            label = stringResource(CoreR.string.studio_clear_media),
                                            onClick = { repository.updateOriginConfig { it.copy(islandExpandedWallpaperFile = "") } },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "ori_island_events") {
                        SmallTitle(text = stringResource(CoreR.string.ori_section_island_events))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_download_island),
                                summary = stringResource(CoreR.string.ori_download_island_desc),
                                checked = ori.islandDownloadProgress,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandDownloadProgress = v) } },
                            )
                            AnimatedVisibility(visible = ori.islandDownloadProgress) {
                                Column {
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.ori_download_percent_outside),
                                        checked = ori.islandDownloadPercentOutside,
                                        onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandDownloadPercentOutside = v) } },
                                    )
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.ori_download_speed_pill),
                                        checked = ori.islandDownloadSpeedPill,
                                        onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandDownloadSpeedPill = v) } },
                                    )
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.ori_download_exit_anim),
                                        checked = ori.islandDownloadExitAnim,
                                        onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandDownloadExitAnim = v) } },
                                    )
                                }
                            }
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_superx_noti),
                                summary = stringResource(CoreR.string.ori_superx_noti_desc),
                                checked = ori.islandSuperXNoti,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandSuperXNoti = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_system_events),
                                summary = stringResource(CoreR.string.ori_system_events_desc),
                                checked = ori.islandSystemEvents,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(islandSystemEvents = v) }
                                    notifySoftReboot()
                                },
                            )
                            HorizontalDivider()
                            val autoTxt = stringResource(CoreR.string.ori_island_apps_auto)
                            val musicCount = if (ori.islandMusicAllApps) ori.islandMusicBlacklist.size else ori.islandMusicWhitelist.size
                            val dlCount = if (ori.islandDownloadAllApps) ori.islandDownloadBlacklist.size else ori.islandDownloadWhitelist.size
                            val sxCount = ori.islandSuperXWhitelist.size + ori.islandSuperXBlacklist.size
                            ArrowPreference(
                                title = stringResource(CoreR.string.ori_island_apps_title),
                                summary = stringResource(
                                    CoreR.string.ori_island_apps_summary_fmt,
                                    if (ori.islandMusicAllApps && musicCount == 0) autoTxt else stringResource(CoreR.string.ori_island_apps_custom_fmt, musicCount),
                                    if (ori.islandDownloadAllApps && dlCount == 0) autoTxt else stringResource(CoreR.string.ori_island_apps_custom_fmt, dlCount),
                                    if (sxCount == 0) autoTxt else stringResource(CoreR.string.ori_island_apps_custom_fmt, sxCount),
                                ),
                                onClick = { showIslandAppsPicker = true },
                            )
                        }
                    }

                    item(key = "ori_music_aod") {
                        SmallTitle(text = stringResource(CoreR.string.ori_section_music_aod))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_music_all),
                                summary = stringResource(CoreR.string.ori_music_all_desc),
                                checked = ori.islandMusicAllApps,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandMusicAllApps = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_music_lockscreen),
                                summary = stringResource(CoreR.string.ori_music_lockscreen_desc),
                                checked = ori.islandAllowLockscreenMusic,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandAllowLockscreenMusic = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_hide_dupe_noti),
                                summary = stringResource(CoreR.string.ori_hide_dupe_noti_desc),
                                checked = ori.islandHideDuplicateMusicNoti,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandHideDuplicateMusicNoti = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_cover_flip),
                                summary = stringResource(CoreR.string.ori_cover_flip_desc),
                                checked = ori.islandMusicCoverFlip3d,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandMusicCoverFlip3d = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_aod_cover),
                                summary = stringResource(CoreR.string.ori_aod_cover_desc),
                                checked = ori.islandAodAlbumArt,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandAodAlbumArt = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_live_lyrics_title),
                                summary = stringResource(CoreR.string.ori_live_lyrics_desc),
                                checked = ori.islandLiveLyricsEnabled,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(islandLiveLyricsEnabled = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_custom_haptic_title),
                                summary = stringResource(CoreR.string.ori_custom_haptic_desc),
                                checked = ori.customHapticEnabled,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(customHapticEnabled = v) } },
                            )
                            HorizontalDivider()
                            OverlayDropdownPreference(
                                title = stringResource(CoreR.string.ori_island_spring_title),
                                summary = stringResource(CoreR.string.ori_island_spring_desc),
                                items = listOf(
                                    stringResource(CoreR.string.ori_spring_0),
                                    stringResource(CoreR.string.ori_spring_1),
                                    stringResource(CoreR.string.ori_spring_2),
                                    stringResource(CoreR.string.ori_spring_3),
                                ),
                                selectedIndex = ori.islandSpringPreset.coerceIn(0, 3),
                                onSelectedIndexChange = { idx -> repository.updateOriginConfig { it.copy(islandSpringPreset = idx) } },
                            )
                            HorizontalDivider()
                            CouiIslandLyricsSpringPreview(
                                liveLyrics = ori.islandLiveLyricsEnabled,
                                springPreset = ori.islandSpringPreset,
                                hapticEnabled = ori.customHapticEnabled,
                            )
                        }
                    }
                }

                // ── SEGMENT 1: LOCKSCREEN (1:1 MilkyWave + 1:1 Perspective) ──
                1 -> {
                    item(key = "ori_lock_preview") {
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            CouiLockscreenPreview(cfg = ori)
                        }
                    }

                    item(key = "ori_milky_controls") {
                        SmallTitle(text = stringResource(CoreR.string.ori_section_milkywave))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_milky_enable),
                                summary = stringResource(CoreR.string.ori_milky_enable_desc),
                                checked = ori.milkyWaveEnabled,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(milkyWaveEnabled = v) } },
                            )
                            AnimatedVisibility(visible = ori.milkyWaveEnabled) {
                                Column {
                                    HorizontalDivider()
                                    OverlayDropdownPreference(
                                        title = stringResource(CoreR.string.ori_milky_style),
                                        items = milkyStyleLabels,
                                        selectedIndex = ori.milkyWaveStyle.coerceIn(0, milkyStyleLabels.lastIndex),
                                        onSelectedIndexChange = { idx -> repository.updateOriginConfig { it.copy(milkyWaveStyle = idx) } },
                                    )
                                    HorizontalDivider()
                                    OverlayDropdownPreference(
                                        title = stringResource(CoreR.string.ori_milky_color_mode),
                                        items = milkyColorLabels,
                                        selectedIndex = ori.milkyWaveColorSource.coerceIn(0, milkyColorLabels.lastIndex),
                                        onSelectedIndexChange = { idx -> repository.updateOriginConfig { it.copy(milkyWaveColorSource = idx) } },
                                    )
                                    if (ori.milkyWaveColorSource == 2) {
                                        HorizontalDivider()
                                        LazyRow(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            val swatches = listOf(
                                                0xFF6750A4L, 0xFF38BDF8L, 0xFFA855F7L, 0xFFFF2E93L,
                                                0xFF00F5A0L, 0xFFFFB703L, 0xFFFFFFFFL,
                                            )
                                            items(swatches) { argb ->
                                                val sel = ori.milkyWaveCustomColorArgb == argb
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(argb.toInt()))
                                                        .border(if (sel) 2.5.dp else 1.dp, if (sel) COUITheme.colorScheme.primary else Color.Gray, CircleShape)
                                                        .clickable { repository.updateOriginConfig { it.copy(milkyWaveCustomColorArgb = argb) } },
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider()
                                    SliderPreference(
                                        title = "${stringResource(CoreR.string.ori_milky_height)} · ${ori.milkyWaveHeightPct}%",
                                        value = ori.milkyWaveHeightPct.toFloat(),
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(milkyWaveHeightPct = v.roundToInt().coerceIn(10, 60)) } },
                                        valueRange = 10f..60f,
                                    )
                                    HorizontalDivider()
                                    SliderPreference(
                                        title = "${stringResource(CoreR.string.ori_milky_sens)} · ${ori.milkyWaveGainPct}%",
                                        value = ori.milkyWaveGainPct.toFloat(),
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(milkyWaveGainPct = v.roundToInt().coerceIn(30, 300)) } },
                                        valueRange = 30f..300f,
                                    )
                                    HorizontalDivider()
                                    SliderPreference(
                                        title = "${stringResource(CoreR.string.ori_milky_alpha)} · ${ori.milkyWaveAlphaPct}%",
                                        value = ori.milkyWaveAlphaPct.toFloat(),
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(milkyWaveAlphaPct = v.roundToInt().coerceIn(10, 100)) } },
                                        valueRange = 10f..100f,
                                    )
                                    HorizontalDivider()
                                    SliderPreference(
                                        title = "${stringResource(CoreR.string.ori_milky_bars)} · ${ori.milkyWaveBars}",
                                        value = ori.milkyWaveBars.toFloat(),
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(milkyWaveBars = v.roundToInt().coerceIn(8, 64)) } },
                                        valueRange = 8f..64f,
                                    )
                                }
                            }
                        }
                    }

                    item(key = "ori_persp_controls") {
                        SmallTitle(text = stringResource(CoreR.string.ori_section_perspective))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_persp_enable),
                                summary = stringResource(CoreR.string.ori_persp_enable_desc),
                                checked = ori.perspectiveEnabled,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(perspectiveEnabled = v) } },
                            )
                            AnimatedVisibility(visible = ori.perspectiveEnabled) {
                                Column {
                                    HorizontalDivider()
                                    SliderPreference(
                                        title = "${stringResource(CoreR.string.ori_persp_tilt)} · ${ori.perspectiveMaxTiltDeg.roundToInt()}°",
                                        value = ori.perspectiveMaxTiltDeg,
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(perspectiveMaxTiltDeg = v.coerceIn(2f, 12f)) } },
                                        valueRange = 2f..12f,
                                    )
                                    HorizontalDivider()
                                    SliderPreference(
                                        title = "${stringResource(CoreR.string.ori_persp_gain)} · ${(ori.perspectiveGain * 100f).roundToInt()}%",
                                        value = ori.perspectiveGain,
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(perspectiveGain = v.coerceIn(0.15f, 0.8f)) } },
                                        valueRange = 0.15f..0.8f,
                                    )
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.ori_persp_blur),
                                        checked = ori.perspectiveDepthBlur,
                                        onCheckedChange = { v -> repository.updateOriginConfig { it.copy(perspectiveDepthBlur = v) } },
                                    )
                                }
                            }
                        }
                    }
                }

                // ── SEGMENT 2: SYSTEM, POWERMENU++, ABOUTPHONE & GOOGLE CTS ──
                2 -> {
                    item(key = "ori_sys_launcher_power") {
                        SmallTitle(text = stringResource(CoreR.string.ori_section_launcher_power))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_instant_drawer),
                                summary = stringResource(CoreR.string.ori_instant_drawer_desc),
                                checked = ori.instantAppDrawerEnabled,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(instantAppDrawerEnabled = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_power_menu),
                                summary = stringResource(CoreR.string.ori_power_menu_desc),
                                checked = ori.powerMenuSoftRebootEnabled,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(powerMenuSoftRebootEnabled = v) }
                                    notifySoftReboot()
                                },
                            )
                            if (ori.powerMenuSoftRebootEnabled) {
                                HorizontalDivider()
                                OverlayDropdownPreference(
                                    title = stringResource(CoreR.string.ori_power_mode),
                                    items = listOf(
                                        stringResource(CoreR.string.ori_power_mode_4th),
                                        stringResource(CoreR.string.ori_power_mode_below),
                                        stringResource(CoreR.string.ori_power_mode_longpress),
                                    ),
                                    selectedIndex = ori.powerMenuSoftRebootMode.coerceIn(0, 2),
                                    onSelectedIndexChange = { idx -> repository.updateOriginConfig { it.copy(powerMenuSoftRebootMode = idx) } },
                                )
                            }
                        }
                    }

                    item(key = "ori_sys_cts") {
                        SmallTitle(text = stringResource(CoreR.string.ori_section_cts))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_cts_enable),
                                summary = stringResource(CoreR.string.ori_cts_enable_desc),
                                checked = ori.circleToSearchEnabled,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(circleToSearchEnabled = v) }
                                    notifySoftReboot()
                                },
                            )
                            AnimatedVisibility(visible = ori.circleToSearchEnabled) {
                                Column {
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.ori_cts_gesture_hold),
                                        summary = stringResource(CoreR.string.ori_cts_gesture_hold_desc),
                                        checked = ori.circleToSearchGestureHold,
                                        onCheckedChange = { v -> repository.updateOriginConfig { it.copy(circleToSearchGestureHold = v) } },
                                    )
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.ori_cts_home_hold),
                                        summary = stringResource(CoreR.string.ori_cts_home_hold_desc),
                                        checked = ori.circleToSearchHomeHold,
                                        onCheckedChange = { v -> repository.updateOriginConfig { it.copy(circleToSearchHomeHold = v) } },
                                    )
                                }
                            }
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_live_translate),
                                summary = stringResource(CoreR.string.ori_live_translate_desc),
                                checked = ori.googleLiveTranslateUnlock,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(googleLiveTranslateUnlock = v) } },
                            )
                            HorizontalDivider()
                            ArrowPreference(
                                title = stringResource(CoreR.string.ori_test_cts),
                                summary = stringResource(CoreR.string.ori_test_cts_desc),
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Z10CamConstants.ACTION_TRIGGER_CTS)
                                            .setPackage(Z10CamConstants.SYSTEMUI_PACKAGE)
                                        context.sendBroadcast(intent)
                                    }
                                },
                            )
                        }
                    }

                    item(key = "ori_fcm_push_fix") {
                        SmallTitle(text = stringResource(CoreR.string.ori_section_cn_noti))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_fcm_fix_title),
                                summary = stringResource(CoreR.string.ori_fcm_fix_desc),
                                checked = ori.fcmPushFixEnabled,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(fcmPushFixEnabled = v) }
                                    notifySoftReboot()
                                },
                            )
                            AnimatedVisibility(visible = ori.fcmPushFixEnabled) {
                                Column {
                                    HorizontalDivider()
                                    ArrowPreference(
                                        title = stringResource(CoreR.string.ori_fcm_restart_pem),
                                        summary = stringResource(CoreR.string.ori_fcm_restart_pem_desc),
                                        onClick = {
                                            scope.launch {
                                                val ok = RootToolkit.restartPem().ok
                                                Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    )
                                }
                            }
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_badge_unlock_title),
                                summary = stringResource(CoreR.string.ori_badge_unlock_desc),
                                checked = ori.unlockAllAppBadges,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(unlockAllAppBadges = v) }
                                    notifySoftReboot()
                                },
                            )
                        }
                    }

                    item(key = "ori_about_phone") {
                        SmallTitle(text = stringResource(CoreR.string.ori_section_about_phone))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            CouiAboutPhonePreview(cfg = ori)
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_about_banner),
                                summary = stringResource(CoreR.string.ori_about_banner_desc),
                                checked = ori.aboutBannerEnabled,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(aboutBannerEnabled = v) } },
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CouiActionPill(
                                    label = stringResource(CoreR.string.studio_pick_image),
                                    primary = ori.aboutBannerImageFile.isNotBlank(),
                                    onClick = { bannerPicker.launch(arrayOf("image/*")) },
                                    modifier = Modifier.weight(1f),
                                )
                                if (ori.aboutBannerImageFile.isNotBlank()) {
                                    CouiActionPill(
                                        label = stringResource(CoreR.string.studio_clear_media),
                                        onClick = { repository.updateOriginConfig { it.copy(aboutBannerEnabled = false, aboutBannerImageFile = "") } },
                                    )
                                }
                            }
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.ori_about_spoof),
                                summary = stringResource(CoreR.string.ori_about_spoof_desc),
                                checked = ori.aboutSpecSpoofEnabled,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(aboutSpecSpoofEnabled = v) } },
                            )
                            AnimatedVisibility(visible = ori.aboutSpecSpoofEnabled) {
                                val keepStockHint = stringResource(CoreR.string.ori_spoof_keep_stock)
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CouiTextInputField(
                                        value = ori.spoofDeviceModel,
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(spoofDeviceModel = v) } },
                                        label = stringResource(CoreR.string.ori_spoof_model),
                                        placeholder = keepStockHint,
                                    )
                                    CouiTextInputField(
                                        value = ori.spoofDeviceName,
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(spoofDeviceName = v) } },
                                        label = stringResource(CoreR.string.ori_spoof_device_name),
                                        placeholder = keepStockHint,
                                    )
                                    CouiTextInputField(
                                        value = ori.spoofProcessor,
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(spoofProcessor = v) } },
                                        label = stringResource(CoreR.string.ori_spoof_cpu),
                                        placeholder = keepStockHint,
                                    )
                                    CouiTextInputField(
                                        value = ori.spoofStorage,
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(spoofStorage = v) } },
                                        label = stringResource(CoreR.string.ori_spoof_storage),
                                        placeholder = keepStockHint,
                                    )
                                    CouiTextInputField(
                                        value = ori.spoofRam,
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(spoofRam = v) } },
                                        label = stringResource(CoreR.string.ori_spoof_ram),
                                        placeholder = keepStockHint,
                                    )
                                    CouiTextInputField(
                                        value = ori.spoofStorageCompress,
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(spoofStorageCompress = v) } },
                                        label = stringResource(CoreR.string.ori_spoof_storage_compress),
                                        placeholder = keepStockHint,
                                    )
                                    CouiTextInputField(
                                        value = ori.spoofSecondaryChip,
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(spoofSecondaryChip = v) } },
                                        label = stringResource(CoreR.string.ori_spoof_chip),
                                        placeholder = keepStockHint,
                                    )
                                    CouiTextInputField(
                                        value = ori.spoofBattery,
                                        onValueChange = { v -> repository.updateOriginConfig { it.copy(spoofBattery = v) } },
                                        label = stringResource(CoreR.string.ori_spoof_battery),
                                        placeholder = keepStockHint,
                                    )
                                    CouiActionPill(
                                        label = stringResource(CoreR.string.action_restart_settings),
                                        onClick = {
                                            scope.launch {
                                                val ok = RootToolkit.restartSettings().ok
                                                Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }

                // ── SEGMENT 3: VERIFIED PD2453 ROM UNLOCKS (4 Native-Settings-Style Groups) ──
                else -> {
                    // Group 1: Multi-Window & Floating Apps
                    item(key = "rom_freeform_group") {
                        SmallTitle(text = stringResource(CoreR.string.rom_sec_freeform))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_freeform_unlock),
                                summary = stringResource(CoreR.string.rom_freeform_unlock_desc),
                                checked = ori.multiFloatingWindowsEnabled,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(multiFloatingWindowsEnabled = v) }
                                    notifySoftReboot()
                                },
                            )
                            AnimatedVisibility(visible = ori.multiFloatingWindowsEnabled) {
                                Column {
                                    HorizontalDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stringResource(CoreR.string.rom_freeform_max_count),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = COUITheme.colorScheme.labelPrimary,
                                        )
                                        Text(
                                            text = stringResource(CoreR.string.rom_freeform_max_count_fmt, ori.maxFloatingWindows.coerceIn(2, 10)),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = COUITheme.colorScheme.primary,
                                        )
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(bottom = 12.dp),
                                    ) {
                                        items(listOf(2, 3, 4, 5, 6, 8, 10)) { count ->
                                            CouiPillChip(
                                                label = "$count",
                                                selected = ori.maxFloatingWindows == count,
                                                onClick = {
                                                    repository.updateOriginConfig { it.copy(maxFloatingWindows = count) }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_universal_multiwindow),
                                summary = stringResource(CoreR.string.rom_universal_multiwindow_desc),
                                checked = ori.universalMultiWindowUnlock,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(universalMultiWindowUnlock = v) }
                                    notifySoftReboot()
                                },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_audio_multi_focus),
                                summary = stringResource(CoreR.string.rom_audio_multi_focus_desc),
                                checked = ori.audioMultiFocusFloating,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(audioMultiFocusFloating = v) }
                                    notifySoftReboot()
                                },
                            )
                            HorizontalDivider()
                            ArrowPreference(
                                title = stringResource(CoreR.string.action_soft_reboot),
                                summary = stringResource(CoreR.string.rom_freeform_reboot_hint),
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.softReboot().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                    }

                    // Group 2: Audio, Dual Speakers & Sound Recorder
                    item(key = "rom_audio_speaker_group") {
                        val speakerProfiles = listOf(
                            stringResource(CoreR.string.rom_speaker_prof_smart),
                            stringResource(CoreR.string.rom_speaker_prof_movie),
                            stringResource(CoreR.string.rom_speaker_prof_game),
                            stringResource(CoreR.string.rom_speaker_prof_music),
                            stringResource(CoreR.string.rom_speaker_prof_master),
                        )
                        val dspPresets = listOf(
                            stringResource(CoreR.string.rom_speaker_eq_off),
                            stringResource(CoreR.string.rom_speaker_eq_bass),
                            stringResource(CoreR.string.rom_speaker_eq_surround),
                            stringResource(CoreR.string.rom_speaker_eq_vocal),
                            stringResource(CoreR.string.rom_speaker_eq_gaming),
                        )
                        val msgSpeakerApplied = stringResource(CoreR.string.toast_speaker_dsp_applied)

                        SmallTitle(text = stringResource(CoreR.string.rom_sec_audio_speaker))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_speaker_buff),
                                summary = stringResource(CoreR.string.rom_speaker_buff_desc),
                                checked = ori.audioSpeakerBuffEnabled,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(audioSpeakerBuffEnabled = v) }
                                    scope.launch {
                                        val next = repository.originConfig.value
                                        RootToolkit.applySpeakerStereoDsp(v, next.speakerVafxIdx())
                                    }
                                },
                            )
                            AnimatedVisibility(visible = ori.audioSpeakerBuffEnabled) {
                                Column {
                                    HorizontalDivider()
                                    Text(
                                        text = stringResource(CoreR.string.rom_speaker_profile),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = COUITheme.colorScheme.labelPrimary,
                                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp),
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(bottom = 12.dp),
                                    ) {
                                        items(speakerProfiles.indices.toList()) { idx ->
                                            CouiPillChip(
                                                label = speakerProfiles[idx],
                                                selected = ori.audioSpeakerProfile == idx,
                                                onClick = {
                                                    repository.updateOriginConfig { it.copy(audioSpeakerProfile = idx) }
                                                    scope.launch {
                                                        val next = repository.originConfig.value
                                                        RootToolkit.applySpeakerStereoDsp(true, next.speakerVafxIdx())
                                                        Toast.makeText(context, msgSpeakerApplied, Toast.LENGTH_SHORT).show()
                                                    }
                                                },
                                            )
                                        }
                                    }
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.rom_speaker_crosstalk),
                                        summary = stringResource(CoreR.string.rom_speaker_crosstalk_desc),
                                        checked = ori.audioSpeakerCrossTalkSurround,
                                        onCheckedChange = { v ->
                                            repository.updateOriginConfig { it.copy(audioSpeakerCrossTalkSurround = v) }
                                        },
                                    )
                                    HorizontalDivider()
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.rom_speaker_boost),
                                        summary = stringResource(CoreR.string.rom_speaker_boost_desc),
                                        checked = ori.audioSpeakerBoostUnlock,
                                        onCheckedChange = { v ->
                                            repository.updateOriginConfig { it.copy(audioSpeakerBoostUnlock = v) }
                                        },
                                    )
                                    HorizontalDivider()
                                    Text(
                                        text = stringResource(CoreR.string.rom_speaker_eq_preset),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = COUITheme.colorScheme.labelPrimary,
                                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp),
                                    )
                                    Text(
                                        text = stringResource(CoreR.string.rom_speaker_eq_desc),
                                        fontSize = 11.sp,
                                        color = COUITheme.colorScheme.labelSecondary,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                                    ) {
                                        items(dspPresets.indices.toList()) { idx ->
                                            CouiPillChip(
                                                label = dspPresets[idx],
                                                selected = ori.audioSpeakerDspPreset == idx,
                                                onClick = {
                                                    repository.updateOriginConfig { it.copy(audioSpeakerDspPreset = idx) }
                                                },
                                            )
                                        }
                                    }
                                    HorizontalDivider()
                                    ArrowPreference(
                                        title = stringResource(CoreR.string.action_open_vivo_speaker_panel),
                                        summary = stringResource(CoreR.string.action_open_vivo_speaker_panel_desc),
                                        onClick = {
                                            RootToolkit.openVivoSpeakerSettings(context)
                                        },
                                    )
                                }
                            }
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_audio_spatial_eq),
                                summary = stringResource(CoreR.string.rom_audio_spatial_eq_desc),
                                checked = ori.audioUniversalSpatialEq,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(audioUniversalSpatialEq = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_audio_bt_noresample),
                                summary = stringResource(CoreR.string.rom_audio_bt_noresample_desc),
                                checked = ori.audioBtNoResample,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(audioBtNoResample = v) }
                                    notifySoftReboot()
                                },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_safe_media_vol),
                                summary = stringResource(CoreR.string.rom_safe_media_vol_desc),
                                checked = ori.disableSafeMediaVolume,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(disableSafeMediaVolume = v) }
                                    notifySoftReboot()
                                },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_recorder_voip_ai),
                                summary = stringResource(CoreR.string.rom_recorder_voip_ai_desc),
                                checked = ori.recorderVoipAndAiUnlock,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(recorderVoipAndAiUnlock = v) } },
                            )
                            HorizontalDivider()
                            ArrowPreference(
                                title = stringResource(CoreR.string.action_restart_audio_recorder),
                                summary = stringResource(CoreR.string.rom_audio_recorder_pkgs),
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.restartAudioAndRecorder().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                    }

                    // Group 3: OriginOS Launcher
                    item(key = "rom_launcher_group") {
                        SmallTitle(text = stringResource(CoreR.string.rom_sec_launcher))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_launcher_blur),
                                summary = stringResource(CoreR.string.rom_launcher_blur_desc),
                                checked = ori.launcherAppLaunchBlur,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(launcherAppLaunchBlur = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_launcher_anims),
                                summary = stringResource(CoreR.string.rom_launcher_anims_desc),
                                checked = ori.launcherFlagshipAnims,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(launcherFlagshipAnims = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_launcher_widgets),
                                summary = stringResource(CoreR.string.rom_launcher_widgets_desc),
                                checked = ori.launcherUnlimitedWidgets,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(launcherUnlimitedWidgets = v) } },
                            )
                            HorizontalDivider()
                            OverlayDropdownPreference(
                                title = stringResource(CoreR.string.rom_anim_preset_title),
                                summary = stringResource(CoreR.string.rom_anim_preset_desc),
                                items = listOf(
                                    stringResource(CoreR.string.rom_anim_preset_0),
                                    stringResource(CoreR.string.rom_anim_preset_1),
                                    stringResource(CoreR.string.rom_anim_preset_2),
                                    stringResource(CoreR.string.rom_anim_preset_3),
                                ),
                                selectedIndex = ori.launcherAnimPreset.coerceIn(0, 3),
                                onSelectedIndexChange = { idx -> repository.updateOriginConfig { it.copy(launcherAnimPreset = idx) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_anti_thermal_title),
                                summary = stringResource(CoreR.string.rom_anti_thermal_desc),
                                checked = ori.launcherAntiThermalThrottle,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(launcherAntiThermalThrottle = v) } },
                            )
                            HorizontalDivider()
                            CouiAppAnimPresetPreview(
                                preset = ori.launcherAnimPreset,
                                antiThermal = ori.launcherAntiThermalThrottle,
                            )
                            HorizontalDivider()
                            ArrowPreference(
                                title = stringResource(CoreR.string.action_restart_launcher),
                                summary = Z10CamConstants.LAUNCHER_PACKAGE,
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.restartLauncher().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                    }

                    // Group 3: Q1 Display & Video Editor
                    item(key = "rom_videoeditor_group") {
                        SmallTitle(text = stringResource(CoreR.string.rom_sec_display_video))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_q1_video_all_apps),
                                summary = stringResource(CoreR.string.rom_q1_video_all_apps_desc),
                                checked = ori.q1VideoEnhanceAllApps,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(q1VideoEnhanceAllApps = v) }
                                    notifySoftReboot()
                                },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_ve_4k60_hdr),
                                summary = stringResource(CoreR.string.rom_ve_4k60_hdr_desc),
                                checked = ori.videoEditor4k60Hdr,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(videoEditor4k60Hdr = v) } },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_ve_pro_local),
                                summary = stringResource(CoreR.string.rom_ve_pro_local_desc),
                                checked = ori.videoEditorProLocalEffects,
                                onCheckedChange = { v -> repository.updateOriginConfig { it.copy(videoEditorProLocalEffects = v) } },
                            )
                            HorizontalDivider()
                            ArrowPreference(
                                title = stringResource(CoreR.string.action_restart_videoeditor),
                                summary = Z10CamConstants.VIDEO_EDITOR_PACKAGE,
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.restartVideoEditor().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                    }

                    // Group 5: Privacy & System Permissions
                    item(key = "rom_security_system_group") {
                        val wlCount = ori.flagSecureWhitelistPackages.size
                        SmallTitle(text = stringResource(CoreR.string.rom_sec_security_system))
                        Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_bypass_restricted_settings),
                                summary = stringResource(CoreR.string.rom_bypass_restricted_settings_desc),
                                checked = ori.bypassRestrictedSettings,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(bypassRestrictedSettings = v) }
                                    notifySoftReboot()
                                },
                            )
                            HorizontalDivider()
                            SwitchPreference(
                                title = stringResource(CoreR.string.rom_flag_secure_whitelist),
                                summary = stringResource(CoreR.string.rom_flag_secure_whitelist_desc),
                                checked = ori.disableFlagSecure,
                                onCheckedChange = { v ->
                                    repository.updateOriginConfig { it.copy(disableFlagSecure = v) }
                                    notifySoftReboot()
                                },
                            )
                            AnimatedVisibility(visible = ori.disableFlagSecure) {
                                Column {
                                    HorizontalDivider()
                                    ArrowPreference(
                                        title = stringResource(CoreR.string.rom_flag_secure_pick_apps),
                                        summary = if (wlCount == 0) {
                                            stringResource(CoreR.string.rom_flag_secure_none_selected)
                                        } else {
                                            stringResource(CoreR.string.rom_flag_secure_selected_fmt, wlCount)
                                        },
                                        onClick = { showFlagSecurePicker = true },
                                    )
                                }
                            }
                            HorizontalDivider()
                            ArrowPreference(
                                title = stringResource(CoreR.string.action_restart_settings),
                                summary = Z10CamConstants.SETTINGS_PACKAGE,
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.restartSettings().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        VerticalScrollBar(
            adapter = rememberScrollBarAdapter(listState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            trackPadding = contentPadding,
        )
    }

    if (showFlagSecurePicker) {
        val query = flagSecureSearch.trim().lowercase()
        val selectedSet = ori.flagSecureWhitelistPackages
        val filtered = remember(cachedApps, query, flagSecureSelectedOnly, selectedSet) {
            cachedApps
                .filter { app ->
                    (app.isLaunchable || app.packageName in selectedSet) &&
                        (!flagSecureSelectedOnly || app.packageName in selectedSet) &&
                        (query.isEmpty() || app.label.lowercase().contains(query) || app.packageName.lowercase().contains(query))
                }
                .sortedWith(
                    compareByDescending<CachedAppEntry> { it.packageName in selectedSet }
                        .thenBy { it.label.lowercase() },
                )
        }
        OverlayDialog(
            show = true,
            title = stringResource(CoreR.string.rom_flag_secure_dialog_title),
            summary = stringResource(CoreR.string.rom_flag_secure_dialog_desc),
            onDismissRequest = { showFlagSecurePicker = false },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CouiTextInputField(
                        value = flagSecureSearch,
                        onValueChange = { flagSecureSearch = it },
                        placeholder = stringResource(CoreR.string.gc_apps_search_hint),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CouiPillChip(
                            label = "${stringResource(CoreR.string.gc_apps_all)} (${cachedApps.size})",
                            selected = !flagSecureSelectedOnly,
                            onClick = { flagSecureSelectedOnly = false },
                        )
                        CouiPillChip(
                            label = "${stringResource(CoreR.string.rom_flag_secure_filter_selected)} (${selectedSet.size})",
                            selected = flagSecureSelectedOnly,
                            onClick = { flagSecureSelectedOnly = true },
                        )
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            val isSelected = app.packageName in selectedSet
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) COUITheme.colorScheme.primary.copy(alpha = 0.14f)
                                        else Color.Transparent,
                                    )
                                    .clickable {
                                        repository.updateOriginConfig { cur ->
                                            val next = cur.flagSecureWhitelistPackages.toMutableSet()
                                            if (isSelected) next.remove(app.packageName) else next.add(app.packageName)
                                            cur.copy(flagSecureWhitelistPackages = next)
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CouiPickerAppIcon(packageName = app.packageName, label = app.label)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = COUITheme.colorScheme.labelPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = app.packageName,
                                        fontSize = 10.sp,
                                        color = COUITheme.colorScheme.labelSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) COUITheme.colorScheme.primary
                                            else COUITheme.colorScheme.labelSecondary.copy(alpha = 0.2f),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Text(
                                            text = "✓",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    DialogButtonBar(
                        negative = DialogButtonBarAction(
                            text = stringResource(CoreR.string.rom_flag_secure_clear_all),
                            onClick = {
                                repository.updateOriginConfig { it.copy(flagSecureWhitelistPackages = emptySet()) }
                            },
                        ),
                        positive = DialogButtonBarAction(
                            text = stringResource(CoreR.string.btn_confirm),
                            onClick = { showFlagSecurePicker = false },
                        ),
                    )
                }
            },
        )
    }

    if (showIslandAppsPicker) {
        val query = islandAppsSearch.trim().lowercase()
        val activeWl = when (islandAppsTab) {
            0 -> ori.islandMusicWhitelist
            1 -> ori.islandDownloadWhitelist
            else -> ori.islandSuperXWhitelist
        }
        val activeBl = when (islandAppsTab) {
            0 -> ori.islandMusicBlacklist
            1 -> ori.islandDownloadBlacklist
            else -> ori.islandSuperXBlacklist
        }
        val isAutoAll = when (islandAppsTab) {
            0 -> ori.islandMusicAllApps
            1 -> ori.islandDownloadAllApps
            else -> true
        }
        val filteredIslandApps = remember(cachedApps, query, activeWl, activeBl) {
            cachedApps
                .filter { app ->
                    (app.isLaunchable || app.packageName in activeWl || app.packageName in activeBl) &&
                        (query.isEmpty() || app.label.lowercase().contains(query) || app.packageName.lowercase().contains(query))
                }
                .sortedWith(
                    compareByDescending<CachedAppEntry> { it.packageName in activeBl || it.packageName in activeWl }
                        .thenBy { it.label.lowercase() },
                )
        }
        val hintText = when {
            islandAppsTab == 2 -> stringResource(CoreR.string.ori_island_hint_superx)
            isAutoAll -> stringResource(CoreR.string.ori_island_hint_blacklist)
            else -> stringResource(CoreR.string.ori_island_hint_whitelist)
        }
        OverlayDialog(
            show = true,
            title = stringResource(CoreR.string.ori_island_apps_title),
            summary = hintText,
            onDismissRequest = { showIslandAppsPicker = false },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            CouiPillChip(
                                label = stringResource(CoreR.string.ori_island_tab_music),
                                selected = islandAppsTab == 0,
                                onClick = { islandAppsTab = 0 },
                            )
                        }
                        item {
                            CouiPillChip(
                                label = stringResource(CoreR.string.ori_island_tab_download),
                                selected = islandAppsTab == 1,
                                onClick = { islandAppsTab = 1 },
                            )
                        }
                        item {
                            CouiPillChip(
                                label = stringResource(CoreR.string.ori_island_tab_superx),
                                selected = islandAppsTab == 2,
                                onClick = { islandAppsTab = 2 },
                            )
                        }
                    }
                    if (islandAppsTab != 2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CouiPillChip(
                                label = stringResource(CoreR.string.ori_island_mode_all),
                                selected = isAutoAll,
                                onClick = {
                                    repository.updateOriginConfig { cur ->
                                        if (islandAppsTab == 0) cur.copy(islandMusicAllApps = true)
                                        else cur.copy(islandDownloadAllApps = true)
                                    }
                                },
                            )
                            CouiPillChip(
                                label = stringResource(CoreR.string.ori_island_mode_selected),
                                selected = !isAutoAll,
                                onClick = {
                                    repository.updateOriginConfig { cur ->
                                        if (islandAppsTab == 0) cur.copy(islandMusicAllApps = false)
                                        else cur.copy(islandDownloadAllApps = false)
                                    }
                                },
                            )
                        }
                    }
                    CouiTextInputField(
                        value = islandAppsSearch,
                        onValueChange = { islandAppsSearch = it },
                        placeholder = stringResource(CoreR.string.gc_apps_search_hint),
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(filteredIslandApps, key = { "isl_${islandAppsTab}_${it.packageName}" }) { app ->
                            val isBlocked = app.packageName in activeBl
                            val isAllowed = app.packageName in activeWl
                            val rowBg = when {
                                isBlocked -> Color(0xFFE53935).copy(alpha = 0.14f)
                                isAllowed -> COUITheme.colorScheme.primary.copy(alpha = 0.14f)
                                else -> Color.Transparent
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(rowBg)
                                    .clickable {
                                        repository.updateOriginConfig { cur ->
                                            val pkg = app.packageName
                                            when (islandAppsTab) {
                                                0 -> if (cur.islandMusicAllApps) {
                                                    val next = cur.islandMusicBlacklist.toMutableSet()
                                                    if (!next.remove(pkg)) next.add(pkg)
                                                    cur.copy(islandMusicBlacklist = next)
                                                } else {
                                                    val next = cur.islandMusicWhitelist.toMutableSet()
                                                    if (!next.remove(pkg)) next.add(pkg)
                                                    cur.copy(islandMusicWhitelist = next)
                                                }
                                                1 -> if (cur.islandDownloadAllApps) {
                                                    val next = cur.islandDownloadBlacklist.toMutableSet()
                                                    if (!next.remove(pkg)) next.add(pkg)
                                                    cur.copy(islandDownloadBlacklist = next)
                                                } else {
                                                    val next = cur.islandDownloadWhitelist.toMutableSet()
                                                    if (!next.remove(pkg)) next.add(pkg)
                                                    cur.copy(islandDownloadWhitelist = next)
                                                }
                                                else -> {
                                                    val wl = cur.islandSuperXWhitelist.toMutableSet()
                                                    val bl = cur.islandSuperXBlacklist.toMutableSet()
                                                    when {
                                                        pkg in wl -> { wl.remove(pkg); bl.add(pkg) }
                                                        pkg in bl -> { bl.remove(pkg) }
                                                        else -> { wl.add(pkg) }
                                                    }
                                                    cur.copy(islandSuperXWhitelist = wl, islandSuperXBlacklist = bl)
                                                }
                                            }
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CouiPickerAppIcon(packageName = app.packageName, label = app.label)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = COUITheme.colorScheme.labelPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = app.packageName,
                                        fontSize = 10.sp,
                                        color = COUITheme.colorScheme.labelSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isBlocked || isAllowed) {
                                    Text(
                                        text = if (isBlocked) stringResource(CoreR.string.ori_island_state_blocked)
                                        else stringResource(CoreR.string.ori_island_state_added),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isBlocked) Color(0xFFE53935) else COUITheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                    DialogButtonBar(
                        negative = DialogButtonBarAction(
                            text = stringResource(CoreR.string.btn_reset),
                            onClick = {
                                repository.updateOriginConfig { cur ->
                                    when (islandAppsTab) {
                                        0 -> cur.copy(islandMusicAllApps = true, islandMusicWhitelist = emptySet(), islandMusicBlacklist = emptySet())
                                        1 -> cur.copy(islandDownloadAllApps = true, islandDownloadWhitelist = emptySet(), islandDownloadBlacklist = setOf("com.ss.android.ugc.trill", "com.zhiliaoapp.musically"))
                                        else -> cur.copy(islandSuperXWhitelist = emptySet(), islandSuperXBlacklist = emptySet())
                                    }
                                }
                            },
                        ),
                        positive = DialogButtonBarAction(
                            text = stringResource(CoreR.string.btn_confirm),
                            onClick = { showIslandAppsPicker = false },
                        ),
                    )
                }
            },
        )
    }
}

@Composable
private fun CouiChipSelectorRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = COUITheme.colorScheme.labelSecondary,
            modifier = Modifier.weight(1f),
        )
        options.forEachIndexed { idx, text ->
            CouiPillChip(
                label = text,
                selected = selectedIndex == idx,
                onClick = { onSelect(idx) },
            )
        }
    }
}
