package com.emy.tv

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.exp
import kotlin.math.floor
import kotlin.random.Random

// Langit 3D untuk tema Cuaca, dilukis oleh GPU (OpenGL ES 2.0).
//
// Supaya ringan di TV, bentuk awan (hingar fbm berputar) dan garis-garis hujan dikira SEKALI
// sahaja ke dalam tekstur semasa mula. Setiap bingkai GPU hanya menggerak dan menggabungkan
// tekstur itu (kira-kira 15 bacaan tekstur setiap piksel), seperti cara langit dalam permainan.
class LangitGL(ctx: Context) : GLSurfaceView(ctx) {

    @Volatile private var sasaran = FloatArray(7)   // siang, senja, malam, awan, hujan, ribut, kabus
    private val semasa = FloatArray(7)
    @Volatile var anim = true
    @Volatile var gagal = false
        private set
    private val tik = Handler(Looper.getMainLooper())
    private var berjalan = false
    private var adaSasaran = false

    private val ulang = object : Runnable {
        override fun run() {
            if (!berjalan) return
            requestRender()
            tik.postDelayed(this, if (anim) 33L else 500L)
        }
    }

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        holder.setFixedSize(LEBAR_GL, TINGGI_GL)
        setRenderer(Pelukis())
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun setLangit(k: Langit.Keadaan, m: Langit.Masa) {
        val s = FloatArray(7)
        when (m) {
            Langit.Masa.SIANG -> s[0] = 1f
            Langit.Masa.SENJA -> s[1] = 1f
            Langit.Masa.MALAM -> s[2] = 1f
        }
        when (k) {
            Langit.Keadaan.CERAH -> s[3] = 0.42f
            Langit.Keadaan.BERAWAN -> s[3] = 0.75f
            Langit.Keadaan.HUJAN -> { s[3] = 0.9f; s[4] = 1f }
            Langit.Keadaan.RIBUT -> { s[3] = 1f; s[4] = 1f; s[5] = 1f }
            Langit.Keadaan.KABUS -> { s[3] = 0.4f; s[6] = 1f }
        }
        if (!s.contentEquals(sasaran)) {
            sasaran = s
            if (!adaSasaran) { s.copyInto(semasa); adaSasaran = true }
            requestRender()
        }
    }

    fun mula() {
        if (berjalan) return
        berjalan = true
        onResume()
        tik.post(ulang)
    }

    fun henti() {
        berjalan = false
        tik.removeCallbacks(ulang)
        onPause()
    }

