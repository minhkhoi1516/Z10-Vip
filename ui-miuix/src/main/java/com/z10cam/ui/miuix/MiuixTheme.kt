package com.z10cam.ui.miuix

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.z10cam.core.model.MiuixAppearanceState
import com.z10cam.core.util.UserActivityMonitor
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.material.EdgeStrokes
import top.yukonga.miuix.kmp.material.edgeStroke
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import kotlin.math.roundToInt

val LocalMiuixAppearance = compositionLocalOf { MiuixAppearanceState() }

val LocalMiuixSliderDragLock = compositionLocalOf<(Boolean) -> Unit> { {} }

fun Modifier.miuixLockPagerOnTouch(lockPager: (Boolean) -> Unit): Modifier =
    this.pointerInput(lockPager) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            lockPager(true)
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                } while (event.changes.any { it.pressed })
            } finally {
                lockPager(false)
            }
        }
    }

val MiuixKeyColors: List<Pair<String, Color>> = listOf(
    "Blue" to Color(0xFF3482FF),
    "Green" to Color(0xFF36D167),
    "Purple" to Color(0xFF7C4DFF),
    "Yellow" to Color(0xFFFFB21D),
    "Orange" to Color(0xFFFF5722),
    "Pink" to Color(0xFFE91E63),
    "Teal" to Color(0xFF00BCD4),
)

fun miuixKeyColorFor(index: Int): Color? =
    if (index <= 0) null else MiuixKeyColors.getOrNull(index - 1)?.second

@Composable
fun MiuixAppTheme(
    appearance: MiuixAppearanceState,
    content: @Composable () -> Unit,
) {
    val keyColor = miuixKeyColorFor(appearance.seedIndex)
    val spec = ThemeColorSpec.entries.getOrNull(appearance.colorSpec) ?: ThemeColorSpec.Spec2021
    val style = ThemePaletteStyle.entries.getOrNull(appearance.paletteStyle) ?: ThemePaletteStyle.TonalSpot
    val isAmoled = appearance.colorMode == 6
    val controller = remember(appearance.colorMode, keyColor, spec, style) {
        when (appearance.colorMode) {
            1 -> ThemeController(ColorSchemeMode.Light)
            2, 6 -> ThemeController(ColorSchemeMode.Dark)
            3 -> ThemeController(
                ColorSchemeMode.MonetSystem,
                keyColor = keyColor,
                colorSpec = spec,
                paletteStyle = style,
            )
            4 -> ThemeController(
                ColorSchemeMode.MonetLight,
                keyColor = keyColor,
                colorSpec = spec,
                paletteStyle = style,
            )
            5 -> ThemeController(
                ColorSchemeMode.MonetDark,
                keyColor = keyColor,
                colorSpec = spec,
                paletteStyle = style,
            )
            else -> ThemeController(ColorSchemeMode.System)
        }
    }

    val baseDensity = LocalDensity.current
    val scale = appearance.densityScale.coerceIn(0.75f, 1.25f)
    val scaledDensity = remember(baseDensity, scale) {
        Density(density = baseDensity.density * scale, fontScale = baseDensity.fontScale)
    }
    val studio = appearance.studio

    CompositionLocalProvider(
        LocalMiuixAppearance provides appearance,
        LocalDensity provides scaledDensity,
    ) {
        MiuixTheme(controller = controller) {
            val baseColors = MiuixTheme.colorScheme
            val needsOverride = isAmoled || studio.hasActiveBackground || studio.textContrastPreset != 0
            if (needsOverride) {
                val finalColors = remember(
                    baseColors,
                    isAmoled,
                    studio.hasActiveBackground,
                    studio.cardOpacity,
                    studio.textContrastPreset,
                ) {
                    val amoledAdjusted = if (isAmoled) {
                        baseColors.copy(
                            background = Color.Black,
                            surface = Color.Black,
                            surfaceContainer = Color(0xFF101014),
                            surfaceContainerHigh = Color(0xFF1A1A20),
                        )
                    } else {
                        baseColors
                    }
                    val cardAdjusted = if (studio.hasActiveBackground) {
                        val alpha = studio.cardOpacity.coerceIn(0.35f, 1.0f)
                        amoledAdjusted.copy(
                            surfaceContainer = amoledAdjusted.surfaceContainer.copy(alpha = alpha),
                            surfaceContainerHigh = amoledAdjusted.surfaceContainerHigh.copy(alpha = (alpha + 0.04f).coerceAtMost(1f)),
                        )
                    } else {
                        amoledAdjusted
                    }
                    when (studio.textContrastPreset) {
                        1 -> cardAdjusted.copy(
                            onSurface = Color.White,
                            onSurfaceSecondary = Color.White.copy(alpha = 0.74f),
                            onBackground = Color.White,
                        )
                        2 -> cardAdjusted.copy(
                            onSurface = Color(0xFF111114),
                            onSurfaceSecondary = Color(0xFF34343C),
                            onBackground = Color(0xFF111114),
                        )
                        3 -> cardAdjusted.copy(
                            onSurfaceSecondary = cardAdjusted.onSurface.copy(alpha = 0.78f),
                        )
                        else -> cardAdjusted
                    }
                }
                MiuixTheme(colors = finalColors, content = content)
            } else {
                content()
            }
        }
    }
}

