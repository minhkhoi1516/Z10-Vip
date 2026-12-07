package com.z10cam.ui.miuix.pages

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
import androidx.compose.foundation.layout.PaddingValues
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
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val MX_GITHUB_REPO_URL = "https://github.com/minhkhoi1516/Z10-Vip"
private const val MX_GITHUB_ISSUE_URL = "https://github.com/minhkhoi1516/Z10-Vip/issues/new"

private data class MxPreviewAxis(val damping: Float, val stiffness: Float)
private data class MxPreviewMotion(
    val x: MxPreviewAxis,
    val y: MxPreviewAxis,
    val w: MxPreviewAxis,
    val h: MxPreviewAxis,
    val r: MxPreviewAxis,
    val labelRes: Int,
)

private fun mxPreviewMotionFor(preset: Int, opened: Boolean): MxPreviewMotion = when (preset) {
    1 -> if (opened) {
        MxPreviewMotion(MxPreviewAxis(0.88f, 620f), MxPreviewAxis(0.88f, 580f), MxPreviewAxis(0.96f, 685f), MxPreviewAxis(0.96f, 685f), MxPreviewAxis(0.95f, 685f), CoreR.string.preview_anim_1)
    } else {
        MxPreviewMotion(MxPreviewAxis(0.87f, 350f), MxPreviewAxis(0.87f, 320f), MxPreviewAxis(0.88f, 350f), MxPreviewAxis(0.90f, 365f), MxPreviewAxis(0.92f, 395f), CoreR.string.preview_anim_1)
    }
    2 -> if (opened) {
        MxPreviewMotion(MxPreviewAxis(1.00f, 540f), MxPreviewAxis(1.00f, 520f), MxPreviewAxis(1.00f, 580f), MxPreviewAxis(1.00f, 580f), MxPreviewAxis(1.00f, 600f), CoreR.string.preview_anim_2)
    } else {
        MxPreviewMotion(MxPreviewAxis(1.00f, 265f), MxPreviewAxis(1.00f, 240f), MxPreviewAxis(1.00f, 240f), MxPreviewAxis(1.00f, 255f), MxPreviewAxis(1.00f, 300f), CoreR.string.preview_anim_2)
    }
    3 -> if (opened) {
        MxPreviewMotion(MxPreviewAxis(0.96f, 460f), MxPreviewAxis(0.92f, 438f), MxPreviewAxis(0.98f, 460f), MxPreviewAxis(0.98f, 445f), MxPreviewAxis(0.96f, 438f), CoreR.string.preview_anim_3)
    } else {
        MxPreviewMotion(MxPreviewAxis(0.86f, 168f), MxPreviewAxis(0.80f, 148f), MxPreviewAxis(0.98f, 311f), MxPreviewAxis(0.95f, 323f), MxPreviewAxis(0.95f, 323f), CoreR.string.preview_anim_3)
    }
    else -> MxPreviewMotion(MxPreviewAxis(0.90f, 340f), MxPreviewAxis(0.90f, 340f), MxPreviewAxis(0.90f, 340f), MxPreviewAxis(0.90f, 340f), MxPreviewAxis(0.90f, 340f), CoreR.string.preview_anim_0)
}

@Composable
fun MiuixAppAnimPresetPreview(
    preset: Int,
    antiThermal: Boolean,
) {
    var opened by remember { mutableStateOf(false) }
    val motion = mxPreviewMotionFor(preset, opened)
    val label = stringResource(motion.labelRes)

    val progX by animateFloatAsState(
        targetValue = if (opened) 1f else 0f,
        animationSpec = spring(dampingRatio = motion.x.damping, stiffness = motion.x.stiffness),
        label = "mxAnimPreviewX",
    )
    val progY by animateFloatAsState(
        targetValue = if (opened) 1f else 0f,
        animationSpec = spring(dampingRatio = motion.y.damping, stiffness = motion.y.stiffness),
        label = "mxAnimPreviewY",
    )
    val progW by animateFloatAsState(
        targetValue = if (opened) 1f else 0f,
        animationSpec = spring(dampingRatio = motion.w.damping, stiffness = motion.w.stiffness),
        label = "mxAnimPreviewW",
    )
    val progH by animateFloatAsState(
        targetValue = if (opened) 1f else 0f,
        animationSpec = spring(dampingRatio = motion.h.damping, stiffness = motion.h.stiffness),
        label = "mxAnimPreviewH",
    )
    val cardRadius by animateDpAsState(
        targetValue = if (opened) 22.dp else 13.dp,
        animationSpec = spring(dampingRatio = motion.r.damping, stiffness = motion.r.stiffness),
        label = "mxAnimPreviewRad",
    )
    val bgScale = 1f - (0.06f * progW.coerceIn(0f, 1.15f))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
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
                color = MiuixTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(if (antiThermal) CoreR.string.preview_anim_thermal_badge else CoreR.string.preview_anim_tap_badge),
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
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

@Composable
fun MiuixIslandLyricsSpringPreview(
    liveLyrics: Boolean,
    springPreset: Int,
    hapticEnabled: Boolean,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var expanded by remember { mutableStateOf(false) }

    val (damping, stiffness) = when (springPreset) {
        1 -> 0.88f to 520f
        2 -> 0.96f to 260f
        3 -> 0.72f to 360f
        else -> 0.86f to 360f
    }
    val pillWidth by animateDpAsState(
        targetValue = when {
            expanded -> 290.dp
            liveLyrics -> 236.dp
            else -> 132.dp
        },
        animationSpec = spring(dampingRatio = damping, stiffness = stiffness),
        label = "mxIslandW",
    )
    val pillHeight by animateDpAsState(
        targetValue = if (expanded) 78.dp else 34.dp,
        animationSpec = spring(dampingRatio = damping, stiffness = stiffness),
        label = "mxIslandH",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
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
            color = MiuixTheme.colorScheme.onSurfaceSecondary,
        )
    }
}

@Composable
fun MiuixTelegramContactCard(username: String = "minhkhoi_1516") {
    val context = LocalContext.current
    var profile by remember(username) { mutableStateOf(TelegramProfileFetcher.peekCached(context, username)) }

    LaunchedEffect(username) {
        profile = TelegramProfileFetcher.loadOrSync(context, username)
    }

    SmallTitle(text = stringResource(CoreR.string.settings_contact_section))
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 10.dp)
            .clickable { TelegramProfileFetcher.openTelegramProfile(context, username) },
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(CoreR.string.settings_contact_tg_desc, profile.username),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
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

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp)
            .clickable { TelegramProfileFetcher.openUrl(context, MX_GITHUB_REPO_URL) },
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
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
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(CoreR.string.settings_contact_gh_desc),
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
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
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .clickable { TelegramProfileFetcher.openUrl(context, MX_GITHUB_REPO_URL) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(CoreR.string.settings_contact_gh_open),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFEF4444).copy(alpha = 0.13f))
                        .clickable { TelegramProfileFetcher.openUrl(context, MX_GITHUB_ISSUE_URL) }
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
