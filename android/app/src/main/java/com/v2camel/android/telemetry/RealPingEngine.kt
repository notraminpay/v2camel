package com.v2camel.android.telemetry

import android.content.Context
import com.v2camel.android.core.config.XrayConfigBuilder
import com.v2camel.android.core.native.CoreNativeBridge
import com.v2camel.android.data.model.ConfigType
import com.v2camel.android.data.model.ProfileItem
import com.v2camel.android.data.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * High-speed concurrent Real-Ping & TCPing engine with fast TCP pre-check and CUSTOM config mutex.
 */
object RealPingEngine {

    private val customConfigMutex = Mutex()

    suspend fun pingAll(
        context: Context,
        profiles: List<ProfileItem>,
        onlyTcp: Boolean = false,
        onSingleResult: (profileId: String, delayMs: Long) -> Unit = { _, _ -> },
    ): Map<String, Long> = withContext(Dispatchers.IO) {
        CoreNativeBridge.initCoreEnv(context)
        val concurrency = StorageManager.getRealPingConcurrency().coerceIn(1, 32)
        val testUrl = StorageManager.getDelayTestUrl()
        val semaphore = Semaphore(if (onlyTcp) concurrency * 2 else concurrency)
        val results = mutableMapOf<String, Long>()
        val resultsLock = Mutex()

        coroutineScope {
            profiles.map { profile ->
                async {
                    val delay = semaphore.withPermit {
                        if (onlyTcp) tcpPing(profile) else realPing(profile, testUrl)
                    }
                    StorageManager.setPingResult(profile.id, delay)
                    resultsLock.withLock { results[profile.id] = delay }
                    onSingleResult(profile.id, delay)
                }
            }.awaitAll()
        }
        results
    }

    suspend fun realPing(profile: ProfileItem, testUrl: String): Long = withContext(Dispatchers.IO) {
        // Fast TCP pre-check for TCP-based protocols to skip dead hosts quickly
        if (shouldTcpPrecheck(profile)) {
            val tcp = socketConnectTime(profile.server, profile.serverPort, 1200)
            if (tcp < 0L) return@withContext -1L
        }
        val speedConfig = XrayConfigBuilder.buildSpeedtestConfig(profile)
        if (profile.configType == ConfigType.CUSTOM) {
            customConfigMutex.withLock {
                CoreNativeBridge.measureOutboundDelay(speedConfig, testUrl)
            }
        } else {
            CoreNativeBridge.measureOutboundDelay(speedConfig, testUrl)
        }
    }

    fun tcpPing(profile: ProfileItem): Long {
        if (!shouldTcpPrecheck(profile)) return -1L
        return socketConnectTime(profile.server, profile.serverPort, 1500)
    }

    private fun shouldTcpPrecheck(p: ProfileItem): Boolean =
        !p.configType.isComplex() &&
            p.configType != ConfigType.HYSTERIA2 &&
            p.configType != ConfigType.WIREGUARD &&
            p.configType != ConfigType.MASQUE &&
            p.alpn?.startsWith("h3", ignoreCase = true) != true &&
            p.server.isNotBlank() &&
            p.serverPort in 1..65535

    fun socketConnectTime(host: String, port: Int, timeoutMs: Int = 1500): Long {
        val start = System.currentTimeMillis()
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                (System.currentTimeMillis() - start).coerceAtLeast(1L)
            }
        }.getOrDefault(-1L)
    }
}
