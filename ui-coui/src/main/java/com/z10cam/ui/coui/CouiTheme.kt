package com.z10cam.ui.coui

import android.content.Context
import android.os.Build
import android.provider.Settings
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import com.z10cam.core.model.CouiAppearanceState
import com.z10cam.core.util.UserActivityMonitor
import com.z10cam.ui.coui.studio.CouiVideoFrameClock
import io.github.suqi8.coui.kmp.basic.ScrollBehavior
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.blur.BlendColorEntry
import io.github.suqi8.coui.kmp.blur.BlurDefaults
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.highlight.Highlight
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.blur.textureBlur
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.Colors
import io.github.suqi8.coui.kmp.theme.ThemeColorSpec
import io.github.suqi8.coui.kmp.theme.ThemePaletteStyle
import io.github.suqi8.coui.kmp.theme.darkColorScheme
import io.github.suqi8.coui.kmp.theme.lightColorScheme
import org.json.JSONObject
import kotlin.math.roundToInt

val LocalCouiAppearance = compositionLocalOf { CouiAppearanceState() }

val LocalCouiSliderDragLock = compositionLocalOf<(Boolean) -> Unit> { {} }

fun Modifier.couiLockPagerOnTouch(lockPager: (Boolean) -> Unit): Modifier =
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

val CouiKeyColors: List<Pair<String, Color>> = listOf(
    "Blue" to Color(0xFF3482FF),
    "Green" to Color(0xFF36D167),
    "Purple" to Color(0xFF7C4DFF),
    "Yellow" to Color(0xFFFFB21D),
    "Orange" to Color(0xFFFF5722),
    "Pink" to Color(0xFFE91E63),
    "Teal" to Color(0xFF00BCD4),
)

fun couiKeyColorFor(index: Int): Color? =
    if (index <= 0) null else CouiKeyColors.getOrNull(index - 1)?.second

internal fun Color.opaqueOver(background: Color): Color {
    if (alpha >= 1f) return this
    val inv = 1f - alpha
    val outA = alpha + background.alpha * inv
    if (outA <= 0f) return Color.Transparent
    return Color(
        red = (red * alpha + background.red * background.alpha * inv) / outA,
        green = (green * alpha + background.green * background.alpha * inv) / outA,
        blue = (blue * alpha + background.blue * background.alpha * inv) / outA,
        alpha = 1f,
    )
}

/**
 * Resolves COUI Monet [Colors] using public lightColorScheme/darkColorScheme + material-color-utilities 6.0.0.
 * Avoids coui-ui 2.1.0's internal MCU 5.0.0 reference (com.materialkolor.scheme.DynamicScheme$Platform)
 * which crashes when miuix-ui 0.9.5-rc02 upgrades MCU to 6.0.0 on the shared app classpath.
 */
