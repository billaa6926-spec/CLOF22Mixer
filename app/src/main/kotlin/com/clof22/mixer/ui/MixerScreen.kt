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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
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

private enum class Tab(val title: String) { HOME("HOME"), MIXER("MIXER"), EQ("EQ"), FX("FX"), SETUP("SETUP") }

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
        var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(skin.panel.copy(alpha = 1f), skin.background)))
                .safeDrawingPadding()
        ) {
            Header(viewModel, skin, onExport, onImport)
            // Each tab keeps its own scroll position.
            androidx.compose.runtime.key(tab) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (tab) {
                        Tab.HOME -> HomeTab(viewModel, state, skin, time, meters, onConnect, onNotificationAccess)
                        Tab.MIXER -> MixerTab(viewModel, state, skin, meters)
                        Tab.EQ -> EqTab(viewModel, state, skin, meters)
                        Tab.FX -> FxTab(viewModel, state, skin)
                        Tab.SETUP -> SetupTab(viewModel, skin)
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tab.entries.forEach { item ->
                    LitButton(skin, item.title, tab == item, Modifier.weight(1f)) { tab = item }
                }
            }
        }
    }
}

@Composable
private fun Header(vm: MixerViewModel, skin: Skin, onExport: () -> Unit, onImport: () -> Unit) {
    val status by vm.status.collectAsStateWithLifecycle()
    val custom by vm.customPresets.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var saving by rememberSaveable { mutableStateOf(false) }

    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "CLOF22", Modifier.weight(1f),
            style = TextStyle(
                brush = Brush.horizontalGradient(listOf(skin.cyan, skin.violet, skin.pink)),
                fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp,
            ),
        )
        val led = when (status.link) {
            Link.LIVE -> if (status.silent) Color(0xFFFFC928) else Color(0xFF35F08B)
            Link.CONNECTING -> Color(0xFFFFC928)
            Link.OFF -> Color(0xFFFF3B5C)
        }
        Box(Modifier.size(10.dp).clip(CircleShape).background(led))
        Spacer(Modifier.width(12.dp))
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
private fun PresetRow(vm: MixerViewModel, s: MixerState, skin: Skin) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FACTORY_PRESETS.keys.forEach { name -> Pill(skin, name, s.preset == name) { vm.applyFactory(name) } }
    }
}

@Composable
private fun HomeTab(
    vm: MixerViewModel, s: MixerState, skin: Skin, time: State<Float>, meters: State<Meters>,
    onConnect: () -> Unit, onNotificationAccess: () -> Unit,
) {
    val context = LocalContext.current
    val status by vm.status.collectAsStateWithLifecycle()
    val app by vm.playingApp.collectAsStateWithLifecycle()
    val direct by vm.direct.collectAsStateWithLifecycle()
    val on = status.link != Link.OFF
    val ring = if (on) skin.cyan else skin.text.copy(alpha = 0.3f)

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(150.dp).drawBehind {
                if (on) {
                    val p = time.value % 2f / 2f
                    drawCircle(skin.cyan.copy(alpha = 0.35f * (1 - p)), size.minDimension / 2 * (1f + 0.22f * p))
                }
            }.clip(CircleShape).background(skin.panel).border(3.dp, ring, CircleShape).clickable(onClick = onConnect),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (on) "ON" else "CONNECT", color = if (on) skin.cyan else skin.text, fontSize = if (on) 34.sp else 18.sp, fontWeight = FontWeight.Black)
        }
    }
    val line = when {
        status.silent -> "NO SIGNAL: this app may block capture"
        status.link == Link.LIVE -> status.message.ifEmpty { "${if (direct) "CLEAN EQ" else "FX CAPTURE"} · ${s.preset}" }
        status.link == Link.CONNECTING -> "CONNECTING…"
        else -> status.message.ifEmpty { "Tap CONNECT, then play music" }
    }
    Text(line, Modifier.fillMaxWidth(), color = skin.text.copy(alpha = 0.75f), fontSize = 12.sp, textAlign = TextAlign.Center)

    NeonPanel(skin) {
        Text(
            app ?: "Tap to show the playing app", color = skin.text, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().clickable(enabled = app == null, onClick = onNotificationAccess),
        )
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
    NeonPanel(skin, title = "QUICK CONTROL") {
        NeonSlider(skin, "VOLUME", s.master, -12f..12f, { v -> vm.update { it.copy(master = v) } })
        NeonSlider(skin, "BASS", s.bass, 0f..12f, { v -> vm.update { it.copy(bass = v) } }, color = skin.pink)
        PresetRow(vm, s, skin)
    }
}

@Composable
private fun MixerTab(vm: MixerViewModel, s: MixerState, skin: Skin, meters: State<Meters>) {
    val direct by vm.direct.collectAsStateWithLifecycle()
    ChannelStrips(vm, s, skin, meters)
    NeonPanel(skin, title = "MASTER", accent = skin.pink) {
        VuBar(meters, right = false)
        VuBar(meters, right = true)
        NeonSlider(skin, "MASTER VOLUME", s.master, -12f..12f, { v -> vm.update { it.copy(master = v) } }, color = skin.pink)
        NeonSlider(skin, "BALANCE", s.balance, -1f..1f, { v -> vm.update { it.copy(balance = v) } },
            format = { if (it < -0.02f) "L ${formatPercent(-it)}" else if (it > 0.02f) "R ${formatPercent(it)}" else "CENTER" })
        if (!direct) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LitButton(skin, "STEREO", !s.mono, Modifier.weight(1f)) { vm.update { it.copy(mono = false) } }
                LitButton(skin, "MONO", s.mono, Modifier.weight(1f), skin.pink) { vm.update { it.copy(mono = true) } }
            }
            NeonSlider(skin, "STEREO WIDTH", s.width, 0f..2f, { v -> vm.update { it.copy(width = v) } },
                default = 1f, color = skin.violet, format = ::formatPercent)
        }
    }
}

