package com.aku.bmw

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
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
import kotlin.math.roundToInt

private const val TANGKI = 60.0   // liter, 328i F30

// Lokasi, laju dan rekod perjalanan dari GPS. Data kereta dari dua sumber: kotak CAN skrin Android (tanpa adapter)
// dan adapter OBD. OBD didahulukan kerana maksud nombornya standard.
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

    val obd = Obd { utama.post(semak) }
    val kepala = KepalaUnit(act) { utama.post(semak) }

    private fun data(p: Pid?, g: Guna) = p?.let { obd.nilai(it) } ?: kepala.nilai(g)
    val rpm get() = data(Pid.RPM, Guna.RPM)?.roundToInt() ?: -1
    val luar get() = data(Pid.LUAR, Guna.LUAR)?.roundToInt()
    val minyak get() = (obd.nilai(Pid.MINYAK) ?: kepala.nilai(Guna.MINYAK)?.let { it / TANGKI * 100 })?.roundToInt()?.coerceIn(0, 100)
    val teksMinyak get() = minyak?.let { p -> (if (obd.nilai(Pid.MINYAK) == null) kepala.nilai(Guna.MINYAK)?.let { "${it.roundToInt()} L  ·  " } else null).orEmpty() + "$p %" }
    val penyejuk get() = data(Pid.PENYEJUK, Guna.PENYEJUK)?.roundToInt()
    val minyakEnjin get() = data(Pid.MINYAK_ENJIN, Guna.MINYAK_ENJIN)?.roundToInt()
    val volt get() = (obd.volt?.toDouble() ?: kepala.nilai(Guna.VOLT))?.let { String.format(java.util.Locale.US, "%.1f V", it) }
    // tekanan turbo berbanding udara luar
    val turbo get() = obd.nilai(Pid.MAP)?.let { (it - (obd.nilai(Pid.BARO) ?: 101.0)) / 100 }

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

    private var masaGps = -100000L
    private var brekSehingga = 0L
    private var dahMinta = false

    fun mula() {
        mulaGps()
        segarSumber()
    }

    fun henti() {
        gps.removeUpdates(this)
        simpanTrip()
        lokasi?.let { simpanan.edit().putFloat("lat", it.latitude.toFloat()).putFloat("lon", it.longitude.toFloat()).apply() }
        utama.removeCallbacksAndMessages(null)
        obd.henti()
        kepala.henti()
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

    // Sebab OBD tak boleh dimulakan ditulis dalam obd.status
    private fun mulaObd() = if (act.tetapan("obd_auto", true)) obd.mula(simpanan.getString("obd", null)) else obd.henti()

    fun segarSumber() {
        mulaObd()
        if (act.tetapan("kepala_unit", true)) kepala.mula() else kepala.henti()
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
                obd.henti()
                utama.postDelayed({ mulaObd() }, 1000)
            }
            .show()
    }
}
