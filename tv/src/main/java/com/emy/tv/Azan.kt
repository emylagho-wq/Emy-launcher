package com.emy.tv

import android.app.Activity
import android.app.ActivityOptions
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import java.util.Calendar
import kotlin.math.min

// ================= Teks azan =================

object TeksAzan {
    class Lafaz(val arab: String, val rumi: String, val maksud: String, val kali: Int,
                val jawabArab: String? = null, val jawabRumi: String? = null, val jawabMaksud: String? = null, val saat: Float)

    private val HAUQALAH = Triple("لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللهِ", "Lā ḥawla wa lā quwwata illā billāh", "Tiada daya dan kekuatan melainkan dengan Allah")

    fun senarai(subuh: Boolean): List<Lafaz> {
        val l = arrayListOf(
            Lafaz("اللهُ أَكْبَرُ، اللهُ أَكْبَرُ", "Allāhu akbar, Allāhu akbar", "Allah Maha Besar, Allah Maha Besar", 2, saat = 16f),
            Lafaz("أَشْهَدُ أَنْ لَا إِلٰهَ إِلَّا اللهُ", "Asyhadu allā ilāha illallāh", "Aku bersaksi bahawa tiada Tuhan melainkan Allah", 2, saat = 13f),
            Lafaz("أَشْهَدُ أَنَّ مُحَمَّدًا رَسُولُ اللهِ", "Asyhadu anna Muḥammadar rasūlullāh", "Aku bersaksi bahawa Nabi Muhammad itu pesuruh Allah", 2, saat = 14f),
            Lafaz("حَيَّ عَلَى الصَّلَاةِ", "Ḥayya ʿalaṣ-ṣalāh", "Marilah menunaikan solat", 2, HAUQALAH.first, HAUQALAH.second, HAUQALAH.third, 12f),
            Lafaz("حَيَّ عَلَى الْفَلَاحِ", "Ḥayya ʿalal-falāḥ", "Marilah menuju kejayaan", 2, HAUQALAH.first, HAUQALAH.second, HAUQALAH.third, 12f),
        )
        if (subuh) l.add(Lafaz("الصَّلَاةُ خَيْرٌ مِنَ النَّوْمِ", "Aṣ-ṣalātu khairum minan-naum", "Solat itu lebih baik daripada tidur", 2,
            "صَدَقْتَ وَبَرَرْتَ", "Ṣadaqta wa bararta", "Benarlah engkau dan baiklah engkau", 15f))
        l.add(Lafaz("اللهُ أَكْبَرُ، اللهُ أَكْبَرُ", "Allāhu akbar, Allāhu akbar", "Allah Maha Besar, Allah Maha Besar", 1, saat = 14f))
        l.add(Lafaz("لَا إِلٰهَ إِلَّا اللهُ", "Lā ilāha illallāh", "Tiada Tuhan melainkan Allah", 1, saat = 12f))
        return l
    }

    /** Masa mula (saat) setiap lafaz dalam rakaman terbina, diakhiri masa tamat. */
    val TANDA_BIASA = floatArrayOf(0f, 33f, 69f, 104f, 134f, 158f, 173f, 186.5f)
    val TANDA_SUBUH = floatArrayOf(0f, 27f, 66f, 108f, 146f, 183f, 207f, 222f, 240f)
    const val KREDIT_BIASA = "Suara azan: Masjid Nabawi, Madinah — ejaz215 (CC BY 3.0, Wikimedia Commons; dimampatkan)"
    const val KREDIT_SUBUH = "Suara azan: Islamic Center Malmö (CC BY 3.0, Wikimedia Commons; dipotong & dimampatkan)"

