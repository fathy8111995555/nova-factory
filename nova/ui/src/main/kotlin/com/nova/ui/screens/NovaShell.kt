package com.nova.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The app's colours in one place: deep ink, warm gold, no borrowed palette. */
object NovaPalette {
    val ink = Color(0xFF0A0B0D)
    val surface = Color(0xFF14161C)
    val surfaceHi = Color(0xFF1D212B)
    val line = Color(0xFF262B36)
    val gold = Color(0xFFE2C08D)
    val goldDim = Color(0xFF8A7350)
    val text = Color(0xFFF3F4F6)
    val dim = Color(0xFFB9C0CC)
    val danger = Color(0xFFFF8A80)
    val ok = Color(0xFF8FD6A8)
}

@Composable
fun NovaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = NovaPalette.gold,
            onPrimary = NovaPalette.ink,
            background = NovaPalette.ink,
            onBackground = NovaPalette.text,
            surface = NovaPalette.surface,
            onSurface = NovaPalette.text,
            surfaceVariant = NovaPalette.surfaceHi,
            onSurfaceVariant = NovaPalette.dim,
            error = NovaPalette.danger,
        ),
        typography = Typography(),
        content = content,
    )
}

/** Where the app is. One list, so navigation cannot drift from what is drawn. */
enum class NovaDestination(val label: String) {
    HOME("الرئيسية"),
    CHAT("الشات"),
    BOOKS("الكتب"),
    SETTINGS("الإعدادات"),
    DIAG("التشخيص"),
}

/**
 * The frame every screen lives in: a screen area that fades and settles when it changes, and one
 * bar that always says where you are and how to leave.
 */
@Composable
fun NovaShell(
    current: NovaDestination,
    onPick: (NovaDestination) -> Unit,
    content: @Composable (NovaDestination) -> Unit,
) {
    var target by remember(current) { mutableStateOf(0.2f) }
    LaunchedEffect(current) { target = 1f }
    val appear by animateFloatAsState(targetValue = target, animationSpec = tween(260), label = "appear")

    Column(Modifier.fillMaxSize().background(NovaPalette.ink)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .alpha(appear)
                    .offset(y = (18 * (1f - appear)).dp),
            ) {
                content(current)
            }
        }
        NovaBottomBar(current, onPick)
    }
}

@Composable
private fun NovaBottomBar(current: NovaDestination, onPick: (NovaDestination) -> Unit) {
    /* The bar is the only way between screens: it must stay above the system navigation and above
       an open keyboard, not slide under either of them. */
    Column(Modifier.fillMaxWidth().background(NovaPalette.surface).navigationBarsPadding().imePadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(NovaPalette.line))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NovaDestination.entries.forEach { destination ->
                val selected = destination == current
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onPick(destination) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Box(
                        Modifier
                            .size(if (selected) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (selected) NovaPalette.gold else NovaPalette.goldDim),
                    )
                    Spacer(Modifier.height(4.dp))
                    androidx.compose.material3.Text(
                        text = destination.label,
                        color = if (selected) NovaPalette.gold else NovaPalette.dim,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}
