package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.KeptReview
import app.kiko.data.NotebookEntry
import app.kiko.data.PostCorrectionPreview
import app.kiko.feed.CorrectionBlock
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.back_in_days
import app.kiko.resources.back_in_minutes
import app.kiko.resources.corrections_how
import app.kiko.resources.corrections_reveal
import app.kiko.resources.corrections_you_wrote
import app.kiko.resources.kept_review_ask
import app.kiko.resources.me_notebook_review
import app.kiko.resources.notebook_done
import app.kiko.resources.notebook_from
import app.kiko.resources.notebook_known
import app.kiko.resources.notebook_reveal
import app.kiko.resources.notebook_unknown
import app.kiko.resources.onb_finish
import app.kiko.resources.review_again
import app.kiko.resources.review_climbed
import app.kiko.resources.review_finished
import app.kiko.resources.review_progress
import app.kiko.resources.review_retry
import app.kiko.resources.review_score
import app.kiko.resources.word_back
import app.kiko.resources.word_no_meaning
import app.kiko.resources.word_suggested
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoProgressBar
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Ce qui se révise : un mot du carnet ou un message gardé. */
internal sealed interface ReviewItem {
    data class Word(val entry: NotebookEntry) : ReviewItem

    data class Kept(val message: KeptReview) : ReviewItem
}

/** La révision du jour, d'une traite : tous les mots à revoir, puis tous les messages. */
internal data class ReviewSession(
    val items: List<ReviewItem>,
    val answers: List<Boolean> = emptyList(),
    /** Les cartes oubliées, refaites aussitôt : pour s'exercer, sans changer quand elles reviennent. */
    val retry: Boolean = false,
) {
    val current: ReviewItem? get() = items.getOrNull(answers.size)
    val known: Int get() = answers.count { it }
    val missed: List<ReviewItem> get() = items.zip(answers).filterNot { it.second }.map { it.first }

    /** Les mots que cette révision a fait monter d'une marche, tels qu'ils sont devenus. */
    val climbed: List<NotebookEntry>
        get() =
            items.zip(answers)
                .filter { it.second && !retry }
                .mapNotNull { (item, _) -> (item as? ReviewItem.Word)?.entry }
                .mapNotNull { word -> word.answered(true, Clock.System.now()).takeIf { it.stage != word.stage } }

    fun answer(known: Boolean) = if (current == null) this else copy(answers = answers + known)

    fun again() = ReviewSession(missed, retry = true)
}

internal fun reviewSession(words: List<NotebookEntry>, kept: List<KeptReview>) =
    ReviewSession(words.filter { it.due }.map(ReviewItem::Word) + kept.filter { it.due }.map(ReviewItem::Kept))

/** « Réviser », depuis le Carnet : une carte après l'autre, puis un petit bilan. */
@Composable
internal fun ReviewScreen(notebook: NotebookState, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<ReviewSession?>(null) }
    LaunchedEffect(notebook) {
        notebook.loadCards()
        // Si l'une des deux listes manque, on révise l'autre ; sans rien, l'erreur reste seule à l'écran.
        if (notebook.words != null || notebook.kept != null) {
            session = reviewSession(notebook.words.orEmpty(), notebook.kept.orEmpty())
        }
    }

    fun answer(s: ReviewSession, item: ReviewItem, known: Boolean) {
        session = s.answer(known)
        if (s.retry) return
        scope.launch {
            when (item) {
                is ReviewItem.Word -> notebook.answer(item.entry, known)
                is ReviewItem.Kept -> notebook.answer(item.message, known)
            }
        }
    }

    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(stringResource(Res.string.me_notebook_review), onBack) { NotebookFlag(notebook) }
            KikoScrollColumn(Modifier.weight(1f)) {
                KikoErrorText(notebook.error?.text())
                val s = session ?: return@KikoScrollColumn
                val item = s.current
                if (item == null) {
                    if (s.items.isNotEmpty() || notebook.error == null) {
                        ReviewSummary(s, onRetry = { session = s.again() }, onBack)
                    }
                    return@KikoScrollColumn
                }
                Text(
                    stringResource(Res.string.review_progress, s.answers.size + 1, s.items.size),
                    style = Kiko.type.captionStrong,
                    color = Kiko.colors.mid,
                )
                KikoProgressBar(s.answers.size.toFloat() / s.items.size)
                when (item) {
                    is ReviewItem.Word -> WordReviewCard(item.entry, s.retry) { answer(s, item, it) }
                    is ReviewItem.Kept -> KeptReviewCard(item.message) { answer(s, item, it) }
                }
            }
        }
    }
}

/** Combien je savais, ce qui a monté, et ce qui reviendra vite, avec la réponse sous les yeux. */
@Composable
private fun ReviewSummary(session: ReviewSession, onRetry: () -> Unit, onBack: () -> Unit) {
    if (session.items.isEmpty()) {
        MascotLine(KikoMascotMood.Yay, stringResource(Res.string.notebook_done))
    } else {
        Text(stringResource(Res.string.review_finished), style = Kiko.type.title, color = Kiko.colors.ink)
        MascotLine(
            KikoMascotMood.Jump,
            stringResource(Res.string.review_score, session.known, session.items.size),
        )
    }
    val climbed = session.climbed
    if (climbed.isNotEmpty()) {
        NotebookSection(stringResource(Res.string.review_climbed)) {
            climbed.forEach { word ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        word.term,
                        style = Kiko.type.bodyStrong,
                        color = Kiko.colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    StageTag(word.stage)
                }
            }
        }
    }
    val missed = session.missed
    if (missed.isNotEmpty()) {
        NotebookSection(stringResource(Res.string.review_again)) { missed.forEach { MissedItem(it) } }
        KikoButton(
            pluralStringResource(Res.plurals.review_retry, missed.size, missed.size),
            onRetry,
            Modifier.fillMaxWidth(),
        )
    }
    KikoButton(
        stringResource(Res.string.onb_finish),
        onBack,
        Modifier.fillMaxWidth(),
        style = if (missed.isEmpty()) KikoButtonStyle.Primary else KikoButtonStyle.White,
    )
}

