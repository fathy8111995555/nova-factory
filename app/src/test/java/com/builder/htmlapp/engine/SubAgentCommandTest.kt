package com.fathyoman.appfactory

import com.builder.htmlapp.NovaCommands
import com.builder.htmlapp.engine.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class SubAgentCommandTest {
    @After fun reset() { SubAgentCommand.resetForTest() }

    @Test fun usageWhenEmpty() {
        assertTrue(SubAgentCommand.handle("", { "x" }).contains("/subagent"))
    }

    @Test fun moneyTaskRefusedAndRunnerNeverCalled() {
        val ran = AtomicInteger()
        val r = SubAgentCommand.handle("pay my electricity bill", { ran.incrementAndGet(); "x" })
        assertTrue(r, r.startsWith("مرفوض"))
        Thread.sleep(200)
        assertEquals(0, ran.get())
        assertEquals(0, SubAgentCommand.orchestratorForTest()!!.total())
    }

    @Test fun safeTaskRegistersAndRuns() {
        val done = CountDownLatch(1)
        val r = SubAgentCommand.handle("read the screen", { done.countDown(); "ok" })
        assertTrue(r, r.contains("#1"))
        assertTrue(done.await(3, TimeUnit.SECONDS))
    }

    @Test fun statusAndKill() {
        assertTrue(SubAgentCommand.handle("status", { "x" }).contains("مفيش"))
        val block = CountDownLatch(1)
        SubAgentCommand.handle("read the screen", { try { block.await(3, TimeUnit.SECONDS) } catch (e: InterruptedException) {}; "x" })
        assertTrue(SubAgentCommand.handle("status", { "x" }).contains("مسجل 1"))
        assertTrue(SubAgentCommand.handle("kill", { "x" }).contains("إيقاف"))
        assertNull(SubAgentCommand.orchestratorForTest())
        block.countDown()
    }

    @Test fun usesOneAtATime() {
        val cur = AtomicInteger(); val max = AtomicInteger()
        val runner = SubAgentRunner { _ ->
            val c = cur.incrementAndGet(); max.updateAndGet { m -> maxOf(m, c) }
            Thread.sleep(30); cur.decrementAndGet(); "x"
        }
        repeat(5) { SubAgentCommand.handle("read the screen $it", runner) }
        assertTrue(SubAgentCommand.orchestratorForTest()!!.awaitIdle(5000))
        assertEquals(1, max.get())
    }

    @Test fun commandListedInVerbsAndHelp() {
        assertTrue(NovaCommands.allowed("subagent"))
        assertTrue(NovaCommands.helpText().contains("/subagent"))
    }
}
