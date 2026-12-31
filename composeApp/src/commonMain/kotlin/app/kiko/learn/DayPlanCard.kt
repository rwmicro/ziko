package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.PathStep
import app.kiko.data.StepKind
import app.kiko.resources.Res
import app.kiko.resources.me_notebook_review
import app.kiko.resources.me_notebook_words
import app.kiko.resources.notebook_today_kept
import app.kiko.resources.notebook_today_nothing
import app.kiko.resources.path_open
import app.kiko.resources.path_read
import app.kiko.resources.plan_and
import app.kiko.resources.plan_call
import app.kiko.resources.plan_call_name
import app.kiko.resources.plan_find
import app.kiko.resources.plan_find_action
import app.kiko.resources.plan_find_detail
import app.kiko.resources.plan_finished
import app.kiko.resources.plan_first_word
import app.kiko.resources.plan_first_word_detail
import app.kiko.resources.plan_mission
import app.kiko.resources.plan_next_card
import app.kiko.resources.plan_path_finished
import app.kiko.resources.plan_read
import app.kiko.resources.plan_review
import app.kiko.resources.plan_step_detail
import app.kiko.resources.plan_step_done
import app.kiko.resources.plan_step_next
import app.kiko.resources.plan_streak
import app.kiko.resources.plan_title
import app.kiko.resources.plan_write
import app.kiko.resources.plan_write_action
import app.kiko.resources.plan_write_simple
import app.kiko.resources.plan_write_streak
import app.kiko.resources.plan_write_word
import app.kiko.resources.plan_written
import app.kiko.resources.word_note
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoStepDisc
import app.kiko.ui.components.KikoStepState
import app.kiko.ui.components.relief
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Le titre d'une partie du Carnet. */
@Composable
internal fun NotebookHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = Kiko.type.titleSmall.copy(fontSize = 21.sp, lineHeight = 25.sp),
        color = Kiko.colors.ink,
        modifier = modifier.semantics { heading() },
    )
}

/**
 * « Aujourd'hui » : les étapes du jour, dans l'ordre. La première à faire porte le bouton, les autres
 * s'ouvrent au toucher. [steps] null : la journée se charge ; vide : on ne sait rien, donc pas de carte.
 */
@Composable
internal fun DayPlanCard(steps: List<DayStep>?, onOpen: (DayStep) -> Unit) {
    if (steps?.isEmpty() == true) return
    val c = Kiko.colors
    val edge = c.sunEdge.copy(alpha = 0.45f)
    val finished = steps != null && steps.all { it.done }
    Column(
        Modifier
            .fillMaxWidth()
            .relief(RoundedCornerShape(24.dp), c.sunLight, edge, KikoDepth.large, borderColor = edge)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NotebookHeading(
                stringResource(if (finished) Res.string.plan_finished else Res.string.plan_title),
                Modifier.weight(1f),
            )
            if (finished) KikoMascot(size = 56.dp, mood = KikoMascotMood.Yay)
        }
        if (steps == null) {
            repeat(PLACEHOLDERS) { PlaceholderRow(edge) }
        } else {
            val current = steps.indexOfFirst { !it.done }
            Column {
                steps.forEachIndexed { i, step ->
                    val state =
                        when {
                            step.done -> KikoStepState.Done
                            i == current -> KikoStepState.Current
                            else -> KikoStepState.Todo
                        }
                    PlanRow(i + 1, step, state, line = edge.takeIf { i < steps.lastIndex }, edge) { onOpen(step) }
                }
            }
        }
    }
}

private const val PLACEHOLDERS = 3

@Composable
private fun PlaceholderRow(edge: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(36.dp).background(edge, CircleShape))
        Box(Modifier.width(180.dp).height(14.dp).background(edge, CircleShape))
    }
}

