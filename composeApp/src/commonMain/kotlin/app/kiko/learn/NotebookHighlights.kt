package app.kiko.learn

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.data.NotebookEntry
import app.kiko.data.PostCorrectionPreview
import app.kiko.data.ReceivedCorrection
import app.kiko.feed.CorrectionBlock
import app.kiko.resources.Res
import app.kiko.resources.notebook_from
import app.kiko.resources.notebook_latest
import app.kiko.resources.notebook_remember
import app.kiko.resources.word_learning
import app.kiko.resources.word_mastered
import app.kiko.resources.word_new
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

private const val LATEST_WORDS = 3

/** Les derniers mots notés, le plus récent d'abord. */
internal fun latestWords(words: List<NotebookEntry>): List<NotebookEntry> =
    words.sortedByDescending { it.addedAt?.toEpochMilliseconds() ?: 0L }.take(LATEST_WORDS)

/** « Tes derniers mots » : le mot, son sens, qui me l'a appris et où j'en suis avec lui. */
@Composable
internal fun LatestWords(words: List<NotebookEntry>, onOpen: () -> Unit) {
    val latest = latestWords(words)
    if (latest.isEmpty()) return
    KikoSectionLabel(stringResource(Res.string.notebook_latest))
    Column {
        latest.forEachIndexed { i, word ->
            if (i > 0) HorizontalDivider(color = Kiko.colors.hair)
            LatestWord(word, onOpen)
        }
    }
}

@Composable
private fun LatestWord(word: NotebookEntry, onOpen: () -> Unit) {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(word.term, style = Kiko.type.name, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            word.meaning?.let {
                Text(it, style = Kiko.type.caption, color = c.mid, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            word.sourceName?.let {
                Text(stringResource(Res.string.notebook_from, it), style = Kiko.type.micro, color = c.soft)
            }
        }
        when {
            word.mastered -> KikoTag(stringResource(Res.string.word_mastered), style = KikoTagStyle.Ok)
            word.box > 0 -> KikoTag(stringResource(Res.string.word_learning), style = KikoTagStyle.Sun)
            else -> KikoTag(stringResource(Res.string.word_new))
        }
    }
}

/** « À retenir » : la dernière correction reçue, ma phrase puis la bonne. */
@Composable
internal fun LastCorrection(corrections: List<ReceivedCorrection>?, onOpen: () -> Unit) {
    val correction = corrections?.firstOrNull() ?: return
    KikoSectionLabel(stringResource(Res.string.notebook_remember))
    CorrectionBlock(
        PostCorrectionPreview(
            author = correction.author,
            city = null,
            original = correction.original,
            corrected = correction.corrected,
            note = correction.note,
        ),
        onOpen,
    )
}
