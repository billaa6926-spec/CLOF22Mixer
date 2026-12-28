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
    val skin = chosen ?: Skin.NEON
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
                StatusTiles(viewModel, skin, time, meters, state)
                CommandCenter(viewModel, skin, time, meters, onNotificationAccess)
                NeonPanel(skin, time, title = "SPECTRUM ANALYZER") { Spectrum(skin, meters, state.eqL, state.eqR) }
                OutputPanel(viewModel, state, skin, time, meters)
                EqPanel(viewModel, state, skin, time)
                FxPanels(viewModel, state, skin, time)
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
            "AUDIO MIXER SYSTEM 2.0", Modifier.fillMaxWidth(), color = skin.cyan, fontSize = 11.sp,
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
private fun StatusTiles(vm: MixerViewModel, skin: Skin, time: State<Float>, meters: State<Meters>, s: MixerState) {
    val clock by produceState("--:--:--") {
        val format = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        while (true) { value = format.format(Date()); delay(500) }
    }
    val peak = maxOf(meters.value.values[0], meters.value.values[1])
    val peakText = if (peak < 1e-4f) "-∞ dB" else "%.0f dB".format(20 * log10(peak))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable
        fun tile(label: String, value: String, color: Color) {
            NeonPanel(skin, time, Modifier.weight(1f), accent = color) {
                Text(label, color = skin.text.copy(alpha = 0.6f), fontSize = 9.sp, maxLines = 1)
                Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
        }
        tile("TIME", clock, skin.cyan)
        tile("PEAK", peakText, skin.pink)
        tile("OUTPUT", if (s.mono) "MONO" else "STEREO", skin.violet)
    }
}

@Composable
private fun CommandCenter(
    vm: MixerViewModel, skin: Skin, time: State<Float>, meters: State<Meters>, onNotificationAccess: () -> Unit,
) {
    val context = LocalContext.current
    val status by vm.status.collectAsStateWithLifecycle()
    val app by vm.playingApp.collectAsStateWithLifecycle()
    NeonPanel(skin, time, title = "COMMAND CENTER") {
        Text(
            app ?: "Tap to show the app name", color = skin.text, fontSize = 13.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clickable(enabled = app == null, onClick = onNotificationAccess),
        )
        Globe(skin, time, meters, status.link == Link.LIVE)
        val text = when {
            status.silent -> "NO SIGNAL: this app may block capture"
            status.link == Link.LIVE -> "LIVE · 48 kHz"
            status.link == Link.CONNECTING -> "CONNECTING…"
            else -> status.message.ifEmpty { "DISCONNECTED" }
        }
        Text(text, Modifier.fillMaxWidth(), color = skin.cyan, fontSize = 11.sp, textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "▶  PLAY" to KeyEvent.KEYCODE_MEDIA_PLAY,
                "❚❚  PAUSE" to KeyEvent.KEYCODE_MEDIA_PAUSE,
                "■  STOP" to KeyEvent.KEYCODE_MEDIA_STOP,
            ).forEach { (label, key) ->
                Pill(skin, label, true, modifier = Modifier.weight(1f)) { NowPlaying.sendKey(context, key) }
            }
        }
    }
}

@Composable
private fun OutputPanel(vm: MixerViewModel, s: MixerState, skin: Skin, time: State<Float>, meters: State<Meters>) {
    NeonPanel(skin, time, title = "MASTER OUTPUT", accent = skin.pink) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(skin, "STEREO", !s.mono, modifier = Modifier.weight(1f)) { vm.update { it.copy(mono = false) } }
            Pill(skin, "MONO", s.mono, skin.pink, Modifier.weight(1f)) { vm.update { it.copy(mono = true) } }
        }
        VuBar(meters, right = false)
        VuBar(meters, right = true)
        NeonSlider(skin, "MASTER", s.master, -12f..12f, { v -> vm.update { it.copy(master = v) } }, color = skin.pink)
        NeonSlider(skin, "BALANCE", s.balance, -1f..1f, { v -> vm.update { it.copy(balance = v) } },
            format = { if (it < -0.02f) "L ${formatPercent(-it)}" else if (it > 0.02f) "R ${formatPercent(it)}" else "CENTER" })
        NeonSlider(skin, "STEREO WIDTH", s.width, 0f..2f, { v -> vm.update { it.copy(width = v) } },
            default = 1f, color = skin.violet, format = { if (s.mono) "OFF (MONO)" else formatPercent(it) })
        NeonSlider(skin, "TRIM L", s.trimL, -12f..12f, { v -> vm.update { it.copy(trimL = v) } })
        NeonSlider(skin, "TRIM R", s.trimR, -12f..12f, { v -> vm.update { it.copy(trimR = v) } })
    }
}

