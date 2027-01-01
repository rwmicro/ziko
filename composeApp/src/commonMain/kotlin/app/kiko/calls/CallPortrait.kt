package app.kiko.calls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.call_answer
import app.kiko.resources.call_hang_up
import app.kiko.resources.common_cancel
import app.kiko.resources.common_close
import app.kiko.resources.common_refuse
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.components.kikoFormFrame
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** L'appel simple : le portrait en grand, [extra] dessous, les boutons en bas. */
@Composable
internal fun PortraitCall(view: CallView, extra: @Composable () -> Unit) {
    val state = view.state
    val name = state.partnerName
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .kikoFormFrame()
            .padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Sur un petit écran, c'est le haut qui défile : « Raccrocher » reste toujours entier.
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.phase == CallPhase.Active && view.assisted) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    SubtitlesPill(alpha = 0.2f) { view.onSubtitles(true) }
                }
            } else {
                Spacer(Modifier.height(40.dp))
            }
            KikoAvatar(
                name,
                size = if (LocalKikoWindow.current.isTablet) 176.dp else 132.dp,
                ring = state.phase == CallPhase.Active,
            )
            Spacer(Modifier.height(22.dp))
            Text(name, style = Kiko.type.title, color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                view.status,
                style = Kiko.type.body,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
                modifier = Modifier.spokenStatus(view),
            )
            PortraitNotes(view)
            extra()
        }
        Spacer(Modifier.height(12.dp))
        PortraitButtons(view)
    }
}

/** Ma voix partagée, sa caméra allumée, la mienne en panne. */
@Composable
private fun PortraitNotes(view: CallView) {
    val below = Modifier.padding(top = 14.dp)
    val camera = view.state.video
    if (view.sharingUnseen) SharingVoicePill({ view.onSubtitles(false) }, below)
    if (!view.talking) return
    view.controls.video?.takeIf { camera.asksToShow }?.let {
        PartnerCameraCard(view.state.partnerName, it.showPartner, below)
    }
    if (camera.missing) CameraMissingNote(camera, below)
}

@Composable
private fun PortraitButtons(view: CallView) {
    val c = Kiko.colors
    val controls = view.controls
    when (view.state.phase) {
        CallPhase.Incoming -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundButton(KikoIcons.Close, stringResource(Res.string.common_refuse), c.error, controls.hangUp)
            RoundButton(KikoIcons.Phone, stringResource(Res.string.call_answer), c.ok, controls.answer)
        }
        CallPhase.Ended -> RoundButton(
            KikoIcons.Check,
            stringResource(Res.string.common_close),
            Color.White.copy(alpha = 0.22f),
            controls.hangUp,
        )
        else -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                CallToolButtons(
                    view.state,
                    controls,
                    camera = controls.video.takeIf { view.talking },
                    onPrompter = view.onPrompter.takeIf { view.assisted && view.state.phase == CallPhase.Active },
                    // Quatre boutons avec la caméra : un peu plus petits, pour tenir sur un petit téléphone.
                    look = CallButtonLook(c.primaryDark, 0.22f, if (controls.video != null) 58.dp else 72.dp),
                )
            }
            val calling = view.state.phase == CallPhase.Calling
            RoundButton(
                KikoIcons.Phone,
                stringResource(if (calling) Res.string.common_cancel else Res.string.call_hang_up),
                c.error,
                controls.hangUp,
            )
        }
    }
}
