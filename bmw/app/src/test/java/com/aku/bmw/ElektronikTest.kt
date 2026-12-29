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

    // 5A A5 panjang jenis data… jumlah semak
    private fun bingkai(jenis: Int, vararg d: Int): IntArray {
        val b = intArrayOf(0x5A, 0xA5, d.size + 1, jenis) + d
        return b + ((b.drop(2).sum() - 1) and 0xFF)
    }

    @Test fun rpmDanMinyakDariBingkai() {
        val k = KumpulanIsyarat()
        k.bingkai("fly", bingkai(0x32, 0x03, 0x50, 35, 70), 1)      // 848 rpm, 35 L, 30 °C + 40
        assertEquals(4, k.bilangan)     // jumlah semak bukan isyarat
        assertEquals(848.0, k.ambil("fly.32[4]B")!!.nilai, 0.0)
        val rpm = Ajar.calon(k.gambarNombor(), 850.0, 80.0)
        assertTrue(rpm.any { it.kunci == "fly.32[4]B" && it.gandaan == 1.0 })
        k.bingkai("fly", bingkai(0x32, 0x04, 0x2B, 35, 70), 2)
        val dua = Ajar.calon(k.gambarNombor(), 1067.0, 80.0, rpm).single()
        assertEquals(1067.0, dua.nilai(k.ambil(dua.kunci)!!.nilai), 0.0)
        assertEquals("fly.32[6]", Ajar.calon(k.gambarNombor(), 35.0, 1.0).first { it.gandaan == 1.0 && it.tambah == 0.0 }.kunci)
        assertTrue(Ajar.calon(k.gambarNombor(), 30.0, 1.0).any { it.kunci == "fly.32[7]" && it.tambah == -40.0 })
    }

    @Test fun pintuSatuBitDalamSatuBait() {
        val k = KumpulanIsyarat()
        fun pintu(v: Int): Map<String, Double> { k.bingkai("fly", bingkai(0x12, 0, 0, v, 0), 1); return k.gambarSuis() }
        val but = Ajar.suis(pintu(0), pintu(0x08), pintu(0)).single()
        assertEquals("fly.12[6]#3", but.kunci)
        // pintu lain terbuka: but masih tertutup
        pintu(0x40)
        assertFalse(but.terbuka(k.ambil(but.kunci)!!.nilai))
        pintu(0x48)
        assertTrue(but.terbuka(k.ambil(but.kunci)!!.nilai))
        assertTrue(k.senaraiBingkai().single().endsWith("(6)"))
    }

    // Bingkai sebenar dari 328i F30
    @Test fun luzhengBmw() {
        val k = KumpulanIsyarat()
        fun terima(s: String) = k.bingkai("fly", s.split(" ").map { it.toInt(16) }.toIntArray(), 1)
        fun nilai(g: Guna) = Luzheng.PETA[g]!!.let { it.nilai(k.ambil(it.kunci)!!.nilai) }
        fun buka() = Luzheng.PETA.filter { (g, a) -> g.suis && a.terbuka(k.ambil(a.kunci)!!.nilai) }.keys
        assertFalse(k.luzheng)
        terima("2e 35 0d 00 00 01 b3 02 c2 8b 02 f1 39 00 21 00 6d")
        assertTrue(k.luzheng)
        assertEquals(706.0, nilai(Guna.RPM), 0.0)
        assertEquals(33.0, nilai(Guna.MINYAK), 0.0)
        assertEquals(29.5, nilai(Guna.LUAR), 0.0)
        assertEquals(192825, Luzheng.odometer(k))
        terima("2e 24 02 01 b9 1f"); assertTrue(buka().isEmpty())
        terima("2e 24 02 41 b9 df"); assertEquals(setOf(Guna.PINTU_DKN), buka())
        terima("2e 24 02 09 b9 17"); assertEquals(setOf(Guna.BUT), buka())
        assertNull(k.ambil("fly.24[5]"))
        assertTrue(k.gambarSuis().keys.none { it.startsWith("fly.35") })
    }

    @Test fun ajaranPintuLamaTakMengatasiPeta() {
        val salah = Ajar("fly.35[8]#1", 1.0, 0.0, 0.0)
        val g = Luzheng.gabung(mapOf(Guna.PINTU_DKN to salah, Guna.UNDUR to salah, Guna.BONET to salah))
        assertEquals("fly.24[3]#6", g[Guna.PINTU_DKN]!!.kunci)
        assertEquals(salah, g[Guna.UNDUR])
        assertEquals(salah, g[Guna.BONET])
    }

    @Test fun riwayatPintuHanyaPerubahan() {
        val k = KumpulanIsyarat()
        for ((t, v) in listOf(0L to 0x01, 500L to 0x01, 1000L to 0x41, 2000L to 0x01)) k.bingkai("fly", bingkai(0x24, v, 0xB9), t)
        assertEquals("-3.0s 01 b9; -2.0s 41 b9; -1.0s 01 b9", k.riwayatPintu(3000))
    }

    @Test fun kameraUndur() {
        val u = Undur()
        assertNull(u.semak(null, 0))
        assertNull(u.semak(false, 100))
        assertEquals(Undur.Buat.BUKA, u.semak(true, 200))
        assertNull(u.semak(true, 300))
        // tukar gear: R, D sekejap, R semula. Kamera kekal
        assertNull(u.semak(false, 1000)); assertNull(u.semak(true, 2000))
        assertNull(u.semak(false, 3000)); assertNull(u.semak(false, 5000))
        assertEquals(Undur.Buat.TUTUP, u.semak(false, 5600))
        assertNull(u.semak(false, 9000))
    }

    @Test fun isyaratYangMunculSemasaUndurSahaja() {
        val a = Ajar.suis(mapOf("lain" to 1.0), mapOf("lain" to 1.0, "radar#0" to 1.0), mapOf("lain" to 1.0, "radar#0" to 0.0)).single()
        assertEquals("radar#0", a.kunci)
        assertTrue(a.terbuka(1.0)); assertFalse(a.terbuka(0.0))
        assertFalse(Guna.UNDUR.pintu)
    }

    @Test fun laporanTanpaVin() {
        val k = KumpulanIsyarat()
        k.bingkai("fly", bingkai(0x50, *"WBS00000000000001".map { it.code }.toIntArray()), 1)
        assertFalse(k.senaraiBingkai().single().contains("57 42"))
        k.bingkai("fly", intArrayOf(0x2E, 0x24, 2, 7, 9, 0xC9), 1)
        assertEquals(7.0, k.ambil("fly.24[3]")!!.nilai, 0.0)
        assertNull(k.ambil("fly.24[5]"))
    }

    @Test fun kenalJenamaSkrin() {
        assertEquals("FlyAudio", Jenama.kenal(listOf("com.flyaudio.car", "com.flyaudio.carservice")).single().first)
        val p = listOf("com.syu.ms", "com.syu.canbus", "com.android.settings", "com.google.maps")
        assertEquals("FYT", Jenama.kenal(p).single().first)
        assertEquals(listOf("com.syu.canbus"), Jenama.berkaitan(p))
        assertTrue(Jenama.kenal(listOf("com.android.settings")).isEmpty())
        assertEquals(listOf("com.syu.ms", "com.syu.canbus"), p.filter(Jenama::kilang))
    }
}