private fun resolveCouiMonetColors(
    context: Context,
    isDark: Boolean,
    keyColor: Color?,
    colorSpec: ThemeColorSpec,
    paletteStyle: ThemePaletteStyle,
): Colors {
    val seedColor = keyColor ?: readSystemWallpaperSeedColor(context)
    val effectiveStyle = if (keyColor != null) paletteStyle else readSystemWallpaperPaletteStyle(context)
    val effectiveSpec = if (keyColor != null) {
        colorSpec
    } else if (Build.VERSION.SDK_INT >= 36) {
        ThemeColorSpec.Spec2025
    } else {
        ThemeColorSpec.Spec2021
    }

    val supportsSpec2025 = effectiveStyle in setOf(
        ThemePaletteStyle.TonalSpot,
        ThemePaletteStyle.Neutral,
        ThemePaletteStyle.Vibrant,
        ThemePaletteStyle.Expressive,
    )
    val specVersion = if (effectiveSpec == ThemeColorSpec.Spec2025 && supportsSpec2025) {
        ColorSpec.SpecVersion.SPEC_2025
    } else {
        ColorSpec.SpecVersion.SPEC_2021
    }

    val hct = Hct.fromInt(seedColor.toArgb())
    val platform = DynamicScheme.Platform.PHONE
    val scheme: DynamicScheme = when (effectiveStyle) {
        ThemePaletteStyle.TonalSpot -> SchemeTonalSpot(hct, isDark, 0.0, specVersion, platform)
        ThemePaletteStyle.Neutral -> SchemeNeutral(hct, isDark, 0.0, specVersion, platform)
        ThemePaletteStyle.Vibrant -> SchemeVibrant(hct, isDark, 0.0, specVersion, platform)
        ThemePaletteStyle.Expressive -> SchemeExpressive(hct, isDark, 0.0, specVersion, platform)
        ThemePaletteStyle.Rainbow -> SchemeRainbow(hct, isDark, 0.0, specVersion, platform)
        ThemePaletteStyle.FruitSalad -> SchemeFruitSalad(hct, isDark, 0.0, specVersion, platform)
        ThemePaletteStyle.Monochrome -> SchemeMonochrome(hct, isDark, 0.0, specVersion, platform)
        ThemePaletteStyle.Fidelity -> SchemeFidelity(hct, isDark, 0.0, specVersion, platform)
        ThemePaletteStyle.Content -> SchemeContent(hct, isDark, 0.0, specVersion, platform)
    }

    val primary = Color(scheme.primary)
    val onPrimary = Color(scheme.onPrimary)
    val error = Color(scheme.error)
    val onError = Color(scheme.onError)
    val secondaryContainer = Color(scheme.secondaryContainer)
    val background = Color(scheme.background)
    val surface = Color(scheme.surface)
    val onSurface = Color(scheme.onSurface)
    val surfaceContainer = Color(scheme.surfaceContainer)
    val surfaceContainerHigh = Color(scheme.surfaceContainerHigh)
    val surfaceContainerHighest = Color(scheme.surfaceContainerHighest)
    val outline = Color(scheme.outline)
    val outlineVariant = Color(scheme.outlineVariant)

    val sliderBg = primary.copy(alpha = 0.20f).opaqueOver(surface)
    val disabledSecondary = surfaceContainerHigh.copy(alpha = 0.60f).opaqueOver(surface)
    val containerTheme = primary.copy(alpha = if (isDark) 0.24f else 0.14f)
    val containerThemeHalf = primary.copy(alpha = if (isDark) 0.14f else 0.08f)
    val labelSecondary = onSurface.copy(alpha = 0.54f)
    val labelSecondaryVariant = onSurface.copy(alpha = 0.40f)
    val labelTertiary = onSurface.copy(alpha = if (isDark) 0.30f else 0.26f)
    val labelQuaternary = onSurface.copy(alpha = if (isDark) 0.15f else 0.08f)
    val bgElevated = if (isDark) background else surface

    return if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            error = error,
            onError = onError,
            secondaryVariant = surfaceContainerHigh,
            disabledSecondaryVariant = disabledSecondary,
            secondaryContainer = secondaryContainer,
            secondary = primary.copy(alpha = 0.85f),
            surfaceContainerHighest = surfaceContainerHighest,
            outline = outline,
            sliderBackground = sliderBg,
            dialogButton = surfaceContainerHigh,
            dragHandle = outlineVariant,
            secondaryButton = surfaceContainerHigh,
            disabledSecondaryButton = disabledSecondary,
            backgroundTop = surfaceContainerHighest,
            primaryTextOnPopup = primary,
            press = onSurface.copy(alpha = 0.20f),
            hover = onSurface.copy(alpha = 0.15f),
            focus = primary.copy(alpha = 0.20f),
            focusOutline = primary,
            primaryText = primary,
            labelTheme = primary,
            link = primary,
            containerTheme = containerTheme,
            containerThemeHalftone = containerThemeHalf,
            textColorHighlight = primary.copy(alpha = 0.30f),
            background = background,
            surface = background,
            backgroundElevated = background,
            backgroundElevatedWithCard = bgElevated,
            backgroundWithCard = surface,
            surfaceTop = surfaceContainerHighest,
            surfaceWithCard = bgElevated,
            bar = background,
            bottomBar = background,
            card = surfaceContainer,
            cardBackground = surfaceContainer,
            cardPressed = surfaceContainerHigh,
            labelPrimary = onSurface,
            labelPrimaryVariant = onSurface.copy(alpha = 0.72f),
            labelSecondary = labelSecondary,
            labelSecondaryVariant = labelSecondaryVariant,
            labelTertiary = labelTertiary,
            labelQuaternary = labelQuaternary,
            labelOnColor = onPrimary,
            disabledNeutral = labelTertiary,
            hintNeutral = labelTertiary,
            container4 = onSurface.copy(alpha = 0.10f),
            container8 = onSurface.copy(alpha = 0.10f),
            container12 = onSurface.copy(alpha = 0.20f),
            container16 = onSurface.copy(alpha = 0.25f),
            containerSolid = surfaceContainerHigh,
            fillSolid = surfaceContainerHigh,
            fillThin = onSurface.copy(alpha = 0.08f),
            controls = onSurface.copy(alpha = 0.25f),
            divider = outlineVariant,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            error = error,
            onError = onError,
            secondaryVariant = surfaceContainerHigh,
            disabledSecondaryVariant = disabledSecondary,
            secondaryContainer = secondaryContainer,
            secondary = primary.copy(alpha = 0.85f),
            surfaceContainerHighest = surfaceContainerHighest,
            outline = outline,
            sliderBackground = sliderBg,
            dialogButton = surfaceContainerHigh,
            dragHandle = outlineVariant,
            secondaryButton = surfaceContainerHigh,
            disabledSecondaryButton = disabledSecondary,
            backgroundTop = surfaceContainerHighest,
            primaryTextOnPopup = primary,
            press = onSurface.copy(alpha = 0.12f),
            hover = onSurface.copy(alpha = 0.08f),
            focus = primary.copy(alpha = 0.12f),
            focusOutline = primary,
            primaryText = primary,
            labelTheme = primary,
            link = primary,
            containerTheme = containerTheme,
            containerThemeHalftone = containerThemeHalf,
            textColorHighlight = primary.copy(alpha = 0.24f),
            background = background,
            surface = background,
            backgroundElevated = background,
            backgroundElevatedWithCard = bgElevated,
            backgroundWithCard = surface,
            surfaceTop = surfaceContainerHighest,
            surfaceWithCard = bgElevated,
            bar = background,
            bottomBar = background,
            card = surfaceContainer,
            cardBackground = surfaceContainer,
            cardPressed = surfaceContainerHigh,
            labelPrimary = onSurface,
            labelPrimaryVariant = onSurface.copy(alpha = 0.72f),
            labelSecondary = labelSecondary,
            labelSecondaryVariant = labelSecondaryVariant,
            labelTertiary = labelTertiary,
            labelQuaternary = labelQuaternary,
            labelOnColor = onPrimary,
            disabledNeutral = labelTertiary,
            hintNeutral = labelTertiary,
            container4 = onSurface.copy(alpha = 0.04f),
            container8 = onSurface.copy(alpha = 0.08f),
            container12 = onSurface.copy(alpha = 0.12f),
            container16 = onSurface.copy(alpha = 0.16f),
            containerSolid = surfaceContainerHigh,
            fillSolid = surfaceContainerHigh,
            fillThin = onSurface.copy(alpha = 0.04f),
            controls = onSurface.copy(alpha = 0.16f),
            divider = outlineVariant,
        )
    }
}

