package com.z10cam.ui.coui.studio

import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint as NativePaint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.z10cam.core.R as CoreR
import com.z10cam.core.model.GameSidebarAppearanceConfig
import com.z10cam.core.model.GameSidebarMode
import com.z10cam.core.model.OriginSystemConfig
import com.z10cam.core.util.MediaBackdropStore
import com.z10cam.ui.coui.CouiPillChip
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ── Shared Perimeter-Locked SweepGradient Helper (matches AnimatedBorderOverlayView & IslandStyleHook.drawEdgeGlow) ──

private fun DrawScope.drawPerimeterSweepBorder(
    colors: IntArray,
    angleDeg: Float,
    strokePx: Float,
    cornerPx: Float,
    insetPx: Float = strokePx * 0.5f,
    alpha: Float = 0.95f,
) {
    val w = size.width
    val h = size.height
    if (w <= strokePx * 2f || h <= strokePx * 2f || alpha <= 0.01f) return
    val cx = w * 0.5f
    val cy = h * 0.5f
    val sweep = SweepGradient(cx, cy, colors, null)
    val matrix = Matrix().apply { setRotate(angleDeg, cx, cy) }
    sweep.setLocalMatrix(matrix)
    val rect = RectF(insetPx, insetPx, w - insetPx, h - insetPx)

    drawIntoCanvas { canvas ->
        val p = NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply {
            style = NativePaint.Style.STROKE
            strokeWidth = strokePx
            strokeCap = NativePaint.Cap.ROUND
            strokeJoin = NativePaint.Join.ROUND
            shader = sweep
            this.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        }
        canvas.nativeCanvas.drawRoundRect(rect, cornerPx, cornerPx, p)
    }
}

/**
 * Faithful iQOO GameCube Sidebar Preview (COUI):
 * 1:1 mirror of GameSidebarAppearanceGroup.kt:
 * - FrostedGlassDrawable (blur behind panel, linear gradientAngleDeg, Mesh radial blooms, 0.9dp subtle rim when borderStyle == 0)
 * - BackdropMediaView / CroppedBitmapDrawable (Image ColorMatrix + Blur + Dim, Video Blur + Dim + Mute toggle)
 * - AnimatedBorderOverlayView (exact 9-stop RGB palette, strokePx * 0.65f, solid/animated alpha)
 */
@Composable
fun CouiGameCubeSidebarPreview(
    appearance: GameSidebarAppearanceConfig,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showStock by remember { mutableStateOf(false) }
    var activeDockTab by remember { mutableIntStateOf(0) }
    var previewMuted by remember(appearance.videoMuted) { mutableStateOf(appearance.videoMuted) }
    var animSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(appearance.borderStyle, appearance.borderSpeed, showStock) {
        if (showStock || appearance.borderStyle <= 1) return@LaunchedEffect
        val startNs = System.nanoTime()
        while (true) {
            withFrameNanos { now ->
                animSec = ((now - startNs) / 1_000_000_000f) * appearance.borderSpeed.coerceIn(0.3f, 2.5f)
            }
        }
    }

    val dockBmp = rememberStudioFileBitmap(
        if (!showStock && appearance.mode == GameSidebarMode.MEDIA && !MediaBackdropStore.isVideoFileName(appearance.dockMediaFile)) {
            appearance.dockMediaFile
        } else "",
    )
    val panelBmp = rememberStudioFileBitmap(
        if (!showStock && appearance.mode == GameSidebarMode.MEDIA && !MediaBackdropStore.isVideoFileName(appearance.panelMediaFile)) {
            appearance.panelMediaFile
        } else "",
    )
    val panelVideoFile = remember(appearance.panelMediaFile, appearance.mode, showStock) {
        if (!showStock && appearance.mode == GameSidebarMode.MEDIA && MediaBackdropStore.isVideoFileName(appearance.panelMediaFile)) {
            MediaBackdropStore.resolveFile(context, appearance.panelMediaFile)
        } else null
    }
    val dockVideoFile = remember(appearance.dockMediaFile, appearance.mode, showStock) {
        if (!showStock && appearance.mode == GameSidebarMode.MEDIA && MediaBackdropStore.isVideoFileName(appearance.dockMediaFile)) {
            MediaBackdropStore.resolveFile(context, appearance.dockMediaFile)
        } else null
    }

    val lblMute = stringResource(CoreR.string.gc_preview_mute)
    val lblAudio = stringResource(CoreR.string.gc_preview_audio)
    val lblDockTool = stringResource(CoreR.string.gc_preview_dock_tool)
    val lblModeEco = stringResource(CoreR.string.gc_preview_mode_eco)
    val lblModeBal = stringResource(CoreR.string.gc_preview_mode_balanced)
    val lblRefresh = stringResource(CoreR.string.gc_preview_refresh)
    val lblQ1Engine = stringResource(CoreR.string.gc_preview_q1_engine)
    val lblSuperFps = stringResource(CoreR.string.gc_preview_super_fps)
    val lblSuperFpsSub = stringResource(CoreR.string.gc_preview_super_fps_sub)
    val lblVisualEnh = stringResource(CoreR.string.gc_preview_visual_enh)
    val lblVisualEnhSub = stringResource(CoreR.string.gc_preview_visual_enh_sub)
    val toolRow1 = listOf(
        stringResource(CoreR.string.gc_preview_tool_touch),
        stringResource(CoreR.string.gc_preview_tool_esports),
        stringResource(CoreR.string.gc_preview_tool_voice),
    )
    val toolRow2 = listOf(
        stringResource(CoreR.string.gc_preview_tool_gyro),
        stringResource(CoreR.string.gc_preview_tool_record),
        stringResource(CoreR.string.gc_preview_tool_dnd),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(CoreR.string.gc_sidebar_preview_title),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = COUITheme.colorScheme.labelPrimary,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (panelVideoFile != null || dockVideoFile != null) {
                    CouiPillChip(
                        label = if (previewMuted) lblMute else lblAudio,
                        selected = !previewMuted,
                        onClick = { previewMuted = !previewMuted },
                    )
                }
                CouiPillChip(
                    label = if (showStock) stringResource(CoreR.string.gc_sidebar_compare_stock)
                    else stringResource(CoreR.string.gc_sidebar_compare_vip),
                    selected = !showStock,
                    onClick = { showStock = !showStock },
                )
            }
        }

        // Landscape game viewport behind GameCube sidebar (visible through FrostedGlassDrawable!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(204.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF0A1020), Color(0xFF172542), Color(0xFF0E182B)),
                    ),
                ),
        ) {
            // Subtle stylized game-scene light elements behind the sidebar so glass blur & tint are clearly visible
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF38BDF8).copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(size.width * 0.24f, size.height * 0.28f),
                        radius = size.maxDimension * 0.42f,
                    ),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFF59E0B).copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.78f, size.height * 0.72f),
                        radius = size.maxDimension * 0.38f,
                    ),
                )
                // Clean perspective horizon lines
                for (i in 1..3) {
                    val y = size.height * (0.25f * i)
                    drawLine(
                        color = Color.White.copy(alpha = 0.06f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // LEFT VERTICAL PILL DOCK
                SidebarSurfacePreviewBox(
                    modifier = Modifier
                        .width(46.dp)
                        .fillMaxHeight(),
                    cornerDp = 22f,
                    appearance = appearance,
                    showStock = showStock,
                    imageBmp = dockBmp,
                    videoFile = dockVideoFile,
                    videoMuted = true,
                    animSec = animSec,
                    surfaceEnabled = (appearance.mode == GameSidebarMode.MEDIA && appearance.dockMediaFile.isNotBlank()) ||
                        (appearance.mode == GameSidebarMode.GLASS && appearance.glassOnDock),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        listOf(0 to "CPU", 1 to "Q1", 2 to lblDockTool).forEach { (idx, label) ->
                            val sel = activeDockTab == idx
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (sel) Color(0xFFF59E0B).copy(alpha = 0.28f)
                                        else Color.White.copy(alpha = 0.12f),
                                    )
                                    .border(
                                        width = if (sel) 1.2.dp else 0.dp,
                                        color = if (sel) Color(0xFFFBBF24) else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable { activeDockTab = idx },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 8.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (sel) Color(0xFFFDE68A) else Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E).copy(alpha = 0.82f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.size(11.dp)) {
                                drawCircle(Color.White, radius = size.minDimension * 0.26f, center = Offset(size.width * 0.36f, size.height * 0.45f))
                                drawCircle(Color.White.copy(alpha = 0.8f), radius = size.minDimension * 0.20f, center = Offset(size.width * 0.68f, size.height * 0.56f))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(16.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.4f)),
                        )
                    }
                }

                // RIGHT PANEL
                SidebarSurfacePreviewBox(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    cornerDp = 22f,
                    appearance = appearance,
                    showStock = showStock,
                    imageBmp = panelBmp,
                    videoFile = panelVideoFile,
                    videoMuted = previewMuted,
                    animSec = animSec,
                    surfaceEnabled = (appearance.mode == GameSidebarMode.MEDIA && appearance.panelMediaFile.isNotBlank()) ||
                        (appearance.mode == GameSidebarMode.GLASS && appearance.glassOnPanel),
                ) {
                    AnimatedContent(
                        targetState = activeDockTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "couiGcTabContent",
                    ) { tab ->
                        when (tab) {
                            // TAB 0: GameCube Performance Layout (clean schematic gauges without fabricated live sensor readings)
                            0 -> Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        GcMiniGaugeRing("CPU", 0.65f, Color(0xFF38BDF8))
                                        GcMiniGaugeRing("GPU", 0.50f, Color(0xFF818CF8))
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("144 Hz", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        Text("MONSTER+", fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFFBBF24))
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.Black.copy(alpha = 0.34f))
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    listOf(lblModeEco, lblModeBal, "MONSTER+").forEachIndexed { i, mode ->
                                        val isMonster = i == 2
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(
                                                    if (isMonster) Brush.horizontalGradient(listOf(Color(0xFFEA580C), Color(0xFFF59E0B)))
                                                    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)),
                                                )
                                                .padding(vertical = 5.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = mode,
                                                fontSize = 8.sp,
                                                fontWeight = if (isMonster) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isMonster) Color.White else Color.White.copy(alpha = 0.7f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.Black.copy(alpha = 0.30f))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = lblRefresh,
                                                fontSize = 8.sp,
                                                color = Color.White.copy(alpha = 0.75f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("144Hz", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(0.75f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.Black.copy(alpha = 0.30f))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.72f)
                                                .height(10.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color.White.copy(alpha = 0.42f)),
                                        )
                                    }
                                }
                            }

                            // TAB 1: Q1 Display Engine Cards
                            1 -> Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = lblQ1Engine,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFDE68A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                listOf(
                                    lblSuperFps to lblSuperFpsSub,
                                    lblVisualEnh to lblVisualEnhSub,
                                ).forEach { (title, sub) ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.Black.copy(alpha = 0.32f))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(title, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(sub, fontSize = 8.sp, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF4ADE80)),
                                        )
                                    }
                                }
                            }

                            // TAB 2: 3x2 Tools Grid
                            else -> Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(toolRow1, toolRow2).forEachIndexed { rIdx, items ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items.forEachIndexed { cIdx, label ->
                                            val activeTile = (rIdx == 0 && cIdx < 2)
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        if (activeTile) Color(0xFF38BDF8).copy(alpha = 0.28f)
                                                        else Color.Black.copy(alpha = 0.32f),
                                                    )
                                                    .padding(6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(
                                                            if (activeTile) Color(0xFF38BDF8).copy(alpha = 0.45f)
                                                            else Color.White.copy(alpha = 0.16f),
                                                        ),
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = label,
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color.White,
                                                    maxLines = 1,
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
            }
        }
    }
}

