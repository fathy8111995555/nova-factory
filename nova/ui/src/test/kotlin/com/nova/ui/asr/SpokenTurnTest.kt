package com.nova.ui.asr

import com.nova.agent.FrameSource
import com.nova.agent.asr.AsrRecognizer
import com.nova.agent.asr.Transcript
import com.nova.ui.VoiceInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The path from a finished turn to the line on the screen, on the JVM.
 *
 * The decode is a fake here and the microphone is a script, so every case is reachable: a model that
 * is not on the phone, a turn with no words in it, a decode that throws, and the ordinary sentence.
 */
class SpokenTurnTest {

    private class FakeModel(
        private val ready: Boolean = true,
        private val answer: Transcript? = Transcript("النهاردة الجو حلو", 0.9),
        private val throws: Boolean = false,
    ) : AsrRecognizer {
        var calls = 0
        var askedRate = 0
        override fun isReady(): Boolean = ready
        override fun modelId(): String = "fake"
        override fun transcribe(samples: ShortArray, sampleRate: Int): Transcript? {
            calls++
            askedRate = sampleRate
            if (throws) throw IllegalStateException("boom")
            return answer
        }
    }

    private fun audio(ms: Int, amplitude: Short = 6_000): ShortArray {
        val samples = 16_000 * ms / 1000
        return ShortArray(samples) { amplitude }
    }

    /** Collects the jobs the decode would run on the app's single background thread. */
    private fun queued(jobs: MutableList<() -> Unit> = ArrayList()): (() -> Unit) -> Unit = { job -> jobs.add(job) }

    @Test
    fun whatTheModelHeardIsTheLine() {
        val line = arrayOfNulls<SpokenLine>(1)
        val jobs = ArrayList<() -> Unit>()
        val turn = SpokenTurn(FakeModel(), queued(jobs)) { line[0] = it }
        turn.heard(audio(1_000))
        assertEquals("the decode must wait for the worker, not run on the caller", 1, jobs.size)
        assertNull(line[0])
        jobs.single().invoke()
        assertEquals(SpokenLine.Words("النهاردة الجو حلو"), line[0])
    }

    @Test
    fun theModelIsAskedForTheMicrophonesOwnRate() {
        val model = FakeModel()
        val jobs = ArrayList<() -> Unit>()
        SpokenTurn(model, queued(jobs)) { }.heard(audio(500))
        jobs.single().invoke()
        assertEquals(16_000, model.askedRate)
    }

    @Test
    fun aModelThatIsNotOnThePhoneSaysSoAndNeverDecodes() {
        val line = arrayOfNulls<SpokenLine>(1)
        val jobs = ArrayList<() -> Unit>()
        SpokenTurn(null, queued(jobs)) { line[0] = it }.heard(audio(500))
        assertTrue(jobs.isEmpty())
        assertEquals(SpokenLine.NoModel(SpokenTurn.NOT_INSTALLED), line[0])
    }

    @Test
    fun aModelThatIsThereButNotReadyIsNotUsed() {
        val model = FakeModel(ready = false)
        val line = arrayOfNulls<SpokenLine>(1)
        val jobs = ArrayList<() -> Unit>()
        SpokenTurn(model, queued(jobs)) { line[0] = it }.heard(audio(500))
        assertEquals(0, model.calls)
        assertTrue(line[0] is SpokenLine.NoModel)
    }

    @Test
    fun aTurnWithNoWordsIsNotShownAsWords() {
        val line = arrayOfNulls<SpokenLine>(1)
        val jobs = ArrayList<() -> Unit>()
        SpokenTurn(FakeModel(answer = null), queued(jobs)) { line[0] = it }.heard(audio(500))
        jobs.single().invoke()
        assertEquals(SpokenLine.NothingHeard, line[0])
    }

    @Test
    fun aBlankTranscriptIsNothingHeard() {
        val line = arrayOfNulls<SpokenLine>(1)
        val jobs = ArrayList<() -> Unit>()
        SpokenTurn(FakeModel(answer = Transcript("   ", 0.9)), queued(jobs)) { line[0] = it }.heard(audio(500))
        jobs.single().invoke()
        assertEquals(SpokenLine.NothingHeard, line[0])
    }

    @Test
    fun anEmptyTurnNeverOpensTheModel() {
        val model = FakeModel()
        val line = arrayOfNulls<SpokenLine>(1)
        SpokenTurn(model, queued()) { line[0] = it }.heard(ShortArray(0))
        assertEquals(0, model.calls)
        assertEquals(SpokenLine.NothingHeard, line[0])
    }

