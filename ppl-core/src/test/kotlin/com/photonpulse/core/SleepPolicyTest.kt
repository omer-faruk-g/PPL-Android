package com.photonpulse.core

import com.photonpulse.core.sleep.SleepPolicy
import com.photonpulse.core.sleep.SleepPolicy.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class SleepPolicyTest {
    private fun run(p: SleepPolicy, t: Long, alive: Boolean = true, front: Boolean = true, visible: Boolean = false, busy: Boolean = false) =
        p.step(t, alive, front, visible, busy)

    @Test fun sleepsAfterStableForeground() {
        val p = SleepPolicy()
        assertEquals(Decision.WAIT, run(p, 2_000))
        assertEquals(Decision.WAIT, run(p, 4_000))
        assertEquals(Decision.SLEEP, run(p, 6_000))
    }

    @Test fun waitsWhileBusyThenSleeps() {
        val p = SleepPolicy()
        repeat(10) { assertEquals(Decision.WAIT, run(p, 2_000L * (it + 1), busy = true)) }
        assertEquals(Decision.WAIT, run(p, 22_000))
        assertEquals(Decision.WAIT, run(p, 24_000))
        assertEquals(Decision.SLEEP, run(p, 26_000))
    }

    @Test fun busyResetsCounter() {
        val p = SleepPolicy()
        run(p, 2_000); run(p, 4_000)
        assertEquals(Decision.WAIT, run(p, 6_000, busy = true))
        assertEquals(Decision.WAIT, run(p, 8_000))
        assertEquals(Decision.WAIT, run(p, 10_000))
        assertEquals(Decision.SLEEP, run(p, 12_000))
    }

    @Test fun waitsForGameToStartThenGivesUp() {
        val p = SleepPolicy()
        assertEquals(Decision.WAIT, run(p, 2_000, alive = false, front = false))
        assertEquals(Decision.GIVE_UP, run(p, SleepPolicy.START_TIMEOUT_MS, alive = false, front = false))
    }

    @Test fun gameDiedGivesUp() {
        val p = SleepPolicy()
        run(p, 2_000, front = false)
        assertEquals(Decision.GIVE_UP, run(p, 4_000, alive = false, front = false))
    }

    @Test fun launcherBackInFrontGivesUp() {
        val p = SleepPolicy()
        run(p, 2_000)
        assertEquals(Decision.GIVE_UP, run(p, 4_000, front = false, visible = true))
    }

    @Test fun launcherVisibleWhileGameStartingWaits() {
        val p = SleepPolicy()
        // oyun penceresi açılırken launcher bir an görünür kalabilir: sayaç başlamadan iptal edilmez
        assertEquals(Decision.WAIT, run(p, 2_000, front = false, visible = true))
        assertEquals(Decision.WAIT, run(p, 4_000))
        assertEquals(Decision.WAIT, run(p, 6_000))
        assertEquals(Decision.SLEEP, run(p, 8_000))
    }

    @Test fun veryLongBusyGivesUp() {
        val p = SleepPolicy()
        assertEquals(Decision.GIVE_UP, run(p, SleepPolicy.MAX_WAIT_MS, busy = true))
    }
}

class HorizonPropsTest {
    @Test fun categoryHorizonProperty() {
        assertEquals(mapOf("hybridengine.horizon" to "true"), com.photonpulse.core.engine.Engine.horizonProperties(true))
        assertEquals("false", com.photonpulse.core.engine.Engine.horizonProperties(false)["hybridengine.horizon"])
        // eski categories.json kaydında alan yok: Gson ilkel varsayılanı (false) kalır, ufuk kapalı
        val old = com.google.gson.Gson().fromJson("""{"id":"a","name":"A","kind":"pvp"}""", com.photonpulse.core.category.Category::class.java)
        assertEquals(false, old.horizon)
    }
}