@Composable
private fun EqPanel(vm: MixerViewModel, s: MixerState, skin: Skin, time: State<Float>) {
    var right by rememberSaveable { mutableStateOf(false) }
    val showRight = right && !s.linked
    NeonPanel(skin, time, title = "10-BAND EQUALIZER") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(skin, "LINK L+R", s.linked) {
                vm.update { if (it.linked) it.copy(linked = false) else it.copy(linked = true, eqR = it.eqL) }
            }
            if (!s.linked) {
                Pill(skin, "LEFT", !right) { right = false }
                Pill(skin, "RIGHT", right, skin.pink) { right = true }
            }
            Spacer(Modifier.weight(1f))
            Pill(skin, "BYPASS", s.bypass, skin.pink) { vm.update { it.copy(bypass = !it.bypass) } }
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
        NeonSlider(skin, "BASS BOOST", s.bass, 0f..12f, { v -> vm.update { it.copy(bass = v) } }, color = skin.pink)
    }
}

@Composable
private fun FxPanels(vm: MixerViewModel, s: MixerState, skin: Skin, time: State<Float>) {
    NeonPanel(skin, time, title = "REVERB", accent = skin.violet) {
        NeonSlider(skin, "WET / DRY", s.reverbMix, 0f..1f, { v -> vm.update { it.copy(reverbMix = v) } }, color = skin.pink, format = ::formatPercent)
        NeonSlider(skin, "ROOM SIZE", s.room, 0f..1f, { v -> vm.update { it.copy(room = v) } }, default = 0.5f, format = ::formatPercent)
        NeonSlider(skin, "DAMPING", s.damping, 0f..1f, { v -> vm.update { it.copy(damping = v) } }, default = 0.5f, format = ::formatPercent)
        NeonSlider(skin, "SEND", s.reverbSend, 0f..1f, { v -> vm.update { it.copy(reverbSend = v) } }, default = 1f, format = ::formatPercent)
    }
    NeonPanel(skin, time, title = "ECHO / DELAY", accent = skin.violet) {
        NeonSlider(skin, "WET / DRY", s.echoMix, 0f..1f, { v -> vm.update { it.copy(echoMix = v) } }, color = skin.pink, format = ::formatPercent)
        NeonSlider(skin, "TIME", s.echoMs, 20f..1500f, { v -> vm.update { it.copy(echoMs = v) } }, default = 300f, format = { "${it.toInt()} ms" })
        NeonSlider(skin, "FEEDBACK", s.feedback, 0f..0.9f, { v -> vm.update { it.copy(feedback = v) } }, default = 0.35f, format = ::formatPercent)
        NeonSlider(skin, "SEND", s.echoSend, 0f..1f, { v -> vm.update { it.copy(echoSend = v) } }, default = 1f, format = ::formatPercent)
    }
    NeonPanel(skin, time, title = "COMPRESSOR / LIMITER") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Protection against clipping", Modifier.weight(1f), color = skin.text, fontSize = 12.sp)
            Switch(s.limiter, { on -> vm.update { it.copy(limiter = on) } })
        }
        NeonSlider(skin, "THRESHOLD", s.compThreshold, -36f..0f, { v -> vm.update { it.copy(compThreshold = v) } }, default = -12f)
        NeonSlider(skin, "RATIO", s.compRatio, 1f..10f, { v -> vm.update { it.copy(compRatio = v) } }, default = 2f, format = { "%.1f:1".format(it) })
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
            Skin.entries.forEach { item -> Pill(skin, item.title, (chosen ?: Skin.NEON) == item) { vm.setSkin(item) } }
        }
    }
}