@Composable
private fun GcMiniGaugeRing(
    label: String,
    progress: Float,
    ringColor: Color,
) {
    Box(
        modifier = Modifier.size(50.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sw = 3.2.dp.toPx()
            drawArc(
                color = Color.White.copy(alpha = 0.16f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
            drawArc(
                color = ringColor,
                startAngle = 135f,
                sweepAngle = 270f * progress,
                useCenter = false,
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
        }
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

@Composable
private fun SidebarSurfacePreviewBox(
    modifier: Modifier,
    cornerDp: Float,
    appearance: GameSidebarAppearanceConfig,
    showStock: Boolean,
    imageBmp: androidx.compose.ui.graphics.ImageBitmap?,
    videoFile: java.io.File?,
    videoMuted: Boolean,
    animSec: Float,
    surfaceEnabled: Boolean,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(cornerDp.dp)
    val isGlassActive = !showStock && surfaceEnabled && appearance.mode == GameSidebarMode.GLASS
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (isGlassActive) Color.Transparent else Color(0xFF1A1D24)),
    ) {
        if (!showStock && surfaceEnabled) {
            when (appearance.mode) {
                GameSidebarMode.MEDIA -> {
                    val filter = remember(appearance.mediaBrightness, appearance.mediaContrast, appearance.mediaSaturation) {
                        ColorFilter.colorMatrix(
                            buildStudioColorMatrix(
                                appearance.mediaBrightness / 100f,
                                appearance.mediaContrast / 100f,
                                appearance.mediaSaturation / 100f,
                            ),
                        )
                    }
                    val blurMod = if (appearance.mediaBlurRadius > 1) Modifier.blur((appearance.mediaBlurRadius * 0.35f).dp) else Modifier
                    if (videoFile != null) {
                        StudioLoopingVideoSurface(
                            videoFile = videoFile,
                            muted = videoMuted,
                            fillCrop = true,
                            speed = 1f,
                            modifier = Modifier.fillMaxSize().then(blurMod),
                        )
                    } else if (imageBmp != null) {
                        Image(
                            bitmap = imageBmp,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            colorFilter = filter,
                            modifier = Modifier.fillMaxSize().then(blurMod),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = (appearance.mediaDimAlpha.coerceIn(0, 80) / 100f))),
                    )
                }

                GameSidebarMode.GLASS -> {
                    // Simulate FrostedGlassDrawable backdrop blur strictly matching glassBlurRadius (0..120)
                    val blurDp = (appearance.glassBlurRadius.coerceIn(0, 120) * 0.14f).dp
                    if (appearance.glassBlurRadius > 0) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (blurDp > 0.5.dp) Modifier.blur(blurDp) else Modifier),
                        ) {
                            drawRect(Color(0xFF131D34).copy(alpha = 0.55f))
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Color(0xFF38BDF8).copy(alpha = 0.35f), Color.Transparent),
                                    center = Offset(size.width * 0.25f, size.height * 0.25f),
                                    radius = size.maxDimension * 0.65f,
                                ),
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Color(0xFFF59E0B).copy(alpha = 0.24f), Color.Transparent),
                                    center = Offset(size.width * 0.78f, size.height * 0.75f),
                                    radius = size.maxDimension * 0.6f,
                                ),
                            )
                        }
                    }

                    // Exact FrostedGlassDrawable.rebuildGradientShadersIfNeeded (gradientAngleDeg + Mesh radial blooms)
                    val alpha = (appearance.glassTintAlpha.coerceIn(10, 85) / 100f)
                    val cStart = Color(appearance.glassColorStartArgb.toInt()).copy(alpha = alpha)
                    val cEnd = Color(appearance.glassColorEndArgb.toInt()).copy(alpha = alpha)
                    val angleRad = Math.toRadians(appearance.gradientAngleDeg.toDouble())
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        when (appearance.glassFillMode) {
                            1, 2 -> {
                                val dx = (cos(angleRad) * size.width * 0.5).toFloat()
                                val dy = (sin(angleRad) * size.height * 0.5).toFloat()
                                val cx = size.width * 0.5f
                                val cy = size.height * 0.5f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(cStart, cEnd),
                                        start = Offset(cx - dx, cy - dy),
                                        end = Offset(cx + dx, cy + dy),
                                    ),
                                )
                                if (appearance.glassFillMode == 2) {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            listOf(cEnd.copy(alpha = alpha * 0.72f), Color.Transparent),
                                            center = Offset(size.width * 0.18f, size.height * 0.22f),
                                            radius = max(size.width, size.height) * 0.72f,
                                        ),
                                    )
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            listOf(cStart.copy(alpha = alpha * 0.65f), Color.Transparent),
                                            center = Offset(size.width * 0.85f, size.height * 0.78f),
                                            radius = max(size.width, size.height) * 0.78f,
                                        ),
                                    )
                                }
                            }
                            else -> drawRect(cStart)
                        }
                        // Exact subtle 0.9dp glass rim when borderStyle == 0 (FrostedGlassDrawable L1611)
                        if (appearance.borderStyle == 0) {
                            val rimStroke = 0.9.dp.toPx()
                            val cornerPx = min(cornerDp.dp.toPx(), min(size.width, size.height) * 0.5f)
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.18f),
                                topLeft = Offset(rimStroke * 0.5f, rimStroke * 0.5f),
                                size = Size(size.width - rimStroke, size.height - rimStroke),
                                cornerRadius = CornerRadius(cornerPx, cornerPx),
                                style = Stroke(width = rimStroke),
                            )
                        }
                    }
                }

                GameSidebarMode.DEFAULT -> Unit
            }
        }

        content()

        // Exact AnimatedBorderOverlayView (GameSidebarAppearanceGroup.kt L929-985)
        if (!showStock && surfaceEnabled && appearance.borderStyle > 0) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = (appearance.borderWidthPx.coerceIn(2, 12) * 0.65f).dp.toPx()
                val cornerPx = min(cornerDp.dp.toPx(), min(size.width, size.height) * 0.5f)
                if (appearance.borderStyle == 1) {
                    val c = Color(appearance.borderSolidColorArgb.toInt())
                    drawRoundRect(
                        color = c,
                        topLeft = Offset(stroke * 0.5f, stroke * 0.5f),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = stroke),
                        alpha = 230f / 255f,
                    )
                } else {
                    val colors = when (appearance.borderStyle) {
                        2 -> intArrayOf(
                            0xFFFF3B30.toInt(), 0xFFFF9500.toInt(), 0xFFFFCC00.toInt(),
                            0xFF34C759.toInt(), 0xFF00C7BE.toInt(), 0xFF007AFF.toInt(),
                            0xFFAF52DE.toInt(), 0xFFFF2D55.toInt(), 0xFFFF3B30.toInt(),
                        )
                        3 -> intArrayOf(
                            0xFF00F5FF.toInt(), 0xFF3B82F6.toInt(), 0xFFA855F7.toInt(),
                            0xFFFF2E93.toInt(), 0xFF00F5FF.toInt(),
                        )
                        4 -> intArrayOf(
                            0xFFFF9EBB.toInt(), 0xFFFFE4EC.toInt(), 0xFFFF6B9D.toInt(),
                            0xFFC084FC.toInt(), 0xFFFF9EBB.toInt(),
                        )
                        else -> intArrayOf(
                            0xFFFFD700.toInt(), 0xFFFFF4C2.toInt(), 0xFFD97706.toInt(),
                            0xFFFFB703.toInt(), 0xFFFFD700.toInt(),
                        )
                    }
                    val deg = (animSec * 90f) % 360f
                    val alphaMod = if (appearance.borderStyle == 5) {
                        (170f + 75f * sin(animSec * 2.4f)).coerceIn(110f, 255f) / 255f
                    } else {
                        235f / 255f
                    }
                    drawPerimeterSweepBorder(
                        colors = colors,
                        angleDeg = deg,
                        strokePx = stroke,
                        cornerPx = cornerPx,
                        alpha = alphaMod,
                    )
                }
            }
        }
    }
}

