package com.aku.launcher

import android.content.Context
import android.content.res.Configuration
import org.json.JSONArray
import org.json.JSONObject

// Bahasa paparan. tr("Bahasa Melayu", "English")
object Bahasa {
    var en = false
}

fun tr(ms: String, en: String): String = if (Bahasa.en) en else ms

// Jenis widget yang boleh diletak dalam mana-mana petak
enum class JenisWidget(val ms: String, val en: String) {
    KERETA("Kereta", "Car"),
    JAM("Jam", "Clock"),
    SOLAT("Waktu Solat", "Prayer Times"),
    PETA("Peta", "Map"),
    MUZIK("Muzik", "Music"),
    RADIO("Radio", "Radio"),
    SERVIS("Penyelenggaraan", "Maintenance"),
    SISTEM("Bateri / Memori", "Battery / Memory"),
    METER("Meter laju", "Speedometer");

    val nama: String get() = tr(ms, en)
}

// Satu widget di skrin utama: halaman, kedudukan dan saiz dalam grid
// (LAJUR x BARIS petak kecil). Lebar w dan tinggi h dalam petak.
class ItemWidget(var jenis: JenisWidget, var hal: Int, var x: Int, var y: Int, var w: Int, var h: Int) {
    fun bertindih(o: ItemWidget) = hal == o.hal && x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
    fun salin() = ItemWidget(jenis, hal, x, y, w, h)
    fun muat() = x >= 0 && y >= 0 && x + w <= LAJUR && y + h <= BARIS

    fun json(): JSONObject = JSONObject().put("j", jenis.name).put("p", hal).put("x", x).put("y", y).put("w", w).put("h", h)

    companion object {
        const val LAJUR = 12
        const val BARIS = 4

        fun dari(o: JSONObject): ItemWidget? {
            val j = JenisWidget.values().firstOrNull { it.name == o.optString("j") } ?: return null
            val i = ItemWidget(j, o.optInt("p"), o.optInt("x"), o.optInt("y"), o.optInt("w", 3), o.optInt("h", 2))
            i.w = i.w.coerceIn(1, LAJUR)
            i.h = i.h.coerceIn(1, BARIS)
            i.x = i.x.coerceIn(0, LAJUR - i.w)
            i.y = i.y.coerceIn(0, BARIS - i.h)
            return i
        }

        // saiz paling kecil yang masih kemas untuk setiap jenis
        fun minW(j: JenisWidget) = when (j) {
            JenisWidget.SISTEM -> 2
            JenisWidget.MUZIK -> 4
            else -> 3
        }

        fun minH(j: JenisWidget) = when (j) {
            JenisWidget.JAM, JenisWidget.RADIO, JenisWidget.SISTEM -> 1
            else -> 2
        }

        // saiz biasa bila widget baru ditambah
        fun asalW(j: JenisWidget) = when (j) {
            JenisWidget.MUZIK, JenisWidget.JAM -> 5
            JenisWidget.SISTEM -> 3
            else -> 4
        }

        fun asalH(j: JenisWidget) = when (j) {
            JenisWidget.SISTEM, JenisWidget.RADIO -> 1
            else -> 2
        }

        private val KOTAK_ASAL = arrayOf(
            intArrayOf(0, 0, 3, 2), intArrayOf(3, 0, 5, 2), intArrayOf(8, 0, 4, 2),
            intArrayOf(0, 2, 3, 2), intArrayOf(3, 2, 5, 2), intArrayOf(8, 2, 4, 2)
        )

        fun susunanAsal(petak: List<JenisWidget>): MutableList<ItemWidget> =
            petak.take(6).mapIndexed { i, j ->
                val k = KOTAK_ASAL[i]
                ItemWidget(j, 0, k[0], k[1], k[2], k[3])
            }.toMutableList()
    }
}

