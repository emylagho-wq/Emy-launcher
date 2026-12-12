package com.aku.launcher

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Paparan 3D (OpenGL ES 2.0): kereta hitam 3D di atas lebuh raya.
// Kereta boleh dipusing dengan jari (diuruskan oleh Kereta.kt melalui seret()).
class Adegan3D(ctx: Context) : GLSurfaceView(ctx) {

    private val pelukis = Pelukis3D()

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(PemilihConfig())
        setRenderer(pelukis)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun kemaskini(laju: Float, malam: Boolean, brek: Boolean) {
        pelukis.laju = laju
        pelukis.malam = malam
        pelukis.brek = brek
    }

    // dx dalam piksel skrin
    fun seret(dx: Float) {
        val d = dx * 0.35f
        queueEvent { pelukis.pusing(d) }
    }
}

// Cuba MSAA 4x dulu supaya tepi kereta licin. Kalau tak ada, guna biasa.
private class PemilihConfig : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val cubaan = arrayOf(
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
        for (a in cubaan) {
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

private class Jaring(val p: FloatArray, val n: FloatArray, val a: FloatArray, val idx: ShortArray)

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
}

private class Pelukis3D : GLSurfaceView.Renderer {

    @Volatile var laju = 0f
    @Volatile var malam = false
    @Volatile var brek = false

    private var yaw = 35f
    private var masaSeret = -100000L
    private var off = 0f
    private var putar = 0f
    private var masaLepas = 0L
    private var lebar = 1
    private var tinggi = 1

    private lateinit var pBadan: Prog
    private lateinit var pRoda: Prog
    private lateinit var pJalan: Prog
    private lateinit var pLangit: Prog
    private lateinit var pBayang: Prog

    private val vbo = IntArray(12)
    private var kiraBadan = 0
    private var kiraRoda = 0

    private val mP = FloatArray(16)
    private val mV = FloatArray(16)
    private val mVP = FloatArray(16)
    private val mInv = FloatArray(16)
    private val mM = FloatArray(16)
    private val mMVP = FloatArray(16)
    private val mata = FloatArray(3)

    fun pusing(d: Float) {
        yaw += d
        masaSeret = SystemClock.uptimeMillis()
    }

    // ------------------------------------------------------------------
    //  Bentuk kereta (hatchback ala Jazz): dijana dari profil
    // ------------------------------------------------------------------

    private fun lengkung(k: Array<FloatArray>, u: Float): Float {
        var i = 0
        while (i < k.size - 2 && u > k[i + 1][0]) i++
        val k0 = k[max(0, i - 1)]
        val k1 = k[i]
        val k2 = k[i + 1]
        val k3 = k[min(k.size - 1, i + 2)]
        val t = min(1f, max(0f, (u - k1[0]) / (k2[0] - k1[0])))
        val m1 = (k2[1] - k0[1]) / (k2[0] - k0[0] + 1e-6f) * (k2[0] - k1[0])
        val m2 = (k3[1] - k1[1]) / (k3[0] - k1[0] + 1e-6f) * (k2[0] - k1[0])
        val t2 = t * t
        val t3 = t2 * t
        return (2 * t3 - 3 * t2 + 1) * k1[1] + (t3 - 2 * t2 + t) * m1 + (-2 * t3 + 3 * t2) * k2[1] + (t3 - t2) * m2
    }

    private fun sgn(v: Float): Float = if (v < 0f) -1f else 1f

    private fun normal(p: FloatArray, idx: ShortArray): FloatArray {
        val n = FloatArray(p.size)
        var k = 0
        while (k < idx.size) {
            val a = (idx[k].toInt() and 0xFFFF) * 3
            val b = (idx[k + 1].toInt() and 0xFFFF) * 3
            val c = (idx[k + 2].toInt() and 0xFFFF) * 3
            val ux = p[b] - p[a]
            val uy = p[b + 1] - p[a + 1]
            val uz = p[b + 2] - p[a + 2]
            val vx = p[c] - p[a]
            val vy = p[c + 1] - p[a + 1]
            val vz = p[c + 2] - p[a + 2]
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            for (o in intArrayOf(a, b, c)) {
                n[o] += nx
                n[o + 1] += ny
                n[o + 2] += nz
            }
            k += 3
        }
        var o = 0
        while (o < n.size) {
            var l = sqrt(n[o] * n[o] + n[o + 1] * n[o + 1] + n[o + 2] * n[o + 2])
            if (l == 0f) l = 1f
            n[o] /= l
            n[o + 1] /= l
            n[o + 2] /= l
            o += 3
        }
        return n
    }

    private fun jaringBadan(): Jaring {
        val atas = arrayOf(
            floatArrayOf(0f, 0.60f), floatArrayOf(0.03f, 0.76f), floatArrayOf(0.09f, 0.86f), floatArrayOf(0.21f, 0.95f),
            floatArrayOf(0.30f, 1.13f), floatArrayOf(0.44f, 1.47f), floatArrayOf(0.52f, 1.53f), floatArrayOf(0.70f, 1.54f),
            floatArrayOf(0.86f, 1.51f), floatArrayOf(0.905f, 1.45f), floatArrayOf(0.94f, 1.30f), floatArrayOf(0.975f, 1.06f),
            floatArrayOf(1f, 0.84f)
        )
        val bawah = arrayOf(
            floatArrayOf(0f, 0.36f), floatArrayOf(0.05f, 0.25f), floatArrayOf(0.12f, 0.21f),
            floatArrayOf(0.88f, 0.21f), floatArrayOf(0.95f, 0.26f), floatArrayOf(1f, 0.38f)
        )
        val ns = 160
        val na = 96
        val jum = (ns + 1) * (na + 1)
        val p = FloatArray(jum * 3)
        val a = FloatArray(jum * 4)
        var ip = 0
        var ia = 0
        for (i in 0..ns) {
            val u = 0.5f - 0.5f * cos(Math.PI.toFloat() * i / ns)
            val z = 2.0f - 4.0f * u
            val yt = lengkung(atas, u)
            var yb = lengkung(bawah, u)
            for (wz in floatArrayOf(RODA_DEPAN, RODA_BELAKANG)) {
                val dz = z - wz
                if (abs(dz) < LENGKUNG) yb = max(yb, JEJARI + sqrt(LENGKUNG * LENGKUNG - dz * dz))
            }
            val pe = if (u < 0.5f) 2.6f else 5.0f
            val lw = 0.86f * max(0f, 1f - abs(2f * u - 1f).pow(pe)).pow(1f / pe)
            val yc = (yt + yb) / 2f
            val hh = (yt - yb) / 2f
            val bl = 0.97f + 0.10f * min(1f, max(0f, (u - 0.25f) / 0.65f))
            for (j in 0..na) {
                val th = -Math.PI.toFloat() / 2f + 2f * Math.PI.toFloat() * j / na
                val c = cos(th)
                val s = sin(th)
                var x = lw * sgn(c) * abs(c).pow(2f / 4.2f)
                val y = yc + hh * sgn(s) * abs(s).pow(2f / 4.2f)
                var tr = 0f
                if (y > bl && yt > bl) {
                    tr = min(1f, (y - bl) / (yt - bl))
                    tr = tr * tr * (3f - 2f * tr)
                }
                x *= 1f - 0.22f * tr
                if (y < yb + 0.25f) {
                    val lo = (yb + 0.25f - y) / 0.25f
                    x *= 1f - 0.05f * lo * lo
                }
                p[ip++] = x
                p[ip++] = y
                p[ip++] = z
                a[ia++] = u
                a[ia++] = y
                a[ia++] = if (lw > 0.001f) x / lw else 0f
                a[ia++] = (y - bl) / max(0.05f, yt - bl)
            }
        }
        val idx = ShortArray(ns * na * 6)
        var k = 0
        for (i in 0 until ns) {
            for (j in 0 until na) {
                val v0 = i * (na + 1) + j
                val v1 = v0 + na + 1
                idx[k++] = v0.toShort()
                idx[k++] = v1.toShort()
                idx[k++] = (v0 + 1).toShort()
                idx[k++] = (v0 + 1).toShort()
                idx[k++] = v1.toShort()
                idx[k++] = (v1 + 1).toShort()
            }
        }
        return Jaring(p, normal(p, idx), a, idx)
    }

    private fun jaringRoda(): Jaring {
        val pr = arrayOf(
            floatArrayOf(0.20f, -0.105f), floatArrayOf(0.285f, -0.108f), floatArrayOf(0.308f, -0.088f),
            floatArrayOf(0.316f, -0.045f), floatArrayOf(0.316f, 0.045f), floatArrayOf(0.308f, 0.088f),
            floatArrayOf(0.285f, 0.108f), floatArrayOf(0.222f, 0.112f), floatArrayOf(0.208f, 0.10f),
            floatArrayOf(0.196f, 0.078f), floatArrayOf(0.12f, 0.07f), floatArrayOf(0.05f, 0.075f), floatArrayOf(0.0f, 0.08f)
        )
        val na = 64
        val m = pr.size
        val p = FloatArray((na + 1) * m * 3)
        val a = FloatArray((na + 1) * m * 4)
        var ip = 0
        var ia = 0
        for (j in 0..na) {
            val ph = 2f * Math.PI.toFloat() * j / na
            for (q in pr) {
                p[ip++] = q[1]
                p[ip++] = q[0] * cos(ph)
                p[ip++] = q[0] * sin(ph)
                a[ia++] = q[0]
                a[ia++] = 0f
                a[ia++] = 0f
                a[ia++] = 0f
            }
        }
        val idx = ShortArray(na * (m - 1) * 6)
        var k = 0
        for (j in 0 until na) {
            for (q in 0 until m - 1) {
                val v0 = j * m + q
                val v1 = v0 + m
                idx[k++] = v0.toShort()
                idx[k++] = (v0 + 1).toShort()
                idx[k++] = v1.toShort()
                idx[k++] = (v0 + 1).toShort()
                idx[k++] = (v1 + 1).toShort()
                idx[k++] = v1.toShort()
            }
        }
        return Jaring(p, normal(p, idx), a, idx)
    }

    // ------------------------------------------------------------------
    //  GL
    // ------------------------------------------------------------------

    private fun muatF(id: Int, d: FloatArray) {
        val b = ByteBuffer.allocateDirect(d.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        b.put(d)
        b.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, d.size * 4, b, GLES20.GL_STATIC_DRAW)
    }

    private fun muatS(id: Int, d: ShortArray) {
        val b = ByteBuffer.allocateDirect(d.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        b.put(d)
        b.position(0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, id)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, d.size * 2, b, GLES20.GL_STATIC_DRAW)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        pBadan = Prog(VS_OBJ, KEPALA + ENV + FS_BADAN)
        pRoda = Prog(VS_OBJ, KEPALA + ENV + FS_RODA)
        pJalan = Prog(VS_JALAN, KEPALA + ENV + FS_JALAN)
        pLangit = Prog(VS_LANGIT, KEPALA + ENV + FS_LANGIT)
        pBayang = Prog(VS_JALAN, KEPALA + FS_BAYANG)

        GLES20.glGenBuffers(12, vbo, 0)
        val b = jaringBadan()
        muatF(vbo[0], b.p)
        muatF(vbo[1], b.n)
        muatF(vbo[2], b.a)
        muatS(vbo[3], b.idx)
        kiraBadan = b.idx.size
        val r = jaringRoda()
        muatF(vbo[4], r.p)
        muatF(vbo[5], r.n)
        muatF(vbo[6], r.a)
        muatS(vbo[7], r.idx)
        kiraRoda = r.idx.size
        muatF(vbo[8], floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        muatF(vbo[9], floatArrayOf(-300f, 0f, -400f, 300f, 0f, -400f, -300f, 0f, 400f, 300f, 0f, 400f))
        muatF(vbo[10], floatArrayOf(-1.6f, 0.004f, -2.9f, 1.6f, 0.004f, -2.9f, -1.6f, 0.004f, 2.9f, 1.6f, 0.004f, 2.9f))
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        masaLepas = SystemClock.uptimeMillis()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        lebar = max(1, width)
        tinggi = max(1, height)
        GLES20.glViewport(0, 0, lebar, tinggi)
    }

    private fun atribut(pr: Prog, nama: String, id: Int, saiz: Int): Int {
        val l = pr.at(nama)
        if (l < 0) return -1
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
        GLES20.glEnableVertexAttribArray(l)
        GLES20.glVertexAttribPointer(l, saiz, GLES20.GL_FLOAT, false, 0, 0)
        return l
    }

    private fun lepas(vararg l: Int) {
        for (x in l) if (x >= 0) GLES20.glDisableVertexAttribArray(x)
    }

    override fun onDrawFrame(gl: GL10?) {
        // had 30 bingkai sesaat supaya unit tak panas
        val tunggu = 33L - (SystemClock.uptimeMillis() - masaLepas)
        if (tunggu > 0L) {
            try {
                Thread.sleep(tunggu)
            } catch (e: InterruptedException) {
                // abaikan
            }
        }
        val kini = SystemClock.uptimeMillis()
        val dt = min(0.1f, (kini - masaLepas) / 1000f)
        masaLepas = kini
        val v = laju
        val mlm = if (malam) 1f else 0f

        off = (off + v / 3.6f * dt) % 720f
        putar = (putar + v / 3.6f / JEJARI * dt) % (2f * Math.PI.toFloat())

        // kamera: ikut jari; bila bergerak kembali ke belakang; bila berhenti pusing perlahan
        if (kini - masaSeret > 6000L) {
            if (v > 5f) {
                var beza = (25f - yaw) % 360f
                if (beza > 180f) beza -= 360f
                if (beza < -180f) beza += 360f
                yaw += beza * min(1f, dt * 1.5f)
            } else {
                yaw += 8f * dt
            }
        }
        yaw %= 360f

        val asp = lebar.toFloat() / tinggi
        Matrix.perspectiveM(mP, 0, 28f, asp, 0.5f, 600f)
        mP[9] = -0.16f
        val yr = Math.toRadians(yaw.toDouble()).toFloat()
        val pr = Math.toRadians(8.0).toFloat()
        val jarak = 11f
        val ty = 0.55f
        mata[0] = jarak * sin(yr) * cos(pr)
        mata[1] = ty + jarak * sin(pr)
        mata[2] = -jarak * cos(yr) * cos(pr)
        Matrix.setLookAtM(mV, 0, mata[0], mata[1], mata[2], 0f, ty, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(mVP, 0, mP, 0, mV, 0)
        Matrix.invertM(mInv, 0, mVP, 0)

        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)

        // langit
        GLES20.glUseProgram(pLangit.id)
        GLES20.glDepthMask(false)
        var a0 = atribut(pLangit, "aP", vbo[8], 2)
        GLES20.glUniformMatrix4fv(pLangit.u("uInv"), 1, false, mInv, 0)
        GLES20.glUniform3fv(pLangit.u("uEye"), 1, mata, 0)
        GLES20.glUniform1f(pLangit.u("uMalam"), mlm)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        lepas(a0)
        GLES20.glDepthMask(true)

        // jalan
        GLES20.glUseProgram(pJalan.id)
        a0 = atribut(pJalan, "aP", vbo[9], 3)
        GLES20.glUniformMatrix4fv(pJalan.u("uMVP"), 1, false, mVP, 0)
        GLES20.glUniform3fv(pJalan.u("uEye"), 1, mata, 0)
        GLES20.glUniform1f(pJalan.u("uMalam"), mlm)
        GLES20.glUniform1f(pJalan.u("uOff"), off)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        lepas(a0)

        // bayang
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(pBayang.id)
        a0 = atribut(pBayang, "aP", vbo[10], 3)
        GLES20.glUniformMatrix4fv(pBayang.u("uMVP"), 1, false, mVP, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        lepas(a0)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)

        // badan kereta
        Matrix.setIdentityM(mM, 0)
        GLES20.glUseProgram(pBadan.id)
        a0 = atribut(pBadan, "aP", vbo[0], 3)
        var a1 = atribut(pBadan, "aN", vbo[1], 3)
        var a2 = atribut(pBadan, "aA", vbo[2], 4)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vbo[3])
        GLES20.glUniformMatrix4fv(pBadan.u("uMVP"), 1, false, mVP, 0)
        GLES20.glUniformMatrix4fv(pBadan.u("uM"), 1, false, mM, 0)
        GLES20.glUniform3fv(pBadan.u("uEye"), 1, mata, 0)
        GLES20.glUniform1f(pBadan.u("uMalam"), mlm)
        GLES20.glUniform1f(pBadan.u("uBrek"), if (brek) 1f else 0f)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, kiraBadan, GLES20.GL_UNSIGNED_SHORT, 0)
        lepas(a0, a1, a2)

        // roda
        GLES20.glUseProgram(pRoda.id)
        a0 = atribut(pRoda, "aP", vbo[4], 3)
        a1 = atribut(pRoda, "aN", vbo[5], 3)
        a2 = atribut(pRoda, "aA", vbo[6], 4)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vbo[7])
        GLES20.glUniform3fv(pRoda.u("uEye"), 1, mata, 0)
        GLES20.glUniform1f(pRoda.u("uMalam"), mlm)
        GLES20.glUniform1f(pRoda.u("uPusing"), putar)
        for (w in 0 until 4) {
            val x = if (w % 2 == 0) TREK else -TREK
            val z = if (w < 2) RODA_DEPAN else RODA_BELAKANG
            Matrix.setIdentityM(mM, 0)
            mM[0] = if (x > 0f) 1f else -1f
            mM[12] = x
            mM[13] = JEJARI
            mM[14] = z
            Matrix.multiplyMM(mMVP, 0, mVP, 0, mM, 0)
            GLES20.glUniformMatrix4fv(pRoda.u("uM"), 1, false, mM, 0)
            GLES20.glUniformMatrix4fv(pRoda.u("uMVP"), 1, false, mMVP, 0)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, kiraRoda, GLES20.GL_UNSIGNED_SHORT, 0)
        }
        lepas(a0, a1, a2)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    companion object {
        const val RODA_DEPAN = 1.27f
        const val RODA_BELAKANG = -1.25f
        const val JEJARI = 0.31f
        const val LENGKUNG = 0.385f
        const val TREK = 0.735f

        const val KEPALA = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
"""

        const val VS_OBJ = """
attribute vec3 aP; attribute vec3 aN; attribute vec4 aA;
uniform mat4 uMVP; uniform mat4 uM;
varying vec3 vW; varying vec3 vN; varying vec4 vA; varying vec3 vL;
void main(){
  vec4 w = uM * vec4(aP, 1.0);
  vW = w.xyz;
  vN = (uM * vec4(aN, 0.0)).xyz;
  vA = aA; vL = aP;
  gl_Position = uMVP * vec4(aP, 1.0);
}
"""

        const val ENV = """
uniform vec3 uEye; uniform float uMalam;
vec3 pantul(vec3 r){
  vec3 atas = mix(vec3(0.30,0.45,0.70), vec3(0.02,0.03,0.07), uMalam);
  vec3 ufuk = mix(vec3(0.75,0.80,0.88), vec3(0.12,0.10,0.22), uMalam);
  vec3 gelap = mix(vec3(0.035,0.04,0.035), vec3(0.004), uMalam);
  vec3 c = r.y > 0.10 ? mix(ufuk, atas, pow(min(1.0,(r.y-0.10)/0.9),0.5)) : mix(gelap, ufuk, smoothstep(0.02,0.10,r.y));
  if (r.y < 0.0) c = mix(vec3(0.05,0.05,0.055), vec3(0.006), uMalam) * (1.0 - min(1.0,-r.y*3.0)*0.6);
  float j = smoothstep(0.025,0.0,abs(r.y-0.30))*1.2 + smoothstep(0.04,0.0,abs(r.y-0.55))*0.6 + smoothstep(0.02,0.0,abs(r.y-0.16))*0.5;
  c += vec3(j) * mix(1.0,0.3,uMalam);
  if (uMalam > 0.5) {
    float k = pow(max(0.0, cos(atan(r.z, r.x)*9.0)), 30.0) * smoothstep(0.0,0.05,r.y) * smoothstep(0.25,0.08,r.y);
    c += vec3(1.0,0.75,0.4) * k * 0.8;
  }
  return c;
}
vec3 langit(vec3 r){
  vec3 atas = mix(vec3(0.18,0.42,0.85), vec3(0.01,0.015,0.05), uMalam);
  vec3 ufuk = mix(vec3(0.80,0.88,0.97), vec3(0.10,0.10,0.24), uMalam);
  vec3 tanah = mix(vec3(0.16,0.17,0.18), vec3(0.01,0.01,0.015), uMalam);
  vec3 c = r.y > 0.0 ? mix(ufuk, atas, pow(r.y,0.6)) : mix(ufuk*0.6, tanah, min(1.0,-r.y*4.0));
  float jalur = smoothstep(0.03,0.0,abs(r.y-0.32))*0.9 + smoothstep(0.05,0.0,abs(r.y-0.62))*0.5;
  c += vec3(jalur) * mix(1.0,0.25,uMalam);
  return c;
}
vec3 matahari(){ return normalize(vec3(-0.5,0.75,-0.45)); }
"""

        const val FS_BADAN = """
varying vec3 vW; varying vec3 vN; varying vec4 vA; varying vec3 vL;
uniform float uBrek;
void main(){
  vec3 n = normalize(vN); vec3 v = normalize(uEye - vW); vec3 l = matahari(); vec3 h = normalize(l + v);
  float u = vA.x; float y = vA.y; float ax = abs(vA.z); float rh = vA.w;
  float nv = max(dot(n,v),0.0); float fr = 0.04 + 0.96*pow(1.0-nv,5.0);
  vec3 env = pantul(reflect(-v,n));
  vec3 base = vec3(0.012,0.013,0.016); float spec = 1.0; float refl = mix(0.07,0.9,fr); float rough = 220.0; vec3 emis = vec3(0.0);
  bool kaca = false;
  if (u > 0.235 && u < 0.905 && rh > 0.03 && (u < 0.45 || rh < 0.86)) kaca = true;
  if (u >= 0.905 && u < 0.962 && rh > 0.42 && ax < 0.66) kaca = true;
  if (kaca) {
    base = vec3(0.004,0.006,0.009); refl = mix(0.22,1.0,fr); rough = 400.0; spec = 0.35;
    if (u > 0.555 && u < 0.585 && ax > 0.55) { base = vec3(0.002); refl = 0.06 + fr*0.5; }
  }
  if (y < 0.36 && !kaca) { base = vec3(0.018); refl = 0.03 + fr*0.2; spec = 0.25; rough = 20.0; }
  if ((u > 0.93 && ax > 0.72 && y > 0.90 && y < 1.24) || (u > 0.89 && u <= 0.93 && ax > 0.93 && y > 1.0 && y < 1.24)) {
    base = vec3(0.30,0.01,0.01); refl = 0.15 + fr*0.6; rough = 300.0;
    float g = mix(0.6,1.2,uMalam) * (1.0 + uBrek*1.4);
    emis = vec3(0.9,0.05,0.03) * g * smoothstep(0.90,0.95,y) * smoothstep(1.24,1.19,y);
    if (abs(y-1.16) < 0.01 || abs(y-1.06) < 0.01) emis += vec3(1.0,0.35,0.3) * g;
  }
  if (u > 0.975 && ax > 0.55 && y > 0.42 && y < 0.47) emis = vec3(0.6,0.02,0.02) * (0.6 + uBrek);
  if (u > 0.975 && ax < 0.33 && y > 0.53 && y < 0.68) {
    base = vec3(0.70); refl = 0.05; spec = 0.2;
    if (fract((vL.x+1.0)*9.0) < 0.42 && ax < 0.25 && y > 0.565 && y < 0.645) base = vec3(0.02);
  }
  if (u > 0.97 && ax < 0.50 && y > 0.725 && y < 0.75) { base = vec3(0.45); refl = 0.85; rough = 600.0; }
  if (u < 0.085 && ax > 0.33 && ax < 0.97 && y > 0.64 + u*0.5 && y < 0.79) {
    base = vec3(0.05); refl = 0.5 + fr*0.5; rough = 600.0;
    if (y < 0.66 + u*0.5 + 0.02) emis = vec3(0.9,0.95,1.0) * 0.9;
  }
  if (u < 0.045 && ax < 0.40 && y > 0.40 && y < 0.62) {
    base = vec3(0.006); refl = 0.04; spec = 0.3;
    if (fract(y*40.0) < 0.25) base = vec3(0.04);
  }
  if (u < 0.05 && ax < 0.48 && y > 0.625 && y < 0.65) { base = vec3(0.5); refl = 0.8; rough = 500.0; }
  float dif = max(dot(n,l),0.0);
  vec3 lc = mix(vec3(1.0,0.97,0.92), vec3(0.35,0.4,0.6), uMalam);
  float nh = max(dot(n,h),0.0);
  vec3 c = base*(0.25+dif)*lc + env*refl + lc*spec*(pow(nh,rough)*2.0 + pow(nh,18.0)*0.06) + emis;
  gl_FragColor = vec4(pow(c, vec3(1.0/2.2)), 1.0);
}
"""

        const val FS_RODA = """
varying vec3 vW; varying vec3 vN; varying vec4 vA; varying vec3 vL;
uniform float uPusing;
void main(){
  vec3 n = normalize(vN); vec3 v = normalize(uEye - vW); vec3 l = matahari(); vec3 h = normalize(l + v);
  float rr = length(vL.yz); float an = atan(vL.z, vL.y) + uPusing;
  float nv = max(dot(n,v),0.0); float fr = 0.04 + 0.96*pow(1.0-nv,5.0);
  vec3 env = pantul(reflect(-v,n));
  vec3 base; float refl; float rough; float sp;
  if (rr > 0.212) { base = vec3(0.025); refl = 0.02 + fr*0.15; rough = 12.0; sp = 0.15; }
  else {
    base = vec3(0.06,0.062,0.07); refl = 0.28 + fr*0.7; rough = 250.0; sp = 1.0;
    float s = cos(an*10.0);
    if (rr > 0.06 && rr < 0.185 && s < -0.15 + rr*0.8 && vL.x > 0.0) { base = vec3(0.004); refl = 0.0; sp = 0.0; }
    if (rr > 0.19) { base = vec3(0.06); refl = 0.35 + fr*0.6; }
    if (rr < 0.05) { base = vec3(0.08); }
  }
  float dif = max(dot(n,l),0.0);
  vec3 lc = mix(vec3(1.0,0.97,0.92), vec3(0.35,0.4,0.6), uMalam);
  vec3 c = base*(0.25+dif)*lc + env*refl + lc*sp*pow(max(dot(n,h),0.0),rough)*1.5;
  gl_FragColor = vec4(pow(c, vec3(1.0/2.2)), 1.0);
}
"""

        const val VS_JALAN = """
attribute vec3 aP; uniform mat4 uMVP; varying vec3 vW;
void main(){ vW = aP; gl_Position = uMVP * vec4(aP, 1.0); }
"""

        const val FS_JALAN = """
varying vec3 vW; uniform float uOff;
float hash(vec2 p){ return fract(sin(dot(p, vec2(127.1,311.7))) * 43758.5453); }
void main(){
  float x = vW.x; float z = vW.z + uOff; float ax = abs(x); float d = length(vW - uEye);
  float nz = hash(floor(vec2(x,z)*40.0))*0.5 + hash(floor(vec2(x,z)*7.0))*0.5;
  vec3 c = mix(vec3(0.10,0.105,0.11), vec3(0.035,0.037,0.045), uMalam) * (0.85 + 0.3*nz);
  float aa = 0.02 + d*0.004;
  vec3 putih = vec3(0.85) * mix(1.0,0.45,uMalam);
  c = mix(c, putih, smoothstep(0.12+aa, 0.12, abs(ax-5.0)));
  float dash = step(fract(z/12.0), 0.30);
  c = mix(c, putih, dash * smoothstep(0.08+aa, 0.08, abs(ax-1.75)));
  if (ax > 5.25) c = mix(vec3(0.22,0.23,0.24), vec3(0.05,0.05,0.06), uMalam) * (0.9 + 0.2*nz);
  if (ax > 7.0) c = mix(vec3(0.20,0.33,0.16), vec3(0.02,0.04,0.03), uMalam) * (0.8 + 0.3*nz);
  c += uMalam * vec3(0.25,0.18,0.08) * pow(max(0.0, cos(z*3.14159/36.0)), 8.0) * smoothstep(9.0,3.0,ax) * 0.5;
  vec3 v = normalize(uEye - vW);
  c += langit(reflect(-v, vec3(0.0,1.0,0.0))) * 0.015;
  vec3 kabus = langit(normalize(vec3(vW.x-uEye.x, 0.0, vW.z-uEye.z)));
  c = mix(c, kabus, smoothstep(40.0,220.0,d));
  gl_FragColor = vec4(pow(c, vec3(1.0/2.2)), 1.0);
}
"""

        const val VS_LANGIT = """
attribute vec2 aP; varying vec2 vP;
void main(){ vP = aP; gl_Position = vec4(aP, 0.9999, 1.0); }
"""

        const val FS_LANGIT = """
varying vec2 vP; uniform mat4 uInv;
float hash(vec2 p){ return fract(sin(dot(p, vec2(127.1,311.7))) * 43758.5453); }
void main(){
  vec4 a = uInv * vec4(vP, 1.0, 1.0);
  vec3 d = normalize(a.xyz/a.w - uEye);
  vec3 c = langit(vec3(d.x, max(d.y,0.0), d.z));
  c -= vec3(smoothstep(0.03,0.0,abs(d.y-0.32))*0.9 + smoothstep(0.05,0.0,abs(d.y-0.62))*0.5) * mix(1.0,0.25,uMalam);
  float az = atan(d.z, d.x);
  float bk = 0.035 + 0.02*sin(az*3.0+1.0) + 0.012*sin(az*11.0) + 0.006*sin(az*29.0);
  vec3 s = matahari();
  c += mix(vec3(1.0,0.9,0.7), vec3(0.8,0.85,1.0), uMalam) * pow(max(dot(d,s),0.0),300.0) * mix(3.0,0.0,uMalam);
  if (uMalam > 0.5 && d.y > 0.05) { vec2 g = floor(vec2(az*120.0, d.y*200.0)); if (hash(g) > 0.996) c += vec3(0.8); }
  if (d.y < bk) c = mix(mix(vec3(0.45,0.55,0.62), vec3(0.03,0.04,0.08), uMalam), c, smoothstep(0.0,bk,d.y)*0.35);
  gl_FragColor = vec4(pow(c, vec3(1.0/2.2)), 1.0);
}
"""

        const val FS_BAYANG = """
varying vec3 vW;
float tayar(vec2 w){ return 0.5 * (1.0 - smoothstep(0.0, 0.35, length((vW.xz - w) * vec2(2.5, 1.0)))); }
void main(){
  float d = length(vec2(vW.x/1.05, vW.z/2.25));
  float a = 0.75 * (1.0 - smoothstep(0.55, 1.0, d));
  a += tayar(vec2(0.74, 1.27)) + tayar(vec2(-0.74, 1.27)) + tayar(vec2(0.74, -1.25)) + tayar(vec2(-0.74, -1.25));
  gl_FragColor = vec4(0.0, 0.0, 0.0, min(a, 0.9));
}
"""
    }
}
