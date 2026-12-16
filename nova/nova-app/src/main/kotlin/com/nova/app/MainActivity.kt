package com.nova.app

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nova.core.Diagnostic
import com.nova.core.NovaStatus
import com.nova.ui.ChatController
import com.nova.ui.VoiceResult
import com.nova.ui.StatusScreen
import com.nova.ui.llamaEngine
import java.io.File

/**
 * The one place the app's state lives. The screen renders it and keeps no copy.
 * Every change writes exactly one diagnostic line, from the same object the screen draws.
 */
class AppState {
    var status: NovaStatus by mutableStateOf(NovaStatus.Starting)
        private set

    fun set(next: NovaStatus) {
        status = next
        Log.i("NOVA", Diagnostic.log(next))
    }
}

class MainActivity : ComponentActivity() {

    private val appState = AppState()
    private lateinit var controller: ChatController
    private val modelDir: File by lazy { File(filesDir, "models") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        /* The voice prepares itself once, on its own thread: unpack the phoneme data, download the
           model if it is missing, and report every step. He sees the size before it starts. */
        val voice = SherpaVoice(filesDir, assets) { step, pct -> controller.showWorking(step, pct) }
        controller = ChatController(llamaEngine(), voice)
        Thread({
            when (val r = voice.prepare()) {
                is VoiceResult.Failed -> Log.i("NOVA", "voice: ${r.code} ${r.cause}")
                else -> Log.i("NOVA", "voice: ready")
            }
        }, "nova-voice-prepare").start()
        modelDir.mkdirs()

        setContent {
            /* The picker is the only way a model gets in, and the choice is remembered so it is
               made once. The copy is done by the controller, which turns every failure into a
               line the screen shows. */
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                if (uri != null) {
                    val name = displayName(uri)
                    controller.importModel(modelDir, name) {
                        contentResolver.openInputStream(uri)
                    }
                    if (controller.status is NovaStatus.Ready || controller.status is NovaStatus.Working) {
                        getSharedPreferences("nova", MODE_PRIVATE).edit().putString("model", name).apply()
                    }
                }
            }

            /* One direction only: the controller is the truth, the screen draws it, and the log
               line is written from the same object the screen is drawing. */
            LaunchedEffect(controller.status) { appState.set(controller.status) }
            StatusScreen(
                status = controller.status,
                answer = controller.answer,
                onPickModel = { picker.launch(arrayOf("application/octet-stream", "*/*")) },
                onSpeak = { controller.speak() }
            )
            LaunchedEffect(Unit) { controller.start(modelDir) }
        }
    }

    /** The name the picker reports, which is what the file is called in Downloads. */
    private fun displayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment
    }
}
