@file:OptIn(ExperimentalScrollBarApi::class)

package com.z10cam.ui.miuix.pages

import android.content.Intent
import android.content.pm.ApplicationInfo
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.z10cam.core.model.FramePreset
import com.z10cam.core.model.GameAppRule
import com.z10cam.core.model.GameSidebarMode
import com.z10cam.core.model.SrMode
import com.z10cam.core.model.ThermalControlConfig
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.core.util.CachedAppEntry
import com.z10cam.core.util.InstalledAppsCache
import com.z10cam.core.util.MediaBackdropStore
import com.z10cam.core.util.RootToolkit
import com.z10cam.ui.miuix.LocalMiuixAppearance
import com.z10cam.ui.miuix.miuixPageNestedScroll
import com.z10cam.ui.miuix.MiuixPillChip
import com.z10cam.ui.miuix.MiuixTextInputField
import com.z10cam.ui.miuix.studio.MiuixGameCubeSidebarPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import kotlin.math.roundToInt

@Composable
private fun MiuixLazyAppIcon(
    packageName: String,
    label: String,
    sizeDp: Int = 38,
) {
    val context = LocalContext.current
    val iconBmp by produceState<ImageBitmap?>(
        initialValue = InstalledAppsCache.peekIcon(packageName)?.asImageBitmap(),
        key1 = packageName,
    ) {
        if (value == null) {
            value = InstalledAppsCache.loadIcon(context, packageName)?.asImageBitmap()
        }
    }
    if (iconBmp != null) {
        Image(
            bitmap = iconBmp!!,
            contentDescription = label,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.take(1).uppercase(),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun MiuixFpsCustomRow(
    title: String,
    value: Int,
    minFps: Int,
    maxFps: Int,
    presets: List<Int>,
    onValueChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixPillChip(
                    label = "−",
                    selected = false,
                    onClick = { onValueChange((value - 2).coerceIn(minFps, maxFps)) },
                )
                Text(
                    text = "$value FPS",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.primary,
                )
                MiuixPillChip(
                    label = "+",
                    selected = false,
                    onClick = { onValueChange((value + 2).coerceIn(minFps, maxFps)) },
                )
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 6.dp),
        ) {
            items(presets, key = { it }) { fps ->
                MiuixPillChip(
                    label = "$fps",
                    selected = value == fps,
                    onClick = { onValueChange(fps) },
                )
            }
        }
    }
}

