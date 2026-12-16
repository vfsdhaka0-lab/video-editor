package com.example.videoeditor.editor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.videoeditor.MainActivity

/** Notifications for the background export: live progress, then "finished" with a tap-to-play. */
object ExportNotifications {
    private const val CHANNEL_ID = "export"
    const val PROGRESS_ID = 4201
    private const val DONE_ID = 4202

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Video export", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    /** [percent] null means "preparing". */
    fun progress(context: Context, percent: Int?): Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Exporting video")
            .setContentText(if (percent == null) "Preparing…" else "$percent%")
            .setProgress(100, percent ?: 0, percent == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(context))
            .build()

    fun updateProgress(context: Context, percent: Int) = post(context, PROGRESS_ID, progress(context, percent))

    fun finished(context: Context, success: Boolean, text: String, videoUri: String?) {
        val tap = if (success && videoUri != null) {
            PendingIntent.getActivity(
                context, 1,
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(Uri.parse(videoUri), "video/mp4")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        } else {
            openApp(context)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(if (success) "Export finished" else "Export failed")
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .build()
        post(context, DONE_ID, notification)
    }

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun post(context: Context, id: Int, notification: Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // Notification permission was refused: the export still runs, just without a notification.
        }
    }
}