    @Test
    fun aDecodeThatThrowsIsASentenceNotACrash() {
        val line = arrayOfNulls<SpokenLine>(1)
        val jobs = ArrayList<() -> Unit>()
        val logs = ArrayList<String>()
        SpokenTurn(FakeModel(throws = true), queued(jobs), log = { logs.add(it) }, done = { line[0] = it })
            .heard(audio(500))
        jobs.single().invoke()
        assertEquals(SpokenLine.Failed(SpokenTurn.BROKE), line[0])
        assertTrue("the throw must be written down", logs.any { it.contains("boom") })
    }

    @Test
    fun aGuessIsMarkedAsOne() {
        val line = arrayOfNulls<SpokenLine>(1)
        val jobs = ArrayList<() -> Unit>()
        val weak = Transcript("كلام مش واضح", 0.31)
        SpokenTurn(FakeModel(answer = weak), queued(jobs)) { line[0] = it }.heard(audio(500))
        jobs.single().invoke()
        assertEquals(SpokenLine.Words("كلام مش واضح", unsure = true), line[0])
    }

    @Test
    fun theDecodeIsWrittenDownWithItsOwnTiming() {
        val logs = ArrayList<String>()
        val jobs = ArrayList<() -> Unit>()
        SpokenTurn(FakeModel(), queued(jobs), log = { logs.add(it) }, done = {}).heard(audio(1_000))
        jobs.single().invoke()
        val line = logs.last()
        assertTrue(line, line.contains("16000 samples"))
        assertTrue(line, line.contains("rtf"))
    }

    /**
     * The whole path as the app holds it: a scripted microphone, the real turn rule, the real
     * VoiceInput, then the line the status screen renders.
     */
    @Test
    fun aSpokenTurnReachesTheStatusLine() {
        val frames = ArrayList<ShortArray>()
        repeat(20) { frames.add(ShortArray(320) { 6_000 }) }   // 400 ms of speech
        repeat(40) { frames.add(ShortArray(320)) }             // 800 ms of quiet ends the turn
        val source = object : FrameSource {
            override fun start(onFrame: (ShortArray) -> Unit, onError: (String) -> Unit) {
                frames.forEach(onFrame)
            }
            override fun stop() {}
        }
        val jobs = ArrayList<() -> Unit>()
        val line = arrayOfNulls<SpokenLine>(1)
        val speech = SpokenTurn(FakeModel(), queued(jobs)) { line[0] = it }
        val voice = VoiceInput(source = source, onAudio = { samples -> speech.heard(samples) })

        voice.start()
        val state = voice.sync()
        assertTrue("the turn must end on the quiet, was $state", state is VoiceInput.State.Heard)
        assertEquals(1, jobs.size)
        jobs.single().invoke()
        assertEquals("«النهاردة الجو حلو»", MicLine.of(state, line[0]))
    }

    @Test
    fun aTurnWhoseWordsHaveNotArrivedSaysItIsStillDecoding() {
        val state = VoiceInput.State.Heard(samples = 64_000, ms = 4_000)
        assertEquals("سمعت 4 ثواني. بيفرّغ…", MicLine.of(state, null))
    }

    @Test
    fun aSecondTurnDoesNotReuseTheFirstTurnsWords() {
        val answers = ArrayDeque(listOf(Transcript("الأول", 0.9), Transcript("التاني", 0.9)))
        val model = object : AsrRecognizer {
            override fun isReady() = true
            override fun modelId() = "fake"
            override fun transcribe(samples: ShortArray, sampleRate: Int) = answers.removeFirst()
        }
        val jobs = ArrayList<() -> Unit>()
        val lines = ArrayList<SpokenLine>()
        val turn = SpokenTurn(model, queued(jobs)) { lines.add(it) }
        turn.heard(audio(500))
        jobs[0].invoke()
        turn.heard(audio(500))
        jobs[1].invoke()
        assertEquals(listOf<SpokenLine>(SpokenLine.Words("الأول"), SpokenLine.Words("التاني")), lines)
    }

    @Test
    fun anIdleScreenHasNoMicLine() {
        assertNull(MicLine.of(VoiceInput.State.Idle, null))
        assertFalse(MicLine.of(VoiceInput.State.Listening, null)!!.isBlank())
    }
}
