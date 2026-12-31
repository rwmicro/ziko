package app.kiko.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.data.CallFeeling
import app.kiko.data.CallSummary
import app.kiko.data.FeedbackService
import app.kiko.data.ProfileService
import app.kiko.data.WeekView
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.call_end_corrections
import app.kiko.resources.call_end_important
import app.kiko.resources.call_end_in_notebook
import app.kiko.resources.call_end_minutes_with
import app.kiko.resources.call_end_next
import app.kiko.resources.call_end_next_detail
import app.kiko.resources.call_end_propose
import app.kiko.resources.call_end_split
import app.kiko.resources.call_end_title
import app.kiko.resources.call_end_words
import app.kiko.resources.call_rate_bad
import app.kiko.resources.call_rate_detail
import app.kiko.resources.call_rate_good
import app.kiko.resources.call_rate_ok
import app.kiko.resources.call_rate_thanks
import app.kiko.resources.call_rate_title
import app.kiko.resources.call_review_placeholder
import app.kiko.resources.call_review_sent
import app.kiko.resources.call_review_title
import app.kiko.resources.common_continue
import app.kiko.resources.common_send
import app.kiko.resources.reward_days
import app.kiko.resources.reward_leave_review
import app.kiko.resources.reward_minutes
import app.kiko.resources.reward_split
import app.kiko.resources.reward_title
import app.kiko.resources.reward_words
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoWeekStreak
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Le résumé juste après l'appel (maquette 21) : temps de parole, mots notés, erreurs importantes,
 * le prochain rendez-vous. « Continuer » mène à la fête à deux (maquette 22).
 */
