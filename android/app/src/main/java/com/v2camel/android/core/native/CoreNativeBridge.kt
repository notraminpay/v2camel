package com.v2camel.android.core.native

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.v2camel.android.AppConfig
import com.v2camel.android.V2CamelApplication
import go.Seq
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean

object CoreNativeBridge {
    private val initialized = AtomicBoolean(false)

    fun initCoreEnv(context: Context) {
        if (initialized.compareAndSet(false, true)) {
            runCatching {
                Seq.setContext(context.applicationContext)
                val assetPath = V2CamelApplication.geoAssetDir(context).absolutePath
                val rawId = runCatching {
                    Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
                }.getOrNull().orEmpty().ifBlank { "${Build.BRAND}-${Build.MODEL}" }
                // Xray common/xudp requires xray.xudp.basekey to decode to exactly 32 bytes (Base64 RawURL)
                val sha256 = MessageDigest.getInstance("SHA-256").digest(rawId.toByteArray(Charsets.UTF_8))
                val xudpBaseKey = Base64.getUrlEncoder().withoutPadding().encodeToString(sha256)
                Libv2ray.initCoreEnv(assetPath, xudpBaseKey)
                Log.i(AppConfig.TAG, "CoreNativeBridge initialized: ${getCoreVersion()}")
            }.onFailure {
                initialized.set(false)
                Log.e(AppConfig.TAG, "Failed to init core env", it)
            }
        }
    }

    fun getCoreVersion(): String = runCatching { Libv2ray.checkVersionX() }.getOrDefault("Xray-core")

    fun newCoreController(callback: CoreCallbackHandler): CoreController =
        Libv2ray.newCoreController(callback)

    fun measureOutboundDelay(configJson: String, testUrl: String): Long =
        runCatching { Libv2ray.measureOutboundDelay(configJson, testUrl) }.getOrDefault(-1L)

    fun fetchTlsCertSha256(address: String, port: Int, serverName: String): String =
        runCatching {
            val req = """{"address":"$address","port":$port,"serverName":"$serverName","timeoutMs":5000}"""
            Libv2ray.fetchTlsCertSha256(req)
        }.getOrDefault("")
}
