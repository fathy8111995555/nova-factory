package com.fathyoman.appfactory

import com.builder.htmlapp.engine.*
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class ConcurrencyPlannerTest {
    private val big = ConcurrencyPlanner.Device(freeMemMb = 6000, batteryPct = 80, charging = false, cores = 8)

    @Test fun uiBoundIsAlwaysOne() = assertEquals(1, ConcurrencyPlanner.plan(50, true, big))

    @Test fun neverAboveHardCeiling() {
        assertEquals(ConcurrencyPlanner.HARD_CEILING, ConcurrencyPlanner.plan(1000, false, big.copy(freeMemMb = 100000, cores = 64)))
    }

    @Test fun lowBatteryAndLowMemoryShrink() {
        assertEquals(1, ConcurrencyPlanner.plan(10, false, big.copy(batteryPct = 10)))
        assertEquals(2, ConcurrencyPlanner.plan(10, false, big.copy(batteryPct = 25)))
        assertEquals(1, ConcurrencyPlanner.plan(10, false, big.copy(freeMemMb = 500)))
        assertEquals(4, ConcurrencyPlanner.plan(10, false, big.copy(batteryPct = 10, charging = true)))
    }

    @Test fun neverAboveWorkAvailable() = assertEquals(2, ConcurrencyPlanner.plan(2, false, big))

    @Test fun orchestratorHonoursAutomaticLimitAndQueuesTheRest() {
        val now = AtomicInteger(0); val peak = AtomicInteger(0)
        val o = SubAgentOrchestrator.forTest(
            gate = ActionGate { GateVerdict.ALLOW }, allowedSkills = emptySet(),
            runner = SubAgentRunner {
                val c = now.incrementAndGet(); peak.updateAndGet { maxOf(it, c) }
                Thread.sleep(40); now.decrementAndGet(); "x"
            },
            maxConcurrent = 1,
        )
        repeat(6) { o.register(SubAgentSpec("a$it", emptyList(), "read")) }
        assertTrue(o.awaitIdle(5000)); assertEquals(1, peak.get()); assertEquals(6, o.count(SubState.DONE)); o.kill()
    }

    @Test fun overrideIsClampedToCeiling() {
        val o = NovaSubAgents.create(emptySet(), { "x" }, { false }, maxConcurrent = 1)
        o.setOverride(999); assertEquals(ConcurrencyPlanner.HARD_CEILING, o.currentLimit())
        o.setOverride(0); assertEquals(1, o.currentLimit())
        o.setOverride(null); assertEquals(1, o.currentLimit()); o.kill()
    }

    @Test fun automaticLimitProviderIsUsedAndClamped() {
        val o = SubAgentOrchestrator.create(emptySet(), { "x" }, { false }, limit = { 99 })
        assertEquals(ConcurrencyPlanner.HARD_CEILING, o.currentLimit()); o.kill()
    }
}