/** [line] : le trait vers l'étape suivante ; null pour la dernière. */
@Composable
private fun PlanRow(
    number: Int,
    step: DayStep,
    state: KikoStepState,
    line: Color?,
    edge: Color,
    onOpen: () -> Unit,
) {
    val c = Kiko.colors
    val text = step.text()
    val current = state == KikoStepState.Current
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onOpen),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            KikoStepDisc(number, state, outline = edge)
            if (line != null) {
                val color = if (state == KikoStepState.Done) c.ok else line
                Box(Modifier.width(4.dp).weight(1f).background(color))
            }
        }
        Column(
            Modifier.weight(1f).padding(top = 6.dp, bottom = if (line == null) 2.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text.title,
                style = if (current) Kiko.type.name else Kiko.type.bodyStrong,
                color = if (step.done) c.mid else c.ink,
            )
            text.detail?.let { Text(it, style = Kiko.type.caption, color = c.mid) }
            if (current) {
                KikoButton(
                    text.action,
                    onOpen,
                    Modifier.padding(top = 10.dp),
                    size = KikoButtonSize.Small,
                    keepCase = true,
                )
            }
        }
        if (!current) {
            Icon(KikoIcons.Chevron, null, tint = c.mid, modifier = Modifier.padding(top = 9.dp).size(18.dp))
        }
    }
}

private class StepText(val title: String, val detail: String?, val action: String)

@Composable
private fun DayStep.text(): StepText =
    when (this) {
        is DayStep.Review -> reviewText(this)
        is DayStep.Advance -> advanceText(this)
        is DayStep.Write -> writeText(this)
        DayStep.FindPartner ->
            StepText(
                stringResource(Res.string.plan_find),
                stringResource(Res.string.plan_find_detail),
                stringResource(Res.string.plan_find_action),
            )
        DayStep.FirstWord ->
            StepText(
                stringResource(Res.string.plan_first_word),
                stringResource(Res.string.plan_first_word_detail),
                stringResource(Res.string.word_note),
            )
    }

@Composable
private fun reviewText(step: DayStep.Review): StepText {
    val action = stringResource(Res.string.me_notebook_review)
    if (step.done) {
        val back = step.next?.let { comeback(it, Clock.System.now(), TimeZone.currentSystemDefault()).label() }
        return StepText(
            stringResource(Res.string.notebook_today_nothing),
            back?.let { stringResource(Res.string.plan_next_card, it) },
            action,
        )
    }
    val words = step.words.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.me_notebook_words, it, it) }
    val kept = step.messages.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.notebook_today_kept, it, it) }
    return StepText(
        pluralStringResource(Res.plurals.plan_review, step.due, step.due),
        if (words != null && kept != null) stringResource(Res.string.plan_and, words, kept) else words ?: kept,
        action,
    )
}

@Composable
private fun advanceText(step: DayStep.Advance): StepText {
    val path = step.path
    val next = path.current
    val action = stringResource(if (next?.kind == StepKind.Note) Res.string.path_read else Res.string.path_open)
    return when {
        next == null -> StepText(stringResource(Res.string.plan_path_finished, path.level), null, action)
        step.done ->
            StepText(
                stringResource(Res.string.plan_step_done),
                stringResource(Res.string.plan_step_next, next.name()),
                action,
            )
        else -> {
            val position = (path.done + 1).coerceAtMost(path.total)
            StepText(
                next.invitation(),
                stringResource(Res.string.plan_step_detail, next.minutes, position, path.total, path.nextLevel),
                action,
            )
        }
    }
}

@Composable
private fun PathStep.name(): String =
    if (kind == StepKind.CallTest) stringResource(Res.string.plan_call_name) else title.orEmpty()

@Composable
private fun PathStep.invitation(): String =
    when (kind) {
        StepKind.Note -> stringResource(Res.string.plan_read, title.orEmpty())
        StepKind.Mission -> stringResource(Res.string.plan_mission, title.orEmpty())
        StepKind.CallTest -> stringResource(Res.string.plan_call)
    }

@Composable
private fun writeText(step: DayStep.Write): StepText {
    val name = step.partner.partnerName
    val days = step.partner.days
    val action = stringResource(Res.string.plan_write_action)
    if (step.done) {
        val streak = if (days > 0) pluralStringResource(Res.plurals.plan_streak, days, days) else null
        return StepText(stringResource(Res.string.plan_written, name), streak, action)
    }
    val detail =
        when {
            step.word != null -> stringResource(Res.string.plan_write_word, step.word)
            days > 0 -> pluralStringResource(Res.plurals.plan_write_streak, days, days)
            else -> stringResource(Res.string.plan_write_simple)
        }
    return StepText(stringResource(Res.string.plan_write, name), detail, action)
}
