package com.nova.app

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nova.core.Diagnostic
import com.nova.core.NovaStatus
import com.nova.ui.StatusScreen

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        /* Stage 0 has no engine and no model on purpose. The line says exactly that, and it is
           the truth of this build rather than a placeholder dressed up as readiness. */
        appState.set(
            NovaStatus.Standby(
                what = "الأساس جاهز · المحرك لسه مش موصول",
                why = "ده بناء المرحلة صفر: الأساس والترتيب والفهرس وسجل التشخيص"
            )
        )

        setContent {
            StatusScreen(appState.status)
        }
    }
}
