package com.aku.launcher

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Laluan rekaan: 1 km ke utara, belok kanan, 500 m ke timur.
class NavigasiTest {
    private val a = 3.0
    private val o = 101.0
    private val u = 1000 / Geo.METER
    private val t = 500 / (Geo.METER * Math.cos(Math.toRadians(3.0 + 1000 / Geo.METER)))
    private val tuju = Tempat("Tujuan", "", a + u, o + t)

    private fun langkah(jenis: String, arah: String, nama: String, masa: Int, vararg p: Pair<Double, Double>) =
        """{"duration":$masa,"name":"$nama","maneuver":{"type":"$jenis","modifier":"$arah"},"geometry":{"coordinates":[${p.joinToString { "[${it.second},${it.first}]" }}]}}"""

    private fun nav() = Navigasi(
        Laluan.dariOsrm(
            JSONObject(
                """{"routes":[{"legs":[{"steps":[
                ${langkah("depart", "", "Jalan A", 60, a to o, a + u / 2 to o, a + u to o)},
                ${langkah("turn", "right", "Jalan B", 30, a + u to o, a + u to o + t)},
                ${langkah("arrive", "", "", 0, a + u to o + t, a + u to o + t)}]}]}]}"""
            ), tuju
        )
    )

    @Test fun jarakDanManuver() {
        val n = nav()
        assertEquals(1500.0, n.laluan.jarak, 2.0)
        n.kemas(a + u * 0.25, o + 0.00005, 0f, 5f)
        assertEquals(750.0, n.keSeterusnya, 2.0)
        assertEquals("right", n.seterusnya.arah)
        assertEquals("arrive", n.kemudian!!.jenis)
        assertEquals(75.0, n.bakiMasa, 1.0)
        assertEquals(o, n.lon, 1e-7)
        n.kemas(a + u, o + t / 2, 90f, 5f)
        assertEquals("arrive", n.seterusnya.jenis)
        assertEquals(250.0, n.bakiJarak, 3.0)
        assertFalse(n.sampai)
        n.kemas(a + u, o + t * 0.97, 90f, 5f)
        assertTrue(n.sampai)
    }

    @Test fun sesatSelepasTigaBacaan() {
        val n = nav()
        n.kemas(a + u * 0.5, o, 0f, 5f)
        for (i in 1..3) {
            assertFalse(n.sesat)
            n.kemas(a + u * 0.5, o - 0.001 * i, 270f, 5f)
        }
        assertTrue(n.sesat)
        n.kemas(a + u * 0.6, o, 0f, 5f)
        assertFalse(n.sesat)
    }

    @Test fun suaraSekaliSahaja() {
        val n = nav()
        n.kemas(a + u * 0.1, o, 0f, 5f)
        assertNull(n.sebut(50f))
        n.kemas(a + u * 0.25, o, 0f, 5f)
        n.sebut(50f)!!.let {
            assertEquals("In 750 meters, turn right onto Jalan B", it.ayat)
            assertEquals(listOf("m750", "belok_kanan"), it.klip)
        }
        assertNull(n.sebut(50f))
        n.kemas(a + u * 0.95, o, 0f, 5f)
        n.sebut(50f)!!.let {
            assertEquals("Turn right onto Jalan B", it.ayat)
            assertEquals(listOf("belok_kanan"), it.klip)
        }
        assertNull(n.sebut(50f))
    }

    // Setiap klip yang boleh diminta mesti wujud dalam app
    @Test fun semuaKlipAda() {
        val perlu = HashSet(listOf("ting", "mula", "semula", "sampai"))
        for (j in listOf("turn", "arrive", "roundabout", "rotary", "off ramp", "fork", "merge", "continue"))
            for (h in listOf("", "straight", "left", "right", "slight left", "slight right", "sharp left", "uturn"))
                for (k in 0..10) perlu += Arahan.klip(Langkah(0.0, 0.0, j, h, "", k))
        for (m in 50..950 step 50) perlu += "m$m"
        for (k in 10..20) perlu += "k$k"
        val folder = java.io.File("src/main/assets/suara")
        assertEquals(emptyList<String>(), perlu.filter { !java.io.File(folder, "$it.ogg").isFile })
    }

    @Test fun kedudukanSepanjangGaris() {
        val l = nav().laluan
        assertEquals(a + u / 2, l.pada(500.0)[0], 1e-6)
        assertEquals(0.0, l.pada(500.0)[2], 0.5)
        assertEquals(a + u, l.pada(1250.0)[0], 1e-6)
        assertEquals(90.0, l.pada(1250.0)[2], 0.5)
        assertEquals(o + t, l.pada(9999.0)[1], 1e-6)
        assertTrue(l.pada(998.0)[2] in 20.0..80.0)      // selekoh dilicinkan
    }
}
