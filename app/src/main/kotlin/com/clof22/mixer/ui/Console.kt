package com.clof22.mixer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clof22.mixer.Meters
import com.clof22.mixer.MixerViewModel
import com.clof22.mixer.audio.MixerState
import kotlin.math.cos
import kotlin.math.sin

/** Vertical drag changes the value, double tap restores [default]. */
@Composable
private fun Modifier.control(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, default: Float, onChange: (Float) -> Unit,
): Modifier {
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    return this
        .semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(value, range)
            setProgress { change(it.coerceIn(range.start, range.endInclusive)); true }
        }
        .pointerInput(default) { detectTapGestures(onDoubleTap = { change(default) }) }
        .pointerInput(range) {
            var current = 0f
            detectVerticalDragGestures(onDragStart = { current = latest }) { event, dy ->
                event.consume()
                current = (current - dy / 160.dp.toPx() * (range.endInclusive - range.start))
                    .coerceIn(range.start, range.endInclusive)
                change(current)
            }
        }
}

/** Metal knob inside a ring of LED dots. */
@Composable
fun Knob(
    skin: Skin, label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit,
    default: Float = 0f, color: Color = skin.cyan, readout: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = skin.text, fontSize = 9.sp, fontWeight = FontWeight.Black, maxLines = 1)
        Canvas(Modifier.size(50.dp).control(label, value, range, default, onChange)) {
            val fraction = (value - range.start) / (range.endInclusive - range.start)
            val r = size.minDimension / 2
            for (i in 0..10) {
                val a = Math.toRadians(135.0 + 27.0 * i)
                val at = center + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r - 2.dp.toPx())
                val lit = i / 10f <= fraction + 0.001f
                if (lit) drawCircle(color.copy(alpha = 0.3f), 3.5.dp.toPx(), at)
                drawCircle(if (lit) color else skin.text.copy(alpha = 0.18f), 1.6.dp.toPx(), at)
            }
            drawCircle(Color.Black.copy(alpha = 0.6f), r * 0.68f, center + Offset(0f, 2.dp.toPx()))
            drawCircle(Brush.linearGradient(listOf(Color(0xFF52618C), Color(0xFF0B1022))), r * 0.66f)
            drawCircle(color.copy(alpha = 0.5f), r * 0.66f, style = Stroke(1.dp.toPx()))
            drawCircle(Brush.linearGradient(listOf(Color(0xFF1B2444), Color(0xFF3A4670))), r * 0.46f)
            val a = Math.toRadians(135.0 + 270.0 * fraction)
            val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
            drawLine(Color.White, center + dir * (r * 0.18f), center + dir * (r * 0.62f), 2.5.dp.toPx(), StrokeCap.Round)
        }
        Text(readout, color = color, fontSize = 9.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
    }
}

/** Channel fader with scale marks and an LED column that follows [level] (0..1). */
@Composable
private fun ChannelFader(
    skin: Skin, label: String, value: Float, range: ClosedFloatingPointRange<Float>, default: Float,
    color: Color, meters: State<Meters>, level: (FloatArray) -> Float, onChange: (Float) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Canvas(Modifier.width(7.dp).height(170.dp)) {
            val segments = 14
            val lit = (level(meters.value.values) * segments).toInt()
            val h = size.height / segments
            for (i in 0 until segments) {
                val c = if (i >= 12) Color(0xFFFF3B6B) else if (i >= 9) skin.pink else skin.cyan
                drawRoundRect(
                    c.copy(alpha = if (i < lit) 1f else 0.14f),
                    Offset(0f, size.height - (i + 1) * h), Size(size.width, h - 3f), CornerRadius(2f),
                )
            }
        }
        Canvas(Modifier.width(40.dp).height(170.dp).control(label, value, range, default, onChange)) {
            val cap = 24.dp.toPx()
            val travel = size.height - cap
            drawRoundRect(Color.Black, Offset(center.x - 3.dp.toPx(), 0f), Size(6.dp.toPx(), size.height), CornerRadius(3.dp.toPx()))
            for (i in 0..10) {
                val y = cap / 2 + travel * i / 10
                drawLine(skin.text.copy(alpha = 0.3f), Offset(0f, y), Offset(9.dp.toPx(), y), 1.dp.toPx())
                drawLine(skin.text.copy(alpha = 0.3f), Offset(size.width - 9.dp.toPx(), y), Offset(size.width, y), 1.dp.toPx())
            }
            val y = travel * (1 - (value - range.start) / (range.endInclusive - range.start))
            val x = 5.dp.toPx(); val w = size.width - 10.dp.toPx()
            drawRoundRect(color.copy(alpha = 0.25f), Offset(x - 3, y - 3), Size(w + 6, cap + 6), CornerRadius(6.dp.toPx()))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF65749F), Color(0xFF10162C)), y, y + cap), Offset(x, y), Size(w, cap), CornerRadius(4.dp.toPx()))
            drawLine(color, Offset(x + 3, y + cap / 2), Offset(x + w - 3, y + cap / 2), 2.5.dp.toPx())
        }
    }
}

