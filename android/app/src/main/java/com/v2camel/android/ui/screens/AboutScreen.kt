package com.v2camel.android.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.v2camel.android.BuildConfig
import com.v2camel.android.ui.V2CamelUiState
import com.v2camel.android.ui.components.CamelMascot
import com.v2camel.android.ui.components.FluentCard
import com.v2camel.android.ui.components.FluentPill
import com.v2camel.android.ui.components.FluentPrimaryButton
import com.v2camel.android.ui.components.FluentSectionHeader
import com.v2camel.android.ui.components.FluentSubtleButton
import com.v2camel.android.ui.theme.FluentTheme

@Composable
fun AboutScreen(
    state: V2CamelUiState,
    onOpenSpeedTest: () -> Unit,
    onCopyDiagnostics: (String) -> Unit,
) {
    val colors = FluentTheme.colors
    val typo = FluentTheme.typography

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.neutralBackground2),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "brand") {
            FluentCard(cornerRadius = 14.dp, contentPadding = PaddingValues(20.dp)) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    CamelMascot(state = state.connectionState)
                    Spacer(Modifier.height(8.dp))
                    Text("V2Camel", style = typo.display, color = colors.neutralForeground1)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Connecting to a VPN should be like riding a camel. It has its ups and downs, but it's strong and enduring. This camel is designed for rides based on v2ray.",
                        style = typo.body1,
                        color = colors.neutralForeground2,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FluentPill("v${BuildConfig.VERSION_NAME}", colors.brandTintBackground, colors.brandForeground1)
                        FluentPill("100% Native Kotlin", colors.statusSuccessBg, colors.statusSuccessFg)
                    }
                }
            }
        }

        item(key = "tools") {
            FluentCard(contentPadding = PaddingValues(14.dp)) {
                FluentSectionHeader("Network Tools", "Test real-world download, upload, ping & jitter")
                Spacer(Modifier.height(10.dp))
                FluentPrimaryButton(
                    text = "Open Speed Test",
                    icon = Icons.Rounded.Speed,
                    onClick = onOpenSpeedTest,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item(key = "engine_info") {
            FluentCard(contentPadding = PaddingValues(14.dp)) {
                FluentSectionHeader("Runtime & Engine")
                Spacer(Modifier.height(6.dp))
                InfoRow("Core Engine", state.coreVersion.ifBlank { "Xray-core" })
                InfoRow("TUN Mode", if (state.useHevTun && state.hevAvailable) "hev-socks5-tunnel (JNI)" else "Xray Native TUN")
                InfoRow("Device ABI", Build.SUPPORTED_ABIS.firstOrNull() ?: "Unknown")
                InfoRow("Android OS", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                InfoRow("Saved Configs", "${state.profiles.size}")
                Spacer(Modifier.height(10.dp))
                FluentSubtleButton(
                    text = "Copy Diagnostic Summary",
                    icon = Icons.Rounded.ContentCopy,
                    onClick = {
                        val summary = buildString {
                            appendLine("V2Camel v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                            appendLine("Core: ${state.coreVersion}")
                            appendLine("TUN: ${if (state.useHevTun && state.hevAvailable) "HEV JNI" else "Xray Native"}")
                            appendLine("Routing: ${state.routingPreset.label}")
                            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ABI=${Build.SUPPORTED_ABIS.firstOrNull()}")
                        }
                        onCopyDiagnostics(summary)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item(key = "credits") {
            FluentCard(contentPadding = PaddingValues(14.dp)) {
                FluentSectionHeader("Open-Source Foundations", "Built on top of world-class open networking projects")
                Spacer(Modifier.height(6.dp))
                InfoRow("Xray-core", "XTLS/Xray-core (MPL-2.0)")
                InfoRow("AndroidLibXrayLite", "2dust/AndroidLibXrayLite (GPL-3.0)")
                InfoRow("Reference Architecture", "2dust/v2rayNG & v2fly/v2ray-core")
                InfoRow("TUN Stack", "heiher/hev-socks5-tunnel (MIT)")
                InfoRow("Design Language", "Microsoft Fluent Design 2")
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = FluentTheme.typography.caption1, color = FluentTheme.colors.neutralForeground3)
        Text(value, style = FluentTheme.typography.caption1Strong, color = FluentTheme.colors.neutralForeground1)
    }
    Spacer(Modifier.height(6.dp))
}
