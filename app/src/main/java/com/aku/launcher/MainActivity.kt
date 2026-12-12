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
import android.view.View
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
    private var kereta: Kereta? = null
    private var adegan: Adegan3D? = null
    private var papan: Papan? = null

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

        pasangSkrin()
    }

    override fun onResume() {
        super.onResume()
        adegan?.onResume()
        muatIkon()
        pemasa.post(kemaskini)
    }

    override fun onPause() {
        pemasa.removeCallbacks(kemaskini)
        adegan?.onPause()
        super.onPause()
    }

    // ===== Gaya skrin: "merah" (widget) atau "3d" (kereta 3D) =====

    private fun pasangSkrin() {
        val gaya = simpanan.getString("gaya", "merah")
        val skrin = FrameLayout(this)
        kereta = null
        adegan = null
        papan = null
        if (gaya == "3d") {
            window.decorView.systemUiVisibility = 0
            val a = Adegan3D(this)
            val k = Kereta(this)
            k.adegan = a
            k.bilaZon = { pilihZon() }
            k.bilaSlot = { i, lama -> ketikSlot(i, lama) }
            k.bilaTukar = { tukarGaya() }
            skrin.addView(a, FrameLayout.LayoutParams(-1, -1))
            skrin.addView(k, FrameLayout.LayoutParams(-1, -1))
            adegan = a
            kereta = k
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            val p = Papan(this)
            p.bilaZon = { pilihZon() }
            p.bilaSlot = { i, lama -> ketikSlot(i, lama) }
            p.bilaTukar = { tukarGaya() }
            skrin.addView(p, FrameLayout.LayoutParams(-1, -1))
            papan = p
        }
        setContentView(skrin)
        muatIkon()
        paparSolat(false)
    }

    private fun tukarGaya() {
        val baru = if (simpanan.getString("gaya", "merah") == "3d") "merah" else "3d"
        AlertDialog.Builder(this)
            .setTitle("Tukar gaya skrin?")
            .setMessage(if (baru == "3d") "Tukar ke gaya kereta 3D." else "Tukar ke gaya widget merah.")
            .setPositiveButton("Tukar") { _, _ ->
                simpanan.edit().putString("gaya", baru).apply()
                adegan?.onPause()
                pasangSkrin()
                adegan?.onResume()
            }
            .setNegativeButton("Batal", null)
            .show()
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
        kereta?.let { it.ikon = senarai; it.invalidate() }
        papan?.let { it.ikon = senarai; it.invalidate() }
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
        var masa = Array(6) { "--:--" }
        var seterusnya = -1
        var minit = 0
        var siang = kini.get(Calendar.HOUR_OF_DAY) in 7..18
        if (data != null) {
            val format = SimpleDateFormat("HH:mm", Locale.US)
            format.timeZone = zonMasa
            masa = Array(6) { format.format(Date(data.getLong(kunciSolat[it]) * 1000L)) }
            val idx = kunciSolat.indexOfFirst { data.getLong(it) * 1000L > sekarang }
            if (idx >= 0) {
                seterusnya = idx
                minit = ((data.getLong(kunciSolat[idx]) * 1000L - sekarang + 59_999L) / 60_000L).toInt()
            } else {
                seterusnya = 0
                minit = -1
            }
            siang = sekarang >= data.getLong("syuruk") * 1000L && sekarang < data.getLong("maghrib") * 1000L
        }
        kereta?.let {
            it.zon = zon
            it.solat = masa
            it.seterusnya = seterusnya
            it.minit = minit
            it.siang = siang
            it.invalidate()
        }
        papan?.let {
            it.zon = zon
            it.solat = masa
            it.seterusnya = seterusnya
            it.minit = minit
            it.invalidate()
        }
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
