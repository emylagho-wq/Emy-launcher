package com.aku.launcher

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import java.util.Locale

// Arahan suara. Utamakan Bahasa Melayu; kalau player tiada suara Melayu/Indonesia, guna Inggeris.
class Suara(private val ctx: Context) {
    private var tts: TextToSpeech? = null
    private var sedia = false
    private var tunggu: ((Boolean) -> String)? = null
    var melayu = true
        private set
    val ada get() = sedia

    init {
        tts = TextToSpeech(ctx.applicationContext) { hasil ->
            val t = tts
            if (hasil == TextToSpeech.SUCCESS && t != null) {
                val boleh = listOf(Locale("ms", "MY"), Locale("in", "ID")).firstOrNull { runCatching { t.setLanguage(it) >= 0 }.getOrDefault(false) }
                melayu = boleh != null
                if (!melayu) runCatching { t.setLanguage(Locale.UK) }
                t.setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                )
                sedia = true
                tunggu?.let { cakap(it) }
                tunggu = null
            }
        }
    }

    // Dipanggil dari utas utama. Ayat dibina ikut bahasa yang ada.
    fun cakap(ayat: (Boolean) -> String) {
        if (!ctx.tetapan("suara_nav", true)) return
        if (!sedia) {
            tunggu = ayat
            return
        }
        tts?.speak(ayat(melayu), TextToSpeech.QUEUE_FLUSH, null, "nav")
    }

    fun tutup() {
        tts?.shutdown()
        tts = null
        sedia = false
    }
}