/** Square backlit button with a status LED. */
@Composable
fun LitButton(skin: Skin, text: String, on: Boolean, modifier: Modifier = Modifier, color: Color = skin.cyan, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier.clip(shape).background(if (on) color.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.45f))
            .border(1.dp, color.copy(alpha = if (on) 1f else 0.3f), shape)
            .clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(if (on) color else Color(0xFF2A3150)))
        Text(text, color = skin.text, fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

@Composable
private fun Strip(skin: Skin, title: String, color: Color, modifier: Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier.clip(shape).background(Color.Black.copy(alpha = if (skin.dark) 0.35f else 0.06f))
            .border(1.dp, color.copy(alpha = 0.35f), shape).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, color = color, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
        content()
    }
}

private val LOW = 0..2
private val MID = 3..6
private val HIGH = 7..9

private fun List<Float>.average(bands: IntRange) = slice(bands).sum() / (bands.last - bands.first + 1)

/** A tone knob shifts its whole group of EQ bands, keeping their shape. */
private fun MixerViewModel.tone(s: MixerState, right: Boolean, bands: IntRange, target: Float) {
    val eq = if (right) s.eqR else s.eqL
    val delta = target - eq.average(bands)
    for (band in bands) setEq(right, band, (eq[band] + delta).coerceIn(-12f, 12f))
}

/** Four strips: the two audio channels and the two effects. */
@Composable
fun ChannelStrips(vm: MixerViewModel, s: MixerState, skin: Skin, meters: State<Meters>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (right in listOf(false, true)) {
            val color = if (right) skin.violet else skin.cyan
            val eq = if (right) s.eqR else s.eqL
            val trim = if (right) s.trimR else s.trimL
            Strip(skin, if (right) "RIGHT" else "LEFT", color, Modifier.weight(1f)) {
                listOf("HIGH" to HIGH, "MID" to MID, "LOW" to LOW).forEach { (name, bands) ->
                    val v = eq.average(bands)
                    Knob(skin, name, v, -12f..12f, { vm.tone(s, right, bands, it) }, color = color, readout = "%+.1f".format(v))
                }
                ChannelFader(skin, "Gain", trim, -12f..12f, 0f, color, meters,
                    { levelFraction(it[if (right) 3 else 2]) },
                    { v -> vm.update { if (right) it.copy(trimR = v) else it.copy(trimL = v) } })
                Text("GAIN %+.1f".format(trim), color = skin.text, fontSize = 9.sp)
                LitButton(skin, "LINK", s.linked, Modifier.width(60.dp), color) {
                    vm.update { if (it.linked) it.copy(linked = false) else it.copy(linked = true, eqR = it.eqL) }
                }
            }
        }
        Strip(skin, "REVERB", skin.pink, Modifier.weight(1f)) {
            Knob(skin, "ROOM", s.room, 0f..1f, { v -> vm.update { it.copy(room = v) } }, 0.5f, skin.pink, formatPercent(s.room))
            Knob(skin, "DAMP", s.damping, 0f..1f, { v -> vm.update { it.copy(damping = v) } }, 0.5f, skin.pink, formatPercent(s.damping))
            Knob(skin, "SEND", s.reverbSend, 0f..1f, { v -> vm.update { it.copy(reverbSend = v) } }, 1f, skin.pink, formatPercent(s.reverbSend))
            ChannelFader(skin, "Reverb mix", s.reverbMix, 0f..1f, 0f, skin.pink, meters, { s.reverbMix },
                { v -> vm.update { it.copy(reverbMix = v) } })
            Text("WET ${formatPercent(s.reverbMix)}", color = skin.text, fontSize = 9.sp)
            LitButton(skin, "REV", s.reverbMix > 0f, Modifier.width(60.dp), skin.pink) {
                vm.update { it.copy(reverbMix = if (it.reverbMix > 0f) 0f else 0.3f) }
            }
        }
        Strip(skin, "ECHO", skin.pink, Modifier.weight(1f)) {
            Knob(skin, "TIME", s.echoMs, 20f..1500f, { v -> vm.update { it.copy(echoMs = v) } }, 300f, skin.pink, "${s.echoMs.toInt()}ms")
            Knob(skin, "REPEAT", s.feedback, 0f..0.9f, { v -> vm.update { it.copy(feedback = v) } }, 0.35f, skin.pink, formatPercent(s.feedback))
            Knob(skin, "SEND", s.echoSend, 0f..1f, { v -> vm.update { it.copy(echoSend = v) } }, 1f, skin.pink, formatPercent(s.echoSend))
            ChannelFader(skin, "Echo mix", s.echoMix, 0f..1f, 0f, skin.pink, meters, { s.echoMix },
                { v -> vm.update { it.copy(echoMix = v) } })
            Text("WET ${formatPercent(s.echoMix)}", color = skin.text, fontSize = 9.sp)
            LitButton(skin, "ECHO", s.echoMix > 0f, Modifier.width(60.dp), skin.pink) {
                vm.update { it.copy(echoMix = if (it.echoMix > 0f) 0f else 0.3f) }
            }
        }
    }
}
