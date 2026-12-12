package com.v2camel.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2camel.android.ui.V2CamelUiState
import com.v2camel.android.ui.components.FluentCard
import com.v2camel.android.ui.components.FluentPill
import com.v2camel.android.ui.components.SparklineChart
import com.v2camel.android.ui.components.TrafficSplitBar
import com.v2camel.android.ui.theme.FluentTheme
import com.v2camel.android.util.FormatUtil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsSheet(
    state: V2CamelUiState,
    onDismiss: () -> Unit,
    onClearLogs: () -> Unit,
    onCopyLogs: (String) -> Unit,
) {
    val colors = FluentTheme.colors
    val typo = FluentTheme.typography

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.neutralBackground2,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Live Telemetry & Diagnostics", style = typo.title2, color = colors.neutralForeground1)

            // Throughput + Traffic Split Card
            FluentCard(contentPadding = PaddingValues(14.dp)) {
                SparklineChart(
                    downloadHistory = state.downloadHistory,
                    uploadHistory = state.uploadHistory,
                    modifier = Modifier.fillMaxWidth().height(72.dp),
                )
                Spacer(Modifier.height(10.dp))
                TrafficSplitBar(
                    proxyBytes = state.telemetry.sessionProxyTotalBytes,
                    directBytes = state.telemetry.sessionDirectTotalBytes,
                    blockedBytes = state.telemetry.sessionBlockedBytes,
                )
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    FluentPill(
                        text = "Proxy ${FormatUtil.formatBytes(state.telemetry.sessionProxyTotalBytes)}",
                        backgroundColor = colors.brandTintBackground,
                        textColor = colors.telemetryDownload,
                        dotColor = colors.telemetryDownload,
                    )
                    FluentPill(
                        text = "Direct ${FormatUtil.formatBytes(state.telemetry.sessionDirectTotalBytes)}",
                        backgroundColor = colors.neutralBackground3,
                        textColor = colors.telemetryDirect,
                        dotColor = colors.telemetryDirect,
                    )
                    FluentPill(
                        text = "Block ${FormatUtil.formatBytes(state.telemetry.sessionBlockedBytes)}",
                        backgroundColor = colors.statusDangerBg,
                        textColor = colors.telemetryBlocked,
                        dotColor = colors.telemetryBlocked,
                    )
                }
            }

            // Engine & DNS Summary
            FluentCard(contentPadding = PaddingValues(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("TUN Engine", style = typo.caption1, color = colors.neutralForeground3)
                    Text(
                        if (state.useHevTun && state.hevAvailable) "hev-socks5-tunnel (JNI)" else "Xray Native TUN",
                        style = typo.caption1Strong,
                        color = colors.neutralForeground1,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Routing Mode", style = typo.caption1, color = colors.neutralForeground3)
                    Text(state.routingPreset.label, style = typo.caption1Strong, color = colors.neutralForeground1)
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Remote DNS", style = typo.caption1, color = colors.neutralForeground3)
                    Text(state.remoteDns, style = typo.caption1Strong, color = colors.neutralForeground1)
                }
                if (state.telemetry.tunTxPackets > 0L || state.telemetry.tunRxPackets > 0L) {
                    Spacer(Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("TUN Packets", style = typo.caption1, color = colors.neutralForeground3)
                        Text(
                            "TX ${state.telemetry.tunTxPackets} · RX ${state.telemetry.tunRxPackets}",
                            style = typo.numericSmall,
                            color = colors.neutralForeground1,
                        )
                    }
                }
            }

            // Live Logs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Core Events & Logs (${state.logs.size})", style = typo.subtitle1, color = colors.neutralForeground1)
                Row {
                    TextButton(onClick = { onCopyLogs(state.logs.joinToString("\n")) }) { Text("Copy") }
                    TextButton(onClick = onClearLogs) { Text("Clear") }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 100.dp, max = 210.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.neutralBackground1)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (state.logs.isEmpty()) {
                    item {
                        Text("No events recorded yet.", style = typo.caption1, color = colors.neutralForeground3)
                    }
                } else {
                    items(state.logs.asReversed()) { line ->
                        Text(
                            text = line,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = if (line.startsWith("ERROR")) colors.statusDangerFg else colors.neutralForeground2,
                        )
                    }
                }
            }
        }
    }
}
