package com.clof22.mixer.ui

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clof22.mixer.Meters
import com.clof22.mixer.MixerViewModel
import com.clof22.mixer.audio.BAND_NAMES
import com.clof22.mixer.audio.FACTORY_PRESETS
import com.clof22.mixer.audio.Link
import com.clof22.mixer.audio.MixerState
import com.clof22.mixer.audio.NowPlaying
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10

@Composable
fun MixerScreen(
    viewModel: MixerViewModel, onConnect: () -> Unit, onExport: () -> Unit,
    onImport: () -> Unit, onNotificationAccess: () -> Unit,
) {
    val chosen by viewModel.skin.collectAsStateWithLifecycle()
    val skin = chosen ?: Skin.MOON
    val view = LocalView.current
    SideEffect {
        (view.context as? android.app.Activity)?.window?.let {
            WindowCompat.getInsetsController(it, view).apply {
                isAppearanceLightStatusBars = !skin.dark
                isAppearanceLightNavigationBars = !skin.dark
            }
        }
    }
    MaterialTheme(
        colorScheme = if (skin.dark) darkColorScheme(primary = skin.cyan) else lightColorScheme(primary = skin.cyan)
    ) {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val meters = viewModel.meters.collectAsStateWithLifecycle()
        val time = rememberTime()
        Box(
            Modifier.fillMaxSize().background(skin.background).drawBehind {
                val moon = Offset(size.width * 0.85f, size.height * 0.06f)
                drawCircle(Brush.radialGradient(listOf(skin.violet.copy(alpha = 0.45f), Color.Transparent), moon, size.width * 0.9f), size.width * 0.9f, moon)
                // Slowly scrolling HUD grid.
                val step = 36.dp.toPx()
                val shift = (time.value * 12f) % step
                val line = skin.violet.copy(alpha = 0.10f)
                var x = 0f
                while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height)); x += step }
                var y = shift
                while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y)); y += step }
            }
        ) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Header(viewModel, skin, time, onConnect, onExport, onImport)
                ScreenPanel(viewModel, state, skin, time, meters, onNotificationAccess)
                NeonPanel(skin, time, title = "MIXER CONSOLE", accent = skin.violet) { ChannelStrips(viewModel, state, skin, meters) }
                MasterPanel(viewModel, state, skin, time, meters)
                EqPanel(viewModel, state, skin, time)
                SystemPanel(viewModel, skin, time)
            }
        }
    }
}

