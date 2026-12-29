package com.aku.bmw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RodaTest {
    @Test fun perlahanIkutKelajuanSebenar() {
        val v = 5 / 3.6f        // 5 km/j: 4.3 rad/s
        assertEquals(v / Roda.JEJARI, Roda.putaran(v, 1 / 60f) * 60, 0.7f)
        assertEquals(0f, Roda.putaran(0f, 1 / 60f), 0f)
        assertEquals(1f, Roda.jelas(20 / 3.6f), 0.001f)
    }

    @Test fun makinLajuMakinPusingTanpaBerundur() {
        for (fps in listOf(30f, 60f)) {
            val r = (0..160 step 5).map { Roda.putaran(it / 3.6f, 1 / fps) }
            assertTrue(r.zipWithNext().all { (a, b) -> b >= a })
            assertTrue(r.last() < Roda.SELANG / 2)
            // beza yang jelas antara merangkak, bandar dan lebuh raya
            assertTrue(r[2] > r[1] * 1.4f && r[8] > r[2] * 1.4f)
        }
    }
}