@Composable
fun isMiuixDarkTheme(): Boolean = when (LocalMiuixAppearance.current.colorMode) {
    1, 4 -> false
    2, 5, 6 -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun Modifier.miuixPageNestedScroll(scrollBehavior: ScrollBehavior): Modifier {
    val appearance = LocalMiuixAppearance.current
    if (!appearance.showTopAppBar) return this
    if (appearance.topAppBarStyle != 2) {
        return this.nestedScroll(scrollBehavior.nestedScrollConnection)
    }
    // Floating Glass top bar does not collapse; track contentOffset passively with ZERO scroll consumption.
    val passive = remember(scrollBehavior) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                scrollBehavior.state.contentOffset =
                    (scrollBehavior.state.contentOffset + consumed.y).coerceAtMost(0f)
                return Offset.Zero
            }
        }
    }
    return this.nestedScroll(passive)
}

@Composable
fun rememberMiuixBlurBackdrop(): LayerBackdrop? {
    val appearance = LocalMiuixAppearance.current
    if (!appearance.enableBlur || !isRuntimeShaderSupported()) return null
    return rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
}

@Composable
fun MiuixAdaptiveTopBar(
    title: String,
    subtitle: String,
    scrollBehavior: ScrollBehavior,
    backdrop: LayerBackdrop?,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    val appearance = LocalMiuixAppearance.current
    if (!appearance.showTopAppBar) return

    val blurActive = appearance.enableBlur && backdrop != null && isRuntimeShaderSupported()
    val surfaceColor = MiuixTheme.colorScheme.surface
    val isDark = isMiuixDarkTheme()
    val scrollFadeAlpha by remember(scrollBehavior, appearance.studio.fadeControlsOnScroll) {
        derivedStateOf {
            if (!appearance.studio.fadeControlsOnScroll) {
                1f
            } else {
                val offset = kotlin.math.abs(scrollBehavior.state.contentOffset)
                (1f - (offset / 320f).coerceIn(0f, 0.38f))
            }
        }
    }

    Box(modifier = Modifier.graphicsLayer { alpha = scrollFadeAlpha }) {
        when (appearance.topAppBarStyle) {
            1 -> {
                val bandBrush = remember(surfaceColor) { GlassTopAppBarDefaults.bandBrush(surfaceColor) }
                val isScrolled by remember(scrollBehavior) {
                    derivedStateOf {
                        scrollBehavior.state.contentOffset < -1f || scrollBehavior.state.overscrollOffset < -1f
                    }
                }
                GlassTopAppBar(
                    title = title,
                    subtitle = subtitle,
                    actions = actions,
                    isContentScrolled = isScrolled,
                    contentModifier = Modifier.statusBarsPadding(),
                    backdrop = if (blurActive) backdrop else null,
                    progressiveBlur = appearance.enableBlur,
                    scrollBehavior = scrollBehavior,
                    defaultWindowInsetsPadding = false,
                    bandBrush = bandBrush,
                    bandOverhang = GlassTopAppBarDefaults.BandOverhang,
                )
            }
            2 -> {
                val pillShape = RoundedCornerShape(28.dp)
                val stroke = remember(isDark) {
                    if (isDark) EdgeStrokes.MiddleDark else EdgeStrokes.MiddleLight
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(pillShape)
                            .then(
                                if (blurActive && backdrop != null) {
                                    val glassTint = if (isDark) Color(0xFF181C26) else Color.White
                                    Modifier
                                        .textureBlur(
                                            backdrop = backdrop,
                                            shape = pillShape,
                                            blurRadius = 30f,
                                            colors = BlurDefaults.blurColors(
                                                blendColors = listOf(
                                                    BlendColorEntry(
                                                        color = glassTint.copy(alpha = if (isDark) 0.34f else 0.56f),
                                                    ),
                                                ),
                                            ),
                                        )
                                        .edgeStroke(shape = pillShape, stroke = stroke)
                                } else {
                                    Modifier
                                        .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f), pillShape)
                                        .border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.18f), pillShape)
                                },
                            )
                            .padding(start = 18.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitle.isNotBlank()) {
                                Text(
                                    text = subtitle,
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        actions()
                    }
                }
            }
            else -> {
                val tintAlpha = if (isDark) 0.56f else 0.60f
                Box {
                    if (blurActive) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .textureBlur(
                                    backdrop = backdrop,
                                    shape = RectangleShape,
                                    blurRadius = 26f,
                                    colors = BlurDefaults.blurColors(
                                        blendColors = listOf(
                                            BlendColorEntry(color = surfaceColor.copy(alpha = tintAlpha)),
                                        ),
                                    ),
                                ),
                        )
                    }
                    TopAppBar(
                        title = title,
                        subtitle = subtitle,
                        actions = actions,
                        modifier = Modifier
                            .background(if (blurActive) Color.Transparent else surfaceColor)
                            .statusBarsPadding(),
                        color = Color.Transparent,
                        scrollBehavior = scrollBehavior,
                        defaultWindowInsetsPadding = false,
                    )
                }
            }
        }
    }
}

