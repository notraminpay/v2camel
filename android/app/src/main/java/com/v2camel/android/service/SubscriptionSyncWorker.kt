package com.v2camel.android.service

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.v2camel.android.data.storage.StorageManager
import com.v2camel.android.telemetry.SubscriptionFetcher
import java.util.concurrent.TimeUnit

class SubscriptionSyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val subs = StorageManager.getSubscriptions().filter { it.enabled && it.autoUpdate && it.url.isNotBlank() }
        subs.forEach { SubscriptionFetcher.updateSubscription(it) }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "v2camel_sub_auto_sync"

        fun schedule(context: Context, intervalMinutes: Long = 1440L) {
            val req = PeriodicWorkRequestBuilder<SubscriptionSyncWorker>(
                intervalMinutes.coerceAtLeast(15L), TimeUnit.MINUTES
            ).setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            ).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}
