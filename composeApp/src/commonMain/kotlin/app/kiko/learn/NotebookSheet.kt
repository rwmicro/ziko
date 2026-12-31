package app.kiko.learn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.chats.SheetOverlay
import app.kiko.data.NotebookEntry
import app.kiko.data.PostCorrectionPreview
import app.kiko.data.WordSource
import app.kiko.feed.CorrectionBlock
import app.kiko.i18n.text
import app.kiko.partners.LearningTabs
import app.kiko.partners.LearningTabsSheet
import app.kiko.resources.Res
import app.kiko.resources.notebook_delete
import app.kiko.resources.notebook_from
import app.kiko.resources.notebook_term
import app.kiko.resources.word_add_meaning
import app.kiko.resources.word_back
import app.kiko.resources.word_due
import app.kiko.resources.word_example_label
import app.kiko.resources.word_from_salon
import app.kiko.resources.word_meaning_label
import app.kiko.resources.word_no_meaning
import app.kiko.resources.word_note
import app.kiko.resources.word_note_action
import app.kiko.resources.word_remove_confirm
import app.kiko.resources.word_sentence
import app.kiko.resources.word_suggested
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMenuRow
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.richText
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

/** Les feuilles du Carnet, une à la fois. */
internal sealed interface NotebookSheet {
    data object Add : NotebookSheet

    /** Choisir les langues des onglets. */
    data object Languages : NotebookSheet

    data class Word(val id: String) : NotebookSheet
}

/** Noter un mot, ou voir sa fiche : depuis l'onglet comme depuis « Tes mots ». */
@Composable
internal fun BoxScope.NotebookSheetLayer(
    sheet: NotebookSheet?,
    notebook: NotebookState,
    onClose: () -> Unit,
    onNoted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    fun save(term: String, language: String, meaning: String?, example: String?, onSaved: () -> Unit) {
        busy = true
        scope.launch {
            val saved = notebook.addWord(term, language, meaning, example)
            busy = false
            if (saved) onSaved()
        }
    }
    when (sheet) {
        null -> Unit
        NotebookSheet.Languages ->
            SheetOverlay(onDismiss = onClose) { LearningTabsSheet(notebook.learning, onClose) }
        NotebookSheet.Add ->
            SheetOverlay(onDismiss = onClose) {
                AddWordSheet(notebook, busy) { term, language, meaning, example ->
                    save(term, language, meaning, example) {
                        // On montre l'onglet où le mot vient d'aller.
                        LearningTabs.select(language)
                        onClose()
                        onNoted()
                    }
                }
            }
        is NotebookSheet.Word -> {
            val word = notebook.words?.firstOrNull { it.id == sheet.id }
            // Le mot a pu disparaître entre-temps, retiré depuis un autre appareil.
            LaunchedEffect(word == null) { if (word == null) onClose() }
            if (word == null) return
            SheetOverlay(onDismiss = onClose) {
                WordSheet(
                    word,
                    busy,
                    notebook.error?.text(),
                    onMeaning = { save(word.term, word.language, it, example = null) {} },
                    onRemove = {
                        scope.launch { notebook.delete(word) }
                        onClose()
                    },
                )
            }
        }
    }
}

@Composable
private fun Modifier.sheetScroll(): Modifier = heightIn(max = 640.dp).verticalScroll(rememberScrollState())

@Composable
private fun AddWordSheet(
    notebook: NotebookState,
    busy: Boolean,
    onSave: (term: String, language: String, meaning: String?, example: String?) -> Unit,
) {
    var term by remember { mutableStateOf("") }
    var meaning by remember { mutableStateOf("") }
    var example by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(notebook.language) }
    val languages = notebook.languages
    KikoSheet(stringResource(Res.string.word_note), Modifier.sheetScroll()) {
        KikoErrorText(notebook.error?.text())
        if (languages.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                languages.forEach { code ->
                    val name = Languages.byCode(code)?.displayName() ?: code
                    KikoChip(name, selected = code == language, onClick = { language = code }, flag = code)
                }
            }
        }
        KikoTextField(term, { term = it.take(MAX_TERM) }, label = stringResource(Res.string.notebook_term))
        KikoTextField(
            meaning,
            { meaning = it.take(MAX_MEANING) },
            label = stringResource(Res.string.word_meaning_label),
        )
        KikoTextField(
            example,
            { example = it.take(MAX_EXAMPLE) },
            label = stringResource(Res.string.word_example_label),
            singleLine = false,
        )
        KikoButton(
            stringResource(Res.string.word_note_action),
            { onSave(term.trim(), language, meaning.trim().ifEmpty { null }, example.trim().ifEmpty { null }) },
            Modifier.fillMaxWidth(),
            enabled = term.isNotBlank() && !busy,
        )
    }
}

