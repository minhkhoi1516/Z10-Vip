package com.z10cam.ui.coui.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.z10cam.core.R as CoreR
import com.z10cam.core.model.CouiAppearanceState
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.core.util.AppIconPreset
import com.z10cam.core.util.MediaBackdropStore
import com.z10cam.ui.coui.CouiActionPill
import com.z10cam.ui.coui.CouiKeyColors
import com.z10cam.ui.coui.CouiPillChip
import com.z10cam.ui.coui.CouiTextInputField
import com.z10cam.ui.coui.LocalCouiAppearance
import com.z10cam.ui.coui.LocalCouiSliderDragLock
import com.z10cam.ui.coui.couiLockPagerOnTouch
import com.z10cam.ui.coui.isCouiDarkTheme
import com.z10cam.ui.coui.opaqueOver
import com.z10cam.ui.coui.studio.CouiStudioBackdropLayer
import com.z10cam.ui.coui.studio.CouiStudioHeroMediaLayer
import com.z10cam.ui.coui.studio.rememberStudioTabBitmaps
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.Slider
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.ThemeColorSpec
import io.github.suqi8.coui.kmp.theme.ThemePaletteStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val CouiPaletteStyleLabels = ThemePaletteStyle.entries.map { it.name }
private val CouiColorSpecLabels = ThemeColorSpec.entries.map { it.name }
private val StudioVideoSpeeds = listOf(0.5f, 1.0f, 1.5f, 2.0f)

