package com.z10cam.ui.coui.pages

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
    // Exact Open/Close split from LauncherAnimationPresetHook.profileFor(preset, opened, yFrac=0.72f)
    1 -> if (opened) {
        PreviewMotion(PreviewAxis(0.88f, 620f), PreviewAxis(0.88f, 580f), PreviewAxis(0.96f, 685f), PreviewAxis(0.96f, 685f), PreviewAxis(0.95f, 685f), CoreR.string.preview_anim_1)
    } else {
        PreviewMotion(PreviewAxis(0.87f, 350f), PreviewAxis(0.87f, 320f), PreviewAxis(0.88f, 350f), PreviewAxis(0.90f, 365f), PreviewAxis(0.92f, 395f), CoreR.string.preview_anim_1)
    }
    2 -> if (opened) {
        PreviewMotion(PreviewAxis(1.00f, 540f), PreviewAxis(1.00f, 520f), PreviewAxis(1.00f, 580f), PreviewAxis(1.00f, 580f), PreviewAxis(1.00f, 600f), CoreR.string.preview_anim_2)
    } else {
        PreviewMotion(PreviewAxis(1.00f, 265f), PreviewAxis(1.00f, 240f), PreviewAxis(1.00f, 240f), PreviewAxis(1.00f, 255f), PreviewAxis(1.00f, 300f), CoreR.string.preview_anim_2)
    }
    3 -> if (opened) {
        PreviewMotion(PreviewAxis(0.96f, 460f), PreviewAxis(0.92f, 438f), PreviewAxis(0.98f, 460f), PreviewAxis(0.98f, 445f), PreviewAxis(0.96f, 438f), CoreR.string.preview_anim_3)
    } else {
        PreviewMotion(PreviewAxis(0.86f, 168f), PreviewAxis(0.80f, 148f), PreviewAxis(0.98f, 311f), PreviewAxis(0.95f, 323f), PreviewAxis(0.95f, 323f), CoreR.string.preview_anim_3)
    }
    else -> PreviewMotion(PreviewAxis(0.90f, 340f), PreviewAxis(0.90f, 340f), PreviewAxis(0.90f, 340f), PreviewAxis(0.90f, 340f), PreviewAxis(0.90f, 340f), CoreR.string.preview_anim_0)
}

/**
 * Multi-axis real-physics interactive preview for App Open/Close Animation Presets.
 * Mirrors the exact per-axis (X, Y, Width, Height, Radius) Open vs Close springs in LauncherAnimationPresetHook.
 */
@Composable
fun CouiAppAnimPresetPreview(
    preset: Int,
    antiThermal: Boolean,
) {
    var opened by remember { mutableStateOf(false) }
    val motion = previewMotionFor(preset, opened)
    val label = stringResource(motion.labelRes)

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
    val bgScale = 1f - (0.06f * progW.coerceIn(0f, 1.15f))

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
            // Mini wallpaper icons grid that scales smoothly behind opening app
            Row(
                modifier = Modifier
                    .scale(bgScale)
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(Color(0xFF38BDF8), Color(0xFF34D399), Color(0xFFFBBF24), Color(0xFFF472B6)).forEach { col ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(col.copy(alpha = 0.28f)),
                    )
                }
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
