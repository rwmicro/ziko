package app.kiko

import androidx.compose.ui.window.ComposeUIViewController
import app.kiko.device.installCrashHandler
import app.kiko.media.AppleVoiceTranscriber
import app.kiko.media.VoiceTranscription
import platform.UIKit.UIViewController

@Suppress("FunctionName", "unused") // Appelée depuis Swift (iosApp/iosApp/ContentView.swift)
fun MainViewController(): UIViewController {
    installCrashHandler()
    VoiceTranscription.transcriber = AppleVoiceTranscriber()
    return ComposeUIViewController { App() }
}
