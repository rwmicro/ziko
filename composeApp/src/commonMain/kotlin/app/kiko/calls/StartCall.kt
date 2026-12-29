package app.kiko.calls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import app.kiko.data.Conversation
import app.kiko.resources.Res
import app.kiko.resources.call_camera_failed
import app.kiko.resources.mic_denied_call
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/**
 * Appeler tout de suite, en audio (false) ou en vidéo (true). Les autorisations passent d'abord : sans
 * elles, rien ne sonne chez l'autre et [onError] reçoit pourquoi, null quand tout va bien.
 */
@Composable
internal fun rememberStartCall(conversation: Conversation, onError: (StringResource?) -> Unit): (Boolean) -> Unit {
    val microphone = rememberMicrophoneAccess()
    val camera = rememberCameraAccess()
    val scope = rememberCoroutineScope()
    val report by rememberUpdatedState(onError)
    return remember(conversation.id, conversation.partnerName, microphone, camera) {
        { video ->
            scope.launch {
                val problem = when {
                    !microphone() -> Res.string.mic_denied_call
                    video && !camera() -> Res.string.call_camera_failed
                    else -> null
                }
                report(problem)
                if (problem == null) Calls.controller.call(conversation.id, conversation.partnerName, video)
            }
        }
    }
}
