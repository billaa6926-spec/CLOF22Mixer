package com.clof22.mixer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clof22.mixer.MixerViewModel
import com.clof22.mixer.audio.BAND_NAMES
import com.clof22.mixer.audio.FACTORY_PRESETS
import com.clof22.mixer.audio.Link
import com.clof22.mixer.audio.MixerState
import com.clof22.mixer.audio.NowPlaying

@Composable
fun MixerScreen(
    viewModel: MixerViewModel, onConnect: () -> Unit, onExport: () -> Unit,
    onImport: () -> Unit, onNotificationAccess: () -> Unit,
) {
    val chosen by viewModel.skin.collectAsStateWithLifecycle()
    val skin = chosen ?: if (isSystemInDarkTheme()) Skin.STUDIO else Skin.CLASSIC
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
        colorScheme = if (skin.dark) darkColorScheme(primary = skin.accent) else lightColorScheme(primary = skin.accent)
    ) {
        val state by viewModel.state.collectAsStateWithLifecycle()
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(skin.bodyTop, skin.bodyBottom)))) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TopBar(viewModel, skin, onConnect, onExport, onImport)
                TopKnobs(viewModel, state, skin)
                Console(viewModel, state, skin, onNotificationAccess)
                FxSection(viewModel, state, skin)
                Presets(viewModel, state)
                Options(viewModel, state, skin, chosen)
            }
        }
    }
}

