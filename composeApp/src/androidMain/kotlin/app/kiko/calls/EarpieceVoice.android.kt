package app.kiko.calls

import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/**
 * Synthèse vocale d'Android, en usage « communication vocale » : pendant un appel, le son sort
 * par l'écouteur (ou le casque) avec la voix de l'autre. Il n'est pas injecté dans le micro.
 */
@Composable
actual fun rememberEarpieceVoice(): (text: String, language: String) -> Unit {
    val context = LocalContext.current.applicationContext
    val tts = remember(context) {
        TextToSpeech(context) {}.apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
        }
    }
    DisposableEffect(tts) { onDispose { tts.shutdown() } }
    return remember(tts) {
        { text, language ->
            tts.language = Locale.forLanguageTag(language)
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "souffleur")
        }
    }
}