@Composable
fun CouiAppearanceStudioSection(
    repository: ConfigRepository,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appPrefs by repository.appPrefs.collectAsState()
    val appearance = LocalCouiAppearance.current
    val studio = appPrefs.sharedStudio
    val isDark = isCouiDarkTheme()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showLargePreview by remember { mutableStateOf(false) }
    var showImportThemeDialog by remember { mutableStateOf(false) }
    var importThemeText by remember { mutableStateOf("") }
    var pendingTabIconIndex by remember { mutableIntStateOf(-1) }

    val customTabBitmaps = rememberStudioTabBitmaps(studio.customTabIcons)

    val toastSaved = stringResource(CoreR.string.studio_media_saved)
    val toastFailed = stringResource(CoreR.string.studio_media_failed)
    val toastIconChanged = stringResource(CoreR.string.studio_toast_icon_changed)
    val toastThemeExported = stringResource(CoreR.string.studio_theme_exported)
    val toastThemeImported = stringResource(CoreR.string.studio_theme_imported)
    val toastImportFailFmt = stringResource(CoreR.string.toast_import_fail)

    val pickBgImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    MediaBackdropStore.importImage(context, uri, "studio_bg", maxDim = 1440)
                }
                if (saved != null) {
                    repository.updateSharedStudio { it.copy(bgMode = 2, bgImageFile = saved) }
                    Toast.makeText(context, toastSaved, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, toastFailed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val pickBgVideo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    MediaBackdropStore.importVideo(context, uri, "studio_bg_vid")
                }
                if (saved != null) {
                    repository.updateSharedStudio { it.copy(bgMode = 3, bgVideoFile = saved) }
                    Toast.makeText(context, toastSaved, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, toastFailed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val pickHeroImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    MediaBackdropStore.importImage(context, uri, "studio_hero", maxDim = 1080)
                }
                if (saved != null) {
                    repository.updateSharedStudio { it.copy(heroCardBgMode = 1, heroCardImageFile = saved) }
                    Toast.makeText(context, toastSaved, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, toastFailed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val pickHeroVideo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    MediaBackdropStore.importVideo(context, uri, "studio_hero_vid")
                }
                if (saved != null) {
                    repository.updateSharedStudio { it.copy(heroCardBgMode = 2, heroCardVideoFile = saved) }
                    Toast.makeText(context, toastSaved, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, toastFailed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val pickTabIcon = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val idx = pendingTabIconIndex
        if (uri != null && idx in 0..4) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    MediaBackdropStore.importImage(context, uri, "studio_tab_$idx", maxDim = 256)
                }
                if (saved != null) {
                    repository.updateSharedStudio {
                        it.copy(customTabIcons = it.customTabIcons + (idx to saved))
                    }
                    Toast.makeText(context, toastSaved, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, toastFailed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val tabLabels = listOf(
        stringResource(CoreR.string.studio_tab_colors),
        stringResource(CoreR.string.studio_tab_background),
        stringResource(CoreR.string.studio_tab_icon_text),
        stringResource(CoreR.string.studio_tab_hero),
        stringResource(CoreR.string.studio_tab_topbar),
        stringResource(CoreR.string.studio_tab_bottombar),
        stringResource(CoreR.string.studio_tab_gestures),
        stringResource(CoreR.string.studio_tab_details),
        stringResource(CoreR.string.studio_tab_backup),
    )

    val bottomTabNames = listOf(
        stringResource(CoreR.string.tab_home),
        stringResource(CoreR.string.tab_camera),
        stringResource(CoreR.string.tab_gamecube),
        stringResource(CoreR.string.tab_origin),
        stringResource(CoreR.string.tab_settings),
    )

    val colorModeLabels = listOf(
        stringResource(CoreR.string.studio_color_mode_system),
        stringResource(CoreR.string.studio_color_mode_light),
        stringResource(CoreR.string.studio_color_mode_dark),
        stringResource(CoreR.string.studio_color_mode_monet_system),
        stringResource(CoreR.string.studio_color_mode_monet_light),
        stringResource(CoreR.string.studio_color_mode_monet_dark),
        stringResource(CoreR.string.studio_color_mode_amoled),
    )
    val navBarStyleLabels = listOf(
        stringResource(CoreR.string.studio_nav_liquid_glass),
        stringResource(CoreR.string.studio_nav_floating_frosted),
        stringResource(CoreR.string.studio_nav_classic),
    )
    val navModeLabels = listOf(
        stringResource(CoreR.string.nav_mode_icon_text),
        stringResource(CoreR.string.nav_mode_icon_only),
        stringResource(CoreR.string.nav_mode_text_only),
        stringResource(CoreR.string.nav_mode_icon_selected),
    )
    val alignLabels = listOf(
        stringResource(CoreR.string.align_center),
        stringResource(CoreR.string.align_start),
        stringResource(CoreR.string.align_end),
    )
    val fabPosLabels = listOf(
        stringResource(CoreR.string.fab_pos_start),
        stringResource(CoreR.string.fab_pos_center),
        stringResource(CoreR.string.fab_pos_end),
        stringResource(CoreR.string.fab_pos_end_overlay),
    )
    val topBarStyleLabels = listOf(
        stringResource(CoreR.string.studio_topbar_standard_blur),
        stringResource(CoreR.string.studio_topbar_floating),
        stringResource(CoreR.string.studio_topbar_floating_glass),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Live Interactive Preview Card (renders live wallpaper / MP4 video WITH AUDIO when unmuted!)
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiMiniPhonePreview(
                    appearance = appearance,
                    appTitle = appPrefs.customHomeTitle.ifBlank { stringResource(CoreR.string.app_name) },
                    activeIcon = AppIconPreset.fromId(appPrefs.appIconId),
                    customTabBitmaps = customTabBitmaps,
                    isDark = isDark,
                    modifier = Modifier
                        .width(96.dp)
                        .height(172.dp)
                        .clickable { showLargePreview = true },
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(CoreR.string.studio_preview_title),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = COUITheme.colorScheme.labelPrimary,
                    )
                    Text(
                        text = "${stringResource(CoreR.string.ui_engine_coui)} · ${colorModeLabels.getOrElse(appearance.colorMode) { colorModeLabels.first() }}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = COUITheme.colorScheme.primary,
                    )
                    // Palette preview dots
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            COUITheme.colorScheme.primary,
                            COUITheme.colorScheme.secondary,
                            COUITheme.colorScheme.card.opaqueOver(COUITheme.colorScheme.background),
                            COUITheme.colorScheme.labelPrimary,
                        ).forEach { dot ->
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(dot)
                                    .border(1.dp, COUITheme.colorScheme.outline.copy(alpha = 0.35f), CircleShape),
                            )
                        }
                    }
                    Text(
                        text = stringResource(CoreR.string.studio_preview_hint),
                        fontSize = 11.sp,
                        color = COUITheme.colorScheme.labelSecondary,
                        maxLines = 2,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CouiPillChip(
                            label = stringResource(CoreR.string.studio_expand),
                            selected = true,
                            onClick = { showLargePreview = true },
                        )
                        if (studio.bgMode == 3 && studio.bgVideoFile.isNotBlank()) {
                            CouiPillChip(
                                label = if (studio.bgVideoMuted) "🔇" else "🔊",
                                selected = !studio.bgVideoMuted,
                                onClick = {
                                    repository.updateCouiStudio { it.copy(bgVideoMuted = !it.bgVideoMuted) }
                                },
                            )
                        }
                    }
                }
            }
        }

        // 2. 3x3 Segmented Studio Grid
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (rowIdx in 0..2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (colIdx in 0..2) {
                        val idx = rowIdx * 3 + colIdx
                        val isSel = selectedTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (isSel) {
                                        COUITheme.colorScheme.primary
                                    } else {
                                        COUITheme.colorScheme.card
                                    },
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSel) {
                                        COUITheme.colorScheme.primary
                                    } else {
                                        COUITheme.colorScheme.outline.copy(alpha = 0.14f)
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                )
                                .clickable { selectedTab = idx }
                                .padding(horizontal = 6.dp, vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tabLabels[idx],
                                fontSize = 12.sp,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSel) COUITheme.colorScheme.onPrimary else COUITheme.colorScheme.labelPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        // 3. Active Studio Tab Panel
        Card(modifier = Modifier.fillMaxWidth()) {
            when (selectedTab) {
                // TAB 0: COLORS & EFFECTS
                0 -> {
                    OverlayDropdownPreference(
                        title = stringResource(CoreR.string.pref_color_mode),
                        items = colorModeLabels,
                        selectedIndex = appearance.colorMode.coerceIn(0, colorModeLabels.lastIndex),
                        onSelectedIndexChange = { v -> repository.updateCouiAppearance { it.copy(colorMode = v) } },
                    )
                    AnimatedVisibility(visible = appearance.colorMode in 3..5) {
                        Column {
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            // Visual color swatch row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Index 0 = system wallpaper
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(COUITheme.colorScheme.surfaceContainerHighest)
                                        .border(
                                            width = if (appearance.seedIndex == 0) 2.5.dp else 1.dp,
                                            color = if (appearance.seedIndex == 0) COUITheme.colorScheme.primary else COUITheme.colorScheme.outline.copy(alpha = 0.3f),
                                            shape = CircleShape,
                                        )
                                        .clickable { repository.updateCouiAppearance { it.copy(seedIndex = 0) } },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("A", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = COUITheme.colorScheme.labelPrimary)
                                }
                                CouiKeyColors.forEachIndexed { i, (_, color) ->
                                    val seedIdx = i + 1
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                            .border(
                                                width = if (appearance.seedIndex == seedIdx) 3.dp else 1.dp,
                                                color = if (appearance.seedIndex == seedIdx) COUITheme.colorScheme.labelPrimary else Color.Transparent,
                                                shape = CircleShape,
                                            )
                                            .clickable { repository.updateCouiAppearance { it.copy(seedIndex = seedIdx) } },
                                    )
                                }
                            }
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            OverlayDropdownPreference(
                                title = stringResource(CoreR.string.pref_palette_style),
                                items = CouiPaletteStyleLabels,
                                selectedIndex = appearance.paletteStyle.coerceIn(0, CouiPaletteStyleLabels.lastIndex),
                                onSelectedIndexChange = { v -> repository.updateCouiAppearance { it.copy(paletteStyle = v) } },
                            )
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            OverlayDropdownPreference(
                                title = stringResource(CoreR.string.pref_color_spec),
                                items = CouiColorSpecLabels,
                                selectedIndex = appearance.colorSpec.coerceIn(0, CouiColorSpecLabels.lastIndex),
                                onSelectedIndexChange = { v -> repository.updateCouiAppearance { it.copy(colorSpec = v) } },
                            )
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    OverlayDropdownPreference(
                        title = stringResource(CoreR.string.studio_text_contrast),
                        items = listOf(
                            stringResource(CoreR.string.studio_contrast_follow),
                            stringResource(CoreR.string.studio_contrast_dark_white),
                            stringResource(CoreR.string.studio_contrast_light_black),
                            stringResource(CoreR.string.studio_contrast_boost_sec),
                        ),
                        selectedIndex = studio.textContrastPreset.coerceIn(0, 3),
                        onSelectedIndexChange = { v -> repository.updateCouiStudio { it.copy(textContrastPreset = v) } },
                    )
                    if (studio.hasActiveBackground) {
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        CouiStudioSliderRow(
                            label = stringResource(CoreR.string.studio_brightness),
                            valueText = "${(studio.bgBrightness * 100f).roundToInt()}%",
                            value = studio.bgBrightness,
                            range = -0.35f..0.35f,
                            onValueChange = { v -> repository.updateCouiStudio { it.copy(bgBrightness = v) } },
                        )
                        CouiStudioSliderRow(
                            label = stringResource(CoreR.string.studio_contrast),
                            valueText = "${(studio.bgContrast * 100f).roundToInt()}%",
                            value = studio.bgContrast,
                            range = 0.6f..1.6f,
                            onValueChange = { v -> repository.updateCouiStudio { it.copy(bgContrast = v) } },
                        )
                        CouiStudioSliderRow(
                            label = stringResource(CoreR.string.studio_saturation),
                            valueText = "${(studio.bgSaturation * 100f).roundToInt()}%",
                            value = studio.bgSaturation,
                            range = 0f..1.8f,
                            onValueChange = { v -> repository.updateCouiStudio { it.copy(bgSaturation = v) } },
                        )
                    }
                }

                // TAB 1: BACKGROUND (STATIC IMAGE / SYSTEM WALLPAPER / DYNAMIC MP4 VIDEO)
                1 -> {
                    OverlayDropdownPreference(
                        title = stringResource(CoreR.string.studio_bg_mode),
                        items = listOf(
                            stringResource(CoreR.string.studio_bg_none),
                            stringResource(CoreR.string.studio_bg_system),
                            stringResource(CoreR.string.studio_bg_image),
                            stringResource(CoreR.string.studio_bg_video),
                        ),
                        selectedIndex = studio.bgMode.coerceIn(0, 3),
                        onSelectedIndexChange = { v -> repository.updateCouiStudio { it.copy(bgMode = v) } },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CouiActionPill(
                            label = stringResource(CoreR.string.studio_pick_image),
                            primary = studio.bgMode == 2,
                            modifier = Modifier.weight(1f),
                            onClick = { pickBgImage.launch(arrayOf("image/*")) },
                        )
                        CouiActionPill(
                            label = stringResource(CoreR.string.studio_pick_video),
                            primary = studio.bgMode == 3,
                            modifier = Modifier.weight(1f),
                            onClick = { pickBgVideo.launch(arrayOf("video/*")) },
                        )
                        if (studio.hasActiveBackground) {
                            CouiActionPill(
                                label = stringResource(CoreR.string.studio_clear_media),
                                onClick = {
                                    MediaBackdropStore.deleteFile(context, studio.bgImageFile)
                                    MediaBackdropStore.deleteFile(context, studio.bgVideoFile)
                                    repository.updateCouiStudio {
                                        it.copy(bgMode = 0, bgImageFile = "", bgVideoFile = "")
                                    }
                                },
                            )
                        }
                    }
                    if (studio.bgMode == 3) {
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SwitchPreference(
                            title = stringResource(CoreR.string.studio_video_mute),
                            checked = studio.bgVideoMuted,
                            onCheckedChange = { v -> repository.updateCouiStudio { it.copy(bgVideoMuted = v) } },
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(CoreR.string.studio_video_scale),
                                fontSize = 13.sp,
                                color = COUITheme.colorScheme.labelSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            CouiPillChip(
                                label = stringResource(CoreR.string.studio_video_fit),
                                selected = studio.bgVideoScaleMode == 0,
                                onClick = { repository.updateCouiStudio { it.copy(bgVideoScaleMode = 0) } },
                            )
                            CouiPillChip(
                                label = stringResource(CoreR.string.studio_video_fill),
                                selected = studio.bgVideoScaleMode != 0,
                                onClick = { repository.updateCouiStudio { it.copy(bgVideoScaleMode = 1) } },
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(CoreR.string.studio_video_speed),
                                fontSize = 13.sp,
                                color = COUITheme.colorScheme.labelSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            StudioVideoSpeeds.forEach { sp ->
                                CouiPillChip(
                                    label = "${sp}×",
                                    selected = kotlin.math.abs(studio.bgVideoSpeed - sp) < 0.05f,
                                    onClick = { repository.updateCouiStudio { it.copy(bgVideoSpeed = sp) } },
                                )
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    CouiStudioSliderRow(
                        label = stringResource(CoreR.string.studio_card_opacity),
                        valueText = "${(studio.cardOpacity * 100f).roundToInt()}%",
                        value = studio.cardOpacity,
                        range = 0.35f..1.0f,
                        onValueChange = { v -> repository.updateCouiStudio { it.copy(cardOpacity = v) } },
                    )
                    CouiStudioSliderRow(
                        label = stringResource(CoreR.string.studio_bg_blur),
                        valueText = "${studio.bgBlurRadius.roundToInt()} dp",
                        value = studio.bgBlurRadius,
                        range = 0f..40f,
                        onValueChange = { v -> repository.updateCouiStudio { it.copy(bgBlurRadius = v) } },
                    )
                    CouiStudioSliderRow(
                        label = stringResource(CoreR.string.studio_bg_dim),
                        valueText = "${(studio.bgDimAlpha * 100f).roundToInt()}%",
                        value = studio.bgDimAlpha,
                        range = 0f..0.80f,
                        onValueChange = { v -> repository.updateCouiStudio { it.copy(bgDimAlpha = v) } },
                    )
                }

                // TAB 2: ICON & TEXT (4 ADAPTIVE ANIME ICONS + CUSTOM HOME TITLE)
                2 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(CoreR.string.studio_app_icon),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = COUITheme.colorScheme.labelPrimary,
                        )
                        Text(
                            text = stringResource(CoreR.string.studio_app_icon_desc),
                            fontSize = 12.sp,
                            color = COUITheme.colorScheme.labelSecondary,
                        )
                        val activeIcon = AppIconPreset.fromId(appPrefs.appIconId)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AppIconPreset.entries.forEach { preset ->
                                val selected = preset == activeIcon
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) {
                                                COUITheme.colorScheme.primary.copy(alpha = 0.14f)
                                            } else {
                                                Color.Transparent
                                            },
                                        )
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) {
                                                COUITheme.colorScheme.primary
                                            } else {
                                                COUITheme.colorScheme.outline.copy(alpha = 0.20f)
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                        )
                                        .clickable {
                                            if (repository.setAppIcon(preset)) {
                                                Toast.makeText(context, toastIconChanged, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Image(
                                        painter = painterResource(preset.previewRes),
                                        contentDescription = preset.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(14.dp)),
                                    )
                                    Text(
                                        text = preset.displayName,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) COUITheme.colorScheme.primary else COUITheme.colorScheme.labelPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Text(
                            text = stringResource(CoreR.string.studio_custom_texts),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = COUITheme.colorScheme.labelPrimary,
                        )
                        CouiTextInputField(
                            value = appPrefs.customHomeTitle,
                            onValueChange = { v -> repository.setCustomHomeTexts(v, appPrefs.customHomeSubtitle) },
                            placeholder = stringResource(CoreR.string.studio_custom_title_hint),
                        )
                        CouiTextInputField(
                            value = appPrefs.customHomeSubtitle,
                            onValueChange = { v -> repository.setCustomHomeTexts(appPrefs.customHomeTitle, v) },
                            placeholder = stringResource(CoreR.string.studio_custom_subtitle_hint),
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        title = stringResource(CoreR.string.studio_show_full_status),
                        checked = studio.showFullDeviceStatus,
                        onCheckedChange = { v -> repository.updateCouiStudio { it.copy(showFullDeviceStatus = v) } },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        title = stringResource(CoreR.string.studio_hide_warnings),
                        checked = studio.hideHomeWarnings,
                        onCheckedChange = { v -> repository.updateCouiStudio { it.copy(hideHomeWarnings = v) } },
                    )
                }

                // TAB 3: HOME HERO CARD
                3 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(CoreR.string.studio_hero_style),
                            fontSize = 14.sp,
                            color = COUITheme.colorScheme.labelPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        CouiPillChip(
                            label = stringResource(CoreR.string.studio_hero_classic),
                            selected = studio.heroCardStyle == 0,
                            onClick = { repository.updateCouiStudio { it.copy(heroCardStyle = 0) } },
                        )
                        CouiPillChip(
                            label = stringResource(CoreR.string.studio_hero_immersive),
                            selected = studio.heroCardStyle == 1,
                            onClick = { repository.updateCouiStudio { it.copy(heroCardStyle = 1) } },
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CouiActionPill(
                            label = stringResource(CoreR.string.studio_pick_image),
                            primary = studio.heroCardBgMode == 1,
                            modifier = Modifier.weight(1f),
                            onClick = { pickHeroImage.launch(arrayOf("image/*")) },
                        )
                        CouiActionPill(
                            label = stringResource(CoreR.string.studio_pick_video),
                            primary = studio.heroCardBgMode == 2,
                            modifier = Modifier.weight(1f),
                            onClick = { pickHeroVideo.launch(arrayOf("video/*")) },
                        )
                        if (studio.hasActiveHeroMedia) {
                            CouiActionPill(
                                label = stringResource(CoreR.string.studio_clear_media),
                                onClick = {
                                    MediaBackdropStore.deleteFile(context, studio.heroCardImageFile)
                                    MediaBackdropStore.deleteFile(context, studio.heroCardVideoFile)
                                    repository.updateCouiStudio {
                                        it.copy(heroCardBgMode = 0, heroCardImageFile = "", heroCardVideoFile = "")
                                    }
                                },
                            )
                        }
                    }
                    if (studio.hasActiveHeroMedia) {
                        CouiStudioSliderRow(
                            label = stringResource(CoreR.string.studio_bg_dim),
                            valueText = "${(studio.heroCardDimAlpha * 100f).roundToInt()}%",
                            value = studio.heroCardDimAlpha,
                            range = 0f..0.80f,
                            onValueChange = { v -> repository.updateCouiStudio { it.copy(heroCardDimAlpha = v) } },
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        title = stringResource(CoreR.string.studio_hero_hide_badge),
                        checked = studio.hideHeroDecoration,
                        onCheckedChange = { v -> repository.updateCouiStudio { it.copy(hideHeroDecoration = v) } },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        title = stringResource(CoreR.string.studio_hero_hide_subtext),
                        checked = studio.hideHeroSubtext,
                        onCheckedChange = { v -> repository.updateCouiStudio { it.copy(hideHeroSubtext = v) } },
                    )
                }

                // TAB 4: TOP BAR
                4 -> {
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_show_topbar),
                        checked = appearance.showTopAppBar,
                        onCheckedChange = { v -> repository.updateCouiAppearance { it.copy(showTopAppBar = v) } },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    OverlayDropdownPreference(
                        title = stringResource(CoreR.string.pref_topbar_style),
                        items = topBarStyleLabels,
                        selectedIndex = appearance.topBarStyle.coerceIn(0, topBarStyleLabels.lastIndex),
                        onSelectedIndexChange = { v -> repository.updateCouiAppearance { it.copy(topBarStyle = v) } },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        title = stringResource(CoreR.string.studio_fade_scroll),
                        checked = studio.fadeControlsOnScroll,
                        onCheckedChange = { v -> repository.updateCouiStudio { it.copy(fadeControlsOnScroll = v) } },
                    )
                }

                // TAB 5: BOTTOM BAR & CUSTOM CHIBI TAB ICONS
                5 -> {
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_show_navbar),
                        checked = appearance.showNavigationBar,
                        onCheckedChange = { v -> repository.updateCouiAppearance { it.copy(showNavigationBar = v) } },
                    )
                    if (appearance.showNavigationBar) {
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        val navStyleIndex = when {
                            !appearance.useFloatingNavigationBar -> 2
                            appearance.floatingNavigationBarStyle == 1 -> 0
                            else -> 1
                        }
                        OverlayDropdownPreference(
                            title = stringResource(CoreR.string.pref_floating_navbar_style),
                            items = navBarStyleLabels,
                            selectedIndex = navStyleIndex,
                            onSelectedIndexChange = { idx ->
                                repository.updateCouiAppearance {
                                    when (idx) {
                                        0 -> it.copy(showNavigationBar = true, useFloatingNavigationBar = true, floatingNavigationBarStyle = 1)
                                        1 -> it.copy(showNavigationBar = true, useFloatingNavigationBar = true, floatingNavigationBarStyle = 0)
                                        else -> it.copy(showNavigationBar = true, useFloatingNavigationBar = false)
                                    }
                                }
                            },
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        OverlayDropdownPreference(
                            title = stringResource(CoreR.string.pref_navbar_mode),
                            items = navModeLabels,
                            selectedIndex = appearance.navigationBarMode.coerceIn(0, navModeLabels.lastIndex),
                            onSelectedIndexChange = { idx ->
                                repository.updateCouiAppearance { it.copy(navigationBarMode = idx) }
                            },
                        )
                        if (appearance.useFloatingNavigationBar && appearance.floatingNavigationBarStyle == 0) {
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            OverlayDropdownPreference(
                                title = stringResource(CoreR.string.pref_floating_navbar_pos),
                                items = alignLabels,
                                selectedIndex = appearance.floatingNavigationBarPosition.coerceIn(0, alignLabels.lastIndex),
                                onSelectedIndexChange = { idx ->
                                    repository.updateCouiAppearance { it.copy(floatingNavigationBarPosition = idx) }
                                },
                            )
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_show_nav_badge),
                            checked = appearance.showNavigationBarBadge,
                            onCheckedChange = { v -> repository.updateCouiAppearance { it.copy(showNavigationBarBadge = v) } },
                        )
                    }
                    if (isRuntimeShaderSupported()) {
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SwitchPreference(
                            title = stringResource(CoreR.string.pref_enable_blur),
                            checked = appearance.enableBlur,
                            onCheckedChange = { v -> repository.updateCouiAppearance { it.copy(enableBlur = v) } },
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(CoreR.string.studio_custom_tab_icons),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = COUITheme.colorScheme.labelPrimary,
                        )
                        bottomTabNames.forEachIndexed { idx, label ->
                            val bmp = customTabBitmaps[idx]
                            val hasCustom = studio.customTabIcons.containsKey(idx)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(COUITheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                                    .clickable {
                                        pendingTabIconIndex = idx
                                        pickTabIcon.launch(arrayOf("image/*"))
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(COUITheme.colorScheme.primary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = label,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Text(
                                            text = "${idx + 1}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = COUITheme.colorScheme.primary,
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = label,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = COUITheme.colorScheme.labelPrimary,
                                    )
                                    Text(
                                        text = stringResource(
                                            if (hasCustom) CoreR.string.studio_tab_icon_custom_set else CoreR.string.studio_tab_icon_default,
                                        ),
                                        fontSize = 11.sp,
                                        color = COUITheme.colorScheme.labelSecondary,
                                    )
                                }
                                if (hasCustom) {
                                    CouiPillChip(
                                        label = stringResource(CoreR.string.studio_clear_media),
                                        selected = false,
                                        onClick = {
                                            studio.customTabIcons[idx]?.let { MediaBackdropStore.deleteFile(context, it) }
                                            repository.updateCouiStudio {
                                                it.copy(customTabIcons = it.customTabIcons - idx)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // TAB 6: GESTURES & PAGE SCALE
                6 -> {
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_page_scroll),
                        checked = appearance.enablePageUserScroll,
                        onCheckedChange = { v -> repository.updateCouiAppearance { it.copy(enablePageUserScroll = v) } },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_scroll_haptic),
                        checked = appearance.enableScrollEndHaptic,
                        onCheckedChange = { v -> repository.updateCouiAppearance { it.copy(enableScrollEndHaptic = v) } },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    CouiDpiScaleControl(
                        currentScale = appearance.densityScale,
                        onCommitScale = { next ->
                            repository.updateCouiAppearance { it.copy(densityScale = next.coerceIn(0.75f, 1.25f)) }
                        },
                    )
                }

                // TAB 7: DETAILS
                7 -> {
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_enable_squircle),
                        checked = appearance.enableSquircle,
                        onCheckedChange = { v -> repository.updateCouiAppearance { it.copy(enableSquircle = v) } },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_show_fab),
                        checked = appearance.showFloatingActionButton,
                        onCheckedChange = { v -> repository.updateCouiAppearance { it.copy(showFloatingActionButton = v) } },
                    )
                    if (appearance.showFloatingActionButton) {
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        OverlayDropdownPreference(
                            title = stringResource(CoreR.string.pref_fab_pos),
                            items = fabPosLabels,
                            selectedIndex = appearance.floatingActionButtonPosition.coerceIn(0, fabPosLabels.lastIndex),
                            onSelectedIndexChange = { idx ->
                                repository.updateCouiAppearance { it.copy(floatingActionButtonPosition = idx) }
                            },
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_fps_monitor),
                        checked = appearance.showFPSMonitor,
                        onCheckedChange = { v -> repository.updateCouiAppearance { it.copy(showFPSMonitor = v) } },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        title = stringResource(CoreR.string.pref_keep_screen_on),
                        summary = stringResource(CoreR.string.pref_keep_screen_on_desc),
                        checked = studio.keepScreenOn,
                        onCheckedChange = { v -> repository.updateSharedStudio { it.copy(keepScreenOn = v) } },
                    )
                }

                // TAB 8: LOCAL OFFLINE THEME BACKUP
                else -> {
                    ArrowPreference(
                        title = stringResource(CoreR.string.studio_export_theme),
                        onClick = {
                            val raw = repository.exportLocalThemeJson()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Z10VipTheme", raw))
                            Toast.makeText(context, toastThemeExported, Toast.LENGTH_SHORT).show()
                        },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = stringResource(CoreR.string.studio_import_theme),
                        onClick = {
                            importThemeText = ""
                            showImportThemeDialog = true
                        },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = stringResource(CoreR.string.pref_reset_ui_style),
                        onClick = { repository.resetCouiAppearance() },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = stringResource(CoreR.string.studio_clear_all),
                        onClick = { repository.clearAllAppearanceAndMedia() },
                    )
                }
            }
        }
    }

    if (showLargePreview) {
        OverlayDialog(
            show = true,
            title = stringResource(CoreR.string.studio_preview_title),
            onDismissRequest = { showLargePreview = false },
            content = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CouiMiniPhonePreview(
                        appearance = appearance,
                        appTitle = appPrefs.customHomeTitle.ifBlank { stringResource(CoreR.string.app_name) },
                        activeIcon = AppIconPreset.fromId(appPrefs.appIconId),
                        customTabBitmaps = customTabBitmaps,
                        isDark = isDark,
                        modifier = Modifier
                            .width(210.dp)
                            .height(370.dp),
                    )
                    if (studio.bgMode == 3 && studio.bgVideoFile.isNotBlank()) {
                        CouiActionPill(
                            label = stringResource(
                                if (studio.bgVideoMuted) CoreR.string.studio_preview_unmute else CoreR.string.studio_preview_mute,
                            ),
                            primary = !studio.bgVideoMuted,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { repository.updateCouiStudio { it.copy(bgVideoMuted = !it.bgVideoMuted) } },
                        )
                    }
                    CouiActionPill(
                        label = stringResource(CoreR.string.btn_close),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showLargePreview = false },
                    )
                }
            },
        )
    }

    if (showImportThemeDialog) {
        OverlayDialog(
            show = true,
            title = stringResource(CoreR.string.studio_import_theme),
            onDismissRequest = { showImportThemeDialog = false },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CouiActionPill(
                        label = stringResource(CoreR.string.btn_paste_clipboard),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (clip.isNotBlank()) importThemeText = clip
                        },
                    )
                    CouiTextInputField(
                        value = importThemeText,
                        onValueChange = { importThemeText = it },
                        placeholder = "{ ... }",
                        singleLine = false,
                        maxLines = 6,
                    )
                    DialogButtonBar(
                        negative = DialogButtonBarAction(
                            text = stringResource(CoreR.string.btn_cancel),
                            onClick = { showImportThemeDialog = false },
                        ),
                        positive = DialogButtonBarAction(
                            text = stringResource(CoreR.string.btn_confirm),
                            onClick = {
                                repository.importLocalThemeJson(importThemeText)
                                    .onSuccess {
                                        Toast.makeText(context, toastThemeImported, Toast.LENGTH_SHORT).show()
                                        showImportThemeDialog = false
                                    }
                                    .onFailure { tr ->
                                        Toast.makeText(
                                            context,
                                            String.format(toastImportFailFmt, tr.message.orEmpty()),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                            },
                        ),
                    )
                }
            },
        )
    }
}

