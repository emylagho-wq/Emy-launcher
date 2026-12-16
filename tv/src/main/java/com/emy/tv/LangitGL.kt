package com.emy.tv

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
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

// Langit 3D untuk tema Cuaca, dilukis oleh GPU (OpenGL ES 2.0): awan bervolume yang disinari
// matahari, cahaya atmosfera, banjaran gunung di kejauhan, hujan berlapis kedalaman, kilat yang
// menerangi awan, bintang dan bulan. Dilukis pada resolusi sederhana dan dibesarkan ke skrin.
class LangitGL(ctx: Context) : GLSurfaceView(ctx) {

    // Sasaran (dari cuaca + waktu) dan nilai semasa yang beralih perlahan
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
            Langit.Keadaan.CERAH -> s[3] = 0.32f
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
        private val lok = IntArray(10)
        private var lepas = 0L

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            program = runCatching { bina() }.getOrElse { Log.w("EmyLangit", "Shader gagal: $it"); gagal = true; 0 }
            bucu = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                .apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }
            if (program != 0) {
                val nama = arrayOf("uRes", "uT", "uSiang", "uSenja", "uMalam", "uAwan", "uHujan", "uRibut", "uKabus")
                for (i in nama.indices) lok[i] = GLES20.glGetUniformLocation(program, nama[i])
                lok[9] = GLES20.glGetAttribLocation(program, "aPos")
            }
        }

        override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
            GLES20.glViewport(0, 0, w, h)
            lok[0].let { if (program != 0) { GLES20.glUseProgram(program); GLES20.glUniform2f(it, w.toFloat(), h.toFloat()) } }
        }

        override fun onDrawFrame(gl: GL10?) {
            if (program == 0) { GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); return }
            val kini = SystemClock.uptimeMillis()
            val dt = if (lepas == 0L) 0f else ((kini - lepas) / 1000f).coerceIn(0f, 0.5f)
            lepas = kini
            // Peralihan lembut ke keadaan sasaran (~3 saat)
            val s = sasaran
            val f = 1f - exp(-dt * 1.2f)
            for (i in 0 until 7) semasa[i] += (s[i] - semasa[i]) * f
            val t = if (anim) (kini % 3_600_000L) / 1000f else 0f

            GLES20.glUseProgram(program)
            GLES20.glUniform1f(lok[1], t)
            for (i in 0 until 7) GLES20.glUniform1f(lok[2 + i], semasa[i])
            GLES20.glEnableVertexAttribArray(lok[9])
            GLES20.glVertexAttribPointer(lok[9], 2, GLES20.GL_FLOAT, false, 0, bucu)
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

    companion object {
        // Resolusi lukisan GPU; dibesarkan ke skrin penuh oleh perkakasan (awan lembut, jadi tak nampak beza)
        const val LEBAR_GL = 800
        const val TINGGI_GL = 450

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

float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float noise(vec2 p) {
  vec2 i = floor(p); vec2 f = fract(p); vec2 u = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}
float fbm(vec2 p) {
  float v = 0.0; float a = 0.5;
  mat2 m = mat2(1.6, 1.2, -1.2, 1.6);
  for (int i = 0; i < 5; i++) { v += a * noise(p); p = m * p; a *= 0.5; }
  return v;
}

void main() {
  vec2 uv = gl_FragCoord.xy / uRes;
  float asp = uRes.x / uRes.y;
  vec2 p = vec2(uv.x * asp, uv.y);

  // Langit: warna zenit dan kaki langit untuk siang, senja, malam
  vec3 zen = vec3(0.10, 0.33, 0.78) * uSiang + vec3(0.16, 0.13, 0.34) * uSenja + vec3(0.006, 0.012, 0.045) * uMalam;
  vec3 hor = vec3(0.66, 0.82, 0.96) * uSiang + vec3(1.00, 0.52, 0.26) * uSenja + vec3(0.04, 0.07, 0.15) * uMalam;
  vec3 col = mix(hor, zen, pow(clamp(uv.y, 0.0, 1.0), 0.55));
  float mendung = max(uHujan, uAwan * 0.55);
  float lum = dot(col, vec3(0.3, 0.59, 0.11));
  col = mix(col, vec3(lum) * 0.82, mendung * 0.75);
  col *= 1.0 - uRibut * 0.5;

  // Matahari / bulan
  vec2 sp = vec2(0.78 * asp, 0.74) * uSiang + vec2(0.58 * asp, 0.30) * uSenja + vec2(0.64 * asp, 0.66) * uMalam;
  float d = length(p - sp);
  vec3 sunC = mix(vec3(1.0, 0.97, 0.88), vec3(1.0, 0.72, 0.42), uSenja);
  float nampak = (1.0 - uMalam) * (1.0 - uHujan * 0.9) * (1.0 - uKabus * 0.6);
  col += sunC * (exp(-d * 2.2) * 0.35 + exp(-d * 9.0) * 0.6) * nampak;
  col += sunC * smoothstep(0.042, 0.034, d) * nampak;

  // Bintang dan bulan (malam)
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

  // Awan bervolume: dua lapisan paralaks, diputar ruang (domain warp) dan disinari ke arah matahari
  float liputan = max(mix(0.12, 0.78, uAwan), uHujan * 0.9);
  vec2 keSun = normalize(sp - p + 0.0001);
  for (int L = 0; L < 2; L++) {
    float fl = float(L);
    float sc = 1.5 + fl * 1.3;
    vec2 q = p * sc + vec2(uT * (0.010 + fl * 0.009), 0.0);
    q.y *= 2.3;
    vec2 w = vec2(fbm(q + vec2(0.0, uT * 0.008)), fbm(q + vec2(5.2, 1.3)));
    float n = fbm(q + 1.6 * w);
    float lapis = smoothstep(1.0 - liputan, 1.0 - liputan + 0.38, n) * smoothstep(0.08, 0.5, uv.y + fl * 0.12);
    float n2 = fbm(q + 1.6 * w + keSun * 0.05 * sc);
    float terang = clamp((n - n2) * 5.0 + 0.55, 0.0, 1.0);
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

  // Kilat: menerangi awan dari dalam
  if (uRibut > 0.01) {
    float kit = uT / 6.5;
    float id = floor(kit);
    float f = fract(kit) * 6.5;
    float on = step(f, 0.07) + step(0.15, f) * step(f, 0.22) * 0.7;
    vec2 lp = vec2((0.2 + 0.6 * hash(vec2(id, 3.1))) * asp, 0.78);
    col += vec3(0.78, 0.82, 1.0) * on * uRibut * (0.25 + 1.1 * exp(-length(p - lp) * 2.2));
  }

  // Banjaran gunung di kejauhan (kedalaman)
  if (uv.y < 0.34) {
    float g1 = 0.20 + 0.09 * fbm(vec2(p.x * 1.4, 2.0));
    float g2 = 0.11 + 0.06 * fbm(vec2(p.x * 2.6, 9.0));
    vec3 jauh = mix(hor * 0.62, vec3(0.03, 0.04, 0.08), uMalam);
    jauh = mix(jauh, jauh * 0.7, mendung);
    vec3 dekat = jauh * 0.55;
    col = mix(col, jauh, smoothstep(g1 + 0.004, g1 - 0.004, uv.y));
    col = mix(col, dekat, smoothstep(g2 + 0.004, g2 - 0.004, uv.y));
  }

  // Kabus
  if (uKabus > 0.01) {
    float k = fbm(p * 2.2 + vec2(uT * 0.03, 0.0));
    vec3 kc = mix(vec3(0.85, 0.87, 0.9), vec3(0.12, 0.13, 0.18), uMalam);
    col = mix(col, kc, uKabus * (0.25 + 0.55 * k) * smoothstep(0.75, 0.05, uv.y));
  }

  // Hujan: tiga lapisan kedalaman (dekat = lebih besar dan laju)
  if (uHujan > 0.01) {
    for (int L = 0; L < 3; L++) {
      float fl = float(L);
      float sc = 26.0 + fl * 26.0;
      vec2 rp = vec2(p.x * sc + p.y * sc * 0.18, p.y * sc * 0.11 + uT * (2.6 + fl * 1.2));
      vec2 sel = floor(rp);
      vec2 fr = fract(rp);
      float r = hash(sel);
      float titis = step(0.72, r) * smoothstep(0.07 - fl * 0.015, 0.0, abs(fr.x - 0.5 - (r - 0.86) * 2.0))
        * smoothstep(0.0, 0.6, fr.y) * smoothstep(1.0, 0.7, fr.y);
      col += vec3(0.72, 0.78, 0.9) * titis * uHujan * (0.32 - fl * 0.08);
    }
    col = mix(col, col * 0.88 + vec3(0.03, 0.035, 0.045), uHujan * 0.35);
  }

  // Vignet lembut
  col *= 1.0 - 0.28 * length(uv - 0.5);
  gl_FragColor = vec4(col, 1.0);
}
"""
    }
}