// Satu item penyelenggaraan, cth. tukar minyak hitam
class Servis(
    var nama: String,
    var selangKm: Int,
    var selangBulan: Int,
    var kmAkhir: Long = -1L,      // km pada odometer bila terakhir dibuat (-1 = belum ditetapkan)
    var tarikhAkhir: Long = 0L    // masa (ms) terakhir dibuat (0 = belum ditetapkan)
) {
    val ditetapkan: Boolean get() = kmAkhir >= 0L || tarikhAkhir > 0L

    fun bakiKm(odoKm: Long): Long? =
        if (selangKm > 0 && kmAkhir >= 0L) kmAkhir + selangKm - odoKm else null

    fun bakiHari(kini: Long): Long? =
        if (selangBulan > 0 && tarikhAkhir > 0L) (tarikhAkhir + selangBulan * 30.44 * 86_400_000L).toLong().minus(kini) / 86_400_000L else null

    // 0 = baru dibuat, 1 = sudah sampai masa
    fun guna(odoKm: Long, kini: Long): Float {
        var f = 0f
        bakiKm(odoKm)?.let { f = maxOf(f, 1f - it.toFloat() / selangKm) }
        bakiHari(kini)?.let { f = maxOf(f, 1f - it.toFloat() / (selangBulan * 30.44f)) }
        return f.coerceIn(0f, 1.2f)
    }

    fun teksBaki(odoKm: Long, kini: Long): String {
        if (!ditetapkan) return tr("Belum ditetapkan", "Not set")
        val km = bakiKm(odoKm)
        val hari = bakiHari(kini)
        val bahagian = ArrayList<String>()
        if (km != null) bahagian.add(if (km < 0) tr("lewat ${-km} km", "${-km} km overdue") else "$km km")
        if (hari != null) bahagian.add(
            when {
                hari < 0 -> tr("lewat ${-hari} hari", "${-hari} days overdue")
                hari > 60 -> tr("${hari / 30} bulan", "${hari / 30} months")
                else -> tr("$hari hari", "$hari days")
            }
        )
        return bahagian.joinToString(" · ")
    }

    fun json(): JSONObject = JSONObject()
        .put("n", nama).put("sk", selangKm).put("sb", selangBulan).put("ka", kmAkhir).put("ta", tarikhAkhir)

    companion object {
        fun dari(o: JSONObject) = Servis(
            o.optString("n"), o.optInt("sk"), o.optInt("sb"), o.optLong("ka", -1L), o.optLong("ta", 0L)
        )

        fun lalai(): MutableList<Servis> = mutableListOf(
            Servis(tr("Minyak hitam", "Engine oil"), 5000, 6),
            Servis(tr("Penapis minyak", "Oil filter"), 10000, 12),
            Servis(tr("Minyak brek", "Brake fluid"), 40000, 24),
            Servis(tr("Tayar", "Tyres"), 40000, 36),
            Servis(tr("Bateri kereta", "Car battery"), 0, 24),
            Servis(tr("Servis besar", "Major service"), 40000, 24),
            Servis(tr("Cukai jalan & insurans", "Road tax & insurance"), 0, 12)
        )
    }
}

// Semua tetapan launcher, disimpan dalam SharedPreferences
class Tetapan(ctx: Context) {
    private val sp = ctx.getSharedPreferences("tetapan", Context.MODE_PRIVATE)
    private val res = ctx.resources