@Composable
private fun CouiDpiScaleControl(
    currentScale: Float,
    onCommitScale: (Float) -> Unit,
) {
    val lockPager = LocalCouiSliderDragLock.current
    val clamped = currentScale.coerceIn(0.75f, 1.25f)
    var draftScale by remember(clamped) { mutableFloatStateOf(clamped) }
    var textInput by remember(clamped) { mutableStateOf((clamped * 100f).roundToInt().toString()) }

    fun applyTypedInput() {
        val parsed = textInput.trim().toIntOrNull() ?: return
        val bounded = parsed.coerceIn(75, 125)
        textInput = bounded.toString()
        val next = bounded / 100f
        draftScale = next
        onCommitScale(next)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(CoreR.string.studio_page_scale),
                fontSize = 13.sp,
                color = COUITheme.colorScheme.labelPrimary,
            )
            Text(
                text = "${(draftScale * 100f).roundToInt()}%",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = COUITheme.colorScheme.primary,
            )
        }
        Box(modifier = Modifier.fillMaxWidth().couiLockPagerOnTouch(lockPager)) {
            Slider(
                value = draftScale.coerceIn(0.75f, 1.25f),
                onValueChange = { v ->
                    val pct = (v * 100f).roundToInt().coerceIn(75, 125)
                    draftScale = pct / 100f
                    textInput = pct.toString()
                },
                onValueChangeFinished = {
                    onCommitScale(draftScale)
                },
                valueRange = 0.75f..1.25f,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiTextInputField(
                value = textInput,
                onValueChange = { raw ->
                    textInput = raw.filter { it.isDigit() }.take(3)
                },
                placeholder = stringResource(CoreR.string.studio_dpi_hint),
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { applyTypedInput() }),
            )
            CouiPillChip(
                label = stringResource(CoreR.string.studio_dpi_apply),
                selected = true,
                onClick = { applyTypedInput() },
            )
            CouiPillChip(
                label = "100%",
                selected = (clamped * 100f).roundToInt() == 100,
                onClick = {
                    draftScale = 1.0f
                    textInput = "100"
                    onCommitScale(1.0f)
                },
            )
        }
    }
}

