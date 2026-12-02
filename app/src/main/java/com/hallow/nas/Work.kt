// Hallow NAS for Android - the background check, with WorkManager (no Google services): every 30 minutes (Android may run it anywhere in
// the last 15 of them, batched with other apps' work - battery friendly), only with a network, it asks the agent for its status, keeps
// Hallow Hub's facts up to date and notifies new alerts. While the app is open, a long-poll (MainActivity) brings alerts at once instead.
package com.hallow.nas

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

object Work {
    const val NAME = "nas-check"
    const val EVERY_MIN = 30L
    const val FLEX_MIN = 15L

    fun schedule(ctx: Context) {
        val r = PeriodicWorkRequestBuilder<CheckWorker>(EVERY_MIN, TimeUnit.MINUTES, FLEX_MIN, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, r)
    }
    fun cancel(ctx: Context) { WorkManager.getInstance(ctx).cancelUniqueWork(NAME) }
}

class CheckWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        if (!Stores.settings(applicationContext).paired) return Result.success()
        Nas.refresh(applicationContext)
        return Result.success()
    }
}
