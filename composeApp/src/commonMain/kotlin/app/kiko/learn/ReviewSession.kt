package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import app.kiko.data.LearnService
import app.kiko.data.NotebookEntry
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.me_notebook_review
import app.kiko.resources.notebook_done
import app.kiko.resources.notebook_from
import app.kiko.resources.notebook_known
import app.kiko.resources.notebook_reveal
import app.kiko.resources.notebook_unknown
import app.kiko.resources.onb_finish
import app.kiko.resources.review_again
import app.kiko.resources.review_finished
import app.kiko.resources.review_progress
import app.kiko.resources.review_score
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoProgressBar
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Ce qui se révise : un mot du carnet ou un message gardé. */
internal sealed interface ReviewItem {
    data class Word(val entry: NotebookEntry) : ReviewItem

    data class Kept(val message: KeptReview) : ReviewItem
}

/** La révision du jour, d'une traite : tous les mots à revoir, puis tous les messages. */
internal data class ReviewSession(val items: List<ReviewItem>, val answers: List<Boolean> = emptyList()) {
    val current: ReviewItem? get() = items.getOrNull(answers.size)
    val known: Int get() = answers.count { it }
    val missed: List<ReviewItem> get() = items.zip(answers).filterNot { it.second }.map { it.first }

    fun answer(known: Boolean) = if (current == null) this else copy(answers = answers + known)
}

internal fun reviewSession(words: List<NotebookEntry>, kept: List<KeptReview>) =
    ReviewSession(words.filter { it.due }.map(ReviewItem::Word) + kept.filter { it.due }.map(ReviewItem::Kept))

/** « Réviser », depuis le Carnet : une carte après l'autre, puis un petit bilan. */
@Composable
internal fun ReviewScreen(learn: LearnService, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<ReviewSession?>(null) }
    var error by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(Unit) {
        val words = guarded({ error = it }) { learn.notebook(dueOnly = true) }
        val kept = guarded({ error = it }) { learn.keptReviews() }
        // Si l'une des deux listes manque, on révise l'autre ; sans rien, l'erreur reste seule à l'écran.
        if (words != null || kept != null) session = reviewSession(words.orEmpty(), kept.orEmpty())
    }

    fun answer(item: ReviewItem, known: Boolean) {
        session = session?.answer(known)
        scope.launch {
            guarded({ error = it }) {
                when (item) {
                    is ReviewItem.Word -> learn.reviewWord(item.entry.id, known)
                    is ReviewItem.Kept -> learn.reviewKept(item.message.id, known)
                }
            }
        }
    }

    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(stringResource(Res.string.me_notebook_review), onBack)
            KikoScrollColumn(Modifier.weight(1f)) {
                KikoErrorText(error?.text())
                val s = session ?: return@KikoScrollColumn
                val item = s.current
                if (item == null) {
                    if (s.items.isNotEmpty() || error == null) ReviewSummary(s, onBack)
                    return@KikoScrollColumn
                }
                Text(
                    stringResource(Res.string.review_progress, s.answers.size + 1, s.items.size),
                    style = Kiko.type.label,
                    color = Kiko.colors.soft,
                )
                KikoProgressBar(s.answers.size.toFloat() / s.items.size)
                when (item) {
                    is ReviewItem.Word -> WordReviewCard(item.entry) { answer(item, it) }
                    is ReviewItem.Kept -> KeptReviewCard(item.message) { answer(item, it) }
                }
            }
        }
    }
}

/** Combien je savais, et ce qui reviendra vite, avec la réponse sous les yeux. */
@Composable
private fun ReviewSummary(session: ReviewSession, onBack: () -> Unit) {
    val c = Kiko.colors
    if (session.items.isEmpty()) {
        MascotLine(KikoMascotMood.Yay, stringResource(Res.string.notebook_done))
    } else {
        Text(stringResource(Res.string.review_finished), style = Kiko.type.title, color = c.ink)
        MascotLine(
            KikoMascotMood.Yay,
            stringResource(Res.string.review_score, session.known, session.items.size),
        )
    }
    if (session.missed.isNotEmpty()) {
        KikoSectionLabel(stringResource(Res.string.review_again))
        session.missed.forEach { item ->
            Column {
                when (item) {
                    is ReviewItem.Word -> {
                        Text(item.entry.term, style = Kiko.type.bodyStrong, color = c.ink)
                        item.entry.meaning?.let { Text(it, style = Kiko.type.caption, color = c.mid) }
                    }
                    is ReviewItem.Kept ->
                        Text("« ${item.message.text} »", style = Kiko.type.bodyStrong, color = c.ink)
                }
            }
        }
    }
    KikoButton(stringResource(Res.string.onb_finish), onBack, Modifier.fillMaxWidth())
}

/** Un mot à retrouver : on touche la carte pour voir le sens, puis « Je savais » ou « À revoir ». */
@Composable
internal fun WordReviewCard(card: NotebookEntry, onAnswer: (known: Boolean) -> Unit) {
    val c = Kiko.colors
    var revealed by remember(card.id) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(c.sunLight)
            .clickable(role = Role.Button) { revealed = true }
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            card.term,
            style = Kiko.type.display.copy(fontSize = 30.sp),
            color = c.ink,
            textAlign = TextAlign.Center,
        )
        if (revealed) {
            card.meaning?.let { Text(it, style = Kiko.type.body, color = c.mid, textAlign = TextAlign.Center) }
            card.example?.let {
                Text("« $it »", style = Kiko.type.caption, color = c.mid, textAlign = TextAlign.Center)
            }
            card.sourceName?.let {
                Text(stringResource(Res.string.notebook_from, it), style = Kiko.type.micro, color = c.mid)
            }
        } else {
            Text(stringResource(Res.string.notebook_reveal), style = Kiko.type.captionStrong, color = c.primaryDark)
        }
    }
    if (revealed) KnownButtons(onAnswer)
}

/** « À revoir » et « Je savais », côte à côte. */
@Composable
internal fun KnownButtons(onAnswer: (known: Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false, true).forEach { known ->
            KikoButton(
                stringResource(if (known) Res.string.notebook_known else Res.string.notebook_unknown),
                { onAnswer(known) },
                Modifier.weight(1f),
                style = if (known) KikoButtonStyle.Primary else KikoButtonStyle.White,
            )
        }
    }
}
