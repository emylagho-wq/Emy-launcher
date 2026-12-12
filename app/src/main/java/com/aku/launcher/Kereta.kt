package com.aku.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.Toast
import java.util.UUID
import kotlin.concurrent.thread
import kotlin.math.cos
import kotlin.math.sin

// Laju ikut GPS. RPM ikut adapter OBD (ELM327 Bluetooth).
class Kereta(private val act: Activity) : View(act), LocationListener {

    private val simpanan = act.getSharedPreferences("kereta", Context.MODE_PRIVATE)
    private val gps = act.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private var laju = 0f
    @Volatile private var rpm = -1
    @Volatile private var soket: BluetoothSocket? = null
    private var utas: Thread? = null
    private var masaGps = 0L
    private var masaLukis = 0L
    private var gerak = 0f
    private var dahMinta = false

    private val badan = Path().apply {
        moveTo(2f, 8f); lineTo(2f, 19f); lineTo(9f, 32f)
        quadTo(11f, 35f, 18f, 35f); lineTo(50f, 35f)
        quadTo(60f, 34f, 73f, 23f); lineTo(92f, 19f)
        quadTo(99f, 17f, 99f, 11f); lineTo(98f, 8f); close()
    }
    private val tingkap = Path().apply {
        moveTo(11f, 23f); lineTo(15f, 31f); lineTo(38f, 31f); lineTo(38f, 23f); close()
        moveTo(41f, 23f); lineTo(41f, 31f); lineTo(53f, 31f)
        quadTo(60f, 30f, 68f, 23f); close()
    }

    init {
        setOnClickListener { pilihObd() }
    }

    override fun onWindowFocusChanged(fokus: Boolean) {
        super.onWindowFocusChanged(fokus)
        if (fokus) {
            mulaGps()
            mulaObd()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) henti()
    }

    private fun henti() {
        gps.removeUpdates(this)
        val lama = soket
        soket = null
        runCatching { lama?.close() }
    }

    private fun mulaGps() {
        if (act.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (!dahMinta) {
                dahMinta = true
                act.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
            }
            return
        }
        runCatching { gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, this) }
    }

    override fun onLocationChanged(location: Location) {
        val v = location.speed * 3.6f
        laju = if (location.hasSpeed() && v > 3f) v else 0f
        masaGps = SystemClock.uptimeMillis()
        invalidate()
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    private fun mulaObd() {
        if (utas?.isAlive == true) return
        val alamat = simpanan.getString("obd", null) ?: return
        val bt = BluetoothAdapter.getDefaultAdapter() ?: return
        utas = thread {
            var s: BluetoothSocket? = null
            try {
                val sambungan = bt.getRemoteDevice(alamat)
                    .createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"))
                s = sambungan
                soket = sambungan
                sambungan.connect()
                fun hantar(arahan: String): String {
                    sambungan.outputStream.write("$arahan\r".toByteArray())
                    val jawab = StringBuilder()
                    while (true) {
                        val c = sambungan.inputStream.read()
                        if (c < 0 || c == '>'.code) break
                        jawab.append(c.toChar())
                    }
                    return jawab.toString().replace(Regex("\\s"), "")
                }
                listOf("ATZ", "ATE0", "ATSP0").forEach { hantar(it) }
                while (soket === sambungan) {
                    val j = hantar("010C")
                    val i = j.indexOf("410C")
                    val n = if (i >= 0 && j.length >= i + 8) j.substring(i + 4, i + 8).toIntOrNull(16) else null
                    rpm = if (n != null) n / 4 else -1
                    postInvalidate()
                    Thread.sleep(300)
                }
            } catch (e: Exception) {
                // adapter tiada atau sambungan terputus
            } finally {
                runCatching { s?.close() }
                rpm = -1
                postInvalidate()
            }
        }
    }

    private fun pilihObd() {
        val alat = BluetoothAdapter.getDefaultAdapter()?.bondedDevices?.toList().orEmpty()
        if (alat.isEmpty()) {
            Toast.makeText(act, "Pair adapter OBD dulu dalam Bluetooth player", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(act)
            .setTitle("Pilih adapter OBD")
            .setItems(alat.map { it.name ?: it.address }.toTypedArray()) { _, i ->
                simpanan.edit().putString("obd", alat[i].address).apply()
                henti()
                mulaGps()
                postDelayed({ mulaObd() }, 1000)
            }
            .show()
    }

    override fun onDraw(c: Canvas) {
        val kini = SystemClock.uptimeMillis()
        val dt = (kini - masaLukis).coerceAtMost(50L) / 1000f
        masaLukis = kini
        if (kini - masaGps > 4000) laju = 0f
        gerak = (gerak + laju * dt * 4f) % 3600f

        val w = width.toFloat()
        val h = height.toFloat()
        val s = minOf(w * 0.4f / 100f, h * 0.9f / 38f)
        val kiri = (w - 100f * s) / 2f
        val tanah = h * 0.92f

        // garisan jalan
        cat.style = Paint.Style.FILL
        cat.color = Color.parseColor("#D1D5DB")
        val langkah = 24f * s
        var x = -((gerak * s) % langkah)
        while (x < w) {
            c.drawRect(x, tanah, x + langkah * 0.6f, tanah + h * 0.03f, cat)
            x += langkah
        }

        // hatchback hitam
        c.save()
        c.translate(kiri, tanah)
        c.scale(s, -s)
        cat.color = Color.parseColor("#111111")
        c.drawPath(badan, cat)
        cat.color = Color.parseColor("#CBD5E1")
        c.drawPath(tingkap, cat)
        cat.color = Color.parseColor("#F59E0B")
        c.drawRect(93f, 14f, 97f, 16f, cat)
        cat.color = Color.parseColor("#DC2626")
        c.drawRect(2f, 14f, 5f, 19f, cat)
        for (pusat in listOf(21f, 79f)) {
            cat.color = Color.WHITE
            c.drawCircle(pusat, 8f, 9.5f, cat)
            cat.color = Color.parseColor("#374151")
            c.drawCircle(pusat, 8f, 8f, cat)
            cat.color = Color.parseColor("#D1D5DB")
            c.drawCircle(pusat, 8f, 5f, cat)
            cat.color = Color.parseColor("#374151")
            cat.strokeWidth = 1.2f
            for (k in 0 until 5) {
                val a = -gerak / 8f + k * 1.2566f
                c.drawLine(pusat, 8f, pusat + 5f * cos(a), 8f + 5f * sin(a), cat)
            }
        }
        c.restore()

        cat.textAlign = Paint.Align.CENTER
        val gelap = Color.parseColor("#111827")
        nombor(c, kiri / 2f, laju.toInt().toString(), "km/j", gelap)
        val r = rpm
        nombor(
            c, w - kiri / 2f,
            if (r < 0) "--" else r.toString(),
            if (r < 0) "RPM, tekan untuk sambung" else "RPM",
            if (r > 5500) Color.parseColor("#DC2626") else gelap
        )

        if (laju > 0f) postInvalidateOnAnimation()
    }

    private fun nombor(c: Canvas, x: Float, nilai: String, label: String, warna: Int) {
        cat.color = warna
        cat.textSize = height * 0.36f
        c.drawText(nilai, x, height * 0.52f, cat)
        cat.color = Color.parseColor("#6B7280")
        cat.textSize = height * 0.13f
        c.drawText(label, x, height * 0.76f, cat)
    }
}