    const val DOA_ARAB = "اللَّهُمَّ رَبَّ هَذِهِ الدَّعْوَةِ التَّامَّةِ، وَالصَّلَاةِ الْقَائِمَةِ، آتِ مُحَمَّدًا الْوَسِيلَةَ وَالْفَضِيلَةَ، وَابْعَثْهُ مَقَامًا مَحْمُودًا الَّذِي وَعَدْتَهُ"
    const val DOA_RUMI = "Allāhumma rabba hāżihid-daʿwatit-tāmmah, waṣ-ṣalātil-qāʾimah, āti Muḥammadanil-wasīlata wal-faḍīlah, wabʿaṡhu maqāmam maḥmūdanil-lażī waʿadtah."
    const val DOA_MAKSUD = "Ya Allah, Tuhan yang memiliki seruan yang sempurna ini dan solat yang akan didirikan, kurniakanlah kepada Nabi Muhammad al-wasilah dan kelebihan, dan bangkitkanlah baginda ke kedudukan terpuji yang telah Engkau janjikan."
    const val DOA_SUMBER = "Riwayat al-Bukhari"

    const val HADIS_SUBUH = "“Nabi ditanya: Amalan apakah yang paling dicintai Allah? Baginda menjawab: Solat pada waktunya.”  Riwayat al-Bukhari dan Muslim"
    const val HADIS_LAIN = "“Apabila kamu mendengar azan, ucapkanlah seperti yang diucapkan oleh muazzin.”  Riwayat al-Bukhari dan Muslim"
}

// ================= Jadual (penggera) =================

object JadualAzan {
    /** 0 = mati, 1 = Subuh sahaja, 2 = semua 5 waktu */
    fun mod(c: Context) = c.getSharedPreferences("emy", Context.MODE_PRIVATE).getInt("azanMod", 2)

    private val WAKTU = intArrayOf(0, 2, 3, 4, 5) // Subuh, Zohor, Asar, Maghrib, Isyak (tanpa Syuruk)

    /** Waktu solat seterusnya yang diaktifkan: (masa ms, indeks solat), atau null. */
    fun seterusnya(c: Context): Pair<Long, Int>? {
        val m = mod(c)
        if (m == 0) return null
        val pref = c.getSharedPreferences("emy", Context.MODE_PRIVATE)
        val lok = Solat.LOKASI[pref.getInt("solat", Solat.ASAL).coerceIn(0, Solat.LOKASI.size - 1)]
        val kini = System.currentTimeMillis()
        for (hari in 0..1) {
            val kal = Solat.kalendar()
            kal.add(Calendar.DAY_OF_YEAR, hari)
            val w = Solat.kira(lok, kal)
            for (i in WAKTU) {
                if (m == 1 && i != 0) continue
                val k = Solat.kalendar()
                k.timeInMillis = kal.timeInMillis
                k.set(Calendar.HOUR_OF_DAY, 0); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0)
                val t = k.timeInMillis + w[i] * 60_000L
                if (t > kini + 5_000L) return t to i
            }
        }
        return null
    }

    private fun niat(c: Context, solat: Int, mod: String): PendingIntent {
        val i = Intent(c, AzanActivity::class.java)
            .putExtra("solat", solat).putExtra("mod", mod)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pilihan = if (Build.VERSION.SDK_INT >= 34) ActivityOptions.makeBasic()
            .setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
        return PendingIntent.getActivity(c, if (mod == "tanya") 72 else 71, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE, pilihan)
    }

    private fun pasang(c: Context, masa: Long, pi: PendingIntent) {
        val am = c.getSystemService(AlarmManager::class.java)
        val tepat = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching {
            // AlarmClock: paling dipercayai untuk bangunkan peranti dari tidur
            if (tepat) am.setAlarmClock(AlarmManager.AlarmClockInfo(masa, pi), pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, masa, pi)
        }.onFailure { runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, masa, pi) } }
    }

    /** Pasang penggera untuk waktu solat seterusnya (dipanggil bila app dibuka, selepas azan, selepas TV dihidupkan). */
    fun atur(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val s = seterusnya(c)
        if (s == null) { am.cancel(niat(c, 0, "azan")); return }
        pasang(c, s.first, niat(c, s.second, "azan"))
    }

    fun ingatkan(c: Context, solat: Int, minit: Int) {
        pasang(c, System.currentTimeMillis() + minit * 60_000L, niat(c, solat, "tanya"))
    }

    /** Pilihan suara: "asal" (rakaman terbina), "senyap", atau URI fail pengguna. */
    fun suara(c: Context): String = c.getSharedPreferences("emy", Context.MODE_PRIVATE).getString("azanSuara", "asal") ?: "asal"

    fun senaraiFail(c: Context, semua: Boolean = false): List<Pair<Uri, String>> {
        val hasil = ArrayList<Pair<Uri, String>>()
        val jilid: Collection<String> = if (Build.VERSION.SDK_INT >= 29) MediaStore.getExternalVolumeNames(c) else listOf("external")
        val kolum = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.DISPLAY_NAME)
        val syarat = if (semua) null else
            "${MediaStore.Audio.Media.TITLE} LIKE ? OR ${MediaStore.Audio.Media.TITLE} LIKE ? OR ${MediaStore.Audio.Media.TITLE} LIKE ? OR " +
            "${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ? OR ${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ? OR ${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ?"
        val arg = if (semua) null else arrayOf("%azan%", "%adhan%", "%adzan%", "%azan%", "%adhan%", "%adzan%")
        for (v in jilid) {
            val asas = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(v) else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            runCatching {
                c.contentResolver.query(asas, kolum, syarat, arg, null)?.use { k ->
                    while (k.moveToNext()) {
                        val nama = k.getString(1) ?: k.getString(2) ?: continue
                        hasil.add(ContentUris.withAppendedId(asas, k.getLong(0)) to nama)
                    }
                }
            }
        }
        return hasil
    }
}

