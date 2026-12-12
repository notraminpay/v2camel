package com.v2camel.android.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.v2camel.android.data.storage.StorageManager

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (StorageManager.isAutoStartOnBoot() &&
                !StorageManager.getSelectedProfileId().isNullOrBlank() &&
                VpnService.prepare(context) == null
            ) {
                CoreServiceManager.startV2CamelService(context)
            }
        }
    }
}
