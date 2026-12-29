package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.chats.changedRanges
import app.kiko.data.LearnService
import app.kiko.data.ReceivedCorrection
import app.kiko.data.WordSource
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.corrections_added
import app.kiko.resources.corrections_by
import app.kiko.resources.corrections_done
import app.kiko.resources.corrections_empty
import app.kiko.resources.corrections_how
import app.kiko.resources.corrections_next
import app.kiko.resources.corrections_restart
import app.kiko.resources.corrections_reveal
import app.kiko.resources.corrections_review_count
import app.kiko.resources.corrections_try
import app.kiko.resources.corrections_you_wrote
import app.kiko.resources.drills_again
import app.kiko.resources.drills_empty
import app.kiko.resources.drills_fill
import app.kiko.resources.drills_find
import app.kiko.resources.drills_next
import app.kiko.resources.drills_progress
import app.kiko.resources.drills_right
import app.kiko.resources.drills_score
import app.kiko.resources.drills_wrong
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCorrectionCard
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Réviser ses corrections : la phrase que j'avais écrite, je tente ma version, puis la
 * correction reçue s'affiche, changements surlignés. Une phrase utile va au carnet.
 */
@Suppress("ReturnCount") // un écran par état : chargement, vide, fini, correction à revoir
@Composable
internal fun CorrectionsReview(learn: LearnService) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf<List<ReceivedCorrection>?>(null) }
    var index by remember { mutableStateOf(0) }
    var attempt by remember { mutableStateOf("") }
    var revealed by remember { mutableStateOf(false) }
    val saved = remember { mutableStateMapOf<String, Boolean>() }
    var error by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(Unit) { all = guarded({ error = it }) { learn.myCorrections() } ?: emptyList() }

    error?.let { KikoErrorText(it.text()) }
    val list = all ?: return
    if (list.isEmpty()) {
        MascotLine(KikoMascotMood.Sleep, stringResource(Res.string.corrections_empty))
        return
    }
    val item = list.getOrNull(index)
    if (item == null) {
        MascotLine(KikoMascotMood.Yay, stringResource(Res.string.corrections_done))
        KikoButton(stringResource(Res.string.corrections_restart), { index = 0 }, style = KikoButtonStyle.White)
        return
    }
    Text(
        stringResource(Res.string.corrections_review_count, index + 1, list.size),
        style = Kiko.type.label,
        color = c.soft,
    )
    Column(
        Modifier.fillMaxWidth().background(c.sunLight, RoundedCornerShape(26.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(Res.string.corrections_you_wrote), style = Kiko.type.micro, color = c.mid)
        Text("« ${item.original} »", style = Kiko.type.bodyStrong, color = c.ink)
        Text(stringResource(Res.string.corrections_how), style = Kiko.type.caption, color = c.mid)
    }
    if (!revealed) {
        KikoTextField(
            attempt,
            { attempt = it.take(MAX_ATTEMPT) },
            placeholder = stringResource(Res.string.corrections_try),
            singleLine = false,
        )
        KikoButton(stringResource(Res.string.corrections_reveal), { revealed = true }, Modifier.fillMaxWidth())
    } else {
        if (attempt.isNotBlank()) {
            val right = sameText(attempt, item.corrected)
            Text("→ ${attempt.trim()}", style = Kiko.type.body, color = if (right) c.ok else c.mid)
        }
        val isSaved = saved[item.id] == true
        KikoCorrectionCard(
            author = item.author,
            original = item.original,
            corrected = item.corrected,
            changes = changedRanges(item.original, item.corrected),
            explanation = item.note,
            title = stringResource(Res.string.corrections_by, item.author),
            alignEnd = false,
            footer = if (isSaved) stringResource(Res.string.corrections_added) else null,
            onSave =
                if (isSaved) {
                    null
                } else {
                    {
                        saved[item.id] = true
                        scope.launch {
                            val ok =
                                guarded({ error = it }) {
                                    learn.addWord(
                                        item.corrected.take(MAX_TERM),
                                        item.language,
                                        item.note?.take(MAX_MEANING),
                                        example = item.original.take(MAX_EXAMPLE),
                                        source = WordSource.Correction,
                                        sourceName = item.author,
                                    )
                                }
                            if (ok == null) saved.remove(item.id)
                        }
                    }
                },
        )
        KikoButton(
            stringResource(Res.string.corrections_next),
            {
                index++
                attempt = ""
                revealed = false
            },
            Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Les exercices du carnet : dix questions (retrouver le mot, compléter la phrase). Chaque
 * réponse compte comme une révision : juste, le mot monte d'une boîte ; faux, il revient vite.
 */
@Suppress("ReturnCount", "CyclomaticComplexMethod") // chargement, vide, score, question et réponse
@Composable
internal fun DrillsPanel(learn: LearnService) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var round by remember { mutableStateOf(0) }
    var drills by remember { mutableStateOf<List<DrillQuestion>?>(null) }
    var index by remember { mutableStateOf(0) }
    var picked by remember { mutableStateOf<Int?>(null) }
    var score by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(round) {
        drills = buildDrills(guarded({ error = it }) { learn.notebook() } ?: emptyList())
        index = 0
        picked = null
        score = 0
    }

    error?.let { KikoErrorText(it.text()) }
    val list = drills ?: return
    if (list.isEmpty()) {
        MascotLine(KikoMascotMood.Sleep, stringResource(Res.string.drills_empty))
        return
    }
    val q = list.getOrNull(index)
    if (q == null) {
        MascotLine(
            if (score * 2 >= list.size) KikoMascotMood.Yay else KikoMascotMood.Sleep,
            stringResource(Res.string.drills_score, score, list.size),
        )
        KikoButton(stringResource(Res.string.drills_again), { round++ }, Modifier.fillMaxWidth())
        return
    }
    Text(stringResource(Res.string.drills_progress, index + 1, list.size), style = Kiko.type.label, color = c.soft)
    Column(
        Modifier.fillMaxWidth().background(c.sunLight, RoundedCornerShape(26.dp)).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(if (q.kind == DrillKind.FillBlank) Res.string.drills_fill else Res.string.drills_find),
            style = Kiko.type.caption,
            color = c.mid,
        )
        Text(
            q.prompt,
            style = if (q.kind == DrillKind.FindWord) Kiko.type.display.copy(fontSize = 26.sp) else Kiko.type.name,
            color = c.ink,
            textAlign = TextAlign.Center,
        )
        q.hint?.let { Text("($it)", style = Kiko.type.caption, color = c.mid, textAlign = TextAlign.Center) }
    }
    q.choices.forEachIndexed { i, choice ->
        val answered = picked != null
        val color =
            when {
                answered && i == q.answer -> c.ok
                answered && i == picked -> c.error
                else -> c.hair
            }
        Text(
            choice,
            style = Kiko.type.bodyStrong,
            color = c.ink,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .background(c.surface, RoundedCornerShape(16.dp))
                    .border(2.dp, color, RoundedCornerShape(16.dp))
                    .clickable(enabled = !answered, role = Role.Button) {
                        picked = i
                        val right = i == q.answer
                        if (right) score++
                        scope.launch { guarded({ error = it }) { learn.reviewWord(q.entryId, right) } }
                    }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
        )
    }
    picked?.let { p ->
        Text(
            if (p == q.answer) {
                stringResource(Res.string.drills_right)
            } else {
                stringResource(Res.string.drills_wrong, q.choices[q.answer])
            },
            style = Kiko.type.bodyStrong,
            color = if (p == q.answer) c.ok else c.error,
        )
        KikoButton(
            stringResource(Res.string.drills_next),
            {
                index++
                picked = null
            },
            Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun MascotLine(mood: KikoMascotMood, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KikoMascot(size = 56.dp, mood = mood)
        Text(text, style = Kiko.type.body, color = Kiko.colors.mid, modifier = Modifier.weight(1f))
    }
}

private const val MAX_ATTEMPT = 500
private const val MAX_TERM = 200
private const val MAX_MEANING = 300
private const val MAX_EXAMPLE = 500
