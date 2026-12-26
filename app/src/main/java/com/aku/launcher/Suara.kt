package com.aku.launcher

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

// Arahan suara. Asalnya klip Bahasa Melayu dalam app (assets/suara), sebab banyak player tiada enjin suara.
// Enjin suara player hanya digunakan kalau dihidupkan dalam tetapan; ia boleh sebut nama jalan.
class Suara(private val ctx: Context) {
    private var tts: TextToSpeech? = null
    private var sedia = false
    private var ttsMelayu = false
    private var main: MediaPlayer? = null
    private var giliran = 0
    private var mulaMain = 0L
    private var tunggu: (() -> Unit)? = null    // arahan terbaru yang menunggu ayat semasa habis
    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val fokus = AudioManager.OnAudioFocusChangeListener {}
    // Saluran media: saluran navigasi selalunya senyap pada player kereta
    private val sifat = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

    private val gunaPlayer get() = sedia && ctx.tetapan("suara_player", false)
    val melayu get() = !gunaPlayer || ttsMelayu
    val senyap get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    init {
        tts = TextToSpeech(ctx.applicationContext) { hasil ->
            val t = tts
            if (hasil == TextToSpeech.SUCCESS && t != null) {
                fun boleh(l: Locale) = runCatching { t.setLanguage(l) >= 0 }.getOrDefault(false)
                ttsMelayu = boleh(Locale("ms", "MY")) || boleh(Locale("in", "ID"))
                sedia = ttsMelayu || boleh(Locale.UK) || boleh(Locale.US)
                t.setAudioAttributes(sifat)
            }
        }
    }

    // Dipanggil dari utas utama
    fun cakap(klip: List<String>, ayat: (Boolean) -> String) {
        if (!ctx.tetapan("suara_nav", true)) return
        // Jangan potong ayat yang sedang disebut. Had 8 saat kalau player tak pernah lapor tamat.
        if (main != null && SystemClock.uptimeMillis() - mulaMain < 8000) {
            tunggu = { cakap(klip, ayat) }
            return
        }
        diam()
        mulaMain = SystemClock.uptimeMillis()
        Log.i("Suara", "mula: $klip")
        if (gunaPlayer && tts?.speak(ayat(ttsMelayu), TextToSpeech.QUEUE_FLUSH, null, "nav") == TextToSpeech.SUCCESS) return
        @Suppress("DEPRECATION")
        audio.requestAudioFocus(fokus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        mainkan(listOf("ting") + klip, 0, giliran)
    }

    private fun mainkan(klip: List<String>, i: Int, id: Int) {
        if (id != giliran) return
        lepas()
        if (i >= klip.size) {
            Log.i("Suara", "siap: $klip")
            lepasFokus()
            tunggu?.let { tunggu = null; it() }
            return
        }
        val m = MediaPlayer()
        main = m
        runCatching {
            m.setAudioAttributes(sifat)
            ctx.assets.openFd("suara/${klip[i]}.ogg").use { m.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            m.setOnCompletionListener { mainkan(klip, i + 1, id) }
            m.setOnErrorListener { _, a, b -> Log.w("Suara", "gagal ${klip[i]} $a $b"); mainkan(klip, i + 1, id); true }
            m.prepare()
            m.start()
        }.onFailure {
            Log.w("Suara", "gagal ${klip[i]}", it)
            mainkan(klip, i + 1, id)
        }
    }

    private fun lepas() {
        main?.let { m -> runCatching { m.release() } }
        main = null
    }

    @Suppress("DEPRECATION")
    private fun lepasFokus() { audio.abandonAudioFocus(fokus) }

    private fun diam() {
        giliran++
        tunggu = null
        lepas()
        runCatching { tts?.stop() }
    }

    fun tutup() {
        diam()
        lepasFokus()
        tts?.shutdown()
        tts = null
        sedia = false
    }
}
