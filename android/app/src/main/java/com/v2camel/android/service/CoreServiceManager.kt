package com.v2camel.android.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.system.OsConstants
import android.util.Log
import androidx.core.content.ContextCompat
import com.v2camel.android.AppConfig
import com.v2camel.android.core.config.XrayConfigBuilder
import com.v2camel.android.core.native.CoreNativeBridge
import com.v2camel.android.data.model.ConnectionState
import com.v2camel.android.data.model.ExitEndpointInfo
import com.v2camel.android.data.model.ProfileItem
import com.v2camel.android.data.model.RunMode
import com.v2camel.android.data.model.TelemetrySnapshot
import com.v2camel.android.data.storage.StorageManager
import com.v2camel.android.telemetry.ExitIpResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.ProcessFinder
import java.lang.ref.SoftReference
import java.net.InetSocketAddress

/**
 * Single authority in :daemon managing Xray-core lifecycle, NetworkMonitor handovers,
 * battery-aware TelemetryAggregator, active delay checks, and IPC broadcasts to the UI.
 */
object CoreServiceManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var controller: CoreController? = null
    private var currentProfile: ProfileItem? = null
    private var currentVpnInterface: ParcelFileDescriptor? = null
    private var networkMonitor: NetworkMonitor? = null
    private var telemetryJob: Job? = null
    private var receiverRegistered = false

    @Volatile private var isReloading = false
    @Volatile private var isUiForeground = true
    @Volatile private var isScreenOn = true
    @Volatile private var activeNetworkLabel = "Wi-Fi"
    @Volatile private var sessionStartElapsedMs = 0L

    // Cumulative session counters
    private var sessionProxyUp = 0L
    private var sessionProxyDown = 0L
    private var sessionDirectUp = 0L
    private var sessionDirectDown = 0L
    private var sessionBlocked = 0L
    private var lastStatQueryMs = 0L

    var serviceControl: SoftReference<ServiceControl>? = null
        set(value) {
            field = value
            val svc = value?.get()?.getService() ?: return
            CoreNativeBridge.initCoreEnv(svc)
            ensureController(svc)
        }

    private fun ensureController(service: Service): CoreController {
        controller?.let { return it }
        val c = CoreNativeBridge.newCoreController(object : CoreCallbackHandler {
            override fun startup(): Long = 0L
            override fun shutdown(): Long = 0L
            override fun onEmitStatus(code: Long, msg: String?): Long {
                if (!msg.isNullOrBlank()) emitLog(service, "Core: $msg")
                return 0L
            }
        })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cm = service.getSystemService(ConnectivityManager::class.java)
            c.registerProcessFinder(ProcessFinder { network, srcIP, srcPort, destIP, destPort ->
                if (cm == null || destIP.isBlank() || destPort == 0L) return@ProcessFinder -1L
                val proto = when (network) {
                    "tcp" -> OsConstants.IPPROTO_TCP
                    "udp" -> OsConstants.IPPROTO_UDP
                    else -> return@ProcessFinder -1L
                }
                runCatching {
                    cm.getConnectionOwnerUid(
                        proto,
                        InetSocketAddress(srcIP, srcPort.toInt()),
                        InetSocketAddress(destIP, destPort.toInt())
                    ).toLong()
                }.getOrDefault(-1L)
            })
        }
        controller = c
        return c
    }

    fun isRunning(): Boolean = runCatching { controller?.isRunning == true }.getOrDefault(false)

    fun startCoreLoop(vpnInterface: ParcelFileDescriptor?): Boolean {
        val svc = serviceControl?.get()?.getService() ?: return false
        if (isRunning()) {
            emitState(svc, ConnectionState.CONNECTED)
            return true
        }
        return try {
            registerDaemonReceiver(svc)
            currentVpnInterface = vpnInterface
            emitState(svc, ConnectionState.CONNECTING)
            launchCore(svc, vpnInterface, isReload = false)
            startNetworkMonitor(svc)
            startTelemetryLoop(svc)
            refreshExitIpAsync(svc)
            true
        } catch (e: Exception) {
            val msg = e.message?.ifBlank { null } ?: e.javaClass.simpleName
            Log.e(AppConfig.TAG, "CoreServiceManager start failed: $msg", e)
            emitError(svc, msg)
            emitState(svc, ConnectionState.DISCONNECTED)
            V2CamelNotificationManager.cancel(svc)
            false
        }
    }

    private fun launchCore(service: Service, vpnInterface: ParcelFileDescriptor?, isReload: Boolean) {
        val selectedId = StorageManager.getSelectedProfileId() ?: error("No server profile selected")
        val profile = StorageManager.getProfile(selectedId) ?: error("Selected profile not found")
        currentProfile = profile

        val useHev = StorageManager.isUseHevTun() && TProxyService.isAvailable
        val options = buildCurrentOptions(useHev)
        val configJson = XrayConfigBuilder.buildRuntimeConfig(profile, options)
        val tunFd = if (useHev) 0 else (vpnInterface?.fd ?: 0)

        V2CamelNotificationManager.ensureForeground(service, profile.displayTitle())
        val ctrl = ensureController(service)
        ctrl.startLoop(configJson, tunFd)
        if (!ctrl.isRunning) error("Xray-core failed to enter running state")

        if (!isReload) {
            sessionStartElapsedMs = SystemClock.elapsedRealtime()
            sessionProxyUp = 0L; sessionProxyDown = 0L
            sessionDirectUp = 0L; sessionDirectDown = 0L; sessionBlocked = 0L
            lastStatQueryMs = SystemClock.elapsedRealtime()
        }

        V2CamelNotificationManager.updateConnected(service, profile.displayTitle())
        emitState(service, ConnectionState.CONNECTED)
        emitLog(service, "Connected to ${profile.displayTitle()} (${profile.configType.displayName})")
    }

    fun stopCoreLoop() {
        val svc = serviceControl?.get()?.getService()
        telemetryJob?.cancel()
        telemetryJob = null
        networkMonitor?.unregister()
        networkMonitor = null
        currentVpnInterface = null

        val ctrl = controller
        if (ctrl != null && ctrl.isRunning) {
            runCatching { ctrl.stopLoop() }.onFailure {
                Log.e(AppConfig.TAG, "stopLoop error", it)
            }
        }
        if (svc != null) {
            unregisterDaemonReceiver(svc)
            V2CamelNotificationManager.cancel(svc)
            emitState(svc, ConnectionState.DISCONNECTED)
            emitLog(svc, "Disconnected")
        }
    }

    private fun startNetworkMonitor(service: Service) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || networkMonitor != null) return
        val cm = service.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        networkMonitor = NetworkMonitor(
            connectivity = cm,
            scope = scope,
            onUnderlyingNetworksChanged = { nets, label ->
                activeNetworkLabel = label
                serviceControl?.get()?.setUnderlyingNetworks(nets)
            },
            onHandover = { reloadCoreInPlace() }
        ).also { it.register() }
    }

    private fun reloadCoreInPlace() {
        if (isReloading || !isRunning()) return
        val svc = serviceControl?.get()?.getService() ?: return
        isReloading = true
        try {
            emitState(svc, ConnectionState.CONNECTING)
            emitLog(svc, "Network handover ($activeNetworkLabel): reloading core…")
            controller?.stopLoop()
            launchCore(svc, currentVpnInterface, isReload = true)
            refreshExitIpAsync(svc)
        } catch (e: Exception) {
            Log.e(AppConfig.TAG, "Handover reload failed", e)
            emitError(svc, "Handover failed: ${e.message}")
            emitState(svc, ConnectionState.DISCONNECTED)
        } finally {
            isReloading = false
        }
    }

    private fun startTelemetryLoop(service: Service) {
        telemetryJob?.cancel()
        telemetryJob = scope.launch {
            var notifTick = 0
            while (isActive && isRunning()) {
                if (!isScreenOn) {
                    delay(1500L)
                    continue
                }
                val intervalMs = if (isUiForeground) 1000L else 3000L
                delay(intervalMs)
                if (!isRunning()) break

                val now = SystemClock.elapsedRealtime()
                val elapsedSec = ((now - lastStatQueryMs).coerceAtLeast(250L)) / 1000.0
                lastStatQueryMs = now

                val rawStats = runCatching { controller?.queryAllOutboundTrafficStats().orEmpty() }.getOrDefault("")
                var pUp = 0L; var pDown = 0L; var dUp = 0L; var dDown = 0L; var blk = 0L
                rawStats.split(';').forEach { entry ->
                    if (entry.isBlank()) return@forEach
                    val parts = entry.split(',', limit = 3)
                    if (parts.size != 3) return@forEach
                    val bytes = parts[2].toLongOrNull() ?: return@forEach
                    when (parts[0]) {
                        AppConfig.TAG_DIRECT -> if (parts[1] == "uplink") dUp += bytes else dDown += bytes
                        AppConfig.TAG_BLOCK -> blk += bytes
                        else -> if (parts[1] == "uplink") pUp += bytes else pDown += bytes
                    }
                }
                sessionProxyUp += pUp; sessionProxyDown += pDown
                sessionDirectUp += dUp; sessionDirectDown += dDown
                sessionBlocked += blk

                val hev = serviceControl?.get()?.getHevTunnelStats()
                val snapshot = TelemetrySnapshot(
                    timestampMs = System.currentTimeMillis(),
                    proxyUpBps = (pUp / elapsedSec).toLong(),
                    proxyDownBps = (pDown / elapsedSec).toLong(),
                    directUpBps = (dUp / elapsedSec).toLong(),
                    directDownBps = (dDown / elapsedSec).toLong(),
                    sessionProxyUpBytes = sessionProxyUp,
                    sessionProxyDownBytes = sessionProxyDown,
                    sessionDirectUpBytes = sessionDirectUp,
                    sessionDirectDownBytes = sessionDirectDown,
                    sessionBlockedBytes = sessionBlocked,
                    tunTxPackets = hev?.getOrNull(0) ?: 0L,
                    tunRxPackets = hev?.getOrNull(2) ?: 0L,
                    uptimeSeconds = (now - sessionStartElapsedMs) / 1000L,
                    activeNetworkLabel = activeNetworkLabel,
                )

                if (isUiForeground) {
                    emitTelemetry(service, snapshot)
                }
                notifTick++
                if (!isUiForeground || notifTick % 3 == 0) {
                    V2CamelNotificationManager.updateConnected(
                        service,
                        currentProfile?.displayTitle().orEmpty(),
                        snapshot
                    )
                }
            }
        }
    }

    private fun refreshExitIpAsync(service: Service) {
        scope.launch {
            if (!isRunning()) return@launch
            val delayMs = runCatching {
                val primary = controller?.measureDelay(StorageManager.getDelayTestUrl()) ?: -1L
                if (primary >= 0L) primary else controller?.measureDelay(AppConfig.FALLBACK_DELAY_TEST_URL) ?: -1L
            }.getOrDefault(-1L)
            emitActiveDelay(service, delayMs)

            val endpoint = ExitIpResolver.fetchCurrentEndpoint(viaLocalProxy = true, latencyMs = delayMs)
            if (endpoint != null && isRunning()) {
                emitExitIp(service, endpoint)
            }
        }
    }

    private fun buildCurrentOptions(useHev: Boolean): XrayConfigBuilder.BuildOptions =
        XrayConfigBuilder.BuildOptions(
            runMode = StorageManager.getRunMode(),
            useHevTun = useHev,
            vpnMtu = StorageManager.getVpnMtu(),
            socksPort = StorageManager.getSocksPort(),
            proxySharing = StorageManager.isProxySharingEnabled(),
            ipv6Enabled = StorageManager.isIpv6Enabled(),
            preferIpv6 = StorageManager.isPreferIpv6(),
            sniffingEnabled = StorageManager.isSniffingEnabled(),
            routeOnly = StorageManager.isRouteOnly(),
            localDnsEnabled = StorageManager.isLocalDnsEnabled(),
            fakeDnsEnabled = StorageManager.isFakeDnsEnabled(),
            remoteDns = StorageManager.getRemoteDns(),
            domesticDns = StorageManager.getDomesticDns(),
            dnsValidateRegion = StorageManager.isDnsValidateRegion(),
            dnsServeStale = StorageManager.isDnsServeStale(),
            dnsParallelQuery = StorageManager.isDnsParallelQuery(),
            customDnsHosts = StorageManager.getCustomDnsHosts(),
            routingPreset = StorageManager.getRoutingPreset(),
            routingRules = StorageManager.getRoutingRules(),
            domainStrategy = StorageManager.getDomainStrategy(),
            muxEnabled = StorageManager.isMuxEnabled(),
            muxConcurrency = StorageManager.getMuxConcurrency(),
            fragmentEnabled = StorageManager.isFragmentEnabled(),
            fragmentPackets = StorageManager.getFragmentPackets(),
            fragmentLength = StorageManager.getFragmentLength(),
            fragmentInterval = StorageManager.getFragmentInterval(),
            logLevel = StorageManager.getLogLevel(),
            speedStatsEnabled = StorageManager.isSpeedStatsEnabled(),
            allProfiles = StorageManager.getProfiles(),
        )

    // ---- IPC Broadcasts ----
    private val daemonReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val ctrl = serviceControl?.get() ?: return
            val svc = ctrl.getService()
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> { isScreenOn = false; return }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> { isScreenOn = true; return }
            }
            when (intent?.getIntExtra(AppConfig.EXTRA_KEY, 0)) {
                AppConfig.MSG_QUERY_STATE -> {
                    emitState(svc, if (isRunning()) ConnectionState.CONNECTED else ConnectionState.DISCONNECTED)
                }
                AppConfig.MSG_STOP_SERVICE -> ctrl.stopService()
                AppConfig.MSG_RESTART_SERVICE -> scope.launch {
                    ctrl.stopService()
                    delay(400L)
                    startV2CamelService(svc)
                }
                AppConfig.MSG_MEASURE_ACTIVE_DELAY, AppConfig.MSG_REFRESH_EXIT_IP -> refreshExitIpAsync(svc)
                AppConfig.MSG_SET_UI_FOREGROUND -> {
                    isUiForeground = intent.getStringExtra(AppConfig.EXTRA_PAYLOAD) == "true"
                }
            }
        }
    }

    private fun registerDaemonReceiver(service: Service) {
        if (receiverRegistered) return
        val filter = IntentFilter(AppConfig.ACTION_DAEMON_CMD).apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(service, daemonReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
    }

    private fun unregisterDaemonReceiver(service: Service) {
        if (!receiverRegistered) return
        runCatching { service.unregisterReceiver(daemonReceiver) }
        receiverRegistered = false
    }

    private fun sendUiEvent(context: Context, key: Int, payload: String = "") {
        val intent = Intent(AppConfig.ACTION_UI_EVENT).apply {
            `package` = AppConfig.PACKAGE_NAME
            putExtra(AppConfig.EXTRA_KEY, key)
            putExtra(AppConfig.EXTRA_PAYLOAD, payload)
        }
        context.sendBroadcast(intent)
    }

    private fun emitState(context: Context, state: ConnectionState) =
        sendUiEvent(context, AppConfig.EVT_STATE_CHANGED, state.name)

    private fun emitError(context: Context, message: String) =
        sendUiEvent(context, AppConfig.EVT_START_ERROR, message)

    private fun emitTelemetry(context: Context, snapshot: TelemetrySnapshot) =
        sendUiEvent(context, AppConfig.EVT_TELEMETRY, StorageManager.json.encodeToString(TelemetrySnapshot.serializer(), snapshot))

    private fun emitActiveDelay(context: Context, delayMs: Long) =
        sendUiEvent(context, AppConfig.EVT_ACTIVE_DELAY, delayMs.toString())

    private fun emitExitIp(context: Context, info: ExitEndpointInfo) =
        sendUiEvent(context, AppConfig.EVT_EXIT_IP, StorageManager.json.encodeToString(ExitEndpointInfo.serializer(), info))

    private fun emitLog(context: Context, line: String) =
        sendUiEvent(context, AppConfig.EVT_LOG_LINE, line)

    fun startV2CamelService(context: Context) {
        val mode = StorageManager.getRunMode()
        val target = if (mode == RunMode.PROXY_ONLY) CoreProxyOnlyService::class.java else CoreVpnService::class.java
        val intent = Intent().setComponent(ComponentName(context, target))
        ContextCompat.startForegroundService(context, intent)
    }

    fun sendDaemonCommand(context: Context, key: Int, payload: String = "") {
        val intent = Intent(AppConfig.ACTION_DAEMON_CMD).apply {
            `package` = AppConfig.PACKAGE_NAME
            putExtra(AppConfig.EXTRA_KEY, key)
            putExtra(AppConfig.EXTRA_PAYLOAD, payload)
        }
        context.sendBroadcast(intent)
    }
}
