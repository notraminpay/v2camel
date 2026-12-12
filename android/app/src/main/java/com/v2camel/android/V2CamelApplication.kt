package com.v2camel.android

import android.app.Application
import android.util.Log
import com.tencent.mmkv.MMKV
import com.v2camel.android.core.config.RoutingPresets
import com.v2camel.android.data.storage.StorageManager
import java.io.File
import java.io.FileOutputStream

class V2CamelApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        MMKV.initialize(this)
        StorageManager.ensureDefaults()
        ensureGeoAssetsCopied()
        if (StorageManager.getRoutingRules().isEmpty()) {
            val preset = StorageManager.getRoutingPreset()
            StorageManager.saveRoutingRules(RoutingPresets.rulesFor(preset))
        }
    }

    private fun ensureGeoAssetsCopied() {
        val targetDir = geoAssetDir(this)
        if (!targetDir.exists()) targetDir.mkdirs()
        listOf(AppConfig.GEOIP_DAT, AppConfig.GEOSITE_DAT).forEach { name ->
            val dest = File(targetDir, name)
            if (!dest.exists()) {
                runCatching {
                    assets.open(name).use { input ->
                        FileOutputStream(dest).use { output -> input.copyTo(output) }
                    }
                }.onFailure {
                    Log.w(AppConfig.TAG, "Geo asset $name not copied: ${it.message}")
                }
            }
        }
    }

    companion object {
        lateinit var instance: V2CamelApplication
            private set

        fun geoAssetDir(context: android.content.Context): File =
            File(context.filesDir, "geo_assets")
    }
}
