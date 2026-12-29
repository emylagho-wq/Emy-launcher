package com.aku.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import java.util.UUID
import kotlin.concurrent.thread

// Lokasi, laju dan rekod perjalanan dari GPS. Data enjin dari adapter OBD (ELM327 Bluetooth).
class Penderia(private val act: Activity, private val berubah: () -> Unit) : LocationListener {

    var bilaLokasi: (Location) -> Unit = {}
    var lokasi: Location? = null
        private set
    val adaGps get() = SystemClock.uptimeMillis() - masaGps < 6000L

    private val simpanan = act.getSharedPreferences("kereta", Context.MODE_PRIVATE)
    private val gps = act.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val utama = Handler(Looper.getMainLooper())
    private val semak = Runnable { berubah() }

    var laju = 0f
        private set
        get() = if (SystemClock.uptimeMillis() - masaGps > 4000L) 0f else field
    val brek get() = SystemClock.uptimeMillis() < brekSehingga
    @Volatile var rpm = -1
        private set
    @Volatile var suhu: Int? = null
        private set
    @Volatile var minyak: Int? = null
        private set
    @Volatile var penyejuk: Int? = null
        private set
    @Volatile var volt: String? = null
        private set

    // Trip sejak direset
    var jarakTrip = simpanan.getFloat("trip", 0f)
        private set
    var masaTrip = simpanan.getLong("masa_trip", 0L)
        private set

    fun resetTrip() {
        jarakTrip = 0f
        masaTrip = 0L
        simpanTrip()
        berubah()
    }

    private fun simpanTrip() = simpanan.edit().putFloat("trip", jarakTrip).putLong("masa_trip", masaTrip).apply()

    // Lokasi terakhir disimpan supaya peta tak bermula dari kosong
    fun terakhir(): Location = lokasi ?: Location("simpanan").apply {
        latitude = simpanan.getFloat("lat", 3.1390f).toDouble()
        longitude = simpanan.getFloat("lon", 101.6869f).toDouble()
    }

    @Volatile private var soket: BluetoothSocket? = null
    private var utas: Thread? = null
    private var masaGps = -100000L
    private var brekSehingga = 0L
    private var dahMinta = false

    fun mula() {
        mulaGps()
        mulaObd()
    }

    fun henti() {
        gps.removeUpdates(this)
        simpanTrip()
        lokasi?.let { simpanan.edit().putFloat("lat", it.latitude.toFloat()).putFloat("lon", it.longitude.toFloat()).apply() }
        utama.removeCallbacksAndMessages(null)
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
        if (lokasi == null) runCatching {
            gps.allProviders.mapNotNull { gps.getLastKnownLocation(it) }.maxByOrNull { it.time }?.let { lokasi = it; bilaLokasi(it) }
        }
        runCatching { gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, this) }
    }

    override fun onLocationChanged(location: Location) {
        val kini = SystemClock.uptimeMillis()
        val v = location.speed * 3.6f
        val baru = if (location.hasSpeed() && v > 3f) v else 0f
        val sela = (kini - masaGps) / 1000f
        if (sela >= 0.2f && sela <= 3f && (laju - baru) / sela > 4f) brekSehingga = kini + 1200L
        val dulu = lokasi
        // sesetengah GPS player tak beri arah: kira dari pergerakan
        if (!location.hasBearing() && dulu != null) {
            if (baru > 0f && dulu.distanceTo(location) > 2f) location.bearing = dulu.bearingTo(location)
            else if (dulu.hasBearing()) location.bearing = dulu.bearing
        }
        if (dulu != null && baru > 0f && sela <= 5f) {
            jarakTrip += dulu.distanceTo(location)
            masaTrip += (sela * 1000f).toLong()
        }
        laju = baru
        masaGps = kini
        lokasi = location
        bilaLokasi(location)
        berubah()
        // semak semula bila lampu brek patut padam atau GPS hilang
        utama.removeCallbacks(semak)
        utama.postDelayed(semak, if (brek) 1300L else 4200L)
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    private fun mulaObd() {
        if (utas?.isAlive == true) return
        if (!act.tetapan("obd_auto", true)) return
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
                fun nilai(arahan: String, kepala: String, digit: Int): Int? {
                    val j = hantar(arahan)
                    val i = j.indexOf(kepala)
                    return if (i >= 0 && j.length >= i + 4 + digit) j.substring(i + 4, i + 4 + digit).toIntOrNull(16) else null
                }
                listOf("ATZ", "ATE0", "ATSP0").forEach { hantar(it) }
                var kira = 0
                while (soket === sambungan) {
                    rpm = nilai("010C", "410C", 4)?.let { it / 4 } ?: -1
                    if (kira++ % 60 == 0) suhu = nilai("0146", "4146", 2)?.let { it - 40 }
                    if (kira % 20 == 2) minyak = nilai("012F", "412F", 2)?.let { it * 100 / 255 }
                    if (kira % 20 == 4) penyejuk = nilai("0105", "4105", 2)?.let { it - 40 }
                    if (kira % 20 == 6) volt = hantar("ATRV").takeIf { it.matches(Regex("[0-9.]+V")) }
                    utama.post(semak)
                    Thread.sleep(500)
                }
            } catch (e: Exception) {
                // adapter tiada atau sambungan terputus
            } finally {
                runCatching { s?.close() }
                rpm = -1
                suhu = null
                minyak = null
                penyejuk = null
                volt = null
                utama.post(semak)
            }
        }
    }

    fun pilihObd() {
        val alat = runCatching { BluetoothAdapter.getDefaultAdapter()?.bondedDevices?.toList() }.getOrNull().orEmpty()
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
                utama.postDelayed({ mulaObd() }, 1000)
            }
            .show()
    }
}
