package com.aku.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.os.Bundle
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Log
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.style.layers.PaintPropertyValue
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.android.style.sources.VectorSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// Peta sendiri: enjin MapLibre, data OpenStreetMap, gaya dalam assets/peta.json.
@SuppressLint("ViewConstructor")
class Peta(private val act: MainActivity, private val penderia: Penderia, private val suara: Suara) : FrameLayout(act) {

    var nav: Navigasi? = null
        private set
    var bilaNav: () -> Unit = {}

    private enum class Keadaan { BIASA, PRATONTON, NAVIGASI }
    private enum class Mod { TIGA_D, DUA_D, UTARA }

    private var keadaan = Keadaan.BIASA
    private var mod = Mod.TIGA_D
    private val mv: MapView
    private var peta: MapLibreMap? = null
    private var gaya: Style? = null
    private var ikut = true
    private var zumLaras = 0.0
    private var pilihan: Laluan? = null
    private var semuaPilihan = emptyList<Laluan>()

    // trafik semasa navigasi: disemak setiap 3 minit
    private var semakAkhir = 0L
    private var sedangSemak = false
    private var cadangan: Laluan? = null
    private var cadanganJimat = 0.0
    private var cadanganHingga = 0.0            // meter pada laluan semasa: selepas ini dah terlepas simpang
    private var cadanganTamat = 0L
    private var tolakPada = -TOLAK
    private var tolakJimat = 0.0
    private var sedangLaluan = false
    private var cubaLagi = 0L
    private var tersentuh = 0L

    // Penanda kereta ialah View biasa di atas peta: lebih licin dan jauh lebih ringan
    // daripada menulis semula sumber peta pada setiap bingkai
    private val penanda = android.widget.ImageView(act)
    private var navLukis: Navigasi? = null
    private var diLukis = 0.0
    private var segLukis = 0

    // kedudukan dipapar (digerakkan licin antara dua bacaan GPS)
    private var pA = 0.0
    private var pO = 0.0
    private var pR = 0.0
    private val dari = DoubleArray(3)
    private val ke = DoubleArray(3)
    private var mula = 0L
    private var tempoh = 1L
    private var fixAkhir = 0L
    private var adaPos = false
    private var lukisAkhir = 0L
    private var zumKini = 16.5
    private var sempit = false
    private var tengahX = 0.5           // kedudukan kereta merentas skrin
    private var tampak = false
    private var kotor = true            // penanda perlu diletak semula
    private var zumSkala = -1.0

    // semasa navigasi, kereta bergerak sepanjang garis laluan (meter), bukan memotong selekoh
    private var navJejak: Navigasi? = null
    private var pD = 0.0
    private var dariD = 0.0
    private var keD = 0.0
    private var lekatDulu: Jejak.Hasil? = null

    // peranti perlahan: kira bingkai yang sempat dilukis semasa kereta bergerak
    private var ringan = act.simpan().getInt("peta_ringan", 0)
    private var diminta = 0
    private var dilukis = 0
    private var ukurSejak = 0L
    private var masaGerak = 0L

    private val tempatan by lazy { Tempatan.buka(act) }
    private fun aset(n: String) = act.assets.open(n).bufferedReader().use { it.readText() }
    private val jalan by lazy { runCatching { Jalan(aset("jalan.txt"), runCatching { Tol(aset("tol.txt")) }.getOrNull()) }.getOrNull() }
    private val kereta = KeretaPeta(act)
    private var tolMasuk: String? = null            // plaza masuk lebuh raya bertutup yang sudah dilalui
    private var plazaKini = ""                      // plaza 3D yang sedang dilukis
    private var panahKini: Langkah? = null
    private val simpang = Simpang(act)
    private var simpangTutup: Langkah? = null       // ditutup oleh pengguna
    private var sekitarDi: LatLng? = null
    private var sedangSekitar = false

    private val kad = act.baris(true)
    private var siang = false
    private lateinit var hakcipta: android.widget.TextView
    private val namaJalan = act.teks("", 16, 0xFF1A2130.toInt(), true)
    private val pil = act.teks("Continue navigation", 17, Color.WHITE, true)
    private val kiri = act.baris(true, Gravity.CENTER_HORIZONTAL)
    private val alat = act.baris()
    private val panel = act.baris(true)
    private val senarai = act.baris(true)
    private val medan = EditText(act)
    private val papan = Papan(act, medan, { cari(medan.text.toString()); papanKekunci(false) }) { papanKekunci(false) }
    private val kotakCari = act.baris()
    private val kemajuan = Kemajuan()
    private val skalaPeta = SkalaPeta()
    private lateinit var btnMod: TextView
    private lateinit var btnSuara: ImageView
    private var carian = 0

    private val bingkai = object : Choreographer.FrameCallback {
        override fun doFrame(t: Long) {
            if (!tampak) return
            Choreographer.getInstance().postFrameCallback(this)
            langkahBingkai()
            if (kotor) {
                kotor = false
                letakPenanda()
            }
        }
    }

    init {
        MapLibre.getInstance(act.applicationContext)
        val o = MapLibreMapOptions.createFromAttributes(act)
            .logoEnabled(false).attributionEnabled(false).compassEnabled(false)
            .foregroundLoadColor(if (waktuSiang()) 0xFFECEFF0.toInt() else 0xFF1D1E2A.toInt())
            .camera(CameraPosition.Builder().target(penderia.terakhir().let { LatLng(it.latitude, it.longitude) }).zoom(16.0).tilt(60.0).build())
        mv = MapView(act, o)
        mv.onCreate(Bundle())
        mv.addOnDidFinishRenderingFrameListener(MapView.OnDidFinishRenderingFrameListener { _, _, _ -> dilukis++ })
        addView(mv, fp(PENUH, PENUH))
        penanda.visibility = View.INVISIBLE
        addView(penanda, LayoutParams(SAIZ_KERETA.px, SAIZ_KERETA.px))
        runCatching { OfflineManager.getInstance(act).setMaximumAmbientCacheSize(300L * 1024 * 1024, null) }
        binaUi()
        mv.addOnDidFailLoadingMapListener { Log.w("Peta", "gagal muat: $it") }
        kesanSentuh()
        mv.getMapAsync { m ->
            peta = m
            m.uiSettings.isCompassEnabled = false
            m.setMaxZoomPreference(19.5)
            m.setStyle(Style.Builder().fromJson(act.assets.open("peta.json").bufferedReader().use { it.readText() })) { s ->
                gaya = s
                warnaPeta(true)
                ringankan()
                parkir()
                trafikPeta()
                latar({ jalan?.geojson() }) { j -> if (j != null) sumber("jalan")?.setGeoJson(j) }
                penderia.terakhir().let { muatSekitar(it.latitude, it.longitude) }
                penderia.terakhir().let { if (!adaPos) letak(it.latitude, it.longitude, 0.0) }
                lukisLaluan()
                ikutKamera(true)
            }
            m.setTileLodPitchThreshold(Math.toRadians(45.0))     // petak jauh di ufuk guna butiran rendah
            m.addOnCameraMoveListener {
                kotor = true
                val z = m.cameraPosition.zoom
                if (kotlin.math.abs(z - zumSkala) > 0.02) { zumSkala = z; skalaPeta.invalidate() }
            }
            m.addOnCameraIdleListener { if (!ikut) m.cameraPosition.target?.let { muatSekitar(it.latitude, it.longitude) } }
            m.addOnMapClickListener { p -> ketikPeta(p) }
            m.addOnMapLongClickListener { p ->
                act.performHaptic()
                pratonton(Tempat("Dropped pin", String.format(Locale.US, "%.5f, %.5f", p.latitude, p.longitude), p.latitude, p.longitude))
                true
            }
        }
    }