// ── Exact IslandStyleHook ARGB palettes (IslandStyleHook.java L45-48, L996, L1008) ──

private val ISLAND_RAINBOW_COLORS = intArrayOf(-58854, -30720, -256, -16711834, -16718337, -14059009, -5635841, -58854)
private val ISLAND_NEON_COLORS = intArrayOf(-16715521, -65409, -9436929, -16715521)
private val ISLAND_COMET_COLORS = intArrayOf(0x00FFFFFF, 0x00FFFFFF, 570484223, -2013207041, -1, -2013207041, 0x00FFFFFF)
private val ISLAND_AURORA_COLORS = intArrayOf(-10496, -16718218, -14816842, -21760, -10496)
private val ISLAND_MUSIC_COMET_COLORS = intArrayOf(0x0000E5FF, 0x0000E5FF, 0x2200E5FF, 0x8800E5FF.toInt(), -1, 0x8800E5FF.toInt(), 0x0000E5FF)
private val ISLAND_DUAL_COLORS = intArrayOf(0, 570484223, -1442781697, -1, -2013207041, 0, 0, 587137151, -1426128769, -1, -1996554113, 0)
private val ISLAND_CRYSTAL_COLORS = intArrayOf(-1, -8333057, -1408772, -11904, -5767189, -1)

private fun scaleArgbAlpha(argb: Int, scale: Float): Color {
    val a = (AndroidColor.alpha(argb) * scale).roundToInt().coerceIn(0, 255)
    return Color((a shl 24) or (argb and 0x00FFFFFF))
}

/**
 * Faithful OriginOS Origin Island Preview (COUI):
 * 1:1 mirror of IslandStyleHook.java:
 * - islandRingStyle (0..4), islandRingThickness (0..2), islandDownloadPercentOutside ONLY style the circular
 *   CircleProgressBar on the right side of the compact pill (NEVER a fake second outer border!)
 * - islandEdgeGlowStyle (0..8) + islandEdgeGlowWidth (0..2) draws a single crisp SweepGradient perimeter stroke
 *   scaled by islandSpotGlowAlpha (exact IslandStyleHook.drawEdgeGlow)
 * - islandSpotGlowStyle (0..13) matches drawIslandSpotGlow & drawAdvancedIslandVisuals
 * - islandExpandedWallpaperFile draws directly at islandExpandedBgAlpha over #07090D with zero fake dark scrim
 */
