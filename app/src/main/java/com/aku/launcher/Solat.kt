package com.aku.launcher

import android.app.Activity
import android.app.AlertDialog
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread

// Waktu solat JAKIM (api.waktusolat.app), disimpan sebulan supaya jalan tanpa internet.
class Solat(private val act: Activity, private val berubah: () -> Unit) {
    private val simpanan = act.getSharedPreferences("butang", Activity.MODE_PRIVATE)
    private val zonMasa = TimeZone.getTimeZone("Asia/Kuala_Lumpur")
    private var sedangMuat = false

    val zon: String? get() = simpanan.getString("zon", null)
    var masa = Array(6) { "--:--" }
        private set
    var seterusnya = -1
        private set
    var tajuk = "Prayer times"
        private set
    var info = ""
        private set
    var siang = true
        private set

    fun kemas(bolehMuat: Boolean = true) {
        val z = zon
        val kini = Calendar.getInstance(zonMasa)
        val tahun = kini.get(Calendar.YEAR)
        val bulan = kini.get(Calendar.MONTH) + 1
        val tarikh = kini.get(Calendar.DAY_OF_MONTH)
        val data: JSONObject? = runCatching {
            val j = JSONObject(simpanan.getString("jadual", "") ?: "")
            require(j.getString("zone") == z && j.getInt("year") == tahun && j.getInt("month_number") == bulan)
            val s = j.getJSONArray("prayers")
            (0 until s.length()).map { s.getJSONObject(it) }.first { it.getInt("day") == tarikh }
        }.getOrNull()
        val sekarang = System.currentTimeMillis()
        if (data == null) {
            masa = Array(6) { "--:--" }
            seterusnya = -1
            tajuk = "Prayer times"
            info = if (z == null) "Tekan untuk pilih zon" else "Menunggu internet"
            siang = kini.get(Calendar.HOUR_OF_DAY) in 7..18
        } else {
            val f = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = zonMasa }
            val ms = KUNCI.map { data.getLong(it) * 1000L }
            masa = Array(6) { f.format(Date(ms[it])) }
            seterusnya = ms.indexOfFirst { it > sekarang }
            if (seterusnya >= 0) {
                val m = ((ms[seterusnya] - sekarang + 59_999L) / 60_000L).toInt()
                tajuk = "${NAMA[seterusnya]} ${masa[seterusnya]}"
                info = if (m < 60) "dalam $m min" else "dalam ${m / 60} j ${m % 60} min"
            } else {
                tajuk = "Isyak ${masa[5]}"
                info = "Subuh esok"
            }
            siang = sekarang >= ms[1] && sekarang < ms[4]
        }
        berubah()
        if (bolehMuat && z != null && data == null) muat(z, tahun, bulan)
    }

    private fun muat(z: String, tahun: Int, bulan: Int) {
        if (sedangMuat) return
        sedangMuat = true
        thread {
            val t = runCatching { Servis.solat("v2/solat/$z?year=$tahun&month=$bulan") }.getOrNull()
            act.runOnUiThread {
                sedangMuat = false
                if (t != null) {
                    simpanan.edit().putString("jadual", t).apply()
                    kemas(false)
                }
            }
        }
    }

    fun pilihZon() {
        Toast.makeText(act, "Memuat senarai zon...", Toast.LENGTH_SHORT).show()
        thread {
            val hasil = runCatching {
                val a = JSONArray(Servis.solat("zones"))
                (0 until a.length()).map { a.getJSONObject(it) }.map {
                    val kod = it.getString("jakimCode")
                    kod to "$kod  ${it.getString("negeri")}: ${it.getString("daerah")}"
                }
            }.getOrNull()
            act.runOnUiThread {
                if (act.isFinishing) return@runOnUiThread
                if (hasil == null) Toast.makeText(act, "Senarai zon tak dapat. Semak internet.", Toast.LENGTH_LONG).show()
                else AlertDialog.Builder(act).setTitle("Pilih zon")
                    .setItems(hasil.map { it.second }.toTypedArray()) { _, i ->
                        simpanan.edit().putString("zon", hasil[i].first).apply()
                        kemas()
                    }.show()
            }
        }
    }

    companion object {
        private val KUNCI = listOf("fajr", "syuruk", "dhuhr", "asr", "maghrib", "isha")
        val NAMA = listOf("Subuh", "Syuruk", "Zohor", "Asar", "Maghrib", "Isyak")
    }
}
