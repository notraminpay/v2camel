package com.v2camel.android.ui.screens

import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.v2camel.android.data.model.RoutingPreset
import com.v2camel.android.data.model.RulesetItem
import com.v2camel.android.data.model.RunMode
import com.v2camel.android.data.model.ThemePreference
import com.v2camel.android.data.storage.StorageManager
import com.v2camel.android.ui.V2CamelUiState
import com.v2camel.android.ui.components.FluentCard
import com.v2camel.android.ui.components.FluentExpander
import com.v2camel.android.ui.components.FluentPill
import com.v2camel.android.ui.components.FluentPrimaryButton
import com.v2camel.android.ui.components.FluentSectionHeader
import com.v2camel.android.ui.components.FluentSubtleButton
import com.v2camel.android.ui.components.FluentSwitchRow
import com.v2camel.android.ui.theme.FluentTheme

@Composable
fun SettingsScreen(
    state: V2CamelUiState,
    onUpdateTheme: (ThemePreference) -> Unit,
    onUpdateRoutingPreset: (RoutingPreset) -> Unit,
    onSaveRoutingRules: (List<RulesetItem>) -> Unit,
    onUpdatePerApp: (enabled: Boolean, bypassMode: Boolean, packages: Set<String>) -> Unit,
    onUpdateSettings: (StorageManager.() -> Unit) -> Unit,
) {
    val colors = FluentTheme.colors
    val typo = FluentTheme.typography

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Usual, 1 = Professional
    var showPerAppDialog by remember { mutableStateOf(false) }
    var showCustomRulesDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.neutralBackground2),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Column {
                Text("Settings", style = typo.title1, color = colors.neutralForeground1)
                Text("Switch between Usual and Professional controls", style = typo.caption1, color = colors.neutralForeground3)
            }
        }

        // Fluent Segmented Selector: Usual vs Professional
        item(key = "mode_selector") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.neutralBackground3)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("Usual Settings", "Professional").forEachIndexed { idx, label ->
                    val active = selectedTab == idx
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) colors.neutralBackground1 else colors.neutralBackground3)
                            .clickable { selectedTab = idx }
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = label,
                            style = typo.body1Strong,
                            color = if (active) colors.brandForeground1 else colors.neutralForeground2,
                        )
                    }
                }
            }
        }

        if (selectedTab == 0) {
            // ================= USUAL SETTINGS =================
            item(key = "appearance") {
                FluentCard(contentPadding = PaddingValues(14.dp)) {
                    FluentSectionHeader("Appearance", "Fluent Design 2 Light, Dark & Shotori desert themes")
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemePreference.entries.forEach { pref ->
                            val sel = state.themePreference == pref
                            FluentPill(
                                text = pref.label,
                                backgroundColor = if (sel) colors.brandBackground1 else colors.neutralBackground3,
                                textColor = if (sel) colors.brandForegroundOnBrand else colors.neutralForeground2,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onUpdateTheme(pref) },
                            )
                        }
                    }
                }
            }

            item(key = "routing_preset") {
                FluentCard(contentPadding = PaddingValues(14.dp)) {
                    FluentSectionHeader("Routing Mode", "Choose how traffic is split between Proxy and Direct")
                    Spacer(Modifier.height(8.dp))
                    RoutingPreset.entries.forEach { preset ->
                        val sel = state.routingPreset == preset
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) colors.brandTintBackground else colors.neutralBackground1)
                                .clickable { onUpdateRoutingPreset(preset) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(preset.label, style = typo.body1Strong, color = if (sel) colors.brandForeground1 else colors.neutralForeground1)
                                Text(preset.subtitle, style = typo.caption1, color = colors.neutralForeground3)
                            }
                            if (sel) {
                                FluentPill("Active", colors.brandBackground1, colors.brandForegroundOnBrand)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    FluentSubtleButton(
                        text = "Edit Routing Rules (${state.routingRules.size})",
                        onClick = { showCustomRulesDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "per_app") {
                FluentCard(contentPadding = PaddingValues(14.dp)) {
                    FluentSwitchRow(
                        title = "Per-App Proxy (Split Tunneling)",
                        subtitle = if (state.perAppEnabled) {
                            "${if (state.perAppBypassMode) "Bypassing" else "Proxying only"} ${state.perAppPackages.size} app(s)"
                        } else "Tunnel all apps by default",
                        checked = state.perAppEnabled,
                        onCheckedChange = { onUpdatePerApp(it, state.perAppBypassMode, state.perAppPackages) },
                    )
                    if (state.perAppEnabled) {
                        FluentSwitchRow(
                            title = "Bypass Mode",
                            subtitle = if (state.perAppBypassMode) "Selected apps connect directly (recommended for banking)" else "Only selected apps use the VPN",
                            checked = state.perAppBypassMode,
                            onCheckedChange = { onUpdatePerApp(state.perAppEnabled, it, state.perAppPackages) },
                        )
                        Spacer(Modifier.height(6.dp))
                        FluentSubtleButton(
                            text = "Select Apps (${state.perAppPackages.size} chosen)",
                            onClick = { showPerAppDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item(key = "convenience") {
                FluentCard(contentPadding = PaddingValues(14.dp)) {
                    FluentSectionHeader("Convenience & Automation")
                    FluentSwitchRow(
                        title = "Auto-Start on Device Boot",
                        subtitle = "Reconnect automatically after phone restarts",
                        checked = state.autoStartOnBoot,
                        onCheckedChange = { v -> onUpdateSettings { setAutoStartOnBoot(v) } },
                    )
                    FluentSwitchRow(
                        title = "Auto-Ping After Subscription Sync",
                        subtitle = "Check reachability right after updating subscriptions",
                        checked = state.autoTestAfterSub,
                        onCheckedChange = { v -> onUpdateSettings { setAutoTestAfterSub(v) } },
                    )
                    FluentSwitchRow(
                        title = "Auto-Sort by Ping",
                        subtitle = "Put fastest reachable configs at the top after ping",
                        checked = state.autoSortAfterPing,
                        onCheckedChange = { v -> onUpdateSettings { setAutoSortAfterPing(v) } },
                    )
                }
            }
        } else {
            // ================= PROFESSIONAL SETTINGS =================
            item(key = "pro_core") {
                FluentCard(contentPadding = PaddingValues(14.dp)) {
                    FluentSectionHeader("Core & Tunnel Engine", "Low-level VPN, TUN, and local proxy behavior")
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RunMode.entries.forEach { mode ->
                            val sel = state.runMode == mode
                            FluentPill(
                                text = mode.label,
                                backgroundColor = if (sel) colors.brandBackground1 else colors.neutralBackground3,
                                textColor = if (sel) colors.brandForegroundOnBrand else colors.neutralForeground2,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onUpdateSettings { setRunMode(mode) } },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FluentSwitchRow(
                        title = "Use hev-socks5-tunnel (JNI)",
                        subtitle = if (state.hevAvailable) "C/lwIP TUN engine for ultra-low Go heap" else "Using Xray Native TUN (libhev-socks5-tunnel.so not bundled)",
                        checked = state.useHevTun && state.hevAvailable,
                        onCheckedChange = { v -> if (state.hevAvailable) onUpdateSettings { setUseHevTun(v) } },
                    )
                    FluentSwitchRow(
                        title = "Bypass Private LAN Routes",
                        subtitle = "Keep 192.168.x.x / 10.x.x.x outside VPN interface",
                        checked = state.bypassLan,
                        onCheckedChange = { v -> onUpdateSettings { setBypassLan(v) } },
                    )
                    FluentSwitchRow(
                        title = "Enable IPv6 Tunneling",
                        subtitle = "Assign IPv6 address & routes to VPN interface",
                        checked = state.ipv6Enabled,
                        onCheckedChange = { v -> onUpdateSettings { setIpv6Enabled(v) } },
                    )
                    FluentSwitchRow(
                        title = "Prefer IPv6 (Happy Eyeballs)",
                        subtitle = "Prioritize IPv6 in dual-stack direct connections",
                        checked = state.preferIpv6,
                        onCheckedChange = { v -> onUpdateSettings { setPreferIpv6(v) } },
                    )
                    FluentSwitchRow(
                        title = "Traffic Sniffing (HTTP / TLS / QUIC)",
                        subtitle = "Recover domain names from IP packets for accurate routing",
                        checked = state.sniffingEnabled,
                        onCheckedChange = { v -> onUpdateSettings { setSniffingEnabled(v) } },
                    )
                    FluentSwitchRow(
                        title = "Route-Only Sniffing",
                        subtitle = "Use sniffed domain strictly for routing decisions",
                        checked = state.routeOnly,
                        onCheckedChange = { v -> onUpdateSettings { setRouteOnly(v) } },
                    )
                    FluentSwitchRow(
                        title = "Allow LAN Proxy Sharing",
                        subtitle = "Bind local SOCKS5 (${state.socksPort}) to 0.0.0.0",
                        checked = state.proxySharing,
                        onCheckedChange = { v -> onUpdateSettings { setProxySharingEnabled(v) } },
                    )
                }
            }

            item(key = "pro_dns") {
                FluentExpander(title = "DNS & FakeDNS Configuration", subtitle = "Remote DoH, Domestic DNS, Region Validation", initiallyExpanded = true) {
                    var remoteDns by remember(state.remoteDns) { mutableStateOf(state.remoteDns) }
                    var domesticDns by remember(state.domesticDns) { mutableStateOf(state.domesticDns) }
                    var vpnDns by remember(state.vpnDns) { mutableStateOf(state.vpnDns) }

                    FluentSwitchRow(
                        title = "Local DNS Hijack (Port 53 → Core)",
                        subtitle = "Prevents ISP DNS leaks by routing queries inside Xray",
                        checked = state.localDnsEnabled,
                        onCheckedChange = { v -> onUpdateSettings { setLocalDnsEnabled(v) } },
                    )
                    FluentSwitchRow(
                        title = "FakeDNS (198.18.0.0/15)",
                        subtitle = "Instant local fake IP responses for faster domain routing",
                        checked = state.fakeDnsEnabled,
                        onCheckedChange = { v -> onUpdateSettings { setFakeDnsEnabled(v) } },
                    )
                    FluentSwitchRow(
                        title = "Validate Regional DNS (expectIPs)",
                        subtitle = "Reject poisoned domestic DNS replies automatically",
                        checked = state.dnsValidateRegion,
                        onCheckedChange = { v -> onUpdateSettings { setDnsValidateRegion(v) } },
                    )
                    FluentSwitchRow(
                        title = "Serve Stale & Parallel DNS",
                        subtitle = "Faster DNS lookup on flaky mobile networks",
                        checked = state.dnsParallelQuery,
                        onCheckedChange = { v ->
                            onUpdateSettings {
                                setDnsParallelQuery(v)
                                setDnsServeStale(v)
                            }
                        },
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = remoteDns, onValueChange = { remoteDns = it }, label = { Text("Remote DNS (DoH / IP)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = domesticDns, onValueChange = { domesticDns = it }, label = { Text("Domestic Direct DNS") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = vpnDns, onValueChange = { vpnDns = it }, label = { Text("VPN Interface DNS IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    FluentSubtleButton(
                        text = "Apply DNS Settings",
                        onClick = {
                            onUpdateSettings {
                                setRemoteDns(remoteDns)
                                setDomesticDns(domesticDns)
                                setVpnDns(vpnDns)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "pro_anticensor") {
                FluentExpander(title = "Anti-Censorship & Performance", subtitle = "TLS Fragment, Mux.Cool, Domain Strategy, MTU") {
                    var fragLen by remember(state.fragmentLength) { mutableStateOf(state.fragmentLength) }
                    var fragInt by remember(state.fragmentInterval) { mutableStateOf(state.fragmentInterval) }
                    var mtuStr by remember(state.vpnMtu) { mutableStateOf(state.vpnMtu.toString()) }
                    var socksStr by remember(state.socksPort) { mutableStateOf(state.socksPort.toString()) }
                    var pingConc by remember(state.realPingConcurrency) { mutableStateOf(state.realPingConcurrency.toString()) }

                    FluentSwitchRow(
                        title = "Enable TLS/REALITY Fragmentation",
                        subtitle = "Splits ClientHello packets via FinalMask to bypass DPI",
                        checked = state.fragmentEnabled,
                        onCheckedChange = { v -> onUpdateSettings { setFragmentEnabled(v) } },
                    )
                    if (state.fragmentEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = fragLen, onValueChange = { fragLen = it }, label = { Text("Length (e.g. 50-100)") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = fragInt, onValueChange = { fragInt = it }, label = { Text("Delay ms (10-20)") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    FluentSwitchRow(
                        title = "Enable Mux.Cool Multiplexing",
                        subtitle = "Disabled automatically on Vision / XHTTP / Hysteria2",
                        checked = state.muxEnabled,
                        onCheckedChange = { v -> onUpdateSettings { setMuxEnabled(v) } },
                    )
                    FluentSwitchRow(
                        title = "Live Speed & Traffic Counters",
                        subtitle = "Enables Xray stats manager for Home & notification speed",
                        checked = state.speedStatsEnabled,
                        onCheckedChange = { v -> onUpdateSettings { setSpeedStatsEnabled(v) } },
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("Routing Domain Strategy", style = typo.caption1Strong, color = colors.neutralForeground2)
                    Spacer(Modifier.height(4.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("AsIs", "IPIfNonMatch", "IPOnDemand").forEach { ds ->
                            val sel = state.domainStrategy == ds
                            FluentPill(
                                text = ds,
                                backgroundColor = if (sel) colors.brandBackground1 else colors.neutralBackground3,
                                textColor = if (sel) colors.brandForegroundOnBrand else colors.neutralForeground2,
                                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                    onUpdateSettings { setDomainStrategy(ds) }
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = mtuStr, onValueChange = { mtuStr = it.filter(Char::isDigit) }, label = { Text("VPN MTU") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = socksStr, onValueChange = { socksStr = it.filter(Char::isDigit) }, label = { Text("SOCKS Port") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = pingConc, onValueChange = { pingConc = it.filter(Char::isDigit) }, label = { Text("Ping Threads") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    FluentSubtleButton(
                        text = "Apply Advanced Parameters",
                        onClick = {
                            onUpdateSettings {
                                setFragmentLength(fragLen)
                                setFragmentInterval(fragInt)
                                mtuStr.toIntOrNull()?.let { setVpnMtu(it) }
                                socksStr.toIntOrNull()?.let { setSocksPort(it) }
                                pingConc.toIntOrNull()?.let { setRealPingConcurrency(it) }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showPerAppDialog) {
        PerAppPickerDialog(
            selectedPackages = state.perAppPackages,
            onDismiss = { showPerAppDialog = false },
            onSave = { pkgs ->
                showPerAppDialog = false
                onUpdatePerApp(state.perAppEnabled, state.perAppBypassMode, pkgs)
            },
        )
    }

    if (showCustomRulesDialog) {
        CustomRoutingRulesDialog(
            rules = state.routingRules,
            onDismiss = { showCustomRulesDialog = false },
            onSave = { updated ->
                showCustomRulesDialog = false
                onSaveRoutingRules(updated)
            },
        )
    }
}

@Composable
private fun PerAppPickerDialog(
    selectedPackages: Set<String>,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(selectedPackages) }
    val installedApps = remember {
        val pm = context.packageManager
        pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .map { it.packageName to (pm.getApplicationLabel(it)?.toString() ?: it.packageName) }
            .sortedBy { it.second.lowercase() }
    }
    val visible = remember(query, installedApps) {
        if (query.isBlank()) installedApps
        else installedApps.filter {
            it.second.contains(query, ignoreCase = true) || it.first.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Per-App Proxy (${chosen.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = query, onValueChange = { query = it }, placeholder = { Text("Search apps…") }, singleLine = true)
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(visible, key = { it.first }) { (pkg, label) ->
                        val checked = pkg in chosen
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { chosen = if (checked) chosen - pkg else chosen + pkg }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { c -> chosen = if (c) chosen + pkg else chosen - pkg })
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text(label, style = FluentTheme.typography.body1Strong)
                                Text(pkg, style = FluentTheme.typography.caption2, color = FluentTheme.colors.neutralForeground3)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { FluentPrimaryButton("Save", onClick = { onSave(chosen) }) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CustomRoutingRulesDialog(
    rules: List<RulesetItem>,
    onDismiss: () -> Unit,
    onSave: (List<RulesetItem>) -> Unit,
) {
    var list by remember { mutableStateOf(rules) }
    var newDomain by remember { mutableStateOf("") }
    var newTag by remember { mutableStateOf("direct") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Routing Rules (${list.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newDomain,
                        onValueChange = { newDomain = it },
                        placeholder = { Text("domain:example.com or geosite:ir") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("direct", "proxy", "block").forEach { tag ->
                        val sel = newTag == tag
                        FluentPill(
                            text = tag.uppercase(),
                            backgroundColor = if (sel) FluentTheme.colors.brandBackground1 else FluentTheme.colors.neutralBackground3,
                            textColor = if (sel) FluentTheme.colors.brandForegroundOnBrand else FluentTheme.colors.neutralForeground2,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { newTag = tag },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        enabled = newDomain.isNotBlank(),
                        onClick = {
                            val d = newDomain.trim()
                            list = listOf(
                                RulesetItem(
                                    remarks = "$newTag: $d",
                                    outboundTag = newTag,
                                    domain = listOf(d),
                                )
                            ) + list
                            newDomain = ""
                        }
                    ) { Text("+ Add") }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(list, key = { it.id }) { rule ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = rule.enabled,
                                onCheckedChange = { c ->
                                    list = list.map { if (it.id == rule.id) it.copy(enabled = c) else it }
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.remarks.ifBlank { rule.outboundTag }, style = FluentTheme.typography.body1Strong)
                                val summary = (rule.domain + rule.ip + listOfNotNull(rule.port?.let { "port:$it" })).joinToString(", ")
                                Text("${rule.outboundTag.uppercase()} · $summary", style = FluentTheme.typography.caption2, color = FluentTheme.colors.neutralForeground3)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { FluentPrimaryButton("Save Rules", onClick = { onSave(list) }) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
