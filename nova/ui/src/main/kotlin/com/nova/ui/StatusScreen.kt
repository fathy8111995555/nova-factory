package com.nova.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nova.core.Diagnostic
import com.nova.core.NovaStatus
import com.nova.core.VoiceCatalog
import com.nova.core.VoiceEntry

@Composable
fun StatusScreen(
    status: NovaStatus,
    messages: List<ChatMessage>,
    replyInProgress: String?,
    modelReady: Boolean,
    isLoading: Boolean,
    onSend: (String) -> Boolean,
    onPickModel: () -> Unit,
    voices: List<VoiceEntry>,
    selectedVoice: String?,
    onPickVoice: (VoiceEntry) -> Unit,
    onHear: (String) -> Unit,
    voiceBusy: Boolean,
    onVoiceNotice: () -> Unit,
    logo: Painter? = null,
    modelName: String? = null
) {
    var draft by rememberSaveable { mutableStateOf("") }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val textLimit = 1200
    val generating = replyInProgress != null
    val sendEnabled = modelReady && !isLoading && !generating && draft.isNotBlank() && draft.length <= textLimit
    val line = Diagnostic.line(status)
    val listState = rememberLazyListState()

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFE7C878))) {
            Surface(color = Color(0xFF101216), modifier = Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            logo?.let { Image(it, contentDescription = null, modifier = Modifier.size(34.dp)) }
                            Text("نوفا", color = Color(0xFFF4DEA2), style = MaterialTheme.typography.titleLarge)
                        }
                        TextButton(onClick = { settingsOpen = true }) { Text("الإعدادات") }
                    }
                    if (messages.isEmpty() && !generating) {
                        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                            Text(if (modelReady) "ابدأ الشات برسالة." else "عشان تبدأ الشات، اختار موديل من الإعدادات.", color = Color(0xFFB9C0CC))
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).testTag("chat_messages"),
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(messages, key = { it.id }) { message ->
                                MessageBubble(message.fromUser, message.text, canHear = !message.fromUser && !voiceBusy) {
                                    if (selectedVoice == null) settingsOpen = true else onHear(message.text)
                                }
                            }
                            if (generating) item(key = "reply-in-progress") {
                                MessageBubble(false, replyInProgress.orEmpty().ifBlank { "بتكتب…" }, canHear = false) {}
                            }
                        }
                    }
                    Text(
                        line.text,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag("chat_status"),
                        color = if (status is NovaStatus.Failed) MaterialTheme.colorScheme.error else Color(0xFFB9C0CC),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2
                    )
                    line.cause?.let {
                        Text(it, modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextField(
                            value = draft,
                            onValueChange = { draft = it },
                            modifier = Modifier.weight(1f).testTag("chat_input"),
                            placeholder = { Text("اكتب رسالتك") },
                            maxLines = 4,
                            isError = draft.length > textLimit
                        )
                        Button(enabled = sendEnabled, onClick = { if (onSend(draft)) draft = "" }) { Text("إرسال") }
                    }
                    if (draft.length > textLimit) {
                        Text("الرسالة طويلة. الحد $textLimit حرف.", modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (settingsOpen) {
                Surface(color = Color(0xFF101216), modifier = Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize().safeDrawingPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("الإعدادات", style = MaterialTheme.typography.titleLarge, color = Color(0xFFF4DEA2))
                            TextButton(onClick = { settingsOpen = false }) { Text("رجوع للشات") }
                        }
                        Button(
                            enabled = !isLoading && !generating,
                            onClick = { settingsOpen = false; onPickModel() },
                            modifier = Modifier.padding(top = 20.dp)
                        ) { Text("اختار موديل gguf") }
                        Text(
                            modelName?.let { "الموديل الشغال: $it" } ?: "مفيش موديل مختار",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFB9C0CC),
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        Text("المحركات", style = MaterialTheme.typography.titleSmall, color = Color(0xFFF4DEA2), modifier = Modifier.padding(top = 28.dp))
                        EngineRow("محرك النص", "llama.cpp", "المحرك الوحيد المتاح للنص")
                        EngineRow("محرك الصوت", "ONNX Runtime", "محرك واحد بيشغّل الصوتين")
                        Text("الصوت", style = MaterialTheme.typography.titleSmall, color = Color(0xFFF4DEA2), modifier = Modifier.padding(top = 28.dp))
                        voices.firstOrNull()?.let {
                            Text(
                                "حجم الموديل المشترك: ${VoiceCatalog.sizeLabel(it.bytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB9C0CC),
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        voices.forEach { voice ->
                            val checked = voice.id == selectedVoice
                            TextButton(enabled = !voiceBusy, onClick = { onPickVoice(voice) }, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    if (checked) "✓ ${voice.label}" else voice.label,
                                    color = if (checked) Color(0xFFF4DEA2) else Color(0xFFF1F3F7),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                        TextButton(onClick = onVoiceNotice, modifier = Modifier.padding(top = 20.dp)) { Text("تراخيص الصوت") }
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineRow(role: String, name: String, note: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text("$role · $name", style = MaterialTheme.typography.bodyMedium, color = Color(0xFFF4DEA2))
        Text(note, style = MaterialTheme.typography.bodySmall, color = Color(0xFFB9C0CC))
    }
}

@Composable
private fun MessageBubble(fromUser: Boolean, text: String, canHear: Boolean, hear: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (fromUser) Alignment.Start else Alignment.End) {
        Surface(
            Modifier.widthIn(max = 360.dp).fillMaxWidth(0.92f),
            shape = MaterialTheme.shapes.large,
            color = if (fromUser) Color(0xFF39301D) else Color(0xFF20242C)
        ) {
            Column(Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                Text(if (fromUser) "أنت" else "نوفا", style = MaterialTheme.typography.labelMedium, color = Color(0xFFE7C878))
                Text(text, style = MaterialTheme.typography.bodyLarge, color = Color(0xFFF4F1EB))
                if (canHear) TextButton(onClick = hear) { Text("اسمع") }
            }
        }
    }
}