/** Pasang semula penggera selepas TV dihidupkan / jam ditukar / app dikemas kini. */
class PenerimaAzan : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { JadualAzan.atur(c) }
}

// ================= Skrin azan =================

class AzanActivity : Activity() {
    private lateinit var paparan: PaparanAzan
    private var pemain: MediaPlayer? = null
    private var kunci: PowerManager.WakeLock? = null
    private var fokus: AudioFocusRequest? = null
    private val pg = Handler(Looper.getMainLooper())

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // Bangunkan skrin TV dan papar walaupun dalam mod tidur
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or WindowManager.LayoutParams.FLAG_FULLSCREEN)
        runCatching {
            @Suppress("DEPRECATION")
            kunci = getSystemService(PowerManager::class.java).newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "emy:azan").apply { acquire(15 * 60_000L) }
        }
        val pref = getSharedPreferences("emy", MODE_PRIVATE)
        Huruf.muat(this)
        Huruf.tetapkan(pref.getInt("font", 1))
        B.en = pref.getBoolean("en", false)
        paparan = PaparanAzan(this)
        setContentView(paparan)
        paparan.requestFocus()
        mula(intent)
        // Pasang penggera untuk waktu seterusnya
        JadualAzan.atur(this)
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        hentiBunyi()
        mula(i)
    }

    private fun mula(i: Intent) {
        val solat = i.getIntExtra("solat", 0)
        val mod = i.getStringExtra("mod") ?: "azan"
        val subuh = solat == 0
        val pref = getSharedPreferences("emy", MODE_PRIVATE)
        val lok = Solat.LOKASI[pref.getInt("solat", Solat.ASAL).coerceIn(0, Solat.LOKASI.size - 1)]
        val w = Solat.kira(lok)
        paparan.sedia(solat, Solat.format(w[solat]), lok.nama, mod == "tanya")
        if (mod == "tanya") return
        mintaFokus()
        runCatching {
            val am = getSystemService(AudioManager::class.java)
            if (am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0)
                android.widget.Toast.makeText(this, B.t("Bunyi TV sedang senyap — kuatkan volume untuk dengar azan", "TV volume is muted — turn it up to hear the adhan"), android.widget.Toast.LENGTH_LONG).show()
        }
        val atr = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val pilih = JadualAzan.suara(this)
        if (pilih == "senyap") { paparan.mulaAzan(0L); return }
        if (pilih == "asal") {
            // Rakaman terbina: Subuh lain, Zohor hingga Isyak sama
            val mp = runCatching {
                MediaPlayer.create(this, if (subuh) R.raw.azan_subuh else R.raw.azan_biasa, atr,
                    getSystemService(AudioManager::class.java).generateAudioSessionId())
            }.getOrNull()
            if (mp == null) {
                android.widget.Toast.makeText(this, B.t("Suara azan gagal dimainkan", "Couldn't play the adhan sound"), android.widget.Toast.LENGTH_LONG).show()
                paparan.mulaAzan(0L); return
            }
            pemain = mp
            mp.setVolume(1f, 1f)
            mp.setOnErrorListener { _, a, b -> android.util.Log.w("EmyAzan", "ralat $a $b"); paparan.mulaAzan(0L); true }
            mp.setOnCompletionListener { paparan.azanTamat() }
            mp.start()
            paparan.mulaAzan(mp.duration.toLong(), if (subuh) TeksAzan.TANDA_SUBUH else TeksAzan.TANDA_BIASA,
                if (subuh) TeksAzan.KREDIT_SUBUH else TeksAzan.KREDIT_BIASA)
            return
        }
        val uri = Uri.parse(pilih)
        val mp = MediaPlayer()
        pemain = mp
        runCatching {
            mp.setAudioAttributes(atr)
            mp.setDataSource(this, uri)
            mp.setOnPreparedListener { it.start(); paparan.mulaAzan(it.duration.toLong()) }
            mp.setOnCompletionListener { paparan.azanTamat() }
            mp.setOnErrorListener { _, _, _ -> paparan.mulaAzan(0L); true }
            mp.prepareAsync()
        }.onFailure { paparan.mulaAzan(0L) }
    }

    private fun mintaFokus() {
        // Video atau lagu yang sedang dimainkan akan berhenti
        val am = getSystemService(AudioManager::class.java)
        val f = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setOnAudioFocusChangeListener { }
            .build()
        fokus = f
        runCatching { am.requestAudioFocus(f) }
    }

    private fun hentiBunyi() {
        pemain?.let { runCatching { it.stop() }; it.release() }
        pemain = null
        fokus?.let { f -> runCatching { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(f) } }
        fokus = null
    }

    fun belum(solat: Int) { JadualAzan.ingatkan(this, solat, 10) }

    fun tutup() { finish() }

    override fun onDestroy() {
        hentiBunyi()
        pg.removeCallbacksAndMessages(null)
        runCatching { kunci?.let { if (it.isHeld) it.release() } }
        super.onDestroy()
    }
}

