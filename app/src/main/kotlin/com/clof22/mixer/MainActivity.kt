package com.clof22.mixer

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.clof22.mixer.audio.CaptureService
import com.clof22.mixer.audio.DirectService
import com.clof22.mixer.audio.EngineStatus
import com.clof22.mixer.audio.Link
import com.clof22.mixer.audio.MixerController
import com.clof22.mixer.audio.MixerState
import com.clof22.mixer.audio.SourceMuter
import com.clof22.mixer.ui.MixerScreen
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val viewModel: MixerViewModel by viewModels()

    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            startForegroundService(CaptureService.startIntent(this, result.resultCode, data))
        } else {
            MixerController.setStatus(EngineStatus(Link.OFF, "Capture permission declined"))
        }
    }

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (MixerController.direct.value) startDirect() // recording permission only feeds the meters
        else if (hasRecordPermission()) requestProjection()
        else MixerController.setStatus(EngineStatus(Link.OFF, "Allow audio recording in Settings to connect"))
    }

    private val exporter = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { export(it) }
    }
    private val importer = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { importPreset(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Recover the user's volume if the process was killed while the source was muted.
        if (MixerController.status.value.link == Link.OFF) SourceMuter.restore(this)

        // Android 15+ ends the capture when the screen locks, so keep it on while connected.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                MixerController.status.collect {
                    if (it.link == Link.LIVE && !MixerController.direct.value) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }

        setContent {
            MixerScreen(
                viewModel = viewModel,
                onConnect = ::toggleConnection,
                onExport = { exporter.launch("clof22-preset.json") },
                onImport = { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                onNotificationAccess = {
                    try {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    } catch (e: ActivityNotFoundException) {
                        toast("Not available on this device")
                    }
                },
            )
        }
    }

    override fun onStop() {
        MixerController.save(this)
        super.onStop()
    }

    private fun toggleConnection() {
        if (MixerController.status.value.link != Link.OFF) {
            startService(
                if (MixerController.direct.value) DirectService.stopIntent(this)
                else CaptureService.stopIntent(this)
            )
            return
        }
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isNotEmpty()) permissions.launch(needed.toTypedArray())
        else if (MixerController.direct.value) startDirect()
        else requestProjection()
    }

    private fun startDirect() {
        startForegroundService(DirectService.startIntent(this))
    }

    private fun hasRecordPermission() =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestProjection() {
        MixerController.setStatus(EngineStatus(Link.CONNECTING))
        consent.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
    }

    private fun export(uri: Uri) = runCatching {
        contentResolver.openOutputStream(uri, "wt")!!.use {
            it.write(MixerController.state.value.toJson().toString(2).toByteArray())
        }
    }.onSuccess { toast("Preset exported") }.onFailure { toast("Export failed") }

    private fun importPreset(uri: Uri) = runCatching {
        val bytes = contentResolver.openInputStream(uri)!!.use { input ->
            val buffer = ByteArray(16_384)
            var size = 0
            while (size < buffer.size) {
                val n = input.read(buffer, size, buffer.size - size)
                if (n < 0) break
                size += n
            }
            buffer.copyOf(size)
        }
        val json = JSONObject(String(bytes))
        require(json.has("eqL")) { "Not a CLOF22 preset" }
        val loaded = MixerState.fromJson(json)
        MixerController.update { loaded }
    }.onSuccess { toast("Preset loaded") }.onFailure { toast("Not a valid preset file") }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
