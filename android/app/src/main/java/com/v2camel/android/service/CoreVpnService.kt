package com.v2camel.android.service

import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Network
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.v2camel.android.AppConfig
import com.v2camel.android.data.storage.StorageManager
import com.v2camel.android.util.FormatUtil
import java.lang.ref.SoftReference
import java.util.concurrent.atomic.AtomicBoolean

class CoreVpnService : VpnService(), ServiceControl {

    private var vpnInterface: ParcelFileDescriptor? = null
    private var tProxyService: TProxyService? = null
    private val isStarting = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        CoreServiceManager.serviceControl = SoftReference(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        V2CamelNotificationManager.ensureForeground(this)
        val isSystemStart = intent == null || intent.action == SERVICE_INTERFACE
        if (isSystemStart) isStarting.set(false)
        if (!isStarting.compareAndSet(false, true)) {
            return START_NOT_STICKY
        }

        if (prepare(this) != null) {
            Log.e(AppConfig.TAG, "CoreVpnService: VPN permission not granted")
            isStarting.set(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val pfd = establishVpnInterface()
        if (pfd == null) {
            isStarting.set(false)
            stopSelf()
            return START_NOT_STICKY
        }
        vpnInterface = pfd

        if (StorageManager.isUseHevTun() && TProxyService.isAvailable) {
            tProxyService = TProxyService(applicationContext, pfd).also { it.start() }
        }

        if (!CoreServiceManager.startCoreLoop(pfd)) {
            teardown()
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    private fun establishVpnInterface(): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession("V2Camel")
            .setMtu(StorageManager.getVpnMtu())
            .addAddress("10.10.14.1", 30)

        if (StorageManager.isBypassLan()) {
            AppConfig.ROUTED_IP_LIST.forEach { cidr ->
                val parts = cidr.split('/')
                builder.addRoute(parts[0], parts[1].toInt())
            }
        } else {
            builder.addRoute("0.0.0.0", 0)
        }

        if (StorageManager.isIpv6Enabled()) {
            builder.addAddress("fc00::10:10:14:1", 126)
            if (StorageManager.isBypassLan()) {
                builder.addRoute("2000::", 3)
                builder.addRoute("fc00::", 18)
            } else {
                builder.addRoute("::", 0)
            }
        }

        StorageManager.getVpnDns().split(",").map { it.trim() }.filter { FormatUtil.isPureIpAddress(it) }
            .ifEmpty { listOf(AppConfig.DEFAULT_VPN_DNS) }
            .forEach { builder.addDnsServer(it) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        configurePerAppProxy(builder)

        runCatching { vpnInterface?.close() }
        return runCatching { builder.establish() }.onFailure {
            Log.e(AppConfig.TAG, "Failed to establish VPN interface", it)
        }.getOrNull()
    }

    private fun configurePerAppProxy(builder: Builder) {
        val selfPkg = AppConfig.PACKAGE_NAME
        if (!StorageManager.isPerAppEnabled()) {
            runCatching { builder.addDisallowedApplication(selfPkg) }
            return
        }
        val selected = StorageManager.getPerAppPackages().toMutableSet()
        if (selected.isEmpty()) {
            runCatching { builder.addDisallowedApplication(selfPkg) }
            return
        }
        val bypass = StorageManager.isPerAppBypassMode()
        if (bypass) selected.add(selfPkg) else selected.remove(selfPkg)

        selected.forEach { pkg ->
            try {
                if (bypass) builder.addDisallowedApplication(pkg) else builder.addAllowedApplication(pkg)
            } catch (_: PackageManager.NameNotFoundException) {
                // ignore uninstalled apps
            }
        }
    }

    override fun onRevoke() {
        teardown()
        stopSelf()
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        isStarting.set(false)
        tProxyService?.stop()
        tProxyService = null
        CoreServiceManager.stopCoreLoop()
        runCatching { vpnInterface?.close() }
        vpnInterface = null
    }

    override fun getService(): Service = this

    override fun stopService() {
        teardown()
        stopSelf()
    }

    override fun setUnderlyingNetworks(networks: Array<Network>?): Boolean =
        super<VpnService>.setUnderlyingNetworks(networks)

    override fun getHevTunnelStats(): LongArray? = tProxyService?.getStats()
}