/** La fiche d'un mot : son sens, une phrase, qui me l'a appris, sa marche et quand il revient. */
@Composable
private fun WordSheet(
    word: NotebookEntry,
    busy: Boolean,
    error: String?,
    onMeaning: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val c = Kiko.colors
    val mistake = word.mistake
    // Une phrase entière déborderait du titre.
    val sentence = word.term.length > MAX_TITLE
    KikoSheet(if (sentence) stringResource(Res.string.word_sentence) else word.term, Modifier.sheetScroll()) {
        KikoErrorText(error)
        if (mistake != null) {
            CorrectionBlock(
                PostCorrectionPreview(word.sourceName.orEmpty(), null, mistake, word.term, word.meaning),
                onOpen = null,
            )
        } else {
            if (sentence) Text(word.term, style = Kiko.type.name, color = c.ink)
            val meaning = word.meaning
            if (meaning == null) {
                MissingMeaning(word, busy, onMeaning)
            } else {
                Text(meaning, style = Kiko.type.name, color = c.ink)
            }
            word.example?.let {
                Text(richText("« ${emphasize(it, word.term)} »"), style = Kiko.type.body, color = c.mid)
            }
            origin(word)?.let { Text(it, style = Kiko.type.caption, color = c.mid) }
        }
        WordProgress(word)
        RemoveRow(word, onRemove)
    }
}

@Composable
private fun origin(word: NotebookEntry): String? =
    word.sourceName?.let {
        val label = if (word.source == WordSource.Salon) Res.string.word_from_salon else Res.string.notebook_from
        stringResource(label, it)
    }

/** [example] avec [term] entre `**`, écrit comme dans la phrase, pour [richText]. */
internal fun emphasize(example: String, term: String): String {
    val at = if (term.isBlank()) -1 else example.indexOf(term, ignoreCase = true)
    if (at < 0) return example
    val end = at + term.length
    return "${example.substring(0, at)}**${example.substring(at, end)}**${example.substring(end)}"
}

/** Noté pendant un appel, un mot arrive sans son sens : le traducteur en propose un, à corriger au besoin. */
@Composable
private fun MissingMeaning(word: NotebookEntry, busy: Boolean, onSave: (String) -> Unit) {
    val suggestion = rememberSuggestion(word.term, word.language)
    var typed by remember(word.id) { mutableStateOf<String?>(null) }
    val proposed = (suggestion as? Suggestion.Found)?.text
    val value = typed ?: proposed.orEmpty()
    Text(stringResource(Res.string.word_no_meaning), style = Kiko.type.body, color = Kiko.colors.mid)
    KikoTextField(
        value,
        { typed = it.take(MAX_MEANING) },
        label = stringResource(Res.string.word_meaning_label),
        helper = if (typed == null && proposed != null) stringResource(Res.string.word_suggested) else null,
    )
    KikoButton(
        stringResource(Res.string.word_add_meaning),
        { onSave(value.trim()) },
        Modifier.fillMaxWidth(),
        style = KikoButtonStyle.White,
        enabled = value.isNotBlank() && !busy,
    )
}

/** Sa marche, et quand il revient. */
@Composable
private fun WordProgress(word: NotebookEntry) {
    val back =
        word.dueAt?.takeUnless { word.due }
            ?.let { comeback(it, Clock.System.now(), TimeZone.currentSystemDefault()).label() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        StageMark(word.stage)
        Column {
            Text(word.stage.label(), style = Kiko.type.bodyStrong, color = Kiko.colors.ink)
            Text(
                back?.let { stringResource(Res.string.word_back, it) } ?: stringResource(Res.string.word_due),
                style = Kiko.type.caption,
                color = Kiko.colors.mid,
            )
        }
    }
}

@Composable
private fun RemoveRow(word: NotebookEntry, onRemove: () -> Unit) {
    var confirming by remember(word.id) { mutableStateOf(false) }
    KikoMenuRow(
        if (confirming) {
            stringResource(Res.string.word_remove_confirm, word.term)
        } else {
            stringResource(Res.string.notebook_delete)
        },
        icon = KikoIcons.Trash,
        destructive = true,
        onClick = { if (confirming) onRemove() else confirming = true },
    )
}

private const val MAX_TITLE = 28

/** Les limites de `add_to_notebook` sur le serveur. */
internal const val MAX_TERM = 200
internal const val MAX_MEANING = 300
internal const val MAX_EXAMPLE = 500
