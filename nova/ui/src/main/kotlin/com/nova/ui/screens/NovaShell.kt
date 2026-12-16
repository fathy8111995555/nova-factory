package com.nova.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object NovaPalette {
    val ink = Color(0xFF11100F)
    val surface = Color(0xFF1C1A17)
    val surfaceHi = Color(0xFF28241D)
    val line = Color(0xFF413A30)
    val gold = Color(0xFFE9C58F)
    val goldDim = Color(0xFFB79A73)
    val goldWash = Color(0xFF382C20)
    val text = Color(0xFFF8F0E5)
    val dim = Color(0xFFC9BEB0)
    val danger = Color(0xFFFFAE9F)
    val ok = Color(0xFFA7D5B5)
}

@Composable
fun NovaTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = NovaPalette.gold, onPrimary = NovaPalette.ink,
                primaryContainer = NovaPalette.goldWash, onPrimaryContainer = NovaPalette.gold,
                background = NovaPalette.ink, onBackground = NovaPalette.text,
                surface = NovaPalette.surface, onSurface = NovaPalette.text,
                surfaceVariant = NovaPalette.surfaceHi, onSurfaceVariant = NovaPalette.dim,
                outline = NovaPalette.goldDim, outlineVariant = NovaPalette.line,
                error = NovaPalette.danger,
            ),
            content = content,
        )
    }
}

enum class NovaDestination(val label: String) {
    HOME("الرئيسية"), CHAT("الشات"), BOOKS("الكتب"), SETTINGS("الإعدادات"), DIAG("التشخيص"),
}

/** A four-point star and two tilted orbits, drawn in vector at any size. */
@Composable
internal fun NovaMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val d = size.minDimension
        val c = center
        drawCircle(NovaPalette.goldDim.copy(alpha = .44f), d * .44f, c, style = Stroke(d * .009f))
        drawCircle(NovaPalette.goldDim.copy(alpha = .22f), d * .365f, c, style = Stroke(d * .009f))
        drawCircle(NovaPalette.gold, d * .024f, c + Offset(d * .337f, -d * .276f))
        val points = listOf(0f to -.28f, .063f to -.063f, .28f to 0f, .063f to .063f,
            0f to .28f, -.063f to .063f, -.28f to 0f, -.063f to -.063f)
        val star = Path().apply {
            points.forEachIndexed { i, (x, y) ->
                if (i == 0) moveTo(c.x + x * d, c.y + y * d) else lineTo(c.x + x * d, c.y + y * d)
            }
            close()
        }
        drawPath(star, Brush.verticalGradient(listOf(NovaPalette.text, NovaPalette.gold, NovaPalette.goldDim)))
    }
}

@Composable
fun NovaShell(current: NovaDestination, onPick: (NovaDestination) -> Unit, content: @Composable (NovaDestination) -> Unit) {
    Column(Modifier.fillMaxSize().background(NovaPalette.ink).statusBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) { content(current) }
        Column(Modifier.fillMaxWidth().background(NovaPalette.surface).navigationBarsPadding().imePadding()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(NovaPalette.line))
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (destination in NovaDestination.entries) {
                    val selected = current == destination
                    val shape = RoundedCornerShape(13.dp)
                    val tone = if (selected) NovaPalette.gold else NovaPalette.dim
                    Column(
                        Modifier.weight(1f).heightIn(min = 54.dp).clip(shape)
                            .background(if (selected) NovaPalette.goldWash else Color.Transparent)
                            .border(1.dp, if (selected) NovaPalette.goldDim else Color.Transparent, shape)
                            .selectable(selected = selected, role = Role.Tab, onClick = { onPick(destination) })
                            .padding(horizontal = 2.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        DestinationIcon(destination, tone)
                        Spacer(Modifier.height(2.dp))
                        Text(destination.label, color = tone, fontSize = 10.sp, lineHeight = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationIcon(destination: NovaDestination, tone: Color) {
    if (destination == NovaDestination.HOME) {
        NovaMark(Modifier.size(21.dp))
        return
    }
    Canvas(Modifier.size(20.dp)) {
        val d = size.minDimension
        fun point(x: Float, y: Float) = Offset(x * d, y * d)
        fun glyph(vararg pairs: Pair<Float, Float>) {
            val path = Path().apply {
                pairs.forEachIndexed { i, p ->
                    val o = point(p.first, p.second)
                    if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                }
            }
            drawPath(path, tone, style = Stroke(d * .07f, cap = StrokeCap.Round))
        }
        when (destination) {
            NovaDestination.CHAT -> {
                glyph(.19f to .18f, .82f to .18f, .82f to .69f, .48f to .69f, .25f to .87f, .25f to .69f, .19f to .69f, .19f to .18f)
                drawCircle(tone, d * .033f, point(.4f, .44f)); drawCircle(tone, d * .033f, point(.6f, .44f))
            }
            NovaDestination.BOOKS -> {
                glyph(.5f to .32f, .16f to .19f, .16f to .74f, .5f to .85f, .84f to .74f, .84f to .19f, .5f to .32f, .5f to .85f)
            }
            NovaDestination.SETTINGS -> {
                glyph(.14f to .3f, .86f to .3f); glyph(.14f to .7f, .86f to .7f)
                drawCircle(tone, d * .105f, point(.37f, .3f)); drawCircle(tone, d * .105f, point(.66f, .7f))
            }
            NovaDestination.DIAG -> {
                drawRect(tone, topLeft = point(.16f, .2f), size = Size(d * .68f, d * .6f), style = Stroke(d * .06f))
                glyph(.21f to .53f, .35f to .53f, .45f to .36f, .56f to .64f, .66f to .49f, .81f to .49f)
            }
            else -> Unit
        }
    }
}
