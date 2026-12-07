@file:OptIn(ExperimentalScrollBarApi::class)

package com.z10cam.ui.miuix.pages

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.z10cam.core.R as CoreR
import com.z10cam.core.lut.CubeLutParser
import com.z10cam.core.model.CameraConfig
import com.z10cam.core.model.CameraPreset
import com.z10cam.core.model.GalleryPreset
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.ui.miuix.LocalMiuixAppearance
import com.z10cam.ui.miuix.miuixPageNestedScroll
import com.z10cam.ui.miuix.MiuixPillChip
import com.z10cam.ui.miuix.MiuixTextInputField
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
fun MiuixCameraPage(
    repository: ConfigRepository,
    outerPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    backdrop: LayerBackdrop?,
    selectedSegment: Int = 0,
    onSegmentChange: (Int) -> Unit = {},
    onRestartGallery: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appearance = LocalMiuixAppearance.current
    val cfg by repository.cameraConfig.collectAsState()
    val gCfg by repository.galleryConfig.collectAsState()
    val listState = rememberLazyListState()
    val presetAppliedToast = stringResource(CoreR.string.toast_preset_applied)

    val cubePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                CubeLutParser.importFromUri(context, uri)
            }
            result.onSuccess { parsed ->
                repository.importCustomCubeLut(parsed.title, parsed.pngBase64)
                Toast.makeText(
                    context,
                    context.getString(CoreR.string.toast_cube_import_ok, parsed.title, parsed.sourceSize),
                    Toast.LENGTH_LONG,
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    context.getString(CoreR.string.toast_cube_import_fail, err.message ?: "Parse error"),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val sZoomStock = stringResource(CoreR.string.zoom_preset_stock)
    val sZoomClassic = stringResource(CoreR.string.zoom_preset_classic)
    val sZoomStreet = stringResource(CoreR.string.zoom_preset_street)
    val sZoomTele = stringResource(CoreR.string.zoom_preset_tele)
    val zoomPresetOptions = remember(sZoomStock, sZoomClassic, sZoomStreet, sZoomTele) {
        listOf(sZoomStock, sZoomClassic, sZoomStreet, sZoomTele)
    }

    val sLeicaOff = stringResource(CoreR.string.leica_off)
    val sLeicaAuth = stringResource(CoreR.string.leica_authentic)
    val sLeicaVib = stringResource(CoreR.string.leica_vibrant)
    val sLeicaMono = stringResource(CoreR.string.leica_mono_hc)
    val sRicohGr = stringResource(CoreR.string.leica_ricoh_gr)
    val sPortra = stringResource(CoreR.string.leica_kodak_portra)
    val sCustomCubeBase = stringResource(CoreR.string.leica_custom_cube)
    val customCubeLabel = if (cfg.customLutName.isNotBlank()) "$sCustomCubeBase (${cfg.customLutName})" else sCustomCubeBase
    val leicaProfileOptions = remember(
        sLeicaOff, sLeicaAuth, sLeicaVib, sLeicaMono, sRicohGr, sPortra, customCubeLabel,
    ) {
        listOf(sLeicaOff, sLeicaAuth, sLeicaVib, sLeicaMono, sRicohGr, sPortra, customCubeLabel)
    }

    val sSlot0 = stringResource(CoreR.string.leica_slot_positive)
    val sSlot1 = stringResource(CoreR.string.leica_slot_fuji_nc)
    val sSlot2 = stringResource(CoreR.string.leica_slot_clear_blue)
    val sSlot3 = stringResource(CoreR.string.leica_slot_classic_movie)
    val sSlot4 = stringResource(CoreR.string.leica_slot_bw)
    val leicaSlotOptions = remember(sSlot0, sSlot1, sSlot2, sSlot3, sSlot4) {
        listOf(sSlot0, sSlot1, sSlot2, sSlot3, sSlot4)
    }

    val sAudioStock = stringResource(CoreR.string.audio_bitrate_stock)
    val audioBitrateOptions = remember(sAudioStock) {
        listOf(sAudioStock, "192 kbps · 48 kHz", "256 kbps · 48 kHz", "320 kbps · 48 kHz")
    }

    val sSndStock = stringResource(CoreR.string.shutter_sound_stock)
    val sSndSilent = stringResource(CoreR.string.shutter_sound_silent)
    val sSndLeica = stringResource(CoreR.string.shutter_sound_leica_m11)
    val sSndHassel = stringResource(CoreR.string.shutter_sound_hasselblad)
    val sSndCanon = stringResource(CoreR.string.shutter_sound_canon_1dx)
    val sSndNikon = stringResource(CoreR.string.shutter_sound_nikon_f3)
    val shutterSoundOptions = remember(sSndStock, sSndSilent, sSndLeica, sSndHassel, sSndCanon, sSndNikon) {
        listOf(sSndStock, sSndSilent, sSndLeica, sSndHassel, sSndCanon, sSndNikon)
    }

    val sHor4 = stringResource(CoreR.string.horizon_ver_4)
    val sHor7 = stringResource(CoreR.string.horizon_ver_7)
    val horizonOptions = remember(sHor4, sHor7) { listOf(sHor4, sHor7) }

    val sEnhDef = stringResource(CoreR.string.enhance_ver_default)
    val enhanceOptions = remember(sEnhDef) {
        listOf(
            sEnhDef,
            "V18 (HDR10+ / Night 4K)",
            "V19 (Flagship iQOO)",
            "V20 (X200 Pro / Dolby)",
            "V21",
            "V22",
        )
    }

    val contentPadding = PaddingValues(
        top = outerPadding.calculateTopPadding() + 10.dp,
        bottom = outerPadding.calculateBottomPadding() + 20.dp,
    )

    if (selectedSegment == 2) {
        Box(modifier = Modifier.fillMaxSize()) {
            MiuixLabPage(
                repository = repository,
                outerPadding = PaddingValues(
                    top = outerPadding.calculateTopPadding() + 48.dp,
                    bottom = outerPadding.calculateBottomPadding(),
                ),
                scrollBehavior = scrollBehavior,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = outerPadding.calculateTopPadding() + 10.dp, start = 12.dp, end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiuixPillChip(
                    label = "${stringResource(CoreR.string.segment_camera)} · ${cfg.activeSafeFeatureCount() + cfg.activeExperimentalFeatureCount()}",
                    selected = false,
                    onClick = { onSegmentChange(0) },
                )
                MiuixPillChip(
                    label = "${stringResource(CoreR.string.segment_album)} · ${gCfg.activeFeatureCount()}",
                    selected = false,
                    onClick = { onSegmentChange(1) },
                )
                MiuixPillChip(
                    label = stringResource(CoreR.string.tab_cam_lab),
                    selected = true,
                    onClick = { onSegmentChange(2) },
                )
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            overscrollEffect = null,
            modifier = Modifier
                .fillMaxSize()
                .then(if (appearance.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
                .overScrollVertical(
                    onOffsetChanged = if (appearance.showTopAppBar) {
                        { scrollBehavior.state.overscrollOffset = it }
                    } else {
                        null
                    },
                )
                .miuixPageNestedScroll(scrollBehavior),
            contentPadding = contentPadding,
        ) {
            // SEGMENTED SWITCHER: Camera | Album | Lab
            item(key = "miuix_camera_album_segment") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MiuixPillChip(
                        label = "${stringResource(CoreR.string.segment_camera)} · ${cfg.activeSafeFeatureCount() + cfg.activeExperimentalFeatureCount()}",
                        selected = selectedSegment == 0,
                        onClick = { onSegmentChange(0) },
                    )
                    MiuixPillChip(
                        label = "${stringResource(CoreR.string.segment_album)} · ${gCfg.activeFeatureCount()}",
                        selected = selectedSegment == 1,
                        onClick = { onSegmentChange(1) },
                    )
                    MiuixPillChip(
                        label = stringResource(CoreR.string.tab_cam_lab),
                        selected = selectedSegment == 2,
                        onClick = { onSegmentChange(2) },
                    )
                }
            }

            if (selectedSegment == 1) {
                item(key = "miuix_album_master") {
                    SmallTitle(text = stringResource(CoreR.string.section_album_master))
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_album_enable),
                            summary = stringResource(CoreR.string.pref_album_enable_desc),
                            checked = gCfg.galleryEnabled,
                            onCheckedChange = { v -> repository.updateGalleryConfig { it.copy(galleryEnabled = v) } },
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextButton(
                                text = stringResource(CoreR.string.preset_album_full),
                                onClick = {
                                    repository.applyGalleryPreset(GalleryPreset.FULL_UNLOCK)
                                    Toast.makeText(context, presetAppliedToast, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                            TextButton(
                                text = stringResource(CoreR.string.preset_album_stock),
                                onClick = {
                                    repository.applyGalleryPreset(GalleryPreset.STOCK)
                                    Toast.makeText(context, presetAppliedToast, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        ArrowPreference(
                            title = stringResource(CoreR.string.action_restart_gallery),
                            summary = stringResource(CoreR.string.action_restart_gallery_summary),
                            onClick = onRestartGallery,
                        )
                    }
                }

                item(key = "miuix_album_watermark_filter") {
                    SmallTitle(text = stringResource(CoreR.string.section_album_watermark_filter))
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_album_zeiss_wm),
                            summary = stringResource(CoreR.string.pref_album_zeiss_wm_desc),
                            checked = gCfg.zeissXSeriesWatermarks,
                            onCheckedChange = { v -> repository.updateGalleryConfig { it.copy(zeissXSeriesWatermarks = v) } },
                        )
                        val deviceLabel = cfg.customWatermarkDevice.ifBlank {
                            stringResource(CoreR.string.pref_album_sync_wm_device_empty)
                        }
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_album_sync_wm_device),
                            summary = stringResource(CoreR.string.pref_album_sync_wm_device_desc, deviceLabel),
                            checked = gCfg.syncWatermarkDeviceName,
                            onCheckedChange = { v -> repository.updateGalleryConfig { it.copy(syncWatermarkDeviceName = v) } },
                        )
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_album_remove_ai_wm),
                            summary = stringResource(CoreR.string.pref_album_remove_ai_wm_desc),
                            checked = gCfg.removeAiEditWatermark,
                            onCheckedChange = { v -> repository.updateGalleryConfig { it.copy(removeAiEditWatermark = v) } },
                        )
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_album_film_filters),
                            summary = stringResource(CoreR.string.pref_album_film_filters_desc),
                            checked = gCfg.flagshipFilmFilters,
                            onCheckedChange = { v -> repository.updateGalleryConfig { it.copy(flagshipFilmFilters = v) } },
                        )
                    }
                }

                item(key = "miuix_album_ai") {
                    SmallTitle(text = stringResource(CoreR.string.section_album_ai))
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_album_ai_erase),
                            summary = stringResource(CoreR.string.pref_album_ai_erase_desc),
                            checked = gCfg.aiEraseAndRepair,
                            onCheckedChange = { v -> repository.updateGalleryConfig { it.copy(aiEraseAndRepair = v) } },
                        )
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_album_ai_expand),
                            summary = stringResource(CoreR.string.pref_album_ai_expand_desc),
                            checked = gCfg.aiExpandAndMagicMove,
                            onCheckedChange = { v -> repository.updateGalleryConfig { it.copy(aiExpandAndMagicMove = v) } },
                        )
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_album_ai_clarity),
                            summary = stringResource(CoreR.string.pref_album_ai_clarity_desc),
                            checked = gCfg.aiUltraClearAndPortrait,
                            onCheckedChange = { v -> repository.updateGalleryConfig { it.copy(aiUltraClearAndPortrait = v) } },
                        )
                    }
                }

                item(key = "miuix_album_media") {
                    SmallTitle(text = stringResource(CoreR.string.section_album_media))
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_album_live_audio),
                            summary = stringResource(CoreR.string.pref_album_live_audio_desc),
                            checked = gCfg.livePhotoAndAudioAi,
                            onCheckedChange = { v -> repository.updateGalleryConfig { it.copy(livePhotoAndAudioAi = v) } },
                        )
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_album_hdr_video),
                            summary = stringResource(CoreR.string.pref_album_hdr_video_desc),
                            checked = gCfg.proHdrLogAndVideo,
                            onCheckedChange = { v -> repository.updateGalleryConfig { it.copy(proHdrLogAndVideo = v) } },
                        )
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_album_lossless_export),
                            summary = stringResource(CoreR.string.pref_album_lossless_export_desc),
                            checked = gCfg.losslessExportQuality,
                            onCheckedChange = { v -> repository.updateGalleryConfig { it.copy(losslessExportQuality = v) } },
                        )
                    }
                }
            } else {
            // CAMERA MASTER & PRESETS
            item(key = "miuix_camera_master") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_master_enable),
                        summary = stringResource(CoreR.string.pref_master_enable_desc),
                        checked = cfg.masterEnabled,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(masterEnabled = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_auto_safe_mode),
                        summary = stringResource(CoreR.string.pref_auto_safe_mode_desc),
                        checked = cfg.autoSafeModeEnabled,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(autoSafeModeEnabled = v) } },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            text = stringResource(CoreR.string.preset_safe),
                            onClick = {
                                repository.applyPreset(CameraPreset.SAFE_BOOST)
                                Toast.makeText(context, presetAppliedToast, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                        TextButton(
                            text = stringResource(CoreR.string.preset_pro),
                            onClick = {
                                repository.applyPreset(CameraPreset.PRO_CREATOR)
                                Toast.makeText(context, presetAppliedToast, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = stringResource(CoreR.string.preset_stock),
                            onClick = {
                                repository.applyPreset(CameraPreset.STOCK)
                                Toast.makeText(context, presetAppliedToast, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // QUICK ZOOM BAR & FOCAL LENGTHS
            item(key = "miuix_zoom_shortcuts") {
                SmallTitle(text = stringResource(CoreR.string.section_zoom_shortcuts))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_zoom_4x_10x),
                        summary = stringResource(CoreR.string.pref_zoom_4x_10x_desc),
                        checked = cfg.zoomShortcuts4x10x,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(zoomShortcuts4x10x = v) } },
                    )
                    GlassDropdownPreference(
                        backdrop = backdrop,
                        title = stringResource(CoreR.string.pref_zoom_preset),
                        items = zoomPresetOptions,
                        selectedIndex = cfg.zoomPresetProfile.coerceIn(0, zoomPresetOptions.lastIndex),
                        onSelectedIndexChange = { idx ->
                            repository.updateCameraConfig {
                                it.copy(
                                    zoomPresetProfile = idx,
                                    zoomShortcuts4x10x = idx > 0 || it.zoomShortcuts4x10x,
                                )
                            }
                        },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_zoom_focal_style),
                        summary = stringResource(CoreR.string.pref_zoom_focal_style_desc),
                        checked = cfg.zoomFocalLengthSwitch,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(zoomFocalLengthSwitch = v) } },
                    )
                }
            }

            // 3D LUT COLOR STUDIO (LEICA + FILM + CUSTOM .CUBE)
            item(key = "miuix_leica_color") {
                SmallTitle(text = stringResource(CoreR.string.section_leica_color))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    GlassDropdownPreference(
                        backdrop = backdrop,
                        title = stringResource(CoreR.string.pref_leica_profile),
                        summary = stringResource(CoreR.string.pref_leica_profile_desc),
                        items = leicaProfileOptions,
                        selectedIndex = cfg.leicaColorProfile.coerceIn(0, leicaProfileOptions.lastIndex),
                        onSelectedIndexChange = { idx ->
                            repository.updateCameraConfig { it.copy(leicaColorProfile = idx) }
                        },
                    )
                    ArrowPreference(
                        title = stringResource(CoreR.string.pref_import_cube),
                        summary = if (cfg.customLutName.isBlank()) {
                            stringResource(CoreR.string.pref_import_cube_desc_empty)
                        } else {
                            stringResource(CoreR.string.pref_import_cube_desc_loaded, cfg.customLutName)
                        },
                        onClick = { cubePickerLauncher.launch(arrayOf("*/*")) },
                    )
                    AnimatedVisibility(visible = cfg.customLutName.isNotBlank()) {
                        ArrowPreference(
                            title = stringResource(CoreR.string.pref_clear_cube),
                            onClick = { repository.clearCustomCubeLut() },
                        )
                    }
                    AnimatedVisibility(visible = cfg.leicaColorProfile > 0) {
                        GlassDropdownPreference(
                            backdrop = backdrop,
                            title = stringResource(CoreR.string.pref_leica_slot),
                            items = leicaSlotOptions,
                            selectedIndex = cfg.leicaTargetSlot.coerceIn(0, leicaSlotOptions.lastIndex),
                            onSelectedIndexChange = { idx ->
                                repository.updateCameraConfig { it.copy(leicaTargetSlot = idx) }
                            },
                        )
                    }
                }
            }

            // WATERMARK STUDIO & FLAGSHIP FRAMES
            item(key = "miuix_watermark_studio") {
                SmallTitle(text = stringResource(CoreR.string.section_watermark_studio))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_wm_flagship_templates),
                        summary = stringResource(CoreR.string.pref_wm_flagship_templates_desc),
                        checked = cfg.watermarkFlagshipTemplates,
                        onCheckedChange = { v ->
                            repository.updateCameraConfig { it.copy(watermarkFlagshipTemplates = v) }
                        },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_wm_custom_enable),
                        summary = stringResource(CoreR.string.pref_wm_custom_enable_desc),
                        checked = cfg.customWatermarkEnabled,
                        onCheckedChange = { v ->
                            repository.updateCameraConfig { it.copy(customWatermarkEnabled = v) }
                        },
                    )
                    AnimatedVisibility(visible = cfg.customWatermarkEnabled) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(CoreR.string.pref_wm_quick_presets),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items(CameraConfig.WATERMARK_BRAND_PRESETS) { (chipLabel, dev, slogan) ->
                                    MiuixPillChip(
                                        label = chipLabel,
                                        selected = cfg.customWatermarkDevice == dev && cfg.customWatermarkSlogan == slogan,
                                        onClick = {
                                            repository.updateCameraConfig {
                                                it.copy(
                                                    customWatermarkDevice = dev,
                                                    customWatermarkSlogan = slogan,
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                            MiuixTextInputField(
                                value = cfg.customWatermarkDevice,
                                onValueChange = { txt ->
                                    repository.updateCameraConfig { it.copy(customWatermarkDevice = txt) }
                                },
                                placeholder = stringResource(CoreR.string.pref_wm_device_hint),
                            )
                            MiuixTextInputField(
                                value = cfg.customWatermarkSlogan,
                                onValueChange = { txt ->
                                    repository.updateCameraConfig { it.copy(customWatermarkSlogan = txt) }
                                },
                                placeholder = stringResource(CoreR.string.pref_wm_slogan_hint),
                            )
                        }
                    }
                }
            }

            // TIER 1: Quality, Audio, Battery & Thermal
            item(key = "miuix_tier1_quality") {
                SmallTitle(text = stringResource(CoreR.string.section_tier1_quality))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_h265_bitrate),
                        summary = stringResource(CoreR.string.pref_h265_bitrate_desc),
                        checked = cfg.unlockH265Bitrate,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(unlockH265Bitrate = v) } },
                    )
                    AnimatedVisibility(visible = cfg.unlockH265Bitrate) {
                        SliderPreference(
                            title = stringResource(CoreR.string.pref_h265_ratio),
                            value = cfg.h265BitrateRatio,
                            onValueChange = { v ->
                                val snapped = (v * 20f).roundToInt() / 20f
                                repository.updateCameraConfig { it.copy(h265BitrateRatio = snapped) }
                            },
                            valueRange = 0.50f..1.50f,
                            steps = 19,
                            hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                            valueText = "%.2f×".format(cfg.h265BitrateRatio),
                        )
                    }
                    val bitrateSliderVal = if (cfg.customVideoBitrateMbps == 0) 30f else cfg.customVideoBitrateMbps.toFloat()
                    SliderPreference(
                        title = stringResource(CoreR.string.pref_custom_bitrate),
                        value = bitrateSliderVal,
                        onValueChange = { v ->
                            val mbps = (v / 10f).roundToInt() * 10
                            repository.updateCameraConfig {
                                it.copy(customVideoBitrateMbps = if (mbps <= 30) 0 else mbps)
                            }
                        },
                        valueRange = 30f..150f,
                        steps = 11,
                        hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                        valueText = if (cfg.customVideoBitrateMbps == 0) {
                            stringResource(CoreR.string.pref_custom_bitrate_auto)
                        } else {
                            "${cfg.customVideoBitrateMbps} Mbps"
                        },
                    )
                    val audioIdx = CameraConfig.VIDEO_AUDIO_BITRATES.indexOf(cfg.videoAudioBitrateKbps).coerceAtLeast(0)
                    GlassDropdownPreference(
                        backdrop = backdrop,
                        title = stringResource(CoreR.string.pref_video_audio_bitrate),
                        summary = stringResource(CoreR.string.pref_video_audio_bitrate_desc),
                        items = audioBitrateOptions,
                        selectedIndex = audioIdx,
                        onSelectedIndexChange = { idx ->
                            val kbps = CameraConfig.VIDEO_AUDIO_BITRATES.getOrElse(idx) { 0 }
                            repository.updateCameraConfig { it.copy(videoAudioBitrateKbps = kbps) }
                        },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_full_range),
                        summary = stringResource(CoreR.string.pref_full_range_desc),
                        checked = cfg.fullRangeColor,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(fullRangeColor = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_jpeg_quality),
                        summary = stringResource(CoreR.string.pref_jpeg_quality_desc),
                        checked = cfg.jpegQualityOverride,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(jpegQualityOverride = v) } },
                    )
                    AnimatedVisibility(visible = cfg.jpegQualityOverride) {
                        SliderPreference(
                            title = stringResource(CoreR.string.pref_jpeg_quality_level),
                            value = cfg.jpegQuality.toFloat(),
                            onValueChange = { v ->
                                repository.updateCameraConfig { it.copy(jpegQuality = v.roundToInt()) }
                            },
                            valueRange = 85f..100f,
                            steps = 14,
                            hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                            valueText = "${cfg.jpegQuality}%",
                        )
                    }
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_ultra_hdr),
                        summary = stringResource(CoreR.string.pref_ultra_hdr_desc),
                        checked = cfg.ultraHdrUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(ultraHdrUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_low_battery_unlock),
                        summary = stringResource(CoreR.string.pref_low_battery_unlock_desc),
                        checked = cfg.lowBatteryUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(lowBatteryUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_thermal_relax),
                        summary = stringResource(CoreR.string.pref_thermal_relax_desc),
                        checked = cfg.thermalRelaxEnabled,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(thermalRelaxEnabled = v) } },
                    )
                    AnimatedVisibility(visible = cfg.thermalRelaxEnabled) {
                        SliderPreference(
                            title = stringResource(CoreR.string.pref_thermal_offset),
                            value = cfg.thermalOffsetC.toFloat(),
                            onValueChange = { v ->
                                repository.updateCameraConfig { it.copy(thermalOffsetC = v.roundToInt()) }
                            },
                            valueRange = 1f..8f,
                            steps = 6,
                            hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                            valueText = "+${cfg.thermalOffsetC}°C",
                        )
                    }
                }
            }

            // TIER 1: ZEISS & Verified PD2453 Flagship Unlocks
            item(key = "miuix_tier1_features") {
                SmallTitle(text = stringResource(CoreR.string.section_tier1_features))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_zeiss_unlock),
                        summary = stringResource(CoreR.string.pref_zeiss_unlock_desc),
                        checked = cfg.zeissUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(zeissUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_horizon_eis),
                        summary = stringResource(CoreR.string.pref_horizon_eis_desc),
                        checked = cfg.horizonEisUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(horizonEisUnlock = v) } },
                    )
                    AnimatedVisibility(visible = cfg.horizonEisUnlock) {
                        GlassDropdownPreference(
                            backdrop = backdrop,
                            title = stringResource(CoreR.string.pref_horizon_version),
                            items = horizonOptions,
                            selectedIndex = if (cfg.horizonStableVersion >= 7) 1 else 0,
                            onSelectedIndexChange = { idx ->
                                repository.updateCameraConfig {
                                    it.copy(horizonStableVersion = if (idx == 1) 7 else 4)
                                }
                            },
                        )
                    }
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_hires_motion_snap),
                        summary = stringResource(CoreR.string.pref_hires_motion_snap_desc),
                        checked = cfg.highResAndMotionSnapUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(highResAndMotionSnapUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_pro_night_hdr),
                        summary = stringResource(CoreR.string.pref_pro_night_hdr_desc),
                        checked = cfg.proNightHdrUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(proNightHdrUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_pro_flash_torch),
                        summary = stringResource(CoreR.string.pref_pro_flash_torch_desc),
                        checked = cfg.proFlashTorchUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(proFlashTorchUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_pro_portrait_studio),
                        summary = stringResource(CoreR.string.pref_pro_portrait_studio_desc),
                        checked = cfg.proPortraitStudioUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(proPortraitStudioUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_viewfinder_ux_pro),
                        summary = stringResource(CoreR.string.pref_viewfinder_ux_pro_desc),
                        checked = cfg.viewfinderUxProUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(viewfinderUxProUnlock = v) } },
                    )
                }
            }

            // SHUTTER BUTTON, SOUND MOD, SOUND WAVE & CAMERA UI BLUR
            item(key = "miuix_shutter_ux") {
                SmallTitle(text = stringResource(CoreR.string.section_shutter_ux))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    GlassDropdownPreference(
                        backdrop = backdrop,
                        title = stringResource(CoreR.string.pref_shutter_sound_mode),
                        summary = stringResource(CoreR.string.pref_shutter_sound_mode_desc),
                        items = shutterSoundOptions,
                        selectedIndex = cfg.shutterSoundMode.coerceIn(0, shutterSoundOptions.lastIndex),
                        onSelectedIndexChange = { idx ->
                            repository.updateCameraConfig { it.copy(shutterSoundMode = idx) }
                        },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_camera_ui_blur),
                        summary = stringResource(CoreR.string.pref_camera_ui_blur_desc),
                        checked = cfg.cameraUiBlurEnabled,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(cameraUiBlurEnabled = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_shutter_wave),
                        summary = stringResource(CoreR.string.pref_shutter_wave_desc),
                        checked = cfg.shutterWaveVisualOnly,
                        onCheckedChange = { v ->
                            repository.updateCameraConfig { it.copy(shutterWaveVisualOnly = v) }
                        },
                    )
                    AnimatedVisibility(visible = cfg.shutterWaveVisualOnly) {
                        Column {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(CoreR.string.pref_shutter_wave_color),
                                    style = MiuixTheme.textStyles.body1,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    items(CameraConfig.SHUTTER_WAVE_COLORS) { (_, argb) ->
                                        val isSelected = cfg.shutterWaveColorArgb == argb
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color(argb))
                                                .border(
                                                    width = if (isSelected) 3.dp else 1.dp,
                                                    color = if (isSelected) {
                                                        MiuixTheme.colorScheme.primary
                                                    } else {
                                                        MiuixTheme.colorScheme.outline.copy(alpha = 0.5f)
                                                    },
                                                    shape = CircleShape,
                                                )
                                                .clickable {
                                                    repository.updateCameraConfig {
                                                        it.copy(shutterWaveColorArgb = argb)
                                                    }
                                                },
                                        )
                                    }
                                }
                            }
                            val barVal = if (cfg.shutterWaveBarCount == 0) 2f else cfg.shutterWaveBarCount.toFloat()
                            SliderPreference(
                                title = stringResource(CoreR.string.pref_shutter_wave_bars),
                                value = barVal,
                                onValueChange = { v ->
                                    val bars = v.roundToInt()
                                    repository.updateCameraConfig {
                                        it.copy(shutterWaveBarCount = if (bars <= 2) 0 else bars)
                                    }
                                },
                                valueRange = 2f..9f,
                                steps = 6,
                                hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                                valueText = if (cfg.shutterWaveBarCount == 0) {
                                    stringResource(CoreR.string.pref_shutter_wave_bars_auto)
                                } else {
                                    "${cfg.shutterWaveBarCount}"
                                },
                            )
                        }
                    }
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_float_shutter),
                        summary = stringResource(CoreR.string.pref_float_shutter_desc),
                        checked = cfg.floatShutterUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(floatShutterUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_max_burst),
                        summary = stringResource(CoreR.string.pref_max_burst_desc),
                        checked = cfg.maxBurstUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(maxBurstUnlock = v) } },
                    )
                }
            }

            // TIER 2: Experimental HAL Unlocks
            item(key = "miuix_tier2_hal") {
                SmallTitle(text = stringResource(CoreR.string.section_tier2_hal))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    val enhanceIndex = CameraConfig.ENHANCE_VERSIONS.indexOf(cfg.videoEnhanceVersion).coerceAtLeast(0)
                    GlassDropdownPreference(
                        backdrop = backdrop,
                        title = stringResource(CoreR.string.pref_video_enhance_ver),
                        summary = stringResource(CoreR.string.pref_video_enhance_ver_desc),
                        items = enhanceOptions,
                        selectedIndex = enhanceIndex,
                        onSelectedIndexChange = { idx ->
                            val ver = CameraConfig.ENHANCE_VERSIONS.getOrElse(idx) { "DEFAULT" }
                            repository.updateCameraConfig { it.copy(videoEnhanceVersion = ver) }
                        },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_pro_video_log),
                        summary = stringResource(CoreR.string.pref_pro_video_log_desc),
                        checked = cfg.proVideoLogUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(proVideoLogUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_pro_raw),
                        summary = stringResource(CoreR.string.pref_pro_raw_desc),
                        checked = cfg.proRawUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(proRawUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_video_120fps),
                        summary = stringResource(CoreR.string.pref_video_120fps_desc),
                        checked = cfg.video120FpsUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(video120FpsUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_ai_audio_zoom),
                        summary = stringResource(CoreR.string.pref_ai_audio_zoom_desc),
                        checked = cfg.aiAudioZoomUnlock,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(aiAudioZoomUnlock = v) } },
                    )
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_extra_flagship),
                        summary = stringResource(CoreR.string.pref_extra_flagship_desc),
                        checked = cfg.extraFlagshipTweaks,
                        onCheckedChange = { v -> repository.updateCameraConfig { it.copy(extraFlagshipTweaks = v) } },
                    )
                }
            }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        VerticalScrollBar(
            adapter = rememberScrollBarAdapter(listState),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(),
            trackPadding = contentPadding,
            topAppBarScrollBehavior = scrollBehavior.takeIf { appearance.showTopAppBar },
        )
    }
}
