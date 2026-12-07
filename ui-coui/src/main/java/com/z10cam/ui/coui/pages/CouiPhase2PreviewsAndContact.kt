package com.z10cam.ui.coui.pages

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.z10cam.core.R as CoreR
import com.z10cam.core.util.TelegramProfileFetcher
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.SmallTitle
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val GITHUB_REPO_URL = "https://github.com/minhkhoi1516/Z10-Vip"
private const val GITHUB_ISSUE_URL = "https://github.com/minhkhoi1516/Z10-Vip/issues/new"

private data class PreviewAxis(val damping: Float, val stiffness: Float)
private data class PreviewMotion(
    val x: PreviewAxis,
    val y: PreviewAxis,
    val w: PreviewAxis,
    val h: PreviewAxis,
    val r: PreviewAxis,
    val labelRes: Int,
)

private fun previewMotionFor(preset: Int, opened: Boolean): PreviewMotion = when (preset) {
    // Mirrors exact 6-axis Open/Close springs in LauncherAnimationPresetHook.providerProfileFor()
    1 -> if (opened) {
        PreviewMotion(PreviewAxis(0.89f, 640f), PreviewAxis(0.89f, 600f), PreviewAxis(0.94f, 685f), PreviewAxis(0.95f, 740f), PreviewAxis(0.94f, 685f), CoreR.string.preview_anim_1)
    } else {
        PreviewMotion(PreviewAxis(0.88f, 360f), PreviewAxis(0.88f, 340f), PreviewAxis(0.90f, 370f), PreviewAxis(0.92f, 395f), PreviewAxis(0.94f, 420f), CoreR.string.preview_anim_1)
    }
    2 -> if (opened) {
        PreviewMotion(PreviewAxis(1.04f, 580f), PreviewAxis(1.04f, 560f), PreviewAxis(1.04f, 620f), PreviewAxis(1.04f, 680f), PreviewAxis(1.04f, 640f), CoreR.string.preview_anim_2)
    } else {
        PreviewMotion(PreviewAxis(1.04f, 265f), PreviewAxis(1.04f, 245f), PreviewAxis(1.04f, 250f), PreviewAxis(1.04f, 275f), PreviewAxis(1.04f, 310f), CoreR.string.preview_anim_2)
    }
    3 -> if (opened) {
        PreviewMotion(PreviewAxis(0.94f, 520f), PreviewAxis(0.90f, 480f), PreviewAxis(0.98f, 560f), PreviewAxis(0.98f, 640f), PreviewAxis(0.96f, 540f), CoreR.string.preview_anim_3)
    } else {
        PreviewMotion(PreviewAxis(0.87f, 285f), PreviewAxis(0.85f, 240f), PreviewAxis(0.98f, 460f), PreviewAxis(0.95f, 440f), PreviewAxis(0.96f, 480f), CoreR.string.preview_anim_3)
    }
    else -> PreviewMotion(PreviewAxis(0.90f, 340f), PreviewAxis(0.90f, 340f), PreviewAxis(0.90f, 340f), PreviewAxis(0.90f, 340f), PreviewAxis(0.90f, 340f), CoreR.string.preview_anim_0)
}

/**
 * Multi-layer real-physics interactive preview for App Open/Close Animation Presets.
 * Mirrors LauncherAnimationPresetHook's per-OS springs + signature choreography:
 * - iOS 26/27: 3D radial surrounding-icon scatter/gather + liquid droplet warp
 * - ColorOS 17: zero-overshoot frosted workspace sink/dim + velvety bloom
 * - HyperOS 4: curved-arc swoop + target icon elastic landing squish on Close
 */
