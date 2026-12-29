package com.aku.launcher

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.zip.GZIPInputStream
import kotlin.concurrent.thread

// Laluan rekaan 10 km ke utara, titik setiap 1 km. Jem dari km 4 ke km 6.
class TrafikTest {
    private val tuju = Tempat("Tujuan", "", 3.0 + 10_000 / Geo.METER, 101.0)
    private val kunci = "AbCdEfGhIjKlMnOpQrStUvWxYz012345"

    private fun titik(km: Double) = """{"latitude":${3.0 + km * 1000 / Geo.METER},"longitude":101.0}"""
    private fun arahan(m: String, km: Double, masa: Int, nama: String, lagi: String = "") =
        """{"routeOffsetInMeters":0,"travelTimeInSeconds":$masa,"point":${titik(km)},"pointIndex":${km.toInt()},"maneuver":"$m","street":"$nama"$lagi}"""

    private fun rute(masa: Int = 1200, lambat: Int = 480, tahap: Int = 3, jenis: String = "JAM", tambah: String = "") = """{"summary":{"lengthInMeters":10000,"travelTimeInSeconds":$masa,"trafficDelayInSeconds":$lambat$tambah},
        "legs":[{"points":[${(0..10).joinToString { titik(it.toDouble()) }}]}],
        "sections":[{"startPointIndex":4,"endPointIndex":6,"sectionType":"TRAFFIC","simpleCategory":"$jenis","delayInSeconds":$lambat,"magnitudeOfDelay":$tahap}],
        "guidance":{"instructions":[${arahan("DEPART", 0.0, 0, "Jalan A")},${arahan("FOLLOW", 1.0, 60, "Jalan A")},${arahan("TURN_LEFT", 2.0, 120, "Jalan B")},
        ${arahan("ROUNDABOUT_CROSS", 8.5, 1100, "", ""","roundaboutExitNumber":2,"roadNumbers":["E1"]""")},${arahan("ARRIVE_LEFT", 10.0, masa, "")}]}}"""

    private val permintaan = ArrayList<Pair<String, String>>()
    private var balasan = 200 to """{"routes":[${rute()}]}"""
    private val pura = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
    private val trafik = Trafik(kunci, "http://127.0.0.1:${pura.localPort}")

    init {
        thread(isDaemon = true) { while (!pura.isClosed) runCatching { pura.accept().use { balas(it) } } }
    }

    private fun balas(s: Socket) {
        val i = s.getInputStream().buffered()
        fun baris(): String { val b = StringBuilder(); while (true) { val c = i.read(); if (c < 0 || c == 10) return b.toString().trim(); b.append(c.toChar()) } }
        val u = baris().split(' ')[1]
        var n = 0
        while (true) { val b = baris(); if (b.isEmpty()) break; if (b.startsWith("content-length:", true)) n = b.substringAfter(':').trim().toInt() }
        val badan = ByteArray(n) { i.read().toByte() }
        permintaan.add(u to if (n > 0) GZIPInputStream(badan.inputStream()).bufferedReader().readText() else "")
        val (kod, j) = balasan
        s.getOutputStream().apply { write("HTTP/1.1 $kod X\r\nContent-Length: ${j.toByteArray().size}\r\nConnection: close\r\n\r\n$j".toByteArray()); flush() }
    }

    @After fun tutup() = pura.close()

    private fun laluan(s: String = rute()) = Trafik.laluan(JSONObject(s), tuju)
    private fun Navigasi.di(km: Double) = kemas(3.0 + km * 1000 / Geo.METER, 101.0, 0f, 5f)

    @Test fun bacaLaluanDanJem() {
        val l = laluan()
        assertEquals(10_000.0, l.jarak, 5.0)
        assertEquals(1200.0, l.masa, 0.0)
        assertTrue(l.trafik)
        assertEquals(listOf("depart", "turn", "roundabout", "arrive"), l.langkah.map { it.jenis })
        assertEquals(2, l.langkah[2].keluar)
        assertEquals("E1", l.langkah[2].nama)
        assertEquals(8500.0, l.langkah[2].mula, 5.0)
        assertEquals("Jalan B", l.melalui)
        val j = l.jem.single()
        assertEquals(4000.0, j.dari, 5.0)
        assertEquals(6000.0, j.ke, 5.0)
        assertTrue(j.berat)
        val (la, _) = l.potong(4500.0, 6000.0)
        assertEquals(3.0 + 4500 / Geo.METER, la.first(), 1e-5)
        assertEquals(3.0 + 6000 / Geo.METER, la.last(), 1e-5)
        assertEquals(4, laluan(rute(tahap = 4, jenis = "ROAD_CLOSURE")).jem[0].tahap)
    }

    @Test fun titikBerulangTakGanjakkanJem() {
        val l = laluan(rute().replaceFirst(titik(2.0), titik(2.0) + "," + titik(2.0)))      // indeks 4 kini = km 3
        assertEquals(3000.0, l.jem[0].dari, 5.0)
    }