@Composable
private fun MissedItem(item: ReviewItem) {
    val c = Kiko.colors
    Column {
        when (item) {
            is ReviewItem.Word -> {
                Text(item.entry.term, style = Kiko.type.bodyStrong, color = c.ink)
                item.entry.meaning?.let { Text(it, style = Kiko.type.caption, color = c.mid) }
            }
            is ReviewItem.Kept -> Text("« ${item.message.text} »", style = Kiko.type.bodyStrong, color = c.ink)
        }
    }
}

/** Un mot à retrouver, ou une de mes phrases à redire mieux. [retry] : rien ne change pour la suite. */
@Composable
private fun WordReviewCard(word: NotebookEntry, retry: Boolean, onAnswer: (known: Boolean) -> Unit) {
    val mistake = word.mistake
    val days = daysIfKnown(word.box)
    val backs =
        if (retry) {
            null
        } else {
            stringResource(Res.string.back_in_minutes, MISSED_BACK_MINUTES) to
                pluralStringResource(Res.plurals.back_in_days, days, days)
        }
    val reveal = stringResource(if (mistake == null) Res.string.notebook_reveal else Res.string.corrections_reveal)
    AnswerCard(word.id, reveal, backs, onAnswer) { revealed ->
        when {
            mistake == null -> WordFace(word, revealed)
            revealed ->
                CorrectionBlock(
                    PostCorrectionPreview(word.sourceName.orEmpty(), null, mistake, word.term, word.meaning),
                    onOpen = null,
                )
            else -> {
                val c = Kiko.colors
                Text(stringResource(Res.string.corrections_you_wrote), style = Kiko.type.micro, color = c.mid)
                Text("« $mistake »", style = Kiko.type.name, color = c.ink)
                Text(stringResource(Res.string.corrections_how), style = Kiko.type.caption, color = c.mid)
            }
        }
    }
}

@Composable
private fun ColumnScope.WordFace(word: NotebookEntry, revealed: Boolean) {
    val c = Kiko.colors
    val centered = Modifier.align(Alignment.CenterHorizontally)
    Text(
        word.term,
        style = Kiko.type.display.copy(fontSize = 30.sp),
        color = c.ink,
        textAlign = TextAlign.Center,
        modifier = centered,
    )
    if (!revealed) {
        Text(stringResource(Res.string.kept_review_ask), style = Kiko.type.caption, color = c.mid, modifier = centered)
        return
    }
    val meaning = word.meaning
    if (meaning == null) {
        ProposedMeaning(word, centered)
    } else {
        Text(meaning, style = Kiko.type.name, color = c.ink, textAlign = TextAlign.Center, modifier = centered)
    }
    word.example?.let {
        Text("« $it »", style = Kiko.type.caption, color = c.mid, textAlign = TextAlign.Center, modifier = centered)
    }
    word.sourceName?.let {
        Text(stringResource(Res.string.notebook_from, it), style = Kiko.type.micro, color = c.mid, modifier = centered)
    }
}

/** Le mot n'a pas de sens noté : la traduction, présentée comme telle. */
@Composable
private fun ProposedMeaning(word: NotebookEntry, modifier: Modifier) {
    val c = Kiko.colors
    when (val suggestion = rememberSuggestion(word.term, word.language)) {
        Suggestion.Searching -> Text("…", style = Kiko.type.name, color = c.mid, modifier = modifier)
        Suggestion.None ->
            Text(stringResource(Res.string.word_no_meaning), style = Kiko.type.body, color = c.mid, modifier = modifier)
        is Suggestion.Found -> {
            Text(suggestion.text, style = Kiko.type.name, color = c.ink, modifier = modifier)
            Text(
                stringResource(Res.string.word_suggested),
                style = Kiko.type.micro,
                color = c.mid,
                modifier = modifier,
            )
        }
    }
}

/**
 * Une carte à retrouver : la question, la réponse quand on la demande, puis « À revoir » ou « Je savais ».
 * [backs] : quand elle revient, oubliée puis sue.
 */
@Composable
internal fun AnswerCard(
    id: String,
    reveal: String,
    backs: Pair<String, String>?,
    onAnswer: (known: Boolean) -> Unit,
    content: @Composable ColumnScope.(revealed: Boolean) -> Unit,
) {
    var revealed by remember(id) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Kiko.colors.sunLight)
            .clickable(enabled = !revealed, role = Role.Button) { revealed = true }
            // Assez haute pour la plupart des réponses : les boutons restent sous le même doigt.
            .heightIn(min = 220.dp)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) { content(revealed) }
    if (!revealed) {
        KikoButton(reveal, { revealed = true }, Modifier.fillMaxWidth())
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false, true).forEach { known ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                KikoButton(
                    stringResource(if (known) Res.string.notebook_known else Res.string.notebook_unknown),
                    { onAnswer(known) },
                    Modifier.fillMaxWidth(),
                    style = if (known) KikoButtonStyle.Primary else KikoButtonStyle.White,
                )
                backs?.let { (missed, kept) ->
                    Text(
                        stringResource(Res.string.word_back, if (known) kept else missed),
                        style = Kiko.type.micro,
                        color = Kiko.colors.mid,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