@Composable
fun CouiOriginIslandPreview(
    cfg: OriginSystemConfig,
    modifier: Modifier = Modifier,
) {
    var showStock by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(cfg.islandExpandedWallpaperFile.isNotBlank()) }
    var flipCount by remember { mutableIntStateOf(0) }
    var elapsedMs by remember { mutableFloatStateOf(0f) }

    val nowTimeText = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }

    LaunchedEffect(cfg.islandExpandedWallpaperFile) {
        if (cfg.islandExpandedWallpaperFile.isNotBlank()) {
            expanded = true
        }
    }

    val flipAngle by animateFloatAsState(
        targetValue = flipCount * 360f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "couiIslandFlip",
    )
    val pillH by animateDpAsState(targetValue = if (expanded) 144.dp else 36.dp, label = "couiPillH")
    val expandedBgBmp = rememberStudioFileBitmap(if (!showStock) cfg.islandExpandedWallpaperFile else "")

    LaunchedEffect(showStock) {
        if (showStock) return@LaunchedEffect
        val startNs = System.nanoTime()
        while (true) {
            withFrameNanos { now ->
                elapsedMs = (now - startNs) / 1_000_000f
            }
        }
    }

    val showDownloadRingMode = cfg.islandDownloadProgress || cfg.islandRingStyle > 0 || cfg.islandDownloadPercentOutside

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(CoreR.string.ori_preview_island_title),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = COUITheme.colorScheme.labelPrimary,
                )
                Text(
                    text = stringResource(CoreR.string.ori_preview_tap_hint),
                    fontSize = 11.sp,
                    color = COUITheme.colorScheme.labelSecondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CouiPillChip(
                    label = if (expanded) stringResource(CoreR.string.ori_preview_collapse)
                    else stringResource(CoreR.string.ori_preview_expand),
                    selected = expanded,
                    onClick = { expanded = !expanded },
                )
                CouiPillChip(
                    label = if (showStock) stringResource(CoreR.string.ori_preview_stock)
                    else stringResource(CoreR.string.ori_preview_vip),
                    selected = !showStock,
                    onClick = { showStock = !showStock },
                )
            }
        }

        val stageHeight by animateDpAsState(targetValue = if (expanded) 202.dp else 92.dp, label = "couiIslandStageH")
        val glassSkin = if (!showStock && cfg.masterEnabled) cfg.islandCapsuleSkin else 0
        val glassAlpha = (cfg.islandGlassAlpha.coerceIn(20, 95) / 100f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(stageHeight)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0C1220), Color(0xFF1A263D), Color(0xFF101827)),
                    ),
                ),
        ) {
            // Subtle wallpaper light accents behind the capsule so Liquid Glass translucency shines through
            if (glassSkin > 0) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFE2EEFF).copy(alpha = if (cfg.islandGlassBlurEnabled) 0.42f else 0.30f), Color.Transparent),
                            center = Offset(size.width * 0.72f, size.height * 0.42f),
                            radius = size.maxDimension * 0.34f,
                        ),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFF38BDF8).copy(alpha = 0.28f), Color.Transparent),
                            center = Offset(size.width * 0.28f, size.height * 0.52f),
                            radius = size.maxDimension * 0.30f,
                        ),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = nowTimeText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.85f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("5G", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.82f))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    ) {
                        Text("86", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            val capsuleModifier = if (expanded) {
                Modifier
                    .fillMaxWidth()
                    .padding(top = 26.dp)
                    .height(pillH)
                    .align(Alignment.TopCenter)
            } else {
                Modifier
                    .width(if (showDownloadRingMode && cfg.islandDownloadPercentOutside && !showStock) 236.dp else 214.dp)
                    .padding(top = 18.dp)
                    .height(pillH)
                    .align(Alignment.TopCenter)
            }
            val capsuleShape = RoundedCornerShape(if (expanded) 26.dp else 18.dp)
            val spotAlphaScale = (cfg.islandSpotGlowAlpha.coerceIn(10, 100) / 100f)

            Box(
                modifier = capsuleModifier,
                contentAlignment = Alignment.Center,
            ) {
                val capsuleBgBrush = when (glassSkin) {
                    1 -> Brush.linearGradient(
                        listOf(
                            Color(0xFF363C4A).copy(alpha = (glassAlpha * 0.78f).coerceIn(0.20f, 0.86f)),
                            Color(0xFF161A22).copy(alpha = (glassAlpha * 0.86f).coerceIn(0.24f, 0.90f)),
                            Color(0xFF525A6C).copy(alpha = (glassAlpha * 0.70f).coerceIn(0.18f, 0.80f)),
                        ),
                    )
                    2 -> Brush.linearGradient(
                        listOf(
                            Color(0xFFDCE8F8).copy(alpha = (glassAlpha * 0.62f).coerceIn(0.18f, 0.74f)),
                            Color(0xFF2E3644).copy(alpha = (glassAlpha * 0.58f).coerceIn(0.16f, 0.70f)),
                            Color(0xFFC4D4EC).copy(alpha = (glassAlpha * 0.66f).coerceIn(0.20f, 0.76f)),
                        ),
                    )
                    3 -> Brush.linearGradient(
                        listOf(
                            Color(0xFF3B6699).copy(alpha = (glassAlpha * 0.78f).coerceIn(0.20f, 0.86f)),
                            Color(0xFF1A2840).copy(alpha = (glassAlpha * 0.86f).coerceIn(0.24f, 0.90f)),
                            Color(0xFF4C7BB2).copy(alpha = (glassAlpha * 0.74f).coerceIn(0.18f, 0.82f)),
                        ),
                    )
                    else -> Brush.linearGradient(listOf(Color(0xFF07090D), Color(0xFF07090D)))
                }
                val glassBorderBrush = when (glassSkin) {
                    2 -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.86f), Color(0xFFD2E2FA).copy(alpha = 0.34f), Color(0xFFF0F8FF).copy(alpha = 0.70f)))
                    3 -> Brush.verticalGradient(listOf(Color(0xFFD9EEFF).copy(alpha = 0.76f), Color(0xFF38BDF8).copy(alpha = 0.32f), Color(0xFFC4E4FF).copy(alpha = 0.58f)))
                    else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.72f), Color(0xFFB9C8E0).copy(alpha = 0.25f), Color(0xFFE8F0FF).copy(alpha = 0.56f)))
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(capsuleShape)
                        .background(capsuleBgBrush)
                        .then(
                            if (glassSkin > 0) Modifier.border(1.1.dp, glassBorderBrush, capsuleShape) else Modifier,
                        )
                        .clickable { expanded = !expanded },
                ) {
                    if (glassSkin > 0) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = if (glassSkin == 2) 0.34f else 0.24f), Color.Transparent),
                                    startY = 0f,
                                    endY = size.height * 0.45f,
                                ),
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Color.White.copy(alpha = if (glassSkin == 2) 0.26f else 0.20f), Color.Transparent),
                                    center = Offset(size.width - size.height * 0.25f, size.height * 0.5f),
                                    radius = size.height * 0.95f,
                                ),
                            )
                        }
                    }
                    // 1. Expanded Wallpaper (exact IslandStyleHook.drawExpandedIslandBackground — no fake black scrim)
                    if (expanded && !showStock && expandedBgBmp != null) {
                        val imgAlpha = (cfg.islandExpandedBgAlpha.coerceIn(15, 100) / 100f)
                        Image(
                            bitmap = expandedBgBmp,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alpha = imgAlpha,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // 2. Spot Glow & Advanced Visuals (Styles 1..13, clipped inside capsule)
                    val showSpot = !showStock && cfg.masterEnabled && cfg.islandSpotGlowStyle > 0 &&
                        (!expanded || cfg.islandSpotGlowExpanded)
                    if (showSpot) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawIslandSpotAndAdvanced(
                                style = cfg.islandSpotGlowStyle,
                                sizeMode = cfg.islandSpotGlowSize,
                                speedMode = cfg.islandSpotGlowSpeed,
                                alphaScale = spotAlphaScale,
                                elapsedMs = elapsedMs,
                            )
                        }
                    }

                    // 3. Capsule Content
                    if (!expanded) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Image(
                                painter = painterResource(CoreR.drawable.icon_preview_arya),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        rotationY = if (cfg.islandMusicCoverFlip3d && !showStock) flipAngle else 0f
                                        cameraDistance = 14f * density
                                    }
                                    .clip(CircleShape)
                                    .clickable { if (cfg.islandMusicCoverFlip3d && !showStock) flipCount++ },
                            )
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF141821))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), CircleShape),
                            )

                            if (showDownloadRingMode) {
                                // Exact CircleProgressBar hook (IslandStyleHook.java L257-405):
                                // ring style + ring thickness + optional outside "68%" to the LEFT of the circle
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    val percentOutside = !showStock && cfg.masterEnabled && cfg.islandDownloadPercentOutside
                                    if (percentOutside) {
                                        Text(
                                            text = "68%",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                        )
                                    }
                                    Canvas(modifier = Modifier.size(22.dp)) {
                                        drawIslandDownloadRing(
                                            style = if (!showStock && cfg.masterEnabled) cfg.islandRingStyle else 0,
                                            thickness = if (!showStock && cfg.masterEnabled) cfg.islandRingThickness else 0,
                                            percentInside = !percentOutside,
                                            elapsedMs = elapsedMs,
                                        )
                                    }
                                }
                            } else {
                                // Compact 4-bar music wave
                                Canvas(modifier = Modifier.size(20.dp)) {
                                    val t = elapsedMs * 0.0065f
                                    for (i in 0 until 4) {
                                        val hBar = size.height * (0.24f + 0.52f * ((sin(t + i * 1.15f) + 1f) * 0.5f))
                                        val x = size.width * (0.24f + i * 0.17f)
                                        drawLine(
                                            color = if (showStock) Color.White.copy(alpha = 0.7f) else Color(0xFF38BDF8),
                                            start = Offset(x, (size.height - hBar) * 0.5f),
                                            end = Offset(x, (size.height + hBar) * 0.5f),
                                            strokeWidth = 1.8.dp.toPx(),
                                            cap = StrokeCap.Round,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Image(
                                    painter = painterResource(CoreR.drawable.icon_preview_arya),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .graphicsLayer {
                                            rotationY = if (cfg.islandMusicCoverFlip3d && !showStock) flipAngle else 0f
                                            cameraDistance = 14f * density
                                        }
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { if (cfg.islandMusicCoverFlip3d && !showStock) flipCount++ },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Sparkle",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "RADWIMPS",
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.72f),
                                        maxLines = 1,
                                    )
                                }
                                Canvas(modifier = Modifier.size(20.dp)) {
                                    val t = elapsedMs * 0.006f
                                    for (i in 0 until 4) {
                                        val bh = size.height * (0.25f + 0.55f * ((sin(t + i * 1.2f) + 1f) * 0.5f))
                                        val x = size.width * (0.2f + i * 0.2f)
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.85f),
                                            start = Offset(x, (size.height - bh) * 0.5f),
                                            end = Offset(x, (size.height + bh) * 0.5f),
                                            strokeWidth = 2.dp.toPx(),
                                            cap = StrokeCap.Round,
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("1:42", fontSize = 9.sp, color = Color.White.copy(alpha = 0.65f))
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.22f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.46f)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(Color.White),
                                    )
                                }
                                Text("4:18", fontSize = 9.sp, color = Color.White.copy(alpha = 0.65f))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MediaGlyphButton(kind = 0)
                                MediaGlyphButton(kind = 1, primary = true)
                                MediaGlyphButton(kind = 2)
                            }
                        }
                    }

                    // 4. Exact IslandStyleHook.drawEdgeGlow (single crisp perimeter stroke, scaled by islandSpotGlowAlpha)
                    val showEdge = !showStock && cfg.masterEnabled && cfg.islandEdgeGlowStyle > 0 &&
                        (!expanded || cfg.islandEdgeGlowExpanded)
                    if (showEdge) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cornerPx = if (expanded) 26.dp.toPx() else size.height * 0.5f
                            val edgeStroke = when (cfg.islandEdgeGlowWidth) {
                                1 -> 1.5.dp.toPx()
                                2 -> 3.3.dp.toPx()
                                else -> 2.3.dp.toPx()
                            }
                            if (cfg.islandEdgeGlowStyle == 4) {
                                val phase = ((sin(elapsedMs / 200f) + 1f) * 0.5f)
                                val pulseAlpha = ((110f + 145f * phase) / 255f) * spotAlphaScale
                                drawRoundRect(
                                    color = Color(-16718337),
                                    topLeft = Offset(edgeStroke * 0.5f, edgeStroke * 0.5f),
                                    size = Size(size.width - edgeStroke, size.height - edgeStroke),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                                    style = Stroke(width = edgeStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                    alpha = pulseAlpha.coerceIn(0f, 1f),
                                )
                            } else {
                                val (palette, divisor) = when (cfg.islandEdgeGlowStyle) {
                                    1 -> ISLAND_RAINBOW_COLORS to 7.0f
                                    2 -> ISLAND_COMET_COLORS to 4.5f
                                    3 -> ISLAND_NEON_COLORS to 9.0f
                                    5 -> ISLAND_AURORA_COLORS to 11.0f
                                    6 -> ISLAND_MUSIC_COMET_COLORS to 4.5f
                                    7 -> ISLAND_DUAL_COLORS to 4.0f
                                    else -> ISLAND_CRYSTAL_COLORS to 8.0f
                                }
                                drawPerimeterSweepBorder(
                                    colors = palette,
                                    angleDeg = (elapsedMs / divisor) % 360f,
                                    strokePx = edgeStroke,
                                    cornerPx = cornerPx,
                                    alpha = spotAlphaScale,
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

/** Exact replica of IslandStyleHook.hookProgressBarClass (CircleProgressBar onDraw) */
private fun DrawScope.drawIslandDownloadRing(
    style: Int,
    thickness: Int,
    percentInside: Boolean,
    elapsedMs: Float,
) {
    val strokePx = when (thickness) {
        1 -> 1.4.dp.toPx()
        2 -> 3.0.dp.toPx()
        else -> 2.1.dp.toPx()
    }
    val inset = strokePx * 0.5f + 0.5f
    val rect = RectF(inset, inset, size.width - inset, size.height - inset)
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val sweepDeg = 245f // 68%

    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        // Background track
        val bgPaint = NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply {
            this.style = NativePaint.Style.STROKE
            strokeWidth = (strokePx - 0.4f).coerceAtLeast(1f)
            color = 0x44FFFFFF
        }
        nc.drawArc(rect, 0f, 360f, false, bgPaint)

        // Progress arc matching IslandStyleHook switch(style)
        val progPaint = NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply {
            this.style = NativePaint.Style.STROKE
            strokeWidth = strokePx
            strokeCap = NativePaint.Cap.ROUND
            color = 0xFF00B8FF.toInt()
            alpha = 255
        }
        when (style) {
            1 -> {
                val sg = SweepGradient(cx, cy, ISLAND_RAINBOW_COLORS, null)
                val m = Matrix().apply { postRotate((elapsedMs / 6.0f) % 360f, cx, cy) }
                sg.setLocalMatrix(m)
                progPaint.shader = sg
            }
            3 -> {
                val sg = SweepGradient(cx, cy, ISLAND_NEON_COLORS, null)
                val m = Matrix().apply { postRotate((elapsedMs / 8.0f) % 360f, cx, cy) }
                sg.setLocalMatrix(m)
                progPaint.shader = sg
            }
            4 -> {
                val phase = ((sin(elapsedMs / 220f) + 1f) * 0.5f)
                progPaint.alpha = (140f + 115f * phase).roundToInt().coerceIn(0, 255)
            }
        }
        nc.drawArc(rect, -90f, sweepDeg, false, progPaint)

        // Style 2: white orbiting comet arc at 1.25f * strokeW every 1300ms (IslandStyleHook L390-398)
        if (style == 2) {
            val cometAngle = ((elapsedMs % 1300f) / 1300f) * 360f - 90f
            val cometPaint = NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply {
                this.style = NativePaint.Style.STROKE
                strokeCap = NativePaint.Cap.ROUND
                color = -1
                strokeWidth = strokePx * 1.25f
            }
            nc.drawArc(rect, cometAngle, 40f, false, cometPaint)
        }

        // Inside percentage when islandDownloadPercentOutside == false
        if (percentInside) {
            val tp = NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply {
                color = -1
                textSize = size.minDimension * 0.34f
                textAlign = NativePaint.Align.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            }
            val fm = tp.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) * 0.5f
            nc.drawText("68", cx, baseline, tp)
        }
    }
}

/** Exact replica of IslandStyleHook.drawIslandSpotGlow & drawAdvancedIslandVisuals (styles 1..13) */
private fun DrawScope.drawIslandSpotAndAdvanced(
    style: Int,
    sizeMode: Int,
    speedMode: Int,
    alphaScale: Float,
    elapsedMs: Float,
) {
    val w = size.width
    val h = size.height
    if (w <= 2f || h <= 2f || alphaScale <= 0.01f) return

    if (style in 1..6) {
        val speedMul = when (speedMode) {
            1 -> 2.8f
            2 -> 4.2f
            else -> 1.0f
        }
        val baseRadius = when (sizeMode) {
            1 -> max(1.35f * h, min(w * 0.42f, 220f))
            2 -> max(1.80f * h, min(w * 0.55f, 300f))
            else -> max(0.95f * h, min(w * 0.32f, 150f))
        }
        val t = elapsedMs * speedMul
        val t1 = t / 1100f
        val t2 = t / 720f
        val x1 = (sin(t1) * 0.16f + 0.22f + cos(t2) * 0.08f) * w
        val y1 = (sin(t2) * 0.30f + 0.50f) * h
        val r1 = (sin(t / 600f) * 0.18f + 0.92f) * baseRadius

        val t4 = t / 1250f
        val t5 = t / 840f
        val x2 = w - ((cos(t4) * 0.15f + 0.20f - sin(t5) * 0.07f) * w)
        val y2 = (cos(t5) * 0.30f + 0.50f) * h
        val r2 = baseRadius * 0.88f * (cos(t / 700f) * 0.20f + 0.90f)

        val x3 = w * 0.5f + 0.10f * w * sin(t / 950f)
        val y3 = h * 0.5f
        val r3 = baseRadius * 0.75f

        val stops: List<Triple<Offset, Float, Pair<Color, Color>>> = when (style) {
            1 -> listOf(
                Triple(Offset(x1, y1), r1, scaleArgbAlpha(-587143562, alphaScale) to scaleArgbAlpha(1426112421, alphaScale)),
                Triple(Offset(x2, y2), r2, scaleArgbAlpha(-576061185, alphaScale) to scaleArgbAlpha(1434209791, alphaScale)),
                Triple(Offset(x3, y3), r3, scaleArgbAlpha(-587143681, alphaScale) to scaleArgbAlpha(1140909686, alphaScale)),
            )
            2 -> listOf(
                Triple(Offset(x1, y1), r1, scaleArgbAlpha(-570462141, alphaScale) to scaleArgbAlpha(1442810469, alphaScale)),
                Triple(Offset(x2, y2), r2, scaleArgbAlpha(-570474367, alphaScale) to scaleArgbAlpha(1442090929, alphaScale)),
                Triple(Offset(x3, y3), r3, scaleArgbAlpha(-570436273, alphaScale) to scaleArgbAlpha(1157597797, alphaScale)),
            )
            3 -> listOf(
                Triple(Offset(x1, y1), r1, scaleArgbAlpha(-587143681, alphaScale) to scaleArgbAlpha(1426108671, alphaScale)),
                Triple(Offset(x2, y2), r2, scaleArgbAlpha(-581734914, alphaScale) to scaleArgbAlpha(1430084350, alphaScale)),
                Triple(Offset(x3, y3), r3, scaleArgbAlpha(-579056129, alphaScale) to scaleArgbAlpha(1140909567, alphaScale)),
            )
            4 -> listOf(
                Triple(Offset(x1, y1), r1, scaleArgbAlpha(-572464928, alphaScale) to scaleArgbAlpha(1435542702, alphaScale)),
                Triple(Offset(x2, y2), r2, scaleArgbAlpha(-573455127, alphaScale) to scaleArgbAlpha(1437834715, alphaScale)),
                Triple(Offset(x3, y3), r3, scaleArgbAlpha(-571083275, alphaScale) to scaleArgbAlpha(1152433861, alphaScale)),
            )
            5 -> {
                val cA = Color(0xFF38BDF8)
                val cB = Color(0xFF818CF8)
                val cC = Color(0xFFF472B6)
                listOf(
                    Triple(Offset(x1, y1), r1, cA.copy(alpha = (221f / 255f) * alphaScale) to cA.copy(alpha = (85f / 255f) * alphaScale)),
                    Triple(Offset(x2, y2), r2, cB.copy(alpha = (208f / 255f) * alphaScale) to cB.copy(alpha = (80f / 255f) * alphaScale)),
                    Triple(Offset(x3, y3), r3, cC.copy(alpha = (200f / 255f) * alphaScale) to cC.copy(alpha = (64f / 255f) * alphaScale)),
                )
            }
            else -> {
                val hA = (elapsedMs / 28f) % 360f
                val cA = Color.hsv(hA, 0.85f, 1f)
                val cB = Color.hsv((hA + 75f) % 360f, 0.85f, 1f)
                val cC = Color.hsv((hA + 150f) % 360f, 0.85f, 1f)
                listOf(
                    Triple(Offset(x1, y1), r1, cA.copy(alpha = (216f / 255f) * alphaScale) to cA.copy(alpha = (85f / 255f) * alphaScale)),
                    Triple(Offset(x2, y2), r2, cB.copy(alpha = (208f / 255f) * alphaScale) to cB.copy(alpha = (80f / 255f) * alphaScale)),
                    Triple(Offset(x3, y3), r3, cC.copy(alpha = (200f / 255f) * alphaScale) to cC.copy(alpha = (64f / 255f) * alphaScale)),
                )
            }
        }
        stops.forEach { (pos, rad, pair) ->
            val r = rad.coerceAtLeast(8f)
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to pair.first,
                    0.55f to pair.second,
                    1.0f to Color.Transparent,
                    center = pos,
                    radius = r,
                ),
                radius = r,
                center = pos,
            )
        }
        return
    }

    val speedMul = when (speedMode) {
        1 -> 2.2f
        2 -> 3.6f
        else -> 1.0f
    }
    val animSec = (elapsedMs * speedMul) / 1000f

    when (style) {
        7, 8 -> {
            // Exact IslandStyleHook L1275-1347: primary wave fill + bright crest stroke + secondary wave
            val colTop = if (style == 8) Color(0xFF00E5FF).copy(alpha = (221f / 255f) * alphaScale) else scaleArgbAlpha(-587143681, alphaScale)
            val colMid = if (style == 8) Color(0xFF00E5FF).copy(alpha = (102f / 255f) * alphaScale) else scaleArgbAlpha(2004635135, alphaScale)
            val crestColor = if (style == 8) Color.White.copy(alpha = 0.90f * alphaScale) else scaleArgbAlpha(-293545729, alphaScale * 0.95f)
            val secColor = if (style == 8) scaleArgbAlpha(1442840575, alphaScale * 0.60f) else scaleArgbAlpha(1727987839, alphaScale * 0.65f)

            val fillPct = when (sizeMode) {
                1 -> 0.65f
                2 -> 0.85f
                else -> 0.50f
            }
            val baseY = h * (1f - fillPct)
            val amp1 = 0.18f * h
            val amp2 = amp1 * 0.65f
            val tWave1 = (elapsedMs * speedMul) / 600f
            val tWave2 = (elapsedMs * speedMul) / 450f

            val steps = 28
            val dx = w / steps
            val wave1 = Path().apply { moveTo(0f, h + 4f) }
            val crest = Path()
            for (i in 0..steps) {
                val curX = i * dx
                val nx = i / steps.toFloat()
                val curY = baseY + sin(6.28f * nx * 1.5f + tWave1) * amp1 + cos(6.28f * nx * 2.8f - tWave2) * amp1 * 0.35f
                wave1.lineTo(curX, curY)
                if (i == 0) crest.moveTo(curX, curY) else crest.lineTo(curX, curY)
            }
            wave1.lineTo(w, h + 4f)
            wave1.close()
            drawPath(
                path = wave1,
                brush = Brush.verticalGradient(
                    0.0f to colTop,
                    0.55f to colMid,
                    1.0f to Color.Transparent,
                    startY = baseY - amp1,
                    endY = h,
                ),
            )
            drawPath(
                path = crest,
                color = crestColor,
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            val wave2 = Path().apply { moveTo(0f, h + 4f) }
            for (i in 0..steps) {
                val curX = i * dx
                val nx = i / steps.toFloat()
                val curY = 0.08f * h + baseY + cos(6.28f * nx * 2.0f - tWave1 * 1.3f) * amp2
                wave2.lineTo(curX, curY)
            }
            wave2.lineTo(w, h + 4f)
            wave2.close()
            drawPath(path = wave2, color = secColor)
        }
        9 -> {
            // Exact 16 stardust particles (IslandStyleHook L1350-1379)
            val palette = listOf(Color(-16718337), Color(-10496), Color(-2080517), Color.White)
            for (i in 0 until 16) {
                val speedI = (i % 5) * 0.22f + 0.55f
                val t = animSec * speedI + i * 1.618f
                val px = ((sin(t * 0.8f + i * 1.3f) * 0.46f + 0.5f) * 0.84f + 0.08f) * w
                val py = ((cos(1.25f * t + i * 0.7f) * 0.42f + 0.5f) * 0.76f + 0.12f) * h
                val tw = (abs(sin(2.5f * t + i * 2.0f)) * 0.65f + 0.35f).coerceIn(0.15f, 1f)
                val pr = ((i % 4) * 0.9f + 1.4f).dp.toPx()
                val c = palette[i % 4]
                drawCircle(c.copy(alpha = 0.25f * alphaScale * tw), radius = pr * 2.6f, center = Offset(px, py))
                drawCircle(c.copy(alpha = alphaScale * tw), radius = pr, center = Offset(px, py))
            }
        }
        10 -> {
            val tScan = (elapsedMs * speedMul) / 700f
            val beamY = (((sin(tScan) * 0.5f + 0.5f) * 0.44f) + 0.28f) * h
            val beamH = max(14f, h * 0.35f)
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, scaleArgbAlpha(-1157566209, alphaScale), Color.Transparent),
                    startY = beamY - beamH * 0.5f,
                    endY = beamY + beamH * 0.5f,
                ),
                topLeft = Offset(0f, beamY - beamH * 0.5f),
                size = Size(w, beamH),
            )
            val tFlare = (elapsedMs * speedMul) / 480f
            val flareX = (((sin(tFlare) * 0.5f + 0.5f) * 0.76f) + 0.12f) * w
            val flareR = max(24f, h * 0.65f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.85f * alphaScale), Color(0xFF38BDF8).copy(alpha = 0.35f * alphaScale), Color.Transparent),
                    center = Offset(flareX, beamY),
                    radius = flareR,
                ),
                center = Offset(flareX, beamY),
                radius = flareR,
            )
        }
        11 -> {
            val cw = w * 0.26f
            for (k in 0 until 5) {
                val tc = animSec * 1.3f + k * 1.15f
                val cx = w * (0.10f + k * 0.20f) + sin(tc) * w * 0.10f
                val halfW = cw * 0.5f * (0.82f + 0.22f * cos(tc * 1.3f))
                val cTop = if (k % 2 == 0) Color(0xFF00F5D4) else Color(0xFF8B5CF6)
                val cMid = if (k % 2 == 0) Color(0xFF38BDF8) else Color(0xFFC084FC)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(cTop.copy(alpha = 0.58f * alphaScale), cMid.copy(alpha = 0.30f * alphaScale), Color.Transparent),
                    ),
                    topLeft = Offset(cx - halfW, 0f),
                    size = Size(halfW * 2f, h),
                    cornerRadius = CornerRadius(halfW, halfW),
                )
            }
        }
        12 -> {
            val shift = ((animSec * 0.55f) % 1.4f) - 0.2f
            val x0 = w * shift
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFF38BDF8).copy(alpha = 0.42f * alphaScale),
                        Color(0xFFE879F9).copy(alpha = 0.45f * alphaScale),
                        Color(0xFFFDE047).copy(alpha = 0.42f * alphaScale),
                        Color(0xFF34D399).copy(alpha = 0.40f * alphaScale),
                        Color.Transparent,
                    ),
                    start = Offset(x0 - w * 0.45f, 0f),
                    end = Offset(x0 + w * 0.55f, h),
                ),
            )
        }
        13 -> {
            val pw = w * 0.26f
            for (j in 0 until 4) {
                val tp = animSec * 2.1f + j * 1.4f
                val px = w * (0.16f + j * 0.22f) + sin(tp * 1.2f) * w * 0.05f
                val ph = h * (0.55f + 0.32f * (0.5f + 0.5f * sin(tp)))
                val halfW = pw * 0.5f * (0.78f + 0.24f * cos(tp * 0.9f))
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color(0xFFFACC15).copy(alpha = 0.42f * alphaScale),
                            Color(0xFFF97316).copy(alpha = 0.62f * alphaScale),
                            Color(0xFFEF4444).copy(alpha = 0.72f * alphaScale),
                        ),
                        startY = h - ph,
                        endY = h,
                    ),
                    topLeft = Offset(px - halfW, h - ph),
                    size = Size(halfW * 2f, ph),
                    cornerRadius = CornerRadius(halfW, halfW),
                )
            }
        }
    }
}