    private inner class Pelukis : Renderer {
        private var program = 0
        private lateinit var bucu: FloatBuffer
        private val u = HashMap<String, Int>()
        private var aPos = 0
        private var lepas = 0L

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            program = runCatching { bina() }.getOrElse { Log.w("EmyLangit", "Shader gagal: $it"); gagal = true; 0 }
            bucu = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                .apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }
            if (program == 0) return
            for (n in listOf("uRes", "uT", "uSiang", "uSenja", "uMalam", "uAwan", "uHujan", "uRibut", "uKabus",
                    "uOffAwan", "uOffHujan", "uKilat", "uTexAwan", "uTexHujan")) u[n] = GLES20.glGetUniformLocation(program, n)
            aPos = GLES20.glGetAttribLocation(program, "aPos")
            // Tekstur awan dan hujan (dijana sekali, disimpan untuk penciptaan semula permukaan)
            val tex = IntArray(2)
            GLES20.glGenTextures(2, tex, 0)
            muatTekstur(tex[0], Tekstur.awan(), 0)
            muatTekstur(tex[1], Tekstur.hujan(), 1)
            GLES20.glUseProgram(program)
            GLES20.glUniform1i(u["uTexAwan"]!!, 0)
            GLES20.glUniform1i(u["uTexHujan"]!!, 1)
        }

        private fun muatTekstur(id: Int, b: Bitmap, unit: Int) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0)
        }

        override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
            GLES20.glViewport(0, 0, w, h)
            if (program != 0) { GLES20.glUseProgram(program); GLES20.glUniform2f(u["uRes"]!!, w.toFloat(), h.toFloat()) }
        }

        private fun fr(x: Double) = (x - floor(x)).toFloat()

        override fun onDrawFrame(gl: GL10?) {
            if (program == 0) { GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); return }
            val kini = SystemClock.uptimeMillis()
            val dt = if (lepas == 0L) 0f else ((kini - lepas) / 1000f).coerceIn(0f, 0.5f)
            lepas = kini
            val s = sasaran
            val f = 1f - exp(-dt * 1.2f)
            for (i in 0 until 7) semasa[i] += (s[i] - semasa[i]) * f
            // Masa dikira di CPU dalam double, dihantar sebagai pecahan kecil supaya tepat pada GPU
            val t = if (anim) (kini % 86_400_000L) / 1000.0 else 0.0

            GLES20.glUseProgram(program)
            GLES20.glUniform1f(u["uT"]!!, (t % 600.0).toFloat())
            GLES20.glUniform1f(u["uSiang"]!!, semasa[0]); GLES20.glUniform1f(u["uSenja"]!!, semasa[1])
            GLES20.glUniform1f(u["uMalam"]!!, semasa[2]); GLES20.glUniform1f(u["uAwan"]!!, semasa[3])
            GLES20.glUniform1f(u["uHujan"]!!, semasa[4]); GLES20.glUniform1f(u["uRibut"]!!, semasa[5])
            GLES20.glUniform1f(u["uKabus"]!!, semasa[6])
            // Anjakan awan: lapisan jauh, lapisan dekat, butiran halus
            GLES20.glUniform4f(u["uOffAwan"]!!, fr(t * 0.0045), fr(t * 0.0080), fr(t * 0.0110), fr(t * 0.0020))
            // Anjakan hujan: empat lapisan kedalaman (dekat paling laju)
            GLES20.glUniform4f(u["uOffHujan"]!!, fr(t * 1.75), fr(t * 1.30), fr(t * 0.98), fr(t * 0.72))
            // Kilat (dikira di CPU): kuat dan kedudukan
            var kilat = 0f
            var kx = 0.5f
            if (semasa[5] > 0.01f && anim) {
                val kit = t / 6.5
                val id = floor(kit).toInt()
                val f2 = (kit - id) * 6.5
                kilat = (if (f2 < 0.07) 1f else 0f) + (if (f2 > 0.15 && f2 < 0.22) 0.7f else 0f)
                kx = 0.2f + 0.6f * Random(id).nextFloat()
            }
            GLES20.glUniform2f(u["uKilat"]!!, kilat * semasa[5], kx)

            GLES20.glEnableVertexAttribArray(aPos)
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, bucu)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        private fun shader(jenis: Int, kod: String): Int {
            val sh = GLES20.glCreateShader(jenis)
            GLES20.glShaderSource(sh, kod)
            GLES20.glCompileShader(sh)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(sh, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) throw IllegalStateException(GLES20.glGetShaderInfoLog(sh))
            return sh
        }

        private fun bina(): Int {
            val p = GLES20.glCreateProgram()
            GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, BUCU))
            GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, SERPIHAN))
            GLES20.glLinkProgram(p)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
            if (ok[0] == 0) throw IllegalStateException(GLES20.glGetProgramInfoLog(p))
            return p
        }
    }

    // Tekstur yang dijana sekali di CPU (berulang tanpa sambungan / tileable)
    private object Tekstur {
        private var awanB: Bitmap? = null
        private var hujanB: Bitmap? = null

        private fun hash(x: Int, y: Int, benih: Int): Float {
            var h = x * 374761393 + y * 668265263 + benih * 982451653
            h = (h xor (h ushr 13)) * 1274126177
            h = h xor (h ushr 16)
            return (h and 0xFFFFFF) / 16777215f
        }

        // Hingar nilai berkala (tempoh p) supaya tekstur bersambung di tepi
        private fun hingar(x: Float, y: Float, p: Int, benih: Int): Float {
            val ix = floor(x).toInt()
            val iy = floor(y).toInt()
            val fx = x - ix
            val fy = y - iy
            val ux = fx * fx * (3 - 2 * fx)
            val uy = fy * fy * (3 - 2 * fy)
            fun h(a: Int, b: Int) = hash(Math.floorMod(a, p), Math.floorMod(b, p), benih)
            val a = h(ix, iy) + (h(ix + 1, iy) - h(ix, iy)) * ux
            val b = h(ix, iy + 1) + (h(ix + 1, iy + 1) - h(ix, iy + 1)) * ux
            return a + (b - a) * uy
        }

        private fun fbm(x: Float, y: Float, asas: Int, benih: Int, oktaf: Int = 5): Float {
            var v = 0f; var a = 0.5f; var fx = x; var fy = y; var p = asas
            for (i in 0 until oktaf) {
                v += a * hingar(fx, fy, p, benih + i * 17)
                fx *= 2f; fy *= 2f; p *= 2; a *= 0.5f
            }
            return v
        }

        fun awan(): Bitmap {
            awanB?.let { return it }
            val n = 256
            val asas = 4
            val rr = FloatArray(n * n); val gg = FloatArray(n * n); val bb = FloatArray(n * n)
            for (y in 0 until n) for (x in 0 until n) {
                val u = x.toFloat() / n * asas
                val v = y.toFloat() / n * asas
                // Ruang diputar (domain warp) supaya bentuk awan berkepul dan semula jadi
                val wx = fbm(u, v, asas, 11, 4)
                val wy = fbm(u + 5.2f, v + 1.3f, asas, 23, 4)
                val r = fbm(u + 1.7f * wx, v + 1.7f * wy, asas, 37)
                val g = fbm(u * 1f + 2.3f * wy, v + 2.3f * wx, asas, 53)
                val b = fbm(u * 2f, v * 2f, asas * 2, 71, 4)
                val i = y * n + x
                rr[i] = r; gg[i] = g; bb[i] = b
            }
            // Regang julat supaya penuh 0..1 (fbm biasanya berkumpul sekitar 0.5)
            regang(rr); regang(gg); regang(bb)
            val px = IntArray(n * n) { i -> (0xFF shl 24) or (c(rr[i]) shl 16) or (c(gg[i]) shl 8) or c(bb[i]) }
            return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).also { awanB = it }
        }

        private fun regang(a: FloatArray) {
            val t = a.sorted()
            val lo = t[(t.size * 0.01f).toInt()]
            val hi = t[(t.size * 0.99f).toInt()]
            for (i in a.indices) a[i] = ((a[i] - lo) / (hi - lo)).coerceIn(0f, 1f)
        }

        private fun c(v: Float) = (v.coerceIn(0f, 1f) * 255).toInt()

        fun hujan(): Bitmap {
            hujanB?.let { return it }
            val w = 256
            val h = 256
            val lum = FloatArray(w * h)
            val r = Random(5)
            // Ratusan garis hujan halus: panjang, kecerahan dan ketebalan berbeza, pudar di hujung
            repeat(300) {
                val x0 = r.nextInt(w)
                val y0 = r.nextInt(h)
                val panjang = 18 + r.nextInt(70)
                val kuat = 0.2f + r.nextFloat() * 0.8f
                val tebal = if (r.nextFloat() < 0.15f) 2 else 1
                for (i in 0 until panjang) {
                    val t = i / panjang.toFloat()
                    val a = kuat * (t * t) * (1f - 0.35f * t) // ekor pudar, kepala lebih terang
                    for (dx in 0 until tebal) {
                        val xx = (x0 + dx) % w
                        val yy = Math.floorMod(y0 - i, h)
                        val idx = yy * w + xx
                        lum[idx] = maxOf(lum[idx], a * (if (dx == 0) 1f else 0.5f))
                    }
                }
            }
            val px = IntArray(w * h) { i -> val v = c(lum[i]); (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
            return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).also { hujanB = it }
        }
    }

    companion object {
        // Resolusi lukisan GPU; dibesarkan ke skrin penuh oleh perkakasan
        const val LEBAR_GL = 640
        const val TINGGI_GL = 360

        private const val BUCU = """
attribute vec2 aPos;
void main() { gl_Position = vec4(aPos, 0.0, 1.0); }
"""

        private const val SERPIHAN = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec2 uRes;
uniform float uT, uSiang, uSenja, uMalam, uAwan, uHujan, uRibut, uKabus;
uniform vec4 uOffAwan, uOffHujan;
uniform vec2 uKilat;
uniform sampler2D uTexAwan, uTexHujan;

float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }

