// Hallow NAS for Android - notifications, on one channel, "NAS alerts". The words come from AlertBook.words (the alert's kind and level
// only), so a notification never holds a container, file, folder, path, drive name or address; the details are in the app, after unlocking.
// Shown as private on the lock screen.
package com.hallow.nas

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hallow.nas.core.Alert
import com.hallow.nas.core.AlertBook

object Notices {
    const val ALERTS = "nas-alerts"
    private const val MORE_ID = 4242

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(ALERTS, "NAS alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "A volume nearly full or filling up, a drive warning, a container down, a Hallow service down, a backup overdue, your NAS not answering"
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        })
    }

    fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun open(ctx: Context) = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).putExtra("tab", "alerts").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun build(ctx: Context, text: String, `when`: Long?) = NotificationCompat.Builder(ctx, ALERTS).setSmallIcon(R.drawable.ic_stat_nas).setContentTitle("Hallow NAS")
        .setContentText(text).setAutoCancel(true).setContentIntent(open(ctx)).setColor(0xFFF07820.toInt()).setCategory(NotificationCompat.CATEGORY_STATUS)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(NotificationCompat.Builder(ctx, ALERTS).setSmallIcon(R.drawable.ic_stat_nas)
            .setContentTitle("Hallow NAS").setContentText("Something on your NAS needs a look").setColor(0xFFF07820.toInt()).build())
        .apply { if (`when` != null && `when` > 0) { setWhen(`when`); setShowWhen(true) } }

    @android.annotation.SuppressLint("MissingPermission")
    fun alerts(ctx: Context, items: List<Alert>, more: Int) {
        if (!canPost(ctx) || items.isEmpty()) return
        val nm = NotificationManagerCompat.from(ctx)
        for (a in items) nm.notify(("alert:" + a.id).hashCode(), build(ctx, AlertBook.words(a), a.since).build())
        if (more > 0) nm.notify(MORE_ID, build(ctx, AlertBook.moreWords(more), null).build())
    }

    fun clear(ctx: Context) = NotificationManagerCompat.from(ctx).cancelAll()
    /** 1.1: one alert's notification (the agent answers again) */
    fun cancel(ctx: Context, alertId: String) = NotificationManagerCompat.from(ctx).cancel(("alert:" + alertId).hashCode())
}
