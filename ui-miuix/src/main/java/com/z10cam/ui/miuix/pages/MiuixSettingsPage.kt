@file:OptIn(ExperimentalScrollBarApi::class)

package com.z10cam.ui.miuix.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.z10cam.core.R as CoreR
import com.z10cam.core.model.AppLanguage
import com.z10cam.core.model.UiEngine
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.ui.miuix.LocalMiuixAppearance
import com.z10cam.ui.miuix.miuixPageNestedScroll
import com.z10cam.ui.miuix.MiuixTextInputField
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun MiuixSettingsPage(
    repository: ConfigRepository,
    outerPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    backdrop: LayerBackdrop?,
    onLanguageSelected: (AppLanguage) -> Unit,
) {
    val context = LocalContext.current
    val appPrefs by repository.appPrefs.collectAsState()
    val appearance = LocalMiuixAppearance.current

    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }

    val listState = rememberLazyListState()
    val contentPadding = PaddingValues(
        top = outerPadding.calculateTopPadding() + 10.dp,
        bottom = outerPadding.calculateBottomPadding() + 20.dp,
    )

    val sCoui = stringResource(CoreR.string.ui_engine_coui)
    val sMiuix = stringResource(CoreR.string.ui_engine_miuix)
    val uiEngineOptions = remember(sCoui, sMiuix) { listOf(sCoui, sMiuix) }
    val languageEntries = AppLanguage.entries
    val sLangSys = stringResource(CoreR.string.lang_system)
    val sLangVi = stringResource(CoreR.string.lang_vi)
    val sLangEn = stringResource(CoreR.string.lang_en)
    val sLangZh = stringResource(CoreR.string.lang_zh_cn)
    val sLangJa = stringResource(CoreR.string.lang_ja)
    val languageLabels = remember(sLangSys, sLangVi, sLangEn, sLangZh, sLangJa) {
        listOf(sLangSys, sLangVi, sLangEn, sLangZh, sLangJa)
    }
    val exportCopiedToast = stringResource(CoreR.string.toast_export_copied)
    val importOkToast = stringResource(CoreR.string.toast_import_ok)
    val importFailFmt = stringResource(CoreR.string.toast_import_fail)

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
            // 1. UI Engine & Language
            item(key = "miuix_engine_lang") {
                SmallTitle(text = stringResource(CoreR.string.section_ui_engine))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    GlassDropdownPreference(
                        backdrop = backdrop,
                        title = stringResource(CoreR.string.pref_ui_engine),
                        items = uiEngineOptions,
                        selectedIndex = if (appPrefs.uiEngine == UiEngine.MIUIX) 1 else 0,
                        onSelectedIndexChange = { idx ->
                            repository.setUiEngine(if (idx == 1) UiEngine.MIUIX else UiEngine.COUI)
                        },
                    )
                    GlassDropdownPreference(
                        backdrop = backdrop,
                        title = stringResource(CoreR.string.pref_language),
                        items = languageLabels,
                        selectedIndex = languageEntries.indexOf(appPrefs.language).coerceAtLeast(0),
                        onSelectedIndexChange = { idx ->
                            val selected = languageEntries.getOrElse(idx) { AppLanguage.SYSTEM }
                            repository.setLanguage(selected)
                            onLanguageSelected(selected)
                        },
                    )
                }
            }

            // 2. Unified 9-Tab Appearance Studio (Miuix 0.9.5 Native)
            item(key = "miuix_appearance_studio") {
                SmallTitle(text = stringResource(CoreR.string.studio_title))
                MiuixAppearanceStudioSection(
                    repository = repository,
                    backdrop = backdrop,
                )
                Spacer(Modifier.height(12.dp))
            }

            // 3. Full JSON Backup & Restore
            item(key = "miuix_backup") {
                SmallTitle(text = stringResource(CoreR.string.section_backup))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    ArrowPreference(
                        title = stringResource(CoreR.string.pref_export_json),
                        summary = stringResource(CoreR.string.pref_export_json_desc),
                        onClick = {
                            val exported = repository.exportBackupJson()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Z10VipBackup", exported))
                            Toast.makeText(context, exportCopiedToast, Toast.LENGTH_SHORT).show()
                        },
                    )
                    ArrowPreference(
                        title = stringResource(CoreR.string.pref_import_json),
                        summary = stringResource(CoreR.string.pref_import_json_desc),
                        onClick = {
                            importJsonText = ""
                            showImportDialog = true
                        },
                    )
                }
            }

            // 4. In-App OTA Updates (Stable / Nightly + gh-proxy, optional)
            item(key = "miuix_app_update") {
                MiuixAppUpdateSection(repository = repository, backdrop = backdrop)
            }

            // 5. Developer Telegram Contact Card (live-synced name + avatar, 12h cache)
            item(key = "miuix_telegram_contact") {
                MiuixTelegramContactCard(username = "minhkhoi_1516")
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

    if (showImportDialog) {
        OverlayDialog(
            show = true,
            title = stringResource(CoreR.string.pref_import_json),
            summary = stringResource(CoreR.string.pref_import_json_desc),
            onDismissRequest = { showImportDialog = false },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(
                        text = stringResource(CoreR.string.btn_paste_clipboard),
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (clip.isNotBlank()) importJsonText = clip
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MiuixTextInputField(
                        value = importJsonText,
                        onValueChange = { importJsonText = it },
                        placeholder = "{ ... }",
                        singleLine = false,
                        maxLines = 6,
                    )
                    Row(horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(
                            text = stringResource(CoreR.string.btn_cancel),
                            onClick = { showImportDialog = false },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(16.dp))
                        TextButton(
                            text = stringResource(CoreR.string.btn_confirm),
                            onClick = {
                                repository.importBackupJson(importJsonText)
                                    .onSuccess {
                                        Toast.makeText(context, importOkToast, Toast.LENGTH_SHORT).show()
                                        showImportDialog = false
                                    }
                                    .onFailure { tr ->
                                        Toast.makeText(
                                            context,
                                            String.format(importFailFmt, tr.message.orEmpty()),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            },
        )
    }
}
