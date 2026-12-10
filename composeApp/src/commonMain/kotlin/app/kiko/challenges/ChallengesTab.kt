package app.kiko.challenges

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.DuoStreak
import app.kiko.data.DuoView
import app.kiko.data.ProfileService
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.challenges_call
import app.kiko.resources.challenges_call_locked
import app.kiko.resources.challenges_corrections
import app.kiko.resources.challenges_done
import app.kiko.resources.challenges_empty_action
import app.kiko.resources.challenges_empty_message
import app.kiko.resources.challenges_empty_title
import app.kiko.resources.challenges_me_done
import app.kiko.resources.challenges_me_todo
import app.kiko.resources.challenges_messages
import app.kiko.resources.challenges_other_done
import app.kiko.resources.challenges_other_waiting
import app.kiko.resources.challenges_others
import app.kiko.resources.challenges_partner_done
import app.kiko.resources.challenges_partner_waiting
import app.kiko.resources.challenges_quest
import app.kiko.resources.challenges_streak
import app.kiko.resources.challenges_streak_with
import app.kiko.resources.challenges_title
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoAvatarPair
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoReadingWidth
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/**
 * Défis à deux (maquette 30) : deux mécaniques seulement, la série à deux et la quête de la
 * semaine à finir ensemble. Pas de ligue, pas de points.
 */
@Composable
internal fun ChallengesTab(
    profile: ProfileService,
    firstName: String,
    /** Change quand on revient sur l'onglet : les compteurs se rechargent. */
    refreshKey: Any,
    bottomPadding: Dp,
    onOpenConversation: (String) -> Unit,
    onFindPartners: () -> Unit,
) {
    val c = Kiko.colors
    var duo by remember { mutableStateOf<DuoView?>(null) }
    var error by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(refreshKey) { duo = guarded({ error = it }) { profile.duo() } ?: duo }

    Box(
        Modifier
            .fillMaxSize()
            .background(c.paper)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = KikoReadingWidth)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                stringResource(Res.string.challenges_title),
                style = Kiko.type.title.copy(fontSize = 34.sp, lineHeight = 38.sp),
                color = c.ink,
            )
            error?.let { KikoErrorText(it.text()) }
            val d = duo
            val main = d?.main
            if (d != null && main == null) {
                KikoMascot(Modifier.align(Alignment.CenterHorizontally), size = 120.dp, mood = KikoMascotMood.Sleep)
                KikoEmptyState(
                    stringResource(Res.string.challenges_empty_title),
                    stringResource(Res.string.challenges_empty_message),
                    action = stringResource(Res.string.challenges_empty_action),
                    onAction = onFindPartners,
                )
            }
            if (d != null && main != null) {
                StreakCard(firstName, main) { onOpenConversation(main.conversationId) }
                Quest(d, main.partnerName)
                if (d.others.isNotEmpty()) {
                    KikoSectionLabel(stringResource(Res.string.challenges_others))
                    Column {
                        d.others.forEachIndexed { i, s ->
                            if (i > 0) HorizontalDivider(color = c.hair)
                            OtherStreak(s) { onOpenConversation(s.conversationId) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakCard(
    firstName: String,
    s: DuoStreak,
    onOpen: () -> Unit,
) {
    val c = Kiko.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(c.sunLight, RoundedCornerShape(26.dp))
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            KikoAvatarPair(firstName, s.partnerName, size = 48.dp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.challenges_streak), style = Kiko.type.label, color = c.sunInk)
                Text(
                    stringResource(Res.string.challenges_streak_with, s.partnerName),
                    style = Kiko.type.name,
                    color = c.ink,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(KikoIcons.Flame, null, tint = c.primary, modifier = Modifier.size(26.dp))
                Text(s.days.toString(), style = Kiko.type.display.copy(fontSize = 36.sp), color = c.ink)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(
                stringResource(if (s.meToday) Res.string.challenges_me_done else Res.string.challenges_me_todo),
                s.meToday,
            )
            Chip(
                stringResource(
                    if (s.partnerToday) Res.string.challenges_partner_done else Res.string.challenges_partner_waiting,
                    s.partnerName,
                ),
                s.partnerToday,
            )
        }
    }
}

@Composable
private fun Chip(
    text: String,
    done: Boolean,
) {
    val c = Kiko.colors
    Text(
        text,
        style = Kiko.type.captionStrong,
        color = if (done) c.okInk else c.mid,
        modifier =
            Modifier
                .background(
                    if (done) c.okLight else c.surface,
                    CircleShape,
                ).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

/** La quête de la semaine : trois étapes qui se débloquent l'une après l'autre. */
@Composable
private fun Quest(
    d: DuoView,
    partner: String,
) {
    val c = Kiko.colors
    val messagesDone = d.messages >= DuoView.GOAL_MESSAGES
    val correctionsDone = d.corrections >= DuoView.GOAL_CORRECTIONS
    val callDone = d.callSeconds >= DuoView.GOAL_CALL_SECONDS
    KikoSectionLabel(stringResource(Res.string.challenges_quest))
    KikoCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
        QuestRow(
            1,
            stringResource(Res.string.challenges_messages, DuoView.GOAL_MESSAGES),
            if (messagesDone) stringResource(Res.string.challenges_done) else "${d.messages}/${DuoView.GOAL_MESSAGES}",
            done = messagesDone,
            current = !messagesDone,
        )
        HorizontalDivider(color = c.hair)
        QuestRow(
            2,
            stringResource(Res.string.challenges_corrections, DuoView.GOAL_CORRECTIONS),
            "${d.corrections.coerceAtMost(DuoView.GOAL_CORRECTIONS)}/${DuoView.GOAL_CORRECTIONS}",
            done = correctionsDone,
            current = messagesDone && !correctionsDone,
        )
        HorizontalDivider(color = c.hair)
        QuestRow(
            3,
            stringResource(Res.string.challenges_call, DuoView.GOAL_CALL_SECONDS / 60, partner),
            if (callDone) {
                stringResource(Res.string.challenges_done)
            } else if (!correctionsDone) {
                stringResource(Res.string.challenges_call_locked)
            } else {
                null
            },
            done = callDone,
            current = messagesDone && correctionsDone && !callDone,
        )
    }
}

@Composable
private fun QuestRow(
    n: Int,
    title: String,
    detail: String?,
    done: Boolean,
    current: Boolean,
) {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val (bg, fg) =
            when {
                done -> c.ok to Color.White
                current -> c.sun to c.sunInk
                else -> c.hair to c.mid
            }
        Box(Modifier.size(32.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) {
            if (done) {
                Icon(
                    KikoIcons.Check,
                    null,
                    tint = fg,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Text("$n", style = Kiko.type.captionStrong, color = fg)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Kiko.type.bodyStrong, color = if (done) c.mid else c.ink)
            if (detail != null) Text(detail, style = Kiko.type.micro, color = c.mid)
        }
    }
}

@Composable
private fun OtherStreak(
    s: DuoStreak,
    onOpen: () -> Unit,
) {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KikoAvatar(s.partnerName, size = 42.dp)
        Column(Modifier.weight(1f)) {
            Text(s.partnerName, style = Kiko.type.bodyStrong, color = c.ink)
            Text(
                if (s.meToday) {
                    stringResource(Res.string.challenges_other_done)
                } else {
                    stringResource(Res.string.challenges_other_waiting)
                },
                style = Kiko.type.micro,
                color = if (s.meToday) c.ok else c.primary,
            )
        }
        Icon(KikoIcons.Flame, null, tint = c.primary, modifier = Modifier.size(18.dp))
        Text(s.days.toString(), style = Kiko.type.name, color = c.ink)
    }
}
