package app.kiko.challenges

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import app.kiko.ui.components.KikoColumns
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoQuestionOfDay
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoReadingWidth
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoTwoColumnsMax
import app.kiko.ui.components.KikoTwoColumnsWidth
import app.kiko.ui.components.guarded
import app.kiko.feed.DailyQuestions
import app.kiko.ui.components.kikoCentered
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
    /** La langue apprise : la question du jour est posée dans cette langue. */
    learningLanguage: String,
    /** Répondre à la question du jour : ouvre une publication avec la question. */
    onAnswerQuestion: (String) -> Unit,
) {
    val c = Kiko.colors
    val question = remember(learningLanguage) { DailyQuestions.of(learningLanguage) }
    var duo by remember { mutableStateOf<DuoView?>(null) }
    var error by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(refreshKey) { duo = guarded({ error = it }) { profile.duo() } ?: duo }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.paper).safeDrawingPadding()) {
        val main = duo?.main
        // Sans série en cours, il n'y a de quoi remplir qu'une colonne.
        val wide = maxWidth >= KikoTwoColumnsWidth && main != null
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .kikoCentered(if (wide) KikoTwoColumnsMax else KikoReadingWidth)
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                stringResource(Res.string.challenges_title),
                style = Kiko.type.title.copy(fontSize = 34.sp, lineHeight = 38.sp),
                color = c.ink,
            )
            question?.let { q -> KikoQuestionOfDay(q, onAnswer = { onAnswerQuestion(q) }) }
            error?.let { KikoErrorText(it.text()) }
            val d = duo
            if (d != null && main == null) {
                KikoEmptyState(
                    stringResource(Res.string.challenges_empty_title),
                    stringResource(Res.string.challenges_empty_message),
                    action = stringResource(Res.string.challenges_empty_action),
                    onAction = onFindPartners,
                    mood = KikoMascotMood.Sleep,
                )
            }
            if (d != null && main != null) {
                // Côte à côte : ma série et les autres à gauche, la quête de la semaine à droite.
                KikoColumns(
                    wide,
                    18.dp,
                    start = {
                        StreakCard(firstName, main) { onOpenConversation(main.conversationId) }
                        if (wide) OtherStreaks(d.others, onOpenConversation)
                    },
                    end = {
                        Quest(d, main.partnerName)
                        if (!wide) OtherStreaks(d.others, onOpenConversation)
                    },
                )
            }
        }
    }
}

@Composable
private fun OtherStreaks(others: List<DuoStreak>, onOpenConversation: (String) -> Unit) {
    if (others.isEmpty()) return
    KikoSectionLabel(stringResource(Res.string.challenges_others))
    Column {
        others.forEachIndexed { i, s ->
            if (i > 0) HorizontalDivider(color = Kiko.colors.hair)
            OtherStreak(s) { onOpenConversation(s.conversationId) }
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
    val shape = RoundedCornerShape(26.dp)
    // Maquette 30 : la carte rouge en relief, un halo clair en haut à droite, la flamme en soleil.
    Box(
        Modifier
            .fillMaxWidth()
            .background(c.primaryEdge, shape)
            .padding(bottom = 5.dp)
            .clip(shape)
            .background(c.primaryFill)
            .drawBehind {
                drawCircle(
                    Color.White.copy(alpha = 0.12f),
                    radius = 85.dp.toPx(),
                    center = Offset(size.width - 45.dp.toPx(), 55.dp.toPx()),
                )
            }
            .clickable(role = Role.Button, onClick = onOpen),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KikoAvatarPair(firstName, s.partnerName, size = 50.dp)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.challenges_streak), style = Kiko.type.name, color = Color.White)
                    Text(
                        stringResource(Res.string.challenges_streak_with, s.partnerName),
                        style = Kiko.type.caption,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(KikoIcons.Flame, null, tint = c.sun, modifier = Modifier.size(24.dp))
                    Text(s.days.toString(), style = Kiko.type.display.copy(fontSize = 34.sp), color = c.sun)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(
                    stringResource(if (s.meToday) Res.string.challenges_me_done else Res.string.challenges_me_todo),
                    s.meToday,
                    Modifier.weight(1f),
                )
                Chip(
                    stringResource(
                        if (s.partnerToday) Res.string.challenges_partner_done
                        else Res.string.challenges_partner_waiting,
                        s.partnerName,
                    ),
                    s.partnerToday,
                    Modifier.weight(1f),
                )
            }
        }
    }
}

