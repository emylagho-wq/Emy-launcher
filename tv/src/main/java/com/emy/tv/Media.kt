package com.emy.tv

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import kotlin.math.max

/** Lagu yang sedang dimainkan (dari app lain seperti Spotify / YouTube Music, atau radio Emy). */
class Media(
    val tajuk: String,
    val artis: String,
    val album: String,
    val seni: Bitmap?,
    val warna: Int,
    val main: Boolean,
    val pos: Long,
    val dur: Long,
    val masa: Long,
    val laju: Float,
    val app: String?,
    val pakej: String?,
) {
    /** Kedudukan semasa (ms), dianggar dari masa kemas kini terakhir. */
    fun kedudukan(): Long {
        if (dur <= 0) return 0
        val p = if (main) pos + ((SystemClock.elapsedRealtime() - masa) * laju).toLong() else pos
        return p.coerceIn(0, dur)
    }
}

/**
 * Perkhidmatan kosong: Android hanya benarkan launcher membaca "Sedang dimainkan" app lain
 * jika pengguna beri akses pemberitahuan kepada perkhidmatan ini.
 */
class PendengarMedia : NotificationListenerService()

/** Ikut sesi media aktif di TV dan laporkan perubahan. */
class SesiMedia(private val ctx: Context, private val ubah: (Media?) -> Unit) {
    private val msm = ctx.getSystemService(MediaSessionManager::class.java)
    private val komp = ComponentName(ctx, PendengarMedia::class.java)
    private val pg = Handler(Looper.getMainLooper())
    private var aktif: MediaController? = null
    private var hidup = false

    private var seniAsal: Bitmap? = null
    private var seniKecil: Bitmap? = null
    private var seniWarna = 0xFF5B6CFF.toInt()

    private val cb = object : MediaController.Callback() {
        override fun onMetadataChanged(m: MediaMetadata?) = lapor()
        override fun onPlaybackStateChanged(s: PlaybackState?) { pilih(null) }
        override fun onSessionDestroyed() { pilih(null) }
    }
    private val dengarSesi = MediaSessionManager.OnActiveSessionsChangedListener { pilih(it) }

    fun dibenarkan(): Boolean = runCatching {
        Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")?.contains(ctx.packageName) == true
    }.getOrDefault(false)

    fun mula() {
        if (hidup || !dibenarkan()) return
        runCatching {
            msm.addOnActiveSessionsChangedListener(dengarSesi, komp, pg)
            hidup = true
            pilih(null)
        }
    }

    fun henti() {
        if (hidup) runCatching { msm.removeOnActiveSessionsChangedListener(dengarSesi) }
        hidup = false
        aktif?.unregisterCallback(cb)
        aktif = null
    }

    private fun pilih(senarai: List<MediaController>?) {
        val l = (senarai ?: runCatching { msm.getActiveSessions(komp) }.getOrNull() ?: emptyList())
            .filter { it.packageName != ctx.packageName }
        val main = l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        val b = main ?: aktif?.takeIf { a -> l.any { it.sessionToken == a.sessionToken } } ?: l.firstOrNull()
        if (b?.sessionToken != aktif?.sessionToken) {
            aktif?.unregisterCallback(cb)
            aktif = b
            b?.registerCallback(cb, pg)
        }
        lapor()
    }

    private fun lapor() {
        val c = aktif
        val md = c?.metadata
        val st = c?.playbackState
        val keadaan = st?.state ?: PlaybackState.STATE_NONE
        if (c == null || md == null || keadaan == PlaybackState.STATE_NONE || keadaan == PlaybackState.STATE_STOPPED ||
            keadaan == PlaybackState.STATE_ERROR) { ubah(null); return }
        val tajuk = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return ubah(null)
        val artis = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        val album = md.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val seni = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (seni !== seniAsal) {
            seniAsal = seni
            seniKecil = seni?.let { kecilkan(it) }
            seniWarna = seniKecil?.let { warnaUtama(it) } ?: 0xFF5B6CFF.toInt()
        }
        val app = runCatching {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(c.packageName, 0)).toString()
        }.getOrNull()
        ubah(Media(
            tajuk, artis, album, seniKecil, seniWarna,
            keadaan == PlaybackState.STATE_PLAYING || keadaan == PlaybackState.STATE_BUFFERING,
            max(0L, st?.position ?: 0L), md.getLong(MediaMetadata.METADATA_KEY_DURATION),
            st?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
            st?.playbackSpeed?.takeIf { it > 0f } ?: 1f, app, c.packageName,
        ))
    }

    fun kawal(i: Int) {
        val c = aktif ?: return
        val t = c.transportControls
        when (i) {
            0 -> t.skipToPrevious()
            2 -> t.skipToNext()
            else -> if (c.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
        }
    }

    private fun kecilkan(b: Bitmap): Bitmap {
        val m = max(b.width, b.height)
        if (m <= 600) return b
        val f = 600f / m
        return Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true)
    }

    companion object {
        /** Warna paling "hidup" dalam gambar, untuk cahaya latar di belakang widget. */
        fun warnaUtama(b: Bitmap): Int {
            val k = Bitmap.createScaledBitmap(b, 24, 24, true)
            var r = 0f; var g = 0f; var bl = 0f; var w = 0f
            val hsv = FloatArray(3)
            for (y in 0 until 24) for (x in 0 until 24) {
                val p = k.getPixel(x, y)
                Color.colorToHSV(p, hsv)
                val berat = 0.05f + hsv[1] * hsv[1] * hsv[2]
                r += Color.red(p) * berat; g += Color.green(p) * berat; bl += Color.blue(p) * berat; w += berat
            }
            Color.colorToHSV(Color.rgb((r / w).toInt(), (g / w).toInt(), (bl / w).toInt()), hsv)
            hsv[1] = (hsv[1] * 1.3f).coerceAtMost(0.9f)
            hsv[2] = hsv[2].coerceIn(0.55f, 0.9f)
            return Color.HSVToColor(hsv)
        }
    }
}
