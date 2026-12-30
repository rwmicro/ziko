package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.data.LearnService
import app.kiko.data.MissionDetail
import app.kiko.data.NotebookEntry
import app.kiko.data.PathPartner
import app.kiko.data.PathStep
import app.kiko.data.PathView
import app.kiko.data.StepKind
import app.kiko.data.StepStatus
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.mission_auto_tick
import app.kiko.resources.mission_continue_with
import app.kiko.resources.mission_expressions
import app.kiko.resources.mission_find_partner
import app.kiko.resources.mission_kicker
import app.kiko.resources.mission_start_with
import app.kiko.resources.mission_step
import app.kiko.resources.mission_validated
import app.kiko.resources.notebook_add
import app.kiko.resources.notebook_all
import app.kiko.resources.notebook_delete
import app.kiko.resources.notebook_done
import app.kiko.resources.notebook_empty
import app.kiko.resources.notebook_from
import app.kiko.resources.notebook_known
import app.kiko.resources.notebook_meaning
import app.kiko.resources.notebook_reveal
import app.kiko.resources.notebook_review_count
import app.kiko.resources.notebook_term
import app.kiko.resources.notebook_title
import app.kiko.resources.notebook_unknown
import app.kiko.resources.path_call_test
import app.kiko.resources.path_call_test_detail
import app.kiko.resources.path_done
import app.kiko.resources.path_empty
import app.kiko.resources.path_minutes
import app.kiko.resources.path_mission
import app.kiko.resources.path_note
import app.kiko.resources.path_open
import app.kiko.resources.path_read
import app.kiko.resources.path_started
import app.kiko.resources.path_step_of
import app.kiko.resources.path_title
import app.kiko.resources.path_toward
import app.kiko.resources.path_validated_by
import app.kiko.resources.practice_tab_corrections
import app.kiko.resources.practice_tab_drills
import app.kiko.resources.practice_tab_messages
import app.kiko.resources.practice_tab_words
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoProgressBar
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoTopTabs
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Le parcours (maquette 28) : A1, A2, B1… des notes à lire et des missions à faire en vraie
 * conversation ; un appel test avec un natif valide le passage au niveau suivant.
 */
