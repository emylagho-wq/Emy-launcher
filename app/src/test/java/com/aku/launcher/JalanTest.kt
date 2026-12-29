package com.aku.launcher

import org.json.JSONObject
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

    private fun tol(kod: String, di: Double) = DiLaluan(Perkara('T', di, 101.0, "", kod), di)

    @Test fun hargaTol() {
        val t = Tol("P\t1.0\t101.0\tA/X\nP\t2.0\t101.0\t2.10\nP\t3.0\t101.0\tA/Y\nP\t4.0\t101.0\tA/Z\nF\tA/X\tY=5.50;Z=9.00")
        val h = listOf(tol("masuk", 1.0), tol("keluar", 3.0), tol("terbuka", 2.0), tol("masuk lagi", 4.0))
        t.isi(h)
        assertEquals(listOf(null, 5.5, 2.1, null), h.map { it.harga })
        assertEquals(listOf(true, false, false, false), h.map { it.masuk })
        assertEquals(7.6, Tol.jumlah(h), 0.001)
        // laluan dikira semula di atas lebuh raya: plaza masuk sudah dilalui
        val b = listOf(tol("keluar", 4.0))
        t.isi(b, "A/X")
        assertEquals(9.0, b[0].harga!!, 0.001)
        assertEquals("RM 9.00", Tol.rm(9.0))
    }

    @Test fun hargaSebenar() {
        val t = Tol(File("src/main/assets/tol.txt").readText())
        assertEquals(33.21, t.antara("PLUS/SKD", "PLUS/SBI")!!, 0.001)       // Sungai Besi - Skudai, plus.com.my
        assertEquals(33.21, t.antara("PLUS/SBI", "PLUS/SKD")!!, 0.001)
        assertNull(t.antara("PLUS/SBI", "WCE/Trong"))
        val j = Jalan(File("src/main/assets/jalan.txt").readText())
        assertTrue(j.semua.count { it.jenis == 'T' && t.kod(it).isNotEmpty() } > 450)
        assertEquals("2.10", t.kod(j.semua.first { it.nama == "Tol Penchala" }))
    }

    @Test fun plaza3D() {
        val a = JSONObject(Tol.plaza(3.0, 101.0, 90.0, 2.0, false)).getJSONArray("features")
        val b = JSONObject(Tol.plaza(3.0, 101.0, 90.0, 2.0, true)).getJSONArray("features")
        assertEquals(a.length(), b.length())
        val bumbung = (0 until a.length()).map { a.getJSONObject(it) }.first { it.getJSONObject("properties").getInt("bumbung") == 1 }
        val t = bumbung.getJSONObject("geometry").getJSONArray("coordinates").getJSONArray(0)
        // menghala ke timur: bumbung lebar utara-selatan
        val lat = (0 until 5).map { t.getJSONArray(it).getDouble(1) }
        assertEquals(2 * 2.0 * (2.5 * 4.4 + 1.4), (lat.max() - lat.min()) * Geo.METER, 0.5)
        JSONObject(Tol.mataPanah(3.0, 101.0, 45.0, 9.0))
    }

    // Setiap warna siang mesti ada pasangan malam, supaya peta boleh bertukar dua hala
    @Test fun warnaSiang() {
        val s = JSONObject(File("src/main/assets/peta-siang.json").readText())
        val a = JSONObject(File("src/main/assets/peta.json").readText()).getJSONArray("layers")
        val m = (0 until a.length()).map { a.getJSONObject(it) }.associateBy { it.getString("id") }
        for (k in s.keys()) for (q in s.getJSONObject(k).keys()) assertTrue("$k $q", m[k]!!.getJSONObject("paint").has(q))
    }

    @Test fun panduLorong() {
        fun l(jenis: String, arah: String, keluar: Int = 0, vararg x: Boolean) = Arahan.lorong(Langkah(0.0, 0.0, jenis, arah, "", keluar, x.map { Lorong("straight", it) }))
        assertEquals("Use the left 2 lanes", l("fork", "slight left", 0, true, true, false)!!.teks)
        assertEquals("lorong_kanan", l("turn", "right", 0, false, false, true)!!.klip)
        assertEquals("lorong_tengah", l("turn", "straight", 0, false, true, false)!!.klip)
        assertNull(l("turn", "left", 0, true, true))
        assertTrue(l("off ramp", "left")!!.anggar)
        assertEquals("lorong_kiri", l("roundabout", "", 1)!!.klip)
        assertEquals("lorong_kanan", l("roundabout", "", 3)!!.klip)
        assertNull(l("roundabout", "", 2))
        for (x in listOf("kiri", "kanan", "kiri2", "kanan2", "tengah")) assertTrue(File("src/main/assets/suara/lorong_$x.ogg").exists())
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
