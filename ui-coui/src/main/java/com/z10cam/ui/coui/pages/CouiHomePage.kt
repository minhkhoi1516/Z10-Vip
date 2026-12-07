@file:OptIn(ExperimentalScrollBarApi::class)

package com.z10cam.ui.coui.pages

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
import com.z10cam.ui.coui.CouiActionPill
import com.z10cam.ui.coui.CouiPillChip
import com.z10cam.ui.coui.CouiZ10Icons
import com.z10cam.ui.coui.LocalCouiAppearance
import com.z10cam.ui.coui.couiPageNestedScroll
import com.z10cam.ui.coui.studio.CouiStudioHeroMediaLayer
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.ScrollBehavior
import io.github.suqi8.coui.kmp.basic.SmallTitle
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.VerticalScrollBar
import io.github.suqi8.coui.kmp.basic.rememberScrollBarAdapter
import io.github.suqi8.coui.kmp.interfaces.ExperimentalScrollBarApi
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.launch

@Composable
fun CouiHomePage(
    repository: ConfigRepository,
    outerPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onNavigateTab: (Int) -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appearance = LocalCouiAppearance.current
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
            modifier = Modifier
                .fillMaxSize()
                .then(if (appearance.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
                .overScrollVertical()
                .couiPageNestedScroll(scrollBehavior),
            contentPadding = contentPadding,
        ) {
            // 1. Clean Hero Status Card (supports Classic / Immersive + Image / Dynamic MP4 backdrop)
            item(key = "hero_status") {
                val studio = appearance.studio
                val hasHeroMedia = studio.hasActiveHeroMedia
                val isImmersive = studio.heroCardStyle == 1
                val accent = if (status.serviceBound) Color(0xFF2E9E5B) else Color(0xFFD96B27)
                val titleColor = if (hasHeroMedia) Color.White else accent
                val subTextColor = if (hasHeroMedia) Color.White.copy(alpha = 0.86f) else COUITheme.colorScheme.labelSecondary
                val statTextColor = if (hasHeroMedia) Color(0xFF8BE9FD) else COUITheme.colorScheme.primary

                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 14.dp),
                ) {
                    val minCardHeight = when {
                        isImmersive -> 172.dp
                        hasHeroMedia -> 136.dp
                        else -> 108.dp
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = minCardHeight),
                        contentAlignment = if (isImmersive) Alignment.BottomStart else Alignment.CenterStart,
                    ) {
                        if (hasHeroMedia) {
                            CouiStudioHeroMediaLayer(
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
                                    style = COUITheme.textStyles.bodyM,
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

            // 1.5 Live Read-Only Hardware Telemetry (CPU / GPU / RAM / Power — RESUMED-only)
            item(key = "coui_hw_monitor") {
                CouiHardwareMonitorSection()
            }

            // 2. Conditional Safe Mode / Conflict Warnings (only shown if triggered)
            if (telemetry.safeModeActive && !appearance.studio.hideHomeWarnings) {
                item(key = "safe_mode_banner") {
                    Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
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
                                style = COUITheme.textStyles.bodyM,
                                color = COUITheme.colorScheme.labelPrimary,
                            )
                            CouiActionPill(
                                label = stringResource(CoreR.string.safe_mode_exit_btn),
                                primary = true,
                                onClick = { repository.resetSafeMode() },
                            )
                        }
                    }
                }
            }

            if (status.vivoToolInstalled && !appPrefs.dismissedVivoToolNotice) {
                item(key = "vivotool_conflict") {
                    Card(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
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
                                CouiPillChip(
                                    label = stringResource(CoreR.string.btn_close),
                                    selected = false,
                                    onClick = { repository.dismissVivoToolNotice() },
                                )
                            }
                            Text(
                                text = stringResource(CoreR.string.conflict_vivotool_desc),
                                style = COUITheme.textStyles.bodyM,
                                color = COUITheme.colorScheme.labelPrimary,
                            )
                        }
                    }
                }
            }

            // 3. Clean 2x2 Unified Modules Grid
            item(key = "suite_grid") {
                val camCount = config.activeSafeFeatureCount() + config.activeExperimentalFeatureCount() + galleryConfig.activeFeatureCount()
                val gcCount = gameCubeConfig.activeRuleCount() + gameCubeConfig.activeGlobalFeatureCount()
                val oriCount = originConfig.activeFeatureCount()
                SmallTitle(text = stringResource(CoreR.string.home_suites_title))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CouiModuleTile(
                            title = stringResource(CoreR.string.home_suite_camera),
                            subtitle = if (config.masterEnabled || galleryConfig.galleryEnabled) {
                                stringResource(CoreR.string.home_active_fmt, camCount)
                            } else {
                                stringResource(CoreR.string.home_off)
                            },
                            icon = CouiZ10Icons.Camera,
                            active = config.masterEnabled || galleryConfig.galleryEnabled,
                            onClick = { onNavigateTab(1) },
                            modifier = Modifier.weight(1f),
                        )
                        CouiModuleTile(
                            title = stringResource(CoreR.string.home_suite_gamecube),
                            subtitle = if (gameCubeConfig.masterEnabled) {
                                stringResource(CoreR.string.home_active_fmt, gcCount)
                            } else {
                                stringResource(CoreR.string.home_off)
                            },
                            icon = CouiZ10Icons.Gamepad,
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
                        CouiModuleTile(
                            title = stringResource(CoreR.string.home_suite_origin),
                            subtitle = if (oriActive) {
                                stringResource(CoreR.string.home_active_fmt, oriCount)
                            } else {
                                stringResource(CoreR.string.home_off)
                            },
                            icon = CouiZ10Icons.OriginIsland,
                            active = oriActive,
                            onClick = { onNavigateTab(3) },
                            modifier = Modifier.weight(1f),
                        )
                        CouiModuleTile(
                            title = stringResource(CoreR.string.home_suite_studio),
                            subtitle = "COUI",
                            icon = CouiZ10Icons.Settings,
                            active = true,
                            onClick = { onNavigateTab(4) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // 4. Compact System Quick Actions & Diagnostics
            item(key = "quick_actions") {
                SmallTitle(text = stringResource(CoreR.string.home_system_tools_title))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 14.dp),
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
                            CouiActionPill(
                                label = stringResource(CoreR.string.action_soft_reboot),
                                primary = true,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.softReboot().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                            CouiActionPill(
                                label = stringResource(CoreR.string.action_restart_systemui),
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.restartSystemUi().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CouiActionPill(
                                label = stringResource(CoreR.string.action_restart_gamecube),
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.restartGameCube().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                            CouiActionPill(
                                label = stringResource(CoreR.string.action_restart_music),
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onClick = {
                                    scope.launch {
                                        val ok = RootToolkit.restartMusicWidget().ok
                                        Toast.makeText(context, if (ok) msgRootOk else msgRootFail, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                        Text(
                            text = stringResource(CoreR.string.home_soft_reboot_note),
                            fontSize = 11.sp,
                            color = COUITheme.colorScheme.labelSecondary,
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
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
        )
    }
}

@Composable
private fun CouiModuleTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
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
                            if (active) COUITheme.colorScheme.primary.copy(alpha = 0.14f)
                            else COUITheme.colorScheme.surfaceContainerHighest,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (active) COUITheme.colorScheme.primary else COUITheme.colorScheme.labelSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (active) Color(0xFF2E9E5B) else COUITheme.colorScheme.outline.copy(alpha = 0.4f)),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = COUITheme.colorScheme.labelPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = COUITheme.colorScheme.labelSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
