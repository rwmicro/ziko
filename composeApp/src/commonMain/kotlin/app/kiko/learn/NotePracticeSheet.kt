package app.kiko.learn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.NoteDetail
import app.kiko.data.PathPartner
import app.kiko.resources.Res
import app.kiko.resources.chats_find_partner
import app.kiko.resources.mission_find_partner
import app.kiko.resources.note_practice_how
import app.kiko.resources.note_practice_none
import app.kiko.resources.note_practice_title
import app.kiko.resources.note_practice_with
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Avec qui pratiquer une note : mes partenaires qui parlent sa langue, dans l'ordre de mes discussions. */
internal fun practicePartners(note: NoteDetail, partners: List<PathPartner>): List<PathPartner> =
    partners.filter { it.native == note.language }

/**
 * « Pratiquer » : je choisis une phrase de la note et quelqu'un qui parle la langue. La discussion s'ouvre avec
 * la phrase dans la saisie ; c'est moi qui l'envoie, après l'avoir changée si je veux.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotePracticeSheet(
    note: NoteDetail,
    partners: List<PathPartner>,
    onPractice: (conversationId: String, phrase: String) -> Unit,
    onFindPartners: () -> Unit,
) {
    val c = Kiko.colors
    val phrases = remember(note) { note.blocks.examples().map { it.text }.distinct().take(MAX_PHRASES) }
    var phrase by remember(note) { mutableStateOf(phrases.firstOrNull().orEmpty()) }
    val speakers = practicePartners(note, partners).take(MAX_SPEAKERS)
    KikoSheet(stringResource(Res.string.note_practice_title)) {
        Text(
            stringResource(if (speakers.isEmpty()) Res.string.note_practice_none else Res.string.note_practice_how),
            style = Kiko.type.body,
            color = c.mid,
        )
        if (speakers.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                phrases.forEach { KikoChip(it, it == phrase, { phrase = it }) }
            }
        }
        speakers.forEachIndexed { i, partner ->
            KikoButton(
                stringResource(Res.string.note_practice_with, partner.name),
                { onPractice(partner.conversationId, phrase) },
                Modifier.fillMaxWidth(),
                style = if (i == 0) KikoButtonStyle.Primary else KikoButtonStyle.White,
            )
        }
        KikoButton(
            stringResource(
                if (speakers.isEmpty()) Res.string.chats_find_partner else Res.string.mission_find_partner,
            ),
            onFindPartners,
            Modifier.fillMaxWidth(),
            style = if (speakers.isEmpty()) KikoButtonStyle.Primary else KikoButtonStyle.White,
        )
    }
}

private const val MAX_PHRASES = 4
private const val MAX_SPEAKERS = 3