@Suppress("CyclomaticComplexMethod") // résumé, fête et avis se suivent dans le même écran
@Composable
internal fun CallEndScreen(
    profile: ProfileService,
    callId: String,
    learning: String,
    native: String,
    onClose: () -> Unit,
    onProposeCall: (conversationId: String) -> Unit,
    feedback: FeedbackService,
) {
    val c = Kiko.colors
    var summary by remember(callId) { mutableStateOf<CallSummary?>(null) }
    var week by remember { mutableStateOf<WeekView?>(null) }
    var error by remember(callId) { mutableStateOf<UiText?>(null) }
    var reward by remember { mutableStateOf(false) }
    var reviewing by remember { mutableStateOf(false) }
    LaunchedEffect(callId) {
        summary = guarded({ error = it }) { profile.callSummary(callId) }
        week = guarded({}) { profile.week() }
    }
    val s = summary
    KikoFullScreen {
        when {
            s != null && reviewing -> ReviewScreen(profile, s.partnerId, s.partnerName, onDone = onClose)
            s != null && reward ->
                RewardScreen(
                    s,
                    week,
                    learning,
                    native,
                    onContinue = onClose,
                    onReview = if (s.reviewed) null else ({ reviewing = true }),
                )
            else ->
                Column(Modifier.fillMaxSize()) {
                    KikoBackHeader(stringResource(Res.string.call_end_title), onClose, close = true)
                    KikoScrollColumn(Modifier.weight(1f)) {
                        error?.let { KikoErrorText(it.text()) }
                        if (s != null) {
                            val minutes = (s.seconds + 59) / 60
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .background(
                                        c.primaryLight,
                                        RoundedCornerShape(24.dp),
                                    ).padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    stringResource(Res.string.call_end_minutes_with, minutes, s.partnerName),
                                    style = Kiko.type.title,
                                    color = c.ink,
                                )
                                Text(
                                    stringResource(
                                        Res.string.call_end_split,
                                        minutes - minutes / 2,
                                        languageName(learning),
                                        minutes / 2,
                                        languageName(native),
                                    ),
                                    style = Kiko.type.caption,
                                    color = c.mid,
                                )
                            }
                            CallRating(feedback, callId, s.partnerName)
                            if (s.words.isNotEmpty()) {
                                KikoSectionLabel(stringResource(Res.string.call_end_words, s.words.size))
                                KikoCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                                    s.words.forEachIndexed { i, w ->
                                        if (i > 0) HorizontalDivider(color = c.hair)
                                        Row(
                                            Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(w.term, style = Kiko.type.bodyStrong, color = c.ink)
                                                w.meaning?.let { Text(it, style = Kiko.type.caption, color = c.mid) }
                                            }
                                            KikoTag(
                                                stringResource(Res.string.call_end_in_notebook),
                                                style = KikoTagStyle.Ok,
                                            )
                                        }
                                    }
                                }
                            }
                            if (s.corrections.isNotEmpty()) {
                                KikoSectionLabel(
                                    stringResource(Res.string.call_end_corrections, s.partnerName, s.corrections.size),
                                )
                                KikoCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                                    s.corrections.forEachIndexed { i, fix ->
                                        if (i > 0) HorizontalDivider(color = c.hair)
                                        Row(
                                            Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                buildAnnotatedString {
                                                    withStyle(
                                                        SpanStyle(
                                                            textDecoration = TextDecoration.LineThrough,
                                                            color = c.mid,
                                                        ),
                                                    ) {
                                                        append(fix.original)
                                                    }
                                                    append(" → ")
                                                    withStyle(SpanStyle(color = c.okInk)) { append(fix.corrected) }
                                                },
                                                style = Kiko.type.body,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (fix.important) {
                                                KikoTag(
                                                    stringResource(Res.string.call_end_important),
                                                    style = KikoTagStyle.Sun,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            KikoCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            stringResource(Res.string.call_end_next),
                                            style = Kiko.type.bodyStrong,
                                            color = c.ink,
                                        )
                                        Text(
                                            stringResource(Res.string.call_end_next_detail, s.partnerName),
                                            style = Kiko.type.caption,
                                            color = c.mid,
                                        )
                                    }
                                    KikoButton(
                                        stringResource(Res.string.call_end_propose),
                                        { onProposeCall(s.conversationId) },
                                        style = KikoButtonStyle.White,
                                        size = app.kiko.ui.components.KikoButtonSize.Small,
                                        keepCase = true,
                                    )
                                }
                            }
                            KikoButton(
                                stringResource(Res.string.common_continue),
                                { reward = true },
                                Modifier.fillMaxWidth(),
                            )
                            if (!s.reviewed) {
                                KikoButton(
                                    stringResource(Res.string.reward_leave_review, s.partnerName),
                                    { reviewing = true },
                                    Modifier.fillMaxWidth(),
                                    style = KikoButtonStyle.White,
                                )
                            }
                        }
                    }
                }
        }
    }
}

/** Une question, un toucher : la qualité des appels, que l'autre ne voit pas. */
@Composable
private fun CallRating(feedback: FeedbackService, callId: String, partnerName: String) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var sent by rememberSaveable(callId) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    KikoCard(Modifier.fillMaxWidth()) {
        if (sent) {
            Text(stringResource(Res.string.call_rate_thanks), style = Kiko.type.bodyStrong, color = c.ink)
            return@KikoCard
        }
        Text(stringResource(Res.string.call_rate_title), style = Kiko.type.bodyStrong, color = c.ink)
        Text(stringResource(Res.string.call_rate_detail, partnerName), style = Kiko.type.caption, color = c.mid)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                CallFeeling.Good to Res.string.call_rate_good,
                CallFeeling.Ok to Res.string.call_rate_ok,
                CallFeeling.Bad to Res.string.call_rate_bad,
            ).forEach { (feeling, label) ->
                KikoButton(
                    stringResource(label),
                    {
                        busy = true
                        error = null
                        scope.launch {
                            if (guarded({ error = it }) { feedback.rateCall(callId, feeling) } != null) sent = true
                            busy = false
                        }
                    },
                    Modifier.weight(1f),
                    style = KikoButtonStyle.White,
                    size = app.kiko.ui.components.KikoButtonSize.Small,
                    enabled = !busy,
                    keepCase = true,
                )
            }
        }
        error?.let { KikoErrorText(it.text(), Modifier.padding(top = 8.dp)) }
    }
}

