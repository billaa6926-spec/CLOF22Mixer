package com.clof22.mixer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.log10

/** Glass panel with a glowing border whose light slowly travels across it. */
@Composable
fun NeonPanel(
    skin: Skin, time: State<Float>, modifier: Modifier = Modifier, title: String? = null,
    accent: Color = skin.cyan, content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(skin.panel)
            .drawWithContent {
                drawContent()
                val x = (time.value * 0.18f % 1f) * size.width * 3 - size.width
                drawRoundRect(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.35f), skin.pink, accent.copy(alpha = 0.35f)),
                        Offset(x, 0f), Offset(x + size.width, size.height),
                    ),
                    cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(1.5.dp.toPx()),
                )
            }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (title != null) Text(title, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
        content()
    }
}

private fun Modifier.adjustable(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit,
): Modifier = semantics {
    contentDescription = label
    progressBarRangeInfo = ProgressBarRangeInfo(value, range)
    setProgress { onChange(it.coerceIn(range.start, range.endInclusive)); true }
}

/** Horizontal neon slider with its label and value. Drag to change, double tap to reset. */
@Composable
fun NeonSlider(
    skin: Skin, label: String, value: Float, range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit, default: Float = 0f, color: Color = skin.cyan,
    format: (Float) -> String = ::formatDb,
) {
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = skin.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(format(value), color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Canvas(
            Modifier.fillMaxWidth().height(30.dp)
                .adjustable(label, value, range) { change(it) }
                .pointerInput(default) { detectTapGestures(onDoubleTap = { change(default) }) }
                .pointerInput(range) {
                    var current = 0f
                    detectHorizontalDragGestures(onDragStart = { current = latest }) { event, dx ->
                        event.consume()
                        current = (current + dx / size.width * (range.endInclusive - range.start))
                            .coerceIn(range.start, range.endInclusive)
                        change(current)
                    }
                }
        ) {
            val pad = 10.dp.toPx()
            val span = size.width - 2 * pad
            val x = pad + span * (value - range.start) / (range.endInclusive - range.start)
            // Bipolar sliders light up from the centre, others from the left.
            val from = if (range.start < 0) pad + span * (-range.start) / (range.endInclusive - range.start) else pad
            val y = center.y
            drawLine(skin.text.copy(alpha = 0.14f), Offset(pad, y), Offset(size.width - pad, y), 8.dp.toPx(), StrokeCap.Round)
            drawLine(color.copy(alpha = 0.25f), Offset(from, y), Offset(x, y), 14.dp.toPx(), StrokeCap.Round)
            drawLine(color, Offset(from, y), Offset(x, y), 6.dp.toPx(), StrokeCap.Round)
            drawCircle(color.copy(alpha = 0.3f), 12.dp.toPx(), Offset(x, y))
            drawCircle(Color.White, 7.dp.toPx(), Offset(x, y))
            drawCircle(color, 3.dp.toPx(), Offset(x, y))
        }
    }
}

/** One vertical EQ slider, -12..+12 dB. */
@Composable
fun EqSlider(skin: Skin, label: String, value: Float, onChange: (Float) -> Unit, color: Color, modifier: Modifier = Modifier) {
    val range = -12f..12f
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("%+.0f".format(value), color = color, fontSize = 9.sp, maxLines = 1)
        Canvas(
            Modifier.fillMaxWidth().height(180.dp)
                .adjustable("$label hertz", value, range) { change(it) }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { change(0f) }) }
                .pointerInput(Unit) {
                    var current = 0f
                    detectVerticalDragGestures(onDragStart = { current = latest }) { event, dy ->
                        event.consume()
                        current = (current - dy / size.height * 24f).coerceIn(-12f, 12f)
                        change(current)
                    }
                }
        ) {
            val pad = 9.dp.toPx()
            val span = size.height - 2 * pad
            val y = pad + span * (1 - (value + 12) / 24)
            val x = center.x
            drawLine(skin.text.copy(alpha = 0.14f), Offset(x, pad), Offset(x, size.height - pad), 6.dp.toPx(), StrokeCap.Round)
            drawLine(color.copy(alpha = 0.3f), Offset(x, center.y), Offset(x, y), 12.dp.toPx(), StrokeCap.Round)
            drawLine(color, Offset(x, center.y), Offset(x, y), 5.dp.toPx(), StrokeCap.Round)
            val w = 22.dp.toPx(); val h = 12.dp.toPx()
            drawRoundRect(color.copy(alpha = 0.35f), Offset(x - w / 2 - 2, y - h / 2 - 2), Size(w + 4, h + 4), CornerRadius(5.dp.toPx()))
            drawRoundRect(Color.White, Offset(x - w / 2, y - h / 2), Size(w, h), CornerRadius(4.dp.toPx()))
            drawLine(color, Offset(x - w / 3, y), Offset(x + w / 3, y), 2.dp.toPx())
        }
        Text(label, color = skin.text, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Glowing pill button used for modes and presets. */
@Composable
fun Pill(skin: Skin, text: String, selected: Boolean, color: Color = skin.cyan, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.clip(shape).background(if (selected) color.copy(alpha = 0.28f) else Color.Transparent)
            .border(1.dp, color.copy(alpha = if (selected) 1f else 0.35f), shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = skin.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Maps linear amplitude to 0..1 over a 48 dB window. */
fun levelFraction(amplitude: Float): Float =
    ((20 * log10(amplitude.coerceAtLeast(1e-6f)) + 48) / 48).coerceIn(0f, 1f)

fun formatPercent(v: Float) = "${(v * 100).toInt()}%"
fun formatDb(v: Float) = (if (abs(v) < 0.05f) "0.0" else "%+.1f".format(v)) + " dB"
