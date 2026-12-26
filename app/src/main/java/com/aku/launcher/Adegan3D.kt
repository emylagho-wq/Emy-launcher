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

// Paparan 3D (OpenGL ES 2.0): sedan hitam bertitik dalam studio putih, dengan pengecas di belakang.
// Lukis hanya bila ada perubahan supaya unit tak panas.
class Adegan3D(ctx: Context) : GLSurfaceView(ctx) {

    // x,y (piksel) bagi bonet depan, bumbung dan bonet belakang. Dipanggil dari utas GL.
    var bilaTitik: (FloatArray) -> Unit = {}

    private val pelukis = Pelukis3D({ requestRender() }, { bilaTitik(it) })

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(PemilihConfig())
        setRenderer(pelukis)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun kemaskini(laju: Float, malam: Boolean, brek: Boolean) {
        if (pelukis.laju == laju && pelukis.malam == malam && pelukis.brek == brek) return
        pelukis.laju = laju
        pelukis.malam = malam
        pelukis.brek = brek
        requestRender()
    }

    // 0 = kereta di tengah skrin penuh, 1 = kereta dalam panel kiri
    fun belah(t: Float) {
        pelukis.belah = t
        requestRender()
    }

    // dx dalam piksel skrin
    fun seret(dx: Float) {
        val d = dx * 0.35f
        queueEvent { pelukis.pusing(d) }
        requestRender()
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

private class Pelukis3D(
    private val mintaLukis: () -> Unit,
    private val bilaTitik: (FloatArray) -> Unit
) : GLSurfaceView.Renderer {

    @Volatile var laju = 0f
    @Volatile var malam = false
    @Volatile var brek = false
    @Volatile var belah = 0f

    private var yaw = YAW_ASAL
    private var masaSeret = -100000L
    private var putar = 0f
    private var masaLepas = 0L
    private var lebar = 1
    private var tinggi = 1

    private lateinit var pBadan: Prog
    private lateinit var pRoda: Prog
    private lateinit var pBenda: Prog
    private lateinit var pLatar: Prog
    private lateinit var pBayang: Prog

    private val vbo = IntArray(18)
    private var kiraBadan = 0
    private var kiraRoda = 0
    private var kiraCermin = 0
    private var kiraPengecas = 0

    private val mP = FloatArray(16)
    private val mV = FloatArray(16)
    private val mVP = FloatArray(16)
    private val mM = FloatArray(16)
    private val mMVP = FloatArray(16)
    private val mata = FloatArray(3)
    private val titikAkhir = FloatArray(6)

    fun pusing(d: Float) {
        yaw += d
        masaSeret = SystemClock.uptimeMillis()
    }

    // ------------------------------------------------------------------
    //  Bentuk kereta (sedan fastback): dijana dari profil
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
            floatArrayOf(0f, 0.56f), floatArrayOf(0.012f, 0.66f), floatArrayOf(0.05f, 0.755f), floatArrayOf(0.12f, 0.85f),
            floatArrayOf(0.20f, 0.925f), floatArrayOf(0.265f, 0.985f), floatArrayOf(0.35f, 1.225f), floatArrayOf(0.43f, 1.385f),
            floatArrayOf(0.51f, 1.44f), floatArrayOf(0.60f, 1.425f), floatArrayOf(0.70f, 1.345f), floatArrayOf(0.80f, 1.21f),
            floatArrayOf(0.88f, 1.115f), floatArrayOf(0.955f, 1.075f), floatArrayOf(0.982f, 0.99f), floatArrayOf(1f, 0.80f)
        )
        val bawah = arrayOf(
            floatArrayOf(0f, 0.34f), floatArrayOf(0.03f, 0.22f), floatArrayOf(0.10f, 0.17f),
            floatArrayOf(0.88f, 0.18f), floatArrayOf(0.96f, 0.27f), floatArrayOf(1f, 0.42f)
        )
        val ns = 200
        val na = 120
        val jum = (ns + 1) * (na + 1)
        val p = FloatArray(jum * 3)
        val a = FloatArray(jum * 4)
        var ip = 0
        var ia = 0
        for (i in 0..ns) {
            val u = 0.5f - 0.5f * cos(Math.PI.toFloat() * i / ns)
            val z = PANJANG / 2f - PANJANG * u
            val yt = lengkung(atas, u)
            val yb = lengkung(bawah, u)
            val pe = if (u < 0.5f) 3.0f else 4.2f
            val lw = 0.925f * max(0f, 1f - abs(2f * u - 1f).pow(pe)).pow(1f / pe)
            val yc = (yt + yb) / 2f
            val hh = (yt - yb) / 2f
            val bl = 0.90f + 0.10f * min(1f, max(0f, (u - 0.2f) / 0.6f))
            for (j in 0..na) {
                val th = -Math.PI.toFloat() / 2f + 2f * Math.PI.toFloat() * j / na
                val c = cos(th)
                val s = sin(th)
                val ek = 2f / 3.7f
                var x = lw * sgn(c) * abs(c).pow(ek)
                val y = yc + hh * sgn(s) * abs(s).pow(ek)
                // kabin mengecil ke atas
                if (y > bl && yt > bl + 0.01f) {
                    val tr = min(1f, (y - bl) / 0.52f)
                    x *= 1f - 0.36f * tr
                }
                // garis bahu dan pinggang supaya sisi tak rata
                val sisi = abs(c).pow(0.5f)
                x += sgn(c) * sisi * 0.022f * kotakLicin(y, 0.82f, 0.13f)
                x -= sgn(c) * sisi * 0.030f * kotakLicin(y, 0.50f, 0.16f)
                for (wz in floatArrayOf(RODA_DEPAN, RODA_BELAKANG)) {
                    val d = sqrt((z - wz) * (z - wz) + (y - JEJARI) * (y - JEJARI))
                    x += sgn(c) * sisi * 0.028f * kotakLicin(d, 0.42f, 0.16f)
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

    private fun kotakLicin(v: Float, tengah: Float, lebar: Float): Float {
        val t = max(0f, 1f - abs(v - tengah) / lebar)
        return t * t * (3f - 2f * t)
    }

    private fun jaringRoda(): Jaring {
        val pr = arrayOf(
            floatArrayOf(0.225f, -0.105f), floatArrayOf(0.305f, -0.108f), floatArrayOf(0.328f, -0.088f),
            floatArrayOf(0.335f, -0.045f), floatArrayOf(0.335f, 0.045f), floatArrayOf(0.328f, 0.088f),
            floatArrayOf(0.305f, 0.108f), floatArrayOf(0.245f, 0.112f), floatArrayOf(0.236f, 0.10f),
            floatArrayOf(0.226f, 0.085f), floatArrayOf(0.12f, 0.07f), floatArrayOf(0.05f, 0.075f), floatArrayOf(0.0f, 0.08f)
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

    // Pembina benda kecil: warna rgb setiap bucu dalam aA, aA.w = cahaya sendiri
    private class Pembina {
        val p = ArrayList<Float>()
        val n = ArrayList<Float>()
        val a = ArrayList<Float>()
        val idx = ArrayList<Short>()

        fun bucu(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, w: FloatArray): Int {
            p.add(x); p.add(y); p.add(z)
            n.add(nx); n.add(ny); n.add(nz)
            for (v in w) a.add(v)
            return p.size / 3 - 1
        }

        fun tiga(i: Int, j: Int, k: Int) {
            idx.add(i.toShort()); idx.add(j.toShort()); idx.add(k.toShort())
        }

        fun kotak(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, w: FloatArray) {
            for (paksi in 0..2) for (arah in intArrayOf(-1, 1)) {
                val i0 = p.size / 3
                for (s in intArrayOf(-1, 1)) for (t in intArrayOf(-1, 1)) {
                    val v = FloatArray(3)
                    v[paksi] = arah.toFloat()
                    v[(paksi + 1) % 3] = s.toFloat()
                    v[(paksi + 2) % 3] = t.toFloat()
                    val nn = FloatArray(3)
                    nn[paksi] = arah.toFloat()
                    bucu(cx + v[0] * sx / 2f, cy + v[1] * sy / 2f, cz + v[2] * sz / 2f, nn[0], nn[1], nn[2], w)
                }
                tiga(i0, i0 + 1, i0 + 2)
                tiga(i0 + 1, i0 + 3, i0 + 2)
            }
        }

        fun elips(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, w: FloatArray) {
            val i0 = p.size / 3
            val m = 16
            for (i in 0..m) for (j in 0..m) {
                val f = Math.PI.toFloat() * i / m
                val t = 2f * Math.PI.toFloat() * j / m
                val x = sin(f) * cos(t)
                val y = cos(f)
                val z = sin(f) * sin(t)
                bucu(cx + x * rx, cy + y * ry, cz + z * rz, x, y, z, w)
            }
            for (i in 0 until m) for (j in 0 until m) {
                val v = i0 + i * (m + 1) + j
                tiga(v, v + 1, v + m + 1)
                tiga(v + 1, v + m + 2, v + m + 1)
            }
        }

        // Titik pada segi empat bucu bulat (satah z-y)
        private fun bulat(z0: Float, y0: Float, z1: Float, y1: Float, r: Float): List<FloatArray> {
            val o = ArrayList<FloatArray>()
            val cz = floatArrayOf(z1 - r, z0 + r, z0 + r, z1 - r)
            val cy = floatArrayOf(y1 - r, y1 - r, y0 + r, y0 + r)
            for (q in 0..3) for (i in 0..8) {
                val t = Math.PI.toFloat() / 2f * (q + i / 8f)
                o.add(floatArrayOf(cz[q] + r * cos(t), cy[q] + r * sin(t), cos(t), sin(t)))
            }
            return o
        }

        // Bingkai berlubang ditebalkan sepanjang paksi x
        fun bingkai(x0: Float, x1: Float, luar: FloatArray, dalam: FloatArray, rl: Float, rd: Float, w: FloatArray, wd: FloatArray) {
            val l = bulat(luar[0], luar[1], luar[2], luar[3], rl)
            val d = bulat(dalam[0], dalam[1], dalam[2], dalam[3], rd)
            val m = l.size
            val i0 = p.size / 3
            for (i in 0..m) {
                val a0 = l[i % m]
                val b0 = d[i % m]
                bucu(x1, a0[1], a0[0], 1f, 0f, 0f, w)
                bucu(x1, b0[1], b0[0], 1f, 0f, 0f, w)
                bucu(x0, a0[1], a0[0], -1f, 0f, 0f, w)
                bucu(x0, b0[1], b0[0], -1f, 0f, 0f, w)
                bucu(x0, a0[1], a0[0], 0f, a0[3], a0[2], w)
                bucu(x1, a0[1], a0[0], 0f, a0[3], a0[2], w)
                bucu(x0, b0[1], b0[0], 0f, -b0[3], -b0[2], wd)
                bucu(x1, b0[1], b0[0], 0f, -b0[3], -b0[2], wd)
            }
            for (i in 0 until m) for (q in 0..3) {
                val v = i0 + i * 8 + q * 2
                tiga(v, v + 1, v + 8)
                tiga(v + 1, v + 9, v + 8)
            }
        }

        // Tiub mengikut lengkung bezier kubik
        fun tiub(b: Array<FloatArray>, r: Float, w: FloatArray) {
            val i0 = p.size / 3
            val m = 28
            val s = 8
            for (i in 0..m) {
                val t = i / m.toFloat()
                val q = 1f - t
                val c = FloatArray(3) { q * q * q * b[0][it] + 3 * q * q * t * b[1][it] + 3 * q * t * t * b[2][it] + t * t * t * b[3][it] }
                val g = FloatArray(3) { 3 * q * q * (b[1][it] - b[0][it]) + 6 * q * t * (b[2][it] - b[1][it]) + 3 * t * t * (b[3][it] - b[2][it]) }
                val lg = max(1e-4f, sqrt(g[1] * g[1] + g[2] * g[2]))
                for (j in 0..s) {
                    val f = 2f * Math.PI.toFloat() * j / s
                    val nx = cos(f)
                    val ny = -g[2] / lg * sin(f)
                    val nz = g[1] / lg * sin(f)
                    bucu(c[0] + nx * r, c[1] + ny * r, c[2] + nz * r, nx, ny, nz, w)
                }
            }
            for (i in 0 until m) for (j in 0 until s) {
                val v = i0 + i * (s + 1) + j
                tiga(v, v + 1, v + s + 1)
                tiga(v + 1, v + s + 2, v + s + 1)
            }
        }

        fun siap() = Jaring(p.toFloatArray(), n.toFloatArray(), a.toFloatArray(), idx.toShortArray())
    }

    private fun jaringCermin(): Jaring {
        val b = Pembina()
        val hitam = floatArrayOf(0.012f, 0.013f, 0.016f, 0f)
        for (s in intArrayOf(-1, 1)) {
            b.elips(s * 0.99f, 1.0f, 0.73f, 0.115f, 0.068f, 0.075f, hitam)
            b.kotak(s * 0.89f, 0.955f, 0.72f, 0.12f, 0.03f, 0.05f, hitam)
        }
        return b.siap()
    }

    private fun jaringPengecas(): Jaring {
        val b = Pembina()
        val putih = floatArrayOf(0.80f, 0.80f, 0.82f, 0.05f)
        val merah = floatArrayOf(0.85f, 0.02f, 0.03f, 0.75f)
        val kelabu = floatArrayOf(0.10f, 0.10f, 0.11f, 0f)
        val hijau = floatArrayOf(0.02f, 0.42f, 0.22f, 0.5f)
        val x = PENGECAS_X
        val z = PENGECAS_Z
        b.kotak(x, 0.06f, z, 0.55f, 0.12f, 1.0f, kelabu)
        b.bingkai(
            x - 0.11f, x + 0.11f, floatArrayOf(z - 0.42f, 0.10f, z + 0.42f, 1.92f),
            floatArrayOf(z - 0.27f, 0.36f, z + 0.27f, 1.58f), 0.09f, 0.17f, putih, merah
        )
        b.bingkai(
            x - 0.08f, x + 0.08f, floatArrayOf(z - 0.275f, 0.355f, z + 0.275f, 1.585f),
            floatArrayOf(z - 0.20f, 0.44f, z + 0.20f, 1.51f), 0.17f, 0.12f, merah, merah
        )
        // tulisan pada pengecas: palang (z ke kiri skrin, jadi guna -z untuk kanan)
        val huruf = arrayOf(
            floatArrayOf(-2f, 1f, 0.7f, 0.16f), floatArrayOf(-2f, 0.42f, 0.16f, 0.84f),
            floatArrayOf(-1f, 1f, 0.7f, 0.16f), floatArrayOf(-1f, 0.5f, 0.7f, 0.16f), floatArrayOf(-1f, 0f, 0.7f, 0.16f),
            floatArrayOf(0f, 1f, 0.7f, 0.16f), floatArrayOf(0f, 0.5f, 0.7f, 0.16f), floatArrayOf(0f, 0f, 0.7f, 0.16f),
            floatArrayOf(-0.27f, 0.75f, 0.16f, 0.5f), floatArrayOf(0.27f, 0.25f, 0.16f, 0.5f),
            floatArrayOf(0.73f, 0.5f, 0.16f, 1.1f), floatArrayOf(1f, 0f, 0.7f, 0.16f),
            floatArrayOf(2f, 1f, 0.7f, 0.16f), floatArrayOf(2f, 0.55f, 0.7f, 0.16f),
            floatArrayOf(1.73f, 0.28f, 0.16f, 0.6f), floatArrayOf(2.27f, 0.28f, 0.16f, 0.6f)
        )
        for (h in huruf) b.kotak(x + 0.112f, 1.70f + h[1] * 0.075f, z - h[0] * 0.105f, 0.01f, h[3] * 0.075f, h[2] * 0.105f, merah)
        // kabel dari pengecas ke kereta
        b.tiub(
            arrayOf(
                floatArrayOf(x + 0.09f, 1.45f, z), floatArrayOf(x + 0.45f, 0.1f, z + 0.1f),
                floatArrayOf(1.35f, -0.15f, -2.6f), floatArrayOf(0.86f, 0.90f, -1.93f)
            ), 0.019f, hijau
        )
        b.elips(0.86f, 0.90f, -1.93f, 0.06f, 0.045f, 0.045f, kelabu)
        return b.siap()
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
        pBenda = Prog(VS_OBJ, KEPALA + ENV + FS_BENDA)
        pLatar = Prog(VS_LATAR, KEPALA + FS_LATAR)
        pBayang = Prog(VS_BAYANG, KEPALA + FS_BAYANG)

        GLES20.glGenBuffers(vbo.size, vbo, 0)
        kiraBadan = muat(0, jaringBadan())
        kiraRoda = muat(4, jaringRoda())
        kiraCermin = muat(8, jaringCermin())
        kiraPengecas = muat(12, jaringPengecas())
        muatF(vbo[16], floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        muatF(vbo[17], floatArrayOf(-6f, 0f, -8f, 6f, 0f, -8f, -6f, 0f, 6f, 6f, 0f, 6f))
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        masaLepas = SystemClock.uptimeMillis()
    }

    private fun muat(i: Int, j: Jaring): Int {
        muatF(vbo[i], j.p)
        muatF(vbo[i + 1], j.n)
        muatF(vbo[i + 2], j.a)
        muatS(vbo[i + 3], j.idx)
        return j.idx.size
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

    // Lukis satu jaring. model = matriks dunia.
    private fun benda(pr: Prog, i: Int, kira: Int, mlm: Float, model: FloatArray) {
        GLES20.glUseProgram(pr.id)
        val a0 = atribut(pr, "aP", vbo[i], 3)
        val a1 = atribut(pr, "aN", vbo[i + 1], 3)
        val a2 = atribut(pr, "aA", vbo[i + 2], 4)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vbo[i + 3])
        Matrix.multiplyMM(mMVP, 0, mVP, 0, model, 0)
        GLES20.glUniformMatrix4fv(pr.u("uMVP"), 1, false, mMVP, 0)
        GLES20.glUniformMatrix4fv(pr.u("uM"), 1, false, model, 0)
        GLES20.glUniform3fv(pr.u("uEye"), 1, mata, 0)
        GLES20.glUniform1f(pr.u("uMalam"), mlm)
        GLES20.glUniform1f(pr.u("uBrek"), if (brek) 1f else 0f)
        GLES20.glUniform1f(pr.u("uPusing"), putar)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, kira, GLES20.GL_UNSIGNED_SHORT, 0)
        lepas(a0, a1, a2)
    }

    // cermin = -1 untuk pantulan di lantai
    private fun semua(cermin: Float, mlm: Float) {
        Matrix.setIdentityM(mM, 0)
        mM[5] = cermin
        benda(pBadan, 0, kiraBadan, mlm, mM)
        benda(pBenda, 8, kiraCermin, mlm, mM)
        if (laju < 1f) benda(pBenda, 12, kiraPengecas, mlm, mM)
        for (w in 0 until 4) {
            Matrix.setIdentityM(mM, 0)
            val sisi = if (w % 2 == 0) 1f else -1f
            mM[0] = sisi
            mM[5] = cermin
            mM[12] = sisi * TREK
            mM[13] = JEJARI * cermin
            mM[14] = if (w < 2) RODA_DEPAN else RODA_BELAKANG
            benda(pRoda, 4, kiraRoda, mlm, mM)
        }
    }

    private fun latar(mlm: Float, alfa: Float) {
        GLES20.glUseProgram(pLatar.id)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        val a0 = atribut(pLatar, "aP", vbo[16], 2)
        GLES20.glUniform1f(pLatar.u("uMalam"), mlm)
        GLES20.glUniform1f(pLatar.u("uAlfa"), alfa)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        lepas(a0)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(true)
    }

    private fun hantarTitik() {
        val t = FloatArray(6)
        for (i in 0..2) {
            val q = TITIK[i]
            val w = mVP[3] * q[0] + mVP[7] * q[1] + mVP[11] * q[2] + mVP[15]
            t[i * 2] = ((mVP[0] * q[0] + mVP[4] * q[1] + mVP[8] * q[2] + mVP[12]) / w * 0.5f + 0.5f) * lebar
            t[i * 2 + 1] = (0.5f - (mVP[1] * q[0] + mVP[5] * q[1] + mVP[9] * q[2] + mVP[13]) / w * 0.5f) * tinggi
        }
        var beza = false
        for (i in 0..5) if (abs(t[i] - titikAkhir[i]) > 0.3f) beza = true
        if (beza) {
            t.copyInto(titikAkhir)
            bilaTitik(t)
        }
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
        putar = (putar + v / 3.6f / JEJARI * dt) % (2f * Math.PI.toFloat())

        // lepas diputar dengan jari, kembali ke sudut asal
        var beza = (YAW_ASAL - yaw) % 360f
        if (beza > 180f) beza -= 360f
        if (beza < -180f) beza += 360f
        if (abs(beza) < 0.1f) yaw = YAW_ASAL
        else if (kini - masaSeret > 5000L) yaw += beza * min(1f, dt * 2.5f)
        if (yaw != YAW_ASAL || v > 0f) mintaLukis()

        val t = belah
        val asp = lebar.toFloat() / tinggi
        Matrix.perspectiveM(mP, 0, 20f, asp, 0.5f, 100f)
        mP[8] = 0.60f * t - 0.02f * (1f - t)
        mP[9] = -(0.10f * (1f - t) + 0.02f * t)
        val penuh = 1.12f + (0.70f - 1.12f) * t
        val jarak = max(4.4f * mP[0] / penuh, 11.6f)
        val yr = Math.toRadians(yaw.toDouble()).toFloat()
        val pr = Math.toRadians(9.0).toFloat()
        val ty = 0.62f
        mata[0] = jarak * sin(yr) * cos(pr)
        mata[1] = ty + jarak * sin(pr)
        mata[2] = -jarak * cos(yr) * cos(pr)
        Matrix.setLookAtM(mV, 0, mata[0], mata[1], mata[2], 0f, ty, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(mVP, 0, mP, 0, mV, 0)

        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDisable(GLES20.GL_BLEND)

        // pantulan di lantai: lukis terbalik, kemudian tutup dengan latar separa telus
        latar(mlm, 1f)
        semua(-1f, mlm)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        latar(mlm, 0.87f)

        // bayang
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(pBayang.id)
        val a0 = atribut(pBayang, "aP", vbo[17], 3)
        GLES20.glUniformMatrix4fv(pBayang.u("uMVP"), 1, false, mVP, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        lepas(a0)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)

        semua(1f, mlm)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        hantarTitik()
    }

    companion object {
        const val YAW_ASAL = 127f
        const val PANJANG = 4.70f
        const val RODA_DEPAN = 1.47f
        const val RODA_BELAKANG = -1.40f
        const val JEJARI = 0.335f
        const val TREK = 0.81f
        const val PENGECAS_X = -0.55f
        const val PENGECAS_Z = -3.55f

        private val TITIK = arrayOf(
            floatArrayOf(0f, 0.90f, 1.55f), floatArrayOf(0f, 1.46f, 0f), floatArrayOf(0f, 1.10f, -1.95f)
        )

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
  float lantai = mix(0.24, 0.02, uMalam);
  float ufuk = mix(0.40, 0.06, uMalam);
  float atas = mix(0.20, 0.02, uMalam);
  float c = r.y > 0.0 ? mix(ufuk, atas, smoothstep(0.0,0.45,r.y)) : mix(ufuk, lantai, min(1.0,-r.y*3.0));
  float softbox = smoothstep(0.62,0.72,r.y) * smoothstep(0.98,0.88,r.y) * smoothstep(0.75,0.45,abs(r.x));
  c += softbox * mix(1.5, 0.7, uMalam);
  return vec3(c, c, c*1.03);
}
vec3 matahari(){ return normalize(vec3(0.45,0.80,0.40)); }
"""

        const val FS_BADAN = """
varying vec3 vW; varying vec3 vN; varying vec4 vA; varying vec3 vL;
uniform float uBrek;
float jalur(float v, float t, float l){ return 1.0 - smoothstep(l*0.5, l, abs(v-t)); }
void main(){
  float u = vA.x; float y = vA.y; float ax = abs(vA.z); float rh = vA.w; float px = abs(vL.x); float z = vL.z;
  // lubang roda: buang permukaan, nampak bahagian dalam yang gelap
  float rd = min(length(vec2(z-1.47,y-0.335)), length(vec2(z+1.40,y-0.335)));
  if (rd < 0.385 && px > 0.45) discard;
  vec3 n = normalize(vN); vec3 v = normalize(uEye - vW);
  if (dot(n,v) < -0.15) { gl_FragColor = vec4(0.02,0.02,0.025,1.0); return; }
  vec3 l = matahari(); vec3 h = normalize(l + v);
  float nv = max(dot(n,v),0.0); float fr = 0.03 + 0.97*pow(1.0-nv,5.0);
  vec3 env = pantul(reflect(-v,n));
  vec3 base = vec3(0.008,0.009,0.012); float spec = 0.5; float refl = mix(0.02,0.42,fr); float rough = 160.0; vec3 emis = vec3(0.0);
  float jauh = length(uEye - vW); float aa = jauh * 0.00035;

  // kaca: cermin depan, bumbung dan tingkap sisi
  bool sisi = px > 0.545 + 0.42*(1.0-smoothstep(0.90,1.42,y));
  bool kabin = rh > 0.0 && u > 0.262 && u < 0.90 && y > 0.90;
  bool tepi = abs(n.x) > 0.50;
  float bawahT = 0.935 + 0.075*smoothstep(0.30,0.80,u);
  float atasT = 0.0;
  if (u > 0.30 && u < 0.86) { float q = (u-0.57)/0.265; atasT = 1.315 - 0.34*q*q - 0.02*q; }
  bool tingkap = kabin && tepi && y > bawahT && y < atasT;
  bool kacaAtas = kabin && !tepi && (u < 0.86) && rh > 0.10;
  if (tingkap || kacaAtas) {
    base = vec3(0.006,0.007,0.009); refl = mix(0.05,0.7,fr); rough = 400.0; spec = 0.4;
    if (tingkap && abs(z+0.06) < 0.045) { base = vec3(0.002); refl = 0.02; }
  } else {
    // titik cahaya pada badan
    vec2 g; float ada = 1.0;
    if (abs(n.x) > 0.62) g = vec2(z, y); else if (n.y > 0.45) g = vec2(vL.x, z); else { g = vec2(vL.x, y); }
    float jrk = 0.072;
    vec2 q = g / jrk; vec2 f = fract(q) - 0.5;
    float saiz = mix(0.0055, 0.0150, smoothstep(0.10,0.75,u));
    float t = 1.0 - smoothstep(saiz - aa, saiz + aa, length(f)*jrk);
    if (y < 0.42 && u < 0.05 || y < 0.30 || kabin && tepi && y > atasT - 0.02 && u < 0.80) ada = 0.0;
    emis = vec3(0.72,0.75,0.74) * t * ada * smoothstep(0.05,0.35,nv);
  }
  // kemasan keliling tingkap
  if (kabin && tepi && u > 0.32 && u < 0.835) {
    float k = max(jalur(y, atasT, 0.016), jalur(y, bawahT, 0.009)) * step(bawahT-0.02, y) * step(y, atasT+0.02);
    base = mix(base, vec3(0.55), k); emis *= 1.0-k;
  }
  // garis pintu dan pemegang
  if (abs(n.x) > 0.6 && y > 0.32 && y < bawahT) {
    float g = max(jalur(z, 0.83, 0.008), max(jalur(z, -0.06, 0.008), jalur(z + (y-0.6)*0.25, -0.92, 0.008)));
    base *= 1.0 - g; refl *= 1.0 - g; emis *= 1.0 - g;
    if (abs(y-0.835) < 0.013 && (abs(z-0.12) < 0.10 || abs(z+0.76) < 0.10)) { base = vec3(0.10); refl = 0.35; emis = vec3(0.0); }
  }
  // skirt bawah
  if (y < 0.29) { base = vec3(0.014); refl = 0.02 + fr*0.1; spec = 0.1; rough = 20.0; }
  // lampu depan
  float hx = (px - 0.50) / 0.36;
  float hy0 = 0.655 + 0.055*hx; float hy1 = 0.705 + 0.125*hx;
  if (z > 1.45 && hx > 0.0 && u < 0.145 && y > hy0 && y < hy1) {
    base = vec3(0.32,0.34,0.37); refl = 0.35 + fr*0.5; rough = 500.0; emis = vec3(0.0);
    float led = smoothstep(0.022,0.004,abs(y - mix(hy0,hy1,0.72)));
    emis = vec3(0.75,0.82,0.90) * (0.25 + 0.75*led) * mix(0.55,1.1,uMalam);
    if (length(vec2((hx-0.55)*0.5, (y-mix(hy0,hy1,0.35))*1.6)) < 0.045) { base = vec3(0.05); emis = vec3(0.10); }
  }
  // lampu kabus dan bibir depan
  if (u < 0.10 && px > 0.62 && y > 0.405 && y < 0.435) { base = vec3(0.25,0.17,0.08); emis = vec3(0.35,0.24,0.12); refl = 0.2; }
  if (u < 0.05 && px < 0.55 && y > 0.30 && y < 0.40) { base = vec3(0.004); refl = 0.01; spec = 0.0; emis = vec3(0.0); }
  // lampu belakang
  if (z < -1.98 && px > 0.42 && y > 0.86 && y < 0.985 && rh < 0.6) {
    base = vec3(0.25,0.01,0.01); refl = 0.12 + fr*0.4;
    emis = vec3(0.75,0.04,0.03) * (0.6 + uBrek*1.4 + uMalam*0.5) * (0.35 + 0.65*smoothstep(0.03,0.01,abs(abs(y-0.922)-0.045)));
  }
  if (u > 0.985 && px < 0.26 && y > 0.58 && y < 0.70) { base = vec3(0.55); refl = 0.05; emis = vec3(0.0); }
  float dif = max(dot(n,l),0.0);
  float nh = max(dot(n,h),0.0);
  vec3 c = base*(0.35+dif*0.9) + env*refl + vec3(spec*(pow(nh,rough)*0.8 + pow(nh,14.0)*0.012)) + emis;
  c = mix(c, c*0.45, smoothstep(0.42,0.385,rd)*0.6);
  gl_FragColor = vec4(pow(min(c,1.0), vec3(1.0/2.2)), 1.0);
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
  vec3 base = vec3(0.016); float refl = 0.015 + fr*0.08; float rough = 12.0; float sp = 0.06;
  if (rr < 0.238 && vL.x > 0.0) {
    // lima jejari lebar yang sedikit berpusar
    float s = cos((an + rr*1.6)*5.0);
    float buka = 0.05 + rr*2.2;
    float tepi = smoothstep(buka-0.10, buka+0.05, s);
    base = mix(vec3(0.004), vec3(0.085,0.087,0.095), tepi); refl = mix(0.0, 0.16 + fr*0.4, tepi); sp = 0.4*tepi; rough = 60.0;
    if (rr > 0.222) { base = vec3(0.13); refl = 0.22; sp = 0.3; }
    if (rr < 0.055) { base = vec3(0.05); refl = 0.1; sp = 0.2; }
  }
  float dif = max(dot(n,l),0.0);
  vec3 c = base*(0.35+dif)*mix(1.0,0.6,uMalam) + env*refl + vec3(sp*pow(max(dot(n,h),0.0),rough));
  gl_FragColor = vec4(pow(min(c,1.0), vec3(1.0/2.2)), 1.0);
}
"""

        const val FS_BENDA = """
varying vec3 vW; varying vec3 vN; varying vec4 vA; varying vec3 vL;
void main(){
  vec3 n = normalize(vN); vec3 v = normalize(uEye - vW); if (dot(n,v) < 0.0) n = -n;
  float nv = max(dot(n,v),0.0); float fr = 0.03 + 0.97*pow(1.0-nv,5.0);
  float dif = max(dot(n, matahari()), 0.0);
  vec3 c = vA.rgb * mix((0.45 + 0.55*dif)*mix(1.0,0.30,uMalam), 1.0, vA.w) + pantul(reflect(-v,n)) * (0.03 + fr*0.3);
  gl_FragColor = vec4(pow(min(c,1.0), vec3(1.0/2.2)), 1.0);
}
"""

        const val VS_LATAR = """
attribute vec2 aP; varying vec2 vP;
void main(){ vP = aP; gl_Position = vec4(aP, 0.0, 1.0); }
"""

        const val FS_LATAR = """
varying vec2 vP; uniform float uMalam; uniform float uAlfa;
void main(){
  float t = smoothstep(-0.9, 0.25, vP.y);
  vec3 siang = mix(vec3(0.905,0.905,0.915), vec3(0.965,0.965,0.970), t);
  vec3 gelap = mix(vec3(0.115,0.118,0.125), vec3(0.075,0.078,0.085), t);
  gl_FragColor = vec4(mix(siang, gelap, uMalam), uAlfa);
}
"""

        const val VS_BAYANG = """
attribute vec3 aP; uniform mat4 uMVP; varying vec3 vW;
void main(){ vW = aP; gl_Position = uMVP * vec4(aP, 1.0); }
"""

        const val FS_BAYANG = """
varying vec3 vW;
float kotak(vec2 p, vec2 b, float r){ vec2 d = abs(p) - b + r; return length(max(d,0.0)) - r; }
void main(){
  float d = kotak(vW.xz, vec2(0.86,2.25), 0.4);
  float a = 0.80 * (1.0 - smoothstep(-0.35, 0.10, d)) + 0.16 * (1.0 - smoothstep(-0.2, 0.9, d));
  gl_FragColor = vec4(0.0, 0.0, 0.02, min(a, 0.92));
}
"""
    }
}
