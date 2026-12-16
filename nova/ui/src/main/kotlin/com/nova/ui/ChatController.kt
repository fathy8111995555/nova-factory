package com.nova.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nova.core.NovaStatus
import com.nova.engine.GenerateRequest
import com.nova.engine.InferenceEngine
import com.nova.engine.LlamaCppEngine
import com.nova.engine.LoadResult
import com.nova.engine.TokenEvent
import com.nova.engine.toStatus
import java.io.File

/**
 * The one holder of the conversation state. The screen renders what this says and keeps nothing.
 *
 * It lives in :ui because :app may depend on :ui and :core but not on :engine (checkDeps enforces
 * that), so :ui is the only module that can see both the engine and the status type.
 */
class ChatController(private val engine: InferenceEngine) {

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
