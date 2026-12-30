package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.data.LearnService
import app.kiko.data.MissionDetail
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
import app.kiko.ui.components.KikoProgressBar
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoStepDisc
import app.kiko.ui.components.KikoStepState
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
        val state =
            when {
                done -> KikoStepState.Done
                current -> KikoStepState.Current
                else -> KikoStepState.Todo
            }
        KikoStepDisc(step.position, state, size = 34.dp)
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
                                            tint = c.onOk,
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

private const val MAX_PARTNER_BUTTONS = 3
