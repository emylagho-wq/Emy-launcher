package com.aku.bmw

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Kedudukan kamera dan suasana untuk setiap halaman
class Pandangan(
    val yaw: Float, val pitch: Float, val jarak: Float, val ox: Float, val oy: Float,
    val parkir: Float = 0f, val jalur: Float = 0f, val senja: Float = 0f
) {
    companion object {
        val UTAMA = Pandangan(152f, 3.6f, 11.6f, 0.30f, -0.06f, senja = 1f)
        val KAWALAN = Pandangan(140f, 28f, 12.4f, -0.18f, 0.06f, parkir = 1f)
        val KENDERAAN = Pandangan(38f, 9f, 12.4f, -0.65f, 0.02f)
        val MEMANDU = Pandangan(38f, 9f, 12.4f, -0.65f, 0.02f, jalur = 1f)
        val RUPA = Pandangan(152f, 3.6f, 12.4f, -0.62f, -0.06f, senja = 1f)
        val LAMPU = Pandangan(28f, 7f, 12.2f, -0.65f, 0.02f)
        val TRIP = Pandangan(146f, 16f, 13.6f, -0.66f, 0.02f, jalur = 0.6f)
    }
}

// Putaran roda. Perlahan: tepat ikut kelajuan. Laju: masih makin laju, tetapi tak melepasi had yang mata (dan skrin)
// boleh ikut, kerana roda yang berpusing lebih 1/2 selang setiap bingkai nampak berundur.
object Roda {
    const val JEJARI = 0.326f                       // meter
    const val SELANG = (2 * Math.PI / 5).toFloat()  // 5 pasang jejari: berulang setiap 72 darjah

    // radian untuk satu bingkai; v dalam m/s, dt dalam saat
    fun putaran(v: Float, dt: Float): Float {
        val w = v / JEJARI * dt
        val had = SELANG * 0.30f
        return had * (1f - exp(-w / had))
    }

    // 1 = jejari jelas, menurun bila laju: jelas sampai 20 km/j, paling kabur mulai 70 km/j
    fun jelas(v: Float) = 1f - 0.80f * ((v * 3.6f - 20f) / 50f).coerceIn(0f, 1f)
}

// BMW M3 (F80) 3D (OpenGL ES 2.0). Model, tekstur dan shader dalam assets/kereta (dijana oleh tools/m3).
// Lukis hanya bila ada perubahan supaya unit tak panas.
// Kereta dilukis sekali pada ketajaman 2x, disimpan sebagai gambar dan diguna semula selagi sudut dan cahaya tak berubah;
// roda dari 16 kedudukan yang disimpan, dan satu yang kabur untuk laju. Yang dilukis setiap bingkai hanya jalan dan latar, dan hanya itu yang diringankan
// (resolusi lebih rendah) kalau GPU player tak kuat. Kereta sentiasa tajam.
class Adegan3D(ctx: Context) : GLSurfaceView(ctx), Choreographer.FrameCallback {

    private val simpan = ctx.simpan()
    private val pelukis = Pelukis3D(ctx, { n -> post { jadual(n) } }) { k, laju60, ms -> post { ukuran(k, laju60, ms) } }
    private var kira = 0
    private var berjalan = false

    init {
        setEGLContextClientVersion(2)
        pelukis.kualiti = simpan.getInt("k3d2", -1)
        pelukis.laju60 = simpan.getBoolean("k3d2_60", true)
        setEGLConfigChooser(PemilihConfig())
        preserveEGLContextOnPause = true
        setRenderer(pelukis)
        renderMode = RENDERMODE_WHEN_DIRTY
        // kali pertama: ukur GPU selepas app siap dimuat, supaya dah lancar sebelum mula memandu
        if (!simpan.contains("k3d2")) postDelayed({ pelukis.uji = 90; requestRender() }, 5000)
    }

    // Lukis ikut denyut skrin (bukan sleep) supaya gerakan rata
    private fun jadual(n: Int) {
        kira = n
        if (!berjalan) {
            berjalan = true
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun doFrame(t: Long) {
        if (--kira > 0) {
            Choreographer.getInstance().postFrameCallback(this)
            return
        }
        berjalan = false
        pelukis.masa = t / 1_000_000L
        if (isShown) requestRender()
    }

    private fun ukuran(k: Int, laju60: Boolean, ms: Float) {
        pelukis.kualiti = k
        simpan.edit().putInt("k3d2", k).putBoolean("k3d2_60", laju60).putFloat("k3d2_ms", ms).apply()
        Log.i("Adegan3D", "kualiti $k, 60=$laju60, $ms ms, ${pelukis.gpu}")
        requestRender()
    }

    // Untuk halaman System: apa GPU player dan berapa lancar
    fun maklumat() = "${pelukis.gpu}  ·  ${width}x$height  ·  latar ${(pelukis.skala() * 100).toInt()}%  ·  " +
        simpan.getFloat("k3d2_ms", 0f).let { if (it > 0) "${(1000 / it).toInt()} fps" else "- fps" }

    fun kemaskini(laju: Float, brek: Boolean, lampu: Boolean) {
        if (pelukis.laju == laju && pelukis.brek == brek && pelukis.lampu == lampu) return
        pelukis.laju = laju
        pelukis.brek = brek
        pelukis.lampu = lampu
        requestRender()
    }

    // Turutan PINTU_3D
    fun pintu(terbuka: List<Boolean>) {
        val b = FloatArray(terbuka.size) { if (terbuka[it]) 1f else 0f }
        if (pelukis.bukaSasar.contentEquals(b)) return
        pelukis.bukaSasar = b
        requestRender()
    }

    fun rupa(cat: Int, aksen: Int, ambien: Boolean) {
        pelukis.cat = warna(cat)
        pelukis.aksen = if (ambien) warna(aksen) else floatArrayOf(0f, 0f, 0f)
        requestRender()
    }

    // Latar jalan; gambar = gambar sendiri di belakang kereta
    fun latar(s: Suasana, gambar: Bitmap?) {
        if (pelukis.suasana == s && pelukis.gambar === gambar) return
        pelukis.suasana = s
        pelukis.gambar = gambar
        requestRender()
    }

    fun pandang(p: Pandangan) {
        queueEvent { pelukis.ke(p) }
        requestRender()
    }

    // dx dalam piksel skrin
    fun seret(dx: Float) {
        val d = -dx * 0.3f
        queueEvent { pelukis.pusing(d) }
        requestRender()
    }

    private fun warna(c: Int) = FloatArray(3) { Math.pow(((c shr (16 - 8 * it)) and 255) / 255.0, 2.2).toFloat() }
}

// Tanpa MSAA: kereta dilicinkan sendiri (dilukis 2x), latar tak perlukannya
private class PemilihConfig : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val warna = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8)
        for (a in arrayOf(
            warna + intArrayOf(EGL10.EGL_DEPTH_SIZE, 24, EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_NONE),
            warna + intArrayOf(EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_NONE),
            intArrayOf(EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_NONE)
        )) {
            val bil = IntArray(1)
            val hasil = arrayOfNulls<EGLConfig>(1)
            if (egl.eglChooseConfig(display, a, hasil, 1, bil) && bil[0] > 0) hasil[0]?.let { return it }
        }
        throw IllegalStateException("Tiada EGLConfig sesuai")
    }
}