@Composable
private fun EqTab(vm: MixerViewModel, s: MixerState, skin: Skin, meters: State<Meters>) {
    var right by rememberSaveable { mutableStateOf(false) }
    val showRight = right && !s.linked
    NeonPanel(skin) { Spectrum(skin, meters, s.eqL, s.eqR) }
    NeonPanel(skin, title = "10-BAND EQUALIZER") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    skin, label, (if (showRight) s.eqR else s.eqL)[band], { vm.setEq(showRight, band, it) },
                    androidx.compose.ui.graphics.lerp(skin.cyan, skin.pink, band / 9f), Modifier.weight(1f),
                )
            }
        }
        PresetRow(vm, s, skin)
    }
    NeonPanel(skin, title = "DYNAMICS") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Limiter (prevents clipping)", Modifier.weight(1f), color = skin.text, fontSize = 12.sp)
            Switch(s.limiter, { on -> vm.update { it.copy(limiter = on) } })
        }
        NeonSlider(skin, "COMPRESSOR RATIO", s.compRatio, 1f..10f, { v -> vm.update { it.copy(compRatio = v) } },
            default = 1f, format = { if (it > 1.05f) "%.1f:1".format(it) else "OFF" })
        NeonSlider(skin, "THRESHOLD", s.compThreshold, -36f..0f, { v -> vm.update { it.copy(compThreshold = v) } }, default = -12f)
    }
}

@Composable
private fun FxTab(vm: MixerViewModel, s: MixerState, skin: Skin) {
    val direct by vm.direct.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    if (direct) {
        NeonPanel(skin, title = "ECHO & REVERB", accent = skin.pink) {
            Text("These effects need FX CAPTURE mode. You may hear a doubled sound in that mode.", color = skin.text, fontSize = 13.sp)
            if (status.link == Link.OFF) Pill(skin, "Switch to FX CAPTURE", true, skin.pink) { vm.setDirect(false) }
            else Text("Turn the mixer off first, then switch here.", color = skin.pink, fontSize = 12.sp)
        }
        return
    }
    NeonPanel(skin, title = "REVERB", accent = skin.violet) {
        NeonSlider(skin, "WET / DRY", s.reverbMix, 0f..1f, { v -> vm.update { it.copy(reverbMix = v) } }, color = skin.pink, format = ::formatPercent)
        NeonSlider(skin, "ROOM SIZE", s.room, 0f..1f, { v -> vm.update { it.copy(room = v) } }, default = 0.5f, format = ::formatPercent)
        NeonSlider(skin, "DAMPING", s.damping, 0f..1f, { v -> vm.update { it.copy(damping = v) } }, default = 0.5f, format = ::formatPercent)
    }
    NeonPanel(skin, title = "ECHO / DELAY", accent = skin.violet) {
        NeonSlider(skin, "WET / DRY", s.echoMix, 0f..1f, { v -> vm.update { it.copy(echoMix = v) } }, color = skin.pink, format = ::formatPercent)
        NeonSlider(skin, "TIME", s.echoMs, 20f..1500f, { v -> vm.update { it.copy(echoMs = v) } }, default = 300f, format = { "${it.toInt()} ms" })
        NeonSlider(skin, "FEEDBACK", s.feedback, 0f..0.9f, { v -> vm.update { it.copy(feedback = v) } }, default = 0.35f, format = ::formatPercent)
    }
}

@Composable
private fun SetupTab(vm: MixerViewModel, skin: Skin) {
    val status by vm.status.collectAsStateWithLifecycle()
    val direct by vm.direct.collectAsStateWithLifecycle()
    val perApp by vm.perApp.collectAsStateWithLifecycle()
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
    NeonPanel(skin, title = "CONNECTION") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LitButton(skin, "CLEAN EQ", direct, Modifier.weight(1f)) { vm.setDirect(true) }
            LitButton(skin, "FX CAPTURE", !direct, Modifier.weight(1f), skin.pink) { vm.setDirect(false) }
        }
        if (direct) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LitButton(skin, "ALL AUDIO", !perApp, Modifier.weight(1f)) { vm.setPerApp(false) }
                LitButton(skin, "PER APP", perApp, Modifier.weight(1f)) { vm.setPerApp(true) }
            }
            Text(
                "Use ALL AUDIO first. If a player is not affected, try PER APP, then reopen that player.",
                color = skin.text.copy(alpha = 0.7f), fontSize = 11.sp,
            )
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Mute original audio (experimental)", Modifier.weight(1f), color = skin.text, fontSize = 12.sp)
                Switch(isolate, vm::setIsolate)
            }
        }
        if (status.link != Link.OFF) Text("Turn the mixer off to change the mode.", color = skin.pink, fontSize = 11.sp)
    }
    NeonPanel(skin, title = "SLEEP TIMER: $left") {
        if (status.link != Link.LIVE) Text("Connect first.", color = skin.text.copy(alpha = 0.7f), fontSize = 11.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 15, 30, 60, 90).forEach { minutes ->
                Pill(skin, if (minutes == 0) "Off" else "$minutes min", false) {
                    if (status.link == Link.LIVE) vm.setSleepTimer(minutes)
                }
            }
        }
    }
    NeonPanel(skin, title = "THEME") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Skin.entries.forEach { item -> Pill(skin, item.title, (chosen ?: Skin.MOON) == item) { vm.setSkin(item) } }
        }
    }
}
