package com.clof22.mixer.ui

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clof22.mixer.audio.NativeDsp
import kotlin.math.pow

private val FREQS = FloatArray(96) { 20f * 1000f.pow(it / 95f) }

/** Small blue OLED: connected app, status and the live EQ curve (L solid, R faint). */
@Composable
fun Oled(app: String, status: String, preset: String, eqL: List<Float>, eqR: List<Float>, ink: Color, modifier: Modifier = Modifier) {
    val curveL = remember(eqL) { FloatArray(FREQS.size).also { NativeDsp.response(eqL.toFloatArray(), FREQS, it) } }
    val curveR = remember(eqR) { FloatArray(FREQS.size).also { NativeDsp.response(eqR.toFloatArray(), FREQS, it) } }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF020B16))
            .border(2.dp, Color(0xFF3A3F47), RoundedCornerShape(8.dp)).padding(8.dp)
    ) {
        @Composable
        fun line(text: String, color: Color = ink) =
            Text(text, color = color, fontSize = 10.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
        line(app)
        line(status)
        Canvas(Modifier.fillMaxWidth().height(64.dp).semantics { contentDescription = "Equalizer curve" }) {
            for (i in 1..3) drawLine(ink.copy(alpha = 0.15f), Offset(0f, size.height * i / 4), Offset(size.width, size.height * i / 4))
            fun path(values: FloatArray) = Path().apply {
                values.forEachIndexed { i, db ->
                    val x = size.width * i / (values.size - 1)
                    val y = size.height / 2 - db.coerceIn(-15f, 15f) / 15f * size.height / 2
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(path(curveR), ink.copy(alpha = 0.4f), style = Stroke(1.5.dp.toPx()))
            drawPath(path(curveL), ink, style = Stroke(2.dp.toPx()))
        }
        line("PRESET: $preset", ink.copy(alpha = 0.75f))
    }
}

/** Round blue buttons that send media keys to the active player. */
@Composable
fun Transport(onKey: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        RoundButton("Play", { onKey(KeyEvent.KEYCODE_MEDIA_PLAY) }) {
            val p = Path().apply {
                moveTo(size.width * 0.2f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * 0.2f, size.height); close()
            }
            drawPath(p, Color.White)
        }
        RoundButton("Pause", { onKey(KeyEvent.KEYCODE_MEDIA_PAUSE) }) {
            val w = size.width * 0.3f
            drawRect(Color.White, Offset(size.width * 0.1f, 0f), size.copy(width = w))
            drawRect(Color.White, Offset(size.width * 0.6f, 0f), size.copy(width = w))
        }
        RoundButton("Stop", { onKey(KeyEvent.KEYCODE_MEDIA_STOP) }) { drawRect(Color.White) }
    }
}

@Composable
private fun RoundButton(label: String, onClick: () -> Unit, icon: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF5BB0FF), Color(0xFF0B4FC4))))
            .border(2.dp, Color(0xFFD5DAE2), CircleShape)
            .clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp), icon)
    }
}
