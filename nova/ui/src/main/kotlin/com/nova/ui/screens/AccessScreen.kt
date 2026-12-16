package com.nova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nova.ui.access.AccessSnapshot
import com.nova.ui.access.MicState
import com.nova.ui.access.ShizukuState

/**
 * The permissions page: the state of Shizuku, the wireless pairing hand-off, and the microphone,
 * each with the actions that actually do something. Nothing here decides anything by itself; every
 * control calls back into the app, and the screen draws the snapshot it is given.
 */
@Composable
fun AccessScreen(
    snapshot: AccessSnapshot,
    firstRun: Boolean,
    onPair: () -> Unit,
    onAsk: () -> Unit,
    onReject: () -> Unit,
    onCancel: () -> Unit,
    onReset: () -> Unit,
    onReconnect: () -> Unit,
    onMicAsk: () -> Unit,
    onMicTest: () -> Unit,
    onAppSettings: () -> Unit,
    onDone: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(NovaPalette.surfaceHi, NovaPalette.ink, NovaPalette.shade)))
            .statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).testTag("nova_access_scroll"),
    ) {
        NovaHeader(
            "صلاحيات نوفا",
            "الصلاحيات",
            "شيزوكو بتدي نوفا تشوف الجهاز. المايك ليه إذن لوحده، وبيتطلب وقت الاستخدام.",
        ) { NovaOrbit(Modifier.size(72.dp)) }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(17.dp)) {
            Section("٠١", "شيزوكو", "الحالة، والاقتران اللاسلكي، والموافقة.") {
                AccessRow(shizukuLabel(snapshot.shizuku), shizukuTone(snapshot.shizuku))
                Spacer(Modifier.height(9.dp))
                Button(
                    onClick = onPair,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                ) { Text("اقترن لاسلكي", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onAsk,
                        enabled = snapshot.shizuku != ShizukuState.ASKING,
                        modifier = Modifier.weight(1f),
                    ) { Text("اسمح بشيزوكو") }
                    OutlinedButton(onClick = onReject, modifier = Modifier.weight(1f)) { Text("مش عايز") }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f)) { Text("إعادة إعداد") }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onReconnect, modifier = Modifier.fillMaxWidth()) { Text("إعادة اتصال") }
            }
            Section("٠٢", "المايك", "إذن منفصل، وبيتطلب لحظة التسجيل مش عند فتح التطبيق.") {
                AccessRow(micLabel(snapshot.mic), micTone(snapshot.mic))
                if (snapshot.micSeconds != null) {
                    Text("آخر تسجيل: ${snapshot.micSeconds} ثانية", color = NovaPalette.gold, fontSize = 12.sp)
                }
                Spacer(Modifier.height(9.dp))
                when (snapshot.mic) {
                    MicState.NOT_ASKED, MicState.DENIED -> Button(
                        onClick = onMicAsk,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("اسمح بالمايك") }

                    MicState.GRANTED -> Button(
                        onClick = onMicTest,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("جرّب المايك ثانيتين") }

                    MicState.BLOCKED -> Button(
                        onClick = onAppSettings,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("افتح إعدادات التطبيق") }
                }
            }
            val notice = snapshot.notice
            if (notice != null) {
                Panel { Text(notice, color = NovaPalette.text, style = NovaType.body) }
            }
            if (firstRun) {
                Button(
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    /* One short line: the longer label wrapped and the two lines landed on top of
                       each other on the phone-sized render. */
                    Text("كمّل", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun AccessRow(label: String, tone: Color) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(NovaPalette.ink)
            .border(1.dp, NovaPalette.line, RoundedCornerShape(13.dp))
            .heightIn(min = 46.dp).padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(tone))
        Text(
            label, color = tone, fontSize = 14.sp, lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Start, modifier = Modifier.weight(1f),
        )
    }
}

private fun shizukuLabel(state: ShizukuState): String = when (state) {
    ShizukuState.CHECKING -> "بنفحص شيزوكو…"
    ShizukuState.MISSING -> "شيزوكو مش متسطّب"
    ShizukuState.STOPPED -> "متسطّب · الخدمة واقفة"
    ShizukuState.NEEDS_GRANT -> "الخدمة شغالة · ناقص موافقة"
    ShizukuState.GRANTED -> "متوصل بشيزوكو"
    ShizukuState.DENIED -> "مرفوض"
    ShizukuState.ASKING -> "بنستنى موافقتك"
}

private fun shizukuTone(state: ShizukuState): Color = when (state) {
    ShizukuState.GRANTED -> NovaPalette.ok
    ShizukuState.DENIED -> NovaPalette.danger
    ShizukuState.ASKING, ShizukuState.NEEDS_GRANT -> NovaPalette.gold
    else -> NovaPalette.dim
}

private fun micLabel(state: MicState): String = when (state) {
    MicState.NOT_ASKED -> "لسه ما اتطلبش"
    MicState.GRANTED -> "مسموح"
    MicState.DENIED -> "مرفوض"
    MicState.BLOCKED -> "مرفوض نهائيًا"
}

private fun micTone(state: MicState): Color = when (state) {
    MicState.GRANTED -> NovaPalette.ok
    MicState.DENIED, MicState.BLOCKED -> NovaPalette.danger
    MicState.NOT_ASKED -> NovaPalette.dim
}
