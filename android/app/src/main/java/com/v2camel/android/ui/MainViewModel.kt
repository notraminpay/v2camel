package com.v2camel.android.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.v2camel.android.AppConfig
import com.v2camel.android.core.config.RoutingPresets
import com.v2camel.android.core.native.CoreNativeBridge
import com.v2camel.android.core.parser.UriParser
import com.v2camel.android.data.model.ConnectionState
import com.v2camel.android.data.model.ExitEndpointInfo
import com.v2camel.android.data.model.ProfileItem
import com.v2camel.android.data.model.RoutingPreset
import com.v2camel.android.data.model.RulesetItem
import com.v2camel.android.data.model.RunMode
import com.v2camel.android.data.model.SubscriptionItem
import com.v2camel.android.data.model.TelemetrySnapshot
import com.v2camel.android.data.model.ThemePreference
import com.v2camel.android.data.storage.StorageManager
import com.v2camel.android.service.CoreServiceManager
import com.v2camel.android.service.SubscriptionSyncWorker
import com.v2camel.android.service.TProxyService
import com.v2camel.android.telemetry.ExitIpResolver
import com.v2camel.android.telemetry.RealPingEngine
import com.v2camel.android.telemetry.SubscriptionFetcher
import com.v2camel.android.util.FormatUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class V2CamelUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val profiles: List<ProfileItem> = emptyList(),
    val subscriptions: List<SubscriptionItem> = emptyList(),
    val selectedProfileId: String? = null,
    val selectedSubFilterId: String = "", // "" = All
    val pingResults: Map<String, Long> = emptyMap(),
    val isPinging: Boolean = false,
    val isUpdatingSub: Boolean = false,
    val telemetry: TelemetrySnapshot = TelemetrySnapshot(),
    val downloadHistory: List<Long> = List(30) { 0L },
    val uploadHistory: List<Long> = List(30) { 0L },
    val exitEndpoint: ExitEndpointInfo? = null,
    val isCheckingIp: Boolean = false,
    val activeDelayMs: Long? = null,
    val logs: List<String> = emptyList(),
    val snackbarMessage: String? = null,
    val coreVersion: String = "",
    val hevAvailable: Boolean = TProxyService.isAvailable,
    // Settings snapshot
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val routingPreset: RoutingPreset = RoutingPreset.GLOBAL,
    val routingRules: List<RulesetItem> = emptyList(),
    val perAppEnabled: Boolean = false,
    val perAppBypassMode: Boolean = true,
    val perAppPackages: Set<String> = emptySet(),
    val autoStartOnBoot: Boolean = false,
    val autoTestAfterSub: Boolean = true,
    val autoSortAfterPing: Boolean = false,
    val runMode: RunMode = RunMode.VPN,
    val useHevTun: Boolean = false,
    val vpnMtu: Int = AppConfig.DEFAULT_VPN_MTU,
    val ipv6Enabled: Boolean = false,
    val preferIpv6: Boolean = false,
    val bypassLan: Boolean = true,
    val sniffingEnabled: Boolean = true,
    val routeOnly: Boolean = false,
    val localDnsEnabled: Boolean = true,
    val fakeDnsEnabled: Boolean = false,
    val remoteDns: String = AppConfig.DEFAULT_REMOTE_DNS,
    val domesticDns: String = AppConfig.DEFAULT_DOMESTIC_DNS,
    val vpnDns: String = AppConfig.DEFAULT_VPN_DNS,
    val dnsValidateRegion: Boolean = true,
    val dnsServeStale: Boolean = false,
    val dnsParallelQuery: Boolean = false,
    val domainStrategy: String = "IPIfNonMatch",
    val socksPort: Int = AppConfig.DEFAULT_SOCKS_PORT,
    val proxySharing: Boolean = false,
    val muxEnabled: Boolean = false,
    val muxConcurrency: Int = 8,
    val fragmentEnabled: Boolean = false,
    val fragmentPackets: String = "tlshello",
    val fragmentLength: String = "50-100",
    val fragmentInterval: String = "10-20",
    val delayTestUrl: String = AppConfig.DEFAULT_DELAY_TEST_URL,
    val ipApiUrl: String = AppConfig.DEFAULT_IP_API_URL,
    val realPingConcurrency: Int = AppConfig.DEFAULT_REAL_PING_CONCURRENCY,
    val logLevel: String = "warning",
    val speedStatsEnabled: Boolean = true,
) {
    val selectedProfile: ProfileItem?
        get() = profiles.firstOrNull { it.id == selectedProfileId } ?: profiles.firstOrNull()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appCtx: Context get() = getApplication<Application>().applicationContext
    private val _uiState = MutableStateFlow(V2CamelUiState())
    val uiState: StateFlow<V2CamelUiState> = _uiState.asStateFlow()

    private var pingJob: Job? = null
    private var receiverRegistered = false

    private val uiEventReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val key = intent?.getIntExtra(AppConfig.EXTRA_KEY, 0) ?: return
            val payload = intent.getStringExtra(AppConfig.EXTRA_PAYLOAD).orEmpty()
            when (key) {
                AppConfig.EVT_STATE_CHANGED -> {
                    val state = runCatching { ConnectionState.valueOf(payload) }.getOrDefault(ConnectionState.DISCONNECTED)
                    _uiState.update { cur ->
                        if (state == ConnectionState.DISCONNECTED) {
                            cur.copy(
                                connectionState = state,
                                telemetry = TelemetrySnapshot(),
                                downloadHistory = List(30) { 0L },
                                uploadHistory = List(30) { 0L },
                                activeDelayMs = null,
                            )
                        } else {
                            cur.copy(connectionState = state)
                        }
                    }
                    if (state == ConnectionState.DISCONNECTED) {
                        refreshExitIp(viaProxy = false)
                    }
                }
                AppConfig.EVT_START_ERROR -> {
                    showMessage("Connection failed: $payload")
                    appendLog("ERROR: $payload")
                }
                AppConfig.EVT_TELEMETRY -> {
                    val snap = runCatching {
                        StorageManager.json.decodeFromString(TelemetrySnapshot.serializer(), payload)
                    }.getOrNull() ?: return
                    _uiState.update { cur ->
                        val nextDown = (cur.downloadHistory.drop(1) + snap.totalDownBps)
                        val nextUp = (cur.uploadHistory.drop(1) + snap.totalUpBps)
                        cur.copy(telemetry = snap, downloadHistory = nextDown, uploadHistory = nextUp)
                    }
                }
                AppConfig.EVT_ACTIVE_DELAY -> {
                    val ms = payload.toLongOrNull()
                    _uiState.update { it.copy(activeDelayMs = ms) }
                }
                AppConfig.EVT_EXIT_IP -> {
                    val info = runCatching {
                        StorageManager.json.decodeFromString(ExitEndpointInfo.serializer(), payload)
                    }.getOrNull() ?: return
                    _uiState.update { it.copy(exitEndpoint = info, isCheckingIp = false) }
                }
                AppConfig.EVT_LOG_LINE -> appendLog(payload)
            }
        }
    }

    init {
        CoreNativeBridge.initCoreEnv(appCtx)
        reloadFromStorage()
        registerUiReceiver()
        CoreServiceManager.sendDaemonCommand(appCtx, AppConfig.MSG_QUERY_STATE)
        refreshExitIp(viaProxy = false)
    }

    override fun onCleared() {
        if (receiverRegistered) {
            runCatching { appCtx.unregisterReceiver(uiEventReceiver) }
            receiverRegistered = false
        }
        super.onCleared()
    }

    private fun registerUiReceiver() {
        if (receiverRegistered) return
        ContextCompat.registerReceiver(
            appCtx,
            uiEventReceiver,
            IntentFilter(AppConfig.ACTION_UI_EVENT),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }

    fun setUiForeground(foreground: Boolean) {
        CoreServiceManager.sendDaemonCommand(appCtx, AppConfig.MSG_SET_UI_FOREGROUND, foreground.toString())
        if (foreground) {
            CoreServiceManager.sendDaemonCommand(appCtx, AppConfig.MSG_QUERY_STATE)
        }
    }

    fun reloadFromStorage() {
        StorageManager.ensureDefaults()
        _uiState.update { cur ->
            cur.copy(
                profiles = StorageManager.getProfiles(),
                subscriptions = StorageManager.getSubscriptions(),
                selectedProfileId = StorageManager.getSelectedProfileId(),
                selectedSubFilterId = StorageManager.getSelectedSubId(),
                pingResults = StorageManager.getAllPingResults(),
                coreVersion = CoreNativeBridge.getCoreVersion(),
                themePreference = StorageManager.getThemePreference(),
                routingPreset = StorageManager.getRoutingPreset(),
                routingRules = StorageManager.getRoutingRules(),
                perAppEnabled = StorageManager.isPerAppEnabled(),
                perAppBypassMode = StorageManager.isPerAppBypassMode(),
                perAppPackages = StorageManager.getPerAppPackages(),
                autoStartOnBoot = StorageManager.isAutoStartOnBoot(),
                autoTestAfterSub = StorageManager.isAutoTestAfterSub(),
                autoSortAfterPing = StorageManager.isAutoSortAfterPing(),
                runMode = StorageManager.getRunMode(),
                useHevTun = StorageManager.isUseHevTun(),
                vpnMtu = StorageManager.getVpnMtu(),
                ipv6Enabled = StorageManager.isIpv6Enabled(),
                preferIpv6 = StorageManager.isPreferIpv6(),
                bypassLan = StorageManager.isBypassLan(),
                sniffingEnabled = StorageManager.isSniffingEnabled(),
                routeOnly = StorageManager.isRouteOnly(),
                localDnsEnabled = StorageManager.isLocalDnsEnabled(),
                fakeDnsEnabled = StorageManager.isFakeDnsEnabled(),
                remoteDns = StorageManager.getRemoteDns(),
                domesticDns = StorageManager.getDomesticDns(),
                vpnDns = StorageManager.getVpnDns(),
                dnsValidateRegion = StorageManager.isDnsValidateRegion(),
                dnsServeStale = StorageManager.isDnsServeStale(),
                dnsParallelQuery = StorageManager.isDnsParallelQuery(),
                domainStrategy = StorageManager.getDomainStrategy(),
                socksPort = StorageManager.getSocksPort(),
                proxySharing = StorageManager.isProxySharingEnabled(),
                muxEnabled = StorageManager.isMuxEnabled(),
                muxConcurrency = StorageManager.getMuxConcurrency(),
                fragmentEnabled = StorageManager.isFragmentEnabled(),
                fragmentPackets = StorageManager.getFragmentPackets(),
                fragmentLength = StorageManager.getFragmentLength(),
                fragmentInterval = StorageManager.getFragmentInterval(),
                delayTestUrl = StorageManager.getDelayTestUrl(),
                ipApiUrl = StorageManager.getIpApiUrl(),
                realPingConcurrency = StorageManager.getRealPingConcurrency(),
                logLevel = StorageManager.getLogLevel(),
                speedStatsEnabled = StorageManager.isSpeedStatsEnabled(),
            )
        }
    }

    // ---- Connection Actions ----
    fun startVpn() {
        val selected = _uiState.value.selectedProfile
        if (selected == null) {
            showMessage("Add or import a config first")
            return
        }
        StorageManager.setSelectedProfileId(selected.id)
        _uiState.update { it.copy(connectionState = ConnectionState.CONNECTING) }
        CoreServiceManager.startV2CamelService(appCtx)
    }

    fun stopVpn() {
        _uiState.update { it.copy(connectionState = ConnectionState.DISCONNECTING) }
        CoreServiceManager.sendDaemonCommand(appCtx, AppConfig.MSG_STOP_SERVICE)
    }

    fun selectProfile(profileId: String) {
        StorageManager.setSelectedProfileId(profileId)
        _uiState.update { it.copy(selectedProfileId = profileId) }
        if (_uiState.value.connectionState == ConnectionState.CONNECTED) {
            _uiState.update { it.copy(connectionState = ConnectionState.CONNECTING) }
            CoreServiceManager.sendDaemonCommand(appCtx, AppConfig.MSG_RESTART_SERVICE)
        }
    }

    fun selectSubFilter(subId: String) {
        StorageManager.setSelectedSubId(subId)
        _uiState.update { it.copy(selectedSubFilterId = subId) }
    }

    // ---- Ping & IP Actions ----
    fun pingVisibleConfigs(onlyTcp: Boolean = false) {
        val list = filteredProfiles()
        if (list.isEmpty()) {
            showMessage("No configs to ping")
            return
        }
        pingJob?.cancel()
        _uiState.update { it.copy(isPinging = true) }
        pingJob = viewModelScope.launch {
            RealPingEngine.pingAll(appCtx, list, onlyTcp = onlyTcp) { id, delayMs ->
                _uiState.update { cur ->
                    cur.copy(pingResults = cur.pingResults + (id to delayMs))
                }
            }
            if (StorageManager.isAutoSortAfterPing()) {
                sortProfilesByPing()
            }
            _uiState.update { it.copy(isPinging = false) }
            showMessage("Checked ${list.size} config(s)")
        }
    }

    fun pickFastestConfig() {
        val pings = _uiState.value.pingResults
        val best = filteredProfiles()
            .mapNotNull { p -> pings[p.id]?.takeIf { it > 0L }?.let { p to it } }
            .minByOrNull { it.second }
        if (best == null) {
            showMessage("Ping configs first to find the fastest")
            return
        }
        selectProfile(best.first.id)
        showMessage("Selected ${best.first.displayTitle()} (${best.second} ms)")
    }

    fun refreshExitIp(viaProxy: Boolean = _uiState.value.connectionState == ConnectionState.CONNECTED) {
        if (viaProxy) {
            _uiState.update { it.copy(isCheckingIp = true) }
            CoreServiceManager.sendDaemonCommand(appCtx, AppConfig.MSG_REFRESH_EXIT_IP)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingIp = true) }
            val info = ExitIpResolver.fetchCurrentEndpoint(viaLocalProxy = false)
            _uiState.update { it.copy(exitEndpoint = info ?: it.exitEndpoint, isCheckingIp = false) }
        }
    }

    // ---- Import / Profile CRUD ----
    fun importText(raw: String, subId: String = AppConfig.DEFAULT_SUBSCRIPTION_ID) {
        val result = UriParser.parseBatch(raw, subId)
        if (result.profiles.isNotEmpty()) {
            StorageManager.addProfiles(result.profiles)
            reloadFromStorage()
            showMessage("Imported ${result.profiles.size} config(s)")
            return
        }
        if (result.subscriptionUrls.isNotEmpty()) {
            result.subscriptionUrls.forEach { url ->
                addAndSyncSubscription(remarks = "", url = url)
            }
            return
        }
        showMessage("No valid V2Ray/Xray config or subscription found")
    }

    fun saveProfile(profile: ProfileItem) {
        StorageManager.upsertProfile(profile)
        reloadFromStorage()
        showMessage("Saved ${profile.displayTitle()}")
    }

    fun deleteProfile(id: String) {
        StorageManager.deleteProfile(id)
        reloadFromStorage()
    }

    fun sortProfilesByPing() {
        val pings = StorageManager.getAllPingResults()
        val sorted = StorageManager.getProfiles().sortedWith(compareBy { p ->
            val d = pings[p.id]
            if (d != null && d > 0L) d else Long.MAX_VALUE
        })
        StorageManager.saveProfiles(sorted)
        reloadFromStorage()
        showMessage("Sorted configs by ping")
    }

    fun removeDuplicateProfiles() {
        val seen = HashSet<ProfileItem>()
        val all = StorageManager.getProfiles()
        val unique = all.filter { seen.add(it.duplicateIdentity()) }
        val removed = all.size - unique.size
        StorageManager.saveProfiles(unique)
        reloadFromStorage()
        showMessage(if (removed > 0) "Removed $removed duplicate(s)" else "No duplicates found")
    }

    fun removeUnreachableProfiles() {
        val pings = StorageManager.getAllPingResults()
        val all = StorageManager.getProfiles()
        val kept = all.filter { pings[it.id] != -1L }
        val removed = all.size - kept.size
        StorageManager.saveProfiles(kept)
        reloadFromStorage()
        showMessage(if (removed > 0) "Removed $removed unreachable config(s)" else "No unreachable configs to remove")
    }

    // ---- Subscriptions ----
    fun addAndSyncSubscription(remarks: String, url: String, autoUpdate: Boolean = true) {
        val sub = SubscriptionItem(
            remarks = remarks.trim().ifBlank { "Subscription" },
            url = url.trim(),
            autoUpdate = autoUpdate,
        )
        StorageManager.upsertSubscription(sub)
        if (autoUpdate) SubscriptionSyncWorker.schedule(appCtx, sub.updateIntervalMinutes)
        reloadFromStorage()
        syncSubscription(sub)
    }

    fun syncSubscription(sub: SubscriptionItem) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingSub = true) }
            val res = SubscriptionFetcher.updateSubscription(sub)
            reloadFromStorage()
            _uiState.update { it.copy(isUpdatingSub = false) }
            if (res.success) {
                showMessage("Updated ${sub.remarks}: ${res.importedCount} config(s)")
                if (StorageManager.isAutoTestAfterSub() && res.importedCount > 0) {
                    pingVisibleConfigs()
                }
            } else {
                showMessage("Subscription update failed: ${res.error}")
            }
        }
    }

    fun syncAllSubscriptions() {
        val subs = StorageManager.getSubscriptions().filter { it.enabled && it.url.isNotBlank() }
        if (subs.isEmpty()) {
            showMessage("No subscription URLs added")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingSub = true) }
            var total = 0
            subs.forEach { sub ->
                val res = SubscriptionFetcher.updateSubscription(sub)
                if (res.success) total += res.importedCount
            }
            reloadFromStorage()
            _uiState.update { it.copy(isUpdatingSub = false) }
            showMessage("Synced ${subs.size} subscription(s) ($total configs)")
        }
    }

    fun deleteSubscription(id: String) {
        StorageManager.deleteSubscription(id)
        reloadFromStorage()
    }

    // ---- Settings Mutators ----
    fun updateTheme(pref: ThemePreference) {
        StorageManager.setThemePreference(pref)
        _uiState.update { it.copy(themePreference = pref) }
    }

    fun updateRoutingPreset(preset: RoutingPreset) {
        StorageManager.setRoutingPreset(preset)
        if (preset != RoutingPreset.CUSTOM) {
            StorageManager.saveRoutingRules(RoutingPresets.rulesFor(preset))
        }
        reloadFromStorage()
    }

    fun saveRoutingRules(rules: List<RulesetItem>) {
        StorageManager.setRoutingPreset(RoutingPreset.CUSTOM)
        StorageManager.saveRoutingRules(rules)
        reloadFromStorage()
    }

    fun updatePerApp(enabled: Boolean, bypassMode: Boolean, packages: Set<String>) {
        StorageManager.setPerAppEnabled(enabled)
        StorageManager.setPerAppBypassMode(bypassMode)
        StorageManager.setPerAppPackages(packages)
        reloadFromStorage()
    }

    fun updateSettings(block: StorageManager.() -> Unit) {
        StorageManager.block()
        reloadFromStorage()
    }

    fun filteredProfiles(): List<ProfileItem> {
        val state = _uiState.value
        return if (state.selectedSubFilterId.isBlank()) {
            state.profiles
        } else {
            state.profiles.filter {
                val sid = it.subscriptionId.ifBlank { AppConfig.DEFAULT_SUBSCRIPTION_ID }
                sid == state.selectedSubFilterId
            }
        }
    }

    fun clearLogs() = _uiState.update { it.copy(logs = emptyList()) }
    fun clearMessage() = _uiState.update { it.copy(snackbarMessage = null) }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    private fun appendLog(line: String) {
        val safe = FormatUtil.redactSecrets(line)
        _uiState.update { cur ->
            val updated = (cur.logs + safe).takeLast(200)
            cur.copy(logs = updated)
        }
    }
}
