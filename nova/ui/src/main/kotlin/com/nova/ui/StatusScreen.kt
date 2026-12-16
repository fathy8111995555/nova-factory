package com.nova.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nova.core.Diagnostic
import com.nova.core.NovaStatus
import com.nova.core.StatusLine
import com.nova.core.VoiceCatalog
import com.nova.core.VoiceEntry

/**
 * Renders the state it is given and keeps nothing of its own. There is no local copy that could
 * disagree with the holder, which is the point of the whole layout.
 */
@Composable
fun StatusScreen(
    status: NovaStatus,
    answer: String? = null,
    onPickModel: (() -> Unit)? = null,
    onSpeak: (() -> Unit)? = null,
    voices: List<VoiceEntry> = emptyList(),
    selectedVoice: String? = null,
    onPickVoice: ((VoiceEntry) -> Unit)? = null
) {
    val line = Diagnostic.line(status)
    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF07080B)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("نوفا", color = Color(0xFFEDEFF5), fontSize = 30.sp)
                Spacer(Modifier.height(14.dp))
                Text(
                    line.text,
                    color = colorFor(line),
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center
                )
                line.cause?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = Color(0xFF9AA3B2), fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                /* The reply is the answer itself, not a status: it goes under the line, in the
                   reading colour, and it is the only thing on this screen that came from the model. */
                /* The picker is a visible choice, never hidden behaviour: he decides which model
                   the app uses, and the app says what it did with it. */
                onPickModel?.let {
                    Spacer(Modifier.height(26.dp))
                    Button(onClick = it) { Text("اختار موديل .gguf") }
                }
                /* Every voice in the file is offered, with the name and the size that row carries.
                   The one he is on stays visible and disabled, so the screen says what is chosen
                   instead of leaving him to guess. */
                if (onPickVoice != null && voices.isNotEmpty()) {
                    Spacer(Modifier.height(24.dp))
                    Text("الصوت", color = Color(0xFF9AA3B2), fontSize = 13.sp)
                    voices.forEach { v ->
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { onPickVoice(v) }, enabled = v.id != selectedVoice) {
                            Text("${v.label} · ${VoiceCatalog.sizeLabel(v.bytes)}")
                        }
                    }
                }
                /* Offered only when there is an answer and a voice. */
                if (onSpeak != null && !answer.isNullOrBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onSpeak) { Text(VOICE_LABEL) }
                }
                answer?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(22.dp))
                    Text(it, color = Color(0xFFEDEFF5), fontSize = 15.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private fun colorFor(line: StatusLine): Color = when (line.level) {
    StatusLine.Level.OK -> Color(0xFF7CE0A1)
    StatusLine.Level.ERROR -> Color(0xFFFF8A8A)
    StatusLine.Level.WORK -> Color(0xFFD9C27A)
    StatusLine.Level.INFO -> Color(0xFFEDEFF5)
}
