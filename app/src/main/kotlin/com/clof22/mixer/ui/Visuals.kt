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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.clof22.mixer.Meters
import com.clof22.mixer.audio.NativeDsp
import kotlin.math.pow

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

private fun spectrumLevel(meters: Meters, i: Int) = levelFraction(meters.values[5 + i] * 2f)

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
