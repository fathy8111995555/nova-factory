package com.nova.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object NovaPalette {
    val ink = Color(0xFF11100F)
    val surface = Color(0xFF1C1A17)
    val surfaceHi = Color(0xFF28241D)
    val line = Color(0xFF413A30)
    val gold = Color(0xFFE9C58F)
    val goldDim = Color(0xFFB79A73)
    val goldWash = Color(0xFF382C20)
    val bronze = Color(0xFF835936)
    val shade = Color(0xFF0C0B0B)
    val edge = Color(0xFF574939)
    val text = Color(0xFFF8F0E5)
    val dim = Color(0xFFC9BEB0)
    val danger = Color(0xFFFFAE9F)
    val ok = Color(0xFFA7D5B5)
}

internal object NovaType {
    val display = TextStyle(fontSize = 43.sp, lineHeight = 52.sp, fontWeight = FontWeight.ExtraBold)
    val heading = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
    val section = TextStyle(fontSize = 19.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
    val body = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal)
    val overline = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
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
            typography = Typography(
                headlineLarge = NovaType.display, headlineMedium = NovaType.heading,
                titleMedium = NovaType.section, bodyMedium = NovaType.body, labelMedium = NovaType.overline,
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

/** A floating, faceted Nova star. Rotation projects depth, instead of scaling a flat icon. */
@Composable
internal fun NovaOrbit(modifier: Modifier = Modifier) {
    val orbit = rememberInfiniteTransition(label = "Nova orbit")
    val phase by orbit.animateFloat(0f, 1f,
        animationSpec = infiniteRepeatable(tween(4800, easing = LinearEasing)), label = "Orbit phase")
    Canvas(modifier) {
        val d = size.minDimension
        val turn = phase * (2f * PI.toFloat())
        val yaw = .57f * sin(turn)
        val pitch = .18f * cos(turn)
        val roll = .09f * sin(turn + .55f)
        val float = sin(turn) * d * .052f
        val c = center + Offset(0f, float - d * .035f)
        val shadow = center + Offset(0f, d * .33f)
        drawOval(Brush.radialGradient(listOf(NovaPalette.shade.copy(alpha = .85f), Color.Transparent),
            center = shadow, radius = d * .32f), topLeft = shadow - Offset(d * .33f, d * .08f), size = Size(d * .66f, d * .16f))
        drawCircle(Brush.radialGradient(listOf(NovaPalette.bronze.copy(alpha = .28f), Color.Transparent), c, d * .49f), d * .49f, c)
        rotate(-21f, c) {
            drawOval(NovaPalette.goldDim.copy(alpha = .31f), topLeft = c - Offset(d * .43f, d * .23f),
                size = Size(d * .86f, d * .46f), style = Stroke(d * .008f))
            val mote = c + Offset(d * .43f * cos(turn), d * .23f * sin(turn))
            drawCircle(Brush.radialGradient(listOf(NovaPalette.gold.copy(alpha = .7f), Color.Transparent), mote, d * .065f), d * .065f, mote)
            drawCircle(NovaPalette.text, d * .016f, mote)
        }
        fun project(x: Float, y: Float, z: Float): Offset {
            val rx = x * cos(yaw) + z * sin(yaw)
            val rz = -x * sin(yaw) + z * cos(yaw)
            val ry = y * cos(pitch) - rz * sin(pitch)
            val depth = y * sin(pitch) + rz * cos(pitch)
            val k = d / (1f - depth * .65f)
            return c + Offset((rx * cos(roll) - ry * sin(roll)) * k, (ry * cos(roll) + rx * sin(roll)) * k)
        }
        val points = listOf(0f to -.30f, .083f to -.083f, .30f to 0f, .083f to .083f,
            0f to .30f, -.083f to .083f, -.30f to 0f, -.083f to -.083f)
        val near = points.map { (x, y) -> project(x, y, .02f) }
        val far = points.map { (x, y) -> project(x, y, -.09f) }
        val peak = project(0f, 0f, .15f)
        fun face(a: Offset, b: Offset, c: Offset, d: Offset? = null) = Path().apply {
            moveTo(a.x, a.y)
            lineTo(b.x, b.y)
            lineTo(c.x, c.y)
            if (d != null) lineTo(d.x, d.y)
            close()
        }
        near.indices.forEach { i ->
            val n = (i + 1) % near.size
            drawPath(face(far[i], far[n], near[n], near[i]), NovaPalette.bronze)
        }
        near.indices.forEach { i ->
            val n = (i + 1) % near.size
            val light = (.55f + .4f * cos(i * .79f + sin(turn) * .7f)).coerceIn(.12f, .93f)
            val shade = androidx.compose.ui.graphics.lerp(NovaPalette.bronze, NovaPalette.text, light)
            val shape = face(near[i], near[n], peak)
            drawPath(shape, Brush.linearGradient(listOf(shade, NovaPalette.gold), start = near[i], end = peak))
            drawLine(NovaPalette.text.copy(alpha = .15f), near[i], peak, d * .006f)
        }
    }
}

@Composable
fun NovaShell(current: NovaDestination, onPick: (NovaDestination) -> Unit, content: @Composable (NovaDestination) -> Unit) {
    val state = rememberSaveableStateHolder()
    val enter = remember(current) { Animatable(.55f) }
    LaunchedEffect(current) { enter.animateTo(1f, tween(330, easing = FastOutSlowInEasing)) }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(NovaPalette.surfaceHi, NovaPalette.ink, NovaPalette.shade))).statusBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer {
            alpha = enter.value
            translationY = (1f - enter.value) * 19.dp.toPx()
        }) { state.SaveableStateProvider(current.name) { content(current) } }
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(NovaPalette.surfaceHi, NovaPalette.surface)))
            .navigationBarsPadding().imePadding()) {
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
