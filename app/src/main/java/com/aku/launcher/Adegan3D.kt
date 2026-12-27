package com.aku.launcher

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
import kotlin.math.sin

// Kedudukan kamera dan suasana untuk setiap halaman
class Pandangan(
    val yaw: Float, val pitch: Float, val jarak: Float, val ox: Float, val oy: Float,
    val parkir: Float = 0f, val jalur: Float = 0f, val senja: Float = 0f
) {
    companion object {
        val UTAMA = Pandangan(158f, 3.2f, 11.5f, 0.30f, -0.06f, senja = 1f)
        val KAWALAN = Pandangan(140f, 28f, 11.5f, -0.18f, 0.06f, parkir = 1f)
        val KENDERAAN = Pandangan(33f, 9f, 11.3f, -0.65f, 0.02f)
        val MEMANDU = Pandangan(33f, 9f, 11.3f, -0.65f, 0.02f, jalur = 1f)
        val RUPA = Pandangan(158f, 3.2f, 11.5f, -0.62f, -0.06f, senja = 1f)
        val LAMPU = Pandangan(24f, 7f, 11.3f, -0.65f, 0.02f)
        val TRIP = Pandangan(148f, 16f, 12.5f, -0.66f, 0.02f, jalur = 0.6f)
    }
}

// Honda Jazz 3D (OpenGL ES 2.0). Model, tekstur dan shader dalam assets/kereta (dijana oleh tools/jazz).
// Lukis hanya bila ada perubahan supaya unit tak panas. Kualiti dilaraskan sendiri ikut kekuatan GPU player.
class Adegan3D(ctx: Context) : GLSurfaceView(ctx), Choreographer.FrameCallback {

    private val simpan = ctx.simpan()
    private val pelukis = Pelukis3D(ctx, { n -> post { jadual(n) } }) { k, laju60, ms -> post { ukuran(k, laju60, ms) } }
    private var kira = 0
    private var berjalan = false

    init {
        setEGLContextClientVersion(2)
        pelukis.kualiti = simpan.getInt("k3d", 0)
        pelukis.laju60 = simpan.getBoolean("k3d_60", true)
        setEGLConfigChooser(PemilihConfig(pelukis.kualiti < SKALA.size - 1))
        preserveEGLContextOnPause = true
        setRenderer(pelukis)
        renderMode = RENDERMODE_WHEN_DIRTY
        // kali pertama: ukur GPU selepas app siap dimuat, supaya dah lancar sebelum mula memandu
        if (!simpan.contains("k3d")) postDelayed({ pelukis.uji = 90; requestRender() }, 5000)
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

    private var lebarAsal = 0
    private var tinggiAsal = 0

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        lebarAsal = w
        tinggiAsal = h
        saiz()
    }

    // Lukis pada resolusi lebih rendah, skrin yang besarkan (percuma, dibuat oleh pemapar)
    private fun saiz() {
        if (lebarAsal < 8 || tinggiAsal < 8) return
        val s = min(1f, 720f / tinggiAsal) * SKALA[pelukis.kualiti]
        if (s >= 0.999f) holder.setSizeFromLayout()
        else holder.setFixedSize((lebarAsal * s).toInt() / 2 * 2, (tinggiAsal * s).toInt() / 2 * 2)
    }

    private fun ukuran(k: Int, laju60: Boolean, ms: Float) {
        val tukar = k != pelukis.kualiti
        pelukis.kualiti = k
        simpan.edit().putInt("k3d", k).putBoolean("k3d_60", laju60).putFloat("k3d_ms", ms).apply()
        Log.i("Adegan3D", "kualiti $k, 60=$laju60, $ms ms, ${pelukis.gpu}")
        if (tukar) saiz()
    }

    // Untuk halaman System: apa GPU player dan berapa lancar
    fun maklumat() = "${pelukis.gpu}  ·  ${lebarAsal}x$tinggiAsal  ·  ${(SKALA[pelukis.kualiti] * 100).toInt()}%  ·  " +
        simpan.getFloat("k3d_ms", 0f).let { if (it > 0) "${(1000 / it).toInt()} fps" else "- fps" }

    private companion object {
        val SKALA = floatArrayOf(1f, 0.8f, 0.65f, 0.5f)
    }