@Composable
private fun MediaGlyphButton(kind: Int, primary: Boolean = false) {
    Box(
        modifier = Modifier
            .size(if (primary) 32.dp else 26.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (primary) 0.22f else 0.10f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(if (primary) 13.dp else 11.dp)) {
            when (kind) {
                0 -> {
                    drawRect(Color.White, topLeft = Offset(0f, size.height * 0.15f), size = Size(size.width * 0.16f, size.height * 0.7f))
                    val p = Path().apply {
                        moveTo(size.width * 0.95f, size.height * 0.14f)
                        lineTo(size.width * 0.24f, size.height * 0.5f)
                        lineTo(size.width * 0.95f, size.height * 0.86f)
                        close()
                    }
                    drawPath(p, Color.White)
                }
                1 -> {
                    val bw = size.width * 0.26f
                    drawRoundRect(Color.White, Offset(size.width * 0.16f, size.height * 0.12f), Size(bw, size.height * 0.76f), CornerRadius(2f, 2f))
                    drawRoundRect(Color.White, Offset(size.width * 0.58f, size.height * 0.12f), Size(bw, size.height * 0.76f), CornerRadius(2f, 2f))
                }
                else -> {
                    val p = Path().apply {
                        moveTo(size.width * 0.05f, size.height * 0.14f)
                        lineTo(size.width * 0.76f, size.height * 0.5f)
                        lineTo(size.width * 0.05f, size.height * 0.86f)
                        close()
                    }
                    drawPath(p, Color.White)
                    drawRect(Color.White, topLeft = Offset(size.width * 0.84f, size.height * 0.15f), size = Size(size.width * 0.16f, size.height * 0.7f))
                }
            }
        }
    }
}

