package com.nova.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nova.agent.Answer
import com.nova.agent.Approval
import com.nova.ui.screens.NovaPalette

/**
 * The one question that lets an action change the phone.
 *
 * It names the tool and the thing it will touch, and it has two answers. Dismissing it, or not
 * answering, is a no: nothing runs on silence.
 */
@Composable
fun ApprovalDialog(approval: Approval, onAnswer: (Answer) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAnswer(Answer.NO) },
        title = {
            Text("موافقة قبل التنفيذ", color = NovaPalette.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(approval.line, color = NovaPalette.text, fontSize = 14.sp, lineHeight = 21.sp)
                Text("لو مردّتش، مش هتتنفّذ.", color = NovaPalette.dim, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = { onAnswer(Answer.YES) }) {
                Text("أوافق", color = NovaPalette.gold, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer(Answer.NO) }) {
                Text("لأ", color = NovaPalette.dim)
            }
        },
    )
}