private class Prog(vs: String, fs: String) {
    val id: Int = GLES20.glCreateProgram()
    private val lok = HashMap<String, Int>()

    init {
        GLES20.glAttachShader(id, bina(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(id, bina(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(id)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) Log.e("Adegan3D", "link: " + GLES20.glGetProgramInfoLog(id))
    }

    private fun bina(jenis: Int, kod: String): Int {
        val s = GLES20.glCreateShader(jenis)
        GLES20.glShaderSource(s, kod)
        GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) Log.e("Adegan3D", "shader: " + GLES20.glGetShaderInfoLog(s))
        return s
    }

    fun u(nama: String): Int = lok.getOrPut(nama) { GLES20.glGetUniformLocation(id, nama) }
    fun at(nama: String): Int = lok.getOrPut("@$nama") { GLES20.glGetAttribLocation(id, nama) }
    fun f(nama: String, v: Float) = GLES20.glUniform1f(u(nama), v)
    fun v3(nama: String, v: FloatArray) = GLES20.glUniform3f(u(nama), v[0], v[1], v[2])
    fun m(nama: String, v: FloatArray) = GLES20.glUniformMatrix4fv(u(nama), 1, false, v, 0)
}

// Panel yang boleh dibuka, ikut turutan
val PINTU_3D = listOf(Guna.PINTU_DKN, Guna.PINTU_DKR, Guna.PINTU_BKN, Guna.PINTU_BKR, Guna.BUT)

private class Jaring(val vb: Int, val ib: Int, val kira: Int)

// Tekstur yang boleh dilukis
private class Sasaran(val w: Int, val h: Int, dalam: Boolean) {
    private val id = IntArray(3)
    val fbo get() = id[0]
    val teks get() = id[1]
    val ok: Boolean

    init {
        GLES20.glGenFramebuffers(1, id, 0)
        GLES20.glGenTextures(1, id, 1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, teks)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        for (k in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_LINEAR)
        for (k in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, teks, 0)
        if (dalam) {
            GLES20.glGenRenderbuffers(1, id, 2)
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, id[2])
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, w, h)
            GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, id[2])
        }
        ok = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
    }

    fun ikat() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glViewport(0, 0, w, h)
    }

    fun buang() {
        GLES20.glDeleteFramebuffers(1, id, 0)
        GLES20.glDeleteTextures(1, id, 1)
        if (id[2] != 0) GLES20.glDeleteRenderbuffers(1, id, 2)
    }
}

private class Kotak(val x: Int, val y: Int, val w: Int, val h: Int)