@Composable
fun MiuixGameCubePage(
    repository: ConfigRepository,
    outerPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    backdrop: LayerBackdrop?,
    segment: Int = 0,
    onSegmentChange: (Int) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appearance = LocalMiuixAppearance.current
    val gc by repository.gameCubeConfig.collectAsState()
    val listState = rememberLazyListState()

    val msgRootOk = stringResource(CoreR.string.toast_root_ok)
    val msgRootFail = stringResource(CoreR.string.toast_root_fail)
    val msgMediaSaved = stringResource(CoreR.string.studio_media_saved)
    val msgMediaFail = stringResource(CoreR.string.studio_media_failed)
    val msgSoftReboot = stringResource(CoreR.string.toast_soft_reboot_needed)
    val notifySoftReboot = { Toast.makeText(context, msgSoftReboot, Toast.LENGTH_LONG).show() }
    val gameBadgeText = stringResource(CoreR.string.gc_badge_game)
    val srModeLabels = listOf(
        stringResource(CoreR.string.gc_sr_off),
        stringResource(CoreR.string.gc_sr_high),
        stringResource(CoreR.string.gc_sr_ultra),
    )
    val framePresetLabels = FramePreset.entries.map {
        if (it == FramePreset.CUSTOM) {
            stringResource(CoreR.string.gc_preset_custom)
        } else {
            stringResource(CoreR.string.gc_preset_fps_fmt, it.depressFps, it.targetFps, it.gameFps)
        }
    }
    val thermalTypeLabels = listOf(
        stringResource(CoreR.string.gc_thermal_type_0),
        stringResource(CoreR.string.gc_thermal_type_1),
        stringResource(CoreR.string.gc_thermal_type_2),
        stringResource(CoreR.string.gc_thermal_type_3),
        stringResource(CoreR.string.gc_thermal_type_4),
        stringResource(CoreR.string.gc_thermal_type_5),
    )
    val sidebarBorderLabels = listOf(
        stringResource(CoreR.string.gc_border_off),
        stringResource(CoreR.string.gc_border_solid),
        stringResource(CoreR.string.gc_border_rgb),
        stringResource(CoreR.string.gc_border_plasma),
        stringResource(CoreR.string.gc_border_sakura),
        stringResource(CoreR.string.gc_border_gold),
    )

    var allApps by remember { mutableStateOf(InstalledAppsCache.peekCached()) }
    var isLoadingApps by remember { mutableStateOf(false) }
    var appSearch by rememberSaveable { mutableStateOf("") }
    var appFilterMode by rememberSaveable { mutableIntStateOf(0) } // 0=All, 1=Games, 2=Configured
    var expandedPkg by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(segment) {
        if (segment == 1) {
            if (allApps.isEmpty()) isLoadingApps = true
            allApps = InstalledAppsCache.getInstalledApps(context)
            isLoadingApps = false
        }
    }

    val installedApps = remember(allApps, gc.rules) {
        allApps
            .filter { (it.isUserApp && it.isLaunchable) || it.isGame || gc.rules.containsKey(it.packageName) }
            .sortedWith(
                compareByDescending<CachedAppEntry> { gc.rules.containsKey(it.packageName) }
                    .thenByDescending { it.isGame }
                    .thenBy { it.label.lowercase() },
            )
    }

    val filteredApps = remember(installedApps, appSearch, appFilterMode, gc.rules) {
        installedApps.filter { app ->
            val mq = appSearch.isBlank() || app.label.contains(appSearch, true) || app.packageName.contains(appSearch, true)
            val mm = when (appFilterMode) {
                1 -> app.isGame
                2 -> gc.rules.containsKey(app.packageName)
                else -> true
            }
            mq && mm
        }
    }

    var pickSlot by remember { mutableStateOf("dock") }
    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val saved = withContext(Dispatchers.IO) {
                if (mime.startsWith("video/")) MediaBackdropStore.importVideo(context, uri, "gc_$pickSlot")
                else MediaBackdropStore.importImage(context, uri, "gc_$pickSlot", maxDim = 1600)
            }
            if (saved != null) {
                repository.updateGameCubeConfig { cur ->
                    cur.copy(
                        appearance = if (pickSlot == "dock") cur.appearance.copy(mode = GameSidebarMode.MEDIA, dockMediaFile = saved)
                        else cur.appearance.copy(mode = GameSidebarMode.MEDIA, panelMediaFile = saved),
                    )
                }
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

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            overscrollEffect = null,
            modifier = Modifier
                .fillMaxSize()
                .then(if (appearance.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
                .overScrollVertical(
                    onOffsetChanged = if (appearance.showTopAppBar) { { scrollBehavior.state.overscrollOffset = it } } else null,
                )
                .miuixPageNestedScroll(scrollBehavior),
            contentPadding = contentPadding,
        ) {
            item(key = "mx_gc_segments") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val segs = listOf(
                        0 to CoreR.string.gc_seg_global,
                        1 to CoreR.string.gc_seg_apps,
                        2 to CoreR.string.gc_seg_thermal,
                        3 to CoreR.string.gc_seg_sidebar,
                    )
                    items(segs, key = { it.first }) { (idx, titleRes) ->
                        val suffix = when (idx) {
                            1 -> if (gc.activeRuleCount() > 0) " · ${gc.activeRuleCount()}" else ""
                            2 -> if (gc.thermal.activeTierCount() > 0) " · ${gc.thermal.activeTierCount()}" else ""
                            else -> ""
                        }
                        MiuixPillChip(
                            label = stringResource(titleRes) + suffix,
                            selected = segment == idx,
                            onClick = { onSegmentChange(idx) },
                        )
                    }
                }
            }

            when (segment) {
                0 -> {
                    item(key = "mx_gc_master") {
                        Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.gc_master_title),
                                summary = stringResource(CoreR.string.gc_master_desc),
                                checked = gc.masterEnabled,
                                onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(masterEnabled = v) } },
                            )
                            SwitchPreference(
                                title = stringResource(CoreR.string.gc_hide_gc),
                                summary = stringResource(CoreR.string.gc_hide_gc_desc),
                                checked = gc.hideGameCenter,
                                onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(hideGameCenter = v) } },
                            )
                            ArrowPreference(
                                title = stringResource(CoreR.string.action_restart_gamecube),
                                summary = "com.vivo.gamecube · com.vivo.gamewatch",
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.restartGameCube().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                    }

                    item(key = "mx_gc_global_unlocks") {
                        SmallTitle(text = stringResource(CoreR.string.gc_global_unlocks_title))
                        Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                            SwitchPreference(
                                title = stringResource(CoreR.string.gc_global_touch),
                                summary = stringResource(CoreR.string.gc_global_touch_desc),
                                checked = gc.globalTouchMax,
                                onCheckedChange = { v ->
                                    repository.updateGameCubeConfig { it.copy(globalTouchMax = v) }
                                    scope.launch { RootToolkit.applyGlobalTouchMax(v) }
                                },
                            )
                            SwitchPreference(
                                title = stringResource(CoreR.string.gc_voice_changer),
                                summary = stringResource(CoreR.string.gc_voice_changer_desc),
                                checked = gc.unlockVoiceChanger,
                                onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(unlockVoiceChanger = v) } },
                            )
                            SwitchPreference(
                                title = stringResource(CoreR.string.gc_night_vision),
                                summary = stringResource(CoreR.string.gc_night_vision_desc),
                                checked = gc.unlockNightVision,
                                onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(unlockNightVision = v) } },
                            )
                            SwitchPreference(
                                title = stringResource(CoreR.string.gc_audio_eq_global),
                                summary = stringResource(CoreR.string.gc_audio_eq_global_desc),
                                checked = gc.unlockAudioEqGlobal,
                                onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(unlockAudioEqGlobal = v) } },
                            )
                            SwitchPreference(
                                title = stringResource(CoreR.string.gc_esports_global),
                                summary = stringResource(CoreR.string.gc_esports_global_desc),
                                checked = gc.unlockEsportsGlobal,
                                onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(unlockEsportsGlobal = v) } },
                            )
                            SwitchPreference(
                                title = stringResource(CoreR.string.gc_gpu_control_global),
                                summary = stringResource(CoreR.string.gc_gpu_control_global_desc),
                                checked = gc.unlockGpuControlGlobal,
                                onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(unlockGpuControlGlobal = v) } },
                            )
                        }
                    }

                    item(key = "mx_gc_refresh") {
                        SmallTitle(text = stringResource(CoreR.string.gc_refresh_title))
                        Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                            GlassDropdownPreference(
                                title = stringResource(CoreR.string.gc_rr_policy_title),
                                summary = stringResource(CoreR.string.gc_rr_policy_desc),
                                items = listOf(
                                    stringResource(CoreR.string.gc_rr_policy_0),
                                    stringResource(CoreR.string.gc_rr_policy_1),
                                    stringResource(CoreR.string.gc_rr_policy_2),
                                ),
                                selectedIndex = gc.refreshRatePolicyMode.coerceIn(0, 2),
                                onSelectedIndexChange = { idx ->
                                    repository.updateGameCubeConfig { it.copy(refreshRatePolicyMode = idx) }
                                    if (idx > 0) {
                                        scope.launch {
                                            RootToolkit.runSu("settings put global vivo_screen_refresh_rate_mode 120")
                                        }
                                    }
                                },
                                backdrop = backdrop,
                            )
                            GlassDropdownPreference(
                                title = stringResource(CoreR.string.gc_refresh_title),
                                items = listOf(
                                    stringResource(CoreR.string.gc_refresh_mode_auto),
                                    stringResource(CoreR.string.gc_refresh_mode_rms),
                                ),
                                selectedIndex = gc.refreshMode.coerceIn(0, 1),
                                onSelectedIndexChange = { idx ->
                                    repository.updateGameCubeConfig { it.copy(refreshMode = idx) }
                                    scope.launch {
                                        RootToolkit.applyRootRefreshRate(
                                            if (idx == 0) 0 else gc.globalRefreshHz,
                                            gc.refreshPriorityTier,
                                            gc.refreshRatePolicyMode,
                                        )
                                    }
                                },
                                backdrop = backdrop,
                            )
                            AnimatedVisibility(visible = gc.refreshMode > 0) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(60, 90, 120, 144).forEach { hz ->
                                            MiuixPillChip(
                                                label = "${hz}Hz",
                                                selected = gc.globalRefreshHz == hz,
                                                onClick = {
                                                    repository.updateGameCubeConfig { it.copy(globalRefreshHz = hz) }
                                                    scope.launch { RootToolkit.applyRootRefreshRate(hz, gc.refreshPriorityTier) }
                                                },
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        MiuixPillChip(
                                            label = stringResource(CoreR.string.gc_tier_dc_safe),
                                            selected = gc.refreshPriorityTier <= 8,
                                            onClick = { repository.updateGameCubeConfig { it.copy(refreshPriorityTier = 8) } },
                                        )
                                        MiuixPillChip(
                                            label = stringResource(CoreR.string.gc_tier_max_lock),
                                            selected = gc.refreshPriorityTier >= 9,
                                            onClick = { repository.updateGameCubeConfig { it.copy(refreshPriorityTier = 9) } },
                                        )
                                    }
                                    ArrowPreference(
                                        title = stringResource(CoreR.string.gc_refresh_apply_now),
                                        summary = stringResource(CoreR.string.gc_tier_fmt, gc.globalRefreshHz, gc.refreshPriorityTier),
                                        onClick = {
                                            scope.launch {
                                                val ok = RootToolkit.applyRootRefreshRate(gc.globalRefreshHz, gc.refreshPriorityTier).ok
                                                Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    )
                                }
                            }
                            SwitchPreference(
                                title = stringResource(CoreR.string.gc_fla_disable),
                                summary = stringResource(CoreR.string.gc_fla_disable_desc),
                                checked = gc.disableFlaRoot,
                                onCheckedChange = { v ->
                                    repository.updateGameCubeConfig { it.copy(disableFlaRoot = v) }
                                    scope.launch {
                                        val ok = RootToolkit.setFlaDisabled(v).ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                    }
                }

                1 -> {
                    val gameCount = installedApps.count { it.isGame }
                    item(key = "mx_gc_apps_filter") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MiuixTextInputField(
                                value = appSearch,
                                onValueChange = { appSearch = it },
                                placeholder = stringResource(CoreR.string.gc_apps_search_hint),
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    MiuixPillChip(
                                        label = "${stringResource(CoreR.string.gc_apps_all)} (${installedApps.size})",
                                        selected = appFilterMode == 0,
                                        onClick = { appFilterMode = 0 },
                                    )
                                }
                                item {
                                    MiuixPillChip(
                                        label = "${stringResource(CoreR.string.gc_apps_games)} ($gameCount)",
                                        selected = appFilterMode == 1,
                                        onClick = { appFilterMode = 1 },
                                    )
                                }
                                item {
                                    MiuixPillChip(
                                        label = "${stringResource(CoreR.string.gc_apps_active_only)} (${gc.activeRuleCount()})",
                                        selected = appFilterMode == 2,
                                        onClick = { appFilterMode = 2 },
                                    )
                                }
                            }
                        }
                    }

                    if (isLoadingApps && installedApps.isEmpty()) {
                        item(key = "mx_gc_apps_loading") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(CoreR.string.gc_apps_loading),
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                )
                            }
                        }
                    }

                    items(filteredApps, key = { "mx_app_${it.packageName}" }) { app ->
                        val rule = gc.rules[app.packageName] ?: GameAppRule(packageName = app.packageName, sidebarEnabled = false)
                        val isConfigured = gc.rules.containsKey(app.packageName)
                        val isExpanded = expandedPkg == app.packageName

                        Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 10.dp)) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { expandedPkg = if (isExpanded) null else app.packageName }
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    MiuixLazyAppIcon(packageName = app.packageName, label = app.label, sizeDp = 38)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = app.label,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MiuixTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (app.isGame) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                                ) {
                                                    Text(gameBadgeText, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                        Text(
                                            text = app.packageName,
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isConfigured) MiuixTheme.colorScheme.primary.copy(alpha = 0.16f) else MiuixTheme.colorScheme.surfaceContainerHigh)
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = if (isConfigured) {
                                                buildString {
                                                    if (rule.frameInterEnabled) append("${rule.effectiveTargetFps}FPS ")
                                                    if (rule.srMode != SrMode.OFF) append("SR ")
                                                    if (rule.monsterPlusNoCooler) append("M+ ")
                                                    if (isEmpty()) append("ON")
                                                }.trim()
                                            } else stringResource(CoreR.string.gc_status_off),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isConfigured) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceSecondary,
                                        )
                                    }
                                }
                                AnimatedVisibility(visible = isExpanded) {
                                    Column {
                                        SwitchPreference(title = stringResource(CoreR.string.gc_rule_sidebar), checked = rule.sidebarEnabled, onCheckedChange = { v -> repository.upsertGameAppRule(rule.copy(sidebarEnabled = v)) })
                                        SwitchPreference(title = stringResource(CoreR.string.gc_rule_frame_inter), checked = rule.frameInterEnabled, onCheckedChange = { v -> repository.upsertGameAppRule(rule.copy(sidebarEnabled = true, frameInterEnabled = v)) })
                                        if (rule.frameInterEnabled) {
                                            GlassDropdownPreference(
                                                title = stringResource(CoreR.string.gc_rule_frame_preset),
                                                items = framePresetLabels,
                                                selectedIndex = FramePreset.entries.indexOf(rule.framePreset).coerceAtLeast(0),
                                                onSelectedIndexChange = { idx ->
                                                    val chosen = FramePreset.entries[idx]
                                                    val updated = if (chosen == FramePreset.CUSTOM && rule.framePreset != FramePreset.CUSTOM) {
                                                        rule.copy(
                                                            framePreset = chosen,
                                                            customGameFps = rule.effectiveGameFps,
                                                            customDepressFps = rule.effectiveDepressFps,
                                                            customTargetFps = rule.effectiveTargetFps,
                                                        )
                                                    } else {
                                                        rule.copy(framePreset = chosen)
                                                    }
                                                    repository.upsertGameAppRule(updated)
                                                },
                                                backdrop = backdrop,
                                            )
                                            AnimatedVisibility(visible = rule.framePreset == FramePreset.CUSTOM) {
                                                Column {
                                                    MiuixFpsCustomRow(
                                                        title = stringResource(CoreR.string.gc_custom_depress_fps),
                                                        value = rule.customDepressFps.coerceIn(24, 144),
                                                        minFps = 24,
                                                        maxFps = 144,
                                                        presets = listOf(30, 36, 45, 48, 60, 72, 90, 120),
                                                        onValueChange = { v ->
                                                            repository.upsertGameAppRule(rule.copy(customDepressFps = v))
                                                        },
                                                    )
                                                    MiuixFpsCustomRow(
                                                        title = stringResource(CoreR.string.gc_custom_target_fps),
                                                        value = rule.customTargetFps.coerceIn(30, 144),
                                                        minFps = 30,
                                                        maxFps = 144,
                                                        presets = listOf(60, 90, 120, 144),
                                                        onValueChange = { v ->
                                                            repository.upsertGameAppRule(rule.copy(customTargetFps = v))
                                                        },
                                                    )
                                                    MiuixFpsCustomRow(
                                                        title = stringResource(CoreR.string.gc_custom_game_fps),
                                                        value = rule.customGameFps.coerceIn(24, 144),
                                                        minFps = 24,
                                                        maxFps = 144,
                                                        presets = listOf(30, 45, 60, 90, 120, 144),
                                                        onValueChange = { v ->
                                                            repository.upsertGameAppRule(rule.copy(customGameFps = v))
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                        GlassDropdownPreference(
                                            title = stringResource(CoreR.string.gc_rule_sr_mode),
                                            items = srModeLabels,
                                            selectedIndex = SrMode.entries.indexOf(rule.srMode).coerceAtLeast(0),
                                            onSelectedIndexChange = { idx -> repository.upsertGameAppRule(rule.copy(sidebarEnabled = true, srMode = SrMode.entries[idx])) },
                                            backdrop = backdrop,
                                        )
                                        if (rule.srMode != SrMode.OFF) {
                                            SwitchPreference(title = stringResource(CoreR.string.gc_rule_sr_concurrent), checked = rule.srConcurrentMemc, onCheckedChange = { v -> repository.upsertGameAppRule(rule.copy(srConcurrentMemc = v)) })
                                        }
                                        SwitchPreference(title = stringResource(CoreR.string.gc_rule_monster_plus), checked = rule.monsterPlusNoCooler, onCheckedChange = { v -> repository.upsertGameAppRule(rule.copy(sidebarEnabled = true, monsterPlusNoCooler = v)) })
                                        SwitchPreference(title = stringResource(CoreR.string.gc_rule_gpu_driver), checked = rule.unlockGpuDriverControl, onCheckedChange = { v -> repository.upsertGameAppRule(rule.copy(sidebarEnabled = true, unlockGpuDriverControl = v)) })
                                        SwitchPreference(title = stringResource(CoreR.string.gc_rule_esports), checked = rule.unlockEsportsMode, onCheckedChange = { v -> repository.upsertGameAppRule(rule.copy(sidebarEnabled = true, unlockEsportsMode = v)) })
                                        SwitchPreference(title = stringResource(CoreR.string.gc_rule_super_gyro), checked = rule.unlockSuperGyroscope, onCheckedChange = { v -> repository.upsertGameAppRule(rule.copy(sidebarEnabled = true, unlockSuperGyroscope = v)) })
                                        SwitchPreference(title = stringResource(CoreR.string.gc_rule_visual_enhance), checked = rule.unlockVisualEnhance, onCheckedChange = { v -> repository.upsertGameAppRule(rule.copy(sidebarEnabled = true, unlockVisualEnhance = v)) })
                                        SwitchPreference(title = stringResource(CoreR.string.gc_rule_super_touch), checked = rule.unlockSuperTouch, onCheckedChange = { v -> repository.upsertGameAppRule(rule.copy(sidebarEnabled = true, unlockSuperTouch = v)) })
                                        SwitchPreference(title = stringResource(CoreR.string.gc_rule_audio_eq), checked = rule.unlockAudioEq, onCheckedChange = { v -> repository.upsertGameAppRule(rule.copy(sidebarEnabled = true, unlockAudioEq = v)) })
                                        SwitchPreference(title = stringResource(CoreR.string.gc_rule_bypass_thermal), checked = rule.bypassThermal, onCheckedChange = { v -> repository.upsertGameAppRule(rule.copy(bypassThermal = v)) })
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val th = gc.thermal
                    item(key = "mx_gc_thermal_header") {
                        Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(text = stringResource(CoreR.string.gc_thermal_title), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                                Text(text = stringResource(CoreR.string.gc_thermal_safety_note), fontSize = 12.sp, color = Color(0xFF2E9E5B))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val presets = listOf(0 to CoreR.string.gc_thermal_preset_off, 1 to CoreR.string.gc_thermal_preset_basic, 2 to CoreR.string.gc_thermal_preset_rec, 3 to CoreR.string.gc_thermal_preset_max)
                                    items(presets, key = { it.first }) { (p, labelRes) ->
                                        MiuixPillChip(
                                            label = stringResource(labelRes),
                                            selected = th.preset == p,
                                            onClick = {
                                                repository.updateGameCubeConfig { it.copy(thermal = ThermalControlConfig.fromPreset(p)) }
                                                if (p in 1..3) notifySoftReboot()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "mx_gc_thermal_tiers") {
                        SmallTitle(text = stringResource(CoreR.string.gc_sec_framework_tiers))
                        Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                            SwitchPreference(title = stringResource(CoreR.string.gc_thermal_sys_rrm), checked = th.sysRrmThermal, onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(thermal = it.thermal.copy(preset = 4, sysRrmThermal = v)) }; notifySoftReboot() })
                            SwitchPreference(title = stringResource(CoreR.string.gc_thermal_sys_bri), checked = th.sysBrightnessHdr, onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(thermal = it.thermal.copy(preset = 4, sysBrightnessHdr = v)) }; notifySoftReboot() })
                            SwitchPreference(title = stringResource(CoreR.string.gc_thermal_sys_sdr), checked = th.sysSdr2Hdr, onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(thermal = it.thermal.copy(preset = 4, sysSdr2Hdr = v)) }; notifySoftReboot() })
                            SwitchPreference(title = stringResource(CoreR.string.gc_thermal_sys_job), checked = th.sysBgJob, onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(thermal = it.thermal.copy(preset = 4, sysBgJob = v)) }; notifySoftReboot() })
                        }
                        SmallTitle(text = stringResource(CoreR.string.gc_sec_pem_tiers))
                        Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                            SwitchPreference(title = stringResource(CoreR.string.gc_thermal_gc_gw), checked = th.gcGwGlobalBypass, onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(thermal = it.thermal.copy(preset = 4, gcGwGlobalBypass = v)) } })
                            SwitchPreference(title = stringResource(CoreR.string.gc_thermal_pem_htp), checked = th.pemHtpPopupBlock, onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(thermal = it.thermal.copy(preset = 4, pemHtpPopupBlock = v)) } })
                            SwitchPreference(title = stringResource(CoreR.string.gc_thermal_pem_hbm), checked = th.pemHbmOutdoor, onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(thermal = it.thermal.copy(preset = 4, pemHbmOutdoor = v)) } })
                            SwitchPreference(title = stringResource(CoreR.string.gc_thermal_pem_ccc), checked = th.pemCccSafeBlock, onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(thermal = it.thermal.copy(preset = 4, pemCccSafeBlock = v)) } })
                            SwitchPreference(title = stringResource(CoreR.string.gc_thermal_pem_cam), checked = th.pemCameraNet, onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(thermal = it.thermal.copy(preset = 4, pemCameraNet = v)) } })
                            SwitchPreference(title = stringResource(CoreR.string.gc_thermal_pem_cpu), checked = th.pemCpuUclamp, onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(thermal = it.thermal.copy(preset = 4, pemCpuUclamp = v)) } })
                            GlassDropdownPreference(
                                title = stringResource(CoreR.string.gc_thermal_type_level),
                                items = thermalTypeLabels,
                                selectedIndex = th.thermalTypeLevel.coerceIn(0, 5),
                                onSelectedIndexChange = { idx -> repository.updateGameCubeConfig { it.copy(thermal = it.thermal.copy(preset = 4, thermalTypeLevel = idx)) } },
                                backdrop = backdrop,
                            )
                        }
                    }
                }

                else -> {
                    val sb = gc.appearance
                    item(key = "mx_gc_sidebar_preview") {
                        Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp), insideMargin = PaddingValues(0.dp)) {
                            MiuixGameCubeSidebarPreview(appearance = sb)
                        }
                    }

                    item(key = "mx_gc_sidebar_ctrl") {
                        Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                            GlassDropdownPreference(
                                title = stringResource(CoreR.string.gc_sidebar_mode),
                                items = listOf(stringResource(CoreR.string.gc_sidebar_mode_default), stringResource(CoreR.string.gc_sidebar_mode_media), stringResource(CoreR.string.gc_sidebar_mode_glass)),
                                selectedIndex = GameSidebarMode.entries.indexOf(sb.mode).coerceAtLeast(0),
                                onSelectedIndexChange = { idx -> repository.updateGameCubeConfig { it.copy(appearance = it.appearance.copy(mode = GameSidebarMode.entries[idx])) } },
                                backdrop = backdrop,
                            )

                            AnimatedVisibility(visible = sb.mode == GameSidebarMode.MEDIA) {
                                Column {
                                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(
                                            text = stringResource(CoreR.string.gc_sidebar_dock_media),
                                            onClick = { pickSlot = "dock"; mediaPicker.launch(arrayOf("image/*", "video/*")) },
                                            modifier = Modifier.weight(1f),
                                            colors = if (sb.dockMediaFile.isNotBlank()) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                                        )
                                        TextButton(
                                            text = stringResource(CoreR.string.gc_sidebar_panel_media),
                                            onClick = { pickSlot = "panel"; mediaPicker.launch(arrayOf("image/*", "video/*")) },
                                            modifier = Modifier.weight(1f),
                                            colors = if (sb.panelMediaFile.isNotBlank()) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                                        )
                                    }
                                    SliderPreference(
                                        title = stringResource(CoreR.string.gc_sidebar_blur_radius),
                                        value = sb.mediaBlurRadius.toFloat(),
                                        onValueChange = { v -> repository.updateGameCubeConfig { it.copy(appearance = it.appearance.copy(mediaBlurRadius = v.roundToInt())) } },
                                        valueRange = 0f..60f,
                                    )
                                    SliderPreference(
                                        title = stringResource(CoreR.string.gc_sidebar_dim_alpha),
                                        value = sb.mediaDimAlpha.toFloat(),
                                        onValueChange = { v -> repository.updateGameCubeConfig { it.copy(appearance = it.appearance.copy(mediaDimAlpha = v.roundToInt())) } },
                                        valueRange = 0f..80f,
                                    )
                                    SwitchPreference(
                                        title = stringResource(CoreR.string.studio_video_mute),
                                        checked = sb.videoMuted,
                                        onCheckedChange = { v -> repository.updateGameCubeConfig { it.copy(appearance = it.appearance.copy(videoMuted = v)) } },
                                    )
                                }
                            }

                            AnimatedVisibility(visible = sb.mode == GameSidebarMode.GLASS) {
                                Column {
                                    GlassDropdownPreference(
                                        title = stringResource(CoreR.string.gc_sidebar_glass_fill),
                                        items = listOf(stringResource(CoreR.string.gc_sidebar_fill_solid), stringResource(CoreR.string.gc_sidebar_fill_linear), stringResource(CoreR.string.gc_sidebar_fill_mesh)),
                                        selectedIndex = sb.glassFillMode.coerceIn(0, 2),
                                        onSelectedIndexChange = { idx -> repository.updateGameCubeConfig { it.copy(appearance = it.appearance.copy(glassFillMode = idx)) } },
                                        backdrop = backdrop,
                                    )
                                    SliderPreference(
                                        title = stringResource(CoreR.string.gc_sidebar_blur_radius),
                                        value = sb.glassBlurRadius.toFloat(),
                                        onValueChange = { v -> repository.updateGameCubeConfig { it.copy(appearance = it.appearance.copy(glassBlurRadius = v.roundToInt())) } },
                                        valueRange = 0f..120f,
                                    )
                                    SliderPreference(
                                        title = stringResource(CoreR.string.gc_sidebar_dim_alpha),
                                        value = sb.glassTintAlpha.toFloat(),
                                        onValueChange = { v -> repository.updateGameCubeConfig { it.copy(appearance = it.appearance.copy(glassTintAlpha = v.roundToInt())) } },
                                        valueRange = 10f..85f,
                                    )
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        val pairs = listOf(0xFF1A2338L to 0xFF2B1B3DL, 0xFF0F2027L to 0xFF2C5364L, 0xFF2D142CL to 0xFF801336L, 0xFF141E30L to 0xFF243B55L, 0xFF1B4332L to 0xFF081C15L)
                                        items(pairs) { (c1, c2) ->
                                            val sel = sb.glassColorStartArgb == c1 && sb.glassColorEndArgb == c2
                                            Box(
                                                modifier = Modifier.size(30.dp).clip(CircleShape).background(Color(c1.toInt()))
                                                    .border(if (sel) 2.5.dp else 1.dp, if (sel) Color.White else Color.Gray, CircleShape)
                                                    .clickable { repository.updateGameCubeConfig { it.copy(appearance = it.appearance.copy(glassColorStartArgb = c1, glassColorEndArgb = c2)) } },
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = sb.mode != GameSidebarMode.DEFAULT) {
                                Column {
                                    GlassDropdownPreference(
                                        title = stringResource(CoreR.string.gc_sidebar_border_style),
                                        items = sidebarBorderLabels,
                                        selectedIndex = sb.borderStyle.coerceIn(0, 5),
                                        onSelectedIndexChange = { idx -> repository.updateGameCubeConfig { it.copy(appearance = it.appearance.copy(borderStyle = idx)) } },
                                        backdrop = backdrop,
                                    )
                                    if (sb.borderStyle > 0) {
                                        SliderPreference(
                                            title = stringResource(CoreR.string.gc_sidebar_border_width),
                                            value = sb.borderWidthPx.toFloat(),
                                            onValueChange = { v -> repository.updateGameCubeConfig { it.copy(appearance = it.appearance.copy(borderWidthPx = v.roundToInt())) } },
                                            valueRange = 2f..12f,
                                            )
                                        SliderPreference(
                                            title = stringResource(CoreR.string.gc_sidebar_border_speed),
                                            value = sb.borderSpeed,
                                            onValueChange = { v -> repository.updateGameCubeConfig { it.copy(appearance = it.appearance.copy(borderSpeed = v)) } },
                                            valueRange = 0.3f..2.5f,
                                            )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        VerticalScrollBar(
            adapter = rememberScrollBarAdapter(listState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            trackPadding = contentPadding,
            topAppBarScrollBehavior = scrollBehavior.takeIf { appearance.showTopAppBar },
        )
    }
}