class PaparanAzan(private val act: AzanActivity) : View(act) {
    companion object { const val W = 1920f; const val H = 1080f }

    private var solat = 0
    private var masa = ""
    private var tempat = ""
    private var lafaz: List<TeksAzan.Lafaz> = emptyList()
    private var fasa = 0 // 0 tunggu, 1 azan, 2 doa, 3 tanya, 4 selesai
    private var mulaMs = 0L
    private var jumlahMs = 0L
    private var skala = 1f
    private var fasaMs = 0L
    private var pilihan = 0
    private var mesej = ""

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val arab = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
    private val k = RectF()

    init { isFocusable = true; isFocusableInTouchMode = true }

    fun sedia(s: Int, m: String, tpt: String, tanyaSahaja: Boolean) {
        solat = s; masa = m; tempat = tpt
        lafaz = TeksAzan.senarai(s == 0)
        jumlahMs = (lafaz.sumOf { it.saat.toDouble() } * 1000).toLong()
        fasa = if (tanyaSahaja) 3 else 0
        fasaMs = SystemClock.uptimeMillis()
        pilihan = 0
        mesej = ""
        invalidate()
    }

    /** Mula paparan azan; panjang = tempoh fail audio (0 jika tiada audio, guna anggaran). */
    private var tanda: FloatArray? = null
    private var kredit = ""

    fun mulaAzan(panjang: Long, tnd: FloatArray? = null, krd: String = "") {
        tanda = tnd?.takeIf { it.size == lafaz.size + 1 }
        kredit = krd
        val asas = (lafaz.sumOf { it.saat.toDouble() } * 1000).toLong()
        skala = if (panjang > 20_000L) panjang.toFloat() / asas else 1f
        jumlahMs = tanda?.let { (it.last() * 1000).toLong() } ?: (asas * skala).toLong()
        mulaMs = SystemClock.uptimeMillis()
        fasa = 1
        invalidate()
    }

