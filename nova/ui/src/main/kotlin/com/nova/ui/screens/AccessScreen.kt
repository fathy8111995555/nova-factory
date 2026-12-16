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
 * The permissions page. It shows where Shizuku stands and exactly one action that belongs to that
 * state, with «مش عايز» under it and nothing else: an action with no use in this state is not drawn.
 * The microphone is a separate card and a separate permission, asked for when it is used.
 *
 * Two ways out, and they mean different things. «مش عايز» is the decision: it says the page is not
 * wanted again and opens the app. «رجوع» only appears when the page was opened from the settings
 * after that decision, and it closes the page without touching the decision.
 */
@Composable
fun AccessScreen(
    snapshot: AccessSnapshot,
    firstRun: Boolean,
    onPair: () -> Unit,
    onAsk: () -> Unit,
    onCancel: () -> Unit,
    onReset: () -> Unit,
    onReconnect: () -> Unit,
    onSkip: () -> Unit,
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
            Section("٠١", "شيزوكو", "الحالة، والفعل اللي ليها بس. الاقتران اللاسلكي بيتم جوه تطبيق شيزوكو نفسه.") {
                AccessRow(shizukuLabel(snapshot.shizuku), shizukuTone(snapshot.shizuku))
                val action = shizukuAction(snapshot.shizuku)
                if (action != null) {
                    Spacer(Modifier.height(9.dp))
                    Button(
                        onClick = when (snapshot.shizuku) {
                            ShizukuState.STOPPED -> onPair
                            ShizukuState.NEEDS_GRANT -> onAsk
                            ShizukuState.ASKING -> onCancel
                            ShizukuState.DENIED -> onReset
                            else -> onReconnect
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    ) { Text(action, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                }
                Spacer(Modifier.height(7.dp))
                OutlinedButton(onClick = onSkip, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("مش عايز", maxLines = 1, softWrap = false)
                }
            }
            Section("٠٢", "المايك", "إذن منفصل، وبيتطلب لحظة التسجيل مش عند فتح التطبيق.") {
                AccessRow(micLabel(snapshot.mic), micTone(snapshot.mic))
                val seconds = snapshot.micSeconds
                if (seconds != null) {
                    Text("آخر تسجيل: $seconds ثانية", color = NovaPalette.gold, fontSize = 12.sp)
                }
                val failure = snapshot.micFailure
                if (failure != null) {
                    Text(failure.text, color = NovaPalette.danger, fontSize = 12.sp, lineHeight = 18.sp)
                }
                Spacer(Modifier.height(9.dp))
                when (snapshot.mic) {
                    MicState.NOT_ASKED, MicState.DENIED -> Button(
                        onClick = onMicAsk,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("اسمح بالمايك", maxLines = 1, softWrap = false) }

                    MicState.GRANTED -> Button(
                        onClick = onMicTest,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("جرّب المايك ثانيتين", maxLines = 1, softWrap = false) }

                    MicState.BLOCKED -> Button(
                        onClick = onAppSettings,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("افتح إعدادات التطبيق", maxLines = 1, softWrap = false) }
                }
            }
            /* First run: «مش عايز» is the way into the app, so a second button that does exactly the
               same thing is not drawn. Opened again from the settings: the decision already stands,
               so the only thing missing is a way back out of the page. */
            if (!firstRun) {
                OutlinedButton(
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text("رجوع", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** The one action this state has a use for, or nothing while the phone is still being read. */
private fun shizukuAction(state: ShizukuState): String? = when (state) {
    ShizukuState.CHECKING -> null
    ShizukuState.MISSING -> "إعادة اتصال"
    /* It opens the Shizuku app, so it says that. The pairing screen belongs to Shizuku, and a
       button that promises to pair from here would be promising something this app does not do. */
    ShizukuState.STOPPED -> "افتح شيزوكو"
    ShizukuState.NEEDS_GRANT -> "اسمح بشيزوكو"
    ShizukuState.ASKING -> "إلغاء"
    ShizukuState.GRANTED -> "إعادة اتصال"
    ShizukuState.DENIED -> "إعادة إعداد"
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