@Composable
private fun TopBar(vm: MixerViewModel, skin: Skin, onConnect: () -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    val status by vm.status.collectAsStateWithLifecycle()
    val custom by vm.customPresets.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var saving by rememberSaveable { mutableStateOf(false) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box {
            TextButton(onClick = { menu = true }) { Text("ARQUIVO", fontWeight = FontWeight.Bold) }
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
        Text(
            "CLOF22", Modifier.weight(1f), color = skin.text, fontSize = 24.sp,
            fontWeight = FontWeight.Black, letterSpacing = 4.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        val led = when (status.link) {
            Link.LIVE -> if (status.silent) Color(0xFFFFC928) else Color(0xFF2BE36A)
            Link.CONNECTING -> Color(0xFFFFC928)
            Link.OFF -> Color(0xFFFF3040)
        }
        TextButton(onClick = onConnect) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(led.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(led))
            }
            Spacer(Modifier.width(6.dp))
            Text(if (status.link == Link.OFF) "CONNECT" else "STOP", fontWeight = FontWeight.Bold)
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
private fun TopKnobs(vm: MixerViewModel, s: MixerState, skin: Skin) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        Knob("TRIM L", s.trimL, -12f..12f, { v -> vm.update { it.copy(trimL = v) } },
            size = 62.dp, ring = skin.accent, textColor = skin.text)
        Knob("TRIM R", s.trimR, -12f..12f, { v -> vm.update { it.copy(trimR = v) } },
            size = 62.dp, ring = skin.accent, textColor = skin.text)
        Knob("REV SEND", s.reverbSend, 0f..1f, { v -> vm.update { it.copy(reverbSend = v) } },
            default = 1f, size = 62.dp, cap = Cap.RED, ring = skin.glow, textColor = skin.text, format = ::formatPercent)
        Knob("ECHO SEND", s.echoSend, 0f..1f, { v -> vm.update { it.copy(echoSend = v) } },
            default = 1f, size = 62.dp, cap = Cap.BLACK, ring = Color(0xFF35E06B), textColor = skin.text, format = ::formatPercent)
    }
}

@Composable
private fun Console(vm: MixerViewModel, s: MixerState, skin: Skin, onNotificationAccess: () -> Unit) {
    val context = LocalContext.current
    val meters by vm.meters.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val app by vm.playingApp.collectAsStateWithLifecycle()
    val m = meters.values

    Row(Modifier.fillMaxWidth().height(560.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Left panel: one black strip per channel.
        for (right in listOf(false, true)) {
            Column(
                Modifier.width(68.dp).height(560.dp).clip(RoundedCornerShape(10.dp)).background(skin.strip).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                Text(if (right) "R" else "L", color = skin.glow, fontWeight = FontWeight.Black)
                // HIGH sits on top, as on a hardware strip.
                for (band in 4 downTo 0) {
                    Knob(
                        BAND_NAMES[band], (if (right) s.eqR else s.eqL)[band], -12f..12f,
                        { vm.setEq(right, band, it) }, ring = skin.glow,
                        led = m[(if (right) 10 else 5) + band], format = ::formatDb,
                    )
                }
            }
        }

        // Right panel: transport, OLED, master fader and meters.
        Column(Modifier.weight(1f).height(560.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Transport { NowPlaying.sendKey(context, it) }
            val text = when {
                status.silent -> "NO SIGNAL: app blocks capture?"
                status.link == Link.LIVE && m[4] > 0.5f -> "LIVE  GR -%.1f dB".format(m[4])
                status.link == Link.LIVE -> "LIVE  48 kHz STEREO"
                status.link == Link.CONNECTING -> "CONNECTING…"
                else -> status.message.ifEmpty { "DISCONNECTED" }
            }
            Box(Modifier.clickable(enabled = app == null, onClickLabel = "Allow app name display", onClick = onNotificationAccess)) {
                Oled(app ?: "TAP: SHOW APP NAME", text, s.preset, s.eqL, s.eqR, skin.oled)
            }
            if (status.message.isNotEmpty()) Text(status.message, color = skin.text, fontSize = 11.sp)
            Text("MASTER ${formatDb(s.master)} dB", color = skin.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LedMeter(m[0], m[2], "left", Modifier.fillMaxHeight())
                Fader(s.master, { v -> vm.update { it.copy(master = v) } }, skin.accent, Modifier.fillMaxHeight())
                LedMeter(m[1], m[3], "right", Modifier.fillMaxHeight())
            }
        }
    }
}

@Composable
private fun FxSection(vm: MixerViewModel, s: MixerState, skin: Skin) {
    @Composable
    fun panel(title: String, content: @Composable () -> Unit) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(skin.strip).padding(8.dp)) {
            Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { content() }
        }
    }
    panel("REVERB") {
        Knob("ROOM", s.room, 0f..1f, { v -> vm.update { it.copy(room = v) } }, default = 0.5f, ring = skin.accent, format = ::formatPercent)
        Knob("DAMPING", s.damping, 0f..1f, { v -> vm.update { it.copy(damping = v) } }, default = 0.5f, ring = skin.accent, format = ::formatPercent)
        Knob("WET/DRY", s.reverbMix, 0f..1f, { v -> vm.update { it.copy(reverbMix = v) } }, cap = Cap.RED, ring = skin.glow, format = ::formatPercent)
    }
    panel("ECHO / DELAY") {
        Knob("TIME", s.echoMs, 20f..1500f, { v -> vm.update { it.copy(echoMs = v) } }, default = 300f, ring = skin.accent, format = { "${it.toInt()} ms" })
        Knob("FEEDBACK", s.feedback, 0f..0.9f, { v -> vm.update { it.copy(feedback = v) } }, default = 0.35f, ring = skin.accent, format = ::formatPercent)
        Knob("WET/DRY", s.echoMix, 0f..1f, { v -> vm.update { it.copy(echoMix = v) } }, cap = Cap.RED, ring = skin.glow, format = ::formatPercent)
    }
    panel("COMPRESSOR / LIMITER") {
        Knob("THRESHOLD", s.compThreshold, -36f..0f, { v -> vm.update { it.copy(compThreshold = v) } }, default = -12f, ring = skin.accent, format = { "${it.toInt()} dB" })
        Knob("RATIO", s.compRatio, 1f..10f, { v -> vm.update { it.copy(compRatio = v) } }, default = 2f, ring = skin.accent, format = { "%.1f:1".format(it) })
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Switch(s.limiter, { on -> vm.update { it.copy(limiter = on) } })
            Text("PROTECT", color = Color.White, fontSize = 9.sp)
        }
    }
}

@Composable
private fun Presets(vm: MixerViewModel, s: MixerState) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FACTORY_PRESETS.keys.forEach { name ->
            FilterChip(selected = s.preset == name, onClick = { vm.applyFactory(name) }, label = { Text(name) })
        }
    }
}

@Composable
private fun Options(vm: MixerViewModel, s: MixerState, skin: Skin, chosen: Skin?) {
    val isolate by vm.isolate.collectAsStateWithLifecycle()

    @Composable
    fun toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = skin.text, fontSize = 13.sp)
            Switch(checked, onChange)
        }
    }
    toggle("Link L/R EQ", s.linked) { on ->
        vm.update { if (on) it.copy(linked = true, eqR = it.eqL) else it.copy(linked = false) }
    }
    toggle("Mute original audio (experimental, set volume with Accessibility slider)", isolate, vm::setIsolate)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = chosen == null, onClick = { vm.setSkin(null) }, label = { Text("Auto") })
        Skin.entries.forEach { item ->
            FilterChip(selected = chosen == item, onClick = { vm.setSkin(item) }, label = { Text(item.title) })
        }
    }
}
