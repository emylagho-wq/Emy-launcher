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
        aktif = this
    }

    override fun onDestroy() {
        if (aktif === this) aktif = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pakej = e.packageName?.toString() ?: return
        if (pakej !in launcherAsal) return
        val kini = SystemClock.uptimeMillis()
        if (kini < jedaSampai) return
        if (kini - lepas < 800) return
        lepas = kini
        runCatching {
            startActivity(Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
        }
    }

    override fun onInterrupt() {}

    companion object {
        @Volatile private var aktif: PenjagaHome? = null
        @Volatile private var jedaSampai = 0L

        /** Matikan servis dari dalam Emy TV (tanpa perlu ke Tetapan TV). */
        fun matikan(): Boolean {
            val s = aktif ?: return false
            s.disableSelf()
            aktif = null
            return true
        }

        /** Jangan ganggu untuk seketika (contohnya semasa pengguna buka Tetapan TV). */
        fun jeda(ms: Long) { jedaSampai = SystemClock.uptimeMillis() + ms }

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
            // Hanya launcher sebenar. Aplikasi Tetapan dan setup juga ada aktiviti "HOME" simpanan
            // (FallbackHome), jadi ia mesti dikecualikan supaya Tetapan TV boleh dibuka.
            val semua = c.packageManager.queryIntentActivities(niat, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName }
                .filter { p -> "launcher" in p || "tvhome" in p }
            return (semua + DIKENALI)
                .filter { p -> p != c.packageName && p != "android" && "settings" !in p && "setup" !in p && "tungsten" !in p }
                .toSet()
        }

        fun hidup(c: Context): Boolean {
            val senarai = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val nama = ComponentName(c, PenjagaHome::class.java)
            return senarai.split(':').any { ComponentName.unflattenFromString(it) == nama }
        }
    }
}
