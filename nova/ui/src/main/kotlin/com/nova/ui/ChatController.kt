package com.nova.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nova.core.NovaStatus
import com.nova.core.VoiceCatalog
import com.nova.core.VoiceEntry
import com.nova.engine.GenerateRequest
import com.nova.engine.InferenceEngine
import com.nova.engine.LlamaCppEngine
import com.nova.engine.LoadResult
import com.nova.engine.TokenEvent
import com.nova.engine.toStatus
import java.io.File
import java.io.InputStream

/**
 * The one holder of the conversation state. The screen renders what this says and keeps nothing.
 *
 * It lives in :ui because :app may depend on :ui and :core but not on :engine (checkDeps enforces
 * that), so :ui is the only module that can see both the engine and the status type.
 */
class ChatController(
    private val engine: InferenceEngine,
    private val voice: Voice? = null
) {

    var status: NovaStatus by mutableStateOf(NovaStatus.Starting)
        private set

    var answer: String by mutableStateOf("")
        private set

    private var modelName: String? = null
    private var busy = false

    /** Loads the first .gguf in [modelDir] and asks one question, so "it answers" is visible. */
    fun start(modelDir: File) {
        val model = modelDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) }
            ?.minByOrNull { it.name }
        if (model == null) {
            status = NovaStatus.Standby(
                what = "المحرك متوصل · مفيش موديل",
                why = "حط ملف .gguf في ${modelDir.absolutePath} وشغّل التطبيق تاني"
            )
            return
        }
        modelName = model.name
        status = NovaStatus.Working("بحمّل الموديل", null)
        when (val loaded = engine.load(model.absolutePath)) {
            is LoadResult.Failed -> status = loaded.toStatus()
            is LoadResult.Loaded -> {
                status = loaded.toStatus()
                ask("السلام عليكم. عرّفني بنفسك في سطرين.")
            }
        }
    }

    /**
     * Copies a model the user picked into the app's own storage and loads it.
     *
     * Every way this can fail is a state the screen can show. Nothing here fails silently: a wrong
     * file type, a copy that runs out of space, and a copy that fails to read are three different
     * lines, because a silent failure in this path looks exactly like the app being broken.
     */
    fun importModel(modelDir: File, displayName: String?, open: () -> InputStream?): Boolean {
        if (displayName == null || !displayName.endsWith(".gguf", ignoreCase = true)) {
            status = NovaStatus.Standby(
                what = "الملف اللي اخترته مش موديل",
                why = "لازم ملف بينتهي بـ.gguf"
            )
            return false
        }
        val target = File(modelDir, displayName)
        status = NovaStatus.Working("بننسخ الموديل", null)
        try {
            modelDir.mkdirs()
            val input = open() ?: run {
                status = NovaStatus.Failed("model_open", "مش قادر أقرا الملف اللي اخترته", System.currentTimeMillis())
                return false
            }
            input.use { from ->
                target.outputStream().use { to -> from.copyTo(to, bufferSize = 1 shl 16) }
            }
        } catch (t: Throwable) {
            /* Most often no space left. The message is the system's own words, not a guess. */
            status = NovaStatus.Failed("model_copy", t.toString(), System.currentTimeMillis())
            return false
        }
        if (!target.isFile || target.length() == 0L) {
            status = NovaStatus.Failed("model_copy", "النسخة طلعت فاضية: ${target.absolutePath}", System.currentTimeMillis())
            return false
        }
        start(modelDir)
        return status is NovaStatus.Ready || status is NovaStatus.Working
    }

    /**
     * Speaks the current answer, if there is one.
     *
     * Returns false when there is nothing to say or no voice is installed, and the state says which
     * - the screen never gets a button that does nothing quietly.
     */
    /**
     * Records the voice he picked. It is a visible choice with a visible answer: the line names the
     * voice and its size, and says plainly that the front end is not in yet, instead of pretending
     * to speak.
     */
    fun chooseVoice(entry: VoiceEntry) {
        status = NovaStatus.Standby(
            what = "الصوت المختار: ${entry.label} · ${VoiceCatalog.sizeLabel(entry.bytes)}",
            why = "الموديل جوّه التطبيق، والفرونت إند المصري هو اللي ناقص"
        )
    }

    /** The voice file could not be read. One line, and the reason, instead of an empty picker. */
    fun voiceCatalogUnreadable(why: String) {
        status = NovaStatus.Standby(what = "قايمة الأصوات مش مقروءة", why = why)
    }

    /** Lets the voice report what it is doing without owning the state itself. */
    fun showWorking(step: String, progress: Int?) {
        if (status is NovaStatus.Failed) return
        status = NovaStatus.Working(step, progress)
    }

    fun speak(): Boolean {
        val v = voice ?: run {
            status = NovaStatus.Standby(
                what = "الصوت لسه مش متسطّب",
                why = "محرك الصوت موجود في البناء، لكن الموديل بينزل أول مرة تتكلم"
            )
            return false
        }
        if (answer.isBlank()) return false
        status = NovaStatus.Working("بينطق بصوت فصحى", null)
        v.speak(answer) { result ->
            status = when (result) {
                is VoiceResult.Spoken -> NovaStatus.Ready(model = modelName, engine = "llama.cpp")
                is VoiceResult.Failed -> NovaStatus.Failed(result.code, result.cause, System.currentTimeMillis())
            }
        }
        return true
    }

    fun ask(prompt: String) {
        if (busy) return
        busy = true
        answer = ""
        status = NovaStatus.Working("بيفكر", null)
        engine.generate(GenerateRequest(prompt)) { event ->
            when (event) {
                is TokenEvent.Delta -> answer = event.text
                is TokenEvent.Done -> {
                    answer = event.text
                    busy = false
                    status = NovaStatus.Ready(model = modelName, engine = "llama.cpp")
                }
                is TokenEvent.Error -> {
                    busy = false
                    status = NovaStatus.Failed(code = event.code, cause = event.cause, at = System.currentTimeMillis())
                }
            }
        }
    }
}

/**
 * The real engine. The library is loaded lazily inside the engine, so a missing .so shows up as a
 * failed state with the linker's own words instead of a crash at startup.
 */
fun llamaEngine(): InferenceEngine = LlamaCppEngine(loadLibrary = { System.loadLibrary("nova_llama") })
