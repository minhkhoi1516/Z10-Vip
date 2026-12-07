@file:OptIn(ExperimentalScrollBarApi::class)

package com.z10cam.ui.coui.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.z10cam.core.R as CoreR
import com.z10cam.core.model.HookEntryState
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.ui.coui.CouiActionPill
import com.z10cam.ui.coui.CouiPillChip
import com.z10cam.ui.coui.LocalCouiAppearance
import com.z10cam.ui.coui.couiPageNestedScroll
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.ScrollBehavior
import io.github.suqi8.coui.kmp.basic.SmallTitle
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.VerticalScrollBar
import io.github.suqi8.coui.kmp.basic.rememberScrollBarAdapter
import io.github.suqi8.coui.kmp.interfaces.ExperimentalScrollBarApi
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

@Composable
fun CouiDiagnosticsPage(
    repository: ConfigRepository,
    outerPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
) {
    val context = LocalContext.current
    val appearance = LocalCouiAppearance.current
    val camTelemetry by repository.telemetry.collectAsState()
    val galleryTelemetry by repository.galleryTelemetry.collectAsState()
    val status by repository.runtimeStatus.collectAsState()
    var selectedTarget by rememberSaveable { mutableIntStateOf(0) } // 0 = Camera, 1 = Album
    val telemetry = if (selectedTarget == 0) camTelemetry else galleryTelemetry

    val listState = rememberLazyListState()
    val copiedToast = stringResource(CoreR.string.toast_logs_copied)
    val contentPadding = PaddingValues(
        top = outerPadding.calculateTopPadding() + 10.dp,
        bottom = outerPadding.calculateBottomPadding() + 20.dp,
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
            item(key = "diag_actions") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CouiPillChip(
                                label = "${stringResource(CoreR.string.segment_camera)} (${camTelemetry.hookedCount})",
                                selected = selectedTarget == 0,
                                onClick = { selectedTarget = 0 },
                            )
                            CouiPillChip(
                                label = "${stringResource(CoreR.string.segment_album)} (${galleryTelemetry.hookedCount})",
                                selected = selectedTarget == 1,
                                onClick = { selectedTarget = 1 },
                            )
                        }
                        Text(
                            text = if (selectedTarget == 0) {
                                "${status.deviceProduct} · ${status.cameraVersionName.ifBlank { "com.android.camera" }}"
                            } else {
                                "${status.deviceProduct} · ${status.galleryVersionName.ifBlank { "com.vivo.gallery" }}"
                            },
                            fontWeight = FontWeight.SemiBold,
                            color = COUITheme.colorScheme.labelPrimary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CouiActionPill(
                                label = stringResource(CoreR.string.diag_refresh),
                                primary = true,
                                modifier = Modifier.weight(1f),
                                onClick = { repository.refreshEnvironment() },
                            )
                            CouiActionPill(
                                label = stringResource(CoreR.string.diag_copy_logs),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val label = if (selectedTarget == 0) "Camera" else "Album"
                                    val text = buildString {
                                        appendLine("Arya Z10 $label Diagnostics (${status.deviceProduct})")
                                        appendLine("Hooked=${telemetry.hookedCount}, Deopt=${telemetry.deoptimizedCount}, Failed=${telemetry.failedCount}, SafeMode=${telemetry.safeModeActive}")
                                        telemetry.logs.forEach { appendLine(it) }
                                    }
                                    cm.setPrimaryClip(ClipData.newPlainText("AryaZ10Logs", text))
                                    Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                                },
                            )
                            CouiActionPill(
                                label = stringResource(CoreR.string.diag_clear_logs),
                                onClick = {
                                    if (selectedTarget == 0) repository.clearTelemetryLogs()
                                    else repository.clearGalleryTelemetryLogs()
                                },
                            )
                        }
                    }
                }
            }

            item(key = "diag_hooks_header") {
                SmallTitle(text = "${stringResource(CoreR.string.diag_hook_list)} (${telemetry.entries.size})")
            }

            if (telemetry.entries.isEmpty()) {
                item(key = "diag_empty_hooks") {
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 14.dp),
                    ) {
                        Text(
                            text = if (selectedTarget == 0) {
                                stringResource(CoreR.string.status_no_telemetry)
                            } else {
                                stringResource(CoreR.string.status_gallery_no_telemetry)
                            },
                            style = COUITheme.textStyles.bodyM,
                            color = COUITheme.colorScheme.labelSecondary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(telemetry.entries.take(120)) { entry ->
                    val badgeColor = when (entry.state) {
                        HookEntryState.HOOKED -> Color(0xFF2E9E5B)
                        HookEntryState.DEOPTIMIZED -> Color(0xFF2979FF)
                        HookEntryState.SKIPPED -> Color(0xFF9E9E9E)
                        HookEntryState.FAILED -> Color(0xFFE53935)
                    }
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 3.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.target,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = COUITheme.colorScheme.labelPrimary,
                                )
                                Text(
                                    text = "${entry.group}${if (entry.detail.isNotBlank()) " · ${entry.detail}" else ""}",
                                    fontSize = 11.sp,
                                    color = COUITheme.colorScheme.labelSecondary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(badgeColor.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = entry.state.name,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "diag_logs_header") {
                SmallTitle(text = "${stringResource(CoreR.string.diag_live_logs)} (${telemetry.logs.size})")
                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (telemetry.logs.isEmpty()) {
                            Text(
                                text = "—",
                                style = COUITheme.textStyles.bodyM,
                                color = COUITheme.colorScheme.labelSecondary,
                            )
                        } else {
                            telemetry.logs.takeLast(60).forEachIndexed { idx, line ->
                                if (idx > 0) HorizontalDivider(color = COUITheme.colorScheme.outline.copy(alpha = 0.12f))
                                Text(
                                    text = line,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = COUITheme.colorScheme.labelPrimary,
                                )
                            }
                        }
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
        )
    }
}
