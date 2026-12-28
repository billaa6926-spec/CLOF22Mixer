package com.clof22.mixer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin

enum class Cap(val light: Color, val dark: Color) {
    SILVER(Color(0xFFF7F8FA), Color(0xFF8B919B)),
    RED(Color(0xFFFF6B6B), Color(0xFF8E0F1B)),
    BLACK(Color(0xFF55585F), Color(0xFF0C0D0F)),
}

/** Vertical drag changes the value, double tap restores [default]. */
private fun Modifier.dragValue(
    value: () -> Float, range: ClosedFloatingPointRange<Float>, default: Float,
    travel: Dp, onChange: (Float) -> Unit,
): Modifier = this
    .pointerInput(range, default) { detectTapGestures(onDoubleTap = { onChange(default) }) }
    .pointerInput(range, travel) {
        var current = 0f
        detectVerticalDragGestures(onDragStart = { current = value() }) { change, dy ->
            change.consume()
            current = (current - dy / travel.toPx() * (range.endInclusive - range.start))
                .coerceIn(range.start, range.endInclusive)
            onChange(current)
        }
    }

private fun Modifier.adjustable(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit,
): Modifier = semantics {
    contentDescription = label
    progressBarRangeInfo = ProgressBarRangeInfo(value, range)
    setProgress { onChange(it.coerceIn(range.start, range.endInclusive)); true }
}

@Composable
fun Knob(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit,
    modifier: Modifier = Modifier, default: Float = 0f, size: Dp = 46.dp, cap: Cap = Cap.SILVER,
    ring: Color = Color(0xFFFF4D6A), textColor: Color = Color.White, led: Float? = null,
    format: (Float) -> String = { "%+.1f".format(it) },
) {
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Canvas(
            Modifier.size(size)
                .adjustable(label, value, range) { change(it) }
                .dragValue({ latest }, range, default, 160.dp) { change(it) }
        ) {
            val fraction = (value - range.start) / (range.endInclusive - range.start)
            val r = this.size.minDimension / 2
            val arc = Size(this.size.width - 4.dp.toPx(), this.size.height - 4.dp.toPx())
            val topLeft = Offset(2.dp.toPx(), 2.dp.toPx())
            // Soft glow, then the track and the value arc.
            drawCircle(Brush.radialGradient(listOf(ring.copy(alpha = 0.45f), Color.Transparent), radius = r))
            drawArc(Color.Gray.copy(alpha = 0.35f), 135f, 270f, false, topLeft, arc, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            drawArc(ring, 135f, 270f * fraction, false, topLeft, arc, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(Color.Black.copy(alpha = 0.5f), r * 0.72f, center + Offset(0f, 2.dp.toPx()))
            drawCircle(Brush.linearGradient(listOf(cap.light, cap.dark)), r * 0.70f)
            val angle = Math.toRadians(135.0 + 270.0 * fraction)
            val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
            drawLine(
                if (cap == Cap.SILVER) Color(0xFF17191D) else Color.White,
                center + dir * (r * 0.25f), center + dir * (r * 0.65f), 2.5.dp.toPx(), StrokeCap.Round,
            )
            // LED that follows the energy in this knob's frequency band.
            if (led != null) {
                val level = levelFraction(led)
                drawCircle(Color(0xFF12351D), 3.dp.toPx(), Offset(this.size.width - 3.dp.toPx(), 3.dp.toPx()))
                drawCircle(Color(0xFF45FF7A).copy(alpha = level), 3.dp.toPx(), Offset(this.size.width - 3.dp.toPx(), 3.dp.toPx()))
            }
        }
        Text(label, color = textColor, fontSize = 9.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
        Text(format(value), color = textColor.copy(alpha = 0.7f), fontSize = 9.sp, maxLines = 1)
    }
}

/** Maps linear amplitude to 0..1 over a 48 dB window. */
fun levelFraction(amplitude: Float): Float =
    ((20 * log10(amplitude.coerceAtLeast(1e-6f)) + 48) / 48).coerceIn(0f, 1f)

@Composable
fun Fader(value: Float, onChange: (Float) -> Unit, accent: Color, modifier: Modifier = Modifier) {
    val range = -12f..12f
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Canvas(
        modifier.width(52.dp)
            .adjustable("Master gain", value, range) { change(it) }
            .dragValue({ latest }, range, 0f, 200.dp) { change(it) }
    ) {
        val cap = 30.dp.toPx()
        val travel = size.height - cap
        drawRoundRect(Color.Black, Offset(center.x - 4.dp.toPx(), 0f), Size(8.dp.toPx(), size.height), CornerRadius(4.dp.toPx()))
        for (i in 0..8) {
            val y = cap / 2 + travel * i / 8
            val half = if (i == 4) 22.dp.toPx() else 14.dp.toPx()
            drawLine(Color.Gray, Offset(center.x - half, y), Offset(center.x + half, y), 1.dp.toPx())
        }
        val y = travel * (1 - (value - range.start) / 24f)
        drawRoundRect(Color.Black.copy(alpha = 0.4f), Offset(4.dp.toPx(), y + 3.dp.toPx()), Size(size.width - 8.dp.toPx(), cap), CornerRadius(5.dp.toPx()))
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFFF5F6F8), Color(0xFF7E848E)), y, y + cap),
            Offset(4.dp.toPx(), y), Size(size.width - 8.dp.toPx(), cap), CornerRadius(5.dp.toPx()),
        )
        drawLine(accent, Offset(8.dp.toPx(), y + cap / 2), Offset(size.width - 8.dp.toPx(), y + cap / 2), 3.dp.toPx())
    }
}

/** Segmented VU meter: the solid bar is RMS and the single floating segment is the peak. */
@Composable
fun LedMeter(peak: Float, rms: Float, label: String, modifier: Modifier = Modifier, segments: Int = 12) {
    Canvas(
        modifier.width(12.dp).semantics { contentDescription = "Level meter $label" }
    ) {
        val gap = 3.dp.toPx()
        val h = (size.height - gap * (segments - 1)) / segments
        val lit = (levelFraction(rms) * segments).toInt()
        val peakIndex = (levelFraction(peak) * segments).toInt() - 1
        for (i in 0 until segments) {
            val color = when {
                i >= segments - 2 -> Color(0xFFFF3040)
                i >= segments - 5 -> Color(0xFFFFC928)
                else -> Color(0xFF35E06B)
            }
            val on = i < lit || i == peakIndex
            val top = size.height - (i + 1) * h - i * gap
            if (on) drawRoundRect(color.copy(alpha = 0.3f), Offset(-2.dp.toPx(), top - 1.dp.toPx()), Size(size.width + 4.dp.toPx(), h + 2.dp.toPx()), CornerRadius(3.dp.toPx()))
            drawRoundRect(if (on) color else color.copy(alpha = 0.16f), Offset(0f, top), Size(size.width, h), CornerRadius(2.dp.toPx()))
        }
    }
}

fun formatPercent(v: Float) = "${(v * 100).toInt()}%"
fun formatDb(v: Float) = if (abs(v) < 0.05f) "0.0" else "%+.1f".format(v)
