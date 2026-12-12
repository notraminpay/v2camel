package com.v2camel.android.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.v2camel.android.AppConfig
import com.v2camel.android.MainActivity
import com.v2camel.android.R
import com.v2camel.android.data.model.TelemetrySnapshot
import com.v2camel.android.util.FormatUtil

object V2CamelNotificationManager {

    private var builder: NotificationCompat.Builder? = null

    fun ensureForeground(service: Service, title: String = "V2Camel") {
        val notif = buildNotification(service, title, "Preparing secure tunnel…")
        service.startForeground(AppConfig.NOTIF_ID, notif)
    }

    fun updateConnected(service: Service, serverName: String, stats: TelemetrySnapshot? = null) {
        val body = if (stats != null) {
            val down = FormatUtil.formatSpeed(stats.totalDownBps)
            val up = FormatUtil.formatSpeed(stats.totalUpBps)
            val total = FormatUtil.formatBytes(stats.sessionTotalBytes)
            "↓ $down  ·  ↑ $up  ·  Total $total"
        } else {
            "Connected · Protected"
        }
        val notif = buildNotification(service, serverName.ifBlank { "V2Camel" }, body)
        val nm = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(AppConfig.NOTIF_ID, notif)
    }

    fun cancel(service: Service) {
        runCatching { service.stopForeground(Service.STOP_FOREGROUND_REMOVE) }
        builder = null
    }

    private fun buildNotification(service: Service, title: String, content: String): Notification {
        ensureChannel(service)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        val openApp = PendingIntent.getActivity(
            service, 0, Intent(service, MainActivity::class.java), flags
        )
        val stopIntent = Intent(AppConfig.ACTION_DAEMON_CMD).apply {
            `package` = AppConfig.PACKAGE_NAME
            putExtra(AppConfig.EXTRA_KEY, AppConfig.MSG_STOP_SERVICE)
        }
        val stopPi = PendingIntent.getBroadcast(service, 1, stopIntent, flags)

        val restartIntent = Intent(AppConfig.ACTION_DAEMON_CMD).apply {
            `package` = AppConfig.PACKAGE_NAME
            putExtra(AppConfig.EXTRA_KEY, AppConfig.MSG_RESTART_SERVICE)
        }
        val restartPi = PendingIntent.getBroadcast(service, 2, restartIntent, flags)

        val b = (builder ?: NotificationCompat.Builder(service, AppConfig.NOTIF_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_camel)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)
            .addAction(0, service.getString(R.string.notif_action_stop), stopPi)
            .addAction(0, service.getString(R.string.notif_action_restart), restartPi)
            .also { builder = it })

        return b.setContentTitle(title).setContentText(content).build()
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(AppConfig.NOTIF_CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    AppConfig.NOTIF_CHANNEL_ID,
                    context.getString(R.string.notif_channel_vpn),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }
}
