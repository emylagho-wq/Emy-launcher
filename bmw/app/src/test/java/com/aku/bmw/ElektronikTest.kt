package com.aku.bmw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElektronikTest {
    @Test fun bacaanObdStandard() {
        fun baca(p: Pid, j: String) = Elm.bait(j, "41%02X".format(p.kod), p.bait)?.let(p.kira)
        assertEquals(1726.0, baca(Pid.RPM, "41 0C 1A F8 \r\r")!!, 0.01)
        // dua ECU menjawab, yang pertama terpotong
        assertEquals(83.0, baca(Pid.PENYEJUK, "SEARCHING...\r41 05\r41 05 7B \r")!!, 0.01)
        assertNull(baca(Pid.MINYAK, "NO DATA\r"))
        assertNull(baca(Pid.RPM, "?\r"))
        assertEquals(12.6f, Elm.volt("12.6V\r")!!, 0.001f)
        assertNull(Elm.volt("?"))
    }

    @Test fun pidDisokongDaripadaSemuaEcu() {
        val s = Elm.disokong("41 00 BE 3F A8 13 \r41 00 80 00 00 01 \r", 0)
        assertTrue(s.containsAll(listOf(0x01, 0x05, 0x0C, 0x0D, 0x20)))
        assertFalse(0x02 in s)
        assertTrue(0x5C in Elm.disokong("41 40 00 00 00 10\r", 0x40))
    }

    @Test fun soalanModul() {
        assertEquals("12023E00", Bmw.soalan(0x12, 0x3E, 0x00))
        assertEquals("290319020C", Bmw.soalan(0x29, 0x19, 0x02, 0x0C))
        assertEquals("ATCRA612", Bmw.sedia(0x12)[0])
        assertEquals(Bmw.MODUL.size, Bmw.MODUL.map { it.alamat }.toSet().size)
    }

    @Test fun modulMenjawab() {
        assertTrue(Bmw.wujud(Bmw.cantum("612 F1 02 7E 00 \r\r", 0x12)))
        assertTrue(Bmw.wujud(Bmw.cantum("612 F1 03 7F 3E 12 FF FF\r", 0x12)))
        assertFalse(Bmw.wujud(Bmw.cantum("NO DATA\r", 0x12)))
        assertFalse(Bmw.wujud(Bmw.cantum("CAN ERROR\r", 0x12)))
        // jawapan modul lain tak dikira
        assertFalse(Bmw.wujud(Bmw.cantum("629 F1 02 7E 00\r", 0x12)))
    }

    @Test fun kodRalatBerbilangBingkai() {
        // 59 02 FF + 480A12/08 + CD8486/09 = 11 bait
        val j = "629 F1 10 0B 59 02 FF 48 0A\r629 F1 21 12 08 CD 84 86 09\r"
        val r = Bmw.ralat(Bmw.cantum(j, 0x29))!!
        assertEquals(listOf("480A12", "CD8486"), r.map { it.kod })
        assertEquals(listOf(false, true), r.map { it.aktif })
        // satu bingkai hilang: jangan reka jawapan
        assertNull(Bmw.ralat(Bmw.cantum("629 F1 10 13 59 02 FF 48 0A\r629 F1 22 12 08 CD 84 86 09\r", 0x29)))
        assertEquals(0, Bmw.ralat(Bmw.cantum("629 F1 03 59 02 FF\r", 0x29))!!.size)
        assertNull(Bmw.ralat(Bmw.cantum("629 F1 03 7F 19 11\r", 0x29)))
        // 7F 19 78 (tunggu), kemudian jawapan sebenar
        assertEquals(1, Bmw.ralat(Bmw.cantum("629 F1 03 7F 19 78\r629 F1 10 07 59 02 FF 48 0A\r629 F1 21 12 08\r", 0x29))!!.size)
    }

    @Test fun vinDariGateway() {
        val vin = "WBS00000000000001"
        val b = listOf(0x62, 0xF1, 0x90) + vin.map { it.code }
        fun h(l: List<Int>) = l.joinToString(" ") { "%02X".format(it) }
        val j = "610 F1 10 14 ${h(b.take(5))}\r610 F1 21 ${h(b.subList(5, 11))}\r610 F1 22 ${h(b.subList(11, 17))}\r610 F1 23 ${h(b.subList(17, 20))}\r"
        assertEquals(vin, Bmw.vin(Bmw.cantum(j, 0x10)))
    }

    @Test fun mengajarNombor() {
        // meter tunjuk 92 °C. "suhu" menyimpan suhu + 40, dan "lain" kebetulan 92
        val satu = Ajar.calon(mapOf("suhu" to 132.0, "lain" to 92.0, "jauh" to 7.0, "sifar" to 0.0), 92.0, 1.0)
        assertEquals(setOf("suhu", "lain"), satu.map { it.kunci }.toSet())
        // kemudian enjin 100 °C: hanya satu yang masih sepadan
        val dua = Ajar.calon(mapOf("suhu" to 140.0, "lain" to 92.0), 100.0, 1.0, satu)
        assertEquals("suhu", dua.single().kunci)
        assertEquals(60.0, dua.single().nilai(100.0), 0.01)
        val m = Ajar.baca(Ajar.simpan(mapOf(Guna.PENYEJUK to dua.single())))
        assertEquals(dua.single(), m[Guna.PENYEJUK])
        assertTrue(Ajar.baca("rosak").isEmpty())
        assertTrue(Ajar.baca(null).isEmpty())
    }

    @Test fun mengajarPintu() {
        val tutup = mapOf("but" to 0.0, "rpm" to 800.0, "tetap" to 5.0, "lain" to 1.0)
        val buka = mapOf("but" to 1.0, "rpm" to 805.0, "tetap" to 5.0, "lain" to 2.0)
        val semula = mapOf("but" to 0.0, "rpm" to 790.0, "tetap" to 5.0, "lain" to 2.0)
        val a = Ajar.suis(tutup, buka, semula).single()
        assertEquals("but", a.kunci)
        assertFalse(a.terbuka(0.0))
        assertTrue(a.terbuka(1.0))
    }

    @Test fun isyaratBaruBerubahDiAtas() {
        val k = KumpulanIsyarat(4)
        k.pecah("x", intArrayOf(1, 2), 10)
        k.pecah("y", "7", 11)
        k.pecah("teks", "hello", 11)
        k.pecah("x", intArrayOf(1, 3), 20)
        assertEquals("x[1]", k.senarai()[0].kunci)
        assertEquals(1, k.senarai()[0].ubah)
        assertEquals(3, k.bilangan)
        k.pecah("z", byteArrayOf(-1, 5, 6), 21)
        assertEquals(4, k.bilangan)
        assertEquals(255.0, k.ambil("z[0]")!!.nilai, 0.0)
    }

    @Test fun kenalJenamaSkrin() {
        val p = listOf("com.syu.ms", "com.syu.canbus", "com.android.settings", "com.google.maps")
        assertEquals("FYT", Jenama.kenal(p).single().first)
        assertEquals(listOf("com.syu.canbus"), Jenama.berkaitan(p))
        assertTrue(Jenama.kenal(listOf("com.android.settings")).isEmpty())
        assertEquals(listOf("com.syu.ms", "com.syu.canbus"), p.filter(Jenama::kilang))
    }
}
