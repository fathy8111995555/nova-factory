package com.nova.ui.asr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * What the download screen is doing, with no Android in it.
 *
 * The speech model is 71.8 MB and is not in the APK, so the first open has to say the size before
 * a byte moves, show how far it got, and stop when asked. Every string and every rule here is
 * plain Kotlin so the JVM tests can check them without an emulator.
 */
sealed interface NawahDownload {

    /** Nothing started: the screen shows the size and the start button. */
    data object Idle : NawahDownload

    /** Bytes are moving. [total] is the whole plan, not the current file. */
    data class Running(val done: Long, val total: Long) : NawahDownload {
        val fraction: Float
            get() = if (total <= 0L) 0f else (done.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)

        /** "٤١٫٢ ميجا من ٧١٫٨ ميجا": the number a person can check against their data plan. */
        val line: String get() = "${AsrInstall.human(done)} من ${AsrInstall.human(total)}"
    }

    /** The install stopped with a reason to show as it is. */
    data class Failed(val reason: String) : NawahDownload

    /** Every pinned file is on disk and its digest matched. */
    data object Done : NawahDownload

    companion object {
        /**
         * The consent rule: a metered network never starts this download without an explicit yes.
         * A Wi-Fi network needs nothing.
         */
        fun mayStart(metered: Boolean, consent: Boolean): Boolean = !metered || consent

        /** The words above the button, including the size, before anything is fetched. */
        fun intro(plan: AsrInstallPlan): String =
            plan.sizeLine() + "\nينزل مرة واحدة، وبعدها التفريغ بيشتغل من غير نت."

        /** The label on the start button. */
        fun startLabel(state: NawahDownload): String = when (state) {
            is NawahDownload.Failed -> "جرّب تاني"
            else -> "نزّل الموديل"
        }
    }
}

/**
 * The screen itself: the size, a bar that moves, a cancel that stops between progress reports.
 *
 * [metered] is the current network; when it is metered the screen asks for a yes before the start
 * button does anything, and the answer is held by the caller so a rotation does not lose it.
 */
@Composable
fun NawahDownloadScreen(
    state: NawahDownload,
    plan: AsrInstallPlan,
    metered: Boolean,
    consent: Boolean,
    onConsent: (Boolean) -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.material3.MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("موديل التفريغ", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(NawahDownload.intro(plan), fontSize = 16.sp, lineHeight = 24.sp)

            when (state) {
                is NawahDownload.Running -> {
                    Text(state.line, fontSize = 15.sp)
                    Bar(state.fraction)
                    TextButton(onClick = onCancel) { Text("إلغاء") }
                }

                is NawahDownload.Failed -> {
                    Text(state.reason, fontSize = 15.sp)
                    if (metered) ConsentRow(consent, onConsent)
                    Button(onClick = onStart, enabled = NawahDownload.mayStart(metered, consent)) {
                        Text(NawahDownload.startLabel(state))
                    }
                }

                NawahDownload.Idle -> {
                    if (metered) ConsentRow(consent, onConsent)
                    Button(onClick = onStart, enabled = NawahDownload.mayStart(metered, consent)) {
                        Text(NawahDownload.startLabel(state))
                    }
                }

                /* Done never reaches the screen: the caller stops showing it. Kept so the when is total. */
                NawahDownload.Done -> Text("الموديل جاهز.", fontSize = 15.sp)
            }
        }
    }
}

/** One bar, drawn by hand so it does not depend on which progress-indicator signature is compiled. */
@Composable
private fun Bar(fraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(androidx.compose.material3.MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun ConsentRow(consent: Boolean, onConsent: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = consent, onCheckedChange = onConsent)
        Text("اسمح بالتنزيل على بيانات الموبايل", fontSize = 15.sp)
    }
}
