package com.aku.bmw

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.IInterface
import android.os.Parcel
import android.os.SystemClock
import kotlin.concurrent.thread

// Data CAN BMW yang dikongsi oleh skrin Android sendiri, tanpa adapter OBD.
// Tiada standard: setiap jenama ada cara sendiri. Yang dicuba di sini ialah perkhidmatan FlyAudio dan FYT, dan siaran Microntek.
// Hanya mendaftar untuk menerima; tiada arahan dihantar ke kereta.
class KepalaUnit(private val ctx: Context, private val berubah: () -> Unit) {
    val isyarat = KumpulanIsyarat()
    var ajar: Map<Guna, Ajar> = Ajar.baca(ctx.simpan().getString("isyarat", null))
        private set
    @Volatile var status = "Belum dicuba"
        private set

    val pakej: List<String> by lazy { runCatching { ctx.packageManager.getInstalledPackages(0).map { it.packageName } }.getOrDefault(emptyList()) }
    val jenama get() = Jenama.kenal(pakej)

    // calon isyarat yang masih diuji semasa mengajar
    val calon = HashMap<Guna, List<Ajar>>()

    private var hidup = false
    private var sambungan: Sambungan? = null
    @Volatile private var fly: IBinder? = null
    private var lapor = 0L

    // Yang diajar pengguna mengatasi yang sudah diketahui
    val dikenal: Map<Guna, Ajar> get() = if (isyarat.luzheng) Luzheng.gabung(ajar) else ajar
    val odometer get() = if (isyarat.luzheng) Luzheng.odometer(isyarat) else null

    fun nilai(g: Guna): Double? = dikenal[g]?.let { a -> isyarat.ambil(a.kunci)?.let { a.nilai(it.nilai) } }

    // null = belum diajar atau tiada data
    fun terbuka(g: Guna): Boolean? = dikenal[g]?.let { a -> isyarat.ambil(a.kunci)?.let { a.terbuka(it.nilai) } }
    val pintuTerbuka get() = Guna.entries.filter { it.pintu && terbuka(it) == true }

    fun simpanAjar(g: Guna, a: Ajar?) {
        ajar = if (a == null) ajar - g else ajar + (g to a)
        ctx.simpan().edit().putString("isyarat", Ajar.simpan(ajar)).apply()
        berubah()
    }

    fun mula() {
        if (hidup) return
        hidup = true
        val f = IntentFilter()
        for (a in SIARAN) f.addAction(a)
        ctx.registerReceiver(penerima, f)
        val j = jenama.firstOrNull()?.first
        status = when {
            j == null -> "Jenama skrin tak dikenali"
            FLY_APP in pakej -> Sambungan("FlyAudio", "fly_gagal", ::daftarFly).ikat(Intent("flyaudio.intent.action.CAR_DATA_SERVICE").setPackage(FLY_APP))
            "com.syu.ms" in pakej -> Sambungan("FYT", "fyt_gagal", ::daftarFyt).ikat(Intent("com.syu.ms.toolkit").setPackage("com.syu.ms"))
            else -> "$j: menunggu data"
        }
    }

    fun henti() {
        if (!hidup) return
        hidup = false
        runCatching { ctx.unregisterReceiver(penerima) }
        batalFly()
        sambungan?.let { runCatching { ctx.unbindService(it) } }
        sambungan = null
        isyarat.kosongkan()
        status = "Dimatikan"
    }

    // Cuba semula selepas gagal
    fun cubaSemula() {
        ctx.simpan().edit().remove("fyt_gagal").remove("fly_gagal").apply()
        henti()
        mula()
    }

    private fun terima(kunci: String, v: Any?) {
        isyarat.pecah(kunci, v, SystemClock.uptimeMillis())
        maklum()
    }

    private fun maklum(segera: Boolean = false) {
        val t = SystemClock.uptimeMillis()
        if (segera || t - lapor > 300) {
            lapor = t
            berubah()
        }
    }

    // ===== Siaran (Microntek dan yang serupa) =====

    private val penerima = object : BroadcastReceiver() {
        @Suppress("DEPRECATION")
        override fun onReceive(c: Context, i: Intent) {
            val nama = i.action?.substringAfterLast('.') ?: return
            runCatching { i.extras?.let { e -> for (k in e.keySet()) terima("$nama.$k", e.get(k)) } }
        }
    }

    // ===== Perkhidmatan kereta skrin =====