    @Test fun jemSemasaMemandu() {
        val n = Navigasi(laluan())
        n.di(1.0)
        assertEquals(480.0, n.bakiLambat, 1.0)
        assertNull(n.sebutJem())                    // 3 km lagi
        n.di(3.0)
        val s = n.sebutJem()!!
        assertEquals("jem", s.klip.last())
        assertTrue(s.ayat, s.ayat.contains("8 minutes delay"))
        assertNull(n.sebutJem())                    // sekali sahaja
        n.di(5.0)
        assertEquals(240.0, n.bakiLambat, 2.0)
        n.di(7.0)
        assertEquals(0.0, n.bakiLambat, 0.0)
        assertNull(n.jemDepan())
    }

    @Test fun masaIkutTrafikTerkini() {
        val n = Navigasi(laluan())
        n.di(2.0)
        assertEquals(1080.0, n.bakiMasa, 2.0)
        n.kemasTrafik(Trafik.laluan(JSONObject(rute(masa = 2160, lambat = 900)), tuju), 2000.0)
        assertEquals(2160.0, n.bakiMasa, 5.0)
        assertEquals(6000.0, n.jem[0].dari, 5.0)
    }

    @Test fun semakMintaJalanLain() {
        balasan = 200 to """{"routes":[${rute()},${rute(masa = 700, lambat = 0, tambah = ""","planningReason":"Blockage","deviationDistance":900""")}]}"""
        val r = trafik.semak(doubleArrayOf(3.0, 3.01, 3.02), doubleArrayOf(101.0, 101.0, 101.0), tuju)
        assertEquals(1200.0, r.kini.masa, 0.0)
        assertEquals(700.0, r.lain!!.masa, 0.0)
        assertTrue(r.lain!!.tersekat)
        assertEquals(900.0, r.lain!!.cabang, 0.0)
        val (u, b) = permintaan.single()
        assertTrue(u, u.startsWith("/routing/1/calculateRoute/3.000000,101.000000:3.020000,101.000000/json?") && u.contains("alternativeType=betterRoute") && u.contains("traffic=true"))
        assertEquals(3, JSONObject(b).getJSONArray("supportingPoints").length())
        balasan = 200 to """{"routes":[${rute()}]}"""
        assertNull(trafik.semak(doubleArrayOf(3.0, 3.01), doubleArrayOf(101.0, 101.0), tuju).lain)
    }

    private fun ralat(f: () -> Unit): String = try { f(); fail(); "" } catch (e: Trafik.Ralat) { e.message!! }

    @Test fun ralatTakDedahKunci() {
        balasan = 403 to "{}"
        assertTrue(ralat { trafik.uji() }.contains("Kunci"))
        balasan = 429 to "{}"
        assertTrue(ralat { trafik.uji() }.contains("Had"))
        val e = ralat { Trafik(kunci, "http://127.0.0.1:1").uji() }
        assertTrue(e, e.contains("internet") && !e.contains(kunci))
    }

    @Test fun cariKunci() {
        assertEquals(kunci, Trafik.cariKunci("My API Key\n$kunci  Copy"))
        assertNull(Trafik.cariKunci("abc123"))
    }

    @Test fun lamanPhone() {
        var dapat: String? = null
        val l = LamanTrafik("rahsia", InetAddress.getLoopbackAddress()) { trafik.uji(); dapat = it }
        fun buka(badan: String?): String {
            val c = URL("http://127.0.0.1:${l.port}/rahsia").openConnection() as HttpURLConnection
            if (badan != null) { c.doOutput = true; c.outputStream.use { it.write(badan.toByteArray()) } }
            return c.inputStream.bufferedReader().readText()
        }
        assertTrue(buka(null).contains("developer.tomtom.com"))
        assertTrue(buka("t=hai").contains("Kunci tak jumpa"))
        balasan = 401 to "{}"
        assertTrue(buka("t=$kunci").contains("salah"))
        assertNull(dapat)
        balasan = 200 to """{"routes":[${rute()}]}"""
        assertTrue(buka("t=$kunci").contains("Siap"))
        assertEquals(kunci, dapat)
        l.tutup()
    }

    @Test fun sebutWaktu() {
        assertEquals(listOf("anggar", "j5", "t45", "pm"), Arahan.waktu(17, 44).klip)
        assertEquals(listOf("anggar", "j12", "am"), Arahan.waktu(23, 59).klip)
        assertEquals(listOf("anggar", "j12", "t05", "pm"), Arahan.waktu(12, 5).klip)
        assertEquals("You should arrive around 9:05 AM", Arahan.waktu(9, 4).ayat)
    }

    // Semua klip yang disebut mesti wujud
    @Test fun klipAda() {
        val f = java.io.File("src/main/assets/suara")
        val k = (0..23).flatMap { j -> (0..59).flatMap { Arahan.waktu(j, it).klip } }.toSet() + listOf("jem", "tutup", "laju", "tukar")
        assertNotNull(f.list())
        for (x in k) assertFalse(x, !java.io.File(f, "$x.ogg").exists())
    }
}
