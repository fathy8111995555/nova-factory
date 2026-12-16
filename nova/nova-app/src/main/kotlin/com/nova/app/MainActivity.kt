package com.nova.app

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nova.core.Diagnostic
import com.nova.core.NovaStatus
import com.nova.ui.ChatController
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        controller = ChatController(llamaEngine())

        setContent {
            /* One direction only: the controller is the truth, the screen draws it, and the log
               line is written from the same object the screen is drawing. */
            LaunchedEffect(controller.status) { appState.set(controller.status) }
            StatusScreen(status = controller.status, answer = controller.answer)
            LaunchedEffect(Unit) {
                val models = File(filesDir, "models")
                models.mkdirs()
                controller.start(models)
            }
        }
    }

    override fun onDestroy() {
        controller.let { /* the engine is owned by the controller for the life of the activity */ }
        super.onDestroy()
    }
}
