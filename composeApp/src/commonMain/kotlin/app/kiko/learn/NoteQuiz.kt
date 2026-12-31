package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.drills_next
import app.kiko.resources.drills_progress
import app.kiko.resources.drills_right
import app.kiko.resources.drills_wrong
import app.kiko.resources.note_quiz_ask
import app.kiko.resources.note_quiz_finish
import app.kiko.resources.note_quiz_retry
import app.kiko.resources.note_quiz_title
import app.kiko.ui.components.KikoButton
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Les questions en bas d'une note. Une réponse fausse revient à la fin : on ne rate pas, on recommence. */
@Composable
internal fun NoteQuiz(questions: List<NoteQuestion>, onDone: () -> Unit) {
    val c = Kiko.colors
    var left by remember(questions) { mutableStateOf(questions) }
    var picked by remember(questions) { mutableStateOf<Int?>(null) }
    val q = left.firstOrNull() ?: return
    val right = picked == q.answer
    Column(
        Modifier.fillMaxWidth().background(c.sunLight, RoundedCornerShape(26.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(Res.string.note_quiz_title),
            style = Kiko.type.titleSmall,
            color = c.ink,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(Res.string.drills_progress, questions.size - left.distinct().size + 1, questions.size),
            style = Kiko.type.captionStrong,
            color = c.mid,
        )
        Text(stringResource(Res.string.note_quiz_ask, q.clue), style = Kiko.type.body, color = c.ink)
        q.choices.forEachIndexed { i, choice ->
            val outcome =
                when {
                    picked == null -> null
                    i == q.answer -> true
                    i == picked -> false
                    else -> null
                }
            AnswerChoice(choice, outcome, enabled = picked == null) { picked = i }
        }
        if (picked != null) {
            Text(
                if (right) {
                    stringResource(Res.string.drills_right)
                } else {
                    stringResource(Res.string.drills_wrong, q.choices[q.answer]) + " " +
                        stringResource(Res.string.note_quiz_retry)
                },
                style = Kiko.type.bodyStrong,
                color = if (right) c.okInk else c.ink,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            val last = right && left.size == 1
            KikoButton(
                stringResource(if (last) Res.string.note_quiz_finish else Res.string.drills_next),
                {
                    left = if (right) left.drop(1) else left.drop(1) + q
                    picked = null
                    if (left.isEmpty()) onDone()
                },
                Modifier.fillMaxWidth(),
            )
        }
    }
}
