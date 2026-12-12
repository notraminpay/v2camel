package com.v2camel.android.service

import android.content.Context
import android.os.ParcelFileDescriptor
import android.util.Log
import com.v2camel.android.AppConfig
import com.v2camel.android.data.storage.StorageManager
import java.io.File

/**
 * Optional JNI bridge for hev-socks5-tunnel (libhev-socks5-tunnel.so).
 * Gracefully reports unavailable when the NDK library has not been bundled, allowing
 * CoreVpnService to fall back cleanly to Xray-core's built-in TUN inbound.
 */
class TProxyService(
    private val context: Context,
    private val vpnInterface: ParcelFileDescriptor,
) {
    companion object {
        val isAvailable: Boolean = runCatching {
            System.loadLibrary("hev-socks5-tunnel")
            true
        }.getOrElse {
            Log.i(AppConfig.TAG, "libhev-socks5-tunnel.so not bundled; using Xray Native TUN")
            false
        }

        @JvmStatic
        @Suppress("FunctionName")
        private external fun TProxyStartService(configPath: String, fd: Int): Boolean

        @JvmStatic
        @Suppress("FunctionName")
        private external fun TProxyStopService(): Boolean

        @JvmStatic
        @Suppress("FunctionName")
        private external fun TProxyGetStats(): LongArray?
    }

    fun start(): Boolean {
        if (!isAvailable) return false
        val yaml = buildString {
            appendLine("tunnel:")
            appendLine("  mtu: ${StorageManager.getVpnMtu()}")
            appendLine("  ipv4: 10.10.14.1")
            if (StorageManager.isIpv6Enabled()) {
                appendLine("  ipv6: 'fc00::10:10:14:1'")
            }
            appendLine("socks5:")
            appendLine("  port: ${StorageManager.getSocksPort()}")
            appendLine("  address: ${AppConfig.LOOPBACK}")
            appendLine("  udp: 'udp'")
            appendLine("misc:")
            appendLine("  tcp-read-write-timeout: 300000")
            appendLine("  udp-read-write-timeout: 60000")
            appendLine("  log-level: warn")
        }
        val configFile = File(context.filesDir, "hev-socks5-tunnel.yaml").apply { writeText(yaml) }
        return runCatching { TProxyStartService(configFile.absolutePath, vpnInterface.fd) }.getOrDefault(false)
    }

    fun stop() {
        if (!isAvailable) return
        runCatching { TProxyStopService() }
    }

    fun getStats(): LongArray? =
        if (!isAvailable) null else runCatching { TProxyGetStats() }.getOrNull()
}
