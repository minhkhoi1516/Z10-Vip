package com.z10cam.ui.miuix.liquid

// Adapted from Kyant0/AndroidLiquidGlass & compose-miuix-ui/miuix (Apache 2.0).

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.CenterHorizontally
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import top.yukonga.miuix.kmp.basic.BadgedBox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationBarDisplayMode
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.EdgeStrokes
import top.yukonga.miuix.kmp.material.drawEdgeStroke
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

private val LocalMiuixIosTabScale = compositionLocalOf { { 1f } }

/**
 * Genuine Kyant0-adapted iOS-like Liquid Glass Navigation Bar for Miuix:
 * - AGSL edge refraction + vibrancy + blur on the floating glass capsule
 * - Magnified sliding indicator pill sampling CombinedBackdrop(rootBackdrop, tabsBackdrop)
 *   with depthEffect + chromaticAberration (dispersion) + InnerShadow
 * - Gravity-rotated specular EdgeStroke reacting to phone tilt via accelerometer
 * - Velocity-squashing damped spring drag physics + touch specular highlight
 */
@Composable
fun MiuixIosLiquidGlassNavigationBar(
    items: List<NavigationItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: LayerBackdrop?,
    enableBlur: Boolean = true,
    displayMode: NavigationBarDisplayMode = NavigationBarDisplayMode.IconAndText,
    badge: (Int) -> (@Composable () -> Unit)? = { null },
    customTabBitmaps: Map<Int, ImageBitmap> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val tabsCount = items.size
    val currentIndex = selectedIndex.coerceIn(0, tabsCount - 1)
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val animationScope = rememberCoroutineScope()

    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val isBlurActive = enableBlur && backdrop != null && isRuntimeShaderSupported()

    val accentColor = MiuixTheme.colorScheme.primary
    val containerColor = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = if (isBlurActive) 0.40f else 0.94f)
    val tabContentColor = MiuixTheme.colorScheme.onSurface
    val pillShape = remember { RoundedCornerShape(32.dp) }

    val restingBaseStroke = remember(isDark) {
        if (isDark) EdgeStrokes.MiddleDark else EdgeStrokes.MiddleLight
    }
    val restingPillStroke = remember(isDark) {
        if (isDark) EdgeStrokes.SmallDark else EdgeStrokes.SmallLight
    }

    var totalWidthPx by remember { mutableFloatStateOf(0f) }
    var tabWidthPx by remember { mutableFloatStateOf(0f) }
    var panelOffset by remember { mutableFloatStateOf(0f) }

    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestCurrentIndex by rememberUpdatedState(currentIndex)

    val dampedDrag = remember(animationScope, tabsCount) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = currentIndex.toFloat(),
            valueRange = 0f..(tabsCount - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 78f / 56f,
            onDragStarted = { position ->
                if (tabWidthPx > 0f) {
                    val insetPx = with(density) { 4.dp.toPx() }
                    val logicalX = if (isLtr) position.x - insetPx else totalWidthPx - position.x - insetPx
                    val target = (logicalX / tabWidthPx - 0.5f).coerceIn(0f, (tabsCount - 1).toFloat())
                    updateValue(target)
                }
            },
            onDragStopped = {
                panelOffset = 0f
                val snapped = targetValue.roundToInt().coerceIn(0, tabsCount - 1)
                animateToValue(snapped.toFloat())
                if (snapped != latestCurrentIndex) {
                    latestOnSelect(snapped)
                }
            },
            onDragCancelled = {
                panelOffset = 0f
                animateToValue(latestCurrentIndex.toFloat())
            },
            onDrag = { _, dragAmount ->
                if (tabWidthPx > 0f) {
                    val deltaTabs = (if (isLtr) dragAmount.x else -dragAmount.x) / tabWidthPx
                    val raw = targetValue + deltaTabs
                    val clamped = raw.fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    val overshoot = raw - clamped
                    panelOffset = if (abs(overshoot) > 0f) {
                        val maxShift = with(density) { 12.dp.toPx() }
                        sign(overshoot) * (1f - 1f / (1f + abs(overshoot) * 1.4f)) * maxShift * (if (isLtr) 1f else -1f)
                    } else {
                        0f
                    }
                    updateValue(clamped)
                }
            },
        )
    }

    LaunchedEffect(currentIndex) {
        if (dampedDrag.targetValue.roundToInt() != currentIndex) {
            dampedDrag.animateToValue(currentIndex.toFloat())
        }
    }

    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(
            animationScope = animationScope,
            position = { size, offset ->
                val insetPx = with(density) { 4.dp.toPx() }
                val indicatorCenterX = insetPx + (dampedDrag.value + 0.5f) * tabWidthPx
                val x = if (isLtr) indicatorCenterX else size.width - indicatorCenterX
                Offset(x.coerceIn(0f, size.width), offset.y.coerceIn(0f, size.height))
            },
        )
    }

    val tabsBackdrop = rememberLayerBackdrop()
    val combinedBackdrop = if (isBlurActive && backdrop != null) {
        rememberCombinedBackdrop(backdrop, tabsBackdrop)
    } else {
        null
    }

    fun activateTab(index: Int) {
        dampedDrag.animateToValue(index.toFloat())
        if (index != currentIndex) latestOnSelect(index)
    }

    val systemBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val floatingMargin = when {
        systemBottom <= 16.dp -> 16.dp
        systemBottom >= 26.dp -> systemBottom
        else -> 12.dp + systemBottom
    }

    val tabsContent: @Composable RowScope.() -> Unit = {
        val tabScale = LocalMiuixIosTabScale.current
        items.forEachIndexed { index, item ->
            Column(
                modifier = Modifier
                    .semantics(mergeDescendants = true) {
                        selected = index == currentIndex
                        role = Role.Tab
                        onClick {
                            activateTab(index)
                            true
                        }
                    }
                    .onKeyEvent { event ->
                        val isActivationKey = event.key == Key.Enter ||
                            event.key == Key.NumPadEnter ||
                            event.key == Key.Spacebar
                        if (isActivationKey) {
                            if (event.type == KeyEventType.KeyUp) activateTab(index)
                            true
                        } else {
                            false
                        }
                    }
                    .focusable()
                    .weight(1f)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val s = tabScale()
                        scaleX = s
                        scaleY = s
                    },
                verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                horizontalAlignment = CenterHorizontally,
            ) {
                val customBmp = customTabBitmaps[index]
                val showLabel = when (displayMode) {
                    NavigationBarDisplayMode.IconOnly -> false
                    NavigationBarDisplayMode.IconWithSelectedLabel -> index == currentIndex
                    else -> true
                }
                BadgedBox(badge = { badge(index)?.invoke() }) {
                    if (customBmp != null) {
                        Image(
                            bitmap = customBmp,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(if (showLabel) 24.dp else 28.dp)
                                .clip(CircleShape),
                        )
                    } else {
                        Icon(
                            modifier = Modifier.size(if (showLabel) 21.dp else 25.dp),
                            imageVector = item.icon,
                            contentDescription = null,
                        )
                    }
                }
                if (showLabel) {
                    Text(
                        text = item.label,
                        fontSize = 10.sp,
                        fontWeight = if (index == currentIndex) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .windowInsetsPadding(
                    WindowInsets.displayCutout.union(WindowInsets.navigationBars)
                        .only(WindowInsetsSides.Horizontal),
                )
                .padding(bottom = floatingMargin, start = 18.dp, end = 18.dp)
                .fillMaxWidth(),
            contentAlignment = Alignment.CenterStart,
        ) {
            CompositionLocalProvider(LocalContentColor provides tabContentColor) {
                Row(
                    modifier = Modifier
                        .selectableGroup()
                        .onSizeChanged { coords ->
                            totalWidthPx = coords.width.toFloat()
                            val contentWidthPx = totalWidthPx - with(density) { 8.dp.toPx() }
                            tabWidthPx = (contentWidthPx / tabsCount).coerceAtLeast(0f)
                        }
                        .graphicsLayer { translationX = panelOffset }
                        .dropShadow(
                            shape = pillShape,
                            shadow = Shadow(
                                radius = 10.dp,
                                color = Color.Black,
                                alpha = if (isDark) 0.22f else 0.10f,
                            ),
                        )
                        .then(
                            if (isBlurActive && backdrop != null) {
                                Modifier.drawBackdrop(
                                    backdrop = backdrop,
                                    shape = { pillShape },
                                    effects = {
                                        padding = maxOf(padding, 40.dp.toPx())
                                        vibrancy()
                                        blur(4.dp.toPx(), 4.dp.toPx())
                                        lens(
                                            refractionHeight = 24.dp.toPx(),
                                            refractionAmount = 24.dp.toPx(),
                                        )
                                    },
                                    onDrawFront = {
                                        drawEdgeStroke(
                                            shape = pillShape,
                                            stroke = restingBaseStroke,
                                            alpha = 0.78f,
                                        )
                                    },
                                    layerBlock = {
                                        val width = size.width.coerceAtLeast(1f)
                                        val s = lerp(1f, 1f + 16.dp.toPx() / width, dampedDrag.pressProgress)
                                        scaleX = s
                                        scaleY = s
                                    },
                                    onDrawSurface = { drawRect(containerColor) },
                                )
                            } else {
                                Modifier.background(containerColor, pillShape)
                            },
                        )
                        .then(
                            if (isBlurActive) {
                                interactiveHighlight.modifier.then(interactiveHighlight.gestureModifier)
                            } else {
                                Modifier
                            },
                        )
                        .then(dampedDrag.modifier)
                        .height(64.dp)
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = tabsContent,
                )
            }

            // Offscreen accent-tinted layer captured by tabsBackdrop so the sliding liquid lens magnifies active color
            // Lightweight capture without redundant second AGSL blur pass (cuts GPU cost in half during scroll)
            if (isBlurActive && backdrop != null) {
                CompositionLocalProvider(
                    LocalMiuixIosTabScale provides { lerp(1f, 1.2f, dampedDrag.pressProgress) },
                    LocalContentColor provides accentColor,
                ) {
                    Row(
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .alpha(0f)
                            .layerBackdrop(tabsBackdrop)
                            .graphicsLayer { translationX = panelOffset }
                            .background(containerColor, pillShape)
                            .height(56.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = tabsContent,
                    )
                }
            }

            if (tabWidthPx > 0f) {
                val tabWidthDp = with(density) { tabWidthPx.toDp() }
                if (isBlurActive && combinedBackdrop != null) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .graphicsLayer {
                                val progressOffset = dampedDrag.value * tabWidthPx
                                translationX = if (isLtr) progressOffset + panelOffset else -progressOffset + panelOffset
                            }
                            .drawBackdrop(
                                backdrop = combinedBackdrop,
                                shape = { pillShape },
                                effects = {
                                    val progress = dampedDrag.pressProgress
                                    lens(
                                        refractionHeight = 10.dp.toPx() * progress,
                                        refractionAmount = 14.dp.toPx() * progress,
                                        depthEffect = true,
                                        chromaticAberration = 0.5f,
                                    )
                                },
                                onDrawFront = {
                                    if (dampedDrag.pressProgress > 0.01f) {
                                        drawEdgeStroke(
                                            shape = pillShape,
                                            stroke = restingPillStroke,
                                            alpha = dampedDrag.pressProgress,
                                        )
                                    }
                                },
                                layerBlock = {
                                    scaleX = dampedDrag.scaleX
                                    scaleY = dampedDrag.scaleY
                                    val v = dampedDrag.velocity / 10f
                                    scaleX /= 1f - (v * 0.75f).coerceIn(-0.2f, 0.2f)
                                    scaleY *= 1f - (v * 0.25f).coerceIn(-0.2f, 0.2f)
                                },
                                onDrawSurface = {
                                    val progress = dampedDrag.pressProgress
                                    drawRect(
                                        color = if (!isDark) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.12f),
                                        alpha = 1f - progress,
                                    )
                                    drawRect(Color.Black.copy(alpha = 0.03f * progress))
                                },
                            )
                            .innerShadow(shape = pillShape) {
                                InnerShadow(
                                    radius = 8.dp * dampedDrag.pressProgress,
                                    color = Color.Black.copy(alpha = 0.15f),
                                    alpha = dampedDrag.pressProgress,
                                )
                            }
                            .height(56.dp)
                            .width(tabWidthDp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .graphicsLayer {
                                val progressOffset = dampedDrag.value * tabWidthPx
                                translationX = if (isLtr) progressOffset + panelOffset else -progressOffset + panelOffset
                            }
                            .clip(pillShape)
                            .background(accentColor.copy(alpha = 0.15f), pillShape)
                            .height(56.dp)
                            .width(tabWidthDp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides accentColor) {
                            Row(
                                modifier = Modifier
                                    .clearAndSetSemantics {}
                                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                                    .requiredWidth(with(density) { (totalWidthPx - 8.dp.toPx()).toDp() })
                                    .height(56.dp)
                                    .graphicsLayer {
                                        val progressOffset = dampedDrag.value * tabWidthPx
                                        translationX = if (isLtr) -progressOffset else progressOffset
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                content = tabsContent,
                            )
                        }
                    }
                }
            }
        }
    }
}