    // Kamera bergerak setiap bingkai semasa mengikut kereta, jadi MapLibre tak melaporkan
    // mula gerak isyarat. Kesan seretan terus dari sentuhan.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun kesanSentuh() {
        val had = android.view.ViewConfiguration.get(act).scaledTouchSlop
        var x = 0f
        var y = 0f
        mv.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { x = e.x; y = e.y }
                android.view.MotionEvent.ACTION_MOVE, android.view.MotionEvent.ACTION_POINTER_DOWN ->
                    if (e.pointerCount > 1 || kotlin.math.hypot(e.x - x, e.y - y) > had) {
                        tersentuh = SystemClock.uptimeMillis()
                        if (ikut) { ikut = false; segarUi() }
                    }
            }
            false
        }
    }

    private fun Activity.performHaptic() = window.decorView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)

    // ===== Kitar hayat =====

    fun tunjuk() {
        if (tampak) return
        tampak = true
        visibility = View.VISIBLE
        mv.onStart()
        mv.onResume()
        kotor = true
        ukurSejak = 0L
        Choreographer.getInstance().postFrameCallback(bingkai)
        ikut = keadaan != Keadaan.PRATONTON
        segarUi()
    }

    fun sorok() {
        if (!tampak) return
        tampak = false
        papanKekunci(false)
        mv.onPause()
        mv.onStop()
        visibility = View.GONE
    }

    fun ingatanRendah() = mv.onLowMemory()

    fun musnah() {
        sorok()
        mv.onDestroy()
    }

    fun undur(): Boolean = when {
        papan.visibility == View.VISIBLE -> { papanKekunci(false); true }
        panel.visibility == View.VISIBLE -> { tutupCari(); true }
        keadaan == Keadaan.PRATONTON -> { batalPratonton(); true }
        !ikut -> { sambung(); true }
        else -> false
    }

    // ===== UI =====

    private fun butang(res: Int, bila: (View) -> Unit) = act.ikon(res, 24, Rupa.PUTIH, 11, bila)

    // Siang cerah, malam gelap: ikut syuruk dan maghrib (atau 7 pagi - 7 malam kalau zon solat belum dipilih)
    private fun waktuSiang(): Boolean {
        if (!act.tetapan("peta_siang", true)) return false
        return when (Trafik.sifat("debug.waktu")) { "siang" -> true; "malam" -> false; else -> act.solat.siang }
    }

    fun warnaPeta(paksa: Boolean = false) {
        val baru = waktuSiang()
        if (baru == siang && !paksa) return
        siang = baru
        namaJalan.background = bentuk(if (siang) 0xF01E3358.toInt() else 0xE6E9ECF3.toInt(), 16)
        namaJalan.setTextColor(if (siang) Color.WHITE else 0xFF1A2130.toInt())
        hakcipta.setTextColor(if (siang) 0xFF5A6172.toInt() else 0xFF80839A.toInt())
        skalaPeta.invalidate()
        simpang.siang = siang
        val s = gaya ?: return
        gambar(s)
        runCatching {
            val cerah = JSONObject(aset("peta-siang.json"))
            val asal = JSONObject(aset("peta.json")).getJSONArray("layers")
            for (i in 0 until asal.length()) {
                val l = asal.getJSONObject(i)
                val w = cerah.optJSONObject(l.getString("id")) ?: continue
                val lapis = s.getLayer(l.getString("id")) ?: continue
                val dari = if (siang) w else l.getJSONObject("paint")
                lapis.setProperties(*w.keys().asSequence().map { k ->
                    val v = dari.get(k)
                    PaintPropertyValue(k, if (v is org.json.JSONArray) Expression.raw(v.toString()) else v)
                }.toList().toTypedArray())
            }
        }.onFailure { android.util.Log.w("Peta", "warna", it) }
    }

    private fun binaUi() {
        // gelap di atas supaya bar status jelas
        addView(View(act).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xE60D0F16.toInt(), 0x000D0F16))
        }, fp(PENUH, 120, Gravity.TOP))

        // kiri: mod kamera, kemajuan laluan, zum
        kiri.background = bentuk(Rupa.KAD, 10)
        btnMod = act.teks("3D", 17, Rupa.PUTIH, true).apply {
            gravity = Gravity.CENTER
            background = tekanan(null)
            layoutParams = lp(46, 46)
            setOnClickListener {
                mod = Mod.entries[(mod.ordinal + 1) % 3]
                sambung()
            }
        }
        kiri.addView(btnMod)
        kiri.addView(kemajuan, lp(46, 210))
        kiri.addView(butang(R.drawable.ic_tambah) { zum(1.0) })
        kiri.addView(butang(R.drawable.ic_tolak) { zum(-1.0) })
        kiri.addView(butang(R.drawable.ic_gps) { zumLaras = 0.0; sambung() })
        addView(kiri, fp(MUAT, MUAT, Gravity.START or Gravity.CENTER_VERTICAL, kiri = 16, atas = 56))
        addView(skalaPeta, fp(150, 26, Gravity.START or Gravity.BOTTOM, kiri = 80, bawah = 28))
        hakcipta = act.teks("© OpenStreetMap · OpenMapTiles · OpenFreeMap" + if (Trafik.kunci(act) != null) " · Traffic © TomTom" else "", 10, 0xFF80839A.toInt())
        addView(hakcipta, fp(MUAT, MUAT, Gravity.START or Gravity.BOTTOM, kiri = 18, bawah = 8))

        // kotak carian
        kotakCari.background = tekanan(bentuk(Rupa.KAD, 10))
        kotakCari.ruang(14, 0)
        kotakCari.addView(act.ikon(R.drawable.ic_cari, 22, Rupa.PUDAR))
        kotakCari.addView(act.teks("Search destination", 17, Rupa.PUDAR), lp(MUAT, MUAT, kiri = 12))
        kotakCari.setOnClickListener { bukaCari() }
        addView(kotakCari, fp(330, 50, Gravity.START or Gravity.TOP, kiri = 84, atas = 60))

        // kad kanan
        addView(kad, fp(330, MUAT, Gravity.END or Gravity.TOP, atas = 60, kanan = 16))

        simpang.visibility = View.GONE
        simpang.setOnClickListener {
            simpangTutup = simpang.langkah
            tutupSimpang()
        }
        // skrin lebar: di sebelah kad; skrin 16:9: di kiri, dan kereta dialih ke kanan supaya tak tertutup
        val dm = resources.displayMetrics
        sempit = dm.widthPixels < dm.heightPixels * 2.1
        addView(simpang, if (sempit) fp(430, MUAT, Gravity.START or Gravity.TOP, atas = 60, kiri = 78) else fp(430, MUAT, Gravity.END or Gravity.TOP, atas = 60, kanan = 358))

        namaJalan.gravity = Gravity.CENTER
        namaJalan.background = bentuk(0xE6E9ECF3.toInt(), 16)
        namaJalan.ruang(18, 0)
        namaJalan.maxWidth = 340.px
        addView(namaJalan, fp(MUAT, 32))

        pil.gravity = Gravity.CENTER
        pil.background = tekanan(bentuk(0xFF1E78F0.toInt(), 23))
        pil.ruang(24, 0)
        pil.setOnClickListener { sambung() }
        addView(pil, fp(MUAT, 46, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, bawah = 22))

        // bar alat kanan bawah
        alat.background = bentuk(Rupa.KAD, 10)
        btnSuara = butang(R.drawable.ic_suara) {
            act.simpan().edit().putBoolean("suara_nav", !act.tetapan("suara_nav", true)).apply()
            segarUi()
        }
        alat.addView(btnSuara)
        alat.addView(butang(R.drawable.ic_info) { senaraiArahan() })
        alat.addView(butang(R.drawable.ic_parkir) { dekatNama("Parking") })
        alat.addView(butang(R.drawable.ic_titik) { bukaCari(false) })
        addView(alat, fp(MUAT, MUAT, Gravity.END or Gravity.BOTTOM, kanan = 16, bawah = 16))

        // panel carian
        panel.background = bentuk(0xF50F131A.toInt(), 12)
        panel.isClickable = true
        panel.visibility = View.GONE
        val atas = act.baris()
        medan.apply {
            hint = "Search destination"
            setHintTextColor(Rupa.PUDAR)
            setTextColor(Rupa.PUTIH)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 19 * Rupa.skala)
            background = null
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
            ruang(8, 0)
            showSoftInputOnFocus = false
            setOnClickListener { papanKekunci(true) }
            setOnEditorActionListener { _, _, _ -> cari(text.toString()); papanKekunci(false); true }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    removeCallbacks(cariLewat)
                    if (s.isNullOrBlank()) pintasan() else if (s.trim().length >= 2) postDelayed(cariLewat, 500)
                }
            })
        }
        atas.addView(act.ikon(R.drawable.ic_cari, 22, Rupa.PUDAR), lp(22, 22, kiri = 16))
        atas.addView(medan, lp(0, 54, 1f))
        atas.addView(butang(R.drawable.ic_tutup) { tutupCari() })
        panel.addView(atas, lp(PENUH, 56))
        val kat = act.baris()
        for (k in KATEGORI) kat.addView(act.baris().apply {
            background = tekanan(bentuk(Rupa.JUBIN, 18))
            ruang(13, 0)
            addView(act.ikon(k.ikon, 18, k.warna))
            addView(act.teks(k.nama, 14), lp(MUAT, MUAT, kiri = 7))
            setOnClickListener { dekat(k) }
        }, lp(MUAT, 36, kiri = 8))
        panel.addView(HorizontalScrollView(act).apply { isHorizontalScrollBarEnabled = false; addView(kat) }, lp(PENUH, 44))
        panel.addView(ScrollView(act).apply {
            addView(senarai)
            isScrollbarFadingEnabled = false
        }, lp(PENUH, 0, 1f))
        addView(panel, fp(440, PENUH, Gravity.START, kiri = 84, atas = 56, bawah = 16))
        // di sebelah panel, supaya senarai hasil tak tertutup semasa menaip
        papan.visibility = View.GONE
        addView(papan, fp(620, 290, Gravity.START or Gravity.BOTTOM, kiri = 536, bawah = 16))
        segarUi()
    }

    private val cariLewat = Runnable { cari(medan.text.toString()) }

    private fun segarUi() {
        btnMod.text = when (mod) { Mod.TIGA_D -> "3D"; Mod.DUA_D -> "2D"; Mod.UTARA -> "N" }
        val n = nav
        kemajuan.visibility = if (keadaan == Keadaan.NAVIGASI) View.VISIBLE else View.GONE
        kotakCari.visibility = if (keadaan == Keadaan.BIASA && panel.visibility != View.VISIBLE) View.VISIBLE else View.GONE
        pil.visibility = if (!ikut && keadaan != Keadaan.PRATONTON) View.VISIBLE else View.GONE
        pil.text = if (keadaan == Keadaan.NAVIGASI) "Continue navigation" else "Back to my car"
        btnSuara.setImageResource(if (act.tetapan("suara_nav", true)) R.drawable.ic_suara else R.drawable.ic_senyap)
        if (keadaan == Keadaan.NAVIGASI && n != null) kadNavigasi(n)
        if (keadaan == Keadaan.BIASA) kad.removeAllViews()
        kad.visibility = if (keadaan == Keadaan.BIASA) View.GONE else View.VISIBLE
        bilaNav()
    }

    // Kad arahan hijau kebiruan seperti X50. Dibina sekali, kemudian teks sahaja dikemas kini.
    private var kn: KadNav? = null

    private inner class KadNav {
        val anak = act.ikon(R.drawable.ic_m_terus, 58)
        val jarak = act.teks("", 32, Color.WHITE, true)
        val jalan = act.teks("", 17, 0xFFB9C6E6.toInt(), baris = 2)
        val lorong = act.baris(graviti = Gravity.CENTER)
        val pandu = act.teks("", 16, 0xFF8FB4FF.toInt(), true)
        var untuk: Langkah? = null
        val lalu = act.teks("", 16, Color.WHITE, true)
        val laluIkon = act.ikon(R.drawable.ic_m_terus, 20)
        val barisLalu = act.baris(graviti = Gravity.CENTER)
        val jem = act.teks("", 16, Color.WHITE, true, 2)
        val depan = "KTR".associateWith { j -> Depan(when (j) { 'K' -> 0xFFA3262E.toInt(); 'T' -> 0xFF2A7BEA.toInt(); else -> 0xFF0E8058.toInt() }) }
        val cad = act.baris(true)
        val cadTajuk = act.teks("Faster route", 19, Color.WHITE, true)
        val cadIsi = act.teks("", 15, 0xFFD5E6FF.toInt(), baris = 2)
        val tiba = act.teks("", 18, Color.WHITE, true)
        val masa = act.teks("", 18, Color.WHITE, true)
        val baki = act.teks("", 18, Color.WHITE, true)

        init {
            kad.removeAllViews()
            val luar = act.baris(true)
            luar.background = bentuk(0xFF141B2B.toInt(), 12)
            luar.clipToOutline = true
            val a = act.baris()
            a.ruang(18, 16)
            a.addView(anak)
            val t = act.baris(true)
            t.addView(jarak)
            t.addView(jalan, lp(MUAT, MUAT, atas = 6))
            t.addView(pandu, lp(MUAT, MUAT, atas = 6))
            a.addView(t, lp(0, MUAT, 1f, kiri = 16))
            luar.addView(a, lp(PENUH, MUAT))
            lorong.ruang(8, 0, 8, 12)
            luar.addView(lorong, lp(PENUH, MUAT))
            barisLalu.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFF127C78.toInt(), 0xFF1C6FB4.toInt()))
            barisLalu.addView(lalu)
            barisLalu.addView(laluIkon, lp(20, 20, kiri = 8))
            luar.addView(barisLalu, lp(PENUH, 36))
            jem.gravity = Gravity.CENTER
            jem.ruang(12, 7)
            luar.addView(jem, lp(PENUH, MUAT))
            for (v in depan.values) luar.addView(v.v, lp(PENUH, MUAT, atas = 1))
            val b = act.baris()
            for ((v, k) in listOf(tiba to "arrival", masa to "", baki to "")) b.addView(v.apply { gravity = Gravity.CENTER; contentDescription = k }, lp(0, 48, 1f))
            b.addView(butang(R.drawable.ic_tutup) { tamat() })
            luar.addView(b, lp(PENUH, 48))
            kad.addView(luar, lp(PENUH, MUAT))
            cad.background = bentuk(0xFF164A9C.toInt(), 8)
            cad.ruang(16, 12)
            cad.addView(cadTajuk)
            cad.addView(cadIsi, lp(PENUH, MUAT, atas = 4))
            val c = act.baris()
            for ((n, w, f) in listOf(Triple("Switch", 0xFF1E8E5A.toInt()) { tukarLaluan() }, Triple("Keep", 0xFF34435C.toInt()) { tolakCadangan() }))
                c.addView(act.teks(n, 17, Color.WHITE, true).apply {
                    gravity = Gravity.CENTER
                    background = tekanan(bentuk(w, 8))
                    setOnClickListener { f() }
                }, lp(0, 46, 1f, kiri = if (n == "Keep") 10 else 0))
            cad.addView(c, lp(PENUH, MUAT, atas = 10))
            kad.addView(cad, lp(PENUH, MUAT, atas = 8))
        }
    }

    // Satu baris berwarna: nama dan butiran di kiri, jarak besar di kanan
    private inner class Depan(warna: Int) {
        val nama = act.teks("", 17, Color.WHITE, true)
        val butir = act.teks("", 14, 0xFFE3EBFA.toInt())
        val jarak = act.teks("", 23, Color.WHITE, true)
        val v = act.baris().apply {
            setBackgroundColor(warna)
            ruang(16, 8)
            val a = act.baris(true)
            a.addView(nama)
            a.addView(butir, lp(MUAT, MUAT, atas = 3))
            addView(a, lp(0, MUAT, 1f))
            addView(jarak, lp(MUAT, MUAT, kiri = 10))
        }

        fun isi(x: DiLaluan?, di: Double) {
            v.visibility = if (x == null) View.GONE else View.VISIBLE
            if (x == null) return
            val h = x.harga
            nama.text = when (x.apa.jenis) {
                'K' -> "Speed camera"
                'T' -> x.apa.nama + if (h != null) "  ·  ${Tol.rm(h)}" else ""
                else -> x.apa.nama
            }
            butir.text = when (x.apa.jenis) {
                'K' -> if (x.apa.ada.isBlank()) "" else "Limit ${x.apa.ada} km/h"
                'T' -> if (x.masuk) "Entry  ·  pay at exit" else "Touch 'n Go  ·  SmartTAG  ·  RFID"
                else -> x.apa.kemudahan
            }
            butir.visibility = if (butir.text.isBlank()) View.GONE else View.VISIBLE
            jarak.text = Geo.teks(x.di - di)
        }
    }

    private fun kadNavigasi(n: Navigasi) {
        val k = kn?.takeIf { it.anak.isAttachedToWindow || kad.childCount > 0 && kn === it } ?: KadNav().also { kn = it }
        val l = n.seterusnya
        k.anak.setImageResource(Arahan.ikon(l))
        k.jarak.text = Geo.teks(n.keSeterusnya)
        k.jalan.text = Arahan.jalan(l)
        if (k.untuk !== l) {
            k.untuk = l
            Simpang.barisLorong(act, k.lorong, l)
        }
        val pl = if (n.keSeterusnya < 3000) Arahan.lorong(l) else null
        k.lorong.visibility = if (l.lorong.size >= 2 && n.keSeterusnya < 3000) View.VISIBLE else View.GONE
        k.pandu.visibility = if (pl == null) View.GONE else View.VISIBLE
        if (pl != null) k.pandu.text = pl.teks
        val s = n.kemudian
        k.barisLalu.visibility = if (s == null) View.GONE else View.VISIBLE
        if (s != null) {
            k.lalu.text = "Then ${Geo.teks(s.mula - l.mula)}"
            k.laluIkon.setImageResource(Arahan.ikon(s))
        }
        k.tiba.text = tibaPada(n.bakiMasa)
        k.masa.text = Geo.masa(n.bakiMasa)
        k.masa.setTextColor(if (!n.laluan.trafik) Color.WHITE else warnaLambat(n.bakiLambat))
        val j = n.jemDepan()
        k.jem.visibility = if (j == null) View.GONE else View.VISIBLE
        if (j != null) {
            k.jem.setBackgroundColor(if (j.tutup || j.tahap == 3) 0xFFB3261E.toInt() else 0xFFB65A12.toInt())
            k.jem.text = (if (j.tutup) "Road closed" else "Traffic jam") + (if (j.dari - n.di > 150) " in ${Geo.teks(j.dari - n.di)}" else " here") +
                if (!j.tutup && j.lambat >= 60) "  ·  +${Geo.masa(j.lambat)}" else ""
        }
        for ((q, v) in k.depan) {
            val x = n.perkaraDepan(q, if (q == 'K') 1000.0 else if (q == 'T') 30_000.0 else 60_000.0)
            v.isi(x, n.di)
        }
        kemasSimpang(n)
        val c = cadangan
        k.cad.visibility = if (c == null) View.GONE else View.VISIBLE
        if (c != null) {
            k.cadTajuk.text = if (c.tersekat) "Road blocked ahead" else "Faster route  ·  save ${Geo.masa(cadanganJimat)}"
            k.cadIsi.text = "Arrive ${tibaPada(c.masa)}" + if (c.melalui.isBlank()) "" else "  ·  via ${c.melalui}"
        }
        k.baki.text = Geo.teks(n.bakiJarak)
        kemajuan.t = (n.di / max(1.0, n.laluan.jarak)).toFloat()
        kemajuan.jem = n.jem.filter { it.tahap > 0 }.map { floatArrayOf((it.dari / n.laluan.jarak).toFloat(), (it.ke / n.laluan.jarak).toFloat(), it.tahap.toFloat()) }
        val nj = n.laluan.langkah.lastOrNull { it.mula <= n.di + 1 }?.nama.orEmpty()
        if (namaJalan.text != nj) namaJalan.text = nj
        tolMasuk = n.tolMasuk(tolMasuk)
        plazaTol(n)
        panahSimpang(n)
        kemajuan.invalidate()
    }

    // Tunjuk simpang besar bila dah dekat
    private fun kemasSimpang(n: Navigasi) {
        val l = n.seterusnya
        val perlu = act.tetapan("simpang_besar", true) && Arahan.simpang(l) && l !== simpangTutup && n.luar <= 45 && n.keSeterusnya < Arahan.jarakSimpang(penderia.laju.toFloat())
        if (!perlu) return tutupSimpang()
        if (simpang.langkah !== l) simpang.buka(n.laluan, l, jalanSekitar(n.laluan.pada(l.mula)))
        simpang.kemas(n.di)
        simpang.visibility = View.VISIBLE
    }

    private fun tutupSimpang() {
        simpang.tutup()
        simpang.visibility = View.GONE
    }

    // Bentuk jalan sebenar di sekitar simpang, dari petak peta yang sudah dimuat
    private fun jalanSekitar(p: DoubleArray): List<Simpang.Garis> = runCatching {
        val h = ArrayList<Simpang.Garis>()
        for (f in gaya?.getSourceAs<VectorSource>("omt")?.querySourceFeatures(arrayOf("transportation"), null).orEmpty()) {
            val lebar = when (f.getStringProperty("class")) {
                "motorway", "trunk" -> 11f
                "primary", "secondary" -> 9f
                "tertiary", "minor" -> 6.5f
                "service" -> 4f
                else -> continue
            }
            fun tambah(t: List<Point>) {
                if (t.any { Geo.jarak(p[0], p[1], it.latitude(), it.longitude()) < 400 }) h.add(Simpang.Garis(DoubleArray(t.size * 2) { if (it % 2 == 0) t[it / 2].longitude() else t[it / 2].latitude() }, lebar, (f.getNumberProperty("oneway")?.toInt() ?: 0) != 0))
            }
            when (val g = f.geometry()) {
                is LineString -> tambah(g.coordinates())
                is MultiLineString -> g.coordinates().forEach { tambah(it) }
                else -> {}
            }
        }
        h
    }.onFailure { Log.w("Peta", "simpang", it) }.getOrDefault(emptyList())

    private fun ringkasan(l: Laluan): String {
        val t = l.perkara.count { it.apa.jenis == 'T' }
        val r = l.perkara.count { it.apa.jenis == 'R' }
        val rm = Tol.jumlah(l.perkara)
        val penuh = l.perkara.none { it.apa.jenis == 'T' && it.harga == null && !it.masuk }        // "+" kalau ada plaza yang harganya tak diketahui
        return (if (t > 0) "  ·  $t toll${if (t > 1) "s" else ""}" + (if (rm > 0) " ${Tol.rm(rm)}${if (penuh) "" else "+"}" else "") else "") + if (r > 0) "  ·  $r R&R" else ""
    }

    private fun tibaPada(saat: Double) = SimpleDateFormat("HH:mm", Locale.US).format(Date(System.currentTimeMillis() + (saat * 1000).toLong()))
    private fun warnaLambat(s: Double) = if (s < 60) 0xFF5BE39A.toInt() else if (s < 600) 0xFFFFB648.toInt() else 0xFFFF7A6E.toInt()

    // Satu pilihan laluan: masa, jarak, waktu sampai dan jem
    private fun barisPilihan(t: Tempat, l: Laluan) = act.baris().apply {
        background = tekanan(bentuk(if (l === pilihan) 0xFF1B4038.toInt() else Rupa.JUBIN, 8))
        ruang(12, 0)
        val k = act.baris(true)
        k.addView(act.teks("${Geo.masa(l.masa)}  ·  ${Geo.teks(l.jarak)}", 18, 0xFF38E0B8.toInt(), true))
        k.addView(act.teks("Arrive ${tibaPada(l.masa)}" + ringkasan(l) + if (l.melalui.isBlank()) "" else "  ·  via ${l.melalui}", 15, 0xFFD3DBEC.toInt(), baris = 2), lp(MUAT, MUAT, atas = 3))
        addView(k, lp(0, MUAT, 1f))
        addView(act.teks(if (l.tersekat || l.jem.any { it.tutup }) "Closed" else if (l.lambat >= 60) "+${Geo.masa(l.lambat)}" else "Clear", 15, warnaLambat(if (l.jem.any { it.tutup }) 999.0 else l.lambat), true))
        setOnClickListener {
            pilihan = l
            kadPratonton(t, l)
            lukisLaluan()
        }
    }

    private fun kadPratonton(t: Tempat, l: Laluan?, ralat: Boolean = false) {
        kn = null
        kad.removeAllViews()
        val b = act.baris(true)
        b.background = bentuk(0xF20F1720.toInt(), 8)
        b.ruang(18, 16)
        val a = act.baris()
        a.addView(act.teks(t.nama, 21, Rupa.PUTIH, true, 2), lp(0, MUAT, 1f))
        a.addView(butang(R.drawable.ic_tutup) { batalPratonton() })
        b.addView(a, lp(PENUH, MUAT))
        if (t.alamat.isNotBlank()) b.addView(act.teks(t.alamat, 14, Rupa.PUDAR, baris = 2), lp(PENUH, MUAT, atas = 4))
        if (l != null && l.trafik) for (x in semuaPilihan) b.addView(barisPilihan(t, x), lp(PENUH, 60, atas = 8))
        else b.addView(
            act.teks(
                when {
                    l != null -> "${Geo.masa(l.masa)}  ·  ${Geo.teks(l.jarak)}  ·  ${tibaPada(l.masa)}"
                    ralat -> "Laluan tak dapat dikira. Semak internet."
                    else -> "Mengira laluan…"
                }, if (ralat) 15 else 22, if (ralat) 0xFFFFB4A8.toInt() else 0xFF38E0B8.toInt(), true, 2
            ), lp(PENUH, MUAT, atas = 14)
        )
        if (l != null && !l.trafik && ringkasan(l).isNotEmpty()) b.addView(act.teks(ringkasan(l).removePrefix("  ·  "), 15, Rupa.PUDAR), lp(PENUH, MUAT, atas = 6))
        if (l != null && !l.trafik) b.addView(act.teks(if (Trafik.kunci(act) == null) "Traffic belum dihidupkan. Tekan untuk set." else "Tanpa trafik: ${ralatTrafik ?: "TomTom tak menjawab"}", 14, 0xFFFFB648.toInt(), baris = 2).apply {
            if (Trafik.kunci(act) == null) setOnClickListener { act.sediaTrafik() }
        }, lp(PENUH, MUAT, atas = 8))
        b.addView(act.teks(if (ralat) "Try again" else "Start", 19, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            alpha = if (l != null || ralat) 1f else 0.4f
            background = tekanan(bentuk(0xFF1E78F0.toInt(), 8))
            setOnClickListener { if (l != null) mulaNav(l) else if (ralat) pratonton(t) }
        }, lp(PENUH, 52, atas = 14))
        val c = act.baris()
        for ((ikon, nama, kunci) in listOf(Triple(R.drawable.ic_rumah, "Set Home", "rumah"), Triple(R.drawable.ic_kerja, "Set Work", "kerja"), Triple(R.drawable.ic_tambah, if (sendiri().any { sama(it, t) }) "Remove" else "Save", "sendiri"))) c.addView(act.baris(graviti = Gravity.CENTER).apply {
            background = tekanan(bentuk(Rupa.JUBIN, 8))
            addView(act.ikon(ikon, 18))
            addView(act.teks(nama, 14), lp(MUAT, MUAT, kiri = 5))
            setOnClickListener {
                if (kunci == "sendiri") return@setOnClickListener tambahSendiri(t)
                act.simpan().edit().putString(kunci, t.json().toString()).apply()
                Toast.makeText(act, "${t.nama} disimpan", Toast.LENGTH_SHORT).show()
            }
        }, lp(0, 42, 1f, kiri = if (kunci == "rumah") 0 else 8))
        b.addView(c, lp(PENUH, MUAT, atas = 10))
        kad.addView(b, lp(PENUH, MUAT))
    }

    private fun senaraiArahan() {
        val l = nav?.laluan ?: pilihan
        if (l == null) {
            Toast.makeText(act, "Pilih destinasi dulu", Toast.LENGTH_SHORT).show()
            return
        }
        val di = nav?.di ?: 0.0
        AlertDialog.Builder(act).setTitle("${l.tuju.nama}  ·  ${Geo.teks(l.jarak)}")
            .setItems(l.langkah.filter { it.jenis != "depart" && it.mula >= di }.map {
                "${Geo.teks(it.mula - di)}   ${Arahan.ayat(it).replaceFirstChar { c -> c.uppercase() }}"
            }.toTypedArray(), null)
            .setPositiveButton("Tutup", null).show()
    }

    // ===== Carian =====

    fun bukaCari(kekunci: Boolean = true) {
        panel.visibility = View.VISIBLE
        segarUi()
        if (medan.text.isBlank()) pintasan()
        if (kekunci) papanKekunci(true)
    }

    private fun tutupCari() {
        papanKekunci(false)
        carian++
        panel.visibility = View.GONE
        medan.setText("")
        hasil(emptyList())
        segarUi()
    }

    private fun papanKekunci(v: Boolean) {
        val i = act.getSystemService(Activity.INPUT_METHOD_SERVICE) as InputMethodManager
        i.hideSoftInputFromWindow(medan.windowToken, 0)
        papan.visibility = if (v) View.VISIBLE else View.GONE
        if (v) medan.requestFocus() else medan.clearFocus()
    }

    private fun barisHasil(ikon: Int, tajuk: String, bawah: String, hujung: String, bila: () -> Unit) = act.baris().apply {
        background = tekanan(null)
        ruang(16, 0)
        addView(act.ikon(ikon, 22, Rupa.PUDAR))
        val t = act.baris(true)
        t.addView(act.teks(tajuk, 17))
        if (bawah.isNotBlank()) t.addView(act.teks(bawah, 13, Rupa.PUDAR), lp(MUAT, MUAT, atas = 4))
        addView(t, lp(0, MUAT, 1f, kiri = 14, kanan = 8))
        addView(act.teks(hujung, 14, Rupa.PUDAR))
        layoutParams = lp(PENUH, 62)
        setOnClickListener { bila() }
    }

    private fun mesej(s: String) {
        senarai.removeAllViews()
        senarai.addView(act.teks(s, 16, Rupa.PUDAR, baris = 3), lp(PENUH, MUAT, kiri = 18, atas = 20, kanan = 18))
    }

    private fun sejarah(): List<Tempat> = runCatching {
        val a = JSONArray(act.simpan().getString("sejarah", "[]"))
        (0 until a.length()).mapNotNull { Tempat.dari(a.getString(it)) }
    }.getOrDefault(emptyList())

    private fun pintasan() {
        senarai.removeAllViews()
        for ((k, n, i) in listOf(Triple("rumah", "Home", R.drawable.ic_rumah), Triple("kerja", "Work", R.drawable.ic_kerja))) {
            val t = Tempat.dari(act.simpan().getString(k, null))
            senarai.addView(barisHasil(i, n, t?.nama ?: "Cari tempat, kemudian tekan Set $n", "") { if (t != null) pratonton(t) })
        }
        act.parkirAkhir()?.let { r -> tempatParkir(r).let { t -> senarai.addView(barisHasil(R.drawable.ic_parkir, t.nama, t.alamat, jauh(t)) { pratonton(t) }) } }
        for (t in sendiri()) senarai.addView(barisHasil(R.drawable.ic_pin, t.nama, "Tempat sendiri", jauh(t)) { pratonton(t) })
        for (t in sejarah()) senarai.addView(barisHasil(R.drawable.ic_sejarah, t.nama, t.alamat, jauh(t)) { pratonton(t) })
    }

    // ===== Last parking dan tempat sendiri =====

    private fun tempatParkir(r: RekodParkir) = Tempat("Last Parking", listOf(act.waktu(r.masa), if (r.dekat.isBlank()) "" else "dekat ${r.dekat}").filter { it.isNotBlank() }.joinToString("  ·  "), r.lat, r.lon)
    fun parkir() = titik("parkir", listOfNotNull(act.parkirAkhir()?.let { tempatParkir(it) }))
    fun tunjukParkir(r: RekodParkir) = pratonton(tempatParkir(r))

    private fun sendiri(): List<Tempat> = runCatching {
        val a = JSONArray(act.simpan().getString("sendiri", "[]"))
        (0 until a.length()).mapNotNull { Tempat.dari(a.getString(it)) }
    }.getOrDefault(emptyList())

    private fun sama(a: Tempat, b: Tempat) = Geo.jarak(a.lat, a.lon, b.lat, b.lon) < 5

    private fun simpanSendiri(h: List<Tempat>) {
        act.simpan().edit().putString("sendiri", JSONArray(h.map { it.json().toString() }).toString()).apply()
        sekitarDi = null
        muatSekitar(pA, pO)
    }

    private fun tambahSendiri(t: Tempat) {
        if (sendiri().any { sama(it, t) }) {
            simpanSendiri(sendiri().filter { !sama(it, t) })
            Toast.makeText(act, "Dibuang dari tempat sendiri", Toast.LENGTH_SHORT).show()
            return kadPratonton(t, pilihan)
        }
        val m = EditText(act).apply {
            setText(if (t.nama == "Dropped pin" || t.nama == "Last Parking") "" else t.nama)
            hint = "Nama kedai atau tempat"
            isSingleLine = true
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_DONE
        }
        AlertDialog.Builder(act).setTitle("Save place").setView(m).setNegativeButton("Cancel", null).setPositiveButton("Save") { _, _ ->
            val n = m.text.toString().trim()
            if (n.isEmpty()) return@setPositiveButton
            val b = Tempat(n, "Tempat sendiri", t.lat, t.lon)
            simpanSendiri(sendiri() + b)
            if (keadaan == Keadaan.PRATONTON) kadPratonton(b, pilihan)
        }.show()
    }

    // Data terbuka tak selengkap Google: buka app atau laman Google Maps untuk carian yang sama
    private fun google(q: String) {
        val p = penderia.terakhir()
        val u = android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=" + android.net.Uri.encode(q))
        val g = android.net.Uri.parse(String.format(Locale.US, "geo:%.5f,%.5f?q=%s", p.latitude, p.longitude, android.net.Uri.encode(q)))
        if (runCatching { act.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, g).setPackage("com.google.android.apps.maps")) }.isFailure &&
            runCatching { act.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, u)) }.isFailure)
            Toast.makeText(act, "Tiada Google Maps atau browser dalam player", Toast.LENGTH_LONG).show()
    }

    private fun jauh(t: Tempat) = penderia.terakhir().let { Geo.teks(Geo.jarak(it.latitude, it.longitude, t.lat, t.lon)) }

    private fun <T> latar(kerja: () -> T, siap: (T?) -> Unit) {
        thread {
            val r = runCatching(kerja).onFailure { Log.w("Peta", "servis", it) }.getOrNull()
            act.runOnUiThread { if (!act.isFinishing) siap(r) }
        }
    }

    fun cari(q: String, terus: Boolean = false) {
        if (q.isBlank()) return
        removeCallbacks(cariLewat)
        val id = ++carian
        if (senarai.childCount == 0 || terus) mesej("Mencari…")
        val p = penderia.terakhir()
        val c = q.trim()
        // kedai dalam app dulu (serta-merta, tanpa internet), kemudian tambah hasil internet
        latar({
            var net: List<Tempat>? = null
            val internet = thread { net = runCatching { Servis.cari(c, p.latitude, p.longitude) }.onFailure { Log.w("Peta", "carian", it) }.getOrNull() }
            val soalan = Tempatan.Soalan(c)
            val milik = sendiri().filter { soalan.nilai(it.nama) != null }
            val sini = tempatan?.cari(c, p.latitude, p.longitude) { id != carian }.orEmpty()
            if (id != carian) return@latar null
            if (!terus && sini.isNotEmpty()) Tempatan.gabung(c, sini, emptyList(), p.latitude, p.longitude).let { h -> act.runOnUiThread { if (id == carian) papar(milik + h, c) } }
            internet.join()
            val n = net
            if (n == null && sini.isEmpty() && milik.isEmpty()) null else milik + Tempatan.gabung(c, sini, n.orEmpty(), p.latitude, p.longitude)
        }) { h ->
            if (id != carian) return@latar
            when {
                h == null -> mesej("Carian gagal. Semak internet.")
                h.isEmpty() -> { mesej("Tiada hasil untuk \"$q\"."); senarai.addView(barisGoogle(c)) }
                terus -> { tutupCari(); pratonton(h[0]) }
                else -> papar(h, c)
            }
        }
    }

    // Dari arahan suara: cari dan terus kira laluan
    fun pergi(q: String) {
        bukaCari(false)
        cari(q, true)
    }

    fun dekatNama(n: String) = KATEGORI.firstOrNull { it.nama == n }?.let { dekat(it) }

    private fun dekat(k: Kategori) {
        papanKekunci(false)
        removeCallbacks(cariLewat)
        val id = ++carian
        panel.visibility = View.VISIBLE
        segarUi()
        mesej("Mencari ${k.nama} berdekatan…")
        val p = penderia.terakhir()
        latar({
            if (k.jalan != null) return@latar jalan?.dekat(k.jalan, p.latitude, p.longitude).orEmpty().map { Tempat(it.nama, it.kemudahan, it.lat, it.lon) }
            val sini = tempatan?.berdekatan(k.jenis, p.latitude, p.longitude).orEmpty().map { Tempatan.tempat(it) }
            if (sini.size >= 3) sini
            else (sini + runCatching { Servis.berdekatan(k.tapis, k.nama, p.latitude, p.longitude, k.jejari) }.getOrElse { if (sini.isEmpty()) throw it else emptyList() })
                .sortedBy { Geo.jarak(p.latitude, p.longitude, it.lat, it.lon) }
        }) { h ->
            if (id != carian) return@latar
            when {
                h == null -> mesej("Carian gagal. Semak internet.")
                h.isEmpty() -> mesej("Tiada ${k.nama} berdekatan.")
                else -> papar(h)
            }
        }
    }

    // Kedai dan tempat dari data dalam app, dilukis di sekitar kereta (atau di tempat peta diseret)
    private fun muatSekitar(a: Double, o: Double) {
        val g = gaya ?: return
        val d = sekitarDi
        if (sedangSekitar || d != null && Geo.jarak(d.latitude, d.longitude, a, o) < 700) return
        sedangSekitar = true
        latar({
            val t = tempatan
            val milik = sendiri()
            if (t == null || !t.ada(a, o)) null else t.sekitar(a, o, 2.2, if (ringan > 1) 150 else 420).let { h ->
                val f = JSONArray()
                for (x in milik) f.put(JSONObject().put("type", "Feature").put("properties", JSONObject().put("nama", x.nama).put("i", "p-kedai").put("s", -1).put("j", 1))
                    .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray(listOf(x.lon, x.lat)))))
                h.forEachIndexed { i, x ->
                    f.put(JSONObject().put("type", "Feature").put("properties", JSONObject().put("nama", x.nama).put("i", x.jenis.ikon).put("s", i).put("j", if (x.jenama) 1 else 0))
                        .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray(listOf(x.lon, x.lat)))))
                }
                JSONObject().put("type", "FeatureCollection").put("features", f).toString()
            }
        }) { j ->
            sedangSekitar = false
            sekitarDi = LatLng(a, o)
            // di luar liputan data sendiri, guna tempat dari petak peta
            g.getLayer("poi")?.setProperties(PropertyFactory.visibility(if (j == null) Property.VISIBLE else Property.NONE))
            sumber("tempat")?.setGeoJson(j ?: KOSONG)
        }
    }

    // Peranti yang tak sempat melukis: 1 = tanpa bangunan 3D, 2 = kurang tempat dan pandangan lebih rendah
    private fun ringankan() {
        gaya?.getLayer("bangunan")?.setProperties(PropertyFactory.visibility(if (ringan > 0) Property.NONE else Property.VISIBLE))
    }

    private fun ukurLancar(kini: Long) {
        val beza = kini - ukurSejak
        ukurSejak = kini
        if (beza > 500) return          // kereta baru bergerak
        diminta++
        masaGerak += beza
        if (masaGerak < 6000) return
        val fps = dilukis * 1000f / masaGerak
        val cukup = diminta > 40
        masaGerak = 0
        diminta = 0
        dilukis = 0
        if (!cukup) return
        act.simpan().edit().putInt("peta_fps", fps.roundToInt()).apply()
        if (fps < 18 && ringan < 2) {
            ringan++
            act.simpan().edit().putInt("peta_ringan", ringan).apply()
            Log.i("Peta", "fps $fps, ringan $ringan")
            ringankan()
            sekitarDi = null
        }
    }

    private fun papar(h: List<Tempat>, q: String? = null) {
        senarai.removeAllViews()
        for (t in h) senarai.addView(barisHasil(R.drawable.ic_pin, t.nama, t.alamat, jauh(t)) { pratonton(t) })
        if (q != null) senarai.addView(barisGoogle(q))
        hasil(h)
    }

    private fun barisGoogle(q: String) = barisHasil(R.drawable.ic_cari, "Search \"$q\" in Google Maps", "Kalau kedai tu tiada dalam senarai", "") { google(q) }

    private fun hasil(h: List<Tempat>) = titik("hasil", h)

    private fun ketikPeta(p: LatLng): Boolean {
        if (keadaan == Keadaan.NAVIGASI) return false
        val m = peta ?: return false
        val s = m.projection.toScreenLocation(p)
        val r = 22.px.toFloat()
        val f = m.queryRenderedFeatures(RectF(s.x - r, s.y - r, s.x + r, s.y + r), "hasil", "parkir", "jenama", "tempat-ku", "poi").firstOrNull() ?: return false
        val nama = listOf("nama", "name:latin", "name").firstNotNullOfOrNull { k -> if (f.hasNonNullValueForProperty(k)) f.getStringProperty(k) else null } ?: return false
        val g = f.geometry() as? org.maplibre.geojson.Point
        pratonton(Tempat(nama, "", g?.latitude() ?: p.latitude, g?.longitude() ?: p.longitude))
        return true
    }

    // ===== Laluan =====

    private var ralatTrafik: String? = null

    // Utas latar. Ikut trafik kalau kunci TomTom ada; kalau gagal, laluan biasa tanpa trafik.
    private fun kiraLaluan(lat: Double, lon: Double, arah: Float?, t: Tempat, lain: Int = 0): List<Laluan> {
        Trafik.buka(act)?.let { k ->
            runCatching { k.laluan(lat, lon, arah, t, lain) }.onSuccess { ralatTrafik = null; it.forEach { x -> jalan?.isi(x, tolMasuk) }; return it }.onFailure { ralatTrafik = (it as? Trafik.Ralat)?.message }
        }
        return listOf(Servis.laluan(lat, lon, arah, t).also { jalan?.isi(it, tolMasuk) })
    }

    // Warna jem pada semua jalan
    fun trafikPeta() {
        val s = gaya ?: return
        s.removeLayer("trafik")
        s.removeSource("trafik")
        val k = Trafik.kunci(act)
        if (k == null || !act.tetapan("trafik_peta", true)) return
        val t = TileSet("2.1.0", Trafik.petak(k))
        t.minZoom = 6f
        t.maxZoom = 16f
        s.addSource(VectorSource("trafik", t))
        val sebelah = { n: Double -> """["case",["==",["get","traffic_road_coverage"],"one_side"],$n,0]""" }
        s.addLayerBelow(
            LineLayer("trafik", "trafik").withSourceLayer("Traffic flow")
                .withFilter(Expression.raw("""["any",["==",["get","road_closure"],true],["<",["to-number",["get","traffic_level"],1],0.75]]"""))
                .withProperties(
                    PropertyFactory.lineColor(Expression.raw("""["case",["==",["get","road_closure"],true],"#7a1420",["step",["to-number",["get","traffic_level"],1],"#a3161b",0.15,"#e23b36",0.4,"#f07a2a",0.6,"#f2b632"]]""")),
                    PropertyFactory.lineWidth(Expression.raw("""["interpolate",["exponential",1.5],["zoom"],6,1,12,2.5,15,4.5,17,9,19,20]""")),
                    // pandu sebelah kiri: setiap arah di sebelah kiri garis tengah
                    PropertyFactory.lineOffset(Expression.raw("""["interpolate",["exponential",1.5],["zoom"],11,${sebelah(-1.0)},15,${sebelah(-2.5)},17,${sebelah(-5.5)},19,${sebelah(-12.0)}]""")),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND)
                ), "lain"
        )
    }

    private fun semakTrafik(n: Navigasi) {
        val kini = SystemClock.uptimeMillis()
        if (cadangan != null && (kini > cadanganTamat || n.di > cadanganHingga)) tolakCadangan(false)
        if (sedangSemak || sedangLaluan || cadangan != null || n.luar > 45 || n.bakiJarak < 1500 || kini - semakAkhir < if (Trafik.ujian == null) 180_000L else 15_000L) return
        val k = Trafik.buka(act) ?: return
        semakAkhir = kini
        sedangSemak = true
        val di = n.di
        val arah = n.arahJalan.toFloat()
        val (la, lo) = n.baki()
        latar({ (if (n.laluan.trafik) k.semak(la, lo, n.laluan.tuju) else k.laluan(la[0], lo[0], arah, n.laluan.tuju).let { Semakan(it[0], null) }).also { s -> jalan?.isi(s.kini); s.lain?.let { jalan?.isi(it) } } }) { r ->
            sedangSemak = false
            if (r == null || nav !== n) return@latar
            if (!n.laluan.trafik) {                 // bermula tanpa trafik: tukar kepada laluan yang tahu jem
                ganti(r.kini)
                return@latar
            }
            n.kemasTrafik(r.kini, di)
            val l = r.lain
            if (l != null) {
                val jimat = r.kini.masa - l.masa
                val pernah = kini - tolakPada < TOLAK && jimat < tolakJimat + 180
                if (l.tersekat || jimat >= 60 && !pernah) {
                    cadangan = l
                    cadanganJimat = jimat
                    cadanganHingga = di + (if (l.cabang > 0) l.cabang else 400.0) - 60
                    cadanganTamat = SystemClock.uptimeMillis() + 90_000L
                    if (act.tetapan("trafik_auto", false)) tukarLaluan()
                    else suara.cakap(listOf("laju"), "A faster route is available, saving ${max(1, (jimat / 60).roundToInt())} minutes")
                }
            }
            if (nav === n) {
                lukisLaluan()
                kadNavigasi(n)
            }
        }
    }

    private fun tukarLaluan() {
        val l = cadangan ?: return
        cadangan = null
        suara.cakap(listOf("tukar"), "Switching to the faster route")
        ganti(l)
    }

    private fun tolakCadangan(oleh: Boolean = true) {
        if (cadangan == null) return
        cadangan = null
        tolakPada = SystemClock.uptimeMillis()
        tolakJimat = cadanganJimat
        lukisLaluan()
        if (oleh) nav?.let { kadNavigasi(it) }
    }

    // Tukar laluan tanpa menghentikan navigasi
    private fun ganti(l: Laluan) {
        cadangan = null
        nav = Navigasi(l)
        semakAkhir = SystemClock.uptimeMillis()
        penderia.lokasi?.let { p -> nav?.kemas(p.latitude, p.longitude, if (p.hasBearing() && p.speed > 2.5f) p.bearing else null, if (p.hasAccuracy()) p.accuracy else 20f) }
        lukisLaluan()
        segarUi()
    }

    fun pratonton(t: Tempat) {
        papanKekunci(false)
        panel.visibility = View.GONE
        nav = null
        cadangan = null
        pilihan = null
        semuaPilihan = emptyList()
        tutupSimpang()
        ikut = false
        keadaan = Keadaan.PRATONTON
        kadPratonton(t, null)
        titik("tuju", listOf(t))
        hasil(emptyList())
        lukisLaluan()
        segarUi()
        val p = penderia.terakhir()
        val id = ++carian
        latar({ kiraLaluan(p.latitude, p.longitude, null, t, 2) }) { r ->
            if (id != carian || keadaan != Keadaan.PRATONTON) return@latar
            val l = r?.firstOrNull()
            semuaPilihan = r.orEmpty()
            pilihan = l
            kadPratonton(t, l, l == null)
            lukisLaluan()
            if (l != null) lihatSemua(l)
        }
    }

    private fun lihatSemua(l: Laluan) {
        val b = LatLngBounds.Builder()
        for (i in l.lat.indices step max(1, l.lat.size / 300)) b.include(LatLng(l.lat[i], l.lon[i]))
        b.include(LatLng(l.tuju.lat, l.tuju.lon))
        b.include(LatLng(pA, pO))
        runCatching { peta?.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 0.0, 0.0, 110.px, 90.px, 390.px, 60.px), 900) }
    }

    private fun batalPratonton() {
        carian++
        pilihan = null
        semuaPilihan = emptyList()
        keadaan = Keadaan.BIASA
        titik("tuju", emptyList())
        hasil(emptyList())
        lukisLaluan()
        sambung()
    }

    private fun mulaNav(l: Laluan) {
        val t = l.tuju
        val baru = (listOf(t) + sejarah().filter { it.nama != t.nama || Geo.jarak(it.lat, it.lon, t.lat, t.lon) > 100 }).take(12)
        act.simpan().edit().putString("sejarah", JSONArray(baru.map { it.json().toString() }).toString()).apply()
        pilihan = null
        semuaPilihan = emptyList()
        cadangan = null
        tolakPada = -TOLAK
        semakAkhir = SystemClock.uptimeMillis()
        hasil(emptyList())
        nav = Navigasi(l)
        keadaan = Keadaan.NAVIGASI
        kn = null
        zumLaras = 0.0
        val w = java.util.Calendar.getInstance().apply { add(java.util.Calendar.SECOND, l.masa.toInt()) }.let { Arahan.waktu(it.get(java.util.Calendar.HOUR_OF_DAY), it.get(java.util.Calendar.MINUTE)) }
        suara.cakap(listOf("mula") + w.klip, "Starting route guidance. ${w.ayat}")
        penderia.lokasi?.let { lokasi(it) }
        lukisLaluan()
        sambung()
    }

    fun tamat() {
        nav = null
        cadangan = null
        kn = null
        tolMasuk = null
        plazaKini = ""
        panahKini = null
        namaJalan.text = ""
        for (x in listOf("tol3d", "panah", "panah-mata")) sumber(x)?.setGeoJson(KOSONG)
        tutupSimpang()
        keadaan = Keadaan.BIASA
        titik("tuju", emptyList())
        lukisLaluan()
        sambung()
    }

    private fun sambung() {
        ikut = true
        segarUi()
        peta?.cancelTransitions()
        // MapLibre abaikan kedudukan yang sama dengan simpanannya, walaupun peta sudah diseret:
        // zum beza sedikit pastikan kamera betul-betul kembali ke kereta
        zumKini = zumSasar() + if (kotlin.math.abs(zumKini - zumSasar()) < 0.002) 0.004 else 0.0
        tengahX = tengahSasar()
        lukisAkhir = 0L
        if (adaPos && width > 0) peta?.moveCamera(CameraUpdateFactory.newCameraPosition(kamera()))
    }

    private fun kiraSemula(l: Location) {
        val n = nav ?: return
        val kini = SystemClock.uptimeMillis()
        if (sedangLaluan || kini < cubaLagi) return
        sedangLaluan = true
        val arah = if (l.hasBearing() && l.speed > 2.5f) l.bearing else null
        suara.cakap(listOf("semula"), "Recalculating route")
        latar({
            // cuba ikut arah kereta dulu; kalau tiada jalan sepadan, tanpa arah
            runCatching { kiraLaluan(l.latitude, l.longitude, arah, n.laluan.tuju) }
                .getOrElse { kiraLaluan(l.latitude, l.longitude, null, n.laluan.tuju) }.first()
        }) { r ->
            sedangLaluan = false
            cubaLagi = SystemClock.uptimeMillis() + if (r == null) 10_000L else 4_000L
            if (r != null && nav === n) {
                ganti(r)
            }
        }
    }

    // ===== Lokasi =====

    fun lokasi(l: Location) {
        muatSekitar(l.latitude, l.longitude)
        var a = l.latitude
        var o = l.longitude
        val bergerak = l.hasSpeed() && l.speed > 1.2f
        var r = if (l.hasBearing() && bergerak) l.bearing.toDouble() else ke[2]
        val n = nav
        var diLaluan = false
        if (n != null) {
            n.kemas(a, o, if (l.hasBearing() && l.speed > 2.5f) l.bearing else null, if (l.hasAccuracy()) l.accuracy else 20f)
            if (n.luar <= 45) {
                a = n.lat
                o = n.lon
                r = n.arahJalan
                diLaluan = true
            }
            (n.sebut(l.speed * 3.6f) ?: n.sebutJem() ?: if (act.tetapan("amaran_jalan", true)) n.sebutPerkara() else null)?.let { s -> suara.cakap(s.klip, s.ayat) }
            if (n.sampai) {
                suara.cakap(listOf("sampai"), "You have arrived at your destination")
                Toast.makeText(act, "Sampai: ${n.laluan.tuju.nama}", Toast.LENGTH_LONG).show()
                tamat()
            } else {
                if (n.sesat) kiraSemula(l) else semakTrafik(n)
                kemasLaluan(n)
                kadNavigasi(n)
                bilaNav()
            }
        }
        // GPS lapor kedudukan yang sudah lepas: gerakkan ke tempat kereta akan berada pada bacaan seterusnya
        val depan = if (bergerak) l.speed * 0.9 else 0.0
        if (diLaluan && nav === n && n != null) letak(a, o, r, n, min(n.laluan.jarak, n.di + depan))
        else {
            if (bergerak) {
                val rad = Math.toRadians(r)
                a += depan * kotlin.math.cos(rad) / Geo.METER
                o += depan * kotlin.math.sin(rad) / (Geo.METER * kotlin.math.cos(Math.toRadians(a)))
            }
            val j = lekatJalan(a, o, if (bergerak) r else null, if (l.hasAccuracy()) l.accuracy.toDouble() else 15.0)
            if (j != null) letak(j.lat, j.lon, if (bergerak) j.arah else r) else letak(a, o, r)
        }
        // kembali ikut kereta selepas 25 saat tak disentuh, bila sedang memandu
        if (!ikut && keadaan != Keadaan.PRATONTON && bergerak && panel.visibility != View.VISIBLE && SystemClock.uptimeMillis() - tersentuh > 25_000L) sambung()
    }

    // Cari jalan yang sedang dilukis di bawah kereta
    private fun lekatJalan(a: Double, o: Double, arah: Double?, tepat: Double): Jejak.Hasil? {
        val m = peta ?: return null
        if (gaya == null || !tampak || width == 0) return null
        val dulu = lekatDulu?.takeIf { Geo.jarak(it.lat, it.lon, a, o) < 80 }
        // berhenti: GPS hanyut, jadi kekal di tempat lekat yang terakhir
        if (arah == null && dulu != null && Geo.jarak(dulu.lat, dulu.lon, a, o) < 30) return dulu
        val had = (tepat * 1.5).coerceIn(18.0, 35.0)
        val kotak = RectF()
        for ((i, d) in listOf(-1.0 to -1.0, -1.0 to 1.0, 1.0 to -1.0, 1.0 to 1.0).withIndex()) {
            val t = m.projection.toScreenLocation(LatLng(a + d.first * had / Geo.METER, o + d.second * had / Geo.METER))
            if (i == 0) kotak.set(t.x, t.y, t.x, t.y) else kotak.union(t.x, t.y)
        }
        if (!kotak.intersect(0f, 0f, width.toFloat(), height.toFloat())) return null
        val garis = ArrayList<DoubleArray>()
        fun tambah(p: List<org.maplibre.geojson.Point>) = garis.add(DoubleArray(p.size * 2) { if (it % 2 == 0) p[it / 2].longitude() else p[it / 2].latitude() })
        for (f in m.queryRenderedFeatures(kotak, "lebuhraya", "jalan-besar", "jalan-sedang", "jalan-kecil")) when (val g = f.geometry()) {
            is org.maplibre.geojson.LineString -> tambah(g.coordinates())
            is org.maplibre.geojson.MultiLineString -> g.coordinates().forEach { tambah(it) }
            else -> {}
        }
        return Jejak.lekat(a, o, arah, garis, had, dulu).also { lekatDulu = it }
    }

    private fun letak(a: Double, o: Double, r: Double, n: Navigasi? = null, d: Double = 0.0) {
        val kini = SystemClock.uptimeMillis()
        val jauh = Geo.jarak(pA, pO, a, o)
        // berhenti: jangan lukis semula peta untuk gerakan yang tak nampak
        if (adaPos && n == null && navJejak == null && tampak && ikut && jauh < 0.4 && kotlin.math.abs(Geo.beza(pR, r)) < 1 && kini > mula + tempoh && kotlin.math.abs(zumSasar() - zumKini) < 0.01) {
            fixAkhir = kini
            return
        }
        if (!adaPos || jauh > 400 || !tampak) {
            pA = a
            pO = o
            pR = r
            pD = d
        }
        if (n != null) {
            if (navJejak !== n) pD = n.di
            dariD = pD
            // jangan mengundur untuk ralat GPS kecil
            keD = if (d < pD && pD - d < 25) pD else d
        }
        navJejak = n
        dari[0] = pA; dari[1] = pO; dari[2] = pR
        ke[0] = a; ke[1] = o; ke[2] = r
        // sedikit lebih panjang dari jarak masa GPS supaya gerakan tak terhenti menunggu bacaan lewat
        tempoh = ((kini - fixAkhir) * 1.12).toLong().coerceIn(350L, 1500L)
        fixAkhir = kini
        mula = kini
        adaPos = true
        lukisAkhir = 0L
    }

    private fun langkahBingkai() {
        val kini = SystemClock.uptimeMillis()
        if (!adaPos || gaya == null || kini - lukisAkhir < 26L) return      // setiap dua bingkai skrin
        if (lukisAkhir > mula + tempoh) return
        lukisAkhir = kini
        val t = ((kini - mula) / tempoh.toDouble()).coerceIn(0.0, 1.0)
        val n = navJejak
        if (n != null) {
            pD = dariD + (keD - dariD) * t
            val p = n.laluan.pada(pD)
            // dari kedudukan luar laluan, masuk ke garis perlahan-lahan
            val s = Geo.jarak(pA, pO, p[0], p[1])
            val k = if (s > 12) 0.25 else 1.0
            if (simpang.visibility == View.VISIBLE) simpang.kemas(pD)
            pA += (p[0] - pA) * k
            pO += (p[1] - pO) * k
            pR = (pR + Geo.beza(pR, p[2]) * 0.22 + 360) % 360
        } else {
            pA = dari[0] + (ke[0] - dari[0]) * t
            pO = dari[1] + (ke[1] - dari[1]) * t
            pR = (dari[2] + Geo.beza(dari[2], ke[2]) * min(1.0, t * 1.4) + 360) % 360
        }
        val z = zumSasar()
        zumKini += (z - zumKini) * 0.06
        val tx = tengahSasar()
        if (tx != tengahX) {
            tengahX = if (kotlin.math.abs(tx - tengahX) < 0.004) tx else tengahX + (tx - tengahX) * 0.12
            // MapLibre abaikan perubahan padding sahaja: ubah zum sedikit supaya peta ikut beralih
            zumKini += if (zumKini > z) -0.004 else 0.004
        }
        kotor = true
        if (ikut) {
            peta?.moveCamera(CameraUpdateFactory.newCameraPosition(kamera()))
            ukurLancar(kini)
        }
        if ((kotlin.math.abs(z - zumKini) > 0.01 || tx != tengahX) && t >= 1.0) lukisAkhir = min(lukisAkhir, mula + tempoh)
    }

    private fun letakPenanda() {
        val m = peta
        if (m == null || !adaPos || gaya == null || width == 0) return
        val c = if (ikut) kamera() else m.cameraPosition
        val x: Float
        val y: Float
        if (ikut) {
            val p = c.padding!!
            x = ((p[0] + width - p[2]) / 2).toFloat()
            y = ((p[1] + mv.height - p[3]) / 2).toFloat()
        } else {
            val di = LatLng(pA, pO)
            val s = m.projection.toScreenLocation(di)
            x = s.x
            y = s.y
            // titik di belakang kamera boleh terpantul ke langit: semak dengan menukar balik
            val tampakkan = x > -penanda.width && x < width + penanda.width && y > 0 && y < height + penanda.height &&
                m.projection.fromScreenLocation(s).let { Geo.jarak(it.latitude, it.longitude, pA, pO) } < 200 + 40_000_000 / 2.0.pow(c.zoom + 6)
            if (!tampakkan) {
                penanda.visibility = View.INVISIBLE
                return
            }
        }
        val k = (0.36 + (c.zoom - 12) / 4 * 0.64).coerceIn(0.36, 1.0).toFloat()
        penanda.scaleX = k
        penanda.scaleY = k
        penanda.rotation = kereta.pilih(penanda, pR - c.bearing, c.tilt < 25)
        namaJalan.visibility = if (ikut && keadaan == Keadaan.NAVIGASI && namaJalan.text.isNotBlank()) View.VISIBLE else View.GONE
        namaJalan.translationX = x - namaJalan.width / 2f
        namaJalan.translationY = y + (SAIZ_KERETA * 0.36f * k).px
        penanda.translationX = x - penanda.width / 2f
        penanda.translationY = y - penanda.height / 2f
        penanda.visibility = View.VISIBLE
    }

    private fun zumSasar(): Double {
        val v = penderia.laju
        val dekat = nav?.let { if (it.keSeterusnya < 250) 0.5 else 0.0 } ?: 0.0
        val asas = if (mod == Mod.TIGA_D) 17.3 else 16.4
        // hampir plaza tol: dekatkan supaya lorong dan palang nampak
        val tol = nav?.let { n -> n.laluan.perkara.firstOrNull { it.apa.jenis == 'T' && it.di > n.di - 30 }?.let { it.di - n.di < 320 } } == true
        return (asas - (v / 110.0).coerceAtMost(1.0) * (if (tol) 0.4 else 1.6) + (if (tol) max(dekat, 0.7) else dekat) + zumLaras).coerceIn(4.0, 19.5)
    }

    private fun tengahSasar() = if (keadaan != Keadaan.NAVIGASI) 0.5 else if (sempit && simpang.visibility == View.VISIBLE) 0.55 else 0.41

    private fun kamera(): CameraPosition {
        val w = width.toDouble()
        val h = height.toDouble()
        return CameraPosition.Builder().target(LatLng(pA, pO)).zoom(zumKini)
            .tilt(if (mod == Mod.TIGA_D) (if (ringan > 1) 50.0 else 60.0) else 0.0)
            .bearing(if (mod == Mod.UTARA) 0.0 else pR)
            .padding(max(0.0, tengahX * 2 - 1) * w, h * (if (mod == Mod.UTARA) 0.0 else 0.36), max(0.0, 1 - tengahX * 2) * w, 0.0)
            .build()
    }

    private fun ikutKamera(terus: Boolean) {
        lukisAkhir = 0L
        if (!adaPos || width == 0) return
        if (terus) zumKini = zumSasar()
        peta?.let { if (terus) it.moveCamera(CameraUpdateFactory.newCameraPosition(kamera())) }
    }

    private fun zum(d: Double) {
        if (ikut) {
            zumLaras = (zumLaras + d * 0.8).coerceIn(-8.0, 3.0)
            mula = SystemClock.uptimeMillis()
            dari[0] = pA; dari[1] = pO; dari[2] = pR
            tempoh = 1200L
            lukisAkhir = 0L
        } else peta?.animateCamera(CameraUpdateFactory.zoomBy(d), 250)
    }

    // ===== Lukisan pada peta =====

    // Plaza tol 3D di tol seterusnya. Dibesarkan supaya sepadan dengan saiz kereta pada skrin.
    private fun plazaTol(n: Navigasi) {
        val x = n.laluan.perkara.firstOrNull { it.apa.jenis == 'T' && it.di > n.di - 60 && it.di - n.di < 1500 }
        val m = peta
        if (x == null || m == null || mod != Mod.TIGA_D) {
            if (plazaKini.isNotEmpty()) sumber("tol3d")?.setGeoJson(KOSONG)
            plazaKini = ""
            return
        }
        val jauh = x.di - n.di
        val lebarKereta = SAIZ_KERETA.px * 0.36 * m.projection.getMetersPerPixelAtLatitude(pA)
        // skala dalam langkah 15% supaya tak dibina semula setiap saat
        val s = 1.15.pow((kotlin.math.ln((lebarKereta / 2.0).coerceIn(1.0, 9.0)) / kotlin.math.ln(1.15)).roundToInt())
        val buka = jauh < 45
        val id = "${x.di.toInt()} ${(s * 100).toInt()} $buka"
        if (id == plazaKini) return
        plazaKini = id
        val p = n.laluan.pada(x.di)
        val a = n.laluan.pada(x.di - 40)
        val b = n.laluan.pada(x.di + 40)
        sumber("tol3d")?.setGeoJson(Tol.plaza(p[0], p[1], Geo.arah(a[0], a[1], b[0], b[1]), s, buka))
    }

    // Anak panah putih di atas laluan pada simpang seterusnya
    private fun panahSimpang(n: Navigasi) {
        val l = n.seterusnya.takeIf { n.keSeterusnya < 700 && Arahan.simpang(it) }
        if (l === panahKini) return
        panahKini = l
        if (l == null) {
            for (x in listOf("panah", "panah-mata")) sumber(x)?.setGeoJson(KOSONG)
            return
        }
        val hujung = min(n.laluan.jarak - 1, l.mula + if (l.jenis.startsWith("ro")) 60 else 32)
        sumber("panah")?.setGeoJson(garis(n.laluan.potong(max(0.0, l.mula - 30), hujung)))
        val e = n.laluan.pada(hujung)
        sumber("panah-mata")?.setGeoJson(Tol.mataPanah(e[0], e[1], e[2], 9.0))
    }

    private fun sumber(n: String) = gaya?.getSourceAs<GeoJsonSource>(n)

    private fun garis(p: Pair<DoubleArray, DoubleArray>?): String {
        if (p == null || p.first.size < 2) return KOSONG
        val s = StringBuilder(p.first.size * 24)
        s.append("""{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[""")
        for (i in p.first.indices) {
            if (i > 0) s.append(',')
            s.append('[').append(p.second[i]).append(',').append(p.first[i]).append(']')
        }
        return s.append("]}}").toString()
    }

    private fun koleksi(g: List<Pair<Pair<DoubleArray, DoubleArray>, Int>>) =
        g.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { (p, t) -> garis(p).replace(""""properties":{}""", """"properties":{"tahap":$t}""") }

    private fun lukisLaluan() {
        val n = nav
        navLukis = n
        diLukis = n?.di ?: 0.0
        segLukis = n?.titikBelakang(500.0) ?: 0
        sumber("laluan")?.setGeoJson(garis(n?.baki() ?: pilihan?.let { it.lat to it.lon }))
        sumber("lepas")?.setGeoJson(garis(n?.lepas(segLukis)))
        val l = n?.laluan ?: pilihan
        sumber("jem")?.setGeoJson(koleksi(if (l == null) emptyList() else (n?.jem ?: l.jem).filter { it.tahap > 0 && it.ke > (n?.di ?: 0.0) }.map { l.potong(max(it.dari, n?.di ?: 0.0), it.ke) to it.tahap }))
        sumber("lain")?.setGeoJson(koleksi((if (n != null) listOfNotNull(cadangan) else semuaPilihan.filter { it !== pilihan }).map { (it.lat to it.lon) to 0 }))
        if (n != null) titik("tuju", listOf(n.laluan.tuju))
    }

    // Setiap kedudukan baru: hantar bahagian pendek yang baru dilalui sahaja; laluan penuh setiap 1 km
    private fun kemasLaluan(n: Navigasi) {
        if (n !== navLukis || n.di - diLukis > 1000 || n.di < diLukis) lukisLaluan()
        else sumber("lepas")?.setGeoJson(garis(n.lepas(segLukis)))
    }

    private fun titik(nama: String, t: List<Tempat>) {
        val a = JSONArray()
        for (x in t) a.put(
            JSONObject().put("type", "Feature").put("properties", JSONObject().put("nama", x.nama))
                .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray(listOf(x.lon, x.lat))))
        )
        sumber(nama)?.setGeoJson(JSONObject().put("type", "FeatureCollection").put("features", a).toString())
    }

    private fun lukis(w: Number, h: Number, kerja: (Canvas, Paint, Float) -> Unit): Bitmap {
        val b = Bitmap.createBitmap(w.px.coerceAtLeast(1), h.px.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        b.density = resources.displayMetrics.densityDpi
        kerja(Canvas(b), Paint(Paint.ANTI_ALIAS_FLAG), Rupa.skala)
        return b
    }

    @Suppress("DEPRECATION")
    private fun lukisIkon(c: Canvas, res: Int, x: Float, y: Float, s: Float, warna: Int = Color.WHITE) {
        val d = resources.getDrawable(res).mutate()
        d.setColorFilter(warna, android.graphics.PorterDuff.Mode.SRC_IN)
        d.setBounds((x - s / 2).toInt(), (y - s / 2).toInt(), (x + s / 2).toInt(), (y + s / 2).toInt())
        d.draw(c)
    }

    private fun gambar(s: Style) {
        fun poi(n: String, res: Int, warna: Int) = s.addImage(n, lukis(26, 26) { c, p, k ->
            p.color = if (siang) Color.WHITE else 0xFF14161F.toInt()
            c.drawCircle(13 * k, 13 * k, 13 * k, p)
            p.color = warna
            c.drawCircle(13 * k, 13 * k, 11.5f * k, p)
            lukisIkon(c, res, 13 * k, 13 * k, 15 * k)
        })
        val oren = 0xFFE8692A.toInt()
        val biru = 0xFF2A7BEA.toInt()
        val ungu = 0xFF5E56E0.toInt()
        val hijau = 0xFF1E9E6A.toInt()
        poi("p-minyak", R.drawable.ic_minyak, 0xFF2E86C9.toInt())
        poi("p-ev", R.drawable.ic_ev, hijau)
        poi("p-parkir", R.drawable.ic_parkir, biru)
        poi("p-masjid", R.drawable.ic_masjid, 0xFF0E8F6E.toInt())
        poi("p-hospital", R.drawable.ic_hospital, 0xFFD8413F.toInt())
        poi("p-makan", R.drawable.ic_makan, oren)
        poi("p-kopi", R.drawable.ic_kopi, oren)
        poi("p-kedai", R.drawable.ic_kedai, ungu)
        poi("p-hotel", R.drawable.ic_hotel, 0xFF8A5BC9.toInt())
        poi("p-sekolah", R.drawable.ic_sekolah, 0xFF6C7A92.toInt())
        poi("p-bank", R.drawable.ic_bank, 0xFF4F7D9C.toInt())
        poi("p-lain", R.drawable.ic_pin, 0xFF666C84.toInt())
        // papan kecil untuk tol, R&R dan kamera
        for ((n, tulis, warna) in listOf(Triple("j-T", "TOL", 0xFF1F5FC4.toInt()), Triple("j-R", "R&R", 0xFF17804F.toInt()), Triple("j-K", "AES", 0xFFB3261E.toInt()))) s.addImage(n, lukis(38, 22) { c, p, k ->
            p.color = Color.WHITE
            c.drawRoundRect(0f, 0f, 38 * k, 22 * k, 5 * k, 5 * k, p)
            p.color = warna
            c.drawRoundRect(1.5f * k, 1.5f * k, 36.5f * k, 20.5f * k, 4 * k, 4 * k, p)
            p.color = Color.WHITE
            p.textSize = 13 * k
            p.isFakeBoldText = true
            p.textAlign = Paint.Align.CENTER
            c.drawText(tulis, 19 * k, 15.6f * k, p)
        })
        s.addImage("sehala", lukis(18, 18) { c, _, k ->
            c.rotate(90f, 9 * k, 9 * k)
            lukisIkon(c, R.drawable.ic_m_terus, 9 * k, 9 * k, 16 * k, 0xFF20222E.toInt())
        })
        s.addImage("perisai", lukis(30, 18) { c, p, k ->
            p.color = 0xFFE9C64B.toInt()
            c.drawRoundRect(0f, 0f, 30 * k, 18 * k, 4 * k, 4 * k, p)
        })
        fun pin(n: String, warna: Int, res: Int) = s.addImage(n, lukis(44, 54) { c, p, k ->
            p.color = warna
            val j = Path()
            j.moveTo(22 * k, 53 * k)
            j.cubicTo(15 * k, 41 * k, 4 * k, 35 * k, 4 * k, 21 * k)
            j.arcTo(RectF(4 * k, 3 * k, 40 * k, 39 * k), 180f, 180f)
            j.cubicTo(40 * k, 35 * k, 29 * k, 41 * k, 22 * k, 53 * k)
            c.drawPath(j, p)
            p.color = Color.WHITE
            c.drawCircle(22 * k, 21 * k, 13 * k, p)
            lukisIkon(c, res, 22 * k, 21 * k, 19 * k, warna)
        })
        pin("pin", 0xFF1E78F0.toInt(), R.drawable.ic_pin)
        pin("tuju", 0xFFE5305A.toInt(), R.drawable.ic_bendera)
        pin("parkir", 0xFF7A4DF0.toInt(), R.drawable.ic_parkir)
    }

    // Bar menegak: berapa banyak laluan sudah dilalui
    private inner class Kemajuan : View(act) {
        var t = 0f
        var jem = emptyList<FloatArray>()           // [mula, tamat, tahap], 0-1 sepanjang laluan
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val x = width / 2f
            val a = 14f.px.toFloat()
            val b = height - 14f.px.toFloat()
            val y = b - (b - a) * t.coerceIn(0f, 1f)
            p.strokeCap = Paint.Cap.ROUND
            p.strokeWidth = 7.px.toFloat()
            p.color = 0xFF4A5160.toInt()
            c.drawLine(x, a, x, b, p)
            p.color = 0xFF19C27E.toInt()
            c.drawLine(x, a, x, y, p)
            p.strokeCap = Paint.Cap.BUTT
            for (j in jem) {
                val y1 = min(y, b - (b - a) * j[0])
                val y2 = min(y1 - 3.px, b - (b - a) * j[1])
                if (b - (b - a) * j[1] >= y) continue
                p.color = when (j[2].toInt()) { 1 -> 0xFFF2B632.toInt(); 2 -> 0xFFF07A2A.toInt(); 3 -> 0xFFE23B36.toInt(); else -> 0xFF8C1822.toInt() }
                c.drawLine(x, y1, x, max(a, y2), p)
            }
            p.color = Color.WHITE
            c.drawCircle(x, y, 10.px.toFloat(), p)
            p.color = 0xFF1E78F0.toInt()
            val j = Path()
            j.moveTo(x, y - 6.px)
            j.lineTo(x + 5.px, y + 5.px)
            j.lineTo(x, y + 2.px)
            j.lineTo(x - 5.px, y + 5.px)
            j.close()
            c.drawPath(j, p)
        }
    }

    private inner class SkalaPeta : View(act) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val m = peta ?: return
            val mpp = m.projection.getMetersPerPixelAtLatitude(m.cameraPosition.target?.latitude ?: return)
            if (mpp <= 0) return
            val maks = mpp * width * 0.9
            val asas = 10.0.pow(kotlin.math.floor(kotlin.math.log10(maks)))
            val n = listOf(5.0, 2.0, 1.0).map { it * asas }.first { it <= maks }
            val w = (n / mpp).toFloat()
            val y = height - 3.px.toFloat()
            p.color = if (siang) 0xFF4A5263.toInt() else 0xFFB9BCD0.toInt()
            p.strokeWidth = 1.5f.px.coerceAtLeast(1).toFloat()
            c.drawLine(1f, y, w, y, p)
            c.drawLine(1f, y, 1f, y - 5.px, p)
            c.drawLine(w, y, w, y - 5.px, p)
            p.textSize = 12.px.toFloat()
            c.drawText(if (n < 1000) "${n.toInt()} m" else "${(n / 1000).toInt()} km", 4.px.toFloat(), y - 6.px, p)
        }
    }

    private class Kategori(val nama: String, val ikon: Int, val warna: Int, val tapis: String, val jejari: Int, vararg jenis: Jenis, val jalan: Char? = null) {
        val jenis = jenis.toSet()
    }

    private companion object {
        const val SAIZ_KERETA = 200
        const val TOLAK = 600_000L          // cadangan yang ditolak tak diulang selama 10 minit
        const val KOSONG = """{"type":"FeatureCollection","features":[]}"""
        val KATEGORI = listOf(
            Kategori("Petrol", R.drawable.ic_minyak, 0xFF4FA8E8.toInt(), "[amenity=fuel]", 8000, Jenis.MINYAK),
            Kategori("R&R", R.drawable.ic_kopi, 0xFF2CC79A.toInt(), "", 0, jalan = 'R'),
            Kategori("Shops", R.drawable.ic_kedai, 0xFFB58BF0.toInt(), "[shop]", 3000, Jenis.RUNCIT, Jenis.KEDAI),
            Kategori("Food", R.drawable.ic_makan, 0xFFF08A4B.toInt(), "[amenity~\"^(restaurant|fast_food|cafe|food_court)$\"]", 2500, Jenis.MAKAN, Jenis.KOPI),
            Kategori("Masjid", R.drawable.ic_masjid, 0xFF2CC79A.toInt(), "[amenity=place_of_worship][religion=muslim]", 5000, Jenis.MASJID),
            Kategori("Bank", R.drawable.ic_bank, 0xFF63C2D8.toInt(), "[amenity~\"^(bank|atm)$\"]", 5000, Jenis.BANK),
            Kategori("Clinic", R.drawable.ic_hospital, 0xFFEE6A67.toInt(), "[amenity~\"^(hospital|clinic|pharmacy)$\"]", 10000, Jenis.KLINIK, Jenis.FARMASI),
            Kategori("Parking", R.drawable.ic_parkir, 0xFF5B9BF5.toInt(), "[amenity=parking][access!~\"private|no\"]", 2500, Jenis.PARKIR),
            Kategori("Toll", R.drawable.ic_tol, 0xFF5B9BF5.toInt(), "", 0, jalan = 'T'),
            Kategori("EV", R.drawable.ic_ev, 0xFF35C98B.toInt(), "[amenity=charging_station]", 10000, Jenis.EV)
        )
    }
}
