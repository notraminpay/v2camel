package com.v2camel.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.v2camel.android.ui.theme.FluentTheme

@Composable
fun FluentCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    backgroundColor: Color = FluentTheme.colors.neutralBackground1,
    borderColor: Color = FluentTheme.colors.neutralStroke2,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (FluentTheme.colors.isDark) 0.dp else 1.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun FluentPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = FluentTheme.colors.brandBackground1,
    contentColor: Color = FluentTheme.colors.brandForegroundOnBrand,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = FluentTheme.typography.body1Strong)
    }
}

@Composable
fun FluentSubtleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, FluentTheme.colors.neutralStroke1),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = FluentTheme.colors.neutralBackground1,
            contentColor = FluentTheme.colors.neutralForeground1,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = FluentTheme.typography.caption1Strong)
    }
}

@Composable
fun FluentPill(
    text: String,
    backgroundColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(backgroundColor)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(text = text, style = FluentTheme.typography.caption2, color = textColor, maxLines = 1)
    }
}

@Composable
fun FluentPingBadge(delayMs: Long?, modifier: Modifier = Modifier) {
    val colors = FluentTheme.colors
    val (label, bg, fg) = when {
        delayMs == null -> Triple("—", colors.neutralBackground3, colors.neutralForeground3)
        delayMs < 0L -> Triple("Unreachable", colors.statusDangerBg, colors.statusDangerFg)
        delayMs < 140L -> Triple("${delayMs} ms", colors.statusSuccessBg, colors.statusSuccessFg)
        delayMs < 350L -> Triple("${delayMs} ms", colors.statusWarningBg, colors.statusWarningFg)
        else -> Triple("${delayMs} ms", colors.statusDangerBg, colors.statusDangerFg)
    }
    FluentPill(
        text = label,
        backgroundColor = bg,
        textColor = fg,
        dotColor = if (delayMs != null) fg else null,
        modifier = modifier,
    )
}

@Composable
fun FluentSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = FluentTheme.typography.subtitle1, color = FluentTheme.colors.neutralForeground1)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = FluentTheme.typography.caption1, color = FluentTheme.colors.neutralForeground3)
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun FluentSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = FluentTheme.typography.body1Strong, color = FluentTheme.colors.neutralForeground1)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = FluentTheme.typography.caption1, color = FluentTheme.colors.neutralForeground3)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = FluentTheme.colors.brandForegroundOnBrand,
                checkedTrackColor = FluentTheme.colors.brandBackground1,
            ),
        )
    }
}

@Composable
fun FluentExpander(
    title: String,
    subtitle: String? = null,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    FluentCard(contentPadding = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = FluentTheme.typography.body1Strong, color = FluentTheme.colors.neutralForeground1)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = FluentTheme.typography.caption1, color = FluentTheme.colors.neutralForeground3)
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = FluentTheme.colors.neutralForeground2,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.5.dp, FluentTheme.colors.neutralStroke2)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                content = content,
            )
        }
    }
}

/**
 * Lightweight zero-allocation Canvas dual-series sparkline for live download/upload speed.
 */
@Composable
fun SparklineChart(
    downloadHistory: List<Long>,
    uploadHistory: List<Long>,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(54.dp),
) {
    val downColor = FluentTheme.colors.telemetryDownload
    val upColor = FluentTheme.colors.telemetryUpload
    val gridColor = FluentTheme.colors.neutralStroke2

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Subtle horizontal baseline + midpoint guide
        drawLine(gridColor, Offset(0f, h - 1f), Offset(w, h - 1f), strokeWidth = 1f)
        drawLine(gridColor.copy(alpha = 0.5f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)

        val maxVal = maxOf(
            downloadHistory.maxOrNull() ?: 0L,
            uploadHistory.maxOrNull() ?: 0L,
            1024L
        ).toFloat()

        fun drawSeries(values: List<Long>, color: Color, fill: Boolean) {
            if (values.size < 2) return
            val stepX = w / (values.size - 1).coerceAtLeast(1)
            val linePath = Path()
            val fillPath = Path()
            values.forEachIndexed { i, v ->
                val x = i * stepX
                val y = h - ((v.toFloat() / maxVal) * (h * 0.88f)) - 2f
                if (i == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            if (fill) {
                fillPath.lineTo(w, h)
                fillPath.close()
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent))
                )
            }
            drawPath(
                path = linePath,
                color = color,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        drawSeries(uploadHistory, upColor, fill = false)
        drawSeries(downloadHistory, downColor, fill = true)
    }
}

@Composable
fun TrafficSplitBar(
    proxyBytes: Long,
    directBytes: Long,
    blockedBytes: Long,
    modifier: Modifier = Modifier,
) {
    val total = (proxyBytes + directBytes + blockedBytes).coerceAtLeast(1L).toFloat()
    val pFrac = (proxyBytes / total).coerceIn(0f, 1f)
    val dFrac = (directBytes / total).coerceIn(0f, 1f)
    val bFrac = (blockedBytes / total).coerceIn(0f, 1f)

    val colors = FluentTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(colors.neutralBackground3)
    ) {
        if (pFrac > 0.005f) {
            Box(Modifier.weight(pFrac).height(6.dp).background(colors.telemetryDownload))
        }
        if (dFrac > 0.005f) {
            Box(Modifier.weight(dFrac).height(6.dp).background(colors.telemetryDirect))
        }
        if (bFrac > 0.005f) {
            Box(Modifier.weight(bFrac).height(6.dp).background(colors.telemetryBlocked))
        }
    }
}
