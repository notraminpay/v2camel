package com.v2camel.android.telemetry

import com.v2camel.android.AppConfig
import com.v2camel.android.data.model.ExitEndpointInfo
import com.v2camel.android.data.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

object ExitIpResolver {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchCurrentEndpoint(viaLocalProxy: Boolean = false, latencyMs: Long = -1L): ExitEndpointInfo? =
        withContext(Dispatchers.IO) {
            val apiUrl = StorageManager.getIpApiUrl()
            val builder = OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)

            if (viaLocalProxy) {
                val port = StorageManager.getSocksPort()
                builder.proxy(Proxy(Proxy.Type.SOCKS, InetSocketAddress(AppConfig.LOOPBACK, port)))
            }

            val client = builder.build()
            val request = Request.Builder()
                .url(apiUrl)
                .header("User-Agent", "V2Camel/1.0")
                .build()

            runCatching {
                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string()?.takeIf { it.isNotBlank() } ?: return@use null
                    val obj = json.parseToJsonElement(body).jsonObject

                    val ip = listOf("ip", "clientIp", "ip_addr", "query")
                        .firstNotNullOfOrNull { obj[it]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) }
                        .orEmpty()
                    val countryCode = listOf("country_code", "countryCode")
                        .firstNotNullOfOrNull { obj[it]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) }
                        .orEmpty()
                    val countryName = listOf("country", "country_name")
                        .firstNotNullOfOrNull { obj[it]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) }
                        .orEmpty()
                    val city = obj["city"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val isp = listOf("isp", "organization", "org")
                        .firstNotNullOfOrNull { obj[it]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) }
                        .orEmpty()

                    if (ip.isBlank() && countryCode.isBlank()) return@use null
                    ExitEndpointInfo(
                        ipAddress = ip,
                        countryCode = countryCode,
                        countryName = countryName,
                        city = city,
                        isp = isp,
                        latencyMs = latencyMs,
                        checkedAtMs = System.currentTimeMillis(),
                    )
                }
            }.getOrNull()
        }
}
