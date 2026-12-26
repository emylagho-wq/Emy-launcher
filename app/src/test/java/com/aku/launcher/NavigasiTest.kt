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
        assertNull(n.sebut(50f, true))
        n.kemas(a + u * 0.25, o, 0f, 5f)
        assertEquals("Dalam 750 meter, belok kanan ke Jalan B", n.sebut(50f, true))
        assertNull(n.sebut(50f, true))
        n.kemas(a + u * 0.95, o, 0f, 5f)
        assertEquals("turn right onto Jalan B", n.sebut(50f, false))
        assertNull(n.sebut(50f, false))
    }
}
