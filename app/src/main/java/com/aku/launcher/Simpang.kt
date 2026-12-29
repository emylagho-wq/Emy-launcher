package com.aku.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Simpang besar: gambar (siang atau malam) jalan sebenar di simpang seterusnya, dengan lorong yang patut diambil.
@SuppressLint("ViewConstructor")
class Simpang(private val act: Activity) : LinearLayout(act) {
    // Jalan sekitar: [lon, lat, lon, lat, ...] dan lebar dalam meter
    class Garis(val titik: DoubleArray, val lebar: Float, val sehala: Boolean)

    private val ikon = act.ikon(R.drawable.ic_m_terus, 46)
    private val jarak = act.teks("", 30, Color.WHITE, true)
    private val nama = act.teks("", 18, Color.WHITE, true, 2)
    private val gambar = Gambar()
    private val pandu = act.teks("", 17, 0xFF8FB4FF.toInt(), true)
    var siang = false
        set(v) { if (field != v) { field = v; gambar.semula() } }
    var langkah: Langkah? = null
        private set

    init {
        orientation = VERTICAL
        background = bentuk(0xF50E121B.toInt(), 14)
        clipToOutline = true
        elevation = 8.px.toFloat()
        val a = act.baris()
        a.ruang(16, 10)
        a.addView(ikon)
        val t = act.baris(true)
        t.addView(jarak)
        t.addView(nama, lp(PENUH, MUAT, atas = 2))
        t.addView(pandu, lp(PENUH, MUAT, atas = 4))
        a.addView(t, lp(0, MUAT, 1f, kiri = 14))
        addView(a, lp(PENUH, MUAT))
        addView(gambar, lp(PENUH, 252))
    }

    fun buka(l: Laluan, g: Langkah, sekitar: List<Garis>) {
        langkah = g
        ikon.setImageResource(Arahan.ikon(g))
        nama.text = Arahan.jalan(g)
        val x = Arahan.lorong(g)
        pandu.visibility = if (x == null) GONE else VISIBLE
        if (x != null) pandu.text = x.teks
        gambar.sedia(l, g, sekitar)
    }

    fun kemas(di: Double) {
        val g = langkah ?: return
        val t = Geo.teks((g.mula - di).coerceAtLeast(0.0))
        if (jarak.text != t) jarak.text = t
        gambar.gerak(di)
    }

    fun tutup() { langkah = null }

    companion object {
        // Anak panah setiap lorong dari kiri ke kanan; lorong yang patut diambil putih terang
        fun barisLorong(act: Activity, v: LinearLayout, g: Langkah) {
            v.removeAllViews()
            v.visibility = if (g.lorong.size < 2) GONE else VISIBLE
            if (g.lorong.size >= 2) for ((i, x) in g.lorong.withIndex()) {
                if (i > 0) v.addView(View(act).apply { setBackgroundColor(0x40FFFFFF) }, lp(1.5, 34, kiri = 4, kanan = 4))
                v.addView(act.baris(graviti = Gravity.CENTER).apply {
                    if (x.ikut) background = bentuk(0xFF1E78F0.toInt(), 7)
                    addView(act.ikon(Arahan.ikonArah(x.arah), 32, if (x.ikut) Color.WHITE else 0xFF5F697B.toInt()))
                }, lp(46, 42))
            }
        }
    }