// ── Exact WaveView.java synthetic 48-band generator & quadratic Bezier crest builder ──

private fun computeMilkyWaveSynthetic(out: FloatArray, elapsedMs: Float, gain: Float) {
    val t = elapsedMs / 1000f
    val lastIdx = (out.size - 1).toFloat()
    for (i in out.indices) {
        val x = i / lastIdx
        val a = sin(1.9f * t + 6.5f * x) * 0.5f + 0.5f
        val b = sin(3.1f * t - 11.0f * x + 1.3f) * 0.5f + 0.5f
        val c = sin(0.7f * t + 2.3f * x + 2.0f) * 0.5f + 0.5f
        val v = (0.45f * a + 0.35f * b + 0.20f * c) * (1.0f - 0.35f * x)
        out[i] = (v * 0.9f * gain).coerceIn(0f, 1f)
    }
}

private fun sampleMilkyBand(a: FloatArray, pos: Float): Float {
    val i = pos.toInt().coerceIn(0, a.lastIndex)
    val j = (i + 1).coerceAtMost(a.lastIndex)
    val f = pos - i
    return a[i] + (a[j] - a[i]) * f
}

private fun buildMilkyWaveCrest(path: Path, src: FloatArray, w: Float, base: Float, amp: Float) {
    path.reset()
    var px = 0f
    var py = 0f
    val lastIdx = (src.size - 1).toFloat()
    for (i in src.indices) {
        val x = (i * w) / lastIdx
        val env = (sin(i * PI / lastIdx).toFloat() * 0.55f) + 0.45f
        val y = base - (src[i] * amp * env)
        if (i == 0) {
            path.moveTo(x, y)
        } else {
            path.quadraticTo(px, py, (px + x) * 0.5f, (py + y) * 0.5f)
        }
        px = x
        py = y
    }
    path.lineTo(px, py)
}