    private fun s(k: String, d: String): String = sp.getString(k, d) ?: d
    private fun i(k: String, d: Int): Int = sp.getInt(k, d)
    private fun b(k: String, d: Boolean): Boolean = sp.getBoolean(k, d)
    private fun ps(k: String, v: String) = sp.edit().putString(k, v).apply()
    private fun pi(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    private fun pb(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()

    // ===== Paparan =====
    var bahasa: String get() = s("bahasa", "ms"); set(v) = ps("bahasa", v)
    var modTema: String get() = s("modTema", "gelap"); set(v) = ps("modTema", v)   // gelap, cerah, sistem
    var warna: Int get() = i("warna", 0); set(v) = pi("warna", v)                  // indeks dalam Tema.WARNA
    var fon: Int get() = i("fon", 0); set(v) = pi("fon", v)                        // indeks dalam Tema.FON
    var jamAnalog: Boolean get() = b("jamAnalog", false); set(v) = pb("jamAnalog", v)
    var warnaIkutMod: Boolean get() = b("warnaIkutMod", true); set(v) = pb("warnaIkutMod", v)

    // warna aksen sebenar: ikut mod pemanduan (Eco hijau, Comfort biru, Sport merah) atau warna tema
    val aksen: Int get() = if (warnaIkutMod) WARNA_MOD[mod.coerceIn(0, 2)] else Tema.warna(warna)
    var logoVersi: Int get() = i("logo", 0); set(v) = pi("logo", v)                 // 0 = tiada logo
    var logoWarna: Boolean get() = b("logoWarna", true); set(v) = pb("logoWarna", v) // logo satu warna ikut tema
    var wallpaperVersi: Int get() = i("wallpaper", 0); set(v) = pi("wallpaper", v) // 0 = tiada wallpaper

    // ===== Kereta =====
    var namaKereta: String get() = s("namaKereta", ""); set(v) = ps("namaKereta", v)
    var model: String get() = s("model", ""); set(v) = ps("model", v)
    var plat: String get() = s("plat", ""); set(v) = ps("plat", v)
    var mod: Int get() = i("mod", 1); set(v) = pi("mod", v)                        // 0 eco, 1 comfort, 2 sport
    // reka bentuk meter: -1 ikut mod, atau 0..4 (lihat GAYA_METER)
    var gayaMeter: Int get() = i("gayaMeter", -1); set(v) = pi("gayaMeter", v.coerceIn(-1, GAYA_METER.size - 1))
    var had: Int get() = i("had", 110); set(v) = pi("had", v.coerceIn(20, 250))
    var hadAktif: Boolean get() = b("hadAktif", true); set(v) = pb("hadAktif", v)
    var bunyi: Boolean get() = b("bunyi", true); set(v) = pb("bunyi", v)
    // komputer perjalanan (boleh set semula)
    var tripMeter: Long get() = sp.getLong("tripMeter", 0L); set(v) = sp.edit().putLong("tripMeter", v).apply()
    var tripMs: Long get() = sp.getLong("tripMs", 0L); set(v) = sp.edit().putLong("tripMs", v).apply()
    var tripMaks: Float get() = sp.getFloat("tripMaks", 0f); set(v) = sp.edit().putFloat("tripMaks", v).apply()
    var odoMeter: Long get() = sp.getLong("odoMeter", 0L); set(v) = sp.edit().putLong("odoMeter", v).apply()
    val odoKm: Long get() = odoMeter / 1000L

    // ===== Widget dan app =====
    var petak: List<JenisWidget>
        get() {
            val l = s("petak", "").split(",").mapNotNull { n -> JenisWidget.values().firstOrNull { it.name == n } }
            return if (l.size == 6) l else PETAK_ASAL
        }
        set(v) = ps("petak", v.joinToString(",") { it.name })
    // susunan widget bebas (halaman, kedudukan, saiz)
    var susunan: MutableList<ItemWidget>
        get() {
            val t = sp.getString("susunan", null) ?: return ItemWidget.susunanAsal(petak)
            return runCatching {
                val a = JSONArray(t)
                (0 until a.length()).mapNotNull { ItemWidget.dari(a.getJSONObject(it)) }.toMutableList()
            }.getOrElse { ItemWidget.susunanAsal(petak) }
        }
        set(v) = ps("susunan", JSONArray().also { a -> v.forEach { a.put(it.json()) } }.toString())

    fun setSemulaSusunan() {
        sp.edit().remove("susunan").remove("petak").apply()
    }

    var appRadio: String get() = s("appRadio", ""); set(v) = ps("appRadio", v)

    // ===== Equalizer =====
    var eqAktif: Boolean get() = b("eqAktif", false); set(v) = pb("eqAktif", v)
    var eqAras: String get() = s("eqAras", ""); set(v) = ps("eqAras", v)

    // ===== Penyelenggaraan =====
    var servis: MutableList<Servis>
        get() {
            val t = sp.getString("servis", null) ?: return Servis.lalai()
            return runCatching {
                val a = JSONArray(t)
                (0 until a.length()).map { Servis.dari(a.getJSONObject(it)) }.toMutableList()
            }.getOrElse { Servis.lalai() }
        }
        set(v) = ps("servis", JSONArray().also { a -> v.forEach { a.put(it.json()) } }.toString())

    val gelap: Boolean
        get() = when (modTema) {
            "cerah" -> false
            "sistem" -> (res.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_NO
            else -> true
        }

    fun pakaiBahasa() {
        Bahasa.en = bahasa == "en"
    }

    companion object {
        val PETAK_ASAL = listOf(
            JenisWidget.KERETA, JenisWidget.JAM, JenisWidget.SOLAT,
            JenisWidget.PETA, JenisWidget.MUZIK, JenisWidget.RADIO
        )
        val NAMA_MOD = arrayOf("ECO", "COMFORT", "SPORT")
        val GAYA_METER = arrayOf("Eco", "Comfort", "Performance", "Klasik", "Digital")
        val WARNA_MOD = intArrayOf(0x22C55E, 0x3B82F6, 0xFF2D2D)
    }
}