    // Pemandangan dari atas belakang kereta: jalan sebenar, lorong hijau yang patut diambil, papan tanda.
    // Tanah dalam meter: x ke kanan, z ke hadapan, simpang di (0, 0).
    private inner class Gambar : View(act) {
        private var laluan: Laluan? = null
        private var g: Langkah? = null
        private var sekitar = emptyList<Garis>()
        private var latar: Bitmap? = null
        private var di = 0.0
        private var mulaDi = 0.0
        private var undur = 34f         // meter dari kamera ke simpang
        private var a0 = 0.0
        private var o0 = 0.0
        private var kos = 1.0
        private var sn = 0.0
        private var hy = 0f             // garis ufuk
        private var f = 0f
        private val tinggiKam = 6.2f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        fun sedia(l: Laluan, langkah: Langkah, s: List<Garis>) {
            laluan = l
            g = langkah
            sekitar = s
            undur = if (susur(langkah)) 46f else 34f
            val q = l.pada(langkah.mula)
            a0 = q[0]
            o0 = q[1]
            val b = l.pada(langkah.mula - 40)
            val c = l.pada(langkah.mula - 6)
            val h = (if (Geo.jarak(b[0], b[1], c[0], c[1]) < 2) q[2] else Geo.arah(b[0], b[1], c[0], c[1])) * PI / 180
            kos = cos(h)
            sn = sin(h)
            mulaDi = di
            latar = null
            invalidate()
        }

        fun semula() { latar = null; invalidate() }
        private fun w(cerah: Long, malam: Long) = (if (siang) cerah else malam).toInt()

        private fun susur(x: Langkah) = x.jenis == "off ramp" || x.jenis == "fork" || x.jenis == "merge" || x.arah.startsWith("slight")

        fun gerak(d: Double) {
            if (kotlin.math.abs(d - di) < 0.5) return
            di = d
            if (mulaDi == 0.0 || mulaDi > d) mulaDi = d
            invalidate()
        }

        private fun tanah(a: Double, o: Double): FloatArray {
            val t = (o - o0) * Geo.METER * cos(a0 * PI / 180)
            val u = (a - a0) * Geo.METER
            return floatArrayOf((t * kos - u * sn).toFloat(), (t * sn + u * kos).toFloat())
        }

        private fun sx(x: Float, z: Float) = width / 2f + f * x / (z + undur)
        private fun sy(z: Float, y: Float = 0f) = hy + f * (tinggiKam - y) / (z + undur)
        private val dekat get() = -undur + 4f

        // Poligon tanah [x, z, ...] dipotong di hadapan kamera, kemudian ke skrin
        private fun poli(j: Path, t: FloatArray) {
            val had = dekat
            val n = t.size / 2
            var mula = true
            for (i in 0 until n) {
                val x1 = t[i * 2]
                val z1 = t[i * 2 + 1]
                val k = (i + 1) % n
                val x2 = t[k * 2]
                val z2 = t[k * 2 + 1]
                fun titik(x: Float, z: Float) {
                    if (mula) j.moveTo(sx(x, z), sy(z)) else j.lineTo(sx(x, z), sy(z))
                    mula = false
                }
                if (z1 >= had) titik(x1, z1)
                if ((z1 >= had) != (z2 >= had)) titik(x1 + (x2 - x1) * (had - z1) / (z2 - z1), had)
            }
            if (!mula) j.close()
        }

        // Jalur sepanjang garis: segi empat setiap segmen dan bulatan di setiap bucu
        private fun jalur(t: FloatArray, w: Float, bucu: Boolean = true): Path {
            val j = Path()
            val n = t.size / 2
            for (i in 0 until n) {
                if (i < n - 1) {
                    val dx = t[i * 2 + 2] - t[i * 2]
                    val dz = t[i * 2 + 3] - t[i * 2 + 1]
                    val d = hypot(dx, dz)
                    if (d > 0.01f) {
                        val px = dz / d * w / 2
                        val pz = -dx / d * w / 2
                        poli(j, floatArrayOf(t[i * 2] + px, t[i * 2 + 1] + pz, t[i * 2 + 2] + px, t[i * 2 + 3] + pz, t[i * 2 + 2] - px, t[i * 2 + 3] - pz, t[i * 2] - px, t[i * 2 + 1] - pz))
                    }
                }
                if (bucu) poli(j, FloatArray(24) { k -> val s = k / 2 * PI / 6; if (k % 2 == 0) t[i * 2] + (cos(s) * w / 2).toFloat() else t[i * 2 + 1] + (sin(s) * w / 2).toFloat() })
            }
            j.fillType = Path.FillType.WINDING
            return j
        }

        // Laluan sebagai titik setiap 2 m, selekoh dilicinkan
        private fun laluanTanah(d1: Double, d2: Double): FloatArray {
            val l = laluan!!
            val n = ((d2 - d1) / 2).toInt().coerceAtLeast(2)
            val a = Array(n + 1) { val q = l.pada((d1 + it * 2).coerceIn(0.0, l.jarak)); tanah(q[0], q[1]) }
            return FloatArray((n + 1) * 2) { k ->
                val i = k / 2
                val r = min(4, min(i, n - i))
                var s = 0f
                for (q in i - r..i + r) s += a[q][k % 2]
                s / (2 * r + 1)
            }
        }

        // Alih garis ke sisi (positif = kanan arah gerak)
        private fun alih(t: FloatArray, sisi: (Int) -> Float): FloatArray {
            val n = t.size / 2
            return FloatArray(t.size) { k ->
                val i = k / 2
                val a = max(0, i - 1)
                val b = min(n - 1, i + 1)
                val dx = t[b * 2] - t[a * 2]
                val dz = t[b * 2 + 1] - t[a * 2 + 1]
                val d = hypot(dx, dz).coerceAtLeast(0.01f)
                if (k % 2 == 0) t[k] + dz / d * sisi(i) else t[k] - dx / d * sisi(i)
            }
        }

        private fun jarakKe(t: FloatArray, x: Float, z: Float): Float {
            var b = 1e9f
            for (i in 0 until t.size / 2 - 1) {
                val dx = t[i * 2 + 2] - t[i * 2]
                val dz = t[i * 2 + 3] - t[i * 2 + 1]
                val k = (((x - t[i * 2]) * dx + (z - t[i * 2 + 1]) * dz) / (dx * dx + dz * dz).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                b = min(b, hypot(x - t[i * 2] - dx * k, z - t[i * 2 + 1] - dz * k))
            }
            return b
        }

        // Adakah jalan t melintang arah (ax, az) di titik ini
        private fun silang(t: FloatArray, x: Float, z: Float, ax: Float, az: Float): Boolean {
            var b = 1e9f
            var k = false
            for (i in 0 until t.size / 2 - 1) {
                val dx = t[i * 2 + 2] - t[i * 2]
                val dz = t[i * 2 + 3] - t[i * 2 + 1]
                val d = jarakKe(floatArrayOf(t[i * 2], t[i * 2 + 1], t[i * 2 + 2], t[i * 2 + 3]), x, z)
                if (d < b) { b = d; k = kotlin.math.abs(dx * ax + dz * az) < 0.85f * hypot(dx, dz) * hypot(ax, az) }
            }
            return k
        }

        private fun lukisLatar(): Bitmap {
            val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val lebar = width.toFloat()
            val t = height.toFloat()
            val m = g!!
            hy = t * 0.36f
            f = lebar * 0.62f
            // langit dan tanah
            p.style = Paint.Style.FILL
            p.shader = LinearGradient(0f, 0f, 0f, hy, w(0xFF5FA8E6, 0xFF0C1022), w(0xFFDCEBF6, 0xFF2B2E46), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, lebar, hy, p)
            p.shader = LinearGradient(0f, hy, 0f, t, w(0xFFA9CF9A, 0xFF1A2622), w(0xFF8FC07F, 0xFF25352A), Shader.TileMode.CLAMP)
            c.drawRect(0f, hy, lebar, t, p)
            p.shader = null
            val rawak = java.util.Random((m.mula * 7).toLong())
            // bangunan di ufuk
            var bx = -10f
            while (bx < lebar) {
                val lb = (18 + rawak.nextInt(34)).px.toFloat()
                val tb = (6 + rawak.nextInt(26)).px.toFloat()
                p.color = w(0xFFB9C6D6, 0xFF1C2033)
                c.drawRect(bx, hy - tb, bx + lb, hy + 1, p)
                p.color = w(0xFF93A5BC, 0xFFFFD98A)
                for (q in 0 until 3) if (rawak.nextInt(3) > 0) {
                    val x = bx + rawak.nextFloat() * lb * 0.8f
                    val y = hy - rawak.nextFloat() * tb * 0.9f
                    c.drawRect(x, y, x + 2.5f.px, y + 2.px, p)
                }
                bx += lb + rawak.nextInt(16).px
            }
            // jalan sekitar dan laluan dalam meter
            val jalan = sekitar.map { x -> Triple(FloatArray(x.titik.size).also { h ->
                for (i in 0 until x.titik.size / 2) tanah(x.titik[i * 2 + 1], x.titik[i * 2]).copyInto(h, i * 2)
            }, x.lebar, x.sehala) }.filter { jarakKe(it.first, 0f, 40f) < 170 }
            val besar = jalan.filter { it.second >= 6f }
            val sebelum = undur + 14.0
            val la = laluanTanah(m.mula - sebelum, m.mula + 170)
            val pusat = (sebelum / 2).toInt()
            // jalan masuk dan jalan keluar: cari jalan sebenar di bawah laluan
            fun bawah(i: Int): Triple<FloatArray, Float, Boolean>? {
                val k = i.coerceIn(0, la.size / 2 - 1)
                return jalan.filter { jarakKe(it.first, la[k * 2], la[k * 2 + 1]) < 4 }.maxByOrNull { it.second }
            }
            val masuk = bawah(pusat - 12)
            val keluar = bawah(pusat + 18)
            val lm = masuk?.second ?: 10f
            val lk = keluar?.second ?: 8f
            for ((warna, tambah) in listOf(w(0xFFC3C2B8, 0xFF39424A) to 3.2f, 0xFFF4F6FA.toInt() to 0.55f, w(0xFF6B7280, 0xFF2C2F38) to 0f)) {
                p.color = warna
                for ((j, l, _) in jalan) c.drawPath(jalur(j, l + tambah), p)
                val had = alih(la) { 0f }
                c.drawPath(jalur(had.copyOf((pusat + 1) * 2), lm + tambah), p)
                c.drawPath(jalur(had.copyOfRange(pusat * 2, had.size), lk + tambah), p)
            }
            // garis putus dua hala / lorong, tidak di dalam kotak simpang
            p.color = 0xFFE9ECF2.toInt()
            var kembar = emptyList<Triple<FloatArray, Float, Boolean>>()
            fun putus(t: FloatArray, sisi: Float, warna: Int, penuh: Boolean) {
                p.color = warna
                val u = if (sisi == 0f) t else alih(t) { sisi }
                var d = 0f
                for (i in 0 until u.size / 2 - 1) {
                    val x1 = u[i * 2]
                    val z1 = u[i * 2 + 1]
                    val dx = u[i * 2 + 2] - x1
                    val dz = u[i * 2 + 3] - z1
                    val pj = hypot(dx, dz)
                    var q = 0f
                    while (q < pj) {
                        val e = min(pj, q + if (penuh) 4f else 3f)
                        val xm = x1 + dx * (q + e) / 2 / pj
                        val zm = z1 + dz * (q + e) / 2 / pj
                        if ((penuh || ((d + q) / 3f).toInt() % 3 == 0) && zm > dekat && zm < 150 && kotlin.math.abs(xm) < 150 && hypot(xm, zm) > 9 &&
                            kembar.none { jarakKe(it.first, xm, zm) < 1.5f } &&
                            besar.none { it.first !== t && jarakKe(it.first, xm, zm) < it.second / 2 + 1.5f && silang(it.first, xm, zm, dx, dz) })
                            c.drawPath(jalur(floatArrayOf(x1 + dx * q / pj, z1 + dz * q / pj, x1 + dx * e / pj, z1 + dz * e / pj), 0.22f, false), p)
                        q = e
                    }
                    d += pj
                }
            }
            for ((n, x) in besar.withIndex()) {
                val (j, l, s) = x
                kembar = besar.subList(0, n)        // jalan sama dari petak bersebelahan: garis sekali sahaja
                if (s) { putus(j, l / 6, 0xFFE9ECF2.toInt(), false); putus(j, -l / 6, 0xFFE9ECF2.toInt(), false) }
                else { putus(j, 0.25f, 0xFFF2B705.toInt(), true); putus(j, -0.25f, 0xFFF2B705.toInt(), true) }
            }
            // lorong hijau: pandu sebelah kiri, lorong ikut arah belok
            val arahLorong = Arahan.lorong(m)
            val kanan = arahLorong?.teks?.contains("right") == true
            val tengah = arahLorong == null || arahLorong.teks.contains("middle")
            fun sisi(l: Float, sehala: Boolean, seterus: Boolean): Float = if (sehala) (if (tengah || seterus && l < 7) 0f else if (kanan) l / 3 else -l / 3) else if (kanan && !seterus && l >= 9) -l / 8 else -l / 4
            val s1 = sisi(lm, masuk?.third ?: true, false)
            val s2 = sisi(lk, keluar?.third ?: true, true)
            val hijau = alih(la) { i ->
                val k = ((i - pusat + 5) / 10f).coerceIn(0f, 1f)
                s1 + (s2 - s1) * k * k * (3 - 2 * k)
            }
            p.color = 0xE62FA862.toInt()
            c.save()
            c.drawPath(jalur(hijau, 3.1f), p)
            c.restore()
            // garisan berhenti
            if (!susur(m) && !m.jenis.startsWith("ro")) {
                p.color = 0xFFF2F4F8.toInt()
                val z = -lk / 2 - 4.5f
                c.drawPath(jalur(floatArrayOf(-lm / 2 + 0.4f, z, (if (masuk?.third != false) lm / 2 else 0f) - 0.4f, z), 0.5f, false), p)
            }
            // anak panah dicat atas lorong
            val pj = ((undur - 15f) / 2).toInt()
            val ai = (pusat - pj).coerceAtLeast(1)
            val ax = hijau[ai * 2]
            val az = hijau[ai * 2 + 1]
            p.color = 0xFFF7F8FA.toInt()
            c.drawPath(anakPanah(m, ax, az), p)
            pokokDanLampu(c, jalan, la, max(lm, lk), rawak)
            // kabus di ufuk
            p.shader = LinearGradient(0f, hy, 0f, hy + t * 0.10f, w(0xAADCEBF6, 0xAA2B2E46), w(0x00DCEBF6, 0x002B2E46), Shader.TileMode.CLAMP)
            c.drawRect(0f, hy, lebar, hy + t * 0.10f, p)
            p.shader = null
            papan(c, m, lebar)
            return b
        }

        private fun anakPanah(m: Langkah, x: Float, z: Float): Path {
            val k = Arahan.klip(m)
            val kiri = k.endsWith("_kiri") || k == "bulatan1"
            val lurus = k == "terus" || k.startsWith("bulatan") && !kiri && m.keluar < 3
            val s = if (kiri) -1f else 1f
            val j = Path()
            fun q(vararg t: Float) = poli(j, FloatArray(t.size) { if (it % 2 == 0) x + t[it] * s else z + t[it] })
            when {
                lurus -> { q(-0.2f, -3f, -0.2f, 1.2f, 0.2f, 1.2f, 0.2f, -3f); q(-0.75f, 1.2f, 0f, 3.6f, 0.75f, 1.2f) }
                susur(m) -> { q(-0.25f, -3f, -0.25f, 0.4f, 0.55f, 2.2f, 0.9f, 1.8f, 0.2f, 0.2f, 0.2f, -3f); q(0.15f, 2.6f, 1.35f, 3.7f, 1.25f, 1.0f) }
                else -> { q(-0.5f, -3f, -0.5f, 1.6f, 0.35f, 1.6f, 0.35f, 0.7f, -0.05f, 0.7f, -0.05f, -3f); q(0.35f, 2.8f, 1.35f, 1.15f, 0.35f, -0.5f) }
            }
            return j
        }

        private fun pokokDanLampu(c: Canvas, jalan: List<Triple<FloatArray, Float, Boolean>>, la: FloatArray, l: Float, rawak: java.util.Random) {
            fun kosong(x: Float, z: Float, r: Float) = jalan.all { jarakKe(it.first, x, z) > it.second / 2 + r } && jarakKe(la, x, z) > l / 2 + r
            val benda = ArrayList<FloatArray>()       // x, z, 1 = lampu
            for (i in 0 until 90) {
                val z = -undur + 12 + rawak.nextFloat() * 150
                val x = (rawak.nextFloat() - 0.5f) * 2 * (12 + (z + undur) * 0.8f)
                if (kosong(x, z, 3.5f)) benda.add(floatArrayOf(x, z, 0f, 3.5f + rawak.nextFloat() * 3))
            }
            for (i in 0 until la.size / 2 step 14) for (s in listOf(-1f, 1f)) {
                val q = alih(la) { s * (l / 2 + 1.6f) }
                if (kosong(q[i * 2], q[i * 2 + 1], 0.8f)) benda.add(floatArrayOf(q[i * 2], q[i * 2 + 1], 1f, s))
            }
            for (o in benda.sortedByDescending { it[1] }) {
                val z = o[1]
                if (z < dekat + 5) continue
                val k = f / (z + undur)
                val x = sx(o[0], z)
                val y = sy(z)
                if (o[2] == 1f) {
                    val atas = sy(z, 7.5f)
                    p.color = 0xFF8D93A3.toInt()
                    c.drawRect(x - k * 0.07f, atas, x + k * 0.07f, y, p)
                    val hx = x - o[3] * k * 1.3f
                    c.drawRect(min(x, hx), atas, max(x, hx), atas + max(1f, k * 0.12f), p)
                    if (siang) continue
                    p.shader = RadialGradient(hx, atas, max(2f, k * 2.2f), 0xCCFFE2A0.toInt(), 0x00FFE2A0, Shader.TileMode.CLAMP)
                    c.drawCircle(hx, atas, max(2f, k * 2.2f), p)
                    p.shader = null
                    p.color = 0xFFFFF3D0.toInt()
                    c.drawCircle(hx, atas, max(1f, k * 0.28f), p)
                } else {
                    val h = o[3]
                    p.color = w(0xFF7A5C43, 0xFF2A2320)
                    c.drawRect(x - k * 0.15f, sy(z, h * 0.6f), x + k * 0.15f, y, p)
                    for ((n, q) in listOf(0f to 0.55f, -0.24f to 0.68f, 0.26f to 0.7f, 0.02f to 0.86f).withIndex()) {
                        p.color = if (n == 3) w(0xFF6DB565, 0xFF27402F) else if (n == 0) w(0xFF3F8445, 0xFF16261C) else w(0xFF529C52, 0xFF1D3224)
                        c.drawCircle(x + q.first * h * k, sy(z, h * q.second), h * k * 0.27f, p)
                    }
                }
            }
        }

        // Papan tanda atas jalan: jalan seterusnya (terang) dan jalan terus (malap)
        private fun papan(c: Canvas, m: Langkah, w: Float) {
            val l = laluan!!
            val i = l.langkah.indexOf(m)
            val kini = l.langkah.getOrNull(i - 1)?.nama.orEmpty()
            val tuju = m.nama.ifBlank { Arahan.ayat(m).replaceFirstChar { it.uppercase() } }
            val kiri = Arahan.klip(m).let { it.endsWith("_kiri") || it == "bulatan1" }
            val utama = Triple(tuju, m.arah, true)
            val lain = if (kini.isNotBlank() && kini != tuju && Arahan.klip(m) != "pusing" && !m.jenis.startsWith("ro") && m.jenis != "end of road") Triple(kini, "straight", false) else null
            val senarai = if (kiri) listOfNotNull(utama, lain) else listOfNotNull(lain, utama)
            val lb = (if (senarai.size == 1) 214 else 186).px.toFloat()
            val jarak = 8.px.toFloat()
            var x = (w - lb * senarai.size - jarak * (senarai.size - 1)) / 2
            val y = 12.px.toFloat()
            val t = 50.px.toFloat()
            p.color = 0xFF9AA1B2.toInt()
            c.drawRect(x - 14.px, y + 8.px, x + lb * senarai.size + jarak + 14.px, y + 11.px, p)
            for (q in listOf(x - 14.px, x + lb * senarai.size + jarak + 11.px)) c.drawRect(q, y + 4.px, q + 3.px, sy(-undur + 26f), p)
            for ((nama, arah, terang) in senarai) {
                val besar = Regex("lebuhraya|expressway|highway|\\bE\\d", RegexOption.IGNORE_CASE).containsMatchIn(nama)
                p.color = if (besar) (if (terang) 0xFF0B7A43.toInt() else w(0xFF3E8A66, 0xFF1B4C36)) else if (terang) 0xFF1B4FB0.toInt() else w(0xFF5574AE, 0xFF263F73)
                c.drawRoundRect(x, y, x + lb, y + t, 5.px.toFloat(), 5.px.toFloat(), p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.6f.px.toFloat().coerceAtLeast(1f)
                p.color = if (terang) Color.WHITE else w(0xFFE6ECF8, 0xFFAEB9D0)
                c.drawRoundRect(x + 2.5f.px, y + 2.5f.px, x + lb - 2.5f.px, y + t - 2.5f.px, 4.px.toFloat(), 4.px.toFloat(), p)
                p.style = Paint.Style.FILL
                // nama pada satu atau dua baris
                p.textSize = 15.5f.px.toFloat()
                p.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                val muat = lb - 56.px
                val baris = ArrayList<String>()
                var s = ""
                for (k in nama.split(' ')) if (s.isEmpty() || p.measureText("$s $k") <= muat) s = "$s $k".trim() else { baris.add(s); s = k }
                baris.add(s)
                val dua = baris.take(2).map { android.text.TextUtils.ellipsize(it, android.text.TextPaint(p), muat, android.text.TextUtils.TruncateAt.END).toString() }
                for ((n, k) in dua.withIndex()) c.drawText(k, x + 11.px, y + t / 2 + (if (dua.size == 1) 5.5f else if (n == 0) -3.5f else 15f).px, p)
                @Suppress("DEPRECATION") val d = resources.getDrawable(Arahan.ikonArah(arah)).mutate()
                d.setColorFilter(p.color, android.graphics.PorterDuff.Mode.SRC_IN)
                d.setBounds((x + lb).toInt() - 42.px, (y + t / 2).toInt() - 15.px, (x + lb).toInt() - 12.px, (y + t / 2).toInt() + 15.px)
                d.draw(c)
                x += lb + jarak
            }
        }

        private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
        private var sedang: Langkah? = null

        // Lukisan dibuat di utas lain supaya peta tak tersentak
        private fun lukisLewat() {
            val m = g
            if (sedang === m) return
            sedang = m
            val s = siang
            kotlin.concurrent.thread {
                val b = runCatching { lukisLatar() }.onFailure { android.util.Log.w("Simpang", "lukis", it) }.getOrNull() ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                post {
                    if (sedang === m) sedang = null
                    if (g === m && s == siang) latar = b
                    invalidate()
                }
            }
        }

        override fun onDraw(c: Canvas) {
            if (laluan == null || width == 0 || height == 0) return
            val b = latar
            if (b == null) return lukisLewat()
            c.drawBitmap(b, 0f, 0f, null)
            val p = cat
            // baki jarak ke simpang
            val a = 12.px.toFloat()
            val z = width - a
            val y = height - 13.px.toFloat()
            val t = ((di - mulaDi) / max(1.0, g!!.mula - mulaDi)).coerceIn(0.0, 1.0).toFloat()
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = 0xB3363B4A.toInt()
            c.drawRoundRect(a, y - 4.px, z, y + 4.px, 4.px.toFloat(), 4.px.toFloat(), p)
            val x = a + 13.px + (z - a - 26.px) * t
            p.color = 0xFFC6F24E.toInt()
            c.drawRoundRect(a, y - 4.px, x, y + 4.px, 4.px.toFloat(), 4.px.toFloat(), p)
            c.drawRoundRect(x - 13.px, y - 8.px, x + 13.px, y + 8.px, 8.px.toFloat(), 8.px.toFloat(), p)
            p.color = 0xFF141821.toInt()
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.4f.px.toFloat().coerceAtLeast(1f)
            c.drawLine(x - 3.px, y - 4.px, x + 2.px, y, p)
            c.drawLine(x + 2.px, y, x - 3.px, y + 4.px, p)
            p.style = Paint.Style.FILL
        }
    }
}
