package com.v2camel.android.core.parser

import com.v2camel.android.data.model.SubscriptionUsageInfo
import com.v2camel.android.util.FormatUtil
import java.net.URI
import java.util.Locale

/**
 * Parses standard panel subscription headers (`Subscription-Userinfo`, `Profile-Title`,
 * `Support-Url`, `Profile-Web-Page-Url`) used by 3x-ui, Marzban, Remnawave, Hiddify, etc.
 */
object SubscriptionHeaderParser {

    private const val MILLIS_THRESHOLD = 100_000_000_000L
    private val SAFE_SCHEMES = setOf("http", "https", "tg")

    fun parse(
        userInfoHeader: String?,
        profileTitleHeader: String?,
        supportUrlHeader: String?,
        webPageUrlHeader: String?,
        fallbackUrl: String? = null,
    ): SubscriptionUsageInfo? {
        val fields = parseFields(userInfoHeader)
        val title = decodeTitle(profileTitleHeader)
        val support = sanitizeUrl(supportUrlHeader)
        val webPage = sanitizeUrl(webPageUrlHeader) ?: sanitizeUrl(fallbackUrl)

        if (fields == null && title == null && support == null && webPageUrlHeader.isNullOrBlank()) {
            return null
        }

        val rawExpire = fields?.get("expire") ?: 0L
        val expireSec = if (rawExpire >= MILLIS_THRESHOLD) rawExpire / 1000L else rawExpire

        return SubscriptionUsageInfo(
            uploadBytes = fields?.get("upload") ?: 0L,
            downloadBytes = fields?.get("download") ?: 0L,
            totalBytes = fields?.get("total") ?: 0L,
            expireUnixSeconds = expireSec,
            title = title,
            supportUrl = support,
            webPageUrl = webPage,
        )
    }

    private fun parseFields(header: String?): Map<String, Long>? {
        if (header.isNullOrBlank()) return null
        val map = mutableMapOf<String, Long>()
        header.split(";").forEach { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) return@forEach
            val k = part.substring(0, idx).trim().lowercase(Locale.ROOT)
            val vRaw = part.substring(idx + 1).trim()
            val num = vRaw.toLongOrNull() ?: vRaw.toDoubleOrNull()?.takeIf { it.isFinite() }?.toLong()
            if (num != null) map[k] = num.coerceAtLeast(0L)
        }
        return map.takeIf { it.isNotEmpty() }
    }

    private fun decodeTitle(raw: String?): String? {
        val v = raw?.trim().orEmpty()
        if (v.isEmpty()) return null
        val decoded = when {
            v.startsWith("base64:", ignoreCase = true) -> FormatUtil.decodeBase64(v.substringAfter(":"))
            v.contains('%') -> FormatUtil.decodeUriComponent(v)
            else -> v
        }
        return decoded.trim().take(100).ifEmpty { null }
    }

    private fun sanitizeUrl(raw: String?): String? {
        val v = raw?.trim().orEmpty()
        if (v.isEmpty() || v.length > 2048) return null
        val uri = runCatching { URI(v) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme !in SAFE_SCHEMES) return null
        if (scheme != "tg" && uri.host.isNullOrBlank()) return null
        return v
    }
}