@Composable
fun CouiAppAnimPresetPreview(
    preset: Int,
    antiThermal: Boolean,
) {
    var opened by remember { mutableStateOf(false) }
    var prevOpened by remember { mutableStateOf(false) }
    val landingSquish = remember { Animatable(1f) }
    val motion = previewMotionFor(preset, opened)
    val label = stringResource(motion.labelRes)

    LaunchedEffect(opened, preset) {
        val justClosed = prevOpened && !opened
        prevOpened = opened
        if (justClosed && preset == 3) {
            // Mirrors HomeChoreography HyperOS 4 target icon elastic landing squish
            delay(135L)
            landingSquish.animateTo(0.78f, tween(durationMillis = 55))
            landingSquish.animateTo(1.11f, tween(durationMillis = 90))
            landingSquish.animateTo(0.97f, tween(durationMillis = 65))
            landingSquish.animateTo(1.00f, tween(durationMillis = 60))
        } else {
            landingSquish.snapTo(1f)
        }
    }

    val progX by animateFloatAsState(
        targetValue = if (opened) 1f else 0f,
        animationSpec = spring(dampingRatio = motion.x.damping, stiffness = motion.x.stiffness),
        label = "couiAnimPreviewX",
    )
    val progY by animateFloatAsState(
        targetValue = if (opened) 1f else 0f,
        animationSpec = spring(dampingRatio = motion.y.damping, stiffness = motion.y.stiffness),
        label = "couiAnimPreviewY",
    )
    val progW by animateFloatAsState(
        targetValue = if (opened) 1f else 0f,
        animationSpec = spring(dampingRatio = motion.w.damping, stiffness = motion.w.stiffness),
        label = "couiAnimPreviewW",
    )
    val progH by animateFloatAsState(
        targetValue = if (opened) 1f else 0f,
        animationSpec = spring(dampingRatio = motion.h.damping, stiffness = motion.h.stiffness),
        label = "couiAnimPreviewH",
    )
    val cardRadius by animateDpAsState(
        targetValue = if (opened) 22.dp else 13.dp,
        animationSpec = spring(dampingRatio = motion.r.damping, stiffness = motion.r.stiffness),
        label = "couiAnimPreviewRad",
    )

    val pClamped = progW.coerceIn(0f, 1.15f)
    val bgScale = when (preset) {
        2 -> 1f - (0.09f * pClamped.coerceAtMost(1f)) // ColorOS 17 deep frosted sink
        3 -> 1f - (0.07f * pClamped)                  // HyperOS 4 springy workspace depth
        else -> 1f - (0.06f * pClamped)
    }
    val bgAlpha = when (preset) {
        2 -> (1f - 0.52f * pClamped.coerceAtMost(1f)).coerceIn(0.45f, 1f)
        1 -> (1f - 0.28f * pClamped.coerceAtMost(1f)).coerceIn(0.65f, 1f)
        else -> (1f - 0.18f * pClamped.coerceAtMost(1f)).coerceIn(0.75f, 1f)
    }
    // iOS 26/27 mid-flight liquid droplet warp (peaks cleanly at progress 0.5, zero at endpoints)
    val dropletWave = if (preset == 1) sin(PI * progW.coerceIn(0f, 1f)).toFloat() else 0f
    val cardScaleX = landingSquish.value * (1f - 0.045f * dropletWave)
    val cardScaleY = (2f - landingSquish.value).coerceIn(0.86f, 1.16f).let { inv ->
        (if (preset == 3) (0.35f * inv + 0.65f * landingSquish.value) else 1f) * (1f + 0.055f * dropletWave)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = COUITheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(if (antiThermal) CoreR.string.preview_anim_thermal_badge else CoreR.string.preview_anim_tap_badge),
                fontSize = 11.sp,
                color = COUITheme.colorScheme.labelSecondary,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(listOf(Color(0xFF151C2E), Color(0xFF263452), Color(0xFF1A2236))),
                )
                .clickable { opened = !opened },
            contentAlignment = Alignment.Center,
        ) {
            // Surrounding wallpaper icons: iOS 26/27 scatters radially outward; ColorOS 17 dims into frost
            val scatterOffsets = listOf(-24f, 10f, 22f, 34f)
            Row(
                modifier = Modifier
                    .scale(bgScale)
                    .alpha(bgAlpha)
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(Color(0xFF38BDF8), Color(0xFF34D399), Color(0xFFFBBF24), Color(0xFFF472B6)).forEachIndexed { idx, col ->
                    val scatterX = if (preset == 1) (scatterOffsets[idx] * pClamped).dp else 0.dp
                    val scatterY = if (preset == 1) (((idx % 2) * 2 - 1) * 9f * pClamped).dp else 0.dp
                    val iconScale = if (preset == 1) (1f - 0.16f * pClamped).coerceIn(0.75f, 1.08f) else 1f
                    Box(
                        modifier = Modifier
                            .offset(x = scatterX, y = scatterY)
                            .scale(iconScale)
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(col.copy(alpha = 0.30f)),
                    )
                }
            }
            // ColorOS 17 frosted glass veil
            if (preset == 2) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0B1120).copy(alpha = (0.34f * pClamped).coerceIn(0f, 0.38f))),
                )
            }
            // Off-center icon -> full window morph showing genuine curved X/Y/W/H trajectory differences
            val widthFrac = (0.16f + (0.80f * progW)).coerceIn(0.14f, 0.98f)
            val heightDp = (44f + (80f * progH)).coerceIn(36f, 130f).dp
            val offsetX = (-66f * (1f - progX)).dp
            val offsetY = (26f * (1f - progY)).dp
            Box(
                modifier = Modifier
                    .offset(x = offsetX, y = offsetY)
                    .fillMaxWidth(widthFrac)
                    .height(heightDp)
                    .graphicsLayer {
                        scaleX = cardScaleX
                        scaleY = cardScaleY
                    }
                    .clip(RoundedCornerShape(cardRadius.coerceAtLeast(8.dp)))
                    .background(
                        Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF6366F1))),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (opened) stringResource(CoreR.string.preview_anim_tap_close) else "App",
                    fontSize = if (opened) 12.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Real-physics interactive preview for Origin Island Live Lyrics + Spring Physics + X-axis Haptic.
 */
