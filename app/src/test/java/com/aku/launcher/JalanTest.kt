package com.aku.launcher

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

// Laluan lurus 20 km ke utara
class JalanTest {
    private val k = 1000 / Geo.METER
    private fun laluan() = Laluan(
        DoubleArray(21) { 3.0 + it * k }, DoubleArray(21) { 101.0 },
        listOf(Langkah(0.0, 0.0, "depart", "", "", 0), Langkah(20_000.0, 900.0, "arrive", "", "", 0)), 900.0, Tempat("Tuju", "", 3.0 + 20 * k, 101.0)
    )
    private fun b(j: Char, km: Double, timur: Double, ada: String = "", nama: String = "X") = "$j\t${3.0 + km * k}\t${101.0 + timur / Geo.METER}\t$ada\t$nama"
    private val jalan = Jalan(listOf(
        b('T', 5.0, 3.0, nama = "Tol Uji"), b('T', 5.01, -8.0, nama = "Tol Uji"),       // dua lorong, satu plaza
        b('T', 7.0, 60.0, nama = "Tol sebelah"),
        b('R', 10.0, -90.0, "mp", "R&R Kiri"), b('R', 12.0, 90.0, "", "R&R Kanan"),      // kanan = arah bertentangan
        b('K', 15.0, -6.0, "110", "AES"), "rosak"
    ).joinToString("\n"))

    @Test fun hanyaYangPadaLaluan() {
        val h = jalan.padaLaluan(laluan())
        assertEquals(listOf("Tol Uji", "R&R Kiri", "AES"), h.map { it.apa.nama })
        assertEquals(5000.0, h[0].di, 15.0)
        assertEquals("petrol, food", h[1].apa.kemudahan)
    }

    @Test fun arahBalikDapatRnrSebelahLagi() {
        val l = laluan()
        val balik = Laluan(l.lat.reversedArray(), l.lon, l.langkah, l.masa, l.tuju)
        assertTrue(jalan.padaLaluan(balik).any { it.apa.nama == "R&R Kanan" })
        assertFalse(jalan.padaLaluan(balik).any { it.apa.nama == "R&R Kiri" })
    }

    @Test fun sebutSekali() {
        val l = laluan().also { jalan.isi(it) }
        val n = Navigasi(l)
        fun di(km: Double) = n.kemas(3.0 + km * k, 101.0, 0f, 5f)
        di(1.0)
        assertNull(n.sebutPerkara())
        di(3.5)
        assertEquals(listOf("k15", "tol"), n.sebutPerkara()!!.klip)
        assertNull(n.sebutPerkara())
        di(14.6)
        assertEquals("kamera", n.sebutPerkara()!!.klip.last())
    }

    @Test fun dataSebenar() {
        val j = Jalan(File("src/main/assets/jalan.txt").readText())
        assertTrue(j.semua.count { it.jenis == 'T' } > 400 && j.semua.count { it.jenis == 'R' } > 200 && j.semua.count { it.jenis == 'K' } > 200)
        assertTrue(j.dekat('T', 1.5542, 103.7012, 3).any { it.nama == "Tol Kempas" })
        JSONObject(j.geojson())
        for (x in listOf("tol", "rnr", "kamera")) assertTrue(File("src/main/assets/suara/$x.ogg").exists())
    }

    @Test fun klipJalan() {
        assertArrayEquals(floatArrayOf(0f, -10f, 0f, 20f), Simpang.klip(0f, -900f, 0f, 900f, 15f, -10f, 20f)!!, 0.01f)
        assertNull(Simpang.klip(50f, -900f, 50f, 900f, 15f, -10f, 20f))
        assertArrayEquals(floatArrayOf(1f, 1f, 2f, 2f), Simpang.klip(1f, 1f, 2f, 2f, 15f, -10f, 20f)!!, 0.01f)
    }

    @Test fun lorongOsrm() {
        val l = Laluan.dariOsrm(JSONObject("""{"routes":[{"legs":[{"steps":[
            {"duration":60,"name":"A","maneuver":{"type":"depart"},"geometry":{"coordinates":[[101.0,3.0],[101.0,3.01]]}},
            {"duration":30,"name":"B","maneuver":{"type":"turn","modifier":"left"},"intersections":[{"lanes":[{"valid":true,"indications":["left"]},{"valid":false,"indications":["straight"]}]}],"geometry":{"coordinates":[[101.0,3.01],[100.99,3.01]]}},
            {"duration":0,"name":"","maneuver":{"type":"arrive"},"geometry":{"coordinates":[[100.99,3.01],[100.99,3.01]]}}]}]}]}"""), Tempat("", "", 3.01, 100.99))
        assertEquals(listOf("left" to true, "straight" to false), l.langkah[1].lorong.map { it.arah to it.ikut })
        assertTrue(Arahan.simpang(l.langkah[1]))
        assertFalse(Arahan.simpang(l.langkah[2]))
    }

    @Test fun lorongTomtom() {
        val t = { i: Int -> """{"latitude":${3.0 + i * k},"longitude":101.0}""" }
        val l = Trafik.laluan(JSONObject("""{"summary":{"travelTimeInSeconds":300},"legs":[{"points":[${(0..5).joinToString { t(it) }}]}],
            "sections":[{"startPointIndex":2,"endPointIndex":3,"sectionType":"LANES","lanes":[{"directions":["STRAIGHT"]},{"directions":["STRAIGHT","SLIGHT_RIGHT"],"follow":"SLIGHT_RIGHT"}]}],
            "guidance":{"instructions":[{"travelTimeInSeconds":100,"point":${t(3)},"pointIndex":3,"maneuver":"KEEP_RIGHT"}]}}"""), Tempat("", "", 3.0 + 5 * k, 101.0))
        assertEquals(listOf("straight" to false, "slight right" to true), l.langkah.first { it.jenis == "fork" }.lorong.map { it.arah to it.ikut })
        assertTrue(l.jem.isEmpty())
    }
}