/** Fait : blanc plein, texte vert. En attente : blanc voilé sur le rouge. */
@Composable
private fun Chip(
    text: String,
    done: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = Kiko.colors
    Text(
        text,
        style = Kiko.type.captionStrong,
        color = if (done) c.okInk else Color.White,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .background(
                    if (done) Color.White else Color.White.copy(alpha = 0.2f),
                    RoundedCornerShape(14.dp),
                ).padding(horizontal = 10.dp, vertical = 11.dp),
    )
}

/** La quête de la semaine : trois étapes qui se débloquent l'une après l'autre. */
@Composable
private fun Quest(
    d: DuoView,
    partner: String,
) {
    val messagesDone = d.messages >= DuoView.GOAL_MESSAGES
    val correctionsDone = d.corrections >= DuoView.GOAL_CORRECTIONS
    val callDone = d.callSeconds >= DuoView.GOAL_CALL_SECONDS
    KikoSectionLabel(stringResource(Res.string.challenges_quest))
    // Maquette 30 : pas de carte, trois pastilles reliées par un trait ; l'étape en cours a sa barre.
    Column {
        QuestRow(
            1,
            stringResource(Res.string.challenges_messages, DuoView.GOAL_MESSAGES),
            if (messagesDone) stringResource(Res.string.challenges_done) else null,
            done = messagesDone,
            current = !messagesDone,
            progress = d.messages to DuoView.GOAL_MESSAGES,
        )
        QuestRow(
            2,
            stringResource(Res.string.challenges_corrections, DuoView.GOAL_CORRECTIONS),
            if (correctionsDone) stringResource(Res.string.challenges_done) else null,
            done = correctionsDone,
            current = messagesDone && !correctionsDone,
            progress = d.corrections to DuoView.GOAL_CORRECTIONS,
        )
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
            last = true,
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
    progress: Pair<Int, Int>? = null,
    last: Boolean = false,
) {
    val c = Kiko.colors
    val (bg, fg) =
        when {
            done -> c.ok to Color.White
            current -> c.sun to c.sunInk
            else -> c.hair to c.mid
        }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(36.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) {
                if (done) {
                    Icon(KikoIcons.Check, null, tint = fg, modifier = Modifier.size(17.dp))
                } else {
                    Text("$n", style = Kiko.type.bodyStrong, color = fg)
                }
            }
            if (!last) Box(Modifier.width(4.dp).weight(1f).background(if (done) c.ok else c.hair))
        }
        Column(Modifier.weight(1f).padding(top = 6.dp, bottom = if (last) 4.dp else 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = Kiko.type.bodyStrong, color = c.ink, modifier = Modifier.weight(1f))
                if (current && progress != null) {
                    Text(
                        "${progress.first.coerceAtMost(progress.second)}/${progress.second}",
                        style = Kiko.type.captionStrong,
                        color = c.sunInk,
                    )
                }
            }
            if (detail != null) Text(detail, style = Kiko.type.micro, color = c.mid)
            if (current && progress != null) {
                val fraction = progress.first.toFloat() / progress.second
                Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(10.dp).background(c.hair, CircleShape)) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction.coerceIn(0f, 1f))
                            .height(10.dp)
                            .background(c.sunEdge, CircleShape),
                    )
                }
            }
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
                color = c.mid,
            )
        }
        Icon(KikoIcons.Flame, null, tint = c.apricot, modifier = Modifier.size(18.dp))
        Text(s.days.toString(), style = Kiko.type.name, color = c.apricot)
    }
}
