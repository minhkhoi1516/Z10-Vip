package com.z10cam.ui.coui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.z10cam.core.R as CoreR
import com.z10cam.core.search.Z10SearchDestination
import com.z10cam.core.search.Z10SearchIndex
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * Native ColorOS-styled soft frosted cross-lingual search overlay for Z10 Vip.
 * Supports Vietnamese (with or without diacritics), English, Chinese, and Japanese simultaneously.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CouiSmartSearchOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    onNavigate: (Z10SearchDestination) -> Unit,
) {
    val context = LocalContext.current
    val isDark = isCouiDarkTheme()
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(visible) {
        if (visible) {
            runCatching { focusRequester.requestFocus() }
        } else {
            query = ""
        }
    }

    BackHandler(enabled = visible) {
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically(initialOffsetY = { -it / 12 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { -it / 12 }),
    ) {
        val matches = remember(query) { Z10SearchIndex.search(context, query) }
        val backdropColor = if (isDark) {
            COUITheme.colorScheme.background.copy(alpha = 0.94f)
        } else {
            COUITheme.colorScheme.background.copy(alpha = 0.95f)
        }
        val pillBg = if (isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.06f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Soft pill search header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(pillBg)
                        .border(1.dp, COUITheme.colorScheme.outline.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = CouiZ10Icons.Search,
                        contentDescription = null,
                        tint = COUITheme.colorScheme.labelSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(CoreR.string.search_placeholder),
                                fontSize = 14.sp,
                                color = COUITheme.colorScheme.labelSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontSize = 14.sp,
                                color = COUITheme.colorScheme.labelPrimary,
                            ),
                            cursorBrush = SolidColor(COUITheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    matches.firstOrNull()?.let { first ->
                                        onNavigate(first.entry.destination)
                                        onDismiss()
                                    }
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(COUITheme.colorScheme.labelSecondary.copy(alpha = 0.22f))
                                .clickable { query = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = CouiZ10Icons.Close,
                                contentDescription = stringResource(CoreR.string.search_clear_desc),
                                tint = COUITheme.colorScheme.labelPrimary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(CoreR.string.btn_cancel),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = COUITheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onDismiss() }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }

            if (query.isBlank()) {
                // Quick-Jump suggestions when search input is empty
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(CoreR.string.search_suggestions_title),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = COUITheme.colorScheme.labelSecondary,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Z10SearchIndex.quickSuggestionTokens.forEach { (label, token) ->
                            CouiPillChip(
                                label = label,
                                selected = false,
                                onClick = { query = token },
                            )
                        }
                    }
                }
            } else if (matches.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(CoreR.string.search_empty_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = COUITheme.colorScheme.labelPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(CoreR.string.search_empty_desc),
                            fontSize = 12.sp,
                            color = COUITheme.colorScheme.labelSecondary,
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(CoreR.string.search_results_fmt, matches.size),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = COUITheme.colorScheme.labelSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(matches, key = { it.entry.id }) { match ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onNavigate(match.entry.destination)
                                    onDismiss()
                                },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = match.resolvedTitle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = COUITheme.colorScheme.labelPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .padding(start = 8.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(COUITheme.colorScheme.primary.copy(alpha = 0.14f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = match.resolvedCategory,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = COUITheme.colorScheme.primary,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Text(
                                    text = match.resolvedSubtitle,
                                    fontSize = 12.sp,
                                    color = COUITheme.colorScheme.labelSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
