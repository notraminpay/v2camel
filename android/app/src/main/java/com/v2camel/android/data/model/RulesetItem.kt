package com.v2camel.android.data.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class RulesetItem(
    val id: String = UUID.randomUUID().toString(),
    val remarks: String = "",
    val outboundTag: String = "proxy",
    val domain: List<String> = emptyList(),
    val ip: List<String> = emptyList(),
    val process: List<String> = emptyList(),
    val port: String? = null,
    val network: String? = null,
    val protocol: List<String> = emptyList(),
    val enabled: Boolean = true,
    val locked: Boolean = false,
)

@Serializable
data class TelemetrySnapshot(
    val timestampMs: Long = System.currentTimeMillis(),
    val proxyUpBps: Long = 0L,
    val proxyDownBps: Long = 0L,
    val directUpBps: Long = 0L,
    val directDownBps: Long = 0L,
    val sessionProxyUpBytes: Long = 0L,
    val sessionProxyDownBytes: Long = 0L,
    val sessionDirectUpBytes: Long = 0L,
    val sessionDirectDownBytes: Long = 0L,
    val sessionBlockedBytes: Long = 0L,
    val tunTxPackets: Long = 0L,
    val tunRxPackets: Long = 0L,
    val uptimeSeconds: Long = 0L,
    val activeNetworkLabel: String = "",
) {
    val totalDownBps: Long get() = proxyDownBps + directDownBps
    val totalUpBps: Long get() = proxyUpBps + directUpBps
    val sessionProxyTotalBytes: Long get() = sessionProxyUpBytes + sessionProxyDownBytes
    val sessionDirectTotalBytes: Long get() = sessionDirectUpBytes + sessionDirectDownBytes
    val sessionTotalBytes: Long get() = sessionProxyTotalBytes + sessionDirectTotalBytes + sessionBlockedBytes
}

@Serializable
data class ExitEndpointInfo(
    val ipAddress: String = "",
    val countryCode: String = "",
    val countryName: String = "",
    val city: String = "",
    val isp: String = "",
    val latencyMs: Long = -1L,
    val checkedAtMs: Long = System.currentTimeMillis(),
) {
    fun locationLabel(): String {
        val parts = listOf(city, countryName.ifBlank { countryCode }).filter { it.isNotBlank() }
        return parts.joinToString(", ")
    }
}
