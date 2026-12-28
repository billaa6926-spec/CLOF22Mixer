package com.clof22.mixer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.clof22.mixer.Meters
import com.clof22.mixer.audio.NativeDsp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * All animations read their State inside the draw phase only, so a new frame redraws
 * the canvas without recomposing the screen.
 */

/** Seconds since the screen appeared, updated every frame. */
@Composable
fun rememberTime(): State<Float> = produceState(0f) {
    var start = 0L
    while (true) withFrameNanos {
        if (start == 0L) start = it
        value = (it - start) / 1e9f
    }
}

private const val BANDS = 16
private const val TAU = (2 * PI).toFloat()

private fun spectrumLevel(meters: Meters, i: Int) = levelFraction(meters.values[5 + i] * 2f)

/** Points spread evenly over a unit sphere (Fibonacci lattice). */
private fun spherePoints(count: Int): List<FloatArray> = List(count) { i ->
    val y = 1 - 2 * (i + 0.5f) / count
    val r = sqrt(1 - y * y)
    val a = i * 2.39996f
    floatArrayOf(r * cos(a), y, r * sin(a))
}

/** Rotating dotted globe that pulses with the music, wrapped in a circular spectrum. */
@Composable
fun Globe(skin: Skin, time: State<Float>, meters: State<Meters>, live: Boolean, modifier: Modifier = Modifier) {
    val points = remember { spherePoints(420) }
    Canvas(modifier.fillMaxWidth().height(280.dp).semantics { contentDescription = "Animated audio visualizer" }) {
        val t = time.value
        val m = meters.value
        val energy = levelFraction((m.values[2] + m.values[3]) / 2)
        val radius = size.minDimension * 0.27f * (1 + 0.08f * energy)
        val c = center

        drawCircle(
            Brush.radialGradient(
                listOf(skin.violet.copy(alpha = 0.25f + 0.4f * energy), Color.Transparent),
                center = c, radius = radius * 1.8f,
            ),
            radius * 1.8f, c,
        )

        // Globe: rotate around the vertical axis, fade the far side.
        val spin = t * 0.45f
        for (p in points) {
            val x = p[0] * cos(spin) + p[2] * sin(spin)
            val z = -p[0] * sin(spin) + p[2] * cos(spin)
            val depth = (z + 1) / 2
            drawCircle(
                lerp(skin.violet, skin.cyan, depth).copy(alpha = 0.2f + 0.8f * depth),
                (0.8f + 1.4f * depth).dp.toPx(), c + Offset(x * radius, p[1] * radius),
            )
        }
        drawCircle(skin.cyan.copy(alpha = 0.6f), radius * 1.03f, c, style = Stroke(1.dp.toPx()))

        // Circular spectrum, mirrored left/right.
        val inner = radius * 1.18f
        val reach = size.minDimension * 0.5f - inner
        for (i in 0 until BANDS * 2) {
            val band = if (i < BANDS) i else BANDS * 2 - 1 - i
            val idle = if (live) 0.04f else 0.08f + 0.07f * sin(t * 2.2f + i * 0.5f)
            val level = maxOf(spectrumLevel(m, band), idle)
            val a = (i + 0.5f) / (BANDS * 2) * TAU + PI.toFloat() / 2
            val dir = Offset(cos(a), sin(a))
            drawLine(
                lerp(skin.cyan, skin.pink, band / (BANDS - 1f)),
                c + dir * inner, c + dir * (inner + reach * level), 4.dp.toPx(), StrokeCap.Round,
            )
        }

        orbit(c, radius * 1.6f, radius * 0.45f, t * 0.9f, skin.cyan)
        orbit(c, radius * 1.45f, radius * 0.75f, -t * 0.6f + 2f, skin.pink)

        // Expanding "stage" rings under the globe.
        for (k in 0..2) {
            val phase = (t * 0.35f + k / 3f) % 1f
            val w = radius * (1.2f + 2.2f * phase)
            drawOval(
                skin.cyan.copy(alpha = 0.5f * (1 - phase)),
                Offset(c.x - w / 2, c.y + radius * 1.02f - w * 0.09f), Size(w, w * 0.18f),
                style = Stroke(1.5.dp.toPx()),
            )
        }
    }
}

