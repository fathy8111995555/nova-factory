package com.nova.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nova.core.Diagnostic
import com.nova.core.NovaStatus
import com.nova.core.VoiceEntry
import com.nova.ui.screens.NovaHeader
import com.nova.ui.screens.NovaMark
import com.nova.ui.screens.NovaPalette
import com.nova.ui.screens.NovaTheme
import com.nova.ui.screens.NovaStateCard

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
    modelName: String? = null,
    onOpenSettings: (() -> Unit)? = null,
    /* The microphone row. It says what the microphone is doing and nothing about what was said:
       the turn rule decides when to stop, and turning sound into words is the recognizer's job. */
    micLine: String? = null,
    micListening: Boolean = false,
    onMic: (() -> Unit)? = null,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    val textLimit = 1200
    val generating = replyInProgress != null
    val sendEnabled = modelReady && !isLoading && !generating && draft.isNotBlank() && draft.length <= textLimit
    val line = Diagnostic.line(status)
    val listState = rememberLazyListState()
    val focus = LocalFocusManager.current

    LaunchedEffect(messages.size, generating) {
        val last = messages.lastIndex + if (generating) 1 else 0
        if (last >= 0) listState.scrollToItem(last)
    }

    NovaTheme {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(NovaPalette.surfaceHi, NovaPalette.ink, NovaPalette.shade)))) {
            NovaHeader("محادثة", "نوفا", "اسأل بطريقتك.")
            if (messages.isEmpty() && !generating) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    NovaStateCard(
                        label = "محادثة نوفا",
                        title = if (modelReady) "ابدأ الشات برسالة." else if (status is NovaStatus.Failed) "الموديل مش جاهز" else "بحمّل الموديل…",
                        detail = if (modelReady) "اسأل عن فكرة أو عن حاجة بتحاول تفهمها." else null,
                        modifier = Modifier.align(Alignment.Center), alert = status is NovaStatus.Failed,
                        motion = !modelReady && status !is NovaStatus.Failed,
                    )
                }
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("chat_messages"), state = listState,
                    contentPadding = PaddingValues(horizontal = 15.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(messages, key = { it.id }) { message ->
                        MessageBubble(message.fromUser, message.text, canHear = !message.fromUser && !voiceBusy &&
                            (selectedVoice != null || onOpenSettings != null)) {
                            if (selectedVoice == null) onOpenSettings?.invoke() else onHear(message.text)
                        }
                    }
                    if (generating) item(key = "reply-in-progress") {
                        MessageBubble(false, replyInProgress.orEmpty().ifBlank { "نوفا بتكتب…" }, canHear = false, working = true) {}
                    }
                }
            }
            val failed = status is NovaStatus.Failed
            val tone = if (failed) NovaPalette.danger else if (modelReady && !generating) NovaPalette.ok else NovaPalette.gold
            Column(Modifier.fillMaxWidth().background(NovaPalette.surface).padding(horizontal = 13.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(tone))
                    Text(line.text, modifier = Modifier.weight(1f).testTag("chat_status"), color = tone, fontSize = 11.sp,
                        lineHeight = 15.sp, maxLines = 2)
                    if (onOpenSettings != null) TextButton(onClick = onOpenSettings) { Text("الإعدادات", fontSize = 11.sp) }
                }
                line.cause?.let { Text(it, color = NovaPalette.danger, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 2) }
                micLine?.let {
                    Text(it, modifier = Modifier.testTag("chat_mic_line"),
                        color = if (micListening) NovaPalette.gold else NovaPalette.text, fontSize = 11.sp,
                        lineHeight = 15.sp, maxLines = 2)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(draft, { draft = it }, modifier = Modifier.weight(1f).testTag("chat_input"),
                        placeholder = { Text("اكتب رسالتك") }, maxLines = 3, isError = draft.length > textLimit,
                        shape = RoundedCornerShape(17.dp))
                    if (onMic != null) TextButton(onClick = onMic, modifier = Modifier.heightIn(min = 48.dp).testTag("chat_mic")) {
                        Text(if (micListening) "سيب" else "اتكلم", fontSize = 13.sp,
                            color = if (micListening) NovaPalette.danger else NovaPalette.gold)
                    }
                    Button(enabled = sendEnabled, modifier = Modifier.heightIn(min = 48.dp), onClick = {
                        if (onSend(draft)) { draft = ""; focus.clearFocus() }
                    }) { Text("إرسال") }
                }
                if (draft.length > textLimit) Text("الرسالة طويلة. الحد $textLimit حرف.", color = NovaPalette.danger, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun MessageBubble(fromUser: Boolean, text: String, canHear: Boolean, working: Boolean = false, hear: () -> Unit) {
    val shape = if (fromUser) RoundedCornerShape(topStart = 4.dp, topEnd = 17.dp, bottomStart = 17.dp, bottomEnd = 17.dp)
        else RoundedCornerShape(topStart = 17.dp, topEnd = 4.dp, bottomStart = 17.dp, bottomEnd = 17.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (fromUser) Alignment.Start else Alignment.End) {
        Column(Modifier.widthIn(max = 360.dp).fillMaxWidth(if (fromUser) .85f else .95f)
            .clip(shape).background(Brush.verticalGradient(if (fromUser)
                listOf(NovaPalette.goldWash, NovaPalette.surfaceHi) else listOf(NovaPalette.surfaceHi, NovaPalette.surface)))
            .border(1.dp, NovaPalette.line, shape).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (!fromUser) NovaMark(Modifier.size(18.dp))
                Text(if (fromUser) "أنت" else if (working) "نوفا · بتكتب" else "نوفا", color = NovaPalette.gold,
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(text, color = NovaPalette.text, fontSize = 15.sp, lineHeight = 23.sp)
            if (canHear) TextButton(onClick = hear) { Text("اسمع", fontSize = 13.sp) }
        }
    }
}
