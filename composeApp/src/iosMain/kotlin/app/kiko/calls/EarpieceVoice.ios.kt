package app.kiko.calls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance

/** Pendant un appel, la session audio est déjà en mode voix : le son sort par l'écouteur. */
@Composable
actual fun rememberEarpieceVoice(): (text: String, language: String) -> Unit {
    val synth = remember { AVSpeechSynthesizer() }
    return remember(synth) {
        { text, language ->
            synth.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
            val utterance = AVSpeechUtterance(string = text)
            utterance.voice = AVSpeechSynthesisVoice.voiceWithLanguage(language)
            synth.speakUtterance(utterance)
        }
    }
}
