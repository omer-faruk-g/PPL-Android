package com.photonpulse.core

import com.photonpulse.core.bench.BenchHistory
import com.photonpulse.core.bench.BenchHistory.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BenchHistoryTest {
    private fun json(avg: Double, frames: Int = 1000, error: String? = null) = """
        {"schema": "pplbench/1", "mc": "1.21.7", "glRenderer": "Adreno (TM) 830", ${if (error != null) "\"error\": \"$error\"," else ""}
         "segments": [{"name": "sabit", "avgFps": ${avg + 10}}, {"name": "yorunge", "avgFps": $avg}],
         "total": {"frames": $frames, "avgFps": $avg, "low1Fps": ${avg / 2}, "p99Ms": 9.5}}
    """.trimIndent()

    private fun rec(avg: Double, time: Long, app: String = "6.7.2", engine: String = "7.1.2") =
        BenchHistory.parse(json(avg), time, app, engine, true)!!

    @Test fun parsesResult() {
        val r = rec(400.0, 1)
        assertEquals(400.0, r.avgFps, 1e-9)
        assertEquals(200.0, r.low1Fps, 1e-9)
        assertEquals(410.0, r.segments["sabit"]!!, 1e-9)
        assertEquals("Adreno (TM) 830", r.gl)
    }

    @Test fun rejectsBadResults() {
        assertNull(BenchHistory.parse(json(10.0, error = "zaman asimi"), 1, "a", "b", true))
        assertNull(BenchHistory.parse(json(10.0, frames = 0), 1, "a", "b", true))
        assertNull(BenchHistory.parse("{\"schema\": \"x\"}", 1, "a", "b", true))
        assertNull(BenchHistory.parse("bozuk", 1, "a", "b", true))
    }

    @Test fun comparesWithPreviousBuild() {
        val old1 = rec(380.0, 1, "6.7.1", "7.1.1")
        val old2 = rec(390.0, 2, "6.7.1", "7.1.1")
        val same = rec(500.0, 3)  // aynı yapının önceki kaydı: önceki SÜRÜM varken kullanılmaz
        val v = BenchHistory.verdict(rec(412.0, 4), listOf(old1, old2, same))
        assertEquals(Status.GAIN, v.status)
        assertEquals(old2, v.previous)
        assertEquals(100.0 * 22 / 390, v.deltaPct, 1e-9)
    }

    @Test fun tolerance() {
        val prev = listOf(rec(100.0, 1, "6.7.1"))
        assertEquals(Status.WITHIN, BenchHistory.verdict(rec(97.5, 2), prev).status)
        assertEquals(Status.DROP, BenchHistory.verdict(rec(96.0, 2), prev).status)
        assertEquals(Status.GAIN, BenchHistory.verdict(rec(100.0, 2), prev).status)
        assertEquals(Status.FIRST, BenchHistory.verdict(rec(100.0, 2), emptyList()).status)
    }

    @Test fun historyRoundTripAndCap() {
        val f = File.createTempFile("bench", ".json").apply { delete() }
        try {
            assertEquals(Status.FIRST, BenchHistory.add(f, rec(100.0, 1, "6.7.1")).status)
            val v = BenchHistory.add(f, rec(110.0, 2))
            assertEquals(Status.GAIN, v.status)
            assertEquals(10.0, v.deltaPct, 1e-9)
            val back = BenchHistory.load(f)
            assertEquals(2, back.size)
            assertEquals(rec(110.0, 2), back[1])
            repeat(60) { BenchHistory.add(f, rec(100.0 + it, 10L + it)) }
            assertTrue(BenchHistory.load(f).size <= BenchHistory.MAX_RECORDS)
        } finally { f.delete() }
    }
}