private fun readSystemWallpaperSeedColor(context: Context): Color {
    runCatching {
        val raw = Settings.Secure.getString(
            context.contentResolver,
            "theme_customization_overlay_packages",
        )
        if (!raw.isNullOrBlank()) {
            val paletteHex = JSONObject(raw).optString("android.theme.customization.system_palette", "")
            if (paletteHex.isNotBlank()) {
                val normalized = if (paletteHex.startsWith("#")) paletteHex else "#$paletteHex"
                return Color(android.graphics.Color.parseColor(normalized))
            }
        }
    }
    return runCatching {
        Color(context.resources.getColor(android.R.color.system_accent1_500, context.theme))
    }.getOrDefault(Color(0xFF3482FF))
}

private fun readSystemWallpaperPaletteStyle(context: Context): ThemePaletteStyle {
    return runCatching {
        val raw = Settings.Secure.getString(
            context.contentResolver,
            "theme_customization_overlay_packages",
        ) ?: return ThemePaletteStyle.TonalSpot
        when (JSONObject(raw).optString("android.theme.customization.theme_style", "TONAL_SPOT").uppercase()) {
            "VIBRANT" -> ThemePaletteStyle.Vibrant
            "EXPRESSIVE" -> ThemePaletteStyle.Expressive
            "SPRITZ", "NEUTRAL" -> ThemePaletteStyle.Neutral
            "RAINBOW" -> ThemePaletteStyle.Rainbow
            "FRUIT_SALAD" -> ThemePaletteStyle.FruitSalad
            "MONOCHROME", "MONOCHROMATIC" -> ThemePaletteStyle.Monochrome
            "FIDELITY" -> ThemePaletteStyle.Fidelity
            "CONTENT" -> ThemePaletteStyle.Content
            else -> ThemePaletteStyle.TonalSpot
        }
    }.getOrDefault(ThemePaletteStyle.TonalSpot)
}

