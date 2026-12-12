package com.emy.tv

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// Senarai stesen radio Malaysia dari Radio Browser (radio-browser.info), direktori radio
// internet terbuka yang diselenggara komuniti. Tiada kunci API diperlukan.
object Radio {
    class Stesen(val uuid: String, val nama: String, val url: String) {
        fun json(): JSONObject = JSONObject().put("u", uuid).put("n", nama).put("l", url)
        companion object {
            fun dari(o: JSONObject) = Stesen(o.optString("u"), o.optString("n"), o.optString("l"))
        }
    }

    private const val TAG = "EmyRadio"
    private const val EJEN = "EmyTV/2 (Android TV launcher)"
    private val PELAYAN = listOf(
        "https://de1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
        "https://de2.api.radio-browser.info",
    )

    private fun ambil(alamat: String): String {
        val s = URL(alamat).openConnection() as HttpURLConnection
        s.connectTimeout = 8000
        s.readTimeout = 10000
        s.setRequestProperty("User-Agent", EJEN)
        try {
            if (s.responseCode !in 200..299) throw IllegalStateException("HTTP ${s.responseCode}")
            return s.inputStream.bufferedReader().use { it.readText() }
        } finally {
            s.disconnect()
        }
    }

    /** Cari stesen Malaysia yang paling popular. Dipanggil di benang latar. */
    fun cari(): List<Stesen> {
        for (p in PELAYAN) {
            val hasil = runCatching {
                val teks = ambil("$p/json/stations/bycountrycodeexact/MY?hidebroken=true&order=clickcount&reverse=true&limit=80")
                val arr = JSONArray(teks)
                val senarai = ArrayList<Stesen>()
                val nama = HashSet<String>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val url = o.optString("url_resolved").ifBlank { o.optString("url") }
                    val n = o.optString("name").trim().replace(Regex("\\s+"), " ")
                    if (!url.startsWith("http") || n.isBlank() || o.optInt("lastcheckok", 1) != 1) continue
                    if (!nama.add(n.lowercase())) continue
                    senarai.add(Stesen(o.optString("stationuuid"), n, url))
                    if (senarai.size >= 40) break
                }
                senarai
            }.onFailure { Log.w(TAG, "Pelayan $p gagal: $it") }.getOrNull()
            if (!hasil.isNullOrEmpty()) {
                Log.i(TAG, "Dapat ${hasil.size} stesen dari $p")
                return hasil
            }
        }
        return emptyList()
    }

    /** Beritahu direktori bahawa stesen dimainkan (membantu kedudukan stesen popular). */
    fun klik(s: Stesen) {
        if (s.uuid.isBlank()) return
        runCatching { ambil("${PELAYAN[0]}/json/url/${s.uuid}") }
    }

    fun keJson(senarai: List<Stesen>): String = JSONArray().apply { senarai.forEach { put(it.json()) } }.toString()

    fun dariJson(teks: String?): List<Stesen> = runCatching {
        val a = JSONArray(teks ?: return emptyList())
        List(a.length()) { Stesen.dari(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())
}
