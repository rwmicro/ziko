package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.data.NotebookEntry
import app.kiko.data.PathView
import app.kiko.data.PostCorrectionPreview
import app.kiko.data.ReceivedCorrection
import app.kiko.data.StepStatus
import app.kiko.feed.CorrectionBlock
import app.kiko.resources.Res
import app.kiko.resources.notebook_corrections_detail
import app.kiko.resources.notebook_corrections_how
import app.kiko.resources.notebook_kept_detail
import app.kiko.resources.notebook_kept_how
import app.kiko.resources.notebook_remember
import app.kiko.resources.notebook_saved_detail
import app.kiko.resources.notebook_saved_how
import app.kiko.resources.notebook_section_collection
import app.kiko.resources.notebook_section_corrections
import app.kiko.resources.notebook_section_kept
import app.kiko.resources.notebook_section_saved
import app.kiko.resources.notebook_train
import app.kiko.resources.path_empty
import app.kiko.resources.path_where
import app.kiko.resources.path_yours
import app.kiko.resources.path_yours_several
import app.kiko.resources.words_rule
import app.kiko.resources.words_rule_empty
import app.kiko.resources.words_see_all
import app.kiko.resources.words_title
import app.kiko.resources.words_train_locked
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLevelBadge
import app.kiko.ui.components.KikoMenuRow
import app.kiko.ui.components.KikoProgressBar
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Une partie du Carnet : son titre, puis son contenu. */
@Composable
internal fun NotebookSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NotebookHeading(title)
        content()
    }
}

/** « Tes mots » : les trois marches, comment on les monte, les derniers notés, et de quoi s'exercer. */
@Composable
internal fun WordsSection(
    words: List<NotebookEntry>?,
    actions: NotebookActions,
    onWord: (NotebookEntry) -> Unit,
) {
    val c = Kiko.colors
    NotebookSection(stringResource(Res.string.words_title)) {
        WordStairs(words) { actions.onPage(NotebookPage.Words, it) }
        Text(
            stringResource(if (words?.isEmpty() == true) Res.string.words_rule_empty else Res.string.words_rule),
            style = Kiko.type.caption,
            color = c.mid,
        )
        if (words.isNullOrEmpty()) return@NotebookSection
        Column {
            words.newestFirst().take(LATEST_WORDS).forEachIndexed { i, word ->
                if (i > 0) HorizontalDivider(color = c.hair)
                WordRow(word) { onWord(word) }
            }
        }
        val missing = MIN_DRILL_WORDS - drillWords(words).size
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SmallButton(stringResource(Res.string.words_see_all), KikoButtonStyle.White) {
                actions.onPage(NotebookPage.Words, null)
            }
            if (missing <= 0) {
                SmallButton(stringResource(Res.string.notebook_train), KikoButtonStyle.Soft) {
                    actions.onPage(NotebookPage.Drills, null)
                }
            }
        }
        if (missing > 0) {
            Text(
                pluralStringResource(Res.plurals.words_train_locked, missing, missing),
                style = Kiko.type.caption,
                color = c.mid,
            )
        }
    }
}

private const val LATEST_WORDS = 3

@Composable
private fun SmallButton(text: String, style: KikoButtonStyle, onClick: () -> Unit) {
    KikoButton(text, onClick, style = style, size = KikoButtonSize.Small, keepCase = true)
}

/** Une carte par langue : où j'en suis vers le niveau suivant. L'étape à faire est dans la journée. */
@Composable
internal fun PathsSection(paths: List<PathView>, loaded: Boolean, onPath: (language: String) -> Unit) {
    if (paths.isEmpty() && !loaded) return
    NotebookSection(stringResource(if (paths.size > 1) Res.string.path_yours_several else Res.string.path_yours)) {
        if (paths.isEmpty()) {
            Text(stringResource(Res.string.path_empty), style = Kiko.type.caption, color = Kiko.colors.mid)
        }
        paths.forEach { path -> PathCard(path) { onPath(path.language) } }
    }
}

@Composable
private fun PathCard(path: PathView, onOpen: () -> Unit) {
    val c = Kiko.colors
    KikoCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoFlag(path.language, width = 28.dp)
            Text(
                Languages.byCode(path.language)?.displayName() ?: path.language,
                style = Kiko.type.name,
                color = c.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            KikoLevelBadge(path.currentLevel ?: path.level)
        }
        PathSegments(path)
        Text(
            stringResource(
                Res.string.path_where,
                (path.done + 1).coerceAtMost(path.total),
                path.total,
                path.nextLevel,
            ),
            style = Kiko.type.caption,
            color = c.mid,
        )
    }
}

/** Un trait par étape : faite en vert, celle du moment en soleil, les autres en gris. */
@Composable
private fun PathSegments(path: PathView) {
    val c = Kiko.colors
    if (path.steps.size > MAX_SEGMENTS) {
        KikoProgressBar(path.progress)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        path.steps.forEach { step ->
            val color =
                when {
                    step.status == StepStatus.Done -> c.ok
                    step.id == path.current?.id -> c.sunEdge
                    else -> c.hair
                }
            Box(Modifier.weight(1f).height(10.dp).background(color, CircleShape))
        }
    }
}

private const val MAX_SEGMENTS = 20

/** « À retenir » : la dernière correction reçue, ma phrase puis la bonne. */
@Composable
internal fun LastCorrection(corrections: List<ReceivedCorrection>?, onOpen: () -> Unit) {
    val correction = corrections?.firstOrNull() ?: return
    NotebookSection(stringResource(Res.string.notebook_remember)) {
        CorrectionBlock(correction.preview(), onOpen)
    }
}

internal fun ReceivedCorrection.preview() = PostCorrectionPreview(author, null, original, corrected, note)

/** Ce qui a été gardé en discutant ; vide, chaque ligne dit comment la remplir. */
@Composable
internal fun CollectionSection(notebook: NotebookState, saved: Int?, actions: NotebookActions) {
    NotebookSection(stringResource(Res.string.notebook_section_collection)) {
        Column {
            val kept = notebook.kept?.size
            KikoMenuRow(
                stringResource(Res.string.notebook_section_kept),
                icon = KikoIcons.Chat,
                value = kept.shown(),
                detail =
                    stringResource(if (kept == 0) Res.string.notebook_kept_how else Res.string.notebook_kept_detail),
                onClick = { actions.onPage(NotebookPage.Kept, null) },
            )
            val corrections = notebook.corrections?.size
            KikoMenuRow(
                stringResource(Res.string.notebook_section_corrections),
                icon = KikoIcons.Pencil,
                value = corrections.shown(),
                detail =
                    stringResource(
                        if (corrections == 0) {
                            Res.string.notebook_corrections_how
                        } else {
                            Res.string.notebook_corrections_detail
                        },
                    ),
                onClick = { actions.onPage(NotebookPage.Corrections, null) },
            )
            KikoMenuRow(
                stringResource(Res.string.notebook_section_saved),
                icon = KikoIcons.Bookmark,
                value = saved.shown(),
                detail =
                    stringResource(if (saved == 0) Res.string.notebook_saved_how else Res.string.notebook_saved_detail),
                onClick = actions.onSaved,
            )
        }
    }
}

/** Rien à afficher pour zéro : la ligne explique déjà comment la remplir. */
private fun Int?.shown(): String? = this?.takeIf { it > 0 }?.toString()