private fun DrawScope.orbit(c: Offset, rx: Float, ry: Float, angle: Float, color: Color) {
    drawOval(color.copy(alpha = 0.18f), Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2), style = Stroke(1.dp.toPx()))
    for (k in 0..5) { // satellite with a short tail
        val a = angle - k * 0.08f
        drawCircle(color.copy(alpha = 1f - k * 0.16f), (4 - k * 0.5f).dp.toPx(), c + Offset(cos(a) * rx, sin(a) * ry))
    }
}

private val FREQS = FloatArray(96) { 20f * 1000f.pow(it / 95f) }

/** Spectrum bars with falling peak caps, overlaid with the EQ curve (L solid, R faint). */
@Composable
fun Spectrum(skin: Skin, meters: State<Meters>, eqL: List<Float>, eqR: List<Float>) {
    val curveL = remember(eqL) { FloatArray(FREQS.size).also { NativeDsp.response(eqL.toFloatArray(), FREQS, it) } }
    val curveR = remember(eqR) { FloatArray(FREQS.size).also { NativeDsp.response(eqR.toFloatArray(), FREQS, it) } }
    val caps = remember { FloatArray(BANDS) }
    Canvas(Modifier.fillMaxWidth().height(130.dp).semantics { contentDescription = "Spectrum analyzer" }) {
        val m = meters.value
        val slot = size.width / BANDS
        for (i in 0 until BANDS) {
            val level = spectrumLevel(m, i)
            caps[i] = maxOf(level, caps[i] - 0.008f)
            val h = size.height * level
            val color = lerp(skin.cyan, skin.pink, i / (BANDS - 1f))
            drawRoundRect(
                Brush.verticalGradient(listOf(color, color.copy(alpha = 0.15f)), size.height - h, size.height),
                Offset(i * slot + 2, size.height - h), Size(slot - 4, h), CornerRadius(3.dp.toPx()),
            )
            drawRect(Color.White.copy(alpha = 0.8f), Offset(i * slot + 2, size.height * (1 - caps[i]) - 2), Size(slot - 4, 2.dp.toPx()))
        }
        fun path(values: FloatArray) = Path().apply {
            values.forEachIndexed { i, db ->
                val x = size.width * i / (values.size - 1)
                val y = size.height / 2 - db.coerceIn(-15f, 15f) / 15f * size.height / 2
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(path(curveR), skin.text.copy(alpha = 0.3f), style = Stroke(1.5.dp.toPx()))
        drawPath(path(curveL), skin.text.copy(alpha = 0.9f), style = Stroke(2.dp.toPx()))
    }
}

/** Horizontal segmented VU meter: bar = RMS, single bright segment = peak. */
@Composable
fun VuBar(meters: State<Meters>, right: Boolean) {
    Canvas(
        Modifier.fillMaxWidth().height(12.dp)
            .semantics { contentDescription = if (right) "Right level" else "Left level" }
    ) {
        val segments = 24
        val m = meters.value
        val lit = (levelFraction(m.values[if (right) 3 else 2]) * segments).toInt()
        val peak = (levelFraction(m.values[if (right) 1 else 0]) * segments).toInt() - 1
        val w = size.width / segments
        for (i in 0 until segments) {
            val color = when {
                i >= segments - 3 -> Color(0xFFFF3B5C)
                i >= segments - 8 -> Color(0xFFFFC928)
                else -> Color(0xFF35F08B)
            }
            drawRoundRect(
                color.copy(alpha = if (i < lit || i == peak) 1f else 0.16f),
                Offset(i * w, 0f), Size(w - 3f, size.height), CornerRadius(2.dp.toPx()),
            )
        }
    }
}
