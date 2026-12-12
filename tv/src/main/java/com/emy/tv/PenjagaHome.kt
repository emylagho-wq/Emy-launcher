package com.emy.tv

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

// "Penjaga" butang Home: Google TV tak benarkan tukar launcher dari Tetapan, jadi bila skrin
// utama asal TV muncul (contohnya selepas butang Home ditekan), servis ini terus membuka Emy TV.
// Ia hanya melihat NAMA PAKEJ tetingkap yang dibuka, bukan kandungan skrin.
class PenjagaHome : AccessibilityService() {
    private var launcherAsal: Set<String> = emptySet()
    private var lepas = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        launcherAsal = cariLauncherAsal(this)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pakej = e.packageName?.toString() ?: return
        if (pakej !in launcherAsal) return
        val kini = SystemClock.uptimeMillis()
        if (kini - lepas < 800) return
        lepas = kini
        runCatching {
            startActivity(Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
        }
    }

    override fun onInterrupt() {}

    companion object {
        // Launcher asal yang biasa ada pada Google TV / Android TV / Mi TV
        private val DIKENALI = setOf(
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher",
            "com.mitv.tvhome",
            "com.mitv.tvhome.atv",
        )

        fun cariLauncherAsal(c: Context): Set<String> {
            val niat = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val semua = c.packageManager.queryIntentActivities(niat, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName }
            return (semua + DIKENALI).filter { it != c.packageName }.toSet()
        }

        fun hidup(c: Context): Boolean {
            val senarai = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val nama = ComponentName(c, PenjagaHome::class.java)
            return senarai.split(':').any { ComponentName.unflattenFromString(it) == nama }
        }
    }
}
