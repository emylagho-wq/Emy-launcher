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

// Hidup semasa navigasi, atau bila Last Parking dihidupkan, supaya GPS terus jalan bila app lain dibuka.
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
            1, b.setSmallIcon(R.drawable.ic_nav).setContentTitle(intent?.getStringExtra("tuju")?.let { "Navigasi ke $it" } ?: "Last Parking dihidupkan")
                .setContentIntent(buka).setOngoing(true).build()
        )
        return START_NOT_STICKY
    }

    companion object {
        private const val SALURAN = "nav"
        private var keadaan: String? = null     // null = tak hidup

        fun atur(act: Activity, n: Navigasi?, parkir: Boolean = false) {
            val baru = if (n != null) "nav:" + n.laluan.tuju.nama else if (parkir) "parkir" else null
            if (baru == keadaan) return
            val i = Intent(act, PanduServis::class.java)
            if (n != null) i.putExtra("tuju", n.laluan.tuju.nama)
            if (baru == null) {
                act.stopService(i)
                keadaan = null
            } else if (runCatching { if (Build.VERSION.SDK_INT >= 26) act.startForegroundService(i) else act.startService(i) }.isSuccess) keadaan = baru
        }
    }
}
