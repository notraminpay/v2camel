package com.v2camel.android.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import java.lang.ref.SoftReference

class CoreProxyOnlyService : Service(), ServiceControl {

    override fun onCreate() {
        super.onCreate()
        CoreServiceManager.serviceControl = SoftReference(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        V2CamelNotificationManager.ensureForeground(this)
        if (CoreServiceManager.isRunning()) return START_STICKY
        if (!CoreServiceManager.startCoreLoop(null)) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        CoreServiceManager.stopCoreLoop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun getService(): Service = this

    override fun stopService() {
        CoreServiceManager.stopCoreLoop()
        stopSelf()
    }
}