@Composable
private fun Header(
    vm: MixerViewModel, skin: Skin, time: State<Float>,
    onConnect: () -> Unit, onExport: () -> Unit, onImport: () -> Unit,
) {
    val status by vm.status.collectAsStateWithLifecycle()
    val custom by vm.customPresets.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var saving by rememberSaveable { mutableStateOf(false) }

    NeonPanel(skin, time, accent = skin.violet) {
        Text(
            "CLOF22", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            style = TextStyle(
                brush = Brush.horizontalGradient(listOf(skin.cyan, skin.violet, skin.pink)),
                fontSize = 46.sp, fontWeight = FontWeight.Black, letterSpacing = 8.sp,
            ),
        )
        Text(
            "MOONLIGHT MIXER CONSOLE", Modifier.fillMaxWidth(), color = skin.cyan, fontSize = 11.sp,
            letterSpacing = 4.sp, textAlign = TextAlign.Center,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box {
                Pill(skin, "ARQUIVO", false) { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem({ Text("Save preset…") }, onClick = { menu = false; saving = true })
                    DropdownMenuItem({ Text("Export to file") }, onClick = { menu = false; onExport() })
                    DropdownMenuItem({ Text("Import from file") }, onClick = { menu = false; onImport() })
                    custom.forEach { name ->
                        DropdownMenuItem(
                            text = { Text("Load: $name") },
                            onClick = { menu = false; vm.loadPreset(name) },
                            trailingIcon = { TextButton(onClick = { vm.deletePreset(name) }) { Text("✕") } },
                        )
                    }
                }
            }
            val led = when (status.link) {
                Link.LIVE -> if (status.silent) Color(0xFFFFC928) else Color(0xFF35F08B)
                Link.CONNECTING -> Color(0xFFFFC928)
                Link.OFF -> Color(0xFFFF3B5C)
            }
            Row(
                Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onConnect)
                    .background(led.copy(alpha = 0.16f)).padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Pulsing status LED.
                Box(Modifier.size(12.dp).drawBehind {
                    val p = time.value % 1.4f / 1.4f
                    drawCircle(led.copy(alpha = 0.6f * (1 - p)), size.minDimension * (0.5f + p))
                    drawCircle(led)
                })
                Spacer(Modifier.width(10.dp))
                Text(if (status.link == Link.OFF) "CONNECT" else "STOP", color = skin.text, fontSize = 13.sp, fontWeight = FontWeight.Black)
            }
        }
    }

    if (saving) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { saving = false },
            title = { Text("Save preset") },
            text = { OutlinedTextField(name, { name = it.take(30) }, label = { Text("Name") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { vm.savePreset(name); saving = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { saving = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ScreenPanel(
    vm: MixerViewModel, s: MixerState, skin: Skin, time: State<Float>, meters: State<Meters>,
    onNotificationAccess: () -> Unit,
) {
    val context = LocalContext.current
    val status by vm.status.collectAsStateWithLifecycle()
    val app by vm.playingApp.collectAsStateWithLifecycle()
    val direct by vm.direct.collectAsStateWithLifecycle()
    NeonPanel(skin, time) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LitButton(skin, "CLEAN EQ", direct, Modifier.weight(1f)) { vm.setDirect(true) }
            LitButton(skin, "FX CAPTURE", !direct, Modifier.weight(1f), skin.pink) { vm.setDirect(false) }
        }
        Text(
            if (direct) "No doubled sound. Echo, reverb, width and MONO are off in this mode."
            else "Echo, reverb and MONO work, but you hear a doubled copy unless the original is muted (SYSTEM).",
            color = skin.text.copy(alpha = 0.7f), fontSize = 10.sp,
        )
        if (status.link != Link.OFF) Text("Press STOP to change mode", color = skin.pink, fontSize = 10.sp)
        Text(
            app ?: "Tap to show the app name", color = skin.text, fontSize = 12.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().clickable(enabled = app == null, onClick = onNotificationAccess),
        )
        val text = when {
            status.silent -> "NO SIGNAL: this app may block capture"
            status.link == Link.LIVE && direct -> "LIVE · CLEAN EQ · ${s.preset}"
            status.link == Link.LIVE -> "LIVE · FX · ${if (s.mono) "MONO" else "STEREO"} · ${s.preset}"
            status.link == Link.CONNECTING -> "CONNECTING…"
            else -> status.message.ifEmpty { "DISCONNECTED" }
        }
        Text(text, color = skin.cyan, fontSize = 11.sp, maxLines = 2)
        Spectrum(skin, meters, s.eqL, s.eqR)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "PLAY" to KeyEvent.KEYCODE_MEDIA_PLAY,
                "PAUSE" to KeyEvent.KEYCODE_MEDIA_PAUSE,
                "STOP" to KeyEvent.KEYCODE_MEDIA_STOP,
            ).forEach { (label, key) ->
                LitButton(skin, label, false, Modifier.weight(1f)) { NowPlaying.sendKey(context, key) }
            }
        }
    }
}

@Composable
private fun MasterPanel(vm: MixerViewModel, s: MixerState, skin: Skin, time: State<Float>, meters: State<Meters>) {
    NeonPanel(skin, time, title = "MASTER", accent = skin.pink) {
        VuBar(meters, right = false)
        VuBar(meters, right = true)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Knob(skin, "WIDTH", s.width, 0f..2f, { v -> vm.update { it.copy(width = v) } }, 1f, skin.violet, formatPercent(s.width))
            Knob(skin, "BASS", s.bass, 0f..12f, { v -> vm.update { it.copy(bass = v) } }, color = skin.cyan, readout = "%.1f".format(s.bass))
            Knob(skin, "COMP", s.compThreshold, -36f..0f, { v -> vm.update { it.copy(compThreshold = v) } }, -12f, skin.pink, "${s.compThreshold.toInt()} dB")
            Knob(skin, "RATIO", s.compRatio, 1f..10f, { v -> vm.update { it.copy(compRatio = v) } }, 1f, skin.pink, if (s.compRatio > 1.05f) "%.1f:1".format(s.compRatio) else "OFF")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LitButton(skin, "STEREO", !s.mono, Modifier.weight(1f)) { vm.update { it.copy(mono = false) } }
            LitButton(skin, "MONO", s.mono, Modifier.weight(1f), skin.pink) { vm.update { it.copy(mono = true) } }
            LitButton(skin, "LIMIT", s.limiter, Modifier.weight(1f)) { vm.update { it.copy(limiter = !it.limiter) } }
            LitButton(skin, "BYPASS", s.bypass, Modifier.weight(1f), skin.pink) { vm.update { it.copy(bypass = !it.bypass) } }
        }
        NeonSlider(skin, "MASTER VOLUME", s.master, -12f..12f, { v -> vm.update { it.copy(master = v) } }, color = skin.pink)
        NeonSlider(skin, "BALANCE", s.balance, -1f..1f, { v -> vm.update { it.copy(balance = v) } },
            format = { if (it < -0.02f) "L ${formatPercent(-it)}" else if (it > 0.02f) "R ${formatPercent(it)}" else "CENTER" })
    }
}

