package com.aku.launcher

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.File
import kotlin.math.max
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

// Skrin tetapan launcher. Dibina terus dengan kod (tiada XML).
class TetapanActivity : Activity() {

    private lateinit var t: Tetapan
    private lateinit var p: Palet
    private lateinit var tf: Typeface
    private lateinit var tfTebal: Typeface
    private lateinit var skrol: ScrollView
    private lateinit var isi: LinearLayout
    private lateinit var kotakServis: LinearLayout
    private val bahagian = HashMap<String, View>()

    companion object {
        const val BAHAGIAN = "bahagian"
        private const val PILIH_GAMBAR = 7
        private const val PILIH_LOGO = 8
    }

    private fun dp(v: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    private fun bulat(warna: Int, r: Float, garis: Int = 0) = GradientDrawable().apply {
        setColor(warna)
        cornerRadius = r
        if (garis != 0) setStroke(dp(1f), garis)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        t = Tetapan(this)
        t.pakaiBahasa()
        setTheme(if (t.gelap) android.R.style.Theme_DeviceDefault_NoActionBar else android.R.style.Theme_DeviceDefault_Light_NoActionBar)
        super.onCreate(savedInstanceState)
        p = Palet(t.aksen, t.gelap)
        tf = Tema.fon(t.fon, false)
        tfTebal = Tema.fon(t.fon, true)
        window.statusBarColor = p.latar3
        penuh()
        bina()
        val nak = intent.getStringExtra(BAHAGIAN)
        if (nak != null) skrol.post { bahagian[nak]?.let { skrol.smoothScrollTo(0, it.top - dp(8f)) } }
    }

    private fun penuh() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) penuh()
    }

    // =====================================================================
    //  Pembina UI
    // =====================================================================

    private fun bina() {
        skrol = ScrollView(this).apply { setBackgroundColor(p.latar3) }
        // hadkan lebar kandungan supaya selesa dibaca pada skrin lebar
        val maks = dp(720f)
        val luar = object : FrameLayout(this) {
            override fun onMeasure(w: Int, h: Int) {
                val lebar = MeasureSpec.getSize(w)
                val anak = getChildAt(0)
                if (anak != null) {
                    val pd = ((lebar - maks) / 2).coerceAtLeast(0)
                    anak.setPadding(dp(24f) + pd, anak.paddingTop, dp(24f) + pd, anak.paddingBottom)
                }
                super.onMeasure(w, h)
            }
        }
        isi = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24f), dp(18f), dp(24f), dp(40f))
            // elak papan kekunci terus muncul bila skrin dibuka
            isFocusableInTouchMode = true
            descendantFocusability = android.view.ViewGroup.FOCUS_BEFORE_DESCENDANTS
        }
        luar.addView(isi, FrameLayout.LayoutParams(-1, -2))
        skrol.addView(luar)

        // tajuk + tutup
        val atas = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        atas.addView(teks(tr("Tetapan", "Settings"), 26f, p.teks, true), LinearLayout.LayoutParams(0, -2, 1f))
        atas.addView(TextView(this).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(p.teks)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            background = bulat(p.trek, dp(22f).toFloat())
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(44f), dp(44f)))
        isi.addView(atas)

        // ===== Kereta =====
        val kad1 = kad("kereta", tr("Kereta", "Car"))
        input(kad1, tr("Nama kereta", "Car name"), t.namaKereta, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS) { t.namaKereta = it }
        input(kad1, tr("Model", "Model"), t.model, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS) { t.model = it }
        input(kad1, tr("No. plat", "Plate number"), t.plat, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) { t.plat = it }
        input(kad1, tr("Odometer (km)", "Odometer (km)"), t.odoKm.toString(), InputType.TYPE_CLASS_NUMBER) {
            it.toLongOrNull()?.let { km -> t.odoMeter = km * 1000L }
        }
        nota(kad1, tr("Odometer ditambah sendiri ikut GPS semasa memandu. Betulkan di sini bila perlu.",
            "The odometer adds distance from GPS while driving. Correct it here when needed."))
        butang(kad1, if (t.logoVersi > 0) tr("Tukar logo kereta", "Change car logo") else tr("Pilih logo kereta dari galeri", "Choose car logo from gallery")) {
            pilihGambar(PILIH_LOGO)
        }
        if (t.logoVersi > 0) {
            suis(kad1, tr("Logo satu warna (ikut tema)", "Single-colour logo (follows theme)"), t.logoWarna) { t.logoWarna = it }
            butang(kad1, tr("Buang logo", "Remove logo")) {
                File(filesDir, "logo.png").delete()
                t.logoVersi = 0
                recreate()
            }
        }
        nota(kad1, tr("Simpan gambar logo dari internet (latar putih atau lutsinar), kemudian pilih di sini. Satu warna: latar dibuang dan logo diwarnakan ikut tema.",
            "Save a logo image from the internet (white or transparent background), then choose it here. Single colour: the background is removed and the logo is tinted to the theme."))

        // ===== Pemanduan =====
        val kad2 = kad("pandu", tr("Pemanduan", "Driving"))
        pilihan(kad2, tr("Mod pemanduan", "Drive mode"), Tetapan.NAMA_MOD.toList(), t.mod) {
            t.mod = it
            if (t.warnaIkutMod) recreate()
        }
        val gayaM = listOf(tr("Ikut mod", "Follow mode")) + Tetapan.GAYA_METER.toList()
        pilihan(kad2, tr("Reka bentuk meter", "Meter design"), gayaM, t.gayaMeter + 1) { t.gayaMeter = it - 1 }
        nota(kad2, tr("Ikut mod: Eco guna meter Eco, Comfort guna Comfort, Sport guna Performance. Boleh juga tekan nama reka bentuk di widget Meter laju untuk tukar. Mod ini untuk paparan sahaja; player tidak boleh ubah enjin kereta.",
            "Follow mode: Eco uses the Eco meter, Comfort uses Comfort, Sport uses Performance. You can also tap the design name on the Speedometer widget to change it. Display only; the player cannot change the car's engine."))
        barisHad(kad2)
        suis(kad2, tr("Amaran had laju", "Speed limit warning"), t.hadAktif) { t.hadAktif = it }
        suis(kad2, tr("Bunyi amaran", "Warning sound"), t.bunyi) { t.bunyi = it }

        // ===== Penyelenggaraan =====
        val kad3 = kad("servis", tr("Penyelenggaraan", "Maintenance"))
        kotakServis = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kad3.addView(kotakServis)
        binaServis()
        butang(kad3, tr("+ Tambah item", "+ Add item")) { ubahServis(-1) }

        // ===== Paparan =====
        val kad4 = kad("paparan", tr("Paparan", "Display"))
        pilihan(kad4, tr("Bahasa", "Language"), listOf("Bahasa Melayu", "English"), if (t.bahasa == "en") 1 else 0) {
            t.bahasa = if (it == 1) "en" else "ms"
            recreate()
        }
        val mods = listOf("gelap", "cerah", "sistem")
        pilihan(kad4, tr("Tema", "Theme"), listOf(tr("Gelap", "Dark"), tr("Cerah", "Light"), tr("Ikut sistem", "Follow system")), mods.indexOf(t.modTema).coerceAtLeast(0)) {
            t.modTema = mods[it]
            recreate()
        }
        suis(kad4, tr("Warna ikut mod pemanduan", "Colour follows drive mode"), t.warnaIkutMod) {
            t.warnaIkutMod = it
            recreate()
        }
        if (!t.warnaIkutMod) warna(kad4)
        pilihan(kad4, tr("Fon", "Font"), Tema.FON.map { it.first }, t.fon) {
            t.fon = it
            recreate()
        }
        pilihan(kad4, tr("Jam", "Clock"), listOf("Digital", "Analog"), if (t.jamAnalog) 1 else 0) { t.jamAnalog = it == 1 }
        butang(kad4, tr("Pilih wallpaper dari galeri", "Choose wallpaper from gallery")) {
            pilihGambar(PILIH_GAMBAR)
        }
        if (t.wallpaperVersi > 0) butang(kad4, tr("Buang wallpaper (guna warna tema)", "Remove wallpaper (use theme colour)")) {
            File(filesDir, "wallpaper.jpg").delete()
            t.wallpaperVersi = 0
            recreate()
        }
        val gaya = getSharedPreferences("butang", MODE_PRIVATE)
        pilihan(kad4, tr("Gaya skrin", "Screen style"), listOf(tr("Widget", "Widgets"), tr("Kereta 3D", "3D car")),
            if (gaya.getString("gaya", "merah") == "3d") 1 else 0) {
            gaya.edit().putString("gaya", if (it == 1) "3d" else "merah").apply()
        }

        // ===== Widget =====
        val kad5 = kad("widget", tr("Widget", "Widgets"))
        nota(kad5, tr(
            "Di skrin utama, tekan lama mana-mana widget (atau ruang kosong) untuk masuk mod susun:\n" +
                "• Seret widget untuk pindah, atau lepas atas widget lain untuk tukar tempat\n" +
                "• Tarik bucu kanan bawah untuk ubah saiz\n" +
                "• Tekan ✕ untuk buang, tekan widget untuk tukar jenis\n" +
                "• \"+ Tambah\" untuk letak widget baru (halaman baru dibuat jika penuh)\n" +
                "• Leret kiri/kanan untuk tukar halaman",
            "On the home screen, long-press any widget (or empty space) to enter edit mode:\n" +
                "• Drag a widget to move it, or drop it on another to swap\n" +
                "• Pull the bottom-right corner to resize\n" +
                "• Tap ✕ to remove, tap a widget to change its type\n" +
                "• \"+ Add\" places a new widget (a new page is made when full)\n" +
                "• Swipe left/right to change page"))
        butang(kad5, tr("Set semula susunan", "Reset layout")) {
            t.setSemulaSusunan()
            recreate()
        }

        // ===== App dan bunyi =====
        val kad6 = kad("app", tr("App dan bunyi", "Apps and sound"))
        val namaRadio = t.appRadio.takeIf { it.isNotEmpty() }?.let { pk ->
            runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pk, 0)).toString() }.getOrNull()
        } ?: tr("Belum dipilih", "Not chosen")
        baris(kad6, tr("App radio", "Radio app"), namaRadio) {
            LaciApp(this, tr("Pilih app radio", "Choose radio app"), false) { pk ->
                t.appRadio = pk
                recreate()
            }.tunjuk()
        }
        baris(kad6, tr("Akses lagu (notifikasi)", "Music access (notifications)"), tr("Buka", "Open")) {
            runCatching { startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
                .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
        }
        baris(kad6, "Equalizer", if (t.eqAktif) tr("Hidup", "On") else tr("Mati", "Off")) { Ekualiser.dialog(this) }

        setContentView(skrol)
        isi.requestFocus()
    }

    private fun teks(s: String, saiz: Float, warna: Int, tebal: Boolean = false) = TextView(this).apply {
        text = s
        setTextColor(warna)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, saiz)
        typeface = if (tebal) tfTebal else tf
    }

    private fun kad(kunci: String, tajuk: String): LinearLayout {
        val t1 = teks(tajuk.uppercase(), 13f, p.aksen or (0xFF shl 24), true).apply {
            letterSpacing = 0.08f
            setPadding(dp(6f), dp(26f), 0, dp(10f))
        }
        isi.addView(t1)
        bahagian[kunci] = t1
        val k = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bulat(p.kad1, dp(18f).toFloat(), p.garisPanel)
            setPadding(dp(18f), dp(6f), dp(18f), dp(6f))
        }
        isi.addView(k, LinearLayout.LayoutParams(-1, -2))
        return k
    }

    private fun garis(k: LinearLayout) {
        if (k.childCount == 0) return
        k.addView(View(this).apply { setBackgroundColor(p.trek) }, LinearLayout.LayoutParams(-1, dp(1f)))
    }

    private fun baris(k: LinearLayout, label: String, nilai: String, bila: () -> Unit): TextView {
        garis(k)
        val r = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14f), 0, dp(14f))
            setOnClickListener { bila() }
            isClickable = true
        }
        r.addView(teks(label, 16f, p.teks), LinearLayout.LayoutParams(0, -2, 1f))
        val v = teks("$nilai  ›", 15f, p.teks2)
        r.addView(v)
        k.addView(r)
        return v
    }

    private fun pilihan(k: LinearLayout, label: String, senarai: List<String>, semasa: Int, bila: (Int) -> Unit) {
        var pilih = semasa.coerceIn(0, senarai.size - 1)
        lateinit var v: TextView
        v = baris(k, label, senarai[pilih]) {
            AlertDialog.Builder(this)
                .setTitle(label)
                .setSingleChoiceItems(senarai.toTypedArray(), pilih) { d, i ->
                    d.dismiss()
                    pilih = i
                    v.text = senarai[i] + "  ›"
                    bila(i)
                }
                .show()
        }
    }

    private fun suis(k: LinearLayout, label: String, nilai: Boolean, bila: (Boolean) -> Unit) {
        garis(k)
        val r = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10f), 0, dp(10f))
        }
        r.addView(teks(label, 16f, p.teks), LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(Switch(this).apply {
            isChecked = nilai
            setOnCheckedChangeListener { _, b -> bila(b) }
        })
        k.addView(r)
    }

    private fun input(k: LinearLayout, label: String, nilai: String, jenis: Int, simpan: (String) -> Unit) {
        garis(k)
        val r = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6f), 0, dp(6f))
        }
        r.addView(teks(label, 16f, p.teks), LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(EditText(this).apply {
            setText(nilai)
            inputType = jenis
            setTextColor(p.teks)
            setHintTextColor(p.teks3)
            hint = "—"
            typeface = tf
            maxLines = 1
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            textAlignment = View.TEXT_ALIGNMENT_GRAVITY
            background = null
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = simpan(s?.toString()?.trim().orEmpty())
            })
        }, LinearLayout.LayoutParams(0, -2, 1.2f))
        k.addView(r)
    }

    private fun nota(k: LinearLayout, s: String) {
        k.addView(teks(s, 13f, p.teks3).apply { setPadding(0, dp(4f), 0, dp(10f)) })
    }

    private fun butang(k: LinearLayout, label: String, bila: () -> Unit) {
        garis(k)
        k.addView(teks(label, 16f, p.aksen or (0xFF shl 24), true).apply {
            setPadding(0, dp(14f), 0, dp(14f))
            setOnClickListener { bila() }
        })
    }

    private fun barisHad(k: LinearLayout) {
        garis(k)
        val r = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10f), 0, dp(10f))
        }
        r.addView(teks(tr("Had laju", "Speed limit"), 16f, p.teks), LinearLayout.LayoutParams(0, -2, 1f))
        val nilai = teks("${t.had} km/j", 17f, p.teks, true).apply {
            gravity = Gravity.CENTER
            minWidth = dp(96f)
        }
        fun bulatButang(s: String, d: Int) = TextView(this).apply {
            text = s
            gravity = Gravity.CENTER
            setTextColor(p.teks)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            background = bulat(p.trek, dp(20f).toFloat())
            setOnClickListener {
                t.had = t.had + d
                nilai.text = "${t.had} " + tr("km/j", "km/h")
            }
        }
        nilai.text = "${t.had} " + tr("km/j", "km/h")
        r.addView(bulatButang("−", -10), LinearLayout.LayoutParams(dp(40f), dp(40f)))
        r.addView(nilai)
        r.addView(bulatButang("+", 10), LinearLayout.LayoutParams(dp(40f), dp(40f)))
        k.addView(r)
    }

    private fun warna(k: LinearLayout) {
        garis(k)
        k.addView(teks(tr("Warna tema", "Theme colour"), 16f, p.teks).apply { setPadding(0, dp(14f), 0, dp(10f)) })
        val r = LinearLayout(this).apply { setPadding(0, 0, 0, dp(14f)) }
        Tema.WARNA.forEachIndexed { i, w ->
            val v = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(w.third or (0xFF shl 24))
                    if (i == t.warna) setStroke(dp(3f), p.teks)
                }
                contentDescription = tr(w.first, w.second)
                setOnClickListener {
                    t.warna = i
                    recreate()
                }
            }
            r.addView(v, LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { setMargins(0, 0, dp(10f), 0) })
        }
        val h = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        h.addView(r)
        k.addView(h)
    }

    // ===== Penyelenggaraan =====

    private val formatTarikh get() = SimpleDateFormat("d MMM yyyy", if (Bahasa.en) Locale.UK else Locale("ms", "MY"))

    private fun binaServis() {
        kotakServis.removeAllViews()
        val kini = System.currentTimeMillis()
        val odo = t.odoKm
        t.servis.forEachIndexed { i, s ->
            val f = s.guna(odo, kini)
            val wn = when {
                !s.ditetapkan -> p.teks3
                f >= 1f -> 0xFFEF4444.toInt()
                f >= 0.85f -> 0xFFF59E0B.toInt()
                else -> 0xFF22C55E.toInt()
            }
            garis(kotakServis)
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(12f), 0, dp(12f))
                setOnClickListener { ubahServis(i) }
            }
            val a = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            a.addView(teks(s.nama, 16f, p.teks), LinearLayout.LayoutParams(0, -2, 1f))
            a.addView(teks(s.teksBaki(odo, kini) + "  ›", 14f, wn))
            r.addView(a)
            val sel = ArrayList<String>()
            if (s.selangKm > 0) sel.add(tr("setiap ${s.selangKm} km", "every ${s.selangKm} km"))
            if (s.selangBulan > 0) sel.add(tr("setiap ${s.selangBulan} bulan", "every ${s.selangBulan} months"))
            if (s.tarikhAkhir > 0) sel.add(tr("terakhir ", "last ") + formatTarikh.format(Date(s.tarikhAkhir)))
            r.addView(teks(sel.joinToString(" · "), 12.5f, p.teks3).apply { setPadding(0, dp(3f), 0, 0) })
            kotakServis.addView(r)
        }
    }

    private fun ubahServis(i: Int) {
        val senarai = t.servis
        val s = senarai.getOrNull(i) ?: Servis("", 5000, 6)
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22f), dp(8f), dp(22f), 0)
        }
        fun medan(label: String, nilai: String, jenis: Int): EditText {
            v.addView(teks(label, 13f, p.teks2).apply { setPadding(0, dp(10f), 0, 0) })
            val e = EditText(this).apply {
                setText(nilai)
                inputType = jenis
                setSingleLine()
            }
            v.addView(e)
            return e
        }
        val eNama = medan(tr("Nama", "Name"), s.nama, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        val eKm = medan(tr("Setiap berapa km (0 = tiada)", "Every how many km (0 = none)"), s.selangKm.toString(), InputType.TYPE_CLASS_NUMBER)
        val eBulan = medan(tr("Setiap berapa bulan (0 = tiada)", "Every how many months (0 = none)"), s.selangBulan.toString(), InputType.TYPE_CLASS_NUMBER)
        val eKmAkhir = medan(tr("Odometer bila terakhir dibuat (km)", "Odometer when last done (km)"),
            if (s.kmAkhir >= 0) s.kmAkhir.toString() else "", InputType.TYPE_CLASS_NUMBER)
        var tarikh = s.tarikhAkhir
        v.addView(teks(tr("Tarikh terakhir dibuat", "Date last done"), 13f, p.teks2).apply { setPadding(0, dp(10f), 0, 0) })
        val bTarikh = teks(if (tarikh > 0) formatTarikh.format(Date(tarikh)) else tr("Pilih tarikh", "Choose date"), 16f, p.aksen or (0xFF shl 24), true).apply {
            setPadding(0, dp(10f), 0, dp(10f))
        }
        bTarikh.setOnClickListener {
            val k = Calendar.getInstance()
            if (tarikh > 0) k.timeInMillis = tarikh
            DatePickerDialog(this, { _, y, m, d ->
                val c = Calendar.getInstance()
                c.set(y, m, d, 12, 0, 0)
                tarikh = c.timeInMillis
                bTarikh.text = formatTarikh.format(Date(tarikh))
            }, k.get(Calendar.YEAR), k.get(Calendar.MONTH), k.get(Calendar.DAY_OF_MONTH)).show()
        }
        v.addView(bTarikh)

        fun ambil(): Servis = Servis(
            eNama.text.toString().trim().ifEmpty { tr("Item", "Item") },
            eKm.text.toString().toIntOrNull() ?: 0,
            eBulan.text.toString().toIntOrNull() ?: 0,
            eKmAkhir.text.toString().toLongOrNull() ?: -1L,
            tarikh
        )

        fun simpan(baru: Servis) {
            val l = t.servis
            if (i >= 0 && i < l.size) l[i] = baru else l.add(baru)
            t.servis = l
            binaServis()
        }

        val b = AlertDialog.Builder(this)
            .setTitle(if (i >= 0) s.nama else tr("Item baru", "New item"))
            .setView(ScrollView(this).apply { addView(v) })
            .setPositiveButton(tr("Simpan", "Save")) { _, _ -> simpan(ambil()) }
            .setNeutralButton(tr("Baru dibuat hari ini", "Done today")) { _, _ ->
                val n = ambil()
                n.tarikhAkhir = System.currentTimeMillis()
                n.kmAkhir = t.odoKm
                simpan(n)
            }
        if (i >= 0) b.setNegativeButton(tr("Padam", "Delete")) { _, _ ->
            val l = t.servis
            if (i < l.size) l.removeAt(i)
            t.servis = l
            binaServis()
        }
        b.show()
    }

    // ===== Wallpaper =====

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        prosesGambar(requestCode, uri)
    }

    // ===== Pilih gambar (pemilih sendiri; app luar jika ada) =====
    private var kodMenunggu = 0

    private fun pilihGambar(kod: Int) {
        if (android.os.Build.VERSION.SDK_INT >= 23 &&
            checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            kodMenunggu = kod
            requestPermissions(arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE), 21)
            return
        }
        bukaPemilih(kod)
    }

    private fun bukaPemilih(kod: Int) {
        val luar = PilihGambar.niatLuar(this)
        val lain: (() -> Unit)? = luar?.let { n ->
            { runCatching { startActivityForResult(n, kod) } }
        }
        val tajuk = if (kod == PILIH_LOGO) tr("Pilih logo kereta", "Choose car logo") else tr("Pilih wallpaper", "Choose wallpaper")
        PilihGambar(this, tajuk, lain) { prosesGambar(kod, it) }.tunjuk()
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 21 || kodMenunggu == 0) return
        val kod = kodMenunggu
        kodMenunggu = 0
        // tetap buka; tanpa kebenaran, senarai mungkin kosong
        bukaPemilih(kod)
    }

    private fun prosesGambar(requestCode: Int, uri: android.net.Uri) {
        if (requestCode == PILIH_LOGO) {
            thread {
                val ok = runCatching {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
                    var skala = 1
                    while (o.outWidth / (skala * 2) >= 512 && o.outHeight / (skala * 2) >= 512) skala *= 2
                    var b = contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = skala })
                    } ?: error("tiada gambar")
                    val m = max(b.width, b.height)
                    if (m > 512) {
                        val k = 512f / m
                        b = Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
                    }
                    FileOutputStream(File(filesDir, "logo.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }.isSuccess
                runOnUiThread {
                    if (ok) {
                        t.logoVersi = t.logoVersi + 1
                        recreate()
                    } else {
                        Toast.makeText(this, tr("Gambar tak dapat dibuka", "Couldn't open the image"), Toast.LENGTH_LONG).show()
                    }
                }
            }
            return
        }
        if (requestCode != PILIH_GAMBAR) return
        Toast.makeText(this, tr("Menyimpan wallpaper…", "Saving wallpaper…"), Toast.LENGTH_SHORT).show()
        thread {
            val ok = runCatching {
                // baca saiz dulu, kemudian kecilkan supaya tak guna memori berlebihan
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
                var skala = 1
                while (o.outWidth / (skala * 2) >= 1600 && o.outHeight / (skala * 2) >= 900) skala *= 2
                val b = contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = skala })
                } ?: error("tiada gambar")
                FileOutputStream(File(filesDir, "wallpaper.jpg")).use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                b.recycle()
            }.isSuccess
            runOnUiThread {
                if (ok) {
                    t.wallpaperVersi = t.wallpaperVersi + 1
                    recreate()
                } else {
                    Toast.makeText(this, tr("Gambar tak dapat dibuka", "Couldn't open the image"), Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
