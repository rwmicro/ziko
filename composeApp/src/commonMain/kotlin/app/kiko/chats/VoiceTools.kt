package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.media.VoiceTranscript
import app.kiko.media.VoiceTranscription
import app.kiko.resources.Res
import app.kiko.resources.voice_slow
import app.kiko.resources.voice_slow_on
import app.kiko.resources.voice_transcribe
import app.kiko.resources.voice_transcribe_in
import app.kiko.resources.voice_transcribing
import app.kiko.resources.voice_transcript_nothing
import app.kiko.resources.voice_transcript_refused
import app.kiko.resources.voice_transcript_unavailable
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Une transcription montrée sous un vocal, et la langue dans laquelle on l'a essayée. */
@Immutable
internal data class ShownTranscript(val language: String, val result: VoiceTranscript)

/** Écouter moins vite, lire ce qui est dit : pour les vocaux reçus. */
internal class VoiceTools(
    val slow: Boolean,
    val onSlow: () -> Unit,
    val transcript: ShownTranscript?,
    /** La langue de l'autre d'abord, puis la mienne. */
    val languages: List<String>,
    val onTranscribe: (language: String) -> Unit,
)

@Composable
internal fun VoiceToolsRow(tools: VoiceTools) {
    val c = Kiko.colors
    Column(
        Modifier.widthIn(max = 300.dp).padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val slowLabel = stringResource(Res.string.voice_slow_on)
            ToolChip(
                stringResource(Res.string.voice_slow),
                Modifier
                    .toggleable(tools.slow, role = Role.Switch, onValueChange = { tools.onSlow() })
                    .semantics { contentDescription = slowLabel },
                on = tools.slow,
            )
            // Rien sur ce téléphone pour transcrire (aperçu web) : pas de bouton.
            if (VoiceTranscription.transcriber != null) TranscribeChip(tools)
        }
        when (val result = tools.transcript?.result) {
            null, VoiceTranscript.Working -> Unit
            is VoiceTranscript.Text -> SelectionContainer {
                Text(
                    result.text,
                    style = Kiko.type.body,
                    color = c.ink,
                    modifier = Modifier
                        .background(c.surface.copy(alpha = 0.92f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            VoiceTranscript.Unavailable -> TranscriptNote(stringResource(Res.string.voice_transcript_unavailable))
            VoiceTranscript.Refused -> TranscriptNote(stringResource(Res.string.voice_transcript_refused))
            VoiceTranscript.Nothing -> TranscriptNote(stringResource(Res.string.voice_transcript_nothing))
        }
    }
}

/** « Transcrire » d'abord dans la langue de l'autre, puis « Essayer en … » dans la deuxième langue. */
@Composable
private fun TranscribeChip(tools: VoiceTools) {
    val shown = tools.transcript
    if (shown?.result == VoiceTranscript.Working) {
        ToolChip(stringResource(Res.string.voice_transcribing), Modifier)
        return
    }
    val next = tools.languages.distinct().let { all ->
        if (shown == null) all.firstOrNull() else all.firstOrNull { it != shown.language }
    } ?: return
    ToolChip(
        if (shown == null) {
            stringResource(Res.string.voice_transcribe)
        } else {
            stringResource(Res.string.voice_transcribe_in, Languages.byCode(next)?.inSentence() ?: next)
        },
        Modifier.clickable(role = Role.Button) { tools.onTranscribe(next) },
    )
}

@Composable
private fun ToolChip(text: String, action: Modifier, on: Boolean = false) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .background(if (on) c.primaryFill else c.surface.copy(alpha = 0.92f))
            .then(action)
            .heightIn(min = 32.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = Kiko.type.captionStrong, color = if (on) c.onPrimary else c.primaryDark)
    }
}

@Composable
private fun TranscriptNote(text: String) {
    val c = Kiko.colors
    Text(
        text,
        style = Kiko.type.caption,
        color = c.mid,
        modifier = Modifier
            .background(c.surface.copy(alpha = 0.92f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