@Composable
fun CouiAppTheme(
    appearance: CouiAppearanceState,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isAmoled = appearance.colorMode == 6
    val isDark = when (appearance.colorMode) {
        1, 4 -> false
        2, 5, 6 -> true
        else -> systemDark
    }
    val isMonet = appearance.colorMode in 3..5
    val keyColor = couiKeyColorFor(appearance.seedIndex)
    val spec = ThemeColorSpec.entries.getOrNull(appearance.colorSpec) ?: ThemeColorSpec.Spec2021
    val style = ThemePaletteStyle.entries.getOrNull(appearance.paletteStyle) ?: ThemePaletteStyle.Content
    val studio = appearance.studio
    val resolvedColors = remember(
        isMonet,
        isDark,
        isAmoled,
        keyColor,
        spec,
        style,
        studio.hasActiveBackground,
        studio.cardOpacity,
        studio.textContrastPreset,
    ) {
        val base = if (isMonet) {
            resolveCouiMonetColors(
                context = context,
                isDark = isDark,
                keyColor = keyColor,
                colorSpec = spec,
                paletteStyle = style,
            )
        } else if (isDark) {
            darkColorScheme()
        } else {
            lightColorScheme()
        }
        val amoledAdjusted = if (isAmoled) {
            base.copy(
                background = Color.Black,
                surface = Color.Black,
                backgroundElevated = Color.Black,
                backgroundElevatedWithCard = Color(0xFF0A0A0D),
                backgroundWithCard = Color.Black,
                bar = Color.Black,
                bottomBar = Color.Black,
                card = Color(0xFF121216),
                cardBackground = Color(0xFF121216),
                cardPressed = Color(0xFF1C1C22),
            )
        } else {
            base
        }
        val cardAdjusted = if (studio.hasActiveBackground) {
            val alpha = studio.cardOpacity.coerceIn(0.35f, 1.0f)
            val solidCard = amoledAdjusted.card.opaqueOver(amoledAdjusted.background)
            amoledAdjusted.copy(
                card = solidCard.copy(alpha = alpha),
                cardBackground = solidCard.copy(alpha = alpha),
            )
        } else {
            amoledAdjusted
        }
        when (studio.textContrastPreset) {
            1 -> cardAdjusted.copy(
                labelPrimary = Color.White,
                labelPrimaryVariant = Color.White.copy(alpha = 0.86f),
                labelSecondary = Color.White.copy(alpha = 0.72f),
            )
            2 -> cardAdjusted.copy(
                labelPrimary = Color(0xFF111114),
                labelPrimaryVariant = Color(0xFF1E1E24),
                labelSecondary = Color(0xFF33333B),
            )
            3 -> cardAdjusted.copy(
                labelSecondary = cardAdjusted.labelPrimary.copy(alpha = 0.78f),
                labelSecondaryVariant = cardAdjusted.labelPrimary.copy(alpha = 0.65f),
            )
            else -> cardAdjusted
        }
    }

    val baseDensity = LocalDensity.current
    val scale = appearance.densityScale.coerceIn(0.75f, 1.25f)
    val scaledDensity = remember(baseDensity, scale) {
        Density(density = baseDensity.density * scale, fontScale = baseDensity.fontScale)
    }

    CompositionLocalProvider(
        LocalCouiAppearance provides appearance,
        LocalDensity provides scaledDensity,
    ) {
        COUITheme(
            colors = resolvedColors,
            content = content,
        )
    }
}