    fun azanTamat() { if (fasa == 1) keDoa() }

    private fun keDoa() { fasa = 2; fasaMs = SystemClock.uptimeMillis(); invalidate() }
    private fun keTanya() { fasa = 3; fasaMs = SystemClock.uptimeMillis(); pilihan = 0; invalidate() }

    private fun jawab(i: Int) {
        if (i == 0) mesej = B.t("Alhamdulillah. Semoga solat kita diterima.", "Alhamdulillah. May our prayer be accepted.")
        else { act.belum(solat); mesej = B.t("Baik, Emy TV ingatkan lagi dalam 10 minit.", "OK, Emy TV will remind you again in 10 minutes.") }
        fasa = 4
        fasaMs = SystemClock.uptimeMillis()
        invalidate()
    }

    /** (indeks lafaz, ulangan semasa 0-based) pada masa sekarang. */
    private fun kedudukan(): Pair<Int, Int> {
        tanda?.let { td ->
            val sa = (SystemClock.uptimeMillis() - mulaMs) / 1000f
            for (i in lafaz.indices) if (sa < td[i + 1]) {
                val l = lafaz[i]
                return i to min(l.kali - 1, ((sa - td[i]) / ((td[i + 1] - td[i]) / l.kali)).toInt().coerceAtLeast(0))
            }
            return lafaz.size to 0
        }
        var ms = (SystemClock.uptimeMillis() - mulaMs).toFloat()
        for ((i, l) in lafaz.withIndex()) {
            val d = l.saat * 1000 * skala
            if (ms < d) return i to min(l.kali - 1, (ms / (d / l.kali)).toInt())
            ms -= d
        }
        return lafaz.size to 0
    }

