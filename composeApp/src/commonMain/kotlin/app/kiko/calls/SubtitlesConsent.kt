package app.kiko.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.call_subtitles_ask_body
import app.kiko.resources.call_subtitles_ask_title
import app.kiko.resources.call_subtitles_privacy
import app.kiko.resources.call_subtitles_refused
import app.kiko.resources.call_subtitles_sharing
import app.kiko.resources.call_subtitles_stopped
import app.kiko.resources.call_subtitles_waiting
import app.kiko.resources.common_accept
import app.kiko.resources.common_refuse
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** L'autre voudrait des sous-titres : ma voix n'est transcrite que si j'accepte. */
@Composable
internal fun SubtitlesRequestCard(
    partnerName: String,
    onAccept: () -> Unit,
    onRefuse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(PrompterCardPaper)
            .padding(16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(Res.string.call_subtitles_ask_title, partnerName),
            style = Kiko.type.bodyStrong,
            color = Kiko.colors.ink,
        )
        Text(
            stringResource(Res.string.call_subtitles_ask_body),
            style = Kiko.type.caption,
            color = Kiko.colors.mid,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoButton(
                stringResource(Res.string.common_refuse),
                onRefuse,
                Modifier.weight(1f),
                size = KikoButtonSize.Small,
                style = KikoButtonStyle.White,
                keepCase = true,
            )
            KikoButton(
                stringResource(Res.string.common_accept),
                onAccept,
                Modifier.weight(1f),
                size = KikoButtonSize.Small,
                keepCase = true,
            )
        }
    }
}

/** J'ai accepté sans ouvrir les sous-titres : le rappeler, et pouvoir arrêter à tout moment. */
@Composable
internal fun SharingVoicePill(onStop: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        stringResource(Res.string.call_subtitles_sharing),
        style = Kiko.type.captionStrong,
        color = Color.White,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.2f))
            .clickable(role = Role.Button, onClick = onStop)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** La ligne en haut des sous-titres : où en est l'accord de l'autre. */
@Composable
internal fun subtitlesNotice(answer: PartnerAnswer, partnerName: String): String = when (answer) {
    PartnerAnswer.Waiting -> stringResource(Res.string.call_subtitles_waiting, partnerName)
    PartnerAnswer.Refused -> stringResource(Res.string.call_subtitles_refused, partnerName)
    PartnerAnswer.Stopped -> stringResource(Res.string.call_subtitles_stopped, partnerName)
    PartnerAnswer.None, PartnerAnswer.Accepted -> stringResource(Res.string.call_subtitles_privacy)
}
