package com.v2camel.android.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.v2camel.android.data.model.ConnectionState
import com.v2camel.android.data.model.ProfileItem
import com.v2camel.android.ui.V2CamelUiState
import com.v2camel.android.ui.components.CamelMascot
import com.v2camel.android.ui.components.FluentCard
import com.v2camel.android.ui.components.FluentPill
import com.v2camel.android.ui.components.FluentPingBadge
import com.v2camel.android.ui.components.FluentPrimaryButton
import com.v2camel.android.ui.components.FluentSectionHeader
import com.v2camel.android.ui.components.FluentSubtleButton
import com.v2camel.android.ui.components.SparklineChart
import com.v2camel.android.ui.components.TrafficSplitBar
import com.v2camel.android.ui.theme.FluentTheme
import com.v2camel.android.util.FormatUtil

@Composable
fun HomeScreen(
    state: V2CamelUiState,
    visibleProfiles: List<ProfileItem>,
    onToggleConnect: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onPingAll: () -> Unit,
    onPickFastest: () -> Unit,
    onRefreshIp: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenSpeedTest: () -> Unit,
    onQuickPasteImport: () -> Unit,
    onOpenAllConfigs: () -> Unit,
) {
    val colors = FluentTheme.colors
    val typo = FluentTheme.typography
    var monitorTapCount by remember { mutableIntStateOf(0) }
    var lastMonitorTapMs by remember { mutableLongStateOf(0L) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.neutralBackground2),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ---- 1. Hero Camel Status & Connect Card ----
        item(key = "hero") {
            val isConnected = state.connectionState == ConnectionState.CONNECTED
            val isBusy = state.connectionState == ConnectionState.CONNECTING || state.connectionState == ConnectionState.DISCONNECTING
            val statusColor by animateColorAsState(
                when (state.connectionState) {
                    ConnectionState.CONNECTED -> colors.statusSuccessFg
                    ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> colors.statusWarningFg
                    ConnectionState.DISCONNECTED -> colors.neutralForeground3
                },
                label = "statusColor"
            )
            val statusBg = when (state.connectionState) {
                ConnectionState.CONNECTED -> colors.statusSuccessBg
                ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> colors.statusWarningBg
                ConnectionState.DISCONNECTED -> colors.neutralBackground3
            }
            val statusText = when (state.connectionState) {
                ConnectionState.CONNECTED -> "Connected · ${FormatUtil.formatDuration(state.telemetry.uptimeSeconds)}"
                ConnectionState.CONNECTING -> "Connecting…"
                ConnectionState.DISCONNECTING -> "Disconnecting…"
                ConnectionState.DISCONNECTED -> "Disconnected · Resting"
            }

            val heroBg by animateColorAsState(
                if (isConnected) colors.connectedCardBg else colors.neutralBackground1,
                label = "heroBg",
            )
            val heroBorder by animateColorAsState(
                if (isConnected) colors.connectedCardBorder else colors.neutralStroke2,
                label = "heroBorder",
            )

            FluentCard(
                cornerRadius = 14.dp,
                backgroundColor = heroBg,
                borderColor = heroBorder,
                contentPadding = PaddingValues(18.dp),
            ) {
                // Header row: V2Camel title + Status Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("V2Camel", style = typo.title2, color = colors.neutralForeground1)
                        Text(
                            text = state.selectedProfile?.displayTitle() ?: "No config selected",
                            style = typo.caption1,
                            color = colors.neutralForeground3,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FluentPill(
                        text = statusText,
                        backgroundColor = statusBg,
                        textColor = statusColor,
                        dotColor = statusColor,
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Centered 3-State Animated Camel Mascot (Sitting / Standing / Walking)
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CamelMascot(state = state.connectionState)
                }

                // Active protocol / routing info strip
                state.selectedProfile?.let { active ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FluentPill(
                            text = active.configType.displayName,
                            backgroundColor = colors.brandTintBackground,
                            textColor = colors.brandForeground1,
                        )
                        Spacer(Modifier.width(6.dp))
                        FluentPill(
                            text = active.transportBadge(),
                            backgroundColor = colors.neutralBackground3,
                            textColor = colors.neutralForeground2,
                        )
                        if (isConnected && state.telemetry.activeNetworkLabel.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            FluentPill(
                                text = state.telemetry.activeNetworkLabel,
                                backgroundColor = colors.neutralBackground3,
                                textColor = colors.neutralForeground2,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                } ?: Spacer(Modifier.height(10.dp))

                // Primary Connect / Disconnect CTA
                val ctaColor = when (state.connectionState) {
                    ConnectionState.CONNECTED -> colors.statusDangerFg
                    ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> colors.statusWarningFg
                    ConnectionState.DISCONNECTED -> colors.brandBackground1
                }
                val ctaLabel = when (state.connectionState) {
                    ConnectionState.CONNECTED -> "Disconnect"
                    ConnectionState.CONNECTING -> "Cancel Connection"
                    ConnectionState.DISCONNECTING -> "Disconnecting…"
                    ConnectionState.DISCONNECTED -> "Connect"
                }

                FluentPrimaryButton(
                    text = ctaLabel,
                    onClick = onToggleConnect,
                    enabled = state.connectionState != ConnectionState.DISCONNECTING,
                    containerColor = ctaColor,
                    icon = Icons.Rounded.PowerSettingsNew,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // ---- 2. Current IP & Location Card ----
        item(key = "ip_card") {
            FluentCard(cornerRadius = 10.dp, contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.brandTintBackground),
                        contentAlignment = Alignment.Center,
                    ) {
                        val flag = state.exitEndpoint?.countryCode?.takeIf { it.isNotBlank() }
                            ?.let { FormatUtil.countryCodeToFlag(it) }
                        if (flag != null) {
                            Text(flag, style = typo.title2)
                        } else {
                            Icon(Icons.Rounded.Public, contentDescription = null, tint = colors.brandForeground1)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.exitEndpoint?.ipAddress?.ifBlank { "Checking IP…" } ?: "Tap refresh to check IP",
                            style = typo.numericLarge,
                            color = colors.neutralForeground1,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val loc = state.exitEndpoint?.locationLabel().orEmpty()
                        val isp = state.exitEndpoint?.isp.orEmpty()
                        Text(
                            text = listOf(loc, isp).filter { it.isNotBlank() }.joinToString(" · ")
                                .ifBlank { if (state.connectionState == ConnectionState.CONNECTED) "Protected Exit" else "Direct Network" },
                            style = typo.caption1,
                            color = colors.neutralForeground3,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (state.activeDelayMs != null && state.connectionState == ConnectionState.CONNECTED) {
                        FluentPingBadge(delayMs = state.activeDelayMs)
                        Spacer(Modifier.width(4.dp))
                    }
                    IconButton(onClick = onRefreshIp, enabled = !state.isCheckingIp) {
                        if (state.isCheckingIp) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.brandForeground1)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh IP", tint = colors.neutralForeground2)
                        }
                    }
                }
            }
        }

        // ---- 3. Live Telemetry & Speed Strip ----
        item(key = "telemetry") {
            FluentCard(
                cornerRadius = 10.dp,
                contentPadding = PaddingValues(14.dp),
                onClick = {
                    val now = System.currentTimeMillis()
                    if (now - lastMonitorTapMs > 2500L) {
                        monitorTapCount = 1
                    } else {
                        monitorTapCount += 1
                    }
                    lastMonitorTapMs = now
                    if (monitorTapCount >= 5) {
                        monitorTapCount = 0
                        onOpenSpeedTest()
                    }
                },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = colors.telemetryDownload, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Live Monitor", style = typo.body1Strong, color = colors.neutralForeground1)
                    }
                    Text(
                        text = "Details & Logs ›",
                        style = typo.caption1Strong,
                        color = colors.brandForeground1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenDiagnostics)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Download", style = typo.caption2, color = colors.neutralForeground3)
                        Text(
                            "↓ ${FormatUtil.formatSpeed(state.telemetry.totalDownBps)}",
                            style = typo.numericLarge,
                            color = colors.telemetryDownload,
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Upload", style = typo.caption2, color = colors.neutralForeground3)
                        Text(
                            "↑ ${FormatUtil.formatSpeed(state.telemetry.totalUpBps)}",
                            style = typo.numericLarge,
                            color = colors.telemetryUpload,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Session", style = typo.caption2, color = colors.neutralForeground3)
                        Text(
                            FormatUtil.formatBytes(state.telemetry.sessionTotalBytes),
                            style = typo.numericLarge,
                            color = colors.neutralForeground1,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                SparklineChart(downloadHistory = state.downloadHistory, uploadHistory = state.uploadHistory)
                Spacer(Modifier.height(8.dp))
                TrafficSplitBar(
                    proxyBytes = state.telemetry.sessionProxyTotalBytes,
                    directBytes = state.telemetry.sessionDirectTotalBytes,
                    blockedBytes = state.telemetry.sessionBlockedBytes,
                )
            }
        }

        // ---- 4. Available Configs & Reachability Header ----
        item(key = "configs_header") {
            FluentSectionHeader(
                title = "Available Configs (${visibleProfiles.size})",
                subtitle = "Tap to select · Ping to check reachability",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FluentSubtleButton(
                            text = if (state.isPinging) "Pinging…" else "Ping",
                            onClick = onPingAll,
                            enabled = !state.isPinging && visibleProfiles.isNotEmpty(),
                            icon = Icons.Rounded.NetworkCheck,
                        )
                        FluentSubtleButton(
                            text = "Fastest",
                            onClick = onPickFastest,
                            enabled = visibleProfiles.isNotEmpty(),
                            icon = Icons.Rounded.Bolt,
                        )
                    }
                },
            )
        }

        if (visibleProfiles.isEmpty()) {
            item(key = "empty_configs") {
                FluentCard(contentPadding = PaddingValues(20.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("No configs added yet", style = typo.subtitle1, color = colors.neutralForeground1)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Paste a VLESS, VMess, Trojan, Shadowsocks, Hysteria2, WireGuard, MASQUE, or subscription link to start.",
                            style = typo.caption1,
                            color = colors.neutralForeground3,
                        )
                        Spacer(Modifier.height(12.dp))
                        FluentPrimaryButton(
                            text = "Import from Clipboard",
                            onClick = onQuickPasteImport,
                            icon = Icons.Rounded.ContentPaste,
                        )
                    }
                }
            }
        } else {
            items(visibleProfiles.take(12), key = { it.id }) { profile ->
                val isSelected = profile.id == state.selectedProfile?.id
                val pingMs = state.pingResults[profile.id]
                HomeConfigRow(
                    profile = profile,
                    isSelected = isSelected,
                    pingMs = pingMs,
                    onClick = { onSelectProfile(profile.id) },
                )
            }
            if (visibleProfiles.size > 12) {
                item(key = "see_all") {
                    FluentSubtleButton(
                        text = "View All ${visibleProfiles.size} Configs",
                        onClick = onOpenAllConfigs,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun HomeConfigRow(
    profile: ProfileItem,
    isSelected: Boolean,
    pingMs: Long?,
    onClick: () -> Unit,
) {
    val colors = FluentTheme.colors
    val typo = FluentTheme.typography
    val border = if (isSelected) colors.brandBackground1 else colors.neutralStroke2
    val bg = if (isSelected) colors.brandTintBackground.copy(alpha = if (colors.isDark) 0.55f else 0.7f) else colors.neutralBackground1

    FluentCard(
        cornerRadius = 10.dp,
        backgroundColor = bg,
        borderColor = border,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .then(
                        if (isSelected) Modifier.background(colors.brandBackground1)
                        else Modifier.border(1.5.dp, colors.neutralStroke1, CircleShape)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.brandForegroundOnBrand,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.displayTitle(),
                    style = typo.body1Strong,
                    color = colors.neutralForeground1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${profile.configType.displayName} · ${profile.transportBadge()}",
                    style = typo.caption2,
                    color = colors.neutralForeground3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            FluentPingBadge(delayMs = pingMs)
        }
    }
}
