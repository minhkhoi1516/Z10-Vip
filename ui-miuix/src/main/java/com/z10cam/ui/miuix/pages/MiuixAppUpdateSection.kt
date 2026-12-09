package com.z10cam.ui.miuix.pages

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.z10cam.core.R as CoreR
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.core.util.ApkInstallOutcome
import com.z10cam.core.util.AppUpdateManager
import com.z10cam.core.util.UpdateCheckOutcome
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

@Composable
fun MiuixAppUpdateSection(
    repository: ConfigRepository,
    backdrop: LayerBackdrop?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appPrefs by repository.appPrefs.collectAsState()
    val isChecking by AppUpdateManager.isChecking.collectAsState()
    val installedVersion = remember { AppUpdateManager.installedVersionName(context) }

    val channelStable = stringResource(CoreR.string.ota_channel_stable)
    val channelNightly = stringResource(CoreR.string.ota_channel_nightly)
    val channelOptions = remember(channelStable, channelNightly) { listOf(channelStable, channelNightly) }

    val msgUpToDateFmt = stringResource(CoreR.string.ota_status_up_to_date)
    val msgNoRelease = stringResource(CoreR.string.ota_status_no_public_release)
    val msgCheckFailFmt = stringResource(CoreR.string.ota_status_check_failed)

    SmallTitle(text = stringResource(CoreR.string.section_app_update))
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        ArrowPreference(
            title = stringResource(CoreR.string.ota_check_now_title),
            summary = if (isChecking) {
                stringResource(CoreR.string.ota_checking_status)
            } else {
                stringResource(CoreR.string.ota_check_now_desc_fmt, installedVersion)
            },
            onClick = {
                if (isChecking) return@ArrowPreference
                scope.launch {
                    when (
                        val outcome = AppUpdateManager.checkForUpdate(
                            context = context,
                            channel = appPrefs.updateChannel,
                            ignoreSkippedTag = true,
                            skippedTag = appPrefs.skippedUpdateTag,
                            useGhProxy = appPrefs.useGhProxy,
                        )
                    ) {
                        is UpdateCheckOutcome.UpdateAvailable -> Unit
                        is UpdateCheckOutcome.UpToDate -> {
                            Toast.makeText(
                                context,
                                String.format(msgUpToDateFmt, outcome.currentVersion),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        is UpdateCheckOutcome.NoPublicRelease -> {
                            Toast.makeText(context, msgNoRelease, Toast.LENGTH_SHORT).show()
                        }
                        is UpdateCheckOutcome.Failed -> {
                            Toast.makeText(
                                context,
                                String.format(msgCheckFailFmt, outcome.reason),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                }
            },
        )
        GlassDropdownPreference(
            backdrop = backdrop,
            title = stringResource(CoreR.string.ota_channel_title),
            items = channelOptions,
            selectedIndex = if (appPrefs.updateChannel == "NIGHTLY") 1 else 0,
            onSelectedIndexChange = { idx ->
                repository.setUpdateChannel(if (idx == 1) "NIGHTLY" else "STABLE")
            },
        )
        SwitchPreference(
            title = stringResource(CoreR.string.ota_gh_proxy_title),
            summary = stringResource(CoreR.string.ota_gh_proxy_desc),
            checked = appPrefs.useGhProxy,
            onCheckedChange = { repository.setUseGhProxy(it) },
        )
        SwitchPreference(
            title = stringResource(CoreR.string.ota_auto_check_title),
            summary = stringResource(CoreR.string.ota_auto_check_desc),
            checked = appPrefs.autoCheckUpdate,
            onCheckedChange = { repository.setAutoCheckUpdate(it) },
        )
    }
}

@Composable
fun MiuixAppUpdateDialog(repository: ConfigRepository) {
    val release by AppUpdateManager.pendingUpdate.collectAsState()
    val info = release ?: return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appPrefs by repository.appPrefs.collectAsState()
    val isDownloading by AppUpdateManager.isDownloading.collectAsState()
    val progress by AppUpdateManager.downloadProgress.collectAsState()
    val mirrorLabel by AppUpdateManager.activeMirrorLabel.collectAsState()
    val installedVersion = remember { AppUpdateManager.installedVersionName(context) }

    val msgNeedPerm = stringResource(CoreR.string.ota_toast_need_install_perm)
    val msgFailFmt = stringResource(CoreR.string.ota_toast_download_failed)
    val msgSkippedFmt = stringResource(CoreR.string.ota_toast_skipped_fmt)
    val sizeText = remember(info.apkSizeBytes) { formatMxApkSizeMb(info.apkSizeBytes) }

    OverlayDialog(
        show = true,
        title = stringResource(CoreR.string.ota_dialog_title),
        summary = stringResource(
            CoreR.string.ota_dialog_version_fmt,
            installedVersion,
            info.tagName,
            sizeText,
        ),
        onDismissRequest = { AppUpdateManager.dismissPendingDialog() },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val badgeColor = if (info.isNightly) Color(0xFFF59E0B) else Color(0xFF10B981)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(badgeColor.copy(alpha = 0.16f))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (info.isNightly) CoreR.string.ota_dialog_badge_nightly
                                else CoreR.string.ota_dialog_badge_stable,
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor,
                        )
                    }
                    if (info.publishedAt.isNotBlank()) {
                        Text(
                            text = info.publishedAt,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp, max = 180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                ) {
                    Text(
                        text = info.changelog.ifBlank { stringResource(CoreR.string.ota_dialog_no_notes) },
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }

                if (isDownloading) {
                    val pct = if (progress >= 0f) (progress * 100f).toInt().coerceIn(0, 100) else -1
                    Text(
                        text = if (pct >= 0) {
                            stringResource(CoreR.string.ota_dialog_downloading_fmt, mirrorLabel.ifBlank { "GitHub" }, pct)
                        } else {
                            stringResource(CoreR.string.ota_dialog_downloading_indet_fmt, mirrorLabel.ifBlank { "GitHub" })
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
                    ) {
                        val barFraction = if (progress >= 0f) progress.coerceIn(0.04f, 1f) else 0.35f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(barFraction)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MiuixTheme.colorScheme.primary),
                        )
                    }
                } else {
                    TextButton(
                        text = stringResource(CoreR.string.ota_btn_skip_version),
                        onClick = {
                            repository.setSkippedUpdateTag(info.tagName)
                            AppUpdateManager.dismissPendingDialog()
                            Toast.makeText(
                                context,
                                String.format(msgSkippedFmt, info.tagName),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(
                            text = stringResource(CoreR.string.ota_btn_later),
                            onClick = { AppUpdateManager.dismissPendingDialog() },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        TextButton(
                            text = stringResource(CoreR.string.ota_btn_download_install),
                            onClick = {
                                scope.launch {
                                    AppUpdateManager.downloadUpdateApk(
                                        context = context,
                                        release = info,
                                        useGhProxy = appPrefs.useGhProxy,
                                    ).onSuccess { apkFile ->
                                        when (AppUpdateManager.launchApkInstaller(context, apkFile)) {
                                            ApkInstallOutcome.LAUNCHED -> AppUpdateManager.dismissPendingDialog()
                                            ApkInstallOutcome.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                                                Toast.makeText(context, msgNeedPerm, Toast.LENGTH_LONG).show()
                                            }
                                            ApkInstallOutcome.FAILED -> {
                                                Toast.makeText(
                                                    context,
                                                    String.format(msgFailFmt, "Installer"),
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                        }
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            String.format(msgFailFmt, err.message ?: "Error"),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            }
        },
    )
}

private fun formatMxApkSizeMb(bytes: Long): String =
    if (bytes > 0L) String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f)) else "APK"
