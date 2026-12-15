package com.nova.engine

import com.nova.core.Diagnostic
import com.nova.core.NovaStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A scripted engine: the contract is tested without a phone, a model or a native library. */
private class ScriptedEngine(
    private val loadResult: LoadResult,
    private val script: List<TokenEvent>
) : InferenceEngine {

    var cancelled = false
        private set

    override fun load(modelPath: String): LoadResult = loadResult

    override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
        for (event in script) {
            if (cancelled) break
            onEvent(event)
        }
        return object : Generation {
            override fun cancel() {
                cancelled = true
            }
        }
    }

    override fun unload() = Unit
}

class EngineContractTest {

    @Test
    fun aLoadedModelBecomesReadyWithNoCause() {
        val status = LoadResult.Loaded("Qwen3-0.6B", "llama.cpp").toStatus()
        assertTrue(status is NovaStatus.Ready)
        assertNull(Diagnostic.line(status).cause)
    }

    @Test
    fun aFailedLoadAlwaysCarriesItsReason() {
        val status = LoadResult.Failed("MODEL_MISSING", "مفيش ملف موديل في المكان المتوقع").toStatus()
        assertTrue(status is NovaStatus.Failed)
        assertTrue(!Diagnostic.line(status).cause.isNullOrBlank())
    }

    @Test
    fun tokensArriveInTheOrderTheEngineProducedThem() {
        val seen = mutableListOf<String>()
        val engine = ScriptedEngine(
            LoadResult.Loaded("m", "e"),
            listOf(TokenEvent.Delta("أهلا"), TokenEvent.Delta(" يا فا"), TokenEvent.Done("أهلا يا فا", 3, 120))
        )
        engine.generate(GenerateRequest("هاي")) { event ->
            if (event is TokenEvent.Delta) seen.add(event.text)
        }
        assertEquals(listOf("أهلا", " يا فا"), seen)
    }

    @Test
    fun anErrorMidStreamIsTheLastThingDelivered() {
        val events = mutableListOf<TokenEvent>()
        val engine = ScriptedEngine(
            LoadResult.Loaded("m", "e"),
            listOf(TokenEvent.Delta("نص"), TokenEvent.Error("ENGINE_CRASH", "المحرك قفل"))
        )
        engine.generate(GenerateRequest("هاي")) { events.add(it) }
        assertTrue(events.last() is TokenEvent.Error)
        assertEquals(1, events.count { it is TokenEvent.Error })
    }

    @Test
    fun reloadingAfterAFailureNeverShowsTheOldCause() {
        val failed = LoadResult.Failed("ENGINE_LOAD", "libnova_llama.so مش موجودة").toStatus()
        val loaded = LoadResult.Loaded("m", "e").toStatus()
        assertTrue(!Diagnostic.line(failed).cause.isNullOrBlank())
        assertNull("the previous cause survived into a ready state", Diagnostic.line(loaded).cause)
    }

    @Test
    fun cancellingStopsLaterWork() {
        val engine = ScriptedEngine(
            LoadResult.Loaded("m", "e"),
            listOf(TokenEvent.Delta("a"), TokenEvent.Done("a", 1, 5))
        )
        val handle = engine.generate(GenerateRequest("x")) { }
        handle.cancel()
        assertTrue(engine.cancelled)

        val after = mutableListOf<TokenEvent>()
        engine.generate(GenerateRequest("x")) { after.add(it) }
        assertTrue("a cancelled engine kept delivering", after.isEmpty())
    }
}