@Composable
fun isCouiDarkTheme(): Boolean = when (LocalCouiAppearance.current.colorMode) {
    1, 4 -> false
    2, 5, 6 -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun Modifier.couiPageNestedScroll(scrollBehavior: ScrollBehavior): Modifier {
    val appearance = LocalCouiAppearance.current
    if (!appearance.showTopAppBar) return this
    if (appearance.topBarStyle == 0) {
        return this.nestedScroll(scrollBehavior.nestedScrollConnection)
    }
    // Floating / Floating Glass top bars do not collapse; track contentOffset passively
    // without ever consuming vertical scroll deltas (prevents scroll freeze when TopAppBar isn't mounted).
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
fun rememberCouiRootBackdrop(): LayerBackdrop? {
    val appearance = LocalCouiAppearance.current
    if (!appearance.enableBlur || !isRuntimeShaderSupported()) return null
    val bgColor by rememberUpdatedState(COUITheme.colorScheme.background)
    val isVideoBg by rememberUpdatedState(appearance.studio.bgMode == 3)
    return rememberLayerBackdrop {
        if (isVideoBg) {
            CouiVideoFrameClock.frameTick
        }
        drawRect(bgColor)
        drawContent()
    }
}

@Composable
fun CouiBlurredBar(
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean,
    topBarStyle: Int = 0,
    scrollFadeAlpha: Float = 1f,
    content: @Composable () -> Unit,
) {
    val isDark = isCouiDarkTheme()
    val tintAlpha = (if (isDark) 0.56f else 0.60f) * scrollFadeAlpha
    val baseColor = COUITheme.colorScheme.background.opaqueOver(if (isDark) Color.Black else Color.White)
    Box(
        modifier = if (blurEnabled && backdrop != null) {
            Modifier.textureBlur(
                backdrop = backdrop,
                shape = RectangleShape,
                blurRadius = 26f,
                colors = BlurDefaults.blurColors(
                    blendColors = listOf(
                        BlendColorEntry(color = baseColor.copy(alpha = tintAlpha)),
                    ),
                ),
            )
        } else {
            Modifier.background(baseColor.copy(alpha = scrollFadeAlpha.coerceIn(0.62f, 1f)))
        },
    ) {
        content()
    }
}

/**
 * Sleek floating / floating-glass header pill positioned cleanly BELOW statusBarsPadding(),
 * replacing the old oversized rounded slab that swallowed status bar insets.
 */
@Composable
fun CouiFloatingTopBar(
    title: String,
    subtitle: String,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean,
    glassStyle: Boolean,
    scrollFadeAlpha: Float = 1f,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    val isDark = isCouiDarkTheme()
    val pillShape = RoundedCornerShape(28.dp)
    val baseColor = COUITheme.colorScheme.background.opaqueOver(if (isDark) Color.Black else Color.White)
    val cardColor = COUITheme.colorScheme.card.opaqueOver(baseColor)
    val highlight = remember(isDark) {
        if (isDark) Highlight.GlassStrokeMiddleDark else Highlight.GlassStrokeMiddleLight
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
                    if (glassStyle && blurEnabled && backdrop != null) {
                        val glassTint = if (isDark) Color(0xFF181C26) else Color.White
                        Modifier.textureBlur(
                            backdrop = backdrop,
                            shape = pillShape,
                            blurRadius = 30f,
                            colors = BlurDefaults.blurColors(
                                blendColors = listOf(
                                    BlendColorEntry(
                                        color = glassTint.copy(
                                            alpha = ((if (isDark) 0.36f else 0.58f) * scrollFadeAlpha).coerceIn(0.18f, 0.72f),
                                        ),
                                    ),
                                ),
                            ),
                            highlight = highlight,
                        )
                    } else if (glassStyle) {
                        Modifier
                            .background(cardColor.copy(alpha = (0.78f * scrollFadeAlpha).coerceIn(0.45f, 0.94f)), pillShape)
                            .border(1.dp, Color.White.copy(alpha = if (isDark) 0.16f else 0.45f), pillShape)
                    } else {
                        Modifier
                            .background(cardColor.copy(alpha = (0.90f * scrollFadeAlpha).coerceIn(0.55f, 1f)), pillShape)
                            .border(1.dp, COUITheme.colorScheme.outline.copy(alpha = 0.16f), pillShape)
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
                    color = COUITheme.colorScheme.labelPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = COUITheme.colorScheme.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            actions()
        }
    }
}

@Composable
fun CouiTextInputField(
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
    val appearance = LocalCouiAppearance.current
    val corner = if (appearance.enableSquircle) 14.dp else 10.dp
    val shape = RoundedCornerShape(corner)
    val fieldContent: @Composable (Modifier) -> Unit = { boxModifier ->
        Box(
            modifier = boxModifier
                .fillMaxWidth()
                .clip(shape)
                .background(COUITheme.colorScheme.surfaceContainerHighest)
                .border(1.dp, COUITheme.colorScheme.outline.copy(alpha = 0.25f), shape)
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = COUITheme.textStyles.bodyM,
                    color = COUITheme.colorScheme.labelSecondary,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = maxLines,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                textStyle = COUITheme.textStyles.bodyM.copy(
                    color = COUITheme.colorScheme.labelPrimary,
                ),
                cursorBrush = SolidColor(COUITheme.colorScheme.primary),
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
                style = COUITheme.textStyles.bodyM.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = COUITheme.colorScheme.labelSecondary,
                modifier = Modifier.padding(start = 4.dp),
            )
            fieldContent(Modifier)
        }
    } else {
        fieldContent(modifier)
    }
}

@Composable
fun CouiPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) COUITheme.colorScheme.primary else COUITheme.colorScheme.surfaceContainerHighest
    val fg = if (selected) COUITheme.colorScheme.onPrimary else COUITheme.colorScheme.labelPrimary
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
fun CouiActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    val bg = if (primary) COUITheme.colorScheme.primary else COUITheme.colorScheme.surfaceContainerHighest
    val fg = if (primary) COUITheme.colorScheme.onPrimary else COUITheme.colorScheme.labelPrimary
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun CouiFPSMonitor(modifier: Modifier = Modifier) {
    var stats by remember { mutableStateOf(CouiFpsStats.Empty) }
    var refFps by remember { mutableIntStateOf(0) }
    var parentSize by remember { mutableStateOf(IntSize.Zero) }
    var pillSize by remember { mutableStateOf(IntSize.Zero) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val avgTargetColor by remember { derivedStateOf { couiHealthColor(stats.avg, refFps) } }
    val lowTargetColor by remember { derivedStateOf { couiHealthColor(stats.low1, refFps) } }
    val avgColor by animateColorAsState(avgTargetColor, label = "couiFpsAvg")
    val lowColor by animateColorAsState(lowTargetColor, label = "couiFpsLow")

    fun clampOffset(raw: Offset): Offset {
        val xMin = -(parentSize.width - pillSize.width).toFloat().coerceAtLeast(0f)
        val yMax = (parentSize.height - pillSize.height).toFloat().coerceAtLeast(0f)
        return Offset(
            x = raw.x.coerceIn(xMin, 0f),
            y = raw.y.coerceIn(0f, yMax),
        )
    }

    val isDark = isCouiDarkTheme()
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
                    color = COUITheme.colorScheme.surfaceContainerHighest.copy(alpha = if (isDark) 0.72f else 0.84f),
                    shape = pillShape,
                )
                .border(1.dp, Color.White.copy(alpha = if (isDark) 0.14f else 0.40f), pillShape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val secondary = COUITheme.colorScheme.labelSecondary
            val compactStyle = COUITheme.textStyles.bodyM.copy(fontSize = 11.sp)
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
                            val newStats = CouiFpsStats(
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
private data class CouiFpsStats(val avg: Int, val low1: Int) {
    companion object {
        val Empty = CouiFpsStats(0, 0)
    }
}

private fun couiHealthColor(value: Int, ref: Int): Color {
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