@Composable
private fun CouiStudioSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val lockPager = LocalCouiSliderDragLock.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, fontSize = 13.sp, color = COUITheme.colorScheme.labelPrimary)
            Text(text = valueText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = COUITheme.colorScheme.primary)
        }
        Box(modifier = Modifier.fillMaxWidth().couiLockPagerOnTouch(lockPager)) {
            Slider(
                value = value.coerceIn(range.start, range.endInclusive),
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                valueRange = range,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CouiMiniPhonePreview(
    appearance: CouiAppearanceState,
    appTitle: String,
    activeIcon: AppIconPreset,
    customTabBitmaps: Map<Int, ImageBitmap>,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val studio = appearance.studio
    val frameShape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .clip(frameShape)
            .background(COUITheme.colorScheme.background)
            .border(1.5.dp, COUITheme.colorScheme.outline.copy(alpha = 0.35f), frameShape),
    ) {
        if (studio.hasActiveBackground) {
            // Mute the mini-preview surface so it never echoes the full-screen background video audio
            CouiStudioBackdropLayer(
                studio = studio.copy(bgVideoMuted = true),
                isDark = isDark,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(7.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Mini top header + punch hole
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 18.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f)),
                )
                if (appearance.showTopAppBar) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Image(
                            painter = painterResource(activeIcon.previewRes),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(14.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                        Text(
                            text = appTitle,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = COUITheme.colorScheme.labelPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Mini Hero Status Card (shows live Hero Image/Video too!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (studio.heroCardStyle == 1) 54.dp else 42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(COUITheme.colorScheme.card),
            ) {
                if (studio.hasActiveHeroMedia) {
                    CouiStudioHeroMediaLayer(studio = studio, modifier = Modifier.fillMaxSize())
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = stringResource(CoreR.string.studio_preview_status_active),
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (studio.hasActiveHeroMedia) Color.White else COUITheme.colorScheme.primary,
                    )
                    if (!studio.hideHeroSubtext) {
                        Text(
                            text = stringResource(CoreR.string.studio_preview_device_sub),
                            fontSize = 6.sp,
                            color = if (studio.hasActiveHeroMedia) Color.White.copy(alpha = 0.8f) else COUITheme.colorScheme.labelSecondary,
                        )
                    }
                }
            }

            // Mini sample preference card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(COUITheme.colorScheme.card)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(COUITheme.colorScheme.labelPrimary.copy(alpha = 0.6f)),
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 14.dp, height = 8.dp)
                            .clip(CircleShape)
                            .background(COUITheme.colorScheme.primary),
                    )
                }
            }

            // Mini Bottom Bar faithful to showNavigationBar & useFloatingNavigationBar
            if (appearance.showNavigationBar) {
                val navShape = if (appearance.useFloatingNavigationBar) CircleShape else RoundedCornerShape(6.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(navShape)
                        .background(
                            COUITheme.colorScheme.card.opaqueOver(COUITheme.colorScheme.background)
                                .copy(alpha = if (appearance.useFloatingNavigationBar) 0.78f else 0.94f),
                        )
                        .border(0.75.dp, Color.White.copy(alpha = if (isDark) 0.16f else 0.35f), navShape)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (i in 0..4) {
                        val bmp = customTabBitmaps[i]
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(if (i == 0) 9.dp else 7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (i == 0) COUITheme.colorScheme.primary else COUITheme.colorScheme.labelSecondary.copy(alpha = 0.45f),
                                    ),
                            )
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
