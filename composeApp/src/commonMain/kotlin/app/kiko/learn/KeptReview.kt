package app.kiko.learn

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kiko.data.KeptReview
import app.kiko.resources.Res
import app.kiko.resources.kept_open_chat
import app.kiko.resources.kept_practice
import app.kiko.resources.kept_review_all
import app.kiko.resources.kept_review_ask
import app.kiko.resources.kept_review_by
import app.kiko.resources.kept_review_count
import app.kiko.resources.kept_review_empty
import app.kiko.resources.kept_review_mine
import app.kiko.resources.kept_review_no_translation
import app.kiko.resources.kept_review_show
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Mes messages gardés : relire, retrouver la discussion, ou les revoir un par un. */
@Composable
internal fun KeptPage(notebook: NotebookState, onOpenConversation: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var queue by remember { mutableStateOf<List<KeptReview>>(emptyList()) }
    KikoBackHandler(enabled = queue.isNotEmpty()) { queue = emptyList() }
    val kept = notebook.kept ?: return
    val card = queue.firstOrNull()
    when {
        kept.isEmpty() -> MascotLine(KikoMascotMood.Sleep, stringResource(Res.string.kept_review_empty))
        card != null -> {
            Text(
                stringResource(Res.string.kept_review_count, queue.size),
                style = Kiko.type.captionStrong,
                color = Kiko.colors.mid,
            )
            KeptReviewCard(card) { known ->
                queue = queue.drop(1)
                scope.launch { notebook.answer(card, known) }
            }
        }
        else -> KeptList(kept, { queue = it }, onOpenConversation)
    }
}

@Composable
private fun KeptList(
    kept: List<KeptReview>,
    onPractice: (List<KeptReview>) -> Unit,
    onOpenConversation: (String) -> Unit,
) {
    var opened by remember { mutableStateOf<String?>(null) }
    val due = kept.filter { it.due }
    KikoButton(
        if (due.isEmpty()) {
            stringResource(Res.string.kept_review_all)
        } else {
            pluralStringResource(Res.plurals.kept_practice, due.size, due.size)
        },
        { onPractice(due.ifEmpty { kept }) },
        Modifier.fillMaxWidth(),
        style = if (due.isEmpty()) KikoButtonStyle.White else KikoButtonStyle.Primary,
    )
    Column {
        kept.forEachIndexed { i, message ->
            if (i > 0) HorizontalDivider(color = Kiko.colors.hair)
            KeptRow(
                message,
                open = opened == message.id,
                onToggle = { opened = message.id.takeIf { opened != it } },
                onOpenConversation,
            )
        }
    }
}

@Composable
private fun KeptRow(
    message: KeptReview,
    open: Boolean,
    onToggle: () -> Unit,
    onOpenConversation: (String) -> Unit,
) {
    val c = Kiko.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .animateContentSize()
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(writtenBy(message), style = Kiko.type.micro, color = c.mid)
        Text("« ${message.text} »", style = Kiko.type.bodyStrong, color = c.ink)
        if (open) {
            MessageMeaning(message)
        } else {
            Text(stringResource(Res.string.kept_review_show), style = Kiko.type.captionStrong, color = c.primaryDark)
        }
        message.conversationId?.takeIf { open }?.let { id ->
            KikoButton(
                stringResource(Res.string.kept_open_chat),
                { onOpenConversation(id) },
                Modifier.padding(top = 8.dp),
                style = KikoButtonStyle.White,
                size = KikoButtonSize.Small,
                keepCase = true,
            )
        }
    }
}

@Composable
private fun writtenBy(message: KeptReview): String =
    if (message.mine) {
        stringResource(Res.string.kept_review_mine)
    } else {
        stringResource(Res.string.kept_review_by, message.author)
    }

/** Un message gardé à retrouver, puis « Je savais » ou « À revoir ». */
@Composable
internal fun KeptReviewCard(item: KeptReview, onAnswer: (known: Boolean) -> Unit) {
    val c = Kiko.colors
    AnswerCard(item.id, stringResource(Res.string.kept_review_show), backs = null, onAnswer) { revealed ->
        Text(writtenBy(item), style = Kiko.type.micro, color = c.mid)
        Text("« ${item.text} »", style = Kiko.type.name, color = c.ink)
        if (revealed) {
            MessageMeaning(item)
        } else {
            Text(stringResource(Res.string.kept_review_ask), style = Kiko.type.caption, color = c.mid)
        }
    }
}

/** La traduction dans la langue de l'app ; sans traducteur, ou déjà dans cette langue, on le dit. */
@Composable
private fun MessageMeaning(message: KeptReview) {
    val text =
        when (val suggestion = rememberSuggestion(message.text, message.language)) {
            Suggestion.Searching -> "…"
            Suggestion.None -> stringResource(Res.string.kept_review_no_translation)
            is Suggestion.Found -> suggestion.text
        }
    Text(text, style = Kiko.type.body, color = Kiko.colors.mid)
}
