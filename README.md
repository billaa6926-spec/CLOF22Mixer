# CLOF22 Mixer

System-wide EQ and FX for Android 10+ using AudioPlaybackCapture, a C++ DSP engine and Jetpack Compose.

## Build
- **Android Studio:** open this folder, accept the SDK/NDK/CMake downloads, press Run.
- **From a phone:** push the folder to a GitHub repository (include `.github/`). The *Build APK*
  workflow produces `CLOF22-debug-apk` under the run's Artifacts.
- **Command line:** `./gradlew :app:assembleDebug`
- **DSP tests (any PC):** `g++ -std=c++17 -O2 dsp-test/dsp_test.cpp -o t && ./t`

Release builds need your own signing config.

## Connect
1. Start music in your player.
2. Tap **CONNECT**, allow audio recording, then confirm the capture dialog. Choose *entire screen*.
3. The LED turns green. Tap the OLED to optionally grant notification access (shows the app name).

## Two modes
- **CLEAN EQ** (default): DynamicsProcessing on the global output. No doubled sound. EQ, gain,
  balance, bass, compressor and limiter only. Some phones ignore it.
- **FX CAPTURE**: AudioPlaybackCapture plus the C++ engine. Adds echo, reverb, width and mono.

## Android limits (no app can bypass these without root)
| Limit | Effect |
|---|---|
| Apps may opt out of capture (Spotify and many streaming/DRM apps do) | Silence; OLED shows NO SIGNAL |
| Capture is a copy; the original keeps playing | Sound is doubled, EQ cuts are masked |
| Android 15 QPR1+ ends capture on screen lock | App keeps the screen on while visible; reconnect after locking |
| Consent is single-use | Confirm the dialog on every connect |
| Capture + replay adds latency | Video may be slightly out of lip-sync |

**Mute original audio** (experimental) sets media volume to 0 and plays the processed copy on the
accessibility stream. Some phones tie these volumes together or mute the capture as well. Turn it
off if you hear nothing. Your media volume is restored on disconnect.

Local players and your own files are the most reliable sources. Test each streaming app you care about.

## Layout
    app/src/main/cpp/dsp.h            EQ, echo, reverb, compressor/limiter, meters
    app/src/main/cpp/jni.cpp          JNI bridge
    .../audio/ProjectionHandler.kt    MediaProjection + capture config (connection explained here)
    .../audio/CaptureService.kt       Foreground service
    .../audio/AudioPipeline.kt        AudioRecord -> DSP -> AudioTrack
    .../audio/MixerState.kt           Parameters and factory presets
    .../ui/                           Neon console, sliders, animated visuals, themes

## Controls
Drag sliders to change; double-tap resets. 10-band EQ with presets and A/B bypass, bass boost,
mono/stereo, balance, stereo width, reverb, echo, compressor/limiter, spectrum analyzer and sleep timer.
ARQUIVO saves, loads, imports and exports presets. Play/Pause/Stop send media keys to the player.

## Before publishing
Google Play requires a declaration for the mediaProjection foreground service type and a privacy
policy. No audio is stored or transmitted; the app has no internet permission.
