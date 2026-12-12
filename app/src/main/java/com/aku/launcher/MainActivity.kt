package com.aku.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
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
    private val hitam = Color.parseColor("#111827")
    private val kelabu = Color.parseColor("#6B7280")
    private val cerah = Color.parseColor("#F3F4F6")
    private val aksen = Color.parseColor("#0F766E")
    private val zonMasa = TimeZone.getTimeZone("Asia/Kuala_Lumpur")

    // Nama butang dan pakej asal. Kosong = pilih sendiri.
    private val butang = listOf(
        "Waze" to "com.waze",
        "Maps" to "com.google.android.apps.maps",
        "Muzik" to "",
        "Radio" to "",
        "Bluetooth" to ""
    )

    private val kunciSolat = listOf("fajr", "syuruk", "dhuhr", "asr", "maghrib", "isha")
    private val namaSolat = listOf("Subuh", "Syuruk", "Zohor", "Asar", "Maghrib", "Isyak")
    private lateinit var kotakSolat: List<TextView>
    private lateinit var labelZon: TextView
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
        window.statusBarColor = Color.WHITE
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        val skrin = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        skrin.addView(jam("HH:mm", 52f, hitam))
        skrin.addView(jam("EEEE, d MMMM", 18f, kelabu))
        skrin.addView(Kereta(this), LinearLayout.LayoutParams(-1, 0, 1.3f))

        val barisSolat = LinearLayout(this)
        barisSolat.setOnClickListener { pilihZon() }
        kotakSolat = namaSolat.map {
            val t = TextView(this)
            t.textSize = 20f
            t.gravity = Gravity.CENTER
            t.setPadding(0, dp(8), 0, dp(8))
            barisSolat.addView(t, jarak(0, -2, 1f))
            t
        }
        skrin.addView(barisSolat)

        labelZon = TextView(this).apply {
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(kelabu)
            setPadding(0, dp(4), 0, dp(8))
            setOnClickListener { pilihZon() }
        }
        skrin.addView(labelZon)

        val semua = butang.map { (nama, asal) ->
            kotak(nama, { bukaButang(nama, asal) }, { pilihApp { simpan(nama, it) } })
        } + kotak("Semua App", { pilihApp { buka(it) } }, { startActivity(Intent(Settings.ACTION_SETTINGS)) })

        semua.chunked(3).forEach { kumpulan ->
            val baris = LinearLayout(this)
            kumpulan.forEach { b -> baris.addView(b, jarak(0, -1, 1f)) }
            skrin.addView(baris, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        setContentView(skrin)
    }

    override fun onResume() {
        super.onResume()
        pemasa.post(kemaskini)
    }

    override fun onPause() {
        pemasa.removeCallbacks(kemaskini)
        super.onPause()
    }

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

        val seterusnya = if (data == null) -1 else
            kunciSolat.indexOfFirst { data.getLong(it) * 1000 > System.currentTimeMillis() }.coerceAtLeast(0)
        val format = SimpleDateFormat("HH:mm", Locale.US)
        format.timeZone = zonMasa

        kotakSolat.forEachIndexed { i, t ->
            val masa = if (data == null) "--:--" else format.format(Date(data.getLong(kunciSolat[i]) * 1000))
            t.text = "${namaSolat[i]}\n$masa"
            t.setTextColor(if (i == seterusnya) Color.WHITE else hitam)
            t.background = bulat(if (i == seterusnya) aksen else cerah)
        }
        labelZon.text = when {
            zon == null -> "Tekan di sini untuk pilih zon waktu solat"
            data == null -> "Zon $zon: menunggu jadual (perlu internet)"
            else -> "Zon $zon, data JAKIM. Tekan untuk tukar."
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

    private fun jam(corak: String, besar: Float, warna: Int) = TextClock(this).apply {
        format12Hour = corak
        format24Hour = corak
        textSize = besar
        setTextColor(warna)
        gravity = Gravity.CENTER
    }

    private fun bulat(warna: Int) = GradientDrawable().apply {
        setColor(warna)
        cornerRadius = dp(16).toFloat()
    }

    private fun jarak(lebar: Int, tinggi: Int, berat: Float) =
        LinearLayout.LayoutParams(lebar, tinggi, berat).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) }

    private fun kotak(nama: String, tekan: () -> Unit, tahan: () -> Unit) = Button(this).apply {
        text = nama
        textSize = 24f
        isAllCaps = false
        setTextColor(if (nama == "Semua App") aksen else hitam)
        background = RippleDrawable(ColorStateList.valueOf(Color.LTGRAY), bulat(cerah), null)
        stateListAnimator = null
        setOnClickListener { tekan() }
        setOnLongClickListener { tahan(); true }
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

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    // Ini skrin Home, jadi butang back tak buat apa-apa
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}
}
