package com.aku.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.FrameLayout
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private val simpanan by lazy { getSharedPreferences("butang", MODE_PRIVATE) }
    private val zonMasa = TimeZone.getTimeZone("Asia/Kuala_Lumpur")
    private lateinit var papan: Kereta
    private lateinit var adegan: Adegan3D

    // Nama butang dan pakej asal. Kosong = pilih sendiri.
    // Urutan sama dengan dok: Waze, Maps, Muzik, Radio, Bluetooth. (Semua App ialah butang ke-6.)
    private val butang = listOf(
        "Waze" to "com.waze",
        "Maps" to "com.google.android.apps.maps",
        "Muzik" to "",
        "Radio" to "",
        "Bluetooth" to ""
    )

    private val kunciSolat = listOf("fajr", "syuruk", "dhuhr", "asr", "maghrib", "isha")
    private var sedangMuat = false

    private val pemasa = Handler(Looper.getMainLooper())
    private val kemaskini = object : Runnable {
        override fun run() {
            paparSolat()
            pemasa.postDelayed(this, 30_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.decorView.systemUiVisibility = 0

        adegan = Adegan3D(this)
        papan = Kereta(this)
        papan.adegan = adegan
        papan.bilaZon = { pilihZon() }
        papan.bilaSlot = { i, lama -> ketikSlot(i, lama) }
        muatIkon()
        val skrin = FrameLayout(this)
        skrin.addView(adegan, FrameLayout.LayoutParams(-1, -1))
        skrin.addView(papan, FrameLayout.LayoutParams(-1, -1))
        setContentView(skrin)
    }

    override fun onResume() {
        super.onResume()
        adegan.onResume()
        muatIkon()
        pemasa.post(kemaskini)
    }

    override fun onPause() {
        pemasa.removeCallbacks(kemaskini)
        adegan.onPause()
        super.onPause()
    }

    // ===== Dok app =====

    private fun ketikSlot(i: Int, lama: Boolean) {
        if (i == 5) {
            if (lama) runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            else pilihApp { buka(it) }
            return
        }
        val nama = butang[i].first
        val asal = butang[i].second
        if (lama) pilihApp { simpan(nama, it) } else bukaButang(nama, asal)
    }

    private fun muatIkon() {
        val senarai = arrayOfNulls<Drawable>(6)
        for (i in butang.indices) {
            val pakej = simpanan.getString(butang[i].first, butang[i].second) ?: butang[i].second
            if (pakej.isNotEmpty() && packageManager.getLaunchIntentForPackage(pakej) != null) {
                senarai[i] = runCatching { packageManager.getApplicationIcon(pakej) }.getOrNull()
            }
        }
        papan.ikon = senarai
        papan.invalidate()
    }

    private fun bukaButang(nama: String, asal: String) {
        val pakej = simpanan.getString(nama, asal) ?: asal
        if (!buka(pakej)) pilihApp { simpan(nama, it) }
    }

    private fun buka(pakej: String): Boolean {
        val niat = packageManager.getLaunchIntentForPackage(pakej) ?: return false
        startActivity(niat)
        return true
    }

    private fun simpan(nama: String, pakej: String) {
        simpanan.edit().putString(nama, pakej).apply()
        Toast.makeText(this, "$nama disimpan. Tekan lagi untuk buka.", Toast.LENGTH_SHORT).show()
        muatIkon()
    }

    private fun pilihApp(bila: (String) -> Unit) {
        val cari = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(cari, 0)
            .filter { it.activityInfo.packageName != packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        val nama = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Pilih app")
            .setItems(nama) { _, i -> bila(apps[i].activityInfo.packageName) }
            .show()
    }

    // ===== Waktu solat =====

    private fun paparSolat(bolehMuat: Boolean = true) {
        val zon = simpanan.getString("zon", null)
        val kini = Calendar.getInstance(zonMasa)
        val tahun = kini.get(Calendar.YEAR)
        val bulan = kini.get(Calendar.MONTH) + 1
        val tarikh = kini.get(Calendar.DAY_OF_MONTH)

        val data: JSONObject? = runCatching {
            val j = JSONObject(simpanan.getString("jadual", "") ?: "")
            require(j.getString("zone") == zon && j.getInt("year") == tahun && j.getInt("month_number") == bulan)
            val senarai = j.getJSONArray("prayers")
            (0 until senarai.length()).map { senarai.getJSONObject(it) }.first { it.getInt("day") == tarikh }
        }.getOrNull()

        val sekarang = System.currentTimeMillis()
        papan.zon = zon
        if (data == null) {
            papan.solat = Array(6) { "--:--" }
            papan.seterusnya = -1
            papan.minit = 0
            papan.siang = kini.get(Calendar.HOUR_OF_DAY) in 7..18
        } else {
            val format = SimpleDateFormat("HH:mm", Locale.US)
            format.timeZone = zonMasa
            papan.solat = Array(6) { format.format(Date(data.getLong(kunciSolat[it]) * 1000L)) }
            val idx = kunciSolat.indexOfFirst { data.getLong(it) * 1000L > sekarang }
            if (idx >= 0) {
                papan.seterusnya = idx
                papan.minit = ((data.getLong(kunciSolat[idx]) * 1000L - sekarang + 59_999L) / 60_000L).toInt()
            } else {
                papan.seterusnya = 0
                papan.minit = -1
            }
            papan.siang = sekarang >= data.getLong("syuruk") * 1000L && sekarang < data.getLong("maghrib") * 1000L
        }
        papan.invalidate()
        if (bolehMuat && zon != null && data == null) muatJadual(zon, tahun, bulan)
    }

    private fun baca(laluan: String): String {
        val c = URL("https://api.waktusolat.app/$laluan").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    private fun muatJadual(zon: String, tahun: Int, bulan: Int) {
        if (sedangMuat) return
        sedangMuat = true
        thread {
            val teks = runCatching { baca("v2/solat/$zon?year=$tahun&month=$bulan") }.getOrNull()
            runOnUiThread {
                sedangMuat = false
                if (teks != null) {
                    simpanan.edit().putString("jadual", teks).apply()
                    paparSolat(false)
                }
            }
        }
    }

    private fun pilihZon() {
        Toast.makeText(this, "Memuat senarai zon...", Toast.LENGTH_SHORT).show()
        thread {
            val hasil = runCatching {
                val a = JSONArray(baca("zones"))
                (0 until a.length()).map { a.getJSONObject(it) }.map {
                    val kod = it.getString("jakimCode")
                    kod to "$kod  ${it.getString("negeri")}: ${it.getString("daerah")}"
                }
            }.getOrNull()
            runOnUiThread {
                if (hasil == null) {
                    Toast.makeText(this, "Senarai zon tak dapat. Semak internet.", Toast.LENGTH_LONG).show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("Pilih zon")
                        .setItems(hasil.map { it.second }.toTypedArray()) { _, i ->
                            simpanan.edit().putString("zon", hasil[i].first).apply()
                            paparSolat()
                        }
                        .show()
                }
            }
        }
    }

    // Ini skrin Home, jadi butang back tak buat apa-apa
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}
}
