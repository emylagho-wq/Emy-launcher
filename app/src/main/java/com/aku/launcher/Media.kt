package com.aku.launcher

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.view.KeyEvent

// Perkhidmatan kosong: Android perlukannya sebelum benarkan kita baca lagu yang sedang dimainkan.
class PendengarMedia : NotificationListenerService()

// Lagu semasa dari mana-mana app muzik.
class Media(private val ctx: Context, private val berubah: () -> Unit) {

    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val sesi = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val nama = ComponentName(ctx, PendengarMedia::class.java)
    private var kawal: MediaController? = null
    private var dengar = false

    var izin = false
        private set
    var tajuk: String? = null
        private set
    var artis: String? = null
        private set
    var gambar: Bitmap? = null
        private set
    val pakej: String? get() = kawal?.packageName
    val main: Boolean
        get() = kawal?.playbackState?.let { it.state == PlaybackState.STATE_PLAYING } ?: audio.isMusicActive

    private val panggil = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = baca()
        override fun onPlaybackStateChanged(state: PlaybackState?) = berubah()
        override fun onSessionDestroyed() = pilih(null)
    }
    private val senarai = MediaSessionManager.OnActiveSessionsChangedListener { pilih(it) }

    fun mula() {
        izin = runCatching {
            val s = sesi.getActiveSessions(nama)
            if (!dengar) sesi.addOnActiveSessionsChangedListener(senarai, nama)
            dengar = true
            pilih(s)
        }.isSuccess
        if (!izin) pilih(null)
    }

    fun henti() {
        if (dengar) runCatching { sesi.removeOnActiveSessionsChangedListener(senarai) }
        dengar = false
        kawal?.unregisterCallback(panggil)
        kawal = null
    }

    private fun pilih(s: List<MediaController>?) {
        kawal?.unregisterCallback(panggil)
        kawal = s?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: s?.firstOrNull()
        kawal?.registerCallback(panggil)
        baca()
    }

    private fun baca() {
        val m = kawal?.metadata
        tajuk = m?.getString(MediaMetadata.METADATA_KEY_TITLE)
        artis = m?.getString(MediaMetadata.METADATA_KEY_ARTIST)
        gambar = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        berubah()
    }

    // Butang media biasa: berfungsi walaupun izin belum diberi
    private fun kekunci(k: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, k))
    }

    fun mainJeda() {
        val t = kawal?.transportControls
        if (t == null) kekunci(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) else if (main) t.pause() else t.play()
    }

    fun depan() = kawal?.transportControls?.skipToNext() ?: kekunci(KeyEvent.KEYCODE_MEDIA_NEXT)
    fun lepas() = kawal?.transportControls?.skipToPrevious() ?: kekunci(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    // ===== Volume =====
    val senyap get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
    fun volume(arah: Int) = runCatching {
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, arah, AudioManager.FLAG_SHOW_UI)
    }
}
