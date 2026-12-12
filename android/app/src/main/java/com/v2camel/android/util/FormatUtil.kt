package com.v2camel.android.util

import java.net.IDN
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale

object FormatUtil {

    fun decodeBase64(input: String?): String {
        val raw = input?.trim()?.replace("\n", "")?.replace("\r", "") ?: return ""
        if (raw.isEmpty()) return ""
        return runCatching {
            val normalized = raw.replace('-', '+').replace('_', '/')
            val padded = when (normalized.length % 4) {
                2 -> "$normalized=="
                3 -> "$normalized="
                else -> normalized
            }
            String(Base64.getDecoder().decode(padded), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun encodeBase64(input: String, urlSafeNoPad: Boolean = false): String {
        val bytes = input.toByteArray(Charsets.UTF_8)
        return if (urlSafeNoPad) {
            Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        } else {
            Base64.getEncoder().encodeToString(bytes)
        }
    }

    fun decodeUriComponent(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        return runCatching {
            URLDecoder.decode(input.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(input)
    }

    fun encodeUriComponent(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        return runCatching {
            URLEncoder.encode(input, "UTF-8").replace("+", "%20")
        }.getOrDefault(input)
    }

    fun fixIllegalUrl(url: String): String =
        url.trim()
            .replace(" ", "%20")
            .replace("|", "%7C")

    fun formatHostForUri(host: String): String {
        val trimmed = host.trim().removeSurrounding("[", "]")
        return if (trimmed.contains(':')) "[$trimmed]" else runCatching { IDN.toASCII(trimmed) }.getOrDefault(trimmed)
    }

    fun isPureIpAddress(value: String): Boolean {
        val v = value.trim().removeSurrounding("[", "]")
        if (v.isEmpty()) return false
        val ipv4 = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")
        if (ipv4.matches(v)) {
            return v.split('.').all { it.toIntOrNull()?.let { n -> n in 0..255 } == true }
        }
        return v.contains(':') && v.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 B/s"
        val kb = bytesPerSec / 1024.0
        if (kb < 1.0) return "$bytesPerSec B/s"
        val mb = kb / 1024.0
        if (mb < 1.0) return String.format(Locale.US, "%.1f KB/s", kb)
        val gb = mb / 1024.0
        if (gb < 1.0) return String.format(Locale.US, "%.2f MB/s", mb)
        return String.format(Locale.US, "%.2f GB/s", gb)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        if (kb < 1.0) return "$bytes B"
        val mb = kb / 1024.0
        if (mb < 1.0) return String.format(Locale.US, "%.1f KB", kb)
        val gb = mb / 1024.0
        if (gb < 1.0) return String.format(Locale.US, "%.2f MB", mb)
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, sec)
    }

    fun countryCodeToFlag(code: String?): String {
        val cc = code?.trim()?.uppercase(Locale.US) ?: return "🌐"
        if (cc.length != 2 || !cc[0].isLetter() || !cc[1].isLetter()) return "🌐"
        val first = Character.toChars(0x1F1E6 + (cc[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (cc[1] - 'A'))
        return String(first) + String(second)
    }

    fun redactSecrets(log: String): String =
        log.replace(
            Regex("""[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"""),
            "<uuid-redacted>"
        ).replace(
            Regex("""("password"|"secretKey"|"auth"|"privateKey"\s*:\s*")([^"]+)(")"""),
            "$1<redacted>$3"
        )
}
