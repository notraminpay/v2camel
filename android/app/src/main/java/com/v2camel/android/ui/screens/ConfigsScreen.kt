package com.v2camel.android.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.v2camel.android.AppConfig
import com.v2camel.android.core.parser.UriParser
import com.v2camel.android.data.model.ConfigType
import com.v2camel.android.data.model.NetworkType
import com.v2camel.android.data.model.ProfileItem
import com.v2camel.android.data.model.SubscriptionItem
import com.v2camel.android.ui.V2CamelUiState
import com.v2camel.android.ui.components.FluentCard
import com.v2camel.android.ui.components.FluentExpander
import com.v2camel.android.ui.components.FluentPill
import com.v2camel.android.ui.components.FluentPingBadge
import com.v2camel.android.ui.components.FluentPrimaryButton
import com.v2camel.android.ui.components.FluentSubtleButton
import com.v2camel.android.ui.theme.FluentTheme
import com.v2camel.android.util.FormatUtil
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConfigsScreen(
    state: V2CamelUiState,
    visibleProfiles: List<ProfileItem>,
    onSelectProfile: (String) -> Unit,
    onSelectSubFilter: (String) -> Unit,
    onImportClipboard: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onAddSubscription: (remarks: String, url: String) -> Unit,
    onSyncSubscriptions: () -> Unit,
    onDeleteSubscription: (String) -> Unit,
    onSaveProfile: (ProfileItem) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onCopyProfileUri: (String) -> Unit,
    onPingAll: () -> Unit,
    onSortByPing: () -> Unit,
    onRemoveDuplicates: () -> Unit,
    onRemoveUnreachable: () -> Unit,
) {
    val colors = FluentTheme.colors
    val typo = FluentTheme.typography

    var searchQuery by remember { mutableStateOf("") }
    var showAddSubDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<ProfileItem?>(null) }

    val filtered = remember(visibleProfiles, searchQuery) {
        if (searchQuery.isBlank()) visibleProfiles
        else visibleProfiles.filter {
            it.displayTitle().contains(searchQuery, ignoreCase = true) ||
                it.server.contains(searchQuery, ignoreCase = true) ||
                it.configType.displayName.contains(searchQuery, ignoreCase = true)
        }
    }

    val activeSub = state.subscriptions.firstOrNull { it.id == state.selectedSubFilterId }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.neutralBackground2),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header + Quick Import Toolbar
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Configs", style = typo.title1, color = colors.neutralForeground1)
                    Text("${state.profiles.size} total · ${filtered.size} shown", style = typo.caption1, color = colors.neutralForeground3)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onImportClipboard) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste Import", tint = colors.brandForeground1)
                    }
                    IconButton(onClick = onOpenQrScanner) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan QR", tint = colors.brandForeground1)
                    }
                    IconButton(onClick = { showAddSubDialog = true }) {
                        Icon(Icons.Rounded.RssFeed, contentDescription = "Add Subscription", tint = colors.brandForeground1)
                    }
                    IconButton(onClick = { editingProfile = ProfileItem(configType = ConfigType.VLESS, remarks = "New Server") }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add Manual", tint = colors.brandForeground1)
                    }
                }
            }
        }

        // Subscription Group Chips
        item(key = "sub_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SubChip(
                    label = "All (${state.profiles.size})",
                    selected = state.selectedSubFilterId.isBlank(),
                    onClick = { onSelectSubFilter("") },
                )
                state.subscriptions.forEach { sub ->
                    val count = state.profiles.count {
                        (it.subscriptionId.ifBlank { AppConfig.DEFAULT_SUBSCRIPTION_ID }) == sub.id
                    }
                    SubChip(
                        label = "${sub.remarks} ($count)",
                        selected = state.selectedSubFilterId == sub.id,
                        onClick = { onSelectSubFilter(sub.id) },
                    )
                }
            }
        }

        // Active Subscription Quota Card (if a URL subscription is selected)
        if (activeSub != null && activeSub.url.isNotBlank()) {
            item(key = "sub_quota") {
                SubscriptionQuotaCard(
                    sub = activeSub,
                    isUpdating = state.isUpdatingSub,
                    onSync = onSyncSubscriptions,
                    onDelete = { onDeleteSubscription(activeSub.id) },
                )
            }
        }

        // Search & Maintenance Bar
        item(key = "search_tools") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search by name, host, or protocol…", style = typo.body1) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FluentSubtleButton(
                        text = if (state.isPinging) "Pinging…" else "Ping All",
                        onClick = onPingAll,
                        enabled = !state.isPinging,
                        icon = Icons.Rounded.NetworkCheck,
                    )
                    FluentSubtleButton(text = "Sort Ping", onClick = onSortByPing, icon = Icons.Rounded.Sort)
                    FluentSubtleButton(
                        text = if (state.isUpdatingSub) "Syncing…" else "Sync Subs",
                        onClick = onSyncSubscriptions,
                        enabled = !state.isUpdatingSub,
                        icon = Icons.Rounded.Sync,
                    )
                    FluentSubtleButton(text = "Clean Dead", onClick = onRemoveUnreachable, icon = Icons.Rounded.CleaningServices)
                    FluentSubtleButton(text = "Dedup", onClick = onRemoveDuplicates)
                }
            }
        }

        // Config Items
        if (filtered.isEmpty()) {
            item(key = "empty") {
                FluentCard(contentPadding = PaddingValues(20.dp)) {
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No matching configs", style = typo.subtitle1, color = colors.neutralForeground1)
                        Spacer(Modifier.height(4.dp))
                        Text("Tap Paste, QR, or + above to add configs.", style = typo.caption1, color = colors.neutralForeground3)
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { profile ->
                val isSelected = profile.id == state.selectedProfile?.id
                ConfigFullRow(
                    profile = profile,
                    isSelected = isSelected,
                    pingMs = state.pingResults[profile.id],
                    onSelect = { onSelectProfile(profile.id) },
                    onEdit = { editingProfile = profile },
                    onCopy = { onCopyProfileUri(UriParser.toUri(profile)) },
                    onDelete = { onDeleteProfile(profile.id) },
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddSubDialog) {
        AddSubscriptionDialog(
            onDismiss = { showAddSubDialog = false },
            onConfirm = { remarks, url ->
                showAddSubDialog = false
                onAddSubscription(remarks, url)
            },
        )
    }

    editingProfile?.let { profile ->
        ProfileEditorDialog(
            initial = profile,
            onDismiss = { editingProfile = null },
            onSave = { updated ->
                editingProfile = null
                onSaveProfile(updated)
            },
        )
    }
}

@Composable
private fun SubChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = FluentTheme.colors
    FluentPill(
        text = label,
        backgroundColor = if (selected) colors.brandBackground1 else colors.neutralBackground1,
        textColor = if (selected) colors.brandForegroundOnBrand else colors.neutralForeground2,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    )
}

@Composable
private fun SubscriptionQuotaCard(
    sub: SubscriptionItem,
    isUpdating: Boolean,
    onSync: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = FluentTheme.colors
    val typo = FluentTheme.typography
    FluentCard(contentPadding = PaddingValues(14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(sub.usageInfo?.title ?: sub.remarks, style = typo.body1Strong, color = colors.neutralForeground1)
                Text(sub.url, style = typo.caption2, color = colors.neutralForeground3, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row {
                IconButton(onClick = onSync, enabled = !isUpdating) {
                    Icon(Icons.Rounded.Sync, contentDescription = "Sync", tint = colors.brandForeground1)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = colors.statusDangerFg)
                }
            }
        }
        sub.usageInfo?.let { info ->
            if (info.totalBytes > 0L) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { info.usageFraction },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                    color = colors.brandBackground1,
                    trackColor = colors.neutralBackground3,
                )
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${FormatUtil.formatBytes(info.usedBytes)} / ${FormatUtil.formatBytes(info.totalBytes)}",
                        style = typo.numericSmall,
                        color = colors.neutralForeground2,
                    )
                    if (info.expireUnixSeconds > 0L) {
                        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                        Text(
                            "Expires ${fmt.format(Date(info.expireUnixSeconds * 1000L))}",
                            style = typo.caption2,
                            color = colors.neutralForeground3,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfigFullRow(
    profile: ProfileItem,
    isSelected: Boolean,
    pingMs: Long?,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = FluentTheme.colors
    val typo = FluentTheme.typography
    FluentCard(
        cornerRadius = 10.dp,
        backgroundColor = if (isSelected) colors.brandTintBackground.copy(alpha = if (colors.isDark) 0.5f else 0.7f) else colors.neutralBackground1,
        borderColor = if (isSelected) colors.brandBackground1 else colors.neutralStroke2,
        contentPadding = PaddingValues(12.dp),
        onClick = onSelect,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    profile.displayTitle(),
                    style = typo.body1Strong,
                    color = colors.neutralForeground1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FluentPill(
                        text = profile.configType.displayName,
                        backgroundColor = colors.brandTintBackground,
                        textColor = colors.brandForeground1,
                    )
                    Text(
                        "${profile.transportBadge()} · ${profile.server}:${profile.serverPort}",
                        style = typo.caption2,
                        color = colors.neutralForeground3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            FluentPingBadge(delayMs = pingMs)
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy URI", modifier = Modifier.size(17.dp), tint = colors.neutralForeground2)
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(17.dp), tint = colors.neutralForeground2)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(17.dp), tint = colors.statusDangerFg)
            }
        }
    }
}

@Composable
private fun AddSubscriptionDialog(
    onDismiss: () -> Unit,
    onConfirm: (remarks: String, url: String) -> Unit,
) {
    var remarks by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Subscription") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = remarks, onValueChange = { remarks = it }, label = { Text("Name (optional)") }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Subscription URL (https://…)") }, singleLine = true)
            }
        },
        confirmButton = {
            FluentPrimaryButton(
                text = "Add & Sync",
                enabled = url.trim().startsWith("http"),
                onClick = { onConfirm(remarks, url) },
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ProfileEditorDialog(
    initial: ProfileItem,
    onDismiss: () -> Unit,
    onSave: (ProfileItem) -> Unit,
) {
    var configType by remember { mutableStateOf(initial.configType) }
    var remarks by remember { mutableStateOf(initial.remarks) }
    var server by remember { mutableStateOf(initial.server) }
    var port by remember { mutableStateOf(initial.serverPort.toString()) }
    var password by remember { mutableStateOf(initial.password) }
    var network by remember { mutableStateOf(initial.network) }
    var security by remember { mutableStateOf(initial.security.orEmpty()) }
    var sni by remember { mutableStateOf(initial.sni.orEmpty()) }
    var flow by remember { mutableStateOf(initial.flow.orEmpty()) }
    var host by remember { mutableStateOf(initial.host.orEmpty()) }
    var path by remember { mutableStateOf(initial.path.orEmpty()) }
    var pbk by remember { mutableStateOf(initial.publicKey.orEmpty()) }
    var sid by remember { mutableStateOf(initial.shortId.orEmpty()) }
    var fp by remember { mutableStateOf(initial.fingerPrint.orEmpty()) }
    var finalMask by remember { mutableStateOf(initial.finalMask.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${configType.displayName} Config") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Protocol selector chips
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(ConfigType.VLESS, ConfigType.VMESS, ConfigType.TROJAN, ConfigType.SHADOWSOCKS, ConfigType.HYSTERIA2, ConfigType.WIREGUARD).forEach { t ->
                        SubChip(label = t.displayName, selected = configType == t, onClick = { configType = t })
                    }
                }
                OutlinedTextField(value = remarks, onValueChange = { remarks = it }, label = { Text("Remarks") }, singleLine = true)
                OutlinedTextField(value = server, onValueChange = { server = it }, label = { Text("Server Address / Host") }, singleLine = true)
                OutlinedTextField(value = port, onValueChange = { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true)
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("UUID / Password") }, singleLine = true)
                OutlinedTextField(value = sni, onValueChange = { sni = it }, label = { Text("SNI (optional)") }, singleLine = true)

                FluentExpander(title = "Professional / Transport & Security", subtitle = "Network, REALITY, Flow, FinalMask") {
                    OutlinedTextField(value = network, onValueChange = { network = it }, label = { Text("Transport (tcp, xhttp, ws, grpc, kcp, hysteria)") }, singleLine = true)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = security, onValueChange = { security = it }, label = { Text("Security (tls, reality, none)") }, singleLine = true)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = flow, onValueChange = { flow = it }, label = { Text("Flow (e.g. xtls-rprx-vision)") }, singleLine = true)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host / Authority") }, singleLine = true)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = path, onValueChange = { path = it }, label = { Text("Path / ServiceName") }, singleLine = true)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = pbk, onValueChange = { pbk = it }, label = { Text("REALITY PublicKey / WG PublicKey") }, singleLine = true)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = sid, onValueChange = { sid = it }, label = { Text("REALITY ShortId (sid)") }, singleLine = true)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = fp, onValueChange = { fp = it }, label = { Text("uTLS Fingerprint (chrome, firefox, safari…)") }, singleLine = true)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = finalMask, onValueChange = { finalMask = it }, label = { Text("FinalMask JSON (optional)") })
                }
            }
        },
        confirmButton = {
            FluentPrimaryButton(
                text = "Save",
                enabled = server.isNotBlank() && (port.toIntOrNull() ?: 0) in 1..65535,
                onClick = {
                    onSave(
                        initial.copy(
                            configType = configType,
                            remarks = remarks.trim().ifBlank { "$server:$port" },
                            server = server.trim(),
                            serverPort = port.toIntOrNull() ?: 443,
                            password = password.trim(),
                            network = NetworkType.fromWire(network).wireValue,
                            security = security.trim().lowercase().takeIf { it == "tls" || it == "reality" },
                            sni = sni.trim().ifBlank { null },
                            flow = flow.trim().ifBlank { null },
                            host = host.trim().ifBlank { null },
                            path = path.trim().ifBlank { null },
                            publicKey = pbk.trim().ifBlank { null },
                            shortId = sid.trim().ifBlank { null },
                            fingerPrint = fp.trim().ifBlank { null },
                            finalMask = finalMask.trim().ifBlank { null },
                        )
                    )
                },
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