/**
 * Faithful OriginOS Lockscreen Preview (COUI):
 * 1:1 mirror of Tilt.java (pure 3D rotation with deep CAMERA_DP=1100, gain-scaled angle, depthBlur up to 3.0dp,
 * NO fake translation shift!) and WaveView.java (exact 48-band synthetic Bars / dual quadratic Bezier Wave + crest stroke).
 */
@Composable
fun CouiLockscreenPreview(
    cfg: OriginSystemConfig,
    modifier: Modifier = Modifier,
) {
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var elapsedMs by remember { mutableFloatStateOf(0f) }

    val nowDateText = remember { SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date()) }
    val nowTimeText = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }

    val smoothX by animateFloatAsState(
        targetValue = dragX,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "couiTiltX",
    )
    val smoothY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "couiTiltY",
    )

    LaunchedEffect(cfg.milkyWaveEnabled, cfg.milkyWaveStyle) {
        if (!cfg.milkyWaveEnabled) return@LaunchedEffect
        val startNs = System.nanoTime()
        while (true) {
            withFrameNanos { now ->
                elapsedMs = (now - startNs) / 1_000_000f
            }
        }
    }

    val bandsFast = remember { FloatArray(48) }
    val bandsSlow = remember { FloatArray(48) }
    val crestPath = remember { Path() }
    val fillPath = remember { Path() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(CoreR.string.ori_preview_lock_title),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = COUITheme.colorScheme.labelPrimary,
        )
        Text(
            text = stringResource(CoreR.string.ori_preview_lock_hint),
            fontSize = 11.sp,
            color = COUITheme.colorScheme.labelSecondary,
        )

        // Exact Tilt.java gain-to-angle mapping (GAIN default 0.3f) & BLUR_MAX_DP = 3.0f
        val gainRatio = cfg.perspectiveGain.coerceIn(0.15f, 0.8f) / 0.3f
        val effX = (smoothX * gainRatio).coerceIn(-1f, 1f)
        val effY = (smoothY * gainRatio).coerceIn(-1f, 1f)
        val maxDeg = cfg.perspectiveMaxTiltDeg.coerceIn(2f, 12f)
        val blurDp = if (cfg.perspectiveEnabled && cfg.perspectiveDepthBlur) {
            (hypot(effX, effY).coerceIn(0f, 1f) * 3.0f).dp
        } else 0.dp

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF0E172A), Color(0xFF1E2949), Color(0xFF0A0F1C))))
                .pointerInput(cfg.perspectiveEnabled) {
                    detectDragGestures(
                        onDragEnd = { dragX = 0f; dragY = 0f },
                        onDragCancel = { dragX = 0f; dragY = 0f },
                    ) { change, drag ->
                        change.consume()
                        if (cfg.perspectiveEnabled) {
                            dragX = (dragX + drag.x / 160f).coerceIn(-1f, 1f)
                            dragY = (dragY + drag.y / 160f).coerceIn(-1f, 1f)
                        }
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF38BDF8).copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.25f, size.height * 0.2f),
                        radius = size.maxDimension * 0.6f,
                    ),
                )
            }

            // Exact Perspective Tilt: PURE 3D perspective rotation around clock center (CAMERA_DP = 1100), ZERO fake translation
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
                    .graphicsLayer {
                        if (cfg.perspectiveEnabled) {
                            cameraDistance = (1100f / 72f) * density
                            rotationY = effX * maxDeg
                            rotationX = -effY * maxDeg
                        }
                    }
                    .then(if (blurDp > 0.25.dp) Modifier.blur(blurDp) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = nowDateText,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.78f),
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = nowTimeText,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Light,
                    color = Color.White,
                    letterSpacing = 2.sp,
                )
            }

            // Exact MilkyWave Visualizer (WaveView.java L378-464)
            if (cfg.milkyWaveEnabled) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val (cp, cs, ct) = when (cfg.milkyWaveColorSource) {
                        1 -> Triple(Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFF22D3EE))
                        2 -> {
                            val c = Color(cfg.milkyWaveCustomColorArgb.toInt())
                            Triple(c, c.copy(alpha = 0.85f), c.copy(alpha = 0.75f))
                        }
                        else -> Triple(Color(0xFF60A5FA), Color(0xFFA855F7), Color(0xFFF472B6))
                    }
                    val gain = (cfg.milkyWaveGainPct.coerceIn(30, 300) / 100f)
                    val alpha = (cfg.milkyWaveAlphaPct.coerceIn(10, 100) / 100f)
                    val areaH = size.height * (cfg.milkyWaveHeightPct.coerceIn(10, 60) / 100f)

                    computeMilkyWaveSynthetic(bandsFast, elapsedMs, gain)

                    if (cfg.milkyWaveStyle == 0) {
                        val n = cfg.milkyWaveBars.coerceIn(8, 64)
                        val margin = 12.dp.toPx()
                        val bottom = size.height - 12.dp.toPx()
                        val slot = (size.width - margin * 2f) / n
                        val barW = min(0.62f * slot, 12.dp.toPx()).coerceAtLeast(1.5f)
                        val barBrush = Brush.horizontalGradient(
                            colors = listOf(cp, ct),
                            startX = margin,
                            endX = size.width - margin,
                        )
                        for (i in 0 until n) {
                            val pos = if (n == 1) 0f else (i * 47f) / (n - 1f)
                            val bh = ((areaH - barW).coerceAtLeast(0f) * sampleMilkyBand(bandsFast, pos)) + barW
                            val x = i * slot + margin + (slot - barW) * 0.5f
                            drawRoundRect(
                                brush = barBrush,
                                topLeft = Offset(x, bottom - bh),
                                size = Size(barW, bh),
                                cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
                                alpha = alpha,
                            )
                        }
                    } else {
                        computeMilkyWaveSynthetic(bandsSlow, (elapsedMs - 260f).coerceAtLeast(0f), gain)
                        val base = size.height - 8.dp.toPx()
                        val gradTop = (size.height - areaH - 8.dp.toPx()).coerceAtLeast(0f)

                        // Back wave (lvlSlow at 0.85 * areaH, 0.6 * alpha)
                        buildMilkyWaveCrest(crestPath, bandsSlow, size.width, base, 0.85f * areaH)
                        fillPath.reset()
                        fillPath.addPath(crestPath)
                        fillPath.lineTo(size.width, size.height)
                        fillPath.lineTo(0f, size.height)
                        fillPath.close()
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(ct.copy(alpha = 0.6f * alpha), Color.Transparent),
                                startY = gradTop,
                                endY = size.height,
                            ),
                        )

                        // Front wave (lvl at areaH, vertical cp -> cs(44%) -> transparent)
                        buildMilkyWaveCrest(crestPath, bandsFast, size.width, base, areaH)
                        fillPath.reset()
                        fillPath.addPath(crestPath)
                        fillPath.lineTo(size.width, size.height)
                        fillPath.lineTo(0f, size.height)
                        fillPath.close()
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                0.0f to cp.copy(alpha = alpha),
                                0.6f to cs.copy(alpha = (112f / 255f) * alpha),
                                1.0f to Color.Transparent,
                                startY = gradTop,
                                endY = size.height,
                            ),
                        )

                        // Bright 2.5dp crest stroke on top (WaveView.java L416-418)
                        drawPath(
                            path = crestPath,
                            color = cp.copy(alpha = alpha),
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Faithful OriginOS 6 PD2453 About Phone Preview (COUI):
 * Matches real Settings -> About Phone layout:
 * 1) Clean rounded Banner image at top (NO text or fake scrim overlaid on the banner)
 * 2) Centered bold Product Model directly below banner
 * 3) 7 clean single-column label/value rows in exact PD2453 order
 */