    fun kemaskini(laju: Float, brek: Boolean, lampu: Boolean) {
        if (pelukis.laju == laju && pelukis.brek == brek && pelukis.lampu == lampu) return
        pelukis.laju = laju
        pelukis.brek = brek
        pelukis.lampu = lampu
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

// Cuba MSAA 4x dulu supaya tepi kereta licin. Kalau tak ada, guna biasa.
private class PemilihConfig(private val halus: Boolean) : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val cubaan = arrayOf(
            intArrayOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 24, EGL10.EGL_RENDERABLE_TYPE, 4,
                EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, 4, EGL10.EGL_NONE
            ),
            intArrayOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, 4,
                EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, 4, EGL10.EGL_NONE
            ),
            intArrayOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_NONE
            ),
            intArrayOf(EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_NONE)
        )
        for (a in if (halus) cubaan.toList() else cubaan.drop(2)) {
            val bil = IntArray(1)
            val hasil = arrayOfNulls<EGLConfig>(1)
            if (egl.eglChooseConfig(display, a, hasil, 1, bil) && bil[0] > 0) {
                val k = hasil[0]
                if (k != null) return k
            }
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

private class Jaring(val vb: Int, val ib: Int, val kira: Int)

private class Pelukis3D(
    private val ctx: Context, private val jadual: (Int) -> Unit, private val lapor: (Int, Boolean, Float) -> Unit
) : GLSurfaceView.Renderer {

    @Volatile var masa = 0L          // masa bingkai skrin (ms)
    @Volatile var kualiti = 0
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

    private fun nilai(p: Pandangan) = floatArrayOf(p.yaw, p.pitch, p.jarak, p.ox, p.oy, p.parkir, p.jalur, p.senja, 0f)

    fun ke(p: Pandangan) {
        val b = nilai(p)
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
        prog.clear()
        gpu = GLES20.glGetString(GLES20.GL_RENDERER) ?: "GPU"
        // bina semua varian sekarang supaya tak tersekat semasa bertukar halaman
        for (v in listOf("JALAN", "STUDIO", "")) {
            program("objek", v)
            program("objek", "$v KANTA")
        }
        for (v in listOf("JALAN FOTO", "STUDIO", "")) program("lantai", v)
        for (v in listOf("JALAN FOTO", "JALAN GAMBAR", "STUDIO", "")) program("latar", v)

        val d = aset("jazz.bin")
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
        quadLatar = quad(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        quadLantai = quad(-300f, -300f, 300f, -300f, -300f, 300f, 300f, 300f)
        quadJalan = quad(-6.2f, -30f, 6.2f, -30f, -6.2f, 300f, 6.2f, 300f)
        quadBayang = quad(-4.6f, -7.6f, 4.6f, -7.6f, -4.6f, 7.6f, 4.6f, 7.6f)
        masaLepas = 0L
    }

    private fun program(nama: String, varian: String): Prog = prog.getOrPut("$nama $varian") {
        val t = varian.split(' ').filter { it.isNotEmpty() }.joinToString("") { "#define $it\n" }
        Prog(t + kod("$nama.vert"), t + kod("umum.glsl") + kod("$nama.frag"))
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        lebar = max(1, width)
        tinggi = max(1, height)
        GLES20.glViewport(0, 0, lebar, tinggi)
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
        var k = kualiti
        var l = laju60
        if (setiap == 1) {
            if (t > 20.5f && l) l = false
            if (t > 80f) k = 3 else if (t > 26f && k < 2 || t > 42f && k < 3) k++
        } else if (t > 80f) k = 3 else if (t > 40f && k < 3) k++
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
        putar = (putar + v / 0.305f * dt) % (2f * Math.PI.toFloat())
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

        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        muatGambar()
        val sendiri = dimuat is Bitmap
        val foto = !sendiri && tekstur != 0
        val jalan = kini[7] == 1f
        val studio = kini[7] == 0f
        val v3d = if (jalan) "JALAN" else if (studio) "STUDIO" else ""

        // Paparan tetap: dari depan ke belakang tanpa lut sinar, jadi setiap piksel dikira sekali sahaja.
        // Semasa peralihan atau dengan gambar sendiri: cara biasa, latar dahulu.
        val sekali = jalan && foto || studio
        if (sekali) {
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glDepthFunc(GLES20.GL_LEQUAL)
            badan(v3d)
            lantai(if (jalan) "JALAN FOTO" else "STUDIO", if (jalan) quadJalan else quadLantai, foto, sendiri)
            latar(if (jalan) "JALAN FOTO" else "STUDIO", foto, sendiri, asp)
        } else {
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            latar(if (jalan && sendiri) "JALAN GAMBAR" else "", foto, sendiri, asp)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE)
            lantai("", if (jalan && sendiri) quadBayang else quadLantai, foto, sendiri)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            badan(v3d)
        }
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE)
        sediaObjek(program("objek", "$v3d KANTA"))
        for (sisi in SISI) objek(2, sisi, 0f, 0f, 0f)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)

        if (cepat || gerak || uji > 0) {
            // sentuhan dan peralihan 60 bingkai; memandu 60 kalau GPU sempat, kalau tidak 30 yang rata
            val setiap = if (cepat || uji > 0 || laju60) 1 else 2
            ukur(sekarang, setiap)
            if (uji > 0) uji--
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

    private fun latar(varian: String, foto: Boolean, sendiri: Boolean, asp: Float) {
        val p = program("latar", varian)
        umum(p)
        p.f("uFoto", if (foto) 1f else 0f)
        p.f("uOff", off)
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
        GLES20.glUniform2f(p.u("uSkrin"), lebar.toFloat(), tinggi.toFloat())
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad)
        atribut(p, "aP", 2, 0, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun sediaObjek(p: Prog) {
        pObjek = p
        umum(p)
        p.m("uVP", mVP)
        p.v3("uCat", cat)
        p.f("uBrek", if (brek) 1f else 0f)
    }

    private lateinit var pObjek: Prog

    // jaring: 0 badan (separuh, dicermin), 1 roda, 2 kanta lampu (separuh), 3 plat dan pengelap, 4 bahagian kecil (separuh)
    private fun badan(varian: String) {
        sediaObjek(program("objek", varian))
        for (sisi in SISI) {
            objek(0, sisi, 0f, 0f, 0f)
            objek(4, sisi, 0f, 0f, 0f)
            objek(1, sisi, sisi * 0.728f, 0.305f, 1.265f, putar)
            objek(1, sisi, sisi * 0.728f, 0.305f, -1.265f, putar)
        }
        objek(3, 1f, 0f, 0f, 0f)
    }

    private fun objek(i: Int, sisi: Float, x: Float, y: Float, z: Float, pusing: Float = 0f) {
        val j = jaring[i]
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
        pObjek.m("uM", mM)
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
    }
}