/** La fête à deux (maquette 22) : Lézo au milieu, et ce que vous avez vraiment fait. */
@Composable
private fun RewardScreen(
    s: CallSummary,
    week: WeekView?,
    learning: String,
    native: String,
    onContinue: () -> Unit,
    onReview: (() -> Unit)?,
) {
    val c = Kiko.colors
    val minutes = (s.seconds + 59) / 60
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.weight(1f))
        KikoMascot(size = 140.dp, mood = KikoMascotMood.Jump)
        Text(
            stringResource(Res.string.reward_title, s.partnerName),
            style = Kiko.type.title,
            color = c.ink,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(
                Res.string.reward_split,
                minutes - minutes / 2,
                languageName(learning),
                minutes / 2,
                languageName(native),
            ),
            style = Kiko.type.body,
            color = c.mid,
            textAlign = TextAlign.Center,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat(minutes, stringResource(Res.string.reward_minutes))
            Stat(s.words.size, stringResource(Res.string.reward_words))
            Stat(s.streak, stringResource(Res.string.reward_days))
        }
        week?.let { KikoWeekStreak(doneDays = it.activeDays, today = it.today) }
        Spacer(Modifier.weight(1f))
        KikoButton(stringResource(Res.string.common_continue), onContinue, Modifier.fillMaxWidth())
        onReview?.let { KikoLinkButton(stringResource(Res.string.reward_leave_review, s.partnerName), it) }
    }
}

@Composable
private fun Stat(
    value: Int,
    label: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = Kiko.type.display.copy(fontSize = 34.sp), color = Kiko.colors.primaryDark)
        Text(label, style = Kiko.type.caption, color = Kiko.colors.mid)
    }
}

/** Laisser un avis à un·e partenaire : une note de 1 à 5 et quelques mots. */
@Composable
internal fun ReviewScreen(
    profile: ProfileService,
    partnerId: String,
    partnerName: String,
    onDone: () -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var rating by remember { mutableStateOf(5) }
    var body by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    Column(Modifier.fillMaxSize()) {
        KikoBackHeader(stringResource(Res.string.call_review_title, partnerName), onDone, close = true)
        KikoScrollColumn(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                repeat(MAX_STARS) { i ->
                    val star = i + 1
                    Box(
                        Modifier.size(52.dp).clickable(role = Role.Button) { rating = star },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (star <=
                                rating
                            ) {
                                "★"
                            } else {
                                "☆"
                            },
                            fontSize = 36.sp,
                            color = if (star <= rating) c.sun else c.hair,
                        )
                    }
                }
            }
            KikoTextField(
                body,
                { body = it.take(MAX_REVIEW) },
                placeholder = stringResource(Res.string.call_review_placeholder, partnerName),
                singleLine = false,
            )
            error?.let { KikoErrorText(it.text()) }
            if (sent) Text(stringResource(Res.string.call_review_sent), style = Kiko.type.bodyStrong, color = c.ok)
            Spacer(Modifier.height(4.dp))
            KikoButton(
                stringResource(if (sent) Res.string.common_continue else Res.string.common_send),
                {
                    if (sent) {
                        onDone()
                    } else {
                        busy = true
                        scope.launch {
                            val ok =
                                guarded(
                                    { error = it },
                                ) { profile.leaveReview(partnerId, rating, body.trim().ifEmpty { null }) }
                            busy = false
                            if (ok != null) sent = true
                        }
                    }
                },
                Modifier.fillMaxWidth(),
                enabled = !busy,
            )
        }
    }
}

private fun languageName(code: String): String = Languages.byCode(code)?.inSentence() ?: code

private const val MAX_STARS = 5
private const val MAX_REVIEW = 500
