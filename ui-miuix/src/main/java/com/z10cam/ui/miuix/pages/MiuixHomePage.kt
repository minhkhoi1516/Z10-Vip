@file:OptIn(ExperimentalScrollBarApi::class)

package com.z10cam.ui.miuix.pages

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.z10cam.core.R as CoreR
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.core.util.RootToolkit
import com.z10cam.ui.miuix.LocalMiuixAppearance
import com.z10cam.ui.miuix.miuixPageNestedScroll
import com.z10cam.ui.miuix.MiuixPillChip
import com.z10cam.ui.miuix.MiuixZ10Icons
import com.z10cam.ui.miuix.studio.MiuixStudioHeroMediaLayer
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun MiuixHomePage(
    repository: ConfigRepository,
    outerPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onNavigateTab: (Int) -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appearance = LocalMiuixAppearance.current
    val appPrefs by repository.appPrefs.collectAsState()
    val config by repository.cameraConfig.collectAsState()
    val galleryConfig by repository.galleryConfig.collectAsState()
    val gameCubeConfig by repository.gameCubeConfig.collectAsState()
    val originConfig by repository.originConfig.collectAsState()
    val status by repository.runtimeStatus.collectAsState()
    val telemetry by repository.telemetry.collectAsState()
    val galleryTelemetry by repository.galleryTelemetry.collectAsState()

    val listState = rememberLazyListState()
    val msgRootOk = stringResource(CoreR.string.toast_root_ok)
    val msgRootFail = stringResource(CoreR.string.toast_root_fail)

    val contentPadding = PaddingValues(
        top = outerPadding.calculateTopPadding() + 10.dp,
        bottom = outerPadding.calculateBottomPadding() + 24.dp,
    )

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
                    } else null,
                )
                .miuixPageNestedScroll(scrollBehavior),
            contentPadding = contentPadding,
        ) {
            // 1. Clean Hero Status Card
            item(key = "miuix_hero_status") {
                val studio = appearance.studio
                val hasHeroMedia = studio.hasActiveHeroMedia
                val isImmersive = studio.heroCardStyle == 1
                val accent = if (status.serviceBound) Color(0xFF2E9E5B) else Color(0xFFD96B27)
                val titleColor = if (hasHeroMedia) Color.White else accent
                val subTextColor = if (hasHeroMedia) Color.White.copy(alpha = 0.86f) else MiuixTheme.colorScheme.onSurfaceSecondary
                val statTextColor = if (hasHeroMedia) Color(0xFF8BE9FD) else MiuixTheme.colorScheme.primary

                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                    insideMargin = PaddingValues(0.dp),
                ) {
                    val minCardHeight = when {
                        isImmersive -> 168.dp
                        hasHeroMedia -> 134.dp
                        else -> 106.dp
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = minCardHeight),
                        contentAlignment = if (isImmersive) Alignment.BottomStart else Alignment.CenterStart,
                    ) {
                        if (hasHeroMedia) {
                            MiuixStudioHeroMediaLayer(
                                studio = studio,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = if (isImmersive) 22.dp else 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (status.serviceBound) {
                                        stringResource(CoreR.string.status_active)
                                    } else {
                                        stringResource(CoreR.string.status_inactive)
                                    },
                                    fontSize = if (isImmersive) 20.sp else 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = titleColor,
                                )
                                if (!studio.hideHeroDecoration) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(accent.copy(alpha = if (hasHeroMedia) 0.30f else 0.14f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = if (status.serviceBound) "API ${status.apiVersion}" else stringResource(CoreR.string.home_badge_inactive),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (hasHeroMedia) Color.White else accent,
                                        )
                                    }
                                }
                            }
                            if (!studio.hideHeroSubtext) {
                                Text(
                                    text = if (status.serviceBound) {
                                        "${status.frameworkName.ifBlank { "LSPosed" }} · ${status.deviceProduct} · ${status.deviceModel}"
                                    } else {
                                        stringResource(CoreR.string.status_scope_missing)
                                    },
                                    style = MiuixTheme.textStyles.body2,
                                    color = subTextColor,
                                )
                                if (studio.showFullDeviceStatus) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    Text(
                                        text = stringResource(
                                            CoreR.string.home_device_stats_fmt,
                                            telemetry.hookedCount,
                                            galleryTelemetry.hookedCount,
                                            status.activeScopeCount,
                                        ),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = statTextColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "miuix_hw_monitor") {
                MiuixHardwareMonitorSection()
            }

            if (telemetry.safeModeActive && !appearance.studio.hideHomeWarnings) {
                item(key = "miuix_safe_mode") {
                    Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFE53935).copy(alpha = 0.10f))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(CoreR.string.safe_mode_banner_title),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE53935),
                            )
                            Text(
                                text = stringResource(CoreR.string.safe_mode_banner_desc, telemetry.crashCount),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            TextButton(
                                text = stringResource(CoreR.string.safe_mode_exit_btn),
                                onClick = { repository.resetSafeMode() },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                        }
                    }
                }
            }

            if (status.vivoToolInstalled && !appPrefs.dismissedVivoToolNotice) {
                item(key = "miuix_conflict") {
                    Card(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFFFA000).copy(alpha = 0.10f))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(CoreR.string.conflict_vivotool_title),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFE65100),
                                )
                                MiuixPillChip(
                                    label = stringResource(CoreR.string.btn_close),
                                    selected = false,
                                    onClick = { repository.dismissVivoToolNotice() },
                                )
                            }
                            Text(
                                text = stringResource(CoreR.string.conflict_vivotool_desc),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // 3. Clean 2x2 Unified Modules Grid
            item(key = "miuix_suite_grid") {
                val camCount = config.activeSafeFeatureCount() + config.activeExperimentalFeatureCount() + galleryConfig.activeFeatureCount()
                val gcCount = gameCubeConfig.activeRuleCount() + gameCubeConfig.activeGlobalFeatureCount()
                val oriCount = originConfig.activeFeatureCount()
                SmallTitle(text = stringResource(CoreR.string.home_suites_title))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MiuixModuleTile(
                            title = stringResource(CoreR.string.home_suite_camera),
                            subtitle = if (config.masterEnabled || galleryConfig.galleryEnabled) {
                                stringResource(CoreR.string.home_active_fmt, camCount)
                            } else {
                                stringResource(CoreR.string.home_off)
                            },
                            icon = MiuixZ10Icons.Camera,
                            active = config.masterEnabled || galleryConfig.galleryEnabled,
                            onClick = { onNavigateTab(1) },
                            modifier = Modifier.weight(1f),
                        )
                        MiuixModuleTile(
                            title = stringResource(CoreR.string.home_suite_gamecube),
                            subtitle = if (gameCubeConfig.masterEnabled) {
                                stringResource(CoreR.string.home_active_fmt, gcCount)
                            } else {
                                stringResource(CoreR.string.home_off)
                            },
                            icon = MiuixZ10Icons.Gamepad,
                            active = gameCubeConfig.masterEnabled,
                            onClick = { onNavigateTab(2) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val oriActive = originConfig.masterEnabled || oriCount > 0
                        MiuixModuleTile(
                            title = stringResource(CoreR.string.home_suite_origin),
                            subtitle = if (oriActive) {
                                stringResource(CoreR.string.home_active_fmt, oriCount)
                            } else {
                                stringResource(CoreR.string.home_off)
                            },
                            icon = MiuixZ10Icons.OriginIsland,
                            active = oriActive,
                            onClick = { onNavigateTab(3) },
                            modifier = Modifier.weight(1f),
                        )
                        MiuixModuleTile(
                            title = stringResource(CoreR.string.home_suite_studio),
                            subtitle = "Miuix",
                            icon = MiuixZ10Icons.Settings,
                            active = true,
                            onClick = { onNavigateTab(4) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // 4. Compact System Quick Actions & Diagnostics
            item(key = "miuix_quick_actions") {
                SmallTitle(text = stringResource(CoreR.string.home_system_tools_title))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextButton(
                                text = stringResource(CoreR.string.action_soft_reboot),
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.softReboot().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                            TextButton(
                                text = stringResource(CoreR.string.action_restart_systemui),
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.restartSystemUi().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextButton(
                                text = stringResource(CoreR.string.action_restart_gamecube),
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.restartGameCube().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                            TextButton(
                                text = stringResource(CoreR.string.action_restart_music),
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.restartMusicWidget().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        Text(
                            text = stringResource(CoreR.string.home_soft_reboot_note),
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                    ArrowPreference(
                        title = stringResource(CoreR.string.action_open_diagnostics),
                        summary = stringResource(CoreR.string.home_scopes_status_fmt, status.activeScopeCount, telemetry.hookedCount, galleryTelemetry.hookedCount),
                        onClick = onOpenDiagnostics,
                    )
                }
            }

            item { Spacer(Modifier.height(10.dp)) }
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

@Composable
private fun MiuixModuleTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier, insideMargin = PaddingValues(0.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (active) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                            else MiuixTheme.colorScheme.surfaceContainerHigh,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (active) Color(0xFF2E9E5B) else MiuixTheme.colorScheme.outline.copy(alpha = 0.4f)),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
