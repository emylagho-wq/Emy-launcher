package com.aku.launcher

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder

// Hidup hanya semasa navigasi, supaya GPS dan arahan suara terus jalan bila app lain dibuka.
class PanduServis : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val buka = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        @Suppress("DEPRECATION")
        val b = if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(SALURAN, "Navigation", NotificationManager.IMPORTANCE_LOW))
            Notification.Builder(this, SALURAN)
        } else Notification.Builder(this)
        startForeground(
            1, b.setSmallIcon(R.drawable.ic_nav).setContentTitle("Navigasi ke ${intent?.getStringExtra("tuju") ?: "destinasi"}")
                .setContentIntent(buka).setOngoing(true).build()
        )
        return START_NOT_STICKY
    }

    companion object {
        private const val SALURAN = "nav"
        private var hidup = false

        fun atur(act: Activity, n: Navigasi?) {
            if ((n != null) == hidup) return
            val i = Intent(act, PanduServis::class.java).putExtra("tuju", n?.laluan?.tuju?.nama)
            hidup = n != null && runCatching { if (Build.VERSION.SDK_INT >= 26) act.startForegroundService(i) else act.startService(i) }.isSuccess
            if (n == null) act.stopService(i)
        }
    }
}
