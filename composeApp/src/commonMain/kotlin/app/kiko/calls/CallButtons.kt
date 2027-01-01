package app.kiko.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.call_camera
import app.kiko.resources.call_camera_on
import app.kiko.resources.call_mic
import app.kiko.resources.call_muted
import app.kiko.resources.call_prompter_button
import app.kiko.resources.call_speaker
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Les gestes possibles pendant un appel. */
internal class CallControls(
    val answer: () -> Unit,
    /** Raccrocher, refuser, ou fermer un appel fini. */
    val hangUp: () -> Unit,
    val toggleMute: () -> Unit,
    val toggleSpeaker: () -> Unit,
    /** L'image, quand le téléphone et le serveur le permettent. */
    val video: CallVideoActions?,
)

/** L'allure d'une rangée de boutons : [onTint] est la couleur du dessin quand le bouton est allumé. */
internal class CallButtonLook(val onTint: Color, val offAlpha: Float, val size: Dp, val labelled: Boolean = true)

/** Micro, haut-parleur, caméra et souffleur ; [onPrompter] null : pas de souffleur. */
@Composable
internal fun CallToolButtons(
    state: CallState,
    controls: CallControls,
    camera: CallVideoActions?,
    onPrompter: (() -> Unit)?,
    look: CallButtonLook,
) {
    val off = Color.White.copy(alpha = look.offAlpha)
    RoundButton(
        KikoIcons.Mic,
        stringResource(if (state.muted) Res.string.call_muted else Res.string.call_mic),
        if (state.muted) Color.White else off,
        controls.toggleMute,
        tint = if (state.muted) look.onTint else Color.White,
        size = look.size,
        labelled = look.labelled,
    )
    RoundButton(
        KikoIcons.Speaker,
        stringResource(Res.string.call_speaker),
        if (state.speaker) Color.White else off,
        controls.toggleSpeaker,
        tint = if (state.speaker) look.onTint else Color.White,
        size = look.size,
        labelled = look.labelled,
    )
    if (camera != null) CameraButton(state.video.camera, camera.toggleCamera, look)
    if (onPrompter != null) {
        RoundButton(
            KikoIcons.Lightbulb,
            stringResource(Res.string.call_prompter_button),
            CallPrompterAmber,
            onPrompter,
            tint = CallNavyTop,
            size = look.size,
            labelled = look.labelled,
        )
    }
}

@Composable
private fun CameraButton(on: Boolean, onClick: () -> Unit, look: CallButtonLook) {
    RoundButton(
        KikoIcons.Video,
        stringResource(if (on) Res.string.call_camera_on else Res.string.call_camera),
        if (on) Color.White else Color.White.copy(alpha = 0.2f),
        onClick,
        tint = if (on) look.onTint else Color.White,
        size = look.size,
        labelled = look.labelled,
    )
}

@Composable
internal fun RoundButton(
    icon: ImageVector,
    label: String,
    face: Color,
    onClick: () -> Unit,
    tint: Color = Color.White,
    size: Dp = 72.dp,
    labelled: Boolean = true,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(face)
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(size * 0.42f))
        }
        if (labelled) Text(label, style = Kiko.type.micro, color = Color.White)
    }
}
