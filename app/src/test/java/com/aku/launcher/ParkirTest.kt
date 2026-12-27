package com.aku.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParkirTest {
    private val la = 1.83
    private val lo = 103.31

    @Test fun parkirSelepasEmpatMinitSekaliSahaja() {
        val p = PengesanParkir()
        var t = 0L
        repeat(60) { assertNull(p.lokasi(t, la + it * 1e-4, lo, 40f, 5f)); t += 1000 }
        val a = la + 59 * 1e-4
        var jumpa = 0
        repeat(400) { i -> p.lokasi(t, a + (i % 3) * 2e-5, lo, 0.5f, 8f)?.let { jumpa++; assertEquals(a, it.lat, 1e-6) }; t += 1000 }
        assertEquals(1, jumpa)
        assertNull(p.kunciMati(t))      // perjalanan ini sudah direkod
    }

    @Test fun lampuIsyaratBukanParkir() {
        val p = PengesanParkir()
        var t = 0L
        repeat(3) {
            repeat(30) { i -> assertNull(p.lokasi(t, la + i * 1e-4, lo, 40f, 5f)); t += 1000 }
            repeat(200) { assertNull(p.lokasi(t, la + 29e-4, lo, 0f, 5f)); t += 1000 }
        }
    }

    @Test fun kunciMatiTerusSimpan() {
        val p = PengesanParkir()
        assertNull(p.kunciMati(0))
        p.lokasi(0, la, lo, 30f, 5f)
        assertNull(p.kunciMati(500))        // skrin dipadam semasa memandu
        p.lokasi(3000, la, lo, 0f, 5f)
        p.lokasi(6000, la, lo, 0f, 5f)
        assertNotNull(p.kunciMati(7000))
        assertNull(p.kunciMati(8000))
    }

    @Test fun belumMemanduTiadaParkir() {
        val p = PengesanParkir()
        for (i in 0..300) assertNull(p.lokasi(i * 1000L, la, lo, 0f, 5f))
    }

    @Test fun nomborDanMesej() {
        assertEquals("60123456789", RekodParkir.nombor("012-345 6789"))
        assertEquals("60123456789", RekodParkir.nombor("+60 12 345 6789"))
        assertNull(RekodParkir.nombor("1234"))
        assertTrue(RekodParkir(1.83, 103.31, "KFC", 0).mesej("8:00 PM").contains("https://maps.google.com/?q=1.830000,103.310000"))
    }

    @Test fun jawapanWhatsApp() {
        val ulang = "<p>Message to: +60123456789</p>Text to send: Kereta parking di sini (dekat Error Invalid Cafe)%0Ahttps://maps.google.com/?q=1.8,103.3 <p>"
        assertNull(Servis.ralatWhatsApp(ulang + "<b>Message queued.</b> You will receive it in a few seconds."))
        assertEquals("API key atau nombor salah", Servis.ralatWhatsApp(ulang + "APIKey is invalid."))
    }
}
