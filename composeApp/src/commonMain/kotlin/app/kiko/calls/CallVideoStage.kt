package app.kiko.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.call_camera_failed
import app.kiko.resources.call_camera_switch
import app.kiko.resources.call_my_image
import app.kiko.resources.call_partner_camera
import app.kiko.resources.call_partner_camera_body
import app.kiko.resources.call_partner_hide
import app.kiko.resources.call_partner_image
import app.kiko.resources.call_partner_show
import app.kiko.resources.call_video_off
import app.kiko.resources.common_report
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** L'image de l'autre, plein écran, assombrie en haut et en bas pour que les textes restent lisibles. */
@Composable
internal fun PartnerVideoBackdrop(state: CallState, actions: CallVideoActions) {
    if (!state.video.showsPartner) return
    val label = stringResource(Res.string.call_partner_image, state.partnerName)
    Box(Modifier.fillMaxSize()) {
        CallVideoView(
            actions.media,
            mine = false,
            Modifier.fillMaxSize().semantics { contentDescription = label },
        )
        Box(Modifier.fillMaxSize().background(VideoScrim))
    }
}

/** Entre le nom et les boutons : mon image dans un coin, « Masquer », « Signaler », et la question « Voir ». */
@Composable
internal fun VideoStageArea(state: CallState, actions: CallVideoActions, modifier: Modifier = Modifier) {
    val video = state.video
    Box(modifier) {
        if (!video.showsPartner && !video.asksToShow) {
            KikoAvatar(state.partnerName, Modifier.align(Alignment.Center), size = 132.dp)
        }
        if (video.showsPartner) {
            Column(Modifier.align(Alignment.TopStart), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoChip(stringResource(Res.string.call_partner_hide)) { actions.showPartner(false) }
                actions.report?.let { VideoChip(stringResource(Res.string.common_report), it) }
            }
        }
        if (video.camera) MyVideoTile(actions, Modifier.align(Alignment.TopEnd))
        if (video.asksToShow) {
            PartnerCameraCard(state.partnerName, actions.showPartner, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun MyVideoTile(actions: CallVideoActions, modifier: Modifier) {
    val label = stringResource(Res.string.call_my_image)
    val width = if (LocalKikoWindow.current.isTablet) 168.dp else 108.dp
    Box(
        modifier
            .width(width)
            .aspectRatio(MY_TILE_RATIO)
            .clip(RoundedCornerShape(20.dp))
            .background(CallNavyBottom)
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
    ) {
        CallVideoView(
            actions.media,
            mine = true,
            Modifier.fillMaxSize().semantics { contentDescription = label },
        )
        val switch = stringResource(Res.string.call_camera_switch)
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = switch, onClick = actions.switchCamera)
                .padding(7.dp)
                .background(Color.Black.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(KikoIcons.SwitchCamera, switch, Modifier.size(18.dp), tint = Color.White)
        }
    }
}

@Composable
private fun VideoChip(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = Kiko.type.captionStrong,
        color = Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(OnVideo)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** L'autre a allumé sa caméra : rien ne s'affiche sans mon accord. */
@Composable
internal fun PartnerCameraCard(name: String, onShow: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(PrompterCardPaper)
            .padding(16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(Res.string.call_partner_camera, name),
                style = Kiko.type.bodyStrong,
                color = Kiko.colors.ink,
            )
            Text(
                stringResource(Res.string.call_partner_camera_body),
                style = Kiko.type.caption,
                color = Kiko.colors.mid,
            )
        }
        KikoButton(
            stringResource(Res.string.call_partner_show),
            { onShow(true) },
            size = KikoButtonSize.Small,
            keepCase = true,
        )
    }
}

/** Pas de caméra, en panne ou vidéo coupée : l'appel continue, on dit pourquoi. */
@Composable
internal fun CameraMissingNote(video: VideoState, modifier: Modifier = Modifier) {
    Text(
        stringResource(if (video.refused) Res.string.call_video_off else Res.string.call_camera_failed),
        style = Kiko.type.caption,
        color = Color.White,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.3f))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Fond des textes posés sur une image : lisible même si elle est claire. */
internal val OnVideo = Color.Black.copy(alpha = 0.5f)

/** Le même, pour les sous-titres. */
internal val OnVideoPanel = Modifier
    .clip(RoundedCornerShape(20.dp))
    .background(Color.Black.copy(alpha = 0.6f))
    .padding(horizontal = 12.dp, vertical = 8.dp)

private const val MY_TILE_RATIO = 3f / 4f

private val VideoScrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.75f),
    0.28f to Color.Transparent,
    0.6f to Color.Transparent,
    1f to Color.Black.copy(alpha = 0.7f),
)
