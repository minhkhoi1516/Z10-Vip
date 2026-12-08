@file:OptIn(ExperimentalScrollBarApi::class)

package com.z10cam.ui.coui.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.z10cam.ui.coui.CouiActionPill
import com.z10cam.ui.coui.CouiTextInputField
import com.z10cam.ui.coui.LocalCouiAppearance
import com.z10cam.ui.coui.couiPageNestedScroll
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.ScrollBehavior
import io.github.suqi8.coui.kmp.basic.SmallTitle
import io.github.suqi8.coui.kmp.basic.VerticalScrollBar
import io.github.suqi8.coui.kmp.basic.rememberScrollBarAdapter
import io.github.suqi8.coui.kmp.interfaces.ExperimentalScrollBarApi
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

@Composable
fun CouiSettingsPage(
    repository: ConfigRepository,
    outerPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onLanguageSelected: (AppLanguage) -> Unit,
) {
    val context = LocalContext.current
    val appPrefs by repository.appPrefs.collectAsState()
    val appearance = LocalCouiAppearance.current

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
            modifier = Modifier
                .fillMaxSize()
                .then(if (appearance.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
                .overScrollVertical()
                .couiPageNestedScroll(scrollBehavior),
            contentPadding = contentPadding,
        ) {
            // 1. UI Engine & Language
            item(key = "engine_and_lang") {
                SmallTitle(text = stringResource(CoreR.string.section_ui_engine))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 14.dp),
                ) {
                    OverlayDropdownPreference(
                        title = stringResource(CoreR.string.pref_ui_engine),
                        items = uiEngineOptions,
                        selectedIndex = if (appPrefs.uiEngine == UiEngine.MIUIX) 1 else 0,
                        onSelectedIndexChange = { idx ->
                            repository.setUiEngine(if (idx == 1) UiEngine.MIUIX else UiEngine.COUI)
                        },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    OverlayDropdownPreference(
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

            // 2. Unified 9-Tab Appearance Studio (COUI 2.1 Native)
            item(key = "coui_appearance_studio") {
                SmallTitle(text = stringResource(CoreR.string.studio_title))
                CouiAppearanceStudioSection(repository = repository)
                Spacer(Modifier.height(14.dp))
            }

            // 3. Full JSON Backup & Restore
            item(key = "backup_section") {
                SmallTitle(text = stringResource(CoreR.string.section_backup))
                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 14.dp),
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
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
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
            item(key = "app_update_section") {
                CouiAppUpdateSection(repository = repository)
            }

            // 5. Developer Telegram Contact Card (live-synced name + avatar, 12h cache)
            item(key = "telegram_contact") {
                CouiTelegramContactCard(username = "minhkhoi_1516")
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

    if (showImportDialog) {
        OverlayDialog(
            show = true,
            title = stringResource(CoreR.string.pref_import_json),
            summary = stringResource(CoreR.string.pref_import_json_desc),
            onDismissRequest = { showImportDialog = false },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CouiActionPill(
                        label = stringResource(CoreR.string.btn_paste_clipboard),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (clip.isNotBlank()) importJsonText = clip
                        },
                    )
                    CouiTextInputField(
                        value = importJsonText,
                        onValueChange = { importJsonText = it },
                        placeholder = "{ ... }",
                        singleLine = false,
                        maxLines = 6,
                    )
                    DialogButtonBar(
                        negative = DialogButtonBarAction(
                            text = stringResource(CoreR.string.btn_cancel),
                            onClick = { showImportDialog = false },
                        ),
                        positive = DialogButtonBarAction(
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
                        ),
                    )
                }
            },
        )
    }
}
