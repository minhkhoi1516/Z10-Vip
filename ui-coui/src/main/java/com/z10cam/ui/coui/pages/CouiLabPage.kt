@file:OptIn(ExperimentalScrollBarApi::class)

package com.z10cam.ui.coui.pages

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
import com.z10cam.ui.coui.CouiActionPill
import com.z10cam.ui.coui.CouiPillChip
import com.z10cam.ui.coui.CouiTextInputField
import com.z10cam.ui.coui.LocalCouiAppearance
import com.z10cam.ui.coui.couiPageNestedScroll
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.ScrollBehavior
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.VerticalScrollBar
import io.github.suqi8.coui.kmp.basic.rememberScrollBarAdapter
import io.github.suqi8.coui.kmp.interfaces.ExperimentalScrollBarApi
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.launch

@Composable
fun CouiLabPage(
    repository: ConfigRepository,
    outerPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appearance = LocalCouiAppearance.current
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
            modifier = Modifier
                .fillMaxSize()
                .then(if (appearance.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
                .overScrollVertical()
                .couiPageNestedScroll(scrollBehavior),
            contentPadding = contentPadding,
        ) {
            item(key = "lab_controls") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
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
                            CouiActionPill(
                                label = if (isScanning) {
                                    stringResource(CoreR.string.lab_scanning)
                                } else {
                                    stringResource(CoreR.string.lab_scan_btn)
                                },
                                primary = true,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (!isScanning) {
                                        isScanning = true
                                        scanError = null
                                        scope.launch {
                                            val result = VivoCameraFeatureScanner.scanFeatures(context, forceRefresh = true)
                                            result.onSuccess { features = it }
                                                .onFailure { scanError = it.message }
                                            isScanning = false
                                        }
                                    }
                                },
                            )
                            if (cfg.rawOverrides.isNotEmpty()) {
                                CouiActionPill(
                                    label = stringResource(CoreR.string.lab_clear_overrides),
                                    onClick = { repository.clearAllRawOverrides() },
                                )
                            }
                        }
                        CouiTextInputField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = stringResource(CoreR.string.lab_search_hint),
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                CouiPillChip(
                                    label = stringResource(CoreR.string.lab_filter_all),
                                    selected = !onlyModified,
                                    onClick = { onlyModified = false },
                                )
                            }
                            item {
                                CouiPillChip(
                                    label = "${stringResource(CoreR.string.lab_filter_overridden)} (${cfg.rawOverrides.size})",
                                    selected = onlyModified,
                                    onClick = { onlyModified = true },
                                )
                            }
                            items(listOf("ALL", "FeatureConfig", "FeatureConfigMeat", "FeatureManager")) { tag ->
                                CouiPillChip(
                                    label = if (tag == "ALL") stringResource(CoreR.string.lab_all_classes) else tag,
                                    selected = selectedTarget == tag,
                                    onClick = { selectedTarget = tag },
                                )
                            }
                        }
                        Text(
                            text = stringResource(CoreR.string.lab_found_fmt, features.size, cfg.rawOverrides.size),
                            fontSize = 12.sp,
                            color = COUITheme.colorScheme.labelSecondary,
                        )
                        scanError?.let { err ->
                            Text(text = err, fontSize = 12.sp, color = Color(0xFFE53935))
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "lab_empty") {
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        Text(
                            text = stringResource(CoreR.string.lab_no_results),
                            style = COUITheme.textStyles.bodyM,
                            color = COUITheme.colorScheme.labelSecondary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(filtered, key = { it.overrideKey }) { feat ->
                    val active = cfg.rawOverrides[feat.overrideKey]
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 4.dp),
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CouiActionPill(
                                label = "true",
                                primary = inputText.equals("true", ignoreCase = true),
                                modifier = Modifier.weight(1f),
                                onClick = { inputText = "true" },
                            )
                            CouiActionPill(
                                label = "false",
                                primary = inputText.equals("false", ignoreCase = true),
                                modifier = Modifier.weight(1f),
                                onClick = { inputText = "false" },
                            )
                        }
                    } else {
                        CouiTextInputField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = stringResource(CoreR.string.lab_override_value_hint),
                        )
                    }
                    if (currentOverride != null) {
                        CouiActionPill(
                            label = stringResource(CoreR.string.lab_reset_single),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                repository.removeRawOverride(targetFeat.overrideKey)
                                editingFeature = null
                            },
                        )
                    }
                    DialogButtonBar(
                        negative = DialogButtonBarAction(
                            text = stringResource(CoreR.string.btn_cancel),
                            onClick = { editingFeature = null },
                        ),
                        positive = DialogButtonBarAction(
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
                        ),
                    )
                }
            },
        )
    }
}
