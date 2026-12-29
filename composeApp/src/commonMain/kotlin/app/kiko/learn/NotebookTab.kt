package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.challenges.DuoSection
import app.kiko.data.DuoView
import app.kiko.data.KeptReview
import app.kiko.data.LearnService
import app.kiko.data.NotebookEntry
import app.kiko.data.PathStep
import app.kiko.data.PathView
import app.kiko.data.ProfileService
import app.kiko.data.StepKind
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.me_notebook_due
import app.kiko.resources.me_notebook_empty
import app.kiko.resources.me_notebook_review
import app.kiko.resources.me_notebook_words
import app.kiko.resources.me_path_eta_hours
import app.kiko.resources.me_path_eta_minutes
import app.kiko.resources.me_path_next
import app.kiko.resources.notebook_done
import app.kiko.resources.notebook_section_collection
import app.kiko.resources.notebook_section_corrections
import app.kiko.resources.notebook_section_duo
import app.kiko.resources.notebook_section_kept
import app.kiko.resources.notebook_section_paths
import app.kiko.resources.notebook_section_saved
import app.kiko.resources.notebook_section_words
import app.kiko.resources.notebook_today_kept
import app.kiko.resources.notebook_today_nothing
import app.kiko.resources.path_call_test
import app.kiko.resources.path_empty
import app.kiko.resources.path_mission
import app.kiko.resources.path_note
import app.kiko.resources.practice_tab_drills
import app.kiko.resources.tab_notebook
import app.kiko.resources.unlock_message
import app.kiko.resources.unlock_title
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoColumns
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLevelBadge
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoMenuRow
import app.kiko.ui.components.KikoProgressBar
import app.kiko.ui.components.KikoReadingWidth
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoTwoColumnsMax
import app.kiko.ui.components.KikoTwoColumnsWidth
import app.kiko.ui.components.guarded
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.components.kikoTabInsets
import app.kiko.ui.components.relief
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Ce que le Carnet peut ouvrir. */
internal class NotebookActions(
    /** Une des quatre pages de [NotebookScreen] : [TAB_WORDS], [TAB_MESSAGES], [TAB_CORRECTIONS], [TAB_DRILLS]. */
    val onReview: (tab: Int) -> Unit,
    val onSaved: () -> Unit,
    val onPath: (language: String) -> Unit,
    val onOpenConversation: (String) -> Unit,
    val onFindPartners: () -> Unit,
)

/**
 * L'onglet Carnet : tout ce qu'on apprend au même endroit. Ce qu'il y a à revoir aujourd'hui, les
 * parcours, la collection (mots, messages gardés, signets, corrections), puis ce qui se fait à deux.
 */
