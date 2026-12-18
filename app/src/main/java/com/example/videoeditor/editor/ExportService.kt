package com.example.videoeditor.editor

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Keeps a user-requested export alive while the app is backgrounded. */
class ExportService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ExportNotifications.ensureChannel(this)
        val notification = ExportNotifications.progress(this, null)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                ExportNotifications.PROGRESS_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(ExportNotifications.PROGRESS_ID, notification)
        }
        return START_NOT_STICKY
    }
}