@Composable
fun CouiIslandLyricsSpringPreview(
    liveLyrics: Boolean,
    springPreset: Int,
    hapticEnabled: Boolean,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var expanded by remember { mutableStateOf(false) }

    val (damping, stiffness) = when (springPreset) {
        1 -> 0.88f to 520f // iOS 26/27 snappy
        2 -> 0.96f to 260f // Silky soft
        3 -> 0.72f to 360f // Alive bounce
        else -> 0.86f to 360f // Stock
    }
    val pillWidth by animateDpAsState(
        targetValue = when {
            expanded -> 290.dp
            liveLyrics -> 236.dp
            else -> 132.dp
        },
        animationSpec = spring(dampingRatio = damping, stiffness = stiffness),
        label = "couiIslandW",
    )
    val pillHeight by animateDpAsState(
        targetValue = if (expanded) 78.dp else 34.dp,
        animationSpec = spring(dampingRatio = damping, stiffness = stiffness),
        label = "couiIslandH",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .width(pillWidth)
                .height(pillHeight)
                .clip(RoundedCornerShape(if (expanded) 24.dp else 18.dp))
                .background(Color(0xFF0E1117))
                .clickable {
                    expanded = !expanded
                    if (hapticEnabled) {
                        runCatching {
                            val vib = context.getSystemService(Vibrator::class.java)
                            if (vib != null && vib.hasVibrator() && Build.VERSION.SDK_INT >= 29) {
                                vib.vibrate(
                                    VibrationEffect.createPredefined(
                                        if (expanded) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK,
                                    ),
                                )
                            } else {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                    }
                }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (expanded) 44.dp else 20.dp)
                        .clip(RoundedCornerShape(if (expanded) 12.dp else 6.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFEC4899), Color(0xFF8B5CF6)))),
                )
                if (liveLyrics || expanded) {
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(if (liveLyrics) CoreR.string.preview_island_lyrics_sample else CoreR.string.preview_island_playing),
                            fontSize = if (expanded) 13.sp else 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (expanded) {
                            Text(
                                text = stringResource(CoreR.string.preview_island_expanded_hint),
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.65f),
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(8.dp, 14.dp, 10.dp, 15.dp, 7.dp).forEach { bh ->
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(bh)
                                .clip(CircleShape)
                                .background(Color(0xFFF472B6)),
                        )
                    }
                }
            }
        }
        Text(
            text = stringResource(if (hapticEnabled) CoreR.string.preview_island_tap_hint_haptic else CoreR.string.preview_island_tap_hint),
            fontSize = 11.sp,
            color = COUITheme.colorScheme.labelSecondary,
        )
    }
}

/**
 * Live-synced Telegram developer contact card (`@minhkhoi_1516`) + GitHub Repo & Bug Report card at bottom of Settings.
 */
@Composable
fun CouiTelegramContactCard(username: String = "minhkhoi_1516") {
    val context = LocalContext.current
    var profile by remember(username) { mutableStateOf(TelegramProfileFetcher.peekCached(context, username)) }

    LaunchedEffect(username) {
        profile = TelegramProfileFetcher.loadOrSync(context, username)
    }

    SmallTitle(text = stringResource(CoreR.string.settings_contact_section))
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 10.dp)
            .clickable { TelegramProfileFetcher.openTelegramProfile(context, username) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val bmp = profile.avatar
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = profile.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFF2AABEE), Color(0xFF229ED9)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("TG", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = profile.displayName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = COUITheme.colorScheme.labelPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(CoreR.string.settings_contact_tg_desc, profile.username),
                    fontSize = 12.sp,
                    color = COUITheme.colorScheme.labelSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF229ED9).copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(CoreR.string.settings_contact_open_tg),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF229ED9),
                )
            }
        }
    }

    // GitHub Repo & Issues deep-link card
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 14.dp)
            .clickable { TelegramProfileFetcher.openUrl(context, GITHUB_REPO_URL) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFF24292F), Color(0xFF0D1117)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("GH", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(CoreR.string.settings_contact_gh_title),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = COUITheme.colorScheme.labelPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(CoreR.string.settings_contact_gh_desc),
                        fontSize = 12.sp,
                        color = COUITheme.colorScheme.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(COUITheme.colorScheme.primary.copy(alpha = 0.12f))
                        .clickable { TelegramProfileFetcher.openUrl(context, GITHUB_REPO_URL) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(CoreR.string.settings_contact_gh_open),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = COUITheme.colorScheme.primary,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFEF4444).copy(alpha = 0.13f))
                        .clickable { TelegramProfileFetcher.openUrl(context, GITHUB_ISSUE_URL) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(CoreR.string.settings_contact_gh_issue),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFEF4444),
                    )
                }
            }
        }
    }
}