@Suppress("CyclomaticComplexMethod") // niveaux, progression et étapes de la maquette
@Composable
internal fun PathScreen(
    learn: LearnService,
    language: String?,
    level: String?,
    onBack: () -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenMission: (String) -> Unit,
    onCallTest: () -> Unit,
) {
    val c = Kiko.colors
    var selected by remember { mutableStateOf(level) }
    var path by remember { mutableStateOf<PathView?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(selected) {
        error = null
        path = guarded({ error = it }) { learn.path(language, selected) }
        loaded = true
    }
    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            val p = path
            val name = (p?.language ?: language)?.let { Languages.byCode(it)?.inSentence() }.orEmpty()
            KikoBackHeader(stringResource(Res.string.path_title, name), onBack)
            KikoScrollColumn(Modifier.weight(1f)) {
                error?.let { KikoErrorText(it.text()) }
                if (loaded && p == null && error == null) {
                    KikoEmptyState(stringResource(Res.string.path_title, name), stringResource(Res.string.path_empty))
                }
                if (p != null) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        p.levels.forEach { l ->
                            val passed = p.currentLevel != null && l < p.currentLevel
                            KikoChip(if (passed) "$l ✓" else l, selected = l == p.level, onClick = { selected = l })
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().background(c.primaryLight, RoundedCornerShape(22.dp)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(Res.string.path_toward, p.nextLevel),
                                    style = Kiko.type.name,
                                    color = c.ink,
                                )
                                Text(
                                    stringResource(
                                        Res.string.path_step_of,
                                        (p.done + 1).coerceAtMost(p.total),
                                        p.total,
                                    ),
                                    style = Kiko.type.caption,
                                    color = c.mid,
                                )
                            }
                            Text(
                                "${(p.progress * 100).toInt()} %",
                                style = Kiko.type.title.copy(fontSize = 26.sp),
                                color = c.primaryDark,
                            )
                        }
                        KikoProgressBar(p.progress)
                    }
                    val current = p.current
                    Column {
                        p.steps.forEachIndexed { i, step ->
                            if (i > 0) HorizontalDivider(color = c.hair)
                            PathStepRow(
                                step = step,
                                current = step.id == current?.id,
                                nextLevel = p.nextLevel,
                                onOpen = {
                                    when (step.kind) {
                                        StepKind.Note -> step.noteId?.let(onOpenNote)
                                        StepKind.Mission -> step.missionId?.let(onOpenMission)
                                        StepKind.CallTest -> onCallTest()
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Suppress("CyclomaticComplexMethod") // trois sortes d'étapes, trois états chacune
@Composable
private fun PathStepRow(
    step: PathStep,
    current: Boolean,
    nextLevel: String,
    onOpen: () -> Unit,
) {
    val c = Kiko.colors
    val done = step.status == StepStatus.Done
    val title =
        when (step.kind) {
            StepKind.Note -> stringResource(Res.string.path_note, step.title.orEmpty())
            StepKind.Mission -> stringResource(Res.string.path_mission, step.title.orEmpty())
            StepKind.CallTest -> stringResource(Res.string.path_call_test)
        }
    val detail =
        when {
            done && step.validatedBy != null -> stringResource(Res.string.path_validated_by, step.validatedBy)
            done -> stringResource(Res.string.path_done, step.minutes)
            step.status == StepStatus.Started -> stringResource(Res.string.path_started)
            step.kind == StepKind.CallTest -> stringResource(Res.string.path_call_test_detail, nextLevel)
            else -> stringResource(Res.string.path_minutes, step.minutes)
        }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (current) c.sunLight else Color.Transparent)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val (bg, fg) =
            when {
                done -> c.ok to Color.White
                current -> c.sun to c.sunInk
                else -> c.hair to c.mid
            }
        Box(Modifier.size(34.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) {
            if (done) {
                Icon(KikoIcons.Check, null, tint = fg, modifier = Modifier.size(18.dp))
            } else {
                Text(step.position.toString(), style = Kiko.type.captionStrong, color = fg)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Kiko.type.bodyStrong, color = if (done) c.mid else c.ink)
            Text(detail, style = Kiko.type.micro, color = c.mid)
        }
        if (current) {
            KikoButton(
                stringResource(if (step.kind == StepKind.Note) Res.string.path_read else Res.string.path_open),
                onOpen,
                size = KikoButtonSize.Small,
                keepCase = true,
            )
        }
    }
}

/**
 * Une mission (maquette 29) : des expressions à placer dans une vraie conversation. Elles se
 * cochent toutes seules dans le chat ; le ou la partenaire valide à la fin.
 */
@Suppress("CyclomaticComplexMethod") // mission à commencer, en cours ou validée
@Composable
internal fun MissionScreen(
    learn: LearnService,
    missionId: String,
    partners: List<PathPartner>,
    onBack: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onFindPartner: () -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var mission by remember(missionId) { mutableStateOf<MissionDetail?>(null) }
    var error by remember(missionId) { mutableStateOf<UiText?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(missionId) { mission = guarded({ error = it }) { learn.mission(missionId) } }

    fun start(partner: PathPartner) {
        busy = true
        scope.launch {
            val ok = guarded({ error = it }) { learn.startMission(missionId, partner.id) }
            busy = false
            if (ok != null) onOpenConversation(partner.conversationId)
        }
    }

    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            val m = mission
            KikoBackHeader(
                if (m?.stepLevel != null && m.stepPosition != null) {
                    stringResource(Res.string.mission_step, m.stepLevel, m.stepPosition)
                } else {
                    null
                },
                onBack,
            )
            KikoScrollColumn(Modifier.weight(1f)) {
                error?.let { KikoErrorText(it.text()) }
                if (m != null) {
                    val found = m.attempt?.found.orEmpty()
                    Column(
                        Modifier.fillMaxWidth().background(c.sunLight, RoundedCornerShape(22.dp)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            stringResource(Res.string.mission_kicker).uppercase(),
                            style = Kiko.type.label,
                            color = c.sunInk,
                        )
                        Text(m.title, style = Kiko.type.title, color = c.ink)
                        Text(m.description, style = Kiko.type.caption, color = c.mid)
                    }
                    Text(
                        stringResource(
                            Res.string.mission_expressions,
                            m.expressions.size,
                            found.size,
                            m.expressions.size,
                        ),
                        style = Kiko.type.label,
                        color = c.soft,
                    )
                    KikoCard(
                        contentPadding =
                            androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 14.dp,
                                vertical = 6.dp,
                            ),
                    ) {
                        m.expressions.forEachIndexed { i, e ->
                            if (i > 0) HorizontalDivider(color = c.hair)
                            val ok = i in found
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    Modifier.size(26.dp).background(if (ok) c.ok else c.hair, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (ok) {
                                        Icon(
                                            KikoIcons.Check,
                                            null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(e.text, style = Kiko.type.bodyStrong, color = c.ink)
                                    Text(e.meaning, style = Kiko.type.caption, color = c.mid)
                                }
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KikoMascot(size = 48.dp)
                        Text(
                            stringResource(
                                Res.string.mission_auto_tick,
                                m.attempt?.partnerName ?: partners.firstOrNull()?.name.orEmpty(),
                            ),
                            style = Kiko.type.caption,
                            color = c.mid,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    val attempt = m.attempt
                    when {
                        attempt?.validated == true ->
                            Text(
                                stringResource(Res.string.mission_validated, attempt.partnerName),
                                style = Kiko.type.bodyStrong,
                                color = c.ok,
                            )
                        attempt != null ->
                            KikoButton(
                                stringResource(Res.string.mission_continue_with, attempt.partnerName),
                                { onOpenConversation(attempt.conversationId) },
                                Modifier.fillMaxWidth(),
                            )
                        else ->
                            partners.take(MAX_PARTNER_BUTTONS).forEachIndexed { i, partner ->
                                KikoButton(
                                    stringResource(Res.string.mission_start_with, partner.name),
                                    { start(partner) },
                                    Modifier.fillMaxWidth(),
                                    style = if (i == 0) KikoButtonStyle.Primary else KikoButtonStyle.White,
                                    enabled = !busy,
                                )
                            }
                    }
                    KikoButton(
                        stringResource(Res.string.mission_find_partner),
                        onFindPartner,
                        Modifier.fillMaxWidth(),
                        style = KikoButtonStyle.White,
                    )
                }
            }
        }
    }
}

/**
 * Le carnet : les mots à revoir passent un par un (je savais / à revoir, en révisions espacées),
 * puis la liste de tous les mots. On peut aussi en noter un à la main.
 */
@Suppress("CyclomaticComplexMethod") // révision, ajout et liste dans un même écran
@Composable
internal fun NotebookScreen(
    learn: LearnService,
    language: String,
    onBack: () -> Unit,
    startTab: Int = TAB_WORDS,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var words by remember { mutableStateOf<List<NotebookEntry>?>(null) }
    var queue by remember { mutableStateOf<List<NotebookEntry>>(emptyList()) }
    var revealed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    var term by remember { mutableStateOf("") }
    var meaning by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    var tab by remember { mutableStateOf(startTab) }
    LaunchedEffect(reload) {
        val all = guarded({ error = it }) { learn.notebook() } ?: emptyList()
        words = all
        if (reload == 0) queue = all.filter { it.due }
    }

    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(stringResource(Res.string.notebook_title), onBack)
            KikoScrollColumn(Modifier.weight(1f)) {
                // Mots, messages gardés, corrections, exercices : quatre façons de revoir.
                val tabs =
                    listOf(
                        stringResource(Res.string.practice_tab_words),
                        stringResource(Res.string.practice_tab_messages),
                        stringResource(Res.string.practice_tab_corrections),
                        stringResource(Res.string.practice_tab_drills),
                    )
                KikoTopTabs(tabs, tabs[tab], { tab = tabs.indexOf(it).coerceAtLeast(0) })
                when (tab) {
                    TAB_MESSAGES -> KeptMessagesReview(learn)
                    TAB_CORRECTIONS -> CorrectionsReview(learn)
                    TAB_DRILLS -> DrillsPanel(learn)
                    else -> {
                        error?.let { KikoErrorText(it.text()) }
                        val card = queue.firstOrNull()
                        if (card != null) {
                            Text(
                                stringResource(Res.string.notebook_review_count, queue.size),
                                style = Kiko.type.label,
                                color = c.soft,
                            )
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .background(c.sunLight, RoundedCornerShape(26.dp))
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
                                    card.meaning?.let {
                                        Text(
                                            it,
                                            style = Kiko.type.body,
                                            color = c.mid,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                    card.example?.let {
                                        Text(
                                            "« $it »",
                                            style = Kiko.type.caption,
                                            color = c.mid,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                    card.sourceName?.let {
                                        Text(
                                            stringResource(Res.string.notebook_from, it),
                                            style = Kiko.type.micro,
                                            color = c.soft,
                                        )
                                    }
                                } else {
                                    Text(
                                        stringResource(Res.string.notebook_reveal),
                                        style = Kiko.type.captionStrong,
                                        color = c.primary,
                                    )
                                }
                            }
                            if (revealed) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    listOf(false, true).forEach { known ->
                                        KikoButton(
                                            stringResource(
                                                if (known) Res.string.notebook_known else Res.string.notebook_unknown,
                                            ),
                                            {
                                                revealed = false
                                                queue = queue.drop(1)
                                                scope.launch {
                                                    guarded({ error = it }) { learn.reviewWord(card.id, known) }
                                                    reload++
                                                }
                                            },
                                            Modifier.weight(1f),
                                            style = if (known) KikoButtonStyle.Primary else KikoButtonStyle.White,
                                        )
                                    }
                                }
                            }
                        } else if (words != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                KikoMascot(
                                    size = 56.dp,
                                    mood = if (words.isNullOrEmpty()) KikoMascotMood.Sleep else KikoMascotMood.Yay,
                                )
                                Text(
                                    stringResource(
                                        if (words.isNullOrEmpty()) {
                                            Res.string.notebook_empty
                                        } else {
                                            Res.string.notebook_done
                                        },
                                    ),
                                    style = Kiko.type.body,
                                    color = c.mid,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        Text(stringResource(Res.string.notebook_add), style = Kiko.type.label, color = c.soft)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            KikoTextField(term, {
                                term = it.take(MAX_TERM)
                            }, Modifier.weight(1f), placeholder = stringResource(Res.string.notebook_term))
                            KikoTextField(
                                meaning,
                                { meaning = it.take(MAX_TERM) },
                                Modifier.weight(1f),
                                placeholder = stringResource(Res.string.notebook_meaning),
                            )
                        }
                        KikoButton(
                            stringResource(Res.string.notebook_add),
                            {
                                val t = term.trim()
                                val m = meaning.trim().ifEmpty { null }
                                term = ""
                                meaning = ""
                                scope.launch {
                                    guarded({ error = it }) { learn.addWord(t, language, m) }
                                    reload++
                                }
                            },
                            size = KikoButtonSize.Small,
                            style = KikoButtonStyle.White,
                            enabled = term.isNotBlank(),
                        )

                        val all = words.orEmpty()
                        if (all.isNotEmpty()) {
                            Text(
                                stringResource(Res.string.notebook_all, all.size),
                                style = Kiko.type.label,
                                color = c.soft,
                            )
                            Column {
                                all.forEachIndexed { i, w ->
                                    if (i > 0) HorizontalDivider(color = c.hair)
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(w.term, style = Kiko.type.bodyStrong, color = c.ink)
                                            w.meaning?.let { Text(it, style = Kiko.type.caption, color = c.mid) }
                                        }
                                        if (w.due) Box(Modifier.size(8.dp).background(c.sun, CircleShape))
                                        Spacer(Modifier.size(8.dp))
                                        Box(
                                            Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button) {
                                                words = words?.filterNot { it.id == w.id }
                                                queue = queue.filterNot { it.id == w.id }
                                                scope.launch { guarded({ error = it }) { learn.deleteWord(w.id) } }
                                            },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                KikoIcons.Trash,
                                                stringResource(Res.string.notebook_delete),
                                                tint = c.soft,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

private const val MAX_PARTNER_BUTTONS = 3
private const val MAX_TERM = 120

/** Les pages du carnet, dans l'ordre de ses onglets. */
internal const val TAB_WORDS = 0
internal const val TAB_MESSAGES = 1
internal const val TAB_CORRECTIONS = 2
internal const val TAB_DRILLS = 3
