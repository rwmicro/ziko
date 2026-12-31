package app.kiko.learn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.NotebookEntry
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.me_notebook_review
import app.kiko.resources.notebook_section_corrections
import app.kiko.resources.notebook_section_kept
import app.kiko.resources.notebook_train
import app.kiko.resources.word_learning
import app.kiko.resources.word_mastered
import app.kiko.resources.word_note
import app.kiko.resources.words_filter_all
import app.kiko.resources.words_filter_due
import app.kiko.resources.words_known_rule
import app.kiko.resources.words_learning_rule
import app.kiko.resources.words_new
import app.kiko.resources.words_new_rule
import app.kiko.resources.words_none
import app.kiko.resources.words_rule
import app.kiko.resources.words_rule_empty
import app.kiko.resources.words_search
import app.kiko.resources.words_title
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoCircleButton
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFilterChips
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoSearchField
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Les pages du Carnet. */
internal enum class NotebookPage(val title: StringResource) {
    Words(Res.string.words_title),
    Kept(Res.string.notebook_section_kept),
    Corrections(Res.string.notebook_section_corrections),
    Drills(Res.string.notebook_train),
}

/** Ce que les pages du Carnet peuvent demander. */
internal class NotebookPageActions(
    val onBack: () -> Unit,
    val onReview: () -> Unit,
    val onOpenConversation: (String) -> Unit,
    val onNoted: () -> Unit,
)

/** Une page du Carnet ; [stage] : la marche montrée d'abord dans « Tes mots ». */
@Composable
internal fun NotebookScreen(
    notebook: NotebookState,
    page: NotebookPage,
    stage: WordStage?,
    actions: NotebookPageActions,
) {
    var sheet by remember { mutableStateOf<NotebookSheet?>(null) }
    LaunchedEffect(notebook) {
        notebook.loadCards()
        notebook.loadCorrections()
    }
    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(stringResource(page.title), actions.onBack) {
                NotebookFlag(notebook)
                if (page == NotebookPage.Words) {
                    KikoCircleButton(
                        KikoIcons.Plus,
                        stringResource(Res.string.word_note),
                        { sheet = NotebookSheet.Add },
                    )
                }
            }
            if (page == NotebookPage.Words) {
                WordsPage(notebook, stage, actions.onReview, Modifier.weight(1f)) { sheet = it }
            } else {
                KikoScrollColumn(Modifier.weight(1f)) {
                    KikoErrorText(notebook.error?.text())
                    when (page) {
                        NotebookPage.Kept -> KeptPage(notebook, actions.onOpenConversation)
                        NotebookPage.Corrections -> CorrectionsPage(notebook)
                        else -> DrillsPanel(notebook)
                    }
                }
            }
        }
        NotebookSheetLayer(sheet, notebook, onClose = { sheet = null }, onNoted = actions.onNoted)
    }
}

/** Avec plusieurs langues, un drapeau rappelle celle qu'on regarde. */
@Composable
internal fun NotebookFlag(notebook: NotebookState) {
    if (notebook.languages.size > 1) KikoFlag(notebook.language, width = 28.dp)
}

/** Tous mes mots : chercher, filtrer par marche, ouvrir une fiche. */
@Composable
private fun WordsPage(
    notebook: NotebookState,
    stage: WordStage?,
    onReview: () -> Unit,
    modifier: Modifier,
    onSheet: (NotebookSheet) -> Unit,
) {
    val words = notebook.words
    var filter by remember { mutableStateOf(WordFilter.of(stage)) }
    var query by remember { mutableStateOf("") }
    if (words?.isEmpty() == true) {
        KikoEmptyState(
            stringResource(Res.string.words_title),
            stringResource(Res.string.words_rule_empty),
            modifier,
            action = stringResource(Res.string.word_note),
            onAction = { onSheet(NotebookSheet.Add) },
            mood = KikoMascotMood.Read,
        )
        return
    }
    val shown = searchWords(words.orEmpty(), filter, query)
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
        item(key = "tools") {
            Column(Modifier.padding(top = 12.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                KikoErrorText(notebook.error?.text())
                if (words != null) WordTools(words, filter, { filter = it }, query, { query = it }, onReview)
                if (words != null && shown.isEmpty()) {
                    Text(stringResource(Res.string.words_none), style = Kiko.type.body, color = Kiko.colors.mid)
                }
            }
        }
        itemsIndexed(shown, key = { _, word -> word.id }) { i, word ->
            if (i > 0) HorizontalDivider(color = Kiko.colors.hair)
            WordRow(word) { onSheet(NotebookSheet.Word(word.id)) }
        }
    }
}

@Composable
private fun WordTools(
    words: List<NotebookEntry>,
    filter: WordFilter,
    onFilter: (WordFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onReview: () -> Unit,
) {
    if (words.size > SEARCH_FROM) {
        KikoSearchField(query, onQuery, placeholder = stringResource(Res.string.words_search))
    }
    // Le nombre dans la puce : on sait ce qu'on trouvera avant de toucher.
    val labels =
        WordFilter.entries.associateWith { f -> "${stringResource(f.label)} ${words.count { f.keeps(it) }}" }
    KikoFilterChips(
        labels.values.toList(),
        labels.getValue(filter),
        { chosen -> onFilter(labels.entries.first { it.value == chosen }.key) },
    )
    Text(stringResource(filter.rule), style = Kiko.type.caption, color = Kiko.colors.mid)
    if (filter == WordFilter.Due && words.any { it.due }) {
        KikoButton(stringResource(Res.string.me_notebook_review), onReview, Modifier.fillMaxWidth())
    }
}

/** En dessous, la liste tient sous les yeux. */
private const val SEARCH_FROM = 8

private val WordFilter.label: StringResource
    get() =
        when (this) {
            WordFilter.All -> Res.string.words_filter_all
            WordFilter.Due -> Res.string.words_filter_due
            WordFilter.New -> Res.string.words_new
            WordFilter.Learning -> Res.string.word_learning
            WordFilter.Known -> Res.string.word_mastered
        }

private val WordFilter.rule: StringResource
    get() =
        when (this) {
            WordFilter.All, WordFilter.Due -> Res.string.words_rule
            WordFilter.New -> Res.string.words_new_rule
            WordFilter.Learning -> Res.string.words_learning_rule
            WordFilter.Known -> Res.string.words_known_rule
        }