@Composable
internal fun NotebookTab(
    learn: LearnService,
    profile: ProfileService,
    firstName: String,
    /** Les langues que j'apprends, celle de mon profil d'abord. */
    languages: List<String>,
    /** Faux avant la première discussion : les parcours et la série à deux attendent. */
    unlocked: Boolean,
    /** Change quand on revient sur l'onglet : les compteurs se rechargent. */
    refreshKey: Any,
    bottomPadding: Dp,
    actions: NotebookActions,
) {
    var words by remember { mutableStateOf<List<NotebookEntry>?>(null) }
    var kept by remember { mutableStateOf<List<KeptReview>?>(null) }
    var corrections by remember { mutableStateOf<Int?>(null) }
    var duo by remember { mutableStateOf<DuoView?>(null) }
    val paths = remember { mutableStateMapOf<String, PathView>() }
    var pathsLoaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    val bookmarks = LocalBookmarks.current
    LaunchedEffect(refreshKey, languages, unlocked) {
        error = null
        // Sans bruit : ce qui était affiché reste.
        launch { bookmarks?.load() }
        launch { words = guarded({ error = it }) { learn.notebook() } ?: words }
        launch { kept = guarded({ error = it }) { learn.keptReviews() } ?: kept }
        launch { corrections = guarded({ error = it }) { learn.myCorrections().size } ?: corrections }
        if (!unlocked) return@LaunchedEffect
        launch { duo = guarded({ error = it }) { profile.duo() } ?: duo }
        languages.forEach { code ->
            guarded({ error = it }) { learn.path(code) }?.let { if (it.language == code) paths[code] = it }
        }
        pathsLoaded = true
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Kiko.colors.paper).kikoTabInsets()) {
        val wide = maxWidth >= KikoTwoColumnsWidth
        // Sur un très petit écran, la mascotte prendrait la place du texte.
        val withMascot = maxWidth >= 360.dp
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .kikoCentered(if (wide) KikoTwoColumnsMax else KikoReadingWidth)
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                stringResource(Res.string.tab_notebook),
                style = Kiko.type.title.copy(fontSize = 34.sp, lineHeight = 38.sp),
                color = Kiko.colors.ink,
            )
            error?.let { KikoErrorText(it.text()) }
            // Côte à côte : réviser et sa collection à gauche ; avancer, seul ou à deux, à droite.
            KikoColumns(
                wide,
                18.dp,
                start = {
                    TodayCard(notebookToday(words, kept), withMascot, actions.onReview)
                    if (!wide) Paths(unlocked, pathsLoaded, languages.mapNotNull { paths[it] }, actions)
                    Collection(words?.size, kept?.size, corrections, bookmarks?.count, actions)
                },
                end = {
                    if (wide) Paths(unlocked, pathsLoaded, languages.mapNotNull { paths[it] }, actions)
                    duo?.takeIf { unlocked }?.let {
                        KikoSectionLabel(stringResource(Res.string.notebook_section_duo))
                        DuoSection(it, firstName, actions.onOpenConversation, actions.onFindPartners)
                    }
                },
            )
        }
    }
}

/** Ce qu'il y a à revoir aujourd'hui, et par quelle page commencer. */
internal data class NotebookToday(val words: Int, val messages: Int, val empty: Boolean) {
    val due: Int get() = words + messages
    val startTab: Int get() = if (words == 0 && messages > 0) TAB_MESSAGES else TAB_WORDS
}

/** null tant que les mots et les messages ne sont pas tous les deux chargés. */
internal fun notebookToday(words: List<NotebookEntry>?, kept: List<KeptReview>?): NotebookToday? {
    if (words == null || kept == null) return null
    return NotebookToday(words.count { it.due }, kept.count { it.due }, words.isEmpty() && kept.isEmpty())
}

/** « 11 à revoir aujourd'hui » et le bouton Réviser ; vide, d'où viendront les mots. */
@Composable
private fun TodayCard(today: NotebookToday?, withMascot: Boolean, onReview: (Int) -> Unit) {
    val c = Kiko.colors
    val edge = c.sunEdge.copy(alpha = 0.45f)
    val due = today?.due ?: 0
    Row(
        Modifier
            .fillMaxWidth()
            .relief(RoundedCornerShape(24.dp), c.sunLight, edge, KikoDepth.large, borderColor = edge)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (withMascot) {
            KikoMascot(size = 64.dp, mood = if (today != null && due == 0) KikoMascotMood.Yay else KikoMascotMood.Smile)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (due > 0) {
                    pluralStringResource(Res.plurals.me_notebook_due, due, due)
                } else {
                    stringResource(Res.string.notebook_today_nothing)
                },
                style = Kiko.type.name,
                color = c.ink,
            )
            if (today != null) Text(todayDetail(today), style = Kiko.type.caption, color = c.mid)
        }
        if (due > 0 && today != null) {
            KikoButton(
                stringResource(Res.string.me_notebook_review),
                { onReview(today.startTab) },
                size = KikoButtonSize.Small,
                keepCase = true,
            )
        }
    }
}

@Composable
private fun todayDetail(today: NotebookToday): String =
    when {
        today.empty -> stringResource(Res.string.me_notebook_empty)
        today.due == 0 -> stringResource(Res.string.notebook_done)
        else ->
            listOfNotNull(
                today.words.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.me_notebook_words, it, it) },
                today.messages.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.notebook_today_kept, it, it) },
            ).joinToString(" · ")
    }

