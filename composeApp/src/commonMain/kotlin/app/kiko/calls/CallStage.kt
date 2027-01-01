package app.kiko.calls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.call_hang_up
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Sous-titres, souffleur ou vidéo : l'en-tête en haut, le contenu au milieu, une rangée de boutons en bas. */
@Composable
internal fun StageCall(
    view: CallView,
    onNoteWord: ((CallWord) -> Unit)?,
    speak: (text: String, language: String) -> Unit,
) {
    // Avec la caméra, cinq boutons : leurs noms ne tiennent plus, le lecteur d'écran les dit.
    val labels = view.controls.video == null
    val look = CallButtonLook(onTint = CallNavyTop, offAlpha = 0.18f, size = 58.dp, labelled = labels)
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .kikoCentered()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StageHeader(view)
        if (view.sharingUnseen) {
            SharingVoicePill({ view.onSubtitles(false) }, Modifier.align(Alignment.CenterHorizontally))
        }
        view.stage?.let { StageVideo(view, it) }
        StageTalk(view, onNoteWord)
        if (view.assist.prompterOpen) StagePrompter(view, speak)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            CallToolButtons(
                view.state,
                view.controls,
                camera = view.controls.video,
                onPrompter = view.onPrompter.takeIf { view.assisted },
                look = look,
            )
            RoundButton(
                KikoIcons.Phone,
                stringResource(Res.string.call_hang_up),
                Kiko.colors.error,
                view.controls.hangUp,
                size = look.size,
                labelled = labels,
            )
        }
    }
}

@Composable
private fun StageHeader(view: CallView) {
    val name = view.state.partnerName
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KikoAvatar(name, size = 40.dp, ring = true)
        Column(Modifier.weight(1f)) {
            Text(name, style = Kiko.type.bodyStrong, color = Color.White)
            Text(
                view.status,
                style = Kiko.type.caption,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.spokenStatus(view),
            )
        }
        if (view.assisted) {
            val on = view.assist.subtitlesOn
            SubtitlesPill(if (on) 0.22f else 0.12f) { view.onSubtitles(!on) }
        }
    }
}

@Composable
private fun ColumnScope.StageVideo(view: CallView, stage: CallVideoActions) {
    view.plan?.let {
        HalfPill(it, view.nowMillis, Modifier.align(Alignment.CenterHorizontally), face = OnVideo)
    }
    VideoStageArea(view.state, stage, Modifier.weight(1f).fillMaxWidth())
}

/** Les phrases de l'appel ; sans elles, ma caméra en panne. */
@Composable
private fun ColumnScope.StageTalk(view: CallView, onNoteWord: ((CallWord) -> Unit)?) {
    val state = view.state
    if (view.assisting) {
        SubtitlesTranscriptList(
            lines = view.assist.lines,
            partnerName = state.partnerName,
            onNoteWord = onNoteWord,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (view.stage != null) OnVideoPanel else Modifier),
            answer = view.subtitles.partner,
        )
    } else if (state.video.missing) {
        CameraMissingNote(state.video, Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun StagePrompter(view: CallView, speak: (text: String, language: String) -> Unit) {
    val assist = view.assist
    SouffleurCard(
        loading = assist.prompterLoading,
        result = assist.prompterResult,
        spokenIndex = assist.spokenIndex,
        onSpeak = { index, text ->
            assist.spokenIndex = index
            view.learning?.let { speak(text, it) }
        },
    )
}
