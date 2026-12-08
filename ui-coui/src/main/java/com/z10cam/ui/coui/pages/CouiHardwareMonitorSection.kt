package com.z10cam.ui.coui.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.z10cam.core.R as CoreR
import com.z10cam.core.util.DeviceTelemetryMonitor
import com.z10cam.core.util.DeviceTelemetrySnapshot
import com.z10cam.core.util.UserActivityMonitor
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale

private val CpuColor = Color(0xFF3B82F6)
private val GpuColor = Color(0xFF8B5CF6)
private val RamColor = Color(0xFF10B981)
private val PowerChargeColor = Color(0xFF22C55E)
private val PowerDrainColor = Color(0xFFF59E0B)

@Composable
fun CouiHardwareMonitorSection() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sampler = remember { DeviceTelemetryMonitor.SamplerState() }
    var snap by remember { mutableStateOf<DeviceTelemetrySnapshot?>(null) }
    var expandedTile by remember { mutableIntStateOf(-1) } // -1=none, 0=CPU, 1=GPU, 2=RAM, 3=Power

    val windowFocused by UserActivityMonitor.isWindowFocused.collectAsState()

    // Strictly RESUMED + focused: closes persistent su immediately on Recents swipe or ON_PAUSE.
    LaunchedEffect(lifecycleOwner, windowFocused) {
        if (!windowFocused) {
            sampler.onPause()
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                while (isActive) {
                    snap = DeviceTelemetryMonitor.sample(context, sampler)
                    delay(2000L)
                }
            } finally {
                sampler.onPause()
            }
        }
    }

    val data = snap ?: return
    val primaryText = COUITheme.colorScheme.labelPrimary
    val secondaryText = COUITheme.colorScheme.labelSecondary
    val trackColor = primaryText.copy(alpha = 0.08f)
    val powerColor = if (data.isCharging) PowerChargeColor else PowerDrainColor

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Row 1: CPU + GPU
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CouiMonitorTile(
                modifier = Modifier.weight(1f),
                title = "CPU",
                badge = data.socTempC?.let { String.format(Locale.US, "%.0f°C", it) } ?: "",
                value = "${data.cpuUsagePct}%",
                subtitle = if (data.cores.isNotEmpty()) stringResource(CoreR.string.hw_cores_fmt, data.cores.size) else "SoC",
                accent = CpuColor,
                selected = expandedTile == 0,
                sparkline = data.cpuHistory,
                progress = null,
                primaryText = primaryText,
                secondaryText = secondaryText,
                trackColor = trackColor,
                onClick = { expandedTile = if (expandedTile == 0) -1 else 0 },
            )
            CouiMonitorTile(
                modifier = Modifier.weight(1f),
                title = "GPU",
                badge = data.gpuTempC?.let { String.format(Locale.US, "%.0f°C", it) }
                    ?: if (data.rootMode) "Root" else "No-Root",
                value = data.gpuUsagePct?.let { "$it%" } ?: "—",
                subtitle = data.gpuClockMhz?.let { "$it MHz" } ?: "Adreno",
                accent = GpuColor,
                selected = expandedTile == 1,
                sparkline = data.gpuHistory,
                progress = null,
                primaryText = primaryText,
                secondaryText = secondaryText,
                trackColor = trackColor,
                onClick = { expandedTile = if (expandedTile == 1) -1 else 1 },
            )
        }

        // Row 2: RAM + Power (Watts)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CouiMonitorTile(
                modifier = Modifier.weight(1f),
                title = "RAM",
                badge = if (data.zramTotalMb > 0L) "ZRAM ${data.zramUsedPct}%" else "",
                value = "${data.ramUsedPct}%",
                subtitle = String.format(
                    Locale.US,
                    "%.1f / %.1f GB",
                    data.ramUsedMb / 1024f,
                    data.ramTotalMb / 1024f,
                ),
                accent = RamColor,
                selected = expandedTile == 2,
                sparkline = null,
                progress = data.ramUsedPct / 100f,
                primaryText = primaryText,
                secondaryText = secondaryText,
                trackColor = trackColor,
                onClick = { expandedTile = if (expandedTile == 2) -1 else 2 },
            )
            val wattSign = if (data.batteryWatts >= 0f) "+" else "-"
            CouiMonitorTile(
                modifier = Modifier.weight(1f),
                title = stringResource(CoreR.string.hw_power_title),
                badge = "${data.batteryLevelPct}%",
                value = String.format(Locale.US, "%s%.1f W", wattSign, kotlin.math.abs(data.batteryWatts)),
                subtitle = data.batteryTempC?.let { String.format(Locale.US, "%.1f°C · %.2fV", it, data.batteryVoltageV) }
                    ?: String.format(Locale.US, "%.2fV", data.batteryVoltageV),
                accent = powerColor,
                selected = expandedTile == 3,
                sparkline = null,
                progress = data.batteryLevelPct / 100f,
                primaryText = primaryText,
                secondaryText = secondaryText,
                trackColor = trackColor,
                onClick = { expandedTile = if (expandedTile == 3) -1 else 3 },
            )
        }

        // Expandable Detail Card
        AnimatedVisibility(
            visible = expandedTile in 0..3,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (expandedTile) {
                        0 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "CPU · ${data.cpuUsagePct}%",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CpuColor,
                                )
                                Text(
                                    text = data.socTempC?.let { String.format(Locale.US, "SoC %.1f°C", it) } ?: "",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = secondaryText,
                                )
                            }
                            CouiSparklineCanvas(
                                values = data.cpuHistory,
                                color = CpuColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                            )
                            val rows = data.cores.chunked(2)
                            rows.forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    pair.forEach { core ->
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = "CPU ${core.index}",
                                                    fontSize = 11.sp,
                                                    color = secondaryText,
                                                )
                                                Text(
                                                    text = formatFreq(core.curMhz),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = primaryText,
                                                )
                                            }
                                            CouiMiniBar(core.ratio, CpuColor, trackColor)
                                        }
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        1 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "GPU Adreno · ${data.gpuUsagePct?.let { "$it%" } ?: "N/A"}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GpuColor,
                                )
                                Text(
                                    text = data.gpuTempC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "",
                                    fontSize = 12.sp,
                                    color = secondaryText,
                                )
                            }
                            CouiSparklineCanvas(
                                values = data.gpuHistory,
                                color = GpuColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(CoreR.string.hw_gpu_cur_clock_fmt, data.gpuClockMhz?.let { "$it MHz" } ?: "—"),
                                    fontSize = 12.sp,
                                    color = primaryText,
                                )
                                Text(
                                    text = stringResource(CoreR.string.hw_gpu_max_clock_fmt, data.gpuMaxMhz?.let { "$it MHz" } ?: "—"),
                                    fontSize = 12.sp,
                                    color = secondaryText,
                                )
                            }
                        }

                        2 -> {
                            Text(
                                text = stringResource(CoreR.string.hw_ram_zram_title),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = RamColor,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(stringResource(CoreR.string.hw_ram_used_fmt, data.ramUsedPct), fontSize = 12.sp, color = primaryText)
                                    Text(
                                        String.format(
                                            Locale.US,
                                            "%.2f / %.2f GB",
                                            data.ramUsedMb / 1024f,
                                            data.ramTotalMb / 1024f,
                                        ),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText,
                                    )
                                }
                                CouiMiniBar(data.ramUsedPct / 100f, RamColor, trackColor)
                                Text(
                                    text = stringResource(CoreR.string.hw_ram_avail_fmt, data.ramAvailMb / 1024f),
                                    fontSize = 11.sp,
                                    color = secondaryText,
                                )
                            }
                            if (data.zramTotalMb > 0L) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(stringResource(CoreR.string.hw_zram_used_fmt, data.zramUsedPct), fontSize = 12.sp, color = primaryText)
                                        Text(
                                            String.format(
                                                Locale.US,
                                                "%.2f / %.2f GB",
                                                data.zramUsedMb / 1024f,
                                                data.zramTotalMb / 1024f,
                                            ),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = primaryText,
                                        )
                                    }
                                    CouiMiniBar(data.zramUsedPct / 100f, Color(0xFF06B6D4), trackColor)
                                }
                            }
                        }

                        3 -> {
                            val sign = if (data.batteryWatts >= 0f) "+" else "-"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(if (data.isCharging) CoreR.string.hw_bat_charging else CoreR.string.hw_bat_discharging),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = powerColor,
                                )
                                Text(
                                    text = String.format(Locale.US, "%s%.2f W", sign, kotlin.math.abs(data.batteryWatts)),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = powerColor,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(CoreR.string.hw_bat_current_fmt, data.batteryCurrentMa),
                                    fontSize = 12.sp,
                                    color = primaryText,
                                )
                                Text(
                                    text = stringResource(CoreR.string.hw_bat_voltage_fmt, data.batteryVoltageV),
                                    fontSize = 12.sp,
                                    color = primaryText,
                                )
                                Text(
                                    text = data.batteryTempC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "—",
                                    fontSize = 12.sp,
                                    color = secondaryText,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CouiMonitorTile(
    modifier: Modifier,
    title: String,
    badge: String,
    value: String,
    subtitle: String,
    accent: Color,
    selected: Boolean,
    sparkline: List<Float>?,
    progress: Float?,
    primaryText: Color,
    secondaryText: Color,
    trackColor: Color,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (selected) accent.copy(alpha = 0.09f) else Color.Transparent)
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
                if (badge.isNotEmpty()) {
                    Text(
                        text = badge,
                        fontSize = 11.sp,
                        color = secondaryText,
                    )
                }
            }
            Text(
                text = value,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = primaryText,
            )
            if (sparkline != null) {
                CouiSparklineCanvas(
                    values = sparkline,
                    color = accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp),
                )
            } else if (progress != null) {
                CouiMiniBar(progress, accent, trackColor)
                Spacer(modifier = Modifier.height(2.dp))
            }
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = secondaryText,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CouiMiniBar(ratio: Float, color: Color, trackColor: Color) {
    val clamped = ratio.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
    }
}

@Composable
private fun CouiSparklineCanvas(values: List<Float>, color: Color, modifier: Modifier) {
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    val fillColors = remember(color) { listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.0f)) }
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val step = w / (values.size - 1).coerceAtLeast(1)
        linePath.reset()
        fillPath.reset()
        values.forEachIndexed { idx, v ->
            val x = idx * step
            val y = h - (v.coerceIn(0.02f, 1f) * (h - 4f)) - 2f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = fillColors,
                startY = 0f,
                endY = h,
            ),
        )
        drawPath(
            path = linePath,
            color = color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val lastY = h - (values.last().coerceIn(0.02f, 1f) * (h - 4f)) - 2f
        drawCircle(color = color, radius = 2.5.dp.toPx(), center = Offset(w, lastY))
    }
}

private fun formatFreq(mhz: Int): String = when {
    mhz <= 0 -> "—"
    mhz >= 1000 -> String.format(Locale.US, "%.2f GHz", mhz / 1000f)
    else -> "$mhz MHz"
}
