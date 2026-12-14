package com.builder.htmlapp.localbrain

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalBrainManagerTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun mgr(engine: () -> LlmEngine, free: Long = 5_000_000_000L, model: java.io.File? = null, count: IntArray? = null) =
        LocalBrainManager(
            engineFactory = { count?.set(0, count[0] + 1); engine() },
            modelFile = { model ?: TestModel.valid(tmp.root) },
            cacheDir = { tmp.root },
            freeSpaceBytes = { free }
        )

    @Test fun constructingDoesNotLoadTheModel() {
        val made = IntArray(1)
        val m = mgr({ FakeEngine() }, count = made)
        assertEquals(BrainState.NOT_LOADED, m.state)
        assertEquals(0, made[0])
    }

    @Test fun loadsOnDemandOnFirstMessageAndNotAgain() {
        val made = IntArray(1)
        val e = FakeEngine()
        val m = mgr({ e }, count = made)
        val r1 = m.generate(null, "hi")
        assertTrue(r1 is GenResult.Ok)
        assertEquals("hello from fake gemma", (r1 as GenResult.Ok).text)
        m.generate(null, "again")
        assertEquals(1, made[0])
        assertEquals(1, e.loads)
        assertEquals(2, e.generates)
        assertEquals(BrainState.READY, m.state)
        assertTrue(r1.metrics.chunks > 1)
    }

    @Test fun closeAndReload() {
        val engines = ArrayList<FakeEngine>()
        val m = mgr({ FakeEngine().also { engines.add(it) } })
        m.generate(null, "one")
        m.unload()
        assertEquals(BrainState.NOT_LOADED, m.state)
        assertEquals(1, engines[0].closes)
        assertTrue(m.generate(null, "two") is GenResult.Ok)
        assertEquals(2, engines.size)
        assertEquals(BrainState.READY, m.state)
    }

    @Test fun loadFailureSetsErrorAndClosesEngine() {
        val e = FakeEngine(failLoad = RuntimeException("boom"))
        val m = mgr({ e })
        val r = m.load()
        assertTrue(r is LoadResult.Failed)
        assertEquals(FailureKind.ENGINE, (r as LoadResult.Failed).kind)
        assertEquals(BrainState.ERROR, m.state)
        assertEquals(1, e.closes)
        assertEquals(1, m.failureCount)
    }

    @Test fun outOfMemoryDuringLoadIsHandled() {
        val m = mgr({ FakeEngine(failLoad = OutOfMemoryError("x")) })
        val r = m.load() as LoadResult.Failed
        assertEquals(FailureKind.OUT_OF_MEMORY, r.kind)
        assertEquals(BrainState.ERROR, m.state)
    }

    @Test fun insufficientStorageBlocksLoadBeforeEngineStarts() {
        val made = IntArray(1)
        val m = mgr({ FakeEngine() }, free = 10L * 1024 * 1024, count = made)
        val r = m.load() as LoadResult.Failed
        assertEquals(FailureKind.STORAGE, r.kind)
        assertEquals(0, made[0])
    }

    @Test fun missingOrBadModelFileIsRejected() {
        val missing = java.io.File(tmp.root, "nope.litertlm")
        assertEquals(FailureKind.MODEL_FILE, (mgr({ FakeEngine() }, model = missing).load() as LoadResult.Failed).kind)
        val bad = tmp.newFile("bad.litertlm"); bad.writeBytes(ByteArray(100))
        assertFalse(ModelFileCheck.check(bad).ok)
        val garbage = java.io.File(tmp.root, "garbage.litertlm")
        java.io.RandomAccessFile(garbage, "rw").use { it.setLength(60L * 1024 * 1024) }
        assertEquals("not a LiteRT-LM file (bad header)", ModelFileCheck.check(garbage).reason)
        assertTrue(ModelFileCheck.check(TestModel.valid(tmp.root, "ok.litertlm")).ok)
    }

    @Test fun generationErrorDoesNotCrashAndKeepsEngine() {
        val m = mgr({ FakeEngine(failGenerate = IllegalStateException("bad")) })
        assertTrue(m.generate(null, "x") is GenResult.Failed)
        assertEquals(BrainState.READY, m.state)
        assertNotNull(m.lastError)
    }
}