void main() {
  vec2 uv = gl_FragCoord.xy / uRes;
  float asp = uRes.x / uRes.y;
  vec2 p = vec2(uv.x * asp, uv.y);

  // Langit: cahaya atmosfera zenit / kaki langit
  vec3 zen = vec3(0.10, 0.33, 0.78) * uSiang + vec3(0.16, 0.13, 0.34) * uSenja + vec3(0.006, 0.012, 0.045) * uMalam;
  vec3 hor = vec3(0.66, 0.82, 0.96) * uSiang + vec3(1.00, 0.52, 0.26) * uSenja + vec3(0.04, 0.07, 0.15) * uMalam;
  vec3 col = mix(hor, zen, pow(clamp(uv.y, 0.0, 1.0), 0.55));
  float mendung = max(uHujan, uAwan * 0.55);
  col = mix(col, vec3(dot(col, vec3(0.3, 0.59, 0.11))) * 0.82, mendung * 0.75);
  col *= 1.0 - uRibut * 0.5;

  // Matahari / bulan
  vec2 sp = vec2(0.78 * asp, 0.74) * uSiang + vec2(0.58 * asp, 0.30) * uSenja + vec2(0.64 * asp, 0.66) * uMalam;
  float d = length(p - sp);
  vec3 sunC = mix(vec3(1.0, 0.97, 0.88), vec3(1.0, 0.72, 0.42), uSenja);
  float nampak = (1.0 - uMalam) * (1.0 - uHujan * 0.9) * (1.0 - uKabus * 0.6);
  col += sunC * (exp(-d * 2.2) * 0.35 + exp(-d * 9.0) * 0.6) * nampak;
  col += sunC * smoothstep(0.042, 0.034, d) * nampak;

  if (uMalam > 0.01) {
    vec2 g = p * 170.0;
    float s = hash(floor(g));
    float bin = step(0.994, s) * smoothstep(0.45, 0.0, length(fract(g) - 0.5));
    bin *= 0.55 + 0.45 * sin(uT * 2.3 + s * 60.0);
    col += vec3(bin) * uMalam * (1.0 - mendung) * smoothstep(0.22, 0.5, uv.y);
    float bulan = smoothstep(0.034, 0.030, d) * (1.0 - smoothstep(0.030, 0.026, length(p - sp - vec2(0.016, 0.010))));
    float tampak = uMalam * (1.0 - uHujan * 0.85);
    col = mix(col, vec3(0.93, 0.95, 1.0), bulan * tampak);
    col += vec3(0.55, 0.65, 1.0) * exp(-d * 5.0) * 0.16 * tampak;
  }

  // Awan bervolume dari tekstur: dua lapisan paralaks + butiran, disinari ke arah matahari
  float liputan = max(mix(0.12, 0.78, uAwan), uHujan * 0.9);
  vec2 keSun = normalize(sp - p + 0.0001);
  for (int L = 0; L < 2; L++) {
    float fl = float(L);
    float sc = 0.42 + fl * 0.34;
    vec2 q = vec2(p.x, p.y * 1.7) * sc + vec2(fl < 0.5 ? uOffAwan.x : uOffAwan.y, fl * 0.37);
    vec2 q2 = q * 2.1 + vec2(uOffAwan.z, uOffAwan.w + 0.5);
    float n = texture2D(uTexAwan, q).r * 0.72 + texture2D(uTexAwan, q2).g * 0.28;
    vec2 o = keSun * 0.018;
    float n2 = texture2D(uTexAwan, q + o).r * 0.72 + texture2D(uTexAwan, q2 + o * 2.0).g * 0.28;
    float lapis = smoothstep(1.0 - liputan, 1.0 - liputan + 0.28, n) * smoothstep(0.08, 0.5, uv.y + fl * 0.12);
    float terang = clamp((n - n2) * 6.0 + 0.55, 0.0, 1.0);
    vec3 cTerang = mix(vec3(1.0), sunC * vec3(1.05, 0.92, 0.85), uSenja * 0.8);
    vec3 cGelap = mix(vec3(0.56, 0.60, 0.68), vec3(0.42, 0.28, 0.36), uSenja);
    cTerang = mix(cTerang, vec3(0.22, 0.25, 0.36), uMalam);
    cGelap = mix(cGelap, vec3(0.05, 0.06, 0.10), uMalam);
    vec3 cc = mix(cGelap, cTerang, terang);
    cc = mix(cc, cc * vec3(0.58, 0.58, 0.66), uHujan);
    cc *= 1.0 - uRibut * 0.35;
    cc += sunC * exp(-d * 4.5) * 0.7 * nampak * (1.0 - lapis);
    col = mix(col, cc, lapis * (0.92 - fl * 0.2));
  }

  // Kilat menerangi awan dari dalam
  if (uKilat.x > 0.01) {
    vec2 lp = vec2(uKilat.y * asp, 0.78);
    col += vec3(0.78, 0.82, 1.0) * uKilat.x * (0.25 + 1.1 * exp(-length(p - lp) * 2.2));
  }

  // Banjaran gunung di kejauhan
  if (uv.y < 0.34) {
    float g1 = 0.20 + 0.10 * texture2D(uTexAwan, vec2(p.x * 0.16, 0.13)).b;
    float g2 = 0.11 + 0.07 * texture2D(uTexAwan, vec2(p.x * 0.29, 0.71)).b;
    vec3 jauh = mix(hor * 0.62, vec3(0.03, 0.04, 0.08), uMalam);
    jauh = mix(jauh, jauh * 0.7, mendung);
    col = mix(col, jauh, smoothstep(g1 + 0.004, g1 - 0.004, uv.y));
    col = mix(col, jauh * 0.55, smoothstep(g2 + 0.004, g2 - 0.004, uv.y));
  }

  // Kabus
  if (uKabus > 0.01) {
    float k = texture2D(uTexAwan, p * 0.5 + vec2(uOffAwan.x * 3.0, 0.2)).g;
    vec3 kc = mix(vec3(0.85, 0.87, 0.9), vec3(0.12, 0.13, 0.18), uMalam);
    col = mix(col, kc, uKabus * (0.25 + 0.55 * k) * smoothstep(0.75, 0.05, uv.y));
  }

  // Hujan: empat lapisan garis halus dari tekstur (dekat = lebih besar, laju dan kabur)
  if (uHujan > 0.01) {
    float angin = 0.55 + 0.6 * texture2D(uTexAwan, vec2(p.x * 0.25 - uOffAwan.y * 6.0, uOffAwan.x * 4.0)).g;
    vec3 rc = mix(vec3(0.78, 0.82, 0.9), vec3(0.55, 0.6, 0.75), uMalam);
    float hj = 0.0;
    for (int L = 0; L < 4; L++) {
      float fl = float(L);
      float sc = 1.1 + fl * 0.95;
      float off = fl < 0.5 ? uOffHujan.x : (fl < 1.5 ? uOffHujan.y : (fl < 2.5 ? uOffHujan.z : uOffHujan.w));
      vec2 rq = vec2((p.x + p.y * 0.16) * sc + fl * 0.37, p.y * sc * 0.32 + off);
      float w = fl < 0.5 ? 0.55 : (fl < 1.5 ? 0.32 : (fl < 2.5 ? 0.18 : 0.1));
      hj += texture2D(uTexHujan, rq).r * w;
    }
    col += rc * hj * uHujan * angin * (0.55 + uRibut * 0.25);
    // Kabus hujan di kaki langit
    col = mix(col, mix(hor, vec3(0.6, 0.63, 0.7), 0.6) * (1.0 - uMalam * 0.8), uHujan * 0.3 * smoothstep(0.5, 0.0, uv.y));
  }

  col *= 1.0 - 0.28 * length(uv - 0.5);
  gl_FragColor = vec4(col, 1.0);
}
"""
    }
}