    // Kalau perkhidmatan skrin jatuh sebaik kita mendaftar, jangan ulang: nanti radio dan stereng terganggu
    private inner class Sambungan(private val nama: String, private val gagal: String, private val kerja: (IBinder) -> String) : ServiceConnection {
        private var pada = 0L

        fun ikat(i: Intent): String {
            if (ctx.simpan().getBoolean(gagal, false)) return "$nama: dimatikan kerana gagal sebelum ini"
            val ok = runCatching { ctx.bindService(i, this, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
            // sambungan yang ditolak pun perlu dilepaskan
            if (ok) sambungan = this else runCatching { ctx.unbindService(this) }
            return if (ok) "$nama: menyambung…" else "$nama: skrin ini tak membenarkan app membaca CAN"
        }

        override fun onServiceConnected(n: ComponentName?, b: IBinder?) {
            if (b == null || !hidup) return
            pada = SystemClock.uptimeMillis()
            status = "$nama: membaca CAN"
            thread(isDaemon = true) {
                status = "$nama: " + runCatching { kerja(b) }.getOrElse { "perkhidmatan menolak (${it.javaClass.simpleName})" }
                berubah()
            }
        }

        override fun onServiceDisconnected(n: ComponentName?) {
            isyarat.kosongkan()
            fly = null
            if (SystemClock.uptimeMillis() - pada < 20_000L) {
                ctx.simpan().edit().putBoolean(gagal, true).apply()
                runCatching { ctx.unbindService(this) }
                if (sambungan === this) sambungan = null
                status = "$nama: gagal, dimatikan supaya skrin tak terganggu"
            } else status = "$nama: terputus"
            berubah()
        }
    }

    // ===== FlyAudio (com.flyaudio.carservice) =====

    // Hanya kod daftar dan batal daftar pendengar digunakan. Kod 7 menghantar data ke kotak CAN: jangan sekali-kali dipanggil.
    private fun daftarFly(b: IBinder): String {
        val d = b.interfaceDescriptor
        if (d != FLY) return "antara muka lain ($d)"
        fly = b
        panggil(b, FLY, 5, { writeStrongBinder(bingkaiFly) }) { }
        runCatching { panggil(b, FLY, 9, { writeStrongBinder(lajuFly) }) { } }
        return if (isyarat.bilangan > 0) "membaca CAN" else "bersambung, menunggu data CAN"
    }

    private fun batalFly() {
        val b = fly ?: return
        fly = null
        runCatching { panggil(b, FLY, 6, { writeStrongBinder(bingkaiFly) }) { } }
        runCatching { panggil(b, FLY, 10, { writeStrongBinder(lajuFly) }) { } }
    }

    private inner class Pendengar(private val antara: String, private val baca: (Parcel) -> Unit) : Binder(), IInterface {
        init { attachInterface(this, antara) }
        override fun asBinder(): IBinder = this

        override fun onTransact(kod: Int, d: Parcel, r: Parcel?, bendera: Int): Boolean {
            if (kod == INTERFACE_TRANSACTION) { r?.writeString(antara); return true }
            if (kod != 1) return super.onTransact(kod, d, r, bendera)
            runCatching { d.enforceInterface(antara); if (hidup) baca(d) }
            r?.writeNoException()
            return true
        }
    }

    private val bingkaiFly = Pendengar("com.flyaudio.carserviceinterface.ICarDataCallback") { d ->
        d.createCharArray()?.let { c ->
            status = "FlyAudio: membaca CAN"
            isyarat.bingkai("fly", IntArray(c.size) { c[it].code and 0xFF }, SystemClock.uptimeMillis())
            // pintu dan gear tak boleh menunggu giliran
            val kini = Guna.entries.filter { it.suis }.map { terbuka(it) }
            maklum(kini != suisLepas)
            suisLepas = kini
        }
    }
    private var suisLepas: List<Boolean?> = emptyList()
    private val lajuFly = Pendengar("com.flyaudio.carserviceinterface.ISpeedDataCallback") { terima("laju", it.readInt()) }

    // ===== FYT (com.syu.ms) =====

    private fun daftarFyt(b: IBinder): String {
        val r = runCatching { daftar(b, MODUL_UTAMA, "utama", 0..120) + daftar(b, MODUL_CAN, "can", 0..200) + daftar(b, MODUL_CAN, "can", 1000..1200) }
        return if (r.getOrDefault(0) > 0) "membaca CAN" else "perkhidmatan ada, tetapi tiada data CAN"
    }

    // Antara muka AIDL FYT ditulis terus dengan Parcel. Pulangkan bilangan kod yang diterima.
    private fun daftar(toolkit: IBinder, modul: Int, nama: String, kod: IntRange): Int {
        val m = panggil(toolkit, "com.syu.ipc.IRemoteToolkit", 1, { writeInt(modul) }) { readStrongBinder() } ?: return 0
        val balas = Balas(nama)
        var ok = 0
        for (k in kod) {
            if (!hidup) break
            val r = runCatching {
                panggil(m, "com.syu.ipc.IRemoteModule", 3, { writeStrongBinder(balas); writeInt(k); writeInt(1) }) { true }
            }
            if (r.isFailure) break      // kod di luar had modul ini
            ok++
        }
        return ok
    }

    private fun <T> panggil(b: IBinder, antara: String, kod: Int, tulis: Parcel.() -> Unit, baca: Parcel.() -> T): T {
        val d = Parcel.obtain()
        val r = Parcel.obtain()
        try {
            d.writeInterfaceToken(antara)
            d.tulis()
            check(b.transact(kod, d, r, 0))
            r.readException()
            return r.baca()
        } finally {
            d.recycle()
            r.recycle()
        }
    }

    private inner class Balas(private val nama: String) : Binder(), IInterface {
        init { attachInterface(this, ANTARA) }
        override fun asBinder(): IBinder = this

        override fun onTransact(kod: Int, d: Parcel, r: Parcel?, bendera: Int): Boolean {
            if (kod == INTERFACE_TRANSACTION) { r?.writeString(ANTARA); return true }
            if (kod != 1) return super.onTransact(kod, d, r, bendera)
            runCatching {
                d.enforceInterface(ANTARA)
                val k = d.readInt()
                d.createIntArray()?.let { terima("$nama.$k", it) }
                d.createFloatArray()?.let { terima("$nama.$k.f", it) }
                d.createStringArray()?.let { terima("$nama.$k.s", it) }
            }
            r?.writeNoException()
            return true
        }
    }

    // App kilang skrin (bukan app yang pengguna pasang), dan perkhidmatannya yang boleh dihubungi app lain
    private fun appKilang(): String = buildString {
        val pm = ctx.packageManager
        val app = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM != 0 && Jenama.kilang(it.packageName) }.map { it.packageName }.sorted()
        append("App kilang (${app.size}): ${app.take(120).joinToString()}\n")
        for (p in app) {
            val s = runCatching { pm.getPackageInfo(p, PackageManager.GET_SERVICES).services }.getOrNull().orEmpty().filter { it.exported }
            if (s.isNotEmpty()) append("$p: ${s.take(12).joinToString { it.name.removePrefix(p) + if (it.permission != null) " (izin)" else "" }}\n")
        }
    }

    // Untuk dihantar kepada pembina app supaya jenama ini boleh disokong terus. Tiada VIN, lokasi atau nama.
    @SuppressLint("HardwareIds")
    fun laporan(obd: Obd): String = buildString {
        append("BMW Launcher: laporan elektronik\n")
        append("Skrin: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.BOARD}), Android ${Build.VERSION.RELEASE}, sistem ${Build.DISPLAY}\n")
        append("Jenama: ${jenama.joinToString { it.first }.ifEmpty { "tak dikenali" }}\nCAN: $status\nOBD: ${obd.status}\n")
        append("Pakej: ${(jenama.flatMap { it.second } + Jenama.berkaitan(pakej)).distinct().take(40).joinToString()}\n")
        if (FLY_APP !in pakej) append(appKilang())
        obd.hasil?.let { h -> append("Modul: ${h.joinToString { it.modul.kod + (it.ralat?.let { r -> " ${r.size} kod" } ?: "") }}\n") }
        if (ajar.isNotEmpty()) append("Diajar: ${ajar.entries.joinToString { "${it.key.name}=${it.value.kunci}" }}\n")
        val b = isyarat.senaraiBingkai()
        if (b.isNotEmpty()) append("Bingkai (${b.size}). Kurungan = bait yang pernah berubah:\n${b.take(80).joinToString("\n")}\n")
        isyarat.riwayatPintu(SystemClock.uptimeMillis()).let { if (it.isNotEmpty()) append("Riwayat fly.24: $it\n") }
        val biasa = isyarat.senarai().filter { !it.kunci.startsWith("fly.") }
        append("Isyarat (${biasa.size}):\n")
        for (s in biasa.take(150)) append("${s.kunci}=${if (s.nilai % 1.0 == 0.0) s.nilai.toLong().toString() else s.nilai.toString()}${if (s.ubah > 0) " x${s.ubah}" else ""}\n")
    }

    private companion object {
        const val FLY_APP = "com.flyaudio.carservice"
        const val FLY = "com.flyaudio.carserviceinterface.ICarServiceInterface"
        const val ANTARA = "com.syu.ipc.IModuleCallback"
        const val MODUL_UTAMA = 0
        const val MODUL_CAN = 7
        val SIARAN = listOf("com.microntek.canbusdisplay", "com.microntek.carstatechange")
    }
}
