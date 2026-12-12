package com.v2camel.android.data.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class SubscriptionUsageInfo(
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expireUnixSeconds: Long = 0L,
    val title: String? = null,
    val supportUrl: String? = null,
    val webPageUrl: String? = null,
) {
    val usedBytes: Long get() = uploadBytes + downloadBytes
    val usageFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

@Serializable
data class SubscriptionItem(
    val id: String = UUID.randomUUID().toString(),
    val remarks: String = "",
    val url: String = "",
    val enabled: Boolean = true,
    val addedTimeMs: Long = System.currentTimeMillis(),
    val lastUpdatedMs: Long = 0L,
    val autoUpdate: Boolean = false,
    val updateIntervalMinutes: Long = 1440L,
    val filter: String? = null,
    val userAgent: String? = null,
    val usageInfo: SubscriptionUsageInfo? = null,
)