/** Une carte par langue qui a un parcours ; avant la première discussion, ce qui s'ouvrira. */
@Composable
private fun Paths(unlocked: Boolean, loaded: Boolean, paths: List<PathView>, actions: NotebookActions) {
    val c = Kiko.colors
    if (!unlocked) {
        KikoCard(Modifier.fillMaxWidth(), onClick = actions.onFindPartners) {
            Text(stringResource(Res.string.unlock_title), style = Kiko.type.bodyStrong, color = c.ink)
            Text(stringResource(Res.string.unlock_message), style = Kiko.type.caption, color = c.mid)
        }
        return
    }
    KikoSectionLabel(stringResource(Res.string.notebook_section_paths))
    val open = paths.filter { it.total > 0 }
    open.forEach { path -> PathCard(path) { actions.onPath(path.language) } }
    if (loaded && open.isEmpty()) {
        Text(stringResource(Res.string.path_empty), style = Kiko.type.caption, color = c.mid)
    }
}

/** Langue, niveau, avancée vers le suivant et l'étape à faire maintenant. */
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
        KikoProgressBar(path.progress)
        Text(pathEta(path), style = Kiko.type.caption, color = c.mid)
        path.current?.let { step ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stepLabel(step),
                    style = Kiko.type.bodyStrong,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(KikoIcons.Chevron, null, tint = c.soft, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun stepLabel(step: PathStep): String =
    when (step.kind) {
        StepKind.Note -> stringResource(Res.string.path_note, step.title.orEmpty())
        StepKind.Mission -> stringResource(Res.string.path_mission, step.title.orEmpty())
        StepKind.CallTest -> stringResource(Res.string.path_call_test)
    }

/** « B1 dans ~6 h de conversation » (maquette 31) ; sans mission restante, l'étape en cours. */
@Composable
private fun pathEta(path: PathView): String {
    val minutes = path.conversationMinutesLeft
    return when {
        minutes >= MINUTES_PER_HOUR ->
            stringResource(
                Res.string.me_path_eta_hours,
                path.nextLevel,
                (minutes + MINUTES_PER_HOUR / 2) / MINUTES_PER_HOUR,
            )
        minutes > 0 -> stringResource(Res.string.me_path_eta_minutes, path.nextLevel, minutes)
        else -> stringResource(Res.string.me_path_next, path.nextLevel, path.done, path.total)
    }
}

/** Mots, messages gardés, signets, corrections reçues et exercices : chacun ouvre sa page du carnet. */
@Composable
private fun Collection(words: Int?, kept: Int?, corrections: Int?, saved: Int?, actions: NotebookActions) {
    val onOpen = actions.onReview
    KikoSectionLabel(stringResource(Res.string.notebook_section_collection))
    Column {
        KikoMenuRow(
            stringResource(Res.string.notebook_section_words),
            icon = KikoIcons.Text,
            value = words?.toString(),
            onClick = { onOpen(TAB_WORDS) },
        )
        KikoMenuRow(
            stringResource(Res.string.notebook_section_kept),
            icon = KikoIcons.Chat,
            value = kept?.toString(),
            onClick = { onOpen(TAB_MESSAGES) },
        )
        KikoMenuRow(
            stringResource(Res.string.notebook_section_saved),
            icon = KikoIcons.Bookmark,
            value = saved?.toString(),
            onClick = actions.onSaved,
        )
        KikoMenuRow(
            stringResource(Res.string.notebook_section_corrections),
            icon = KikoIcons.Pencil,
            value = corrections?.toString(),
            onClick = { onOpen(TAB_CORRECTIONS) },
        )
        KikoMenuRow(
            stringResource(Res.string.practice_tab_drills),
            icon = KikoIcons.Trophy,
            onClick = { onOpen(TAB_DRILLS) },
        )
    }
}

private const val MINUTES_PER_HOUR = 60
