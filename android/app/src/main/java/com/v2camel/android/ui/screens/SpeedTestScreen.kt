package com.v2camel.android.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2camel.android.telemetry.SpeedTestPhase
import com.v2camel.android.telemetry.SpeedTestProgress
import com.v2camel.android.telemetry.SpeedTestRoute
import com.v2camel.android.telemetry.SpeedTestService
import com.v2camel.android.ui.components.FluentCard
import com.v2camel.android.ui.components.FluentPill
import com.v2camel.android.ui.components.FluentPrimaryButton
import com.v2camel.android.ui.theme.FluentTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.ln

@Composable
fun SpeedTestScreen(
    onBack: () -> Unit,
) {
    val colors = FluentTheme.colors
    val typo = FluentTheme.typography
    val scope = rememberCoroutineScope()

    var route by remember { mutableStateOf(SpeedTestRoute.REAL_NET) }
    var progress by remember {
        val (name, host) = SpeedTestService.defaultServerPreview(SpeedTestRoute.REAL_NET)
        mutableStateOf(SpeedTestProgress(serverName = name, serverHost = host))
    }
    var isRunning by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    val speedCurve = remember { mutableStateListOf<Double>() }

    DisposableEffect(Unit) {
        onDispose { activeJob?.cancel() }
    }

    fun selectRoute(newRoute: SpeedTestRoute) {
        if (isRunning || route == newRoute) return
        route = newRoute
        val (name, host) = SpeedTestService.defaultServerPreview(newRoute)
        progress = SpeedTestProgress(serverName = name, serverHost = host)
        speedCurve.clear()
    }

    fun toggleRun() {
        if (isRunning) {
            activeJob?.cancel()
            activeJob = null
            isRunning = false
            progress = progress.copy(phase = SpeedTestPhase.CANCELLED, currentMbps = 0.0)
            return
        }
        speedCurve.clear()
        isRunning = true
        activeJob = scope.launch {
            try {
                SpeedTestService.runTest(route) { p ->
                    progress = p
                    if (p.phase == SpeedTestPhase.DOWNLOAD || p.phase == SpeedTestPhase.UPLOAD) {
                        if (speedCurve.size >= 60) speedCurve.removeAt(0)
                        speedCurve.add(p.currentMbps)
                    }
                }
            } catch (_: CancellationException) {
                progress = progress.copy(phase = SpeedTestPhase.CANCELLED, currentMbps = 0.0)
            } catch (e: Exception) {
                progress = progress.copy(
                    phase = SpeedTestPhase.ERROR,
                    currentMbps = 0.0,
                    errorMessage = e.message ?: "Speed test failed",
                )
            } finally {
                isRunning = false
                activeJob = null
            }
        }
    }

    val gaugeTargetFraction = remember(progress.currentMbps, progress.phase) {
        if (progress.phase == SpeedTestPhase.DOWNLOAD || progress.phase == SpeedTestPhase.UPLOAD) {
            mbpsToGaugeFraction(progress.currentMbps)
        } else 0f
    }
    val animatedFraction by animateFloatAsState(
        targetValue = gaugeTargetFraction,
        animationSpec = tween(durationMillis = 160),
        label = "gaugeFrac",
    )
    val gaugeColor by animateColorAsState(
        targetValue = when (progress.phase) {
            SpeedTestPhase.DOWNLOAD -> colors.telemetryDownload
            SpeedTestPhase.UPLOAD -> colors.telemetryUpload
            SpeedTestPhase.PING -> colors.statusWarningFg
            SpeedTestPhase.COMPLETED -> colors.statusSuccessFg
            SpeedTestPhase.ERROR -> colors.statusDangerFg
            else -> colors.brandBackground1
        },
        label = "gaugeColor",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.neutralBackground2)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header Bar with Back button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                activeJob?.cancel()
                onBack()
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = colors.neutralForeground1)
            }
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Speed Test", style = typo.title1, color = colors.neutralForeground1)
                Text("Measure download, upload, ping & jitter across routes", style = typo.caption1, color = colors.neutralForeground3)
            }
        }

        // Fluent 2 Segmented Route Toggle (RealNet / IranAccess)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.neutralBackground1)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SpeedTestRoute.entries.forEach { item ->
                val selected = route == item
                val dotColor = if (selected) colors.brandForegroundOnBrand
                else if (item == SpeedTestRoute.IRAN_ACCESS) colors.statusWarningFg else colors.brandBackground1
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) colors.brandBackground1 else Color.Transparent)
                        .clickable(enabled = !isRunning) { selectRoute(item) }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = item.label,
                        style = typo.caption1Strong,
                        color = if (selected) colors.brandForegroundOnBrand else colors.neutralForeground2,
                    )
                }
            }
        }

        // Hero Speedometer Card
        FluentCard(cornerRadius = 14.dp, contentPadding = PaddingValues(18.dp)) {
            // Phase Pill + Server Info
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FluentPill(
                    text = progress.phase.description,
                    backgroundColor = colors.neutralBackground3,
                    textColor = colors.neutralForeground1,
                    dotColor = gaugeColor,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = progress.serverName,
                    style = typo.caption1Strong,
                    color = colors.neutralForeground2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(14.dp))

            // 240-Degree Speedometer Arc Gauge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(196.dp),
                contentAlignment = Alignment.Center,
            ) {
                SpeedometerArcGauge(
                    fraction = animatedFraction,
                    activeColor = gaugeColor,
                    trackColor = colors.neutralStroke2,
                    modifier = Modifier.size(204.dp),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 10.dp)) {
                    Text(
                        text = progress.phase.tag,
                        style = typo.caption2,
                        color = colors.neutralForeground3,
                    )
                    val shownValue = when (progress.phase) {
                        SpeedTestPhase.PING -> progress.pingMs?.let { String.format(Locale.US, "%.1f", it) } ?: "0.0"
                        SpeedTestPhase.COMPLETED -> progress.downloadMbps?.let { String.format(Locale.US, "%.1f", it) } ?: "0.0"
                        else -> String.format(Locale.US, "%.1f", progress.currentMbps)
                    }
                    val shownUnit = if (progress.phase == SpeedTestPhase.PING) "ms" else "Mbps"
                    Text(
                        text = shownValue,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.neutralForeground1,
                        style = typo.numericLarge,
                    )
                    Text(
                        text = shownUnit,
                        style = typo.caption1Strong,
                        color = colors.neutralForeground2,
                    )
                }
                // Scale Labels (0, 50, 500+)
                Row(
                    modifier = Modifier
                        .width(196.dp)
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("0", style = typo.caption2, color = colors.neutralForeground3)
                    Text("500+", style = typo.caption2, color = colors.neutralForeground3)
                }
            }

            // Live Throughput Curve
            if (speedCurve.size >= 2) {
                Spacer(Modifier.height(6.dp))
                SpeedCurveCanvas(
                    samples = speedCurve,
                    lineColor = gaugeColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.neutralBackground3)
                        .padding(6.dp),
                )
            }

            if (isRunning) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress.phaseProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                    color = gaugeColor,
                    trackColor = colors.neutralBackground3,
                )
            }

            if (!progress.errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = progress.errorMessage.orEmpty(),
                    style = typo.caption1,
                    color = colors.statusDangerFg,
                )
            }

            Spacer(Modifier.height(14.dp))

            FluentPrimaryButton(
                text = if (isRunning) "Stop Test" else "Start Speed Test",
                onClick = { toggleRun() },
                containerColor = if (isRunning) colors.statusDangerFg else colors.brandBackground1,
                icon = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // 4 Live Metric Cards (2x2 Grid: Download, Upload, Ping, Jitter)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SpeedMetricCard(
                title = "Download",
                value = progress.downloadMbps?.let { String.format(Locale.US, "%.2f", it) } ?: "--",
                unit = "Mbps",
                subtitle = progress.downloadPeakMbps?.let { "Peak ${String.format(Locale.US, "%.1f", it)} Mbps" } ?: "4 parallel streams",
                accent = colors.telemetryDownload,
                highlighted = progress.phase == SpeedTestPhase.DOWNLOAD,
                modifier = Modifier.weight(1f),
            )
            SpeedMetricCard(
                title = "Upload",
                value = progress.uploadMbps?.let { String.format(Locale.US, "%.2f", it) } ?: "--",
                unit = "Mbps",
                subtitle = progress.uploadPeakMbps?.let { "Peak ${String.format(Locale.US, "%.1f", it)} Mbps" } ?: "2 parallel streams",
                accent = colors.telemetryUpload,
                highlighted = progress.phase == SpeedTestPhase.UPLOAD,
                modifier = Modifier.weight(1f),
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SpeedMetricCard(
                title = "Ping",
                value = progress.pingMs?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                unit = "ms",
                subtitle = progress.serverHost,
                accent = colors.statusWarningFg,
                highlighted = progress.phase == SpeedTestPhase.PING,
                modifier = Modifier.weight(1f),
            )
            SpeedMetricCard(
                title = "Jitter",
                value = progress.jitterMs?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                unit = "ms",
                subtitle = "Stability",
                accent = colors.telemetryDirect,
                highlighted = progress.phase == SpeedTestPhase.PING,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SpeedometerArcGauge(
    fraction: Float,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokePx = 12.dp.toPx()
        val pad = strokePx / 2f + 4.dp.toPx()
        val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
        val topLeft = Offset(pad, pad)

        // 240-degree background track starting at 150° (bottom-left) sweeping clockwise to 30° (bottom-right)
        drawArc(
            color = trackColor,
            startAngle = 150f,
            sweepAngle = 240f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        if (fraction > 0.002f) {
            drawArc(
                color = activeColor,
                startAngle = 150f,
                sweepAngle = 240f * fraction.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun SpeedCurveCanvas(
    samples: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (samples.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val maxV = (samples.maxOrNull() ?: 10.0).coerceAtLeast(5.0)
        val stepX = w / (samples.size - 1).coerceAtLeast(1)
        val line = Path()
        val fill = Path()
        samples.forEachIndexed { i, v ->
            val x = i * stepX
            val y = h - ((v / maxV).toFloat() * (h * 0.88f)) - 2f
            if (i == 0) {
                line.moveTo(x, y)
                fill.moveTo(x, h)
                fill.lineTo(x, y)
            } else {
                line.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(w, h)
        fill.close()
        drawPath(fill, brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.25f), Color.Transparent)))
        drawPath(line, color = lineColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun SpeedMetricCard(
    title: String,
    value: String,
    unit: String,
    subtitle: String,
    accent: Color,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = FluentTheme.colors
    val typo = FluentTheme.typography
    FluentCard(
        modifier = modifier,
        cornerRadius = 10.dp,
        borderColor = if (highlighted) accent else colors.neutralStroke2,
        contentPadding = PaddingValues(12.dp),
    ) {
        Text(title, style = typo.caption1Strong, color = colors.neutralForeground2)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colors.neutralForeground1,
                style = typo.numericLarge,
            )
            Spacer(Modifier.width(4.dp))
            Text(unit, style = typo.caption1Strong, color = accent, modifier = Modifier.padding(bottom = 2.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(subtitle, style = typo.caption2, color = colors.neutralForeground3, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Nonlinear log scale matching FilterCheck's 0 -> 50 -> 500+ Mbps arc distribution. */
private fun mbpsToGaugeFraction(mbps: Double): Float {
    if (mbps <= 0.0) return 0f
    return (ln(1.0 + mbps / 8.0) / ln(1.0 + 500.0 / 8.0)).toFloat().coerceIn(0f, 1f)
}
