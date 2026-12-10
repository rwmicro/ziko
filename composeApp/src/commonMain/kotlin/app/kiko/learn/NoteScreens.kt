package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.data.LearnService
import app.kiko.data.NoteBlock
import app.kiko.data.NoteChange
import app.kiko.data.NoteDetail
import app.kiko.data.NoteExample
import app.kiko.data.NoteProposal
import app.kiko.data.WordSource
import app.kiko.feed.topicLabel
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.common_send
import app.kiko.resources.note_added_to_notebook
import app.kiko.resources.note_approve
import app.kiko.resources.note_by
import app.kiko.resources.note_change_accuracy
import app.kiko.resources.note_change_culture
import app.kiko.resources.note_change_example
import app.kiko.resources.note_change_spelling
import app.kiko.resources.note_changes_label
import app.kiko.resources.note_explanation
import app.kiko.resources.note_history
import app.kiko.resources.note_improve
import app.kiko.resources.note_improve_title
import app.kiko.resources.note_notebook
import app.kiko.resources.note_paragraph
import app.kiko.resources.note_practice
import app.kiko.resources.note_proposals_empty
import app.kiko.resources.note_proposals_title
import app.kiko.resources.note_reject
import app.kiko.resources.note_reviewed
import app.kiko.resources.note_reviewers_info
import app.kiko.resources.note_reviewers_info_detail
import app.kiko.resources.note_step
import app.kiko.resources.note_vote_done
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLevelBadge
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoTip
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.guarded
import app.kiko.ui.components.richText
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Une note du blog (maquette 26) : écrite par un·e natif·ve, relue par d'autres. On l'aime, on la
 * garde au carnet, on l'améliore si c'est sa langue, et « Pratiquer » mène à une vraie conversation.
 */
@Suppress("CyclomaticComplexMethod") // en-tête, blocs et barre d'actions de la maquette
@Composable
internal fun NoteScreen(
    learn: LearnService,
    noteId: String,
    onBack: () -> Unit,
    onImprove: (NoteDetail) -> Unit,
    onPractice: () -> Unit,
    onOpenPath: (language: String, level: String) -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var note by remember(noteId) { mutableStateOf<NoteDetail?>(null) }
    var error by remember(noteId) { mutableStateOf<UiText?>(null) }
    var toast by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(noteId) {
        note = guarded({ error = it }) { learn.note(noteId) }
        guarded({}) { learn.markRead(noteId) }
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(TOAST_MS)
            toast = null
        }
    }
    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(null, onBack)
            val n = note
            KikoScrollColumn(Modifier.weight(1f)) {
                error?.let { KikoErrorText(it.text()) }
                if (n != null) {
                    NoteHeader(n)
                    n.author?.let { author ->
                        Text(
                            listOfNotNull(stringResource(Res.string.note_by, author), n.authorCity).joinToString(", "),
                            style = Kiko.type.captionStrong,
                            color = c.ink,
                        )
                        Text(
                            stringResource(Res.string.note_reviewed, n.reviewers, n.contributors, n.readMinutes),
                            style = Kiko.type.caption,
                            color = c.ok,
                        )
                    }
                    NoteBlocks(n.blocks, n.language)
                    if (n.stepLevel != null && n.stepPosition != null) {
                        KikoCard(onClick = { onOpenPath(n.language, n.stepLevel) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(Res.string.note_step, n.stepPosition, n.stepLevel),
                                    style = Kiko.type.bodyStrong,
                                    color = c.ink,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(KikoIcons.Chevron, null, tint = c.mid)
                            }
                        }
                    }
                }
            }
            if (n != null) {
                HorizontalDivider(color = c.hair)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        (if (n.liked) "♥ " else "♡ ") + n.likes,
                        style = Kiko.type.bodyStrong,
                        color = if (n.liked) c.primary else c.mid,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) {
                                    val liked = !n.liked
                                    note = n.copy(liked = liked, likes = n.likes + if (liked) 1 else -1)
                                    scope.launch {
                                        guarded({ toast = it }) { learn.likeNote(n.id, liked) }?.let { count ->
                                            note = note?.copy(likes = count)
                                        }
                                    }
                                }.padding(8.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    KikoButton(
                        stringResource(Res.string.note_notebook),
                        {
                            scope.launch {
                                guarded({ toast = it }) {
                                    learn.addWord(n.title, n.language, source = WordSource.Note, sourceName = n.author)
                                }?.let { toast = UiText.Res(Res.string.note_added_to_notebook, emptyList()) }
                            }
                        },
                        size = KikoButtonSize.Small,
                        style = KikoButtonStyle.White,
                        keepCase = true,
                    )
                    if (n.canImprove) {
                        KikoButton(
                            stringResource(Res.string.note_improve),
                            { onImprove(n) },
                            size = KikoButtonSize.Small,
                            style = KikoButtonStyle.White,
                            keepCase = true,
                        )
                    }
                    KikoButton(
                        stringResource(Res.string.note_practice),
                        onPractice,
                        size = KikoButtonSize.Small,
                        keepCase = true,
                    )
                }
            }
        }
        toast?.let { KikoToast(it.text(), Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp)) }
    }
}