@Composable
fun CouiAboutPhonePreview(
    cfg: OriginSystemConfig,
    modifier: Modifier = Modifier,
) {
    val bannerBmp = rememberStudioFileBitmap(if (cfg.aboutBannerEnabled) cfg.aboutBannerImageFile else "")
    val model = if (cfg.aboutSpecSpoofEnabled && cfg.spoofDeviceModel.isNotBlank()) cfg.spoofDeviceModel else "iQOO Z10 Turbo Pro"
    val deviceName = if (cfg.aboutSpecSpoofEnabled && cfg.spoofDeviceName.isNotBlank()) cfg.spoofDeviceName else "PD2453"
    val cpu = if (cfg.aboutSpecSpoofEnabled && cfg.spoofProcessor.isNotBlank()) cfg.spoofProcessor else "Snapdragon 8s Gen 4"
    val storage = if (cfg.aboutSpecSpoofEnabled && cfg.spoofStorage.isNotBlank()) cfg.spoofStorage else "256 GB"
    val ram = if (cfg.aboutSpecSpoofEnabled && cfg.spoofRam.isNotBlank()) cfg.spoofRam else "12 GB"
    val compress = if (cfg.aboutSpecSpoofEnabled && cfg.spoofStorageCompress.isNotBlank()) cfg.spoofStorageCompress else "12 GB"
    val q1Chip = if (cfg.aboutSpecSpoofEnabled && cfg.spoofSecondaryChip.isNotBlank()) cfg.spoofSecondaryChip else "iQOO Q1"
    val bat = if (cfg.aboutSpecSpoofEnabled && cfg.spoofBattery.isNotBlank()) cfg.spoofBattery else "7000 mAh"

    val specRows = listOf(
        stringResource(CoreR.string.ori_spoof_device_name) to deviceName,
        stringResource(CoreR.string.ori_spoof_cpu) to cpu,
        stringResource(CoreR.string.ori_spoof_storage) to storage,
        stringResource(CoreR.string.ori_spoof_ram) to ram,
        stringResource(CoreR.string.ori_spoof_storage_compress) to compress,
        stringResource(CoreR.string.ori_spoof_chip) to q1Chip,
        stringResource(CoreR.string.ori_spoof_battery) to bat,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 1. Clean Top Banner Card (zero overlaid text, zero fake scrim)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1E3A8A), Color(0xFF3B82F6), Color(0xFF6366F1)))),
            contentAlignment = Alignment.Center,
        ) {
            if (bannerBmp != null) {
                Image(
                    bitmap = bannerBmp,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = "OriginOS 6",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Light,
                    color = Color.White.copy(alpha = 0.92f),
                    letterSpacing = 1.sp,
                )
            }
        }

        // 2. Centered Product Model directly below the banner
        Text(
            text = model,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = COUITheme.colorScheme.labelPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )

        // 3. Exact 7-row PD2453 spec list
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(COUITheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            specRows.forEachIndexed { idx, (label, value) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        color = COUITheme.colorScheme.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(0.44f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = value,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = COUITheme.colorScheme.labelPrimary,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(0.56f),
                    )
                }
                if (idx < specRows.lastIndex) {
                    HorizontalDivider()
                }
            }
        }
    }
}
