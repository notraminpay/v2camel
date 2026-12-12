package com.v2camel.android

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.v2camel.android.data.model.ConnectionState
import com.v2camel.android.data.model.RunMode
import com.v2camel.android.ui.MainViewModel
import com.v2camel.android.ui.screens.AboutScreen
import com.v2camel.android.ui.screens.ConfigsScreen
import com.v2camel.android.ui.screens.DiagnosticsSheet
import com.v2camel.android.ui.screens.HomeScreen
import com.v2camel.android.ui.screens.QrScannerDialog
import com.v2camel.android.ui.screens.SettingsScreen
import com.v2camel.android.ui.screens.SpeedTestScreen
import com.v2camel.android.ui.theme.FluentTheme
import com.v2camel.android.ui.theme.V2CamelFluentTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsState()
            V2CamelFluentTheme(themePreference = state.themePreference) {
                V2CamelAppShell(
                    viewModel = viewModel,
                    onCopyText = { text, msg ->
                        copyToClipboard(text)
                        viewModel.showMessage(msg)
                    },
                    onReadClipboard = { readFromClipboard() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        viewModel.setUiForeground(true)
    }

    override fun onStop() {
        super.onStop()
        viewModel.setUiForeground(false)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_TEXT)?.let { viewModel.importText(it) }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                val urlParam = uri.getQueryParameter("url")
                if (!urlParam.isNullOrBlank()) {
                    viewModel.importText(urlParam)
                }
            }
        }
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("V2Camel", text))
    }

    private fun readFromClipboard(): String {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
    }
}

private enum class NavTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    CONFIGS("Configs", Icons.Rounded.Dns),
    SETTINGS("Settings", Icons.Rounded.Tune),
    ABOUT("About", Icons.Rounded.Info),
}

@Composable
private fun V2CamelAppShell(
    viewModel: MainViewModel,
    onCopyText: (String, String) -> Unit,
    onReadClipboard: () -> String,
) {
    val state by viewModel.uiState.collectAsState()
    val colors = FluentTheme.colors
    val context = androidx.compose.ui.platform.LocalContext.current

    var currentTab by remember { mutableIntStateOf(0) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showSpeedTest by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Android 13+ notification permission launcher
    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // Android VPN consent launcher
    val vpnPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            viewModel.startVpn()
        } else {
            viewModel.showMessage("VPN permission is required to connect")
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val toggleConnect: () -> Unit = {
        when (state.connectionState) {
            ConnectionState.CONNECTED, ConnectionState.CONNECTING -> viewModel.stopVpn()
            ConnectionState.DISCONNECTED -> {
                if (state.runMode == RunMode.VPN) {
                    val prepare = VpnService.prepare(context)
                    if (prepare != null) {
                        vpnPermLauncher.launch(prepare)
                    } else {
                        viewModel.startVpn()
                    }
                } else {
                    viewModel.startVpn()
                }
            }
            ConnectionState.DISCONNECTING -> {}
        }
    }

    val visibleProfiles = remember(state.profiles, state.selectedSubFilterId) {
        viewModel.filteredProfiles()
    }

    Scaffold(
        containerColor = colors.neutralBackground2,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = colors.neutralBackground1,
                tonalElevation = 0.dp,
            ) {
                NavTab.entries.forEachIndexed { index, tab ->
                    val selected = currentTab == index
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, style = FluentTheme.typography.caption2) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.brandForeground1,
                            selectedTextColor = colors.brandForeground1,
                            indicatorColor = colors.brandTintBackground,
                            unselectedIconColor = colors.neutralForeground3,
                            unselectedTextColor = colors.neutralForeground3,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (showSpeedTest) {
                SpeedTestScreen(onBack = { showSpeedTest = false })
            } else {
                when (NavTab.entries[currentTab]) {
                    NavTab.HOME -> HomeScreen(
                        state = state,
                        visibleProfiles = visibleProfiles,
                        onToggleConnect = toggleConnect,
                        onSelectProfile = { viewModel.selectProfile(it) },
                        onPingAll = { viewModel.pingVisibleConfigs() },
                        onPickFastest = { viewModel.pickFastestConfig() },
                        onRefreshIp = { viewModel.refreshExitIp() },
                        onOpenDiagnostics = { showDiagnostics = true },
                        onOpenSpeedTest = { showSpeedTest = true },
                        onQuickPasteImport = { viewModel.importText(onReadClipboard()) },
                        onOpenAllConfigs = { currentTab = NavTab.CONFIGS.ordinal },
                    )

                    NavTab.CONFIGS -> ConfigsScreen(
                        state = state,
                        visibleProfiles = visibleProfiles,
                        onSelectProfile = { viewModel.selectProfile(it) },
                        onSelectSubFilter = { viewModel.selectSubFilter(it) },
                        onImportClipboard = { viewModel.importText(onReadClipboard()) },
                        onOpenQrScanner = { showQrScanner = true },
                        onAddSubscription = { remarks, url -> viewModel.addAndSyncSubscription(remarks, url) },
                        onSyncSubscriptions = { viewModel.syncAllSubscriptions() },
                        onDeleteSubscription = { viewModel.deleteSubscription(it) },
                        onSaveProfile = { viewModel.saveProfile(it) },
                        onDeleteProfile = { viewModel.deleteProfile(it) },
                        onCopyProfileUri = { uri -> onCopyText(uri, "Copied config URI") },
                        onPingAll = { viewModel.pingVisibleConfigs() },
                        onSortByPing = { viewModel.sortProfilesByPing() },
                        onRemoveDuplicates = { viewModel.removeDuplicateProfiles() },
                        onRemoveUnreachable = { viewModel.removeUnreachableProfiles() },
                    )

                    NavTab.SETTINGS -> SettingsScreen(
                        state = state,
                        onUpdateTheme = { viewModel.updateTheme(it) },
                        onUpdateRoutingPreset = { viewModel.updateRoutingPreset(it) },
                        onSaveRoutingRules = { viewModel.saveRoutingRules(it) },
                        onUpdatePerApp = { en, bypass, pkgs -> viewModel.updatePerApp(en, bypass, pkgs) },
                        onUpdateSettings = { block -> viewModel.updateSettings(block) },
                    )

                    NavTab.ABOUT -> AboutScreen(
                        state = state,
                        onOpenSpeedTest = { showSpeedTest = true },
                        onCopyDiagnostics = { summary -> onCopyText(summary, "Diagnostic summary copied") },
                    )
                }
            }
        }
    }

    if (showDiagnostics) {
        DiagnosticsSheet(
            state = state,
            onDismiss = { showDiagnostics = false },
            onClearLogs = { viewModel.clearLogs() },
            onCopyLogs = { logs -> onCopyText(logs, "Copied logs (secrets redacted)") },
        )
    }

    if (showQrScanner) {
        QrScannerDialog(
            onResult = { scanned ->
                showQrScanner = false
                viewModel.importText(scanned)
            },
            onDismiss = { showQrScanner = false },
        )
    }
}