@Composable
private fun EqPanel(vm: MixerViewModel, s: MixerState, skin: Skin, time: State<Float>) {
    var right by rememberSaveable { mutableStateOf(false) }
    val showRight = right && !s.linked
    NeonPanel(skin, time, title = "10-BAND EQUALIZER") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!s.linked) {
                Pill(skin, "LEFT", !right) { right = false }
                Pill(skin, "RIGHT", right, skin.pink) { right = true }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            BAND_NAMES.forEachIndexed { band, label ->
                EqSlider(
                    skin, label, (if (showRight) s.eqR else s.eqL)[band],
                    { vm.setEq(showRight, band, it) },
                    androidx.compose.ui.graphics.lerp(skin.cyan, skin.pink, band / 9f), Modifier.weight(1f),
                )
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FACTORY_PRESETS.keys.forEach { name -> Pill(skin, name, s.preset == name) { vm.applyFactory(name) } }
        }
    }
}

@Composable
private fun SystemPanel(vm: MixerViewModel, skin: Skin, time: State<Float>) {
    val status by vm.status.collectAsStateWithLifecycle()
    val isolate by vm.isolate.collectAsStateWithLifecycle()
    val chosen by vm.skin.collectAsStateWithLifecycle()
    val sleepAt by vm.sleepAt.collectAsStateWithLifecycle()
    val left by produceState("OFF", sleepAt) {
        val end = sleepAt
        if (end == null) value = "OFF"
        else while (true) {
            val seconds = ((end - SystemClock.elapsedRealtime()) / 1000).coerceAtLeast(0)
            value = "%d:%02d".format(seconds / 60, seconds % 60)
            delay(500)
        }
    }
    NeonPanel(skin, time, title = "SYSTEM") {
        Text("SLEEP TIMER: $left" + if (status.link != Link.LIVE) " (connect first)" else "", color = skin.text, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 15, 30, 60, 90).forEach { minutes ->
                Pill(skin, if (minutes == 0) "Off" else "$minutes min", false) {
                    if (status.link == Link.LIVE) vm.setSleepTimer(minutes)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Mute original audio (experimental)", Modifier.weight(1f), color = skin.text, fontSize = 12.sp)
            Switch(isolate, vm::setIsolate)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Skin.entries.forEach { item -> Pill(skin, item.title, (chosen ?: Skin.MOON) == item) { vm.setSkin(item) } }
        }
    }
}