private class Pelukis3D(
    private val ctx: Context, private val jadual: (Int) -> Unit, private val lapor: (Int, Boolean, Float) -> Unit
) : GLSurfaceView.Renderer {

    @Volatile var masa = 0L          // masa bingkai skrin (ms)
    @Volatile var kualiti = -1       // -1 = belum diukur
    @Volatile var laju60 = true
    @Volatile var uji = 0            // bilangan bingkai ujian GPU yang tinggal
    @Volatile var gpu = "GPU"
    private val jurang = FloatArray(24)
    private var iJurang = -4
    private var jumlah = 0f
    private var mulaLukis = 0L
    private var langkahLepas = 0
    private var lajuLicin = 0f

    @Volatile var laju = 0f
    @Volatile var brek = false
    @Volatile var suasana = Suasana.SENJA
    @Volatile var gambar: Bitmap? = null
    private var dimuat: Any? = null   // Bitmap pilihan sendiri, atau Suasana (foto dalam assets)
    private var nisbahGambar = 1f
    private var tekstur = 0
    @Volatile var lampu = false
    @Volatile var cat = floatArrayOf(0.78f, 0.80f, 0.84f)
    @Volatile var aksen = floatArrayOf(0.02f, 0.12f, 1f)

    @Volatile var bukaSasar = FloatArray(PINTU_3D.size)
    private val buka = FloatArray(PINTU_3D.size)
    private val adaBuka get() = buka.any { it > 0f }

    // semasa dan sasaran: yaw, pitch, jarak, ox, oy, parkir, jalur, senja, lampu
    private val kini = nilai(Pandangan.UTAMA)
    private var sasar = nilai(Pandangan.UTAMA)
    private var yawAsal = Pandangan.UTAMA.yaw
    private var masaSeret = -100000L
    private var off = 0f
    private var putar = 0f
    private var masaLepas = 0L
    private var lebar = 1
    private var tinggi = 1

    private val prog = HashMap<String, Prog>()
    private var jaring = emptyList<Jaring>()
    private var quadLatar = 0
    private var quadLantai = 0
    private var quadJalan = 0
    private var quadBayang = 0

    private val mP = FloatArray(16)
    private val mV = FloatArray(16)
    private val mVP = FloatArray(16)
    private val mInv = FloatArray(16)
    private val mM = FloatArray(16)
    private val mata = FloatArray(3)
    private val mPanel = FloatArray(16)

    private fun nilai(p: Pandangan) = floatArrayOf(p.yaw, p.pitch, p.jarak, p.ox, p.oy, p.parkir, p.jalur, p.senja, 0f)

    fun ke(p: Pandangan) {
        val b = nilai(p)
        // skrin sangat lebar (2400x896): kereta di halaman menu lebih besar dan di tengah ruang kosong
        val w = ((lebar.toFloat() / tinggi - 2.1f) / 0.8f).coerceIn(0f, 1f)
        if (p.ox < -0.5f) { b[3] += 0.24f * w; b[2] *= 1f - 0.2f * w }
        // pusing ikut arah paling dekat
        var d = (b[0] - kini[0]) % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        b[0] = kini[0] + d
        yawAsal = b[0]
        sasar = b
        masaSeret = -100000L
    }

    fun pusing(d: Float) {
        sasar[0] += d
        kini[0] += d
        masaSeret = SystemClock.uptimeMillis()
    }

    private fun aset(n: String) = ctx.assets.open("kereta/$n").use { it.readBytes() }
    private fun kod(n: String) = String(aset(n))

    private fun penimbal(jenis: Int, b: ByteBuffer, saiz: Int): Int {
        val id = IntArray(1)
        GLES20.glGenBuffers(1, id, 0)
        GLES20.glBindBuffer(jenis, id[0])
        GLES20.glBufferData(jenis, saiz, b, GLES20.GL_STATIC_DRAW)
        return id[0]
    }

    private fun quad(vararg v: Float): Int {
        val b = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder())
        b.asFloatBuffer().put(v)
        return penimbal(GLES20.GL_ARRAY_BUFFER, b, v.size * 4)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        dimuat = null   // konteks baru: tekstur lama hilang
        tekstur = 0
        // nombor lama tak sah lagi dalam konteks baru, jadi jangan dipadam
        latarKecil = null
        kasar = null
        gambarKereta.fill(null)
        gambarRoda = null
        kunci = null
        rosak = false
        val had = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, had, 0)
        maksimum = max(1024, had[0])
        prog.clear()
        gpu = GLES20.glGetString(GLES20.GL_RENDERER) ?: "GPU"
        // bina semua varian sekarang supaya tak tersekat semasa bertukar halaman
        for (v in listOf("JALAN", "STUDIO", "")) {
            program("objek", v)
            program("objek", "$v KANTA")
        }
        for (v in listOf("JALAN FOTO", "STUDIO", "")) program("lantai", v)
        for (v in listOf("JALAN FOTO", "JALAN GAMBAR", "STUDIO", "")) program("latar", v)

        val d = aset("m3.bin")
        val b = ByteBuffer.allocateDirect(d.size).order(ByteOrder.LITTLE_ENDIAN)
        b.put(d)
        b.position(0)
        jaring = List(b.int) {
            val nv = b.int * LANGKAH
            val ni = b.int
            val vb = penimbal(GLES20.GL_ARRAY_BUFFER, b, nv)
            b.position(b.position() + nv)
            val ib = penimbal(GLES20.GL_ELEMENT_ARRAY_BUFFER, b, ni * 2)
            b.position(b.position() + ni * 2)
            Jaring(vb, ib, ni)
        }
        quadUnit = quad(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)
        program("tampal", "")
        quadLatar = quad(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        quadLantai = quad(-300f, -300f, 300f, -300f, -300f, 300f, 300f, 300f)
        quadJalan = quad(-6.2f, -30f, 6.2f, -30f, -6.2f, 300f, 6.2f, 300f)
        quadBayang = quad(-4.6f, -7.6f, 4.6f, -7.6f, -4.6f, 7.6f, 4.6f, 7.6f)
        masaLepas = 0L
    }

    private fun program(nama: String, varian: String): Prog = prog.getOrPut("$nama $varian") {
        val t = varian.split(' ').filter { it.isNotEmpty() }.joinToString("") { "#define $it\n" }
        Prog(t + kod("$nama.vert"), if (nama == "tampal") kod("tampal.frag") else t + kod("umum.glsl") + kod("$nama.frag"))
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        lebar = max(1, width)
        tinggi = max(1, height)
        kunci = null
    }

    private fun atribut(p: Prog, nama: String, saiz: Int, langkah: Int, mula: Int, jenis: Int = GLES20.GL_FLOAT) {
        val l = p.at(nama)
        if (l < 0) return
        GLES20.glEnableVertexAttribArray(l)
        GLES20.glVertexAttribPointer(l, saiz, jenis, jenis != GLES20.GL_FLOAT, langkah, mula)
    }

    @Volatile private var siapDibaca: Pair<Any, Bitmap?>? = null
    private var sedangDibaca: Any? = null

    private fun baca(p: Any): Bitmap? = p as? Bitmap ?: aset("${(p as Suasana).name.lowercase()}.jpg").let { BitmapFactory.decodeByteArray(it, 0, it.size) }

    private fun muatGambar() {
        val pilih: Any = gambar ?: suasana
        if (pilih === dimuat) return
        if (dimuat == null || pilih is Bitmap) return muat(pilih, baca(pilih))
        // tukar suasana: baca foto di utas lain, gambar lama kekal sampai siap
        val s = siapDibaca
        if (s != null && s.first === pilih) {
            siapDibaca = null
            sedangDibaca = null
            muat(pilih, s.second)
        } else if (sedangDibaca !== pilih) {
            sedangDibaca = pilih
            thread {
                siapDibaca = pilih to baca(pilih)
                jadual(1)
            }
        }
    }

    private fun muat(pilih: Any, g: Bitmap?) {
        if (tekstur != 0) GLES20.glDeleteTextures(1, intArrayOf(tekstur), 0)
        tekstur = 0
        dimuat = pilih
        if (g == null) return
        nisbahGambar = g.width.toFloat() / g.height
        // GLES2: mipmap hanya untuk saiz kuasa dua. Jauh lebih ringan bila foto dikecilkan pada skrin.
        val mip = g.width and (g.width - 1) == 0 && g.height and (g.height - 1) == 0
        val id = IntArray(1)
        GLES20.glGenTextures(1, id, 0)
        tekstur = id[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tekstur)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, if (mip) GLES20.GL_LINEAR_MIPMAP_NEAREST else GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        for (k in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, g, 0)
        if (mip) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        if (g !== pilih) g.recycle()
    }

    // Jarak sebenar antara bingkai semasa bergerak. Kalau GPU tak sempat, turunkan kadar atau resolusi.
    private fun ukur(kini: Long, setiap: Int) {
        val ms = (kini - mulaLukis).toFloat()
        mulaLukis = kini
        if (langkahLepas != setiap || ms > 2000) { iJurang = -4; jumlah = 0f; langkahLepas = setiap; return }
        if (iJurang < 0) { iJurang++; return }
        jurang[iJurang++] = ms
        jumlah += ms
        // GPU sangat perlahan: jangan tunggu lama untuk bertindak
        if (iJurang < jurang.size && (iJurang < 6 || jumlah < 900f)) return
        val t = jurang.copyOf(iJurang).also { it.sort() }[iJurang / 2]
        iJurang = -4
        jumlah = 0f
        var k = tahap()
        var l = laju60
        if (setiap == 1) {
            if (t > 20.5f && l) l = false
            if (t > 80f) k = TERENDAH else if (t > 26f && k < TERENDAH - 1 || t > 42f && k < TERENDAH) k++
        } else if (t > 80f) k = TERENDAH else if (t > 40f && k < TERENDAH) k++
        if (k != kualiti || l != laju60 || uji > 0) {
            laju60 = l
            lapor(k, l, t)
        }
    }

    private fun umum(p: Prog) {
        GLES20.glUseProgram(p.id)
        p.v3("uEye", mata)
        p.f("uSenja", kini[7])
        p.v3("uAksen", aksen)
        GLES20.glUniform3fv(p.u("uS"), suasana.warna.size / 3, suasana.warna, 0)
        p.f("uLampu", kini[8])
        GLES20.glUniform3f(p.u("uAtas"), 0.055f, 0.075f, 0.095f)
        GLES20.glUniform3f(p.u("uBawah"), 0.105f, 0.145f, 0.235f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val sekarang = SystemClock.uptimeMillis()
        val denyut = max(masa, masaLepas)
        val dt = if (masaLepas == 0L) 0.016f else (min(100L, denyut - masaLepas)) / 1000f
        masaLepas = denyut

        // GPS beri laju sekali-sekala: licinkan supaya jalan tak tersentak
        lajuLicin += (laju - lajuLicin) * (1f - exp(-dt * 2.5f))
        if (laju == 0f && lajuLicin < 1f) lajuLicin = 0f
        val v = lajuLicin / 3.6f
        off = (off + v * dt) % 720f
        putar = (putar + Roda.putaran(v, dt)) % (2f * Math.PI.toFloat())
        val dilepas = sekarang - masaSeret > 6000L
        if (dilepas) sasar[0] = yawAsal
        sasar[8] = if (lampu) 1f else 0f
        var gerak = v > 0.3f || laju > 1f
        var cepat = !dilepas && sekarang - masaSeret < 700L
        val k = 1f - exp(-dt * 5f)
        for (i in kini.indices) {
            val b = sasar[i] - kini[i]
            if (abs(b) > 0.002f) {
                kini[i] += b * k
                cepat = true
            } else kini[i] = sasar[i]
        }

        val bs = bukaSasar
        for (i in buka.indices) if (buka[i] != bs[i]) {      // pintu ambil 0.7 saat
            buka[i] = if (buka[i] < bs[i]) min(bs[i], buka[i] + dt / 0.7f) else max(bs[i], buka[i] - dt / 0.7f)
            cepat = true
        }

        // skrin lebar: kereta kekal di tempat yang sama secara nisbah
        val asp = lebar.toFloat() / tinggi
        Matrix.perspectiveM(mP, 0, 26f, asp, 2f, 600f)
        mP[8] = -kini[3]
        mP[9] = -kini[4]
        val yr = Math.toRadians(kini[0].toDouble()).toFloat()
        val pr = Math.toRadians(kini[1].toDouble()).toFloat()
        mata[0] = kini[2] * sin(yr) * cos(pr)
        mata[1] = 0.7f + kini[2] * sin(pr)
        mata[2] = kini[2] * cos(yr) * cos(pr)
        Matrix.setLookAtM(mV, 0, mata[0], mata[1], mata[2], 0f, 0.7f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(mVP, 0, mP, 0, mV, 0)
        Matrix.invertM(mInv, 0, mVP, 0)

        muatGambar()
        val sendiri = dimuat is Bitmap
        val foto = !sendiri && tekstur != 0
        val jalan = kini[7] == 1f
        val studio = kini[7] == 0f
        val v3d = if (jalan) "JALAN" else if (studio) "STUDIO" else ""

        // 1. Jalan dan latar, pada resolusi yang GPU larat
        val sk = skala()
        val kecil = if (sk < 1f && !rosak) latarKecil((lebar * sk).toInt(), (tinggi * sk).toInt()) else null
        if (kecil != null) kecil.ikat() else skrin()
        lukisLebar = kecil?.w ?: lebar
        lukisTinggi = kecil?.h ?: tinggi
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        // Paparan tetap: dari depan ke belakang tanpa lut sinar, jadi setiap piksel dikira sekali sahaja.
        // Semasa peralihan atau dengan gambar sendiri: cara biasa, latar dahulu.
        if (jalan && foto || studio) {
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glDepthFunc(GLES20.GL_LEQUAL)
            lantai(if (jalan) "JALAN FOTO" else "STUDIO", if (jalan) quadJalan else quadLantai, foto, sendiri)
            latar(if (jalan) "JALAN FOTO" else "STUDIO", foto, sendiri, asp)
        } else {
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            latar(if (jalan && sendiri) "JALAN GAMBAR" else "", foto, sendiri, asp)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE)
            lantai("", if (jalan && sendiri) quadBayang else quadLantai, foto, sendiri)
            GLES20.glDisable(GLES20.GL_BLEND)
        }
        if (kecil != null) {
            skrin()
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            tampal(kecil.teks, 0f, 0f, 1f, 1f, 0f, 0f, 1f, 1f, 1f)
        }

        // 2. Kereta, sentiasa pada resolusi skrin
        val masak = kereta(v3d, !cepat, v)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)

        if (cepat || gerak || uji > 0 || masak) {
            // sentuhan dan peralihan 60 bingkai; memandu 60 kalau GPU sempat, kalau tidak 30 yang rata
            val setiap = if (cepat || uji > 0 || masak || laju60) 1 else 2
            if (masak) {            // bingkai yang menyimpan gambar kereta lebih berat: jangan diukur
                iJurang = -4
                jumlah = 0f
                mulaLukis = sekarang
            } else {
                ukur(sekarang, setiap)
                if (uji > 0) uji--
            }
            jadual(setiap)
        } else {
            masaLepas = 0L
            iJurang = -4
            jumlah = 0f
            langkahLepas = 0
            // diseret: pulang ke sudut asal selepas 6 saat
            if (!dilepas) jadual(30)
        }
    }

    // ===== Gambar kereta yang disimpan =====

    private var quadUnit = 0
    private var maksimum = 2048
    private var rosak = false                       // GPU tak boleh melukis ke tekstur: lukis terus ke skrin
    private var latarKecil: Sasaran? = null
    private var kasar: Sasaran? = null              // tempat melukis 2x sebelum dikecilkan
    private val gambarKereta = arrayOfNulls<Sasaran>(2)     // tanpa brek, dengan brek
    private val siapKereta = BooleanArray(2)
    private var gambarRoda: Sasaran? = null
    private var fasaSiap = 0
    private var kunci: FloatArray? = null
    private var kotak: Kotak? = null
    private var roda = emptyList<Kotak>()
    private var lukisLebar = 1
    private var lukisTinggi = 1
    private val mKereta = FloatArray(16)
    private val mPotong = FloatArray(16)
    private val mDekat = FloatArray(16)
    private val mSementara = FloatArray(16)

    private fun tahap() = if (kualiti >= 0) kualiti else if (tinggi > 800) 1 else 0

    // Bahagian resolusi skrin untuk jalan dan latar
    fun skala(): Float = if (tinggi > 800) (if (tahap() == 0) 1f else 720f / tinggi * TINGGI[tahap()]) else RENDAH[tahap()]

    private fun skrin() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, lebar, tinggi)
    }

    private fun sasaran(lama: Sasaran?, w: Int, h: Int, dalam: Boolean): Sasaran? {
        if (lama != null && lama.w == w && lama.h == h) return lama
        lama?.buang()
        val b = Sasaran(w, h, dalam)
        if (b.ok) return b
        Log.e("Adegan3D", "framebuffer ${w}x$h gagal")
        b.buang()
        rosak = true
        return null
    }

    private fun latarKecil(w: Int, h: Int): Sasaran? { latarKecil = sasaran(latarKecil, w, h, true); return latarKecil }

    // Kotak pada skrin (piksel) yang meliputi kotak dalam dunia
    private fun unjur(x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float): Kotak? {
        var a = 1f; var b = 1f; var c = -1f; var d = -1f
        for (i in 0 until 8) {
            val x = if (i and 1 == 0) x0 else x1
            val y = if (i and 2 == 0) y0 else y1
            val z = if (i and 4 == 0) z0 else z1
            val w = mVP[3] * x + mVP[7] * y + mVP[11] * z + mVP[15]
            if (w < 0.5f) return null
            val px = (mVP[0] * x + mVP[4] * y + mVP[8] * z + mVP[12]) / w
            val py = (mVP[1] * x + mVP[5] * y + mVP[9] * z + mVP[13]) / w
            a = min(a, px); b = min(b, py); c = max(c, px); d = max(d, py)
        }
        val kx = max(0, ((a + 1f) / 2f * lebar).toInt() - 2)
        val ky = max(0, ((b + 1f) / 2f * tinggi).toInt() - 2)
        val w = min(lebar, ((c + 1f) / 2f * lebar).toInt() + 3) - kx
        val h = min(tinggi, ((d + 1f) / 2f * tinggi).toInt() + 3) - ky
        return if (w < 2 || h < 2) null else Kotak(kx, ky, w, h)
    }

    // Tampal sebahagian tekstur (0..1) ke kotak (0..1) pada sasaran semasa
    private fun tampal(teks: Int, x: Float, y: Float, w: Float, h: Float, u: Float, v: Float, uw: Float, vh: Float, a: Float) {
        val p = program("tampal", "")
        GLES20.glUseProgram(p.id)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, teks)
        GLES20.glUniform1i(p.u("uTeks"), 0)
        GLES20.glUniform4f(p.u("uK"), x, y, w, h)
        GLES20.glUniform4f(p.u("uT"), u, v, uw, vh)
        p.f("uA", a)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadUnit)
        atribut(p, "aP", 2, 0, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    // Lukis kereta dalam kotak k ke tekstur kasar pada gandaan g. Pulangkan bahagian tekstur yang dipakai.
    private fun lukisKasar(v3d: String, k: Kotak, g: Float, brekNyala: Boolean, sudut: Float, bahagian: List<Kotak>? = null): FloatArray? {
        val gg = min(g, min(maksimum / k.w.toFloat(), maksimum / k.h.toFloat()))
        val w = max(1, (k.w * gg).toInt())
        val h = max(1, (k.h * gg).toInt())
        val lama = kasar
        kasar = if (lama != null && lama.w >= w && lama.h >= h) lama else sasaran(lama, max(w, lama?.w ?: 0), max(h, lama?.h ?: 0), true)
        val t = kasar ?: return null
        t.ikat()
        GLES20.glViewport(0, 0, w, h)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        // potong unjuran supaya kotak memenuhi tekstur; jarak dekat dan jauh dirapatkan untuk ketepatan kedalaman
        Matrix.perspectiveM(mDekat, 0, 26f, lebar.toFloat() / tinggi, max(1f, kini[2] - 3.8f), kini[2] + 4f)
        mDekat[8] = mP[8]
        mDekat[9] = mP[9]
        val sx = k.w.toFloat() / lebar
        val sy = k.h.toFloat() / tinggi
        Matrix.setIdentityM(mPotong, 0)
        mPotong[0] = 1f / sx
        mPotong[5] = 1f / sy
        mPotong[12] = -((2f * k.x + k.w) / lebar - 1f) / sx
        mPotong[13] = -((2f * k.y + k.h) / tinggi - 1f) / sy
        Matrix.multiplyMM(mSementara, 0, mPotong, 0, mDekat, 0)
        Matrix.multiplyMM(mKereta, 0, mSementara, 0, mV, 0)
        if (bahagian != null) {
            val x0 = bahagian.minOf { it.x } - k.x
            val y0 = bahagian.minOf { it.y } - k.y
            val x1 = bahagian.maxOf { it.x + it.w } - k.x
            val y1 = bahagian.maxOf { it.y + it.h } - k.y
            GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
            GLES20.glScissor((x0 * gg).toInt() - 2, (y0 * gg).toInt() - 2, ((x1 - x0) * gg).toInt() + 4, ((y1 - y0) * gg).toInt() + 4)
        }
        badanPenuh(v3d, brekNyala, sudut)
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
        return floatArrayOf(w.toFloat() / t.w, h.toFloat() / t.h)
    }

    private fun badanPenuh(v3d: String, brekNyala: Boolean, sudut: Float) {
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        badan(v3d, brekNyala, sudut)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        sediaObjek(program("objek", "$v3d KANTA"), brekNyala)
        for (sisi in SISI) {
            objek(2, sisi, 0f, 0f, 0f)
            panel(8, sisi, 4)
        }
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
    }

    // Kotak yang meliputi kereta bersama pintu yang terbuka
    private fun kotakKereta(): Kotak? {
        val kanan = if (buka[0] > 0f || buka[2] > 0f) 1.95f else 1.1f
        val kiri = if (buka[1] > 0f || buka[3] > 0f) 1.95f else 1.1f
        return unjur(-kanan, kiri, 0f, if (buka[4] > 0f) 1.75f else 1.52f, -2.42f, 2.22f)
    }

    // Pulangkan true selagi ada gambar yang belum siap disimpan
    private fun kereta(v3d: String, tetap: Boolean, v: Float): Boolean {
        if (rosak) return keretaTerus(v3d)
        if (!tetap) {           // kamera bergerak: lukis terus setiap bingkai
            kunci = null
            val k = kotakKereta() ?: return false
            val b = lukisKasar(v3d, k, GERAK[tahap()], brek, putar) ?: return keretaTerus(v3d)
            skrin()
            campur(true)
            letak(kasar!!.teks, k, 0f, 0f, b[0], b[1], 1f)
            campur(false)
            return false
        }
        val baru = kini + cat + aksen + buka + floatArrayOf(suasana.ordinal.toFloat(), lebar.toFloat(), tinggi.toFloat())
        if (kunci?.contentEquals(baru) != true) {
            kunci = baru
            siapKereta.fill(false)
            fasaSiap = 0
            kotak = kotakKereta()
            roda = SISI.flatMap { s -> floatArrayOf(RODA_Z, -RODA_Z).map { z -> unjur(s * RODA_X - 0.115f, s * RODA_X + 0.115f, 0f, 0.665f, z - 0.33f, z + 0.33f) } }.filterNotNull()
        }
        val k = kotak ?: return false
        val b = if (brek) 1 else 0
        var masak = true
        if (!siapKereta[b]) simpanKereta(v3d, k, b)
        else if (!siapKereta[1 - b]) simpanKereta(v3d, k, 1 - b)
        else if (fasaSiap < FASA && roda.isNotEmpty()) simpanRoda(v3d, k)
        else masak = false
        if (rosak) return keretaTerus(v3d)

        skrin()
        campur(true)
        letak(gambarKereta[b]!!.teks, k, 0f, 0f, 1f, 1f, 1f)
        if (fasaSiap == FASA) {
            val f = (putar / SELANG * FASA).roundToInt()
            // makin laju makin kabur; sedikit jejari kekal supaya nampak berputar
            val jelas = Roda.jelas(v)
            if (jelas < 1f) letakRoda(FASA, 1f)
            letakRoda(f % FASA, jelas)
        }
        campur(false)
        return masak
    }

    private fun keretaTerus(v3d: String): Boolean {
        skrin()
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        mVP.copyInto(mKereta)
        badanPenuh(v3d, brek, putar)
        return false
    }

    private fun campur(hidup: Boolean) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        if (hidup) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE)
        } else GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun letak(teks: Int, k: Kotak, u: Float, v: Float, uw: Float, vh: Float, a: Float) =
        tampal(teks, k.x.toFloat() / lebar, k.y.toFloat() / tinggi, k.w.toFloat() / lebar, k.h.toFloat() / tinggi, u, v, uw, vh, a)

    private fun simpanKereta(v3d: String, k: Kotak, b: Int) {
        val u = lukisKasar(v3d, k, 2f, b == 1, 0f) ?: return
        val t = sasaran(gambarKereta[b], k.w, k.h, false)
        gambarKereta[b] = t
        if (t == null) return
        t.ikat()
        tampal(kasar!!.teks, 0f, 0f, 1f, 1f, 0f, 0f, u[0], u[1], 1f)
        siapKereta[b] = true
    }

    // Semua roda untuk satu kedudukan: ke petaknya sendiri, dan diratakan ke petak kabur
    private fun simpanRoda(v3d: String, k: Kotak) {
        val lw = roda.sumOf { it.w }
        val lh = roda.maxOf { it.h }
        if (lw * LAJUR > maksimum || lh * BARIS > maksimum) { roda = emptyList(); return }
        // turutan berselang (bit terbalik) supaya purata 8-bit kekal rata
        val petak = Integer.reverse(fasaSiap) ushr 28
        val u = lukisKasar(v3d, k, 2f, false, petak * SELANG / FASA, roda) ?: return
        val t = sasaran(gambarRoda, lw * LAJUR, lh * BARIS, false)
        gambarRoda = t
        if (t == null) return
        t.ikat()
        for (p in intArrayOf(petak, FASA)) {
            if (p == FASA && fasaSiap > 0) {
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendColor(0f, 0f, 0f, 1f / (fasaSiap + 1))
                GLES20.glBlendFunc(GLES20.GL_CONSTANT_ALPHA, GLES20.GL_ONE_MINUS_CONSTANT_ALPHA)
            }
            var x = p % LAJUR * lw
            val y = p / LAJUR * lh
            for (r in roda) {
                tampal(kasar!!.teks, x.toFloat() / t.w, y.toFloat() / t.h, r.w.toFloat() / t.w, r.h.toFloat() / t.h,
                    (r.x - k.x) * u[0] / k.w, (r.y - k.y) * u[1] / k.h, r.w * u[0] / k.w, r.h * u[1] / k.h, 1f)
                x += r.w
            }
        }
        GLES20.glDisable(GLES20.GL_BLEND)
        fasaSiap++
    }

    private fun letakRoda(f: Int, a: Float) {
        val t = gambarRoda ?: return
        val lh = roda.maxOf { it.h }
        var x = f % LAJUR * (t.w / LAJUR)
        val y = f / LAJUR * lh
        for (r in roda) {
            letak(t.teks, r, x.toFloat() / t.w, y.toFloat() / t.h, r.w.toFloat() / t.w, r.h.toFloat() / t.h, a)
            x += r.w
        }
    }

    private fun latar(varian: String, foto: Boolean, sendiri: Boolean, asp: Float) {
        val p = program("latar", varian)
        umum(p)
        p.f("uFoto", if (foto) 1f else 0f)
        p.f("uOff", off)
        p.f("uZum", max(1f, asp / 2.05f))
        p.f("uMalam", if (suasana.malam) 1f else 0f)
        p.f("uGambar", if (sendiri) 1f else 0f)
        if (tekstur != 0) {
            // penuhkan skrin tanpa meregang gambar
            val a = nisbahGambar
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tekstur)
            GLES20.glUniform1i(p.u("uTeks"), 0)
            GLES20.glUniform2f(p.u("uPotong"), min(1f, asp / a), min(1f, a / asp))
        }
        p.m("uInv", mInv)
        p.v3("uMata", mata)     // nama lain dari uEye: GPU lama tak benarkan ketepatan berbeza untuk nama sama
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadLatar)
        atribut(p, "aP", 2, 0, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun lantai(varian: String, quad: Int, foto: Boolean, sendiri: Boolean) {
        val p = program("lantai", varian)
        umum(p)
        p.f("uGambar", if (sendiri) 1f else 0f)
        p.f("uFoto", if (foto) 1f else 0f)
        p.m("uVP", mVP)
        p.f("uParkir", kini[5])
        p.f("uJalur", kini[6])
        p.f("uOff", off)
        GLES20.glUniform2f(p.u("uSkrin"), lukisLebar.toFloat(), lukisTinggi.toFloat())
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad)
        atribut(p, "aP", 2, 0, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun sediaObjek(p: Prog, brekNyala: Boolean) {
        pObjek = p
        umum(p)
        p.m("uVP", mKereta)
        p.v3("uCat", cat)
        p.f("uBrek", if (brekNyala) 1f else 0f)
    }

    private lateinit var pObjek: Prog

    // jaring: 0 badan (separuh, dicermin), 1 roda, 2 kanta lampu (separuh), 3 plat dan pengelap, 4 bahagian kecil (separuh),
    // 5 pintu depan, 6 pintu belakang, 7 but, 8 kanta but (semua separuh), 9 plat dan lencana but, 10 kabin (separuh)
    private fun badan(varian: String, brekNyala: Boolean, sudut: Float) {
        sediaObjek(program("objek", varian), brekNyala)
        for (sisi in SISI) {
            objek(0, sisi, 0f, 0f, 0f)
            objek(4, sisi, 0f, 0f, 0f)
            objek(1, sisi, sisi * RODA_X, TENGAH, RODA_Z, sudut)
            objek(1, sisi, sisi * RODA_X, TENGAH, -RODA_Z, sudut)
        }
        objek(3, 1f, 0f, 0f, 0f)
        for (sisi in SISI) {
            val kiri = if (sisi > 0f) 1 else 0
            panel(5, sisi, kiri)
            panel(6, sisi, 2 + kiri)
            panel(7, sisi, 4)
            if (adaBuka) objek(10, sisi, 0f, 0f, 0f)     // kabin tak nampak bila semua tertutup: kaca gelap
        }
        panel(9, 1f, 4)
    }

    // Panel yang berpusing pada engselnya; b = indeks dalam buka
    private fun panel(i: Int, sisi: Float, b: Int) {
        val t = buka[b].let { it * it * (3f - 2f * it) }
        Matrix.setIdentityM(mM, 0)
        Matrix.scaleM(mM, 0, sisi, 1f, 1f)
        if (t > 0f) {
            val y = if (b == 4) 0.93f else 0f
            val x = if (b == 4) 0f else 0.80f
            val z = if (b == 4) -1.80f else if (b < 2) 0.735f else -0.265f
            Matrix.translateM(mM, 0, x, y, z)
            Matrix.setIdentityM(mSementara, 0)
            if (b == 4) Matrix.rotateM(mSementara, 0, 74.5f * t, 1f, 0f, 0f) else Matrix.rotateM(mSementara, 0, -60.2f * t, 0f, 1f, 0f)
            Matrix.multiplyMM(mPanel, 0, mM, 0, mSementara, 0)
            Matrix.translateM(mPanel, 0, -x, -y, -z)
            mPanel.copyInto(mM)
        }
        lukisJaring(i)
    }

    private fun objek(i: Int, sisi: Float, x: Float, y: Float, z: Float, pusing: Float = 0f) {
        Matrix.setIdentityM(mM, 0)
        mM[0] = sisi
        mM[12] = x
        mM[13] = y
        mM[14] = z
        if (pusing != 0f) {
            mM[5] = cos(pusing)
            mM[6] = sin(pusing)
            mM[9] = -sin(pusing)
            mM[10] = cos(pusing)
        }
        lukisJaring(i)
    }

    private fun lukisJaring(i: Int) {
        val j = jaring[i]
        pObjek.m("uM", mM)
        pObjek.f("uRoda", if (i == 1) 1f else 0f)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, j.vb)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, j.ib)
        atribut(pObjek, "aP", 3, LANGKAH, 0)
        atribut(pObjek, "aN", 3, LANGKAH, 12, GLES20.GL_BYTE)
        atribut(pObjek, "aW", 4, LANGKAH, 16, GLES20.GL_UNSIGNED_BYTE)
        atribut(pObjek, "aB", 4, LANGKAH, 20, GLES20.GL_UNSIGNED_BYTE)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, j.kira, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    private companion object {
        const val LANGKAH = 24
        val SISI = floatArrayOf(1f, -1f)
        const val TENGAH = 0.325f                               // tinggi hab roda 19 inci
        const val RODA_X = 0.772f                               // tengah roda dari garis tengah kereta
        const val RODA_Z = 1.406f                               // separuh jarak antara gandar
        const val FASA = 16                                     // kedudukan roda yang disimpan
        const val SELANG = Roda.SELANG
        const val LAJUR = 5                                     // petak dalam tekstur roda: 5 x 4, petak FASA = kabur
        const val BARIS = 4
        const val TERENDAH = 4
        val TINGGI = floatArrayOf(1f, 1f, 0.85f, 0.72f, 0.6f)    // skrin tinggi: gandaan 720 baris
        val RENDAH = floatArrayOf(1f, 0.85f, 0.75f, 0.67f, 0.6f)
        val GERAK = floatArrayOf(1.5f, 1.25f, 1f, 1f, 0.8f)   // ketajaman kereta semasa kamera bergerak
    }
}
