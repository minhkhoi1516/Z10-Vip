@file:OptIn(ExperimentalScrollBarApi::class)

package com.z10cam.ui.miuix.pages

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.z10cam.core.R as CoreR
import com.z10cam.core.model.DiscoveredFeature
import com.z10cam.core.model.FeatureOverrideValue
import com.z10cam.core.prefs.ConfigRepository
import com.z10cam.core.util.VivoCameraFeatureScanner
import com.z10cam.ui.miuix.LocalMiuixAppearance
import com.z10cam.ui.miuix.miuixPageNestedScroll
import com.z10cam.ui.miuix.MiuixPillChip
import com.z10cam.ui.miuix.MiuixTextInputField
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun MiuixLabPage(
    repository: ConfigRepository,
    outerPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appearance = LocalMiuixAppearance.current
    val cfg by repository.cameraConfig.collectAsState()

    var features by remember { mutableStateOf<List<DiscoveredFeature>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var onlyModified by remember { mutableStateOf(false) }
    var selectedTarget by remember { mutableStateOf("ALL") }
    var editingFeature by remember { mutableStateOf<DiscoveredFeature?>(null) }

    val filtered = remember(features, query, onlyModified, selectedTarget, cfg.rawOverrides) {
        features.filter { f ->
            val matchModified = !onlyModified || cfg.rawOverrides.containsKey(f.overrideKey)
            val matchTarget = selectedTarget == "ALL" || f.target == selectedTarget
            val matchQuery = query.isBlank() ||
                f.methodName.contains(query, ignoreCase = true) ||
                f.returnType.contains(query, ignoreCase = true) ||
                f.className.contains(query, ignoreCase = true)
            matchModified && matchTarget && matchQuery
        }.take(250)
    }

    val listState = rememberLazyListState()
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
                    onOffsetChanged = if (appearance.showTopAppBar) {
                        { scrollBehavior.state.overscrollOffset = it }
                    } else {
                        null
                    },
                )
                .miuixPageNestedScroll(scrollBehavior),
            contentPadding = contentPadding,
        ) {
            item(key = "miuix_lab_controls") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                    insideMargin = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextButton(
                                text = if (isScanning) {
                                    stringResource(CoreR.string.lab_scanning)
                                } else {
                                    stringResource(CoreR.string.lab_scan_btn)
                                },
                                onClick = {
                                    if (!isScanning) {
                                        isScanning = true
                                        scanError = null
                                        scope.launch {
                                            VivoCameraFeatureScanner.scanFeatures(context, forceRefresh = true)
                                                .onSuccess { features = it }
                                                .onFailure { scanError = it.message }
                                            isScanning = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                            if (cfg.rawOverrides.isNotEmpty()) {
                                TextButton(
                                    text = stringResource(CoreR.string.lab_clear_overrides),
                                    onClick = { repository.clearAllRawOverrides() },
                                )
                            }
                        }
                        MiuixTextInputField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = stringResource(CoreR.string.lab_search_hint),
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                MiuixPillChip(
                                    label = stringResource(CoreR.string.lab_filter_all),
                                    selected = !onlyModified,
                                    onClick = { onlyModified = false },
                                )
                            }
                            item {
                                MiuixPillChip(
                                    label = "${stringResource(CoreR.string.lab_filter_overridden)} (${cfg.rawOverrides.size})",
                                    selected = onlyModified,
                                    onClick = { onlyModified = true },
                                )
                            }
                            items(listOf("ALL", "FeatureConfig", "FeatureConfigMeat", "FeatureManager")) { tag ->
                                MiuixPillChip(
                                    label = if (tag == "ALL") stringResource(CoreR.string.lab_all_classes) else tag,
                                    selected = selectedTarget == tag,
                                    onClick = { selectedTarget = tag },
                                )
                            }
                        }
                        Text(
                            text = stringResource(CoreR.string.lab_found_fmt, features.size, cfg.rawOverrides.size),
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                        scanError?.let { err ->
                            Text(text = err, fontSize = 12.sp, color = Color(0xFFE53935))
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "miuix_lab_empty") {
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                        insideMargin = PaddingValues(16.dp),
                    ) {
                        Text(
                            text = stringResource(CoreR.string.lab_no_results),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                }
            } else {
                items(filtered, key = { it.overrideKey }) { feat ->
                    val active = cfg.rawOverrides[feat.overrideKey]
                    Card(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        ArrowPreference(
                            title = feat.methodName,
                            summary = "${feat.target} · ${feat.returnType}(${feat.paramTypes.joinToString()})" +
                                if (active != null) "  →  ${active.value}" else "",
                            onClick = { editingFeature = feat },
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

    val targetFeat = editingFeature
    if (targetFeat != null) {
        val currentOverride = cfg.rawOverrides[targetFeat.overrideKey]
        var inputText by remember(targetFeat.overrideKey) {
            mutableStateOf(
                currentOverride?.value ?: when (targetFeat.returnType) {
                    "boolean" -> "true"
                    "int" -> "1"
                    "float" -> "1.0"
                    else -> ""
                },
            )
        }
        OverlayDialog(
            show = true,
            title = stringResource(CoreR.string.lab_override_dialog_title),
            summary = "${targetFeat.target}.${targetFeat.methodName}() : ${targetFeat.returnType}",
            onDismissRequest = { editingFeature = null },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (targetFeat.returnType == "boolean") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(
                                text = "true",
                                onClick = { inputText = "true" },
                                modifier = Modifier.weight(1f),
                                colors = if (inputText.equals("true", true)) {
                                    ButtonDefaults.textButtonColorsPrimary()
                                } else {
                                    ButtonDefaults.textButtonColors()
                                },
                            )
                            TextButton(
                                text = "false",
                                onClick = { inputText = "false" },
                                modifier = Modifier.weight(1f),
                                colors = if (inputText.equals("false", true)) {
                                    ButtonDefaults.textButtonColorsPrimary()
                                } else {
                                    ButtonDefaults.textButtonColors()
                                },
                            )
                        }
                    } else {
                        MiuixTextInputField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = stringResource(CoreR.string.lab_override_value_hint),
                        )
                    }
                    if (currentOverride != null) {
                        TextButton(
                            text = stringResource(CoreR.string.lab_reset_single),
                            onClick = {
                                repository.removeRawOverride(targetFeat.overrideKey)
                                editingFeature = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(
                            text = stringResource(CoreR.string.btn_cancel),
                            onClick = { editingFeature = null },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(16.dp))
                        TextButton(
                            text = stringResource(CoreR.string.btn_save),
                            onClick = {
                                if (inputText.isNotBlank()) {
                                    repository.setRawOverride(
                                        FeatureOverrideValue(
                                            target = targetFeat.target,
                                            methodName = targetFeat.methodName,
                                            returnType = targetFeat.returnType,
                                            value = inputText.trim(),
                                        ),
                                    )
                                }
                                editingFeature = null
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