@Composable
fun MiuixTextInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 8,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val appearance = LocalMiuixAppearance.current
    val shape = RoundedCornerShape(if (appearance.enableSquircle) 14.dp else 10.dp)
    val fieldContent: @Composable (Modifier) -> Unit = { boxModifier ->
        Box(
            modifier = boxModifier
                .fillMaxWidth()
                .clip(shape)
                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.25f), shape)
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = maxLines,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                textStyle = MiuixTheme.textStyles.body2.copy(
                    color = MiuixTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (label != null) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.body2.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                modifier = Modifier.padding(start = 4.dp),
            )
            fieldContent(Modifier)
        }
    } else {
        fieldContent(modifier)
    }
}

@Composable
fun MiuixPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surfaceContainerHigh
    val fg = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
        )
    }
}

@Composable
fun MiuixFPSMonitor(modifier: Modifier = Modifier) {
    var stats by remember { mutableStateOf(MiuixFpsStats.Empty) }
    var refFps by remember { mutableIntStateOf(0) }
    var parentSize by remember { mutableStateOf(IntSize.Zero) }
    var pillSize by remember { mutableStateOf(IntSize.Zero) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val avgTargetColor by remember { derivedStateOf { miuixHealthColor(stats.avg, refFps) } }
    val lowTargetColor by remember { derivedStateOf { miuixHealthColor(stats.low1, refFps) } }
    val avgColor by animateColorAsState(avgTargetColor, label = "miuixFpsAvg")
    val lowColor by animateColorAsState(lowTargetColor, label = "miuixFpsLow")

    fun clampOffset(raw: Offset): Offset {
        val xMin = -(parentSize.width - pillSize.width).toFloat().coerceAtLeast(0f)
        val yMax = (parentSize.height - pillSize.height).toFloat().coerceAtLeast(0f)
        return Offset(
            x = raw.x.coerceIn(xMin, 0f),
            y = raw.y.coerceIn(0f, yMax),
        )
    }

    val isDark = isMiuixDarkTheme()
    val pillShape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .padding(top = 18.dp, end = 66.dp)
            .onSizeChanged {
                parentSize = it
                offset = clampOffset(offset)
            },
        contentAlignment = Alignment.TopEnd,
    ) {
        Row(
            modifier = Modifier
                .offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
                .onSizeChanged {
                    pillSize = it
                    offset = clampOffset(offset)
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        offset = clampOffset(offset + drag)
                    }
                }
                .background(
                    color = MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.72f else 0.84f),
                    shape = pillShape,
                )
                .border(1.dp, Color.White.copy(alpha = if (isDark) 0.14f else 0.40f), pillShape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val secondary = MiuixTheme.colorScheme.onSurfaceSecondary
            val compactStyle = MiuixTheme.textStyles.footnote1.copy(fontSize = 11.sp)
            if (stats.avg == 0) {
                Text(text = "--", style = compactStyle, color = secondary)
            } else {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = secondary)) { append("AVG ") }
                        withStyle(SpanStyle(color = avgColor)) { append(stats.avg.toString()) }
                    },
                    style = compactStyle,
                )
                Text(text = "·", style = compactStyle, color = secondary)
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = secondary)) { append("LOW ") }
                        withStyle(SpanStyle(color = lowColor)) { append(stats.low1.toString()) }
                    },
                    style = compactStyle,
                )
            }
        }
    }

    val isWindowFocused by UserActivityMonitor.isWindowFocused.collectAsState()
    LaunchedEffect(isWindowFocused) {
        if (!isWindowFocused) return@LaunchedEffect
        val capacity = 240
        val samples = LongArray(capacity)
        var head = 0
        var count = 0
        var sumNs = 0L
        var lastFrameNs = 0L
        var nextRefreshNs = 0L
        while (true) {
            withFrameNanos { frameNs ->
                if (lastFrameNs != 0L) {
                    val delta = frameNs - lastFrameNs
                    if (delta in 1L..500_000_000L) {
                        if (count == capacity) {
                            sumNs -= samples[head]
                        } else {
                            count++
                        }
                        samples[head] = delta
                        sumNs += delta
                        head = (head + 1) % capacity

                        if (frameNs >= nextRefreshNs && count >= 30) {
                            val avgNs = sumNs.toDouble() / count
                            // Track slowest ~1% frames (top 3 frames out of up to 240) with zero allocation
                            var max1 = 0L
                            var max2 = 0L
                            var max3 = 0L
                            for (i in 0 until count) {
                                val v = samples[i]
                                if (v >= max1) {
                                    max3 = max2
                                    max2 = max1
                                    max1 = v
                                } else if (v >= max2) {
                                    max3 = max2
                                    max2 = v
                                } else if (v > max3) {
                                    max3 = v
                                }
                            }
                            val lowCount = (count / 100).coerceIn(1, 3)
                            val lowSum = when (lowCount) {
                                1 -> max1
                                2 -> max1 + max2
                                else -> max1 + max2 + max3
                            }
                            val newStats = MiuixFpsStats(
                                avg = (1_000_000_000.0 / avgNs).toInt(),
                                low1 = (1_000_000_000.0 / (lowSum.toDouble() / lowCount)).toInt(),
                            )
                            stats = newStats
                            if (newStats.avg > refFps) refFps = newStats.avg
                            nextRefreshNs = frameNs + 500_000_000L
                        }
                    }
                }
                lastFrameNs = frameNs
            }
        }
    }
}

@Immutable
private data class MiuixFpsStats(val avg: Int, val low1: Int) {
    companion object {
        val Empty = MiuixFpsStats(0, 0)
    }
}

private fun miuixHealthColor(value: Int, ref: Int): Color {
    if (ref == 0 || value == 0) return Color.Gray
    val pct = (value.toFloat() / ref).coerceIn(0f, 1f)
    val green = Color(0xFF36D167)
    val yellow = Color(0xFFFFB21D)
    val red = Color(0xFFFF5B29)
    return when {
        pct >= 0.75f -> lerp(yellow, green, (pct - 0.75f) / 0.25f)
        pct >= 0.50f -> lerp(red, yellow, (pct - 0.50f) / 0.25f)
        else -> red
    }
}
