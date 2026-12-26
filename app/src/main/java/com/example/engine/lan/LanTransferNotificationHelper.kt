package com.example.engine.lan

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Silent, ongoing Android notification updater for CachyOS LAN model PULL and PUSH transfers.
 * Safe when POST_NOTIFICATIONS is denied on Android 13+ (falls back cleanly to in-app UI).
 */
class LanTransferNotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "hanflow_lan_transfers"
        private const val NOTIFICATION_ID = 47821
    }

    private val notificationManager: NotificationManagerCompat = NotificationManagerCompat.from(context)

    init {
        ensureChannel()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "CachyOS Model Transfers",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Progress updates for pulling and pushing models to your CachyOS LAN Node"
                    setShowBadge(false)
                }
                mgr.createNotificationChannel(channel)
            }
        }
    }

    private fun canNotify(): Boolean {
        if (!notificationManager.areNotificationsEnabled()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showProgress(progress: TransferProgress) {
        if (!canNotify()) return
        val isPull = progress.direction == TransferDirection.PULL
        val title = if (isPull) {
            "Pulling on CachyOS: ${progress.activeFileName}"
        } else {
            "Pushing to CachyOS: ${progress.activeFileName}"
        }
        val sizePart = if (progress.totalBytes > 0L) {
            "${LanHandshakeSigner.formatBytesCompact(progress.bytesTransferred)} / ${LanHandshakeSigner.formatBytesCompact(progress.totalBytes)}"
        } else if (progress.bytesTransferred > 0L) {
            LanHandshakeSigner.formatBytesCompact(progress.bytesTransferred)
        } else {
            progress.statusText
        }
        val contentText = buildList {
            if (sizePart.isNotBlank()) add(sizePart)
            if (progress.percent != null) add("${progress.percent}%")
            if (progress.speedLabel.isNotBlank()) add(progress.speedLabel)
        }.joinToString(" • ").ifBlank { progress.statusText }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(if (isPull) android.R.drawable.stat_sys_download else android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        if (progress.percent != null) {
            builder.setProgress(100, progress.percent.coerceIn(0, 100), false)
        } else {
            builder.setProgress(0, 0, true)
        }
        runCatching { notificationManager.notify(NOTIFICATION_ID, builder.build()) }
    }

    fun showComplete(title: String, message: String) {
        if (!canNotify()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(message)
            .setOnlyAlertOnce(true)
            .setOngoing(false)
            .setAutoCancel(true)
            .setProgress(0, 0, false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
    }

    fun showFailure(title: String, message: String) {
        if (!canNotify()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setOnlyAlertOnce(true)
            .setOngoing(false)
            .setAutoCancel(true)
            .setProgress(0, 0, false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
    }

    fun dismiss() {
        runCatching { notificationManager.cancel(NOTIFICATION_ID) }
    }
}
