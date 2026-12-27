package com.aku.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class TempatanTest {
    private val fail = RandomAccessFile(listOf("src/main/assets/tempat.dat", "app/src/main/assets/tempat.dat").map { File(it) }.first { it.exists() }, "r")
    private val t = Tempatan { m, n -> ByteArray(n).also { fail.seek(m); fail.readFully(it) } }
    private val la = 1.8286     // pekan Simpang Renggam
    private val lo = 103.3096
    private fun km(x: Titik) = Geo.jarak(la, lo, x.lat, x.lon) / 1000
    private fun cari(q: String) = t.cari(q, la, lo).map { it.first }

    @Test fun kedaiDekatDahulu() {
        for (q in listOf("kedai", "kedai runcit", "kedai makan", "klinik", "bank", "masjid", "farmasi", "bengkel", "petrol")) {
            val h = cari(q)
            assertTrue("$q: ${h.size}", h.size >= 5)
            assertTrue("$q: ${h.take(5).map { it.nama to km(it) }}", h.take(3).all { km(it) < 8 })
        }
        assertTrue(km(cari("kedai")[0]) < 1)
    }

    @Test fun carianNama() {
        assertTrue(cari("marrybrown")[0].let { it.nama.startsWith("Marrybrown", true) && km(it) < 3 })
        assertTrue(cari("Target supermarket simpang renggam")[0].let { it.nama.startsWith("Target") && km(it) < 3 })
        assertTrue(cari("bubu").any { it.nama.startsWith("Bubu Bakery") })
        assertTrue(cari("xqzwv").isEmpty())
        assertTrue(cari("").isEmpty())
    }

    @Test fun kedaiRangkaian() {
        for ((q, nama, had) in listOf(Triple("kk mart", "kk", 2.0), Triple("99 speedmart", "99", 3.0), Triple("7 eleven", "7", 2.0), Triple("tealive", "tealive", 2.0),
            Triple("zus coffee", "zus", 20.0), Triple("zus", "zus", 20.0), Triple("baker cottage", "baker", 30.0), Triple("bakers cottage", "baker", 30.0), Triple("mr diy", "mr", 2.0))) {
            val x = cari(q)[0]
            println("$q -> ${x.nama} ${km(x)}")
            assertTrue("$q: ${x.nama} ${km(x)}", x.nama.lowercase().startsWith(nama) && km(x) < had && x.jenama)
        }
        println("kenangan coffee -> " + cari("kenangan coffee").take(3).map { it.nama to km(it) })
        // jenama mesti dilukis dahulu di peta
        assertTrue(t.sekitar(la, lo, 2.2, 150).any { it.nama.startsWith("KK Mart", true) })
    }

    @Test fun tempatTerkenalJauhKekalDiAtas() {
        val net = listOf(Tempat("KLCC", "Kuala Lumpur", 3.1579, 101.7123))
        assertEquals("KLCC", Tempatan.gabung("KLCC", t.cari("KLCC", la, lo), net, la, lo)[0].nama)
        assertTrue(Tempatan.gabung("kedao", emptyList(), listOf(Tempat("Kedao", "China", 39.6, 118.2)), la, lo).isEmpty())
        // carian umum: hasil internet yang jauh tak boleh mendahului kedai dekat
        val h = Tempatan.gabung("kedai", t.cari("kedai", la, lo), listOf(Tempat("Kedai", "Sabah", 5.98, 116.07)), la, lo)
        assertTrue(Geo.jarak(la, lo, h[0].lat, h[0].lon) < 1000)
    }

    @Test fun sekitarDanBerdekatan() {
        val h = t.sekitar(la, lo, 1.8, 300)
        assertTrue("${h.size}", h.size in 150..300)
        val m = t.berdekatan(setOf(Jenis.MINYAK), la, lo)
        assertTrue(m.isNotEmpty() && m.zipWithNext().all { (a, b) -> km(a) <= km(b) + 1e-9 })
        assertTrue(t.ada(la, lo))
        assertFalse(t.ada(13.7, 100.5))
    }

    @Test fun ringkas() {
        assertEquals("simpang rengam", Tempatan.ringkas("Simpang  Renggam "))
        assertEquals("klcc", Tempatan.ringkas("KLCC"))
        assertEquals("mcdonalds 7 eleven\nabc", Tempatan.ringkas("McDonald's 7-Eleven!\n(ABC)"))
    }

    @Test fun lekatPadaJalan() {
        val m = 1 / Geo.METER
        val utara = doubleArrayOf(lo, la - 200 * m, lo, la + 200 * m)
        val timur = doubleArrayOf(lo - 200 * m, la, lo + 200 * m, la)
        val sebelah = doubleArrayOf(lo + 16 * m, la - 200 * m, lo + 16 * m, la + 200 * m)
        val a = Jejak.lekat(la + 50 * m, lo + 7 * m, 185.0, listOf(timur, utara), 25.0)!!
        assertEquals(lo, a.lon, 1e-8)
        assertEquals(180.0, a.arah, 0.1)                 // ikut arah kereta, bukan arah garis
        // dekat simpang, jalan melintang tak dipilih
        assertEquals(lo, Jejak.lekat(la + 2 * m, lo + 9 * m, 0.0, listOf(timur, utara), 25.0)!!.lon, 1e-8)
        // GPS hanyut sikit ke arah jalan sebelah: kekal di jalan asal
        assertEquals(lo, Jejak.lekat(la + 60 * m, lo + 10 * m, 0.0, listOf(sebelah, utara), 25.0, a)!!.lon, 1e-8)
        assertNull(Jejak.lekat(la + 50 * m, lo + 60 * m, 0.0, listOf(utara), 25.0))
    }
}