@Composable
private fun NoteHeader(n: NoteDetail) {
    val c = Kiko.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KikoFlag(n.language)
        Text(Languages.byCode(n.language)?.displayName() ?: n.language, style = Kiko.type.captionStrong, color = c.mid)
        KikoTag(stringResource(topicLabel(n.topic)))
        KikoLevelBadge(n.level)
    }
    Text(n.title, style = Kiko.type.display.copy(fontSize = 30.sp, lineHeight = 34.sp), color = c.ink)
}

/** Paragraphes, exemples et conseil de Lézo. */
@Composable
internal fun NoteBlocks(
    blocks: List<NoteBlock>,
    language: String,
) {
    val c = Kiko.colors
    blocks.forEach { block ->
        when (block) {
            is NoteBlock.Paragraph -> Text(richText(block.text), style = Kiko.type.body, color = c.ink)
            is NoteBlock.Examples ->
                Column(
                    Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(18.dp)).padding(vertical = 4.dp),
                ) {
                    block.rows.forEachIndexed { i, row ->
                        if (i > 0) HorizontalDivider(color = c.hair)
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            KikoFlag(language)
                            Text(row.text, style = Kiko.type.bodyStrong, color = c.ink, modifier = Modifier.weight(1f))
                            Text(row.detail, style = Kiko.type.caption, color = c.mid)
                        }
                    }
                }
            is NoteBlock.Tip -> KikoTip(block.text)
        }
    }
}