    override fun onKeyDown(kod: Int, e: KeyEvent): Boolean {
        when (kod) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (fasa == 3) { pilihan = 0; invalidate() }
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (fasa == 3) { pilihan = 1; invalidate() }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> when (fasa) {
                3 -> jawab(pilihan)
                4 -> act.tutup()
                2 -> keTanya()
            }
            KeyEvent.KEYCODE_BACK -> when (fasa) {
                0, 1 -> keDoa()
                2 -> keTanya()
                else -> act.tutup()
            }
            else -> return super.onKeyDown(kod, e)
        }
        return true
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked != MotionEvent.ACTION_UP) return true
        val x = (e.x - (width - W * sk) / 2) / sk
        val y = (e.y - (height - H * sk) / 2) / sk
        if (fasa == 3) {
            butang(0, k); if (k.contains(x, y)) { jawab(0); return true }
            butang(1, k); if (k.contains(x, y)) { jawab(1); return true }
        } else onKeyDown(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        return true
    }

    private var sk = 1f

    override fun onDraw(c: Canvas) {
        val kini = SystemClock.uptimeMillis()
        // Peralihan fasa automatik
        when (fasa) {
            1 -> if (kini - mulaMs > jumlahMs + 1500) keDoa()
            2 -> if (kini - fasaMs > 50_000L) keTanya()
            3 -> if (kini - fasaMs > 10 * 60_000L) { act.tutup(); return }
            4 -> if (kini - fasaMs > 6_000L) { act.tutup(); return }
        }
        sk = min(width / W, height / H)
        c.drawColor(Color.BLACK)
        c.save()
        c.translate((width - W * sk) / 2, (height - H * sk) / 2)
        c.scale(sk, sk)
        latar(c)
        when (fasa) {
            0, 1 -> lukisAzan(c)
            2 -> lukisDoa(c)
            else -> lukisTanya(c)
        }
        c.restore()
        postInvalidateDelayed(if (fasa == 1) 100L else 500L)
    }

    private fun latar(c: Canvas) {
        p.color = Color.WHITE // alfa cat mempengaruhi kecerunan
        p.shader = LinearGradient(0f, 0f, 0f, H, 0xFF0B1020.toInt(), 0xFF1A2342.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, p)
        p.shader = RadialGradient(W * 0.36f, H * 0.42f, 900f, intArrayOf(0x334F6BD8, 0x00000000), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, p)
        p.shader = null
        // Tajuk
        t.typeface = Huruf.sedang()
        t.textAlign = Paint.Align.LEFT
        t.textSize = 34f
        t.color = Color.WHITE
        c.drawText(B.t("Azan ", "Adhan · ") + Solat.nama(solat), 100f, 110f, t)
        t.typeface = Huruf.biasa()
        t.textSize = 22f
        t.color = 0x99FFFFFF.toInt()
        c.drawText("$masa  ·  $tempat", 100f, 148f, t)
    }

    private fun teksTengah(c: Canvas, s: String, x: Float, y: Float, saiz: Float, warna: Int, tf: Typeface, maks: Float) {
        t.typeface = tf
        t.textSize = saiz
        while (t.measureText(s) > maks && t.textSize > 14f) t.textSize -= 2f
        t.color = warna
        t.textAlign = Paint.Align.CENTER
        c.drawText(s, x, y, t)
    }

    private fun lukisAzan(c: Canvas) {
        val (i, ulang) = if (fasa == 1) kedudukan() else 0 to 0
        val l = lafaz.getOrNull(i) ?: lafaz.last()
        val cx = 690f
        teksTengah(c, l.arab, cx, 430f, 104f, Color.WHITE, arab, 1120f)
        // Titik ulangan
        if (l.kali > 1) for (j in 0 until l.kali) {
            p.color = if (j <= ulang) 0xFF7FA2FF.toInt() else 0x33FFFFFF
            c.drawCircle(cx - (l.kali - 1) * 14f + j * 28f, 482f, 7f, p)
        }
        teksTengah(c, l.rumi, cx, 548f, 32f, 0xB3FFFFFF.toInt(), Huruf.biasa(), 1100f)
        teksTengah(c, l.maksud, cx, 604f, 40f, Color.WHITE, Huruf.sedang(), 1100f)
        if (l.jawabArab != null) {
            teksTengah(c, B.t("Kita jawab", "We reply"), cx, 690f, 22f, 0x80FFFFFF.toInt(), Huruf.biasa(), 600f)
            teksTengah(c, l.jawabArab, cx, 762f, 56f, 0xFFE8D9A8.toInt(), arab, 1100f)
            teksTengah(c, "${l.jawabRumi} — ${l.jawabMaksud}", cx, 808f, 24f, 0xB3FFFFFF.toInt(), Huruf.biasa(), 1100f)
        }
        // Hadis di bawah
        p.color = 0x14FFFFFF
        c.drawRoundRect(140f, 900f, 1240f, 990f, 20f, 20f, p)
        teksTengah(c, if (solat == 0) TeksAzan.HADIS_SUBUH else TeksAzan.HADIS_LAIN, cx, 954f, 22f, 0xCCFFFFFF.toInt(), Huruf.biasa(), 1060f)
        senaraiKanan(c, if (fasa == 1) i else -1)
        if (kredit.isNotEmpty()) teksTengah(c, kredit, 1580f, 1030f, 15f, 0x59FFFFFF, Huruf.biasa(), 640f)
    }

    private fun senaraiKanan(c: Canvas, semasa: Int) {
        k.set(1340f, 180f, 1820f, 990f)
        p.color = 0x12FFFFFF
        c.drawRoundRect(k, 32f, 32f, p)
        val y0 = 250f
        val jarak = min(88f, (k.height() - 100f) / lafaz.size)
        for ((i, l) in lafaz.withIndex()) {
            val y = y0 + i * jarak
            val siap = semasa < 0 && fasa >= 2 || i < semasa
            val kini = i == semasa
            if (kini) { p.color = 0x337FA2FF; c.drawRoundRect(1360f, y - 40f, 1800f, y + 30f, 18f, 18f, p) }
            p.color = when { kini -> 0xFF7FA2FF.toInt(); siap -> 0xFF5ED6A0.toInt(); else -> 0x33FFFFFF }
            c.drawCircle(1392f, y - 6f, 9f, p)
            t.textAlign = Paint.Align.LEFT
            t.typeface = if (kini) Huruf.sedang() else Huruf.biasa()
            t.textSize = 22f
            t.color = if (kini || siap) Color.WHITE else 0x80FFFFFF.toInt()
            var nama = l.rumi.substringBefore(",")
            while (t.measureText(nama) > 320f && nama.length > 4) nama = nama.dropLast(2) + "…"
            c.drawText(nama, 1420f, y, t)
            t.textAlign = Paint.Align.RIGHT
            t.color = 0x80FFFFFF.toInt()
            c.drawText("${l.kali * (if (l.arab.contains("،")) 2 else 1)}×", 1780f, y, t)
        }
    }

    private fun lukisDoa(c: Canvas) {
        teksTengah(c, B.t("Doa selepas azan", "Supplication after the adhan"), 690f, 250f, 30f, 0x99FFFFFF.toInt(), Huruf.sedang(), 1000f)
        t.typeface = arab
        t.textSize = 50f
        t.color = Color.WHITE
        t.textAlign = Paint.Align.LEFT
        tulisBlok(c, TeksAzan.DOA_ARAB, 190f, 300f, 1000, Layout.Alignment.ALIGN_CENTER, 1.35f)
        t.typeface = Huruf.biasa()
        t.textSize = 24f
        t.color = 0xB3FFFFFF.toInt()
        tulisBlok(c, TeksAzan.DOA_RUMI, 190f, 610f, 1000, Layout.Alignment.ALIGN_CENTER, 1.3f)
        t.typeface = Huruf.sedang()
        t.textSize = 28f
        t.color = Color.WHITE
        tulisBlok(c, TeksAzan.DOA_MAKSUD, 190f, 730f, 1000, Layout.Alignment.ALIGN_CENTER, 1.3f)
        teksTengah(c, TeksAzan.DOA_SUMBER, 690f, 950f, 20f, 0x80FFFFFF.toInt(), Huruf.biasa(), 800f)
        senaraiKanan(c, -1)
    }

    private fun tulisBlok(c: Canvas, s: String, x: Float, y: Float, lebar: Int, a: Layout.Alignment, ruang: Float) {
        val l = StaticLayout.Builder.obtain(s, 0, s.length, t, lebar).setAlignment(a).setLineSpacing(0f, ruang).build()
        c.save(); c.translate(x, y); l.draw(c); c.restore()
    }

    private fun butang(i: Int, out: RectF) {
        val w = 480f
        val x = W / 2 - w - 20f + i * (w + 40f)
        out.set(x, 640f, x + w, 740f)
    }

    private fun lukisTanya(c: Canvas) {
        if (fasa == 4) {
            teksTengah(c, mesej, W / 2, 540f, 46f, Color.WHITE, Huruf.sedang(), 1600f)
            return
        }
        teksTengah(c, B.t("Dah solat?", "Prayed yet?"), W / 2, 470f, 110f, Color.WHITE, Huruf.tebal(), 1600f)
        teksTengah(c, Solat.nama(solat) + "  ·  " + masa + "  ·  " + tempat, W / 2, 550f, 28f, 0x99FFFFFF.toInt(), Huruf.biasa(), 1400f)
        val label = listOf(B.t("Dah, Alhamdulillah", "Yes, Alhamdulillah"), B.t("Belum, ingatkan 10 minit", "Not yet, remind in 10 min"))
        for (i in 0..1) {
            butang(i, k)
            val f = pilihan == i
            p.color = if (f) Color.WHITE else 0x22FFFFFF
            c.drawRoundRect(k, 50f, 50f, p)
            teksTengah(c, label[i], k.centerX(), k.centerY() + 12f, 32f, if (f) 0xFF0B1020.toInt() else Color.WHITE, Huruf.sedang(), k.width() - 40f)
        }
    }
}
