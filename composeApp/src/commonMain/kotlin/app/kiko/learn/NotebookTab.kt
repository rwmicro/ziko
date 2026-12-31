package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.challenges.DuoSection
import app.kiko.i18n.text
import app.kiko.partners.LearningLanguageTabs
import app.kiko.resources.Res
import app.kiko.resources.notebook_section_duo
import app.kiko.resources.tab_notebook
import app.kiko.resources.word_note
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoColumns
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoIconButton
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoReadingWidth
import app.kiko.ui.components.KikoTwoColumnsMax
import app.kiko.ui.components.KikoTwoColumnsWidth
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.components.kikoTabInsets
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

/**
 * L'onglet Carnet : ce qu'il y a à faire aujourd'hui, étape par étape, puis où en sont mes mots, mes parcours,
 * ce que j'ai gardé, et ce qui se fait à deux.
 */
@Composable
internal fun NotebookTab(
    notebook: NotebookState,
    firstName: String,
    /** Faux avant la première discussion : les parcours et la série à deux attendent. */
    unlocked: Boolean,
    /** Change quand on revient sur l'onglet : la page se met à jour. */
    refreshKey: Any,
    bottomPadding: Dp,
    actions: NotebookActions,
) {
    val bookmarks = LocalBookmarks.current
    var sheet by remember { mutableStateOf<NotebookSheet?>(null) }
    LaunchedEffect(refreshKey, notebook.languages, unlocked) {
        launch { bookmarks?.load() }
        notebook.load(unlocked)
    }
    val path = notebook.path.takeIf { unlocked }
    val facts = DayFacts(notebook.words, notebook.kept, path, notebook.duo, notebook.languages, unlocked)
    val plan = if (notebook.ready) dayPlan(facts, Clock.System.now(), TimeZone.currentSystemDefault()) else null

    BoxWithConstraints(Modifier.fillMaxSize().background(Kiko.colors.paper).kikoTabInsets()) {
        val wide = maxWidth >= KikoTwoColumnsWidth
        val roomy = maxWidth >= 360.dp
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .kikoCentered(if (wide) KikoTwoColumnsMax else KikoReadingWidth)
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            TitleRow(roomy) { sheet = NotebookSheet.Add }
            LearningLanguageTabs(
                notebook.learning,
                onAdd = { sheet = NotebookSheet.Languages },
                also = notebook.wordLanguages,
                // Avec une seule langue, « Aujourd'hui » le dit déjà.
                due = notebook.dueByLanguage.takeIf { notebook.languages.size > 1 }.orEmpty(),
            )
            KikoErrorText(notebook.error?.text())
            val words: @Composable () -> Unit = {
                WordsSection(notebook.words, actions) { sheet = NotebookSheet.Word(it.id) }
            }
            val duo: @Composable () -> Unit = {
                notebook.duo?.takeIf { unlocked }?.let {
                    NotebookSection(stringResource(Res.string.notebook_section_duo)) {
                        DuoSection(it, firstName, actions.onOpenConversation, actions.onFindPartners)
                    }
                }
            }
            // Côte à côte : ce qui avance à gauche, seul ou à deux ; ce qu'on a appris à droite.
            KikoColumns(
                wide,
                28.dp,
                start = {
                    DayPlanCard(plan) { step -> open(step, actions) { sheet = NotebookSheet.Add } }
                    if (!wide) words()
                    if (unlocked) PathSection(path, notebook.ready, actions.onPath)
                    if (wide) duo()
                },
                end = {
                    if (wide) words()
                    LastCorrection(notebook.corrections) { actions.onPage(NotebookPage.Corrections, null) }
                    CollectionSection(notebook, bookmarks?.count, actions)
                    if (!wide) duo()
                },
            )
        }
        NotebookSheetLayer(sheet, notebook, onClose = { sheet = null }, onNoted = actions.onNoted)
    }
}

/** Où mène une étape du jour ; faite, elle montre ce qu'elle a changé. */
private fun open(step: DayStep, actions: NotebookActions, onAdd: () -> Unit) {
    when (step) {
        is DayStep.Review -> if (step.done) actions.onPage(NotebookPage.Words, null) else actions.onReview()
        is DayStep.Advance -> {
            val next = step.path.current
            if (next == null) actions.onPath(step.path.language) else actions.onStep(next, step.path.language)
        }
        is DayStep.Write -> actions.onOpenConversation(step.partner.conversationId)
        DayStep.FindPartner -> actions.onFindPartners()
        DayStep.FirstWord -> onAdd()
    }
}

@Composable
private fun TitleRow(roomy: Boolean, onAdd: () -> Unit) {
    val add = stringResource(Res.string.word_note)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.tab_notebook),
            style = Kiko.type.title.copy(fontSize = 34.sp, lineHeight = 38.sp),
            color = Kiko.colors.ink,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (roomy) {
            KikoButton(
                add,
                onAdd,
                style = KikoButtonStyle.White,
                size = KikoButtonSize.Small,
                icon = KikoIcons.Plus,
                keepCase = true,
            )
        } else {
            KikoIconButton(KikoIcons.Plus, add, onAdd)
        }
    }
}