/**
 * Proposer une amélioration (maquette 27) : comme un wiki, mais d'autres natifs valident.
 * Chaque bloc s'édite ; on dit ce qu'on change et pourquoi.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImproveNoteScreen(
    learn: LearnService,
    note: NoteDetail,
    onClose: () -> Unit,
    onSent: () -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    val blocks = remember(note.id) { mutableStateListOf<NoteBlock>().apply { addAll(note.blocks) } }
    val changes = remember(note.id) { mutableStateListOf<NoteChange>() }
    var explanation by remember(note.id) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    val edited = blocks.toList() != note.blocks

    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(stringResource(Res.string.note_improve_title), onBack = onClose, close = true) {
                KikoButton(
                    stringResource(Res.string.common_send),
                    {
                        busy = true
                        scope.launch {
                            val done =
                                guarded({ error = it }) {
                                    learn.proposeChange(
                                        note.id,
                                        blocks.toList(),
                                        changes.toList(),
                                        explanation.trim().ifEmpty { null },
                                    )
                                }
                            busy = false
                            if (done != null) onSent()
                        }
                    },
                    size = KikoButtonSize.Small,
                    enabled = edited && changes.isNotEmpty() && !busy,
                    keepCase = true,
                )
            }
            KikoScrollColumn(Modifier.weight(1f)) {
                NoteHeader(note)
                blocks.forEachIndexed { i, block ->
                    Text(stringResource(Res.string.note_paragraph, i + 1), style = Kiko.type.label, color = c.soft)
                    when (block) {
                        is NoteBlock.Paragraph ->
                            KikoTextField(
                                block.text,
                                { blocks[i] = NoteBlock.Paragraph(it) },
                                singleLine = false,
                            )
                        is NoteBlock.Tip ->
                            KikoTextField(
                                block.text,
                                { blocks[i] = NoteBlock.Tip(it) },
                                singleLine = false,
                            )
                        is NoteBlock.Examples ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                block.rows.forEachIndexed { r, row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        KikoTextField(
                                            row.text,
                                            { v ->
                                                blocks[i] = block.copy(rows = block.rows.replace(r, row.copy(text = v)))
                                            },
                                            Modifier.weight(1f),
                                        )
                                        KikoTextField(
                                            row.detail,
                                            { v ->
                                                blocks[i] =
                                                    block.copy(rows = block.rows.replace(r, row.copy(detail = v)))
                                            },
                                            Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                    }
                }
                Text(stringResource(Res.string.note_changes_label), style = Kiko.type.label, color = c.soft)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NoteChange.entries.forEach { change ->
                        KikoChip(
                            stringResource(changeLabel(change)),
                            selected = change in changes,
                            onClick = { if (change in changes) changes.remove(change) else changes.add(change) },
                        )
                    }
                }
                KikoTextField(
                    explanation,
                    { explanation = it.take(MAX_EXPLANATION) },
                    placeholder = stringResource(Res.string.note_explanation),
                    singleLine = false,
                )
                error?.let { KikoErrorText(it.text()) }
                Column(
                    Modifier.fillMaxWidth().background(c.okLight, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(stringResource(Res.string.note_reviewers_info), style = Kiko.type.bodyStrong, color = c.okInk)
                    Text(
                        stringResource(Res.string.note_reviewers_info_detail),
                        style = Kiko.type.caption,
                        color = c.okInk,
                    )
                }
                Text(
                    stringResource(Res.string.note_history, note.versions, note.lastEditor ?: note.author.orEmpty()),
                    style = Kiko.type.caption,
                    color = c.mid,
                )
            }
        }
    }
}

private fun List<NoteExample>.replace(
    index: Int,
    value: NoteExample,
) = mapIndexed { i, e ->
    if (i ==
        index
    ) {
        value
    } else {
        e
    }
}

internal fun changeLabel(change: NoteChange): StringResource =
    when (change) {
        NoteChange.Accuracy -> Res.string.note_change_accuracy
        NoteChange.Example -> Res.string.note_change_example
        NoteChange.Spelling -> Res.string.note_change_spelling
        NoteChange.Culture -> Res.string.note_change_culture
    }

/** Les propositions d'amélioration à relire, pour les natifs : deux « oui » publient, deux « non » écartent. */
@Composable
internal fun ProposalsScreen(
    learn: LearnService,
    onBack: () -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<NoteProposal>?>(null) }
    var error by remember { mutableStateOf<UiText?>(null) }
    var toast by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(Unit) { list = guarded({ error = it }) { learn.proposalsToReview() } ?: emptyList() }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(TOAST_MS)
            toast = null
        }
    }
    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(stringResource(Res.string.note_proposals_title), onBack)
            KikoScrollColumn(Modifier.weight(1f)) {
                error?.let { KikoErrorText(it.text()) }
                if (list?.isEmpty() == true) {
                    KikoEmptyState(
                        stringResource(Res.string.note_proposals_title),
                        stringResource(Res.string.note_proposals_empty),
                    )
                }
                list.orEmpty().forEach { p ->
                    KikoCard {
                        Text(p.noteTitle, style = Kiko.type.name, color = c.ink)
                        Text(
                            listOf(p.author, p.changes.joinToString { it.wire }).joinToString(" · "),
                            style = Kiko.type.micro,
                            color = c.mid,
                        )
                        p.explanation?.let {
                            Spacer(Modifier.padding(top = 6.dp))
                            Text("« $it »", style = Kiko.type.caption, color = c.ink)
                        }
                        Spacer(Modifier.padding(top = 8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { NoteBlocks(p.blocks, "") }
                        Spacer(Modifier.padding(top = 10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val votes = listOf(false to Res.string.note_reject, true to Res.string.note_approve)
                            votes.forEach { (yes, label) ->
                                KikoButton(
                                    stringResource(label),
                                    {
                                        scope.launch {
                                            guarded({ toast = it }) { learn.vote(p.id, yes) }?.let {
                                                list = list?.filterNot { it.id == p.id }
                                                toast = UiText.Res(Res.string.note_vote_done, emptyList())
                                            }
                                        }
                                    },
                                    Modifier.weight(1f),
                                    style = if (yes) KikoButtonStyle.Primary else KikoButtonStyle.White,
                                    size = KikoButtonSize.Small,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(1.dp))
            }
        }
        toast?.let { KikoToast(it.text(), Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp)) }
    }
}

internal const val TOAST_MS = 2500L
private const val MAX_EXPLANATION = 500
