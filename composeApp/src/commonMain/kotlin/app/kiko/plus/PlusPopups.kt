package app.kiko.plus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.notifications.remainingLabel
import app.kiko.resources.Res
import app.kiko.resources.common_later
import app.kiko.resources.common_one_moment
import app.kiko.resources.limit_body
import app.kiko.resources.limit_next_in
import app.kiko.resources.limit_requests_free
import app.kiko.resources.limit_title
import app.kiko.resources.limit_wait
import app.kiko.resources.plus_try_days
import app.kiko.resources.streak_danger_body
import app.kiko.resources.streak_danger_title
import app.kiko.resources.streak_plus_freezes
import app.kiko.resources.streak_use_freeze
import app.kiko.resources.streak_with
import app.kiko.resources.streak_write_to
import app.kiko.resources.travel_already_there
import app.kiko.resources.travel_arrival
import app.kiko.resources.travel_destination
import app.kiko.resources.travel_destination_lower
import app.kiko.resources.travel_destination_placeholder
import app.kiko.resources.travel_enable
import app.kiko.resources.travel_in_1_month
import app.kiko.resources.travel_in_1_week
import app.kiko.resources.travel_in_2_weeks
import app.kiko.resources.travel_in_3_weeks
import app.kiko.resources.travel_note
import app.kiko.resources.travel_partners_in
import app.kiko.resources.travel_stop
import app.kiko.resources.travel_title
import app.kiko.resources.travel_unlock
import app.kiko.resources.travel_update
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.theme.Kiko
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Les pop-ups crème des maquettes 11 à 13 : elles arrivent au moment où la limite se fait sentir,
 * jamais au lancement. Une mascotte, une phrase, un bouton soleil, et toujours une sortie.
 */
@Composable
private fun PlusSheet(
    mood: KikoMascotMood,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Kiko.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(c.paper, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .border(1.dp, c.hair, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KikoMascot(size = 96.dp, mood = mood)
        content()
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text,
        style = Kiko.type.title,
        color = Kiko.colors.ink,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SheetBody(text: String) {
    Text(
        text,
        style = Kiko.type.body,
        color = Kiko.colors.mid,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Petite pastille « PLUS » dorée, dans un titre ou devant une phrase. */
@Composable
internal fun PlusBadge(modifier: Modifier = Modifier) {
    Box(modifier.background(PlusColors.gold, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(
            "PLUS",
            style = Kiko.type.label.copy(fontWeight = FontWeight.Black, fontSize = 12.sp),
            color = PlusColors.ink,
        )
    }
}

/** « dans 9 h 19 » jusqu'à la prochaine fois qu'il sera [hour] heures. */
fun untilHour(
    now: LocalDateTime,
    hour: Int,
): String {
    val minutesNow = now.hour * 60 + now.minute
    var left = hour * 60 - minutesNow
    if (left <= 0) left += 24 * 60
    return remainingLabel(left)
}

/** Maquette 11 · Limite de saluts : la mascotte dort, les saluts reviennent demain à 8:00. */
@Composable
internal fun GreetingLimitSheet(
    nextIn: String,
    pendingRequests: Int,
    trialDays: Int,
    onTry: () -> Unit,
    onWait: () -> Unit,
) {
    PlusSheet(KikoMascotMood.Sleep) {
        SheetTitle(stringResource(Res.string.limit_title, PlusLimits.FreeGreetingsPerDay))
        SheetBody(stringResource(Res.string.limit_body, PlusLimits.GreetingsResetHour))
        Box(
            Modifier.background(Kiko.colors.tint, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(
                stringResource(Res.string.limit_next_in, nextIn),
                style = Kiko.type.captionStrong,
                color = Kiko.colors.mid,
            )
        }
        KikoButton(
            stringResource(Res.string.plus_try_days, trialDays),
            onTry,
            Modifier.fillMaxWidth().padding(top = 6.dp),
            style = KikoButtonStyle.Sun,
        )
        KikoLinkButton(stringResource(Res.string.limit_wait), onWait)
        if (pendingRequests > 0) {
            Text(
                pluralStringResource(Res.plurals.limit_requests_free, pendingRequests, pendingRequests),
                style = Kiko.type.micro,
                color = Kiko.colors.soft,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Maquette 12 · Série en danger, le soir : écrire, ou utiliser un gel. */
@Composable
internal fun StreakDangerSheet(
    partner: String,
    days: Int,
    clock: String,
    freezesLeft: Int,
    plus: Boolean,
    onWrite: () -> Unit,
    onFreeze: () -> Unit,
    busy: Boolean = false,
    error: String? = null,
) {
    PlusSheet(KikoMascotMood.Worried) {
        SheetTitle(stringResource(Res.string.streak_danger_title, partner))
        SheetBody(stringResource(Res.string.streak_danger_body, clock, days))
        KikoButton(
            stringResource(Res.string.streak_write_to, partner),
            onWrite,
            Modifier.fillMaxWidth().padding(top = 6.dp),
        )
        KikoButton(
            if (busy) stringResource(
                Res.string.common_one_moment,
            ) else pluralStringResource(Res.plurals.streak_use_freeze, freezesLeft, freezesLeft),
            onFreeze,
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
            enabled = freezesLeft > 0 && !busy,
        )
        if (error != null) SheetError(error)
        if (!plus) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(Res.string.streak_with), style = Kiko.type.micro, color = Kiko.colors.soft)
                PlusBadge()
                Text(
                    stringResource(Res.string.streak_plus_freezes, PlusLimits.PlusStreakFreezesPerMonth),
                    style = Kiko.type.micro,
                    color = Kiko.colors.soft,
                )
            }
        }
    }
}

@Composable
private fun SheetError(text: String) {
    Text(text, style = Kiko.type.caption, color = Kiko.colors.error, textAlign = TextAlign.Center)
}

/** Quand on arrive : dans une, deux ou trois semaines, un mois, ou déjà sur place. */
internal enum class TravelWhen(
    val label: StringResource,
    val days: Int,
) {
    OneWeek(Res.string.travel_in_1_week, 7),
    TwoWeeks(Res.string.travel_in_2_weeks, 14),
    ThreeWeeks(Res.string.travel_in_3_weeks, 21),
    OneMonth(Res.string.travel_in_1_month, 30),
    Now(Res.string.travel_already_there, 0),
}

/** Maquette 13 · Mode voyage : ton profil s'affiche dans la ville où tu pars. */
@Composable
internal fun TravelModeSheet(
    destination: String,
    onDestination: (String) -> Unit,
    arrival: TravelWhen,
    onArrival: (TravelWhen) -> Unit,
    partners: Int?,
    plus: Boolean,
    active: Boolean,
    busy: Boolean,
    error: String?,
    onUnlock: () -> Unit,
    onStop: () -> Unit,
    onLater: () -> Unit,
) {
    val city = destination.trim()
    PlusSheet(KikoMascotMood.Hello) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.travel_title), style = Kiko.type.title, color = Kiko.colors.ink)
            PlusBadge()
        }
        KikoTextField(
            destination,
            { onDestination(it.take(TRAVEL_CITY_MAX)) },
            Modifier.fillMaxWidth(),
            label = stringResource(Res.string.travel_destination),
            placeholder = stringResource(Res.string.travel_destination_placeholder),
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(Res.string.travel_arrival), style = Kiko.type.captionStrong, color = Kiko.colors.mid)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TravelWhen.entries.forEach { w ->
                    KikoChip(stringResource(w.label), selected = w == arrival, onClick = { onArrival(w) })
                }
            }
        }
        if (city.isNotEmpty() && partners != null) {
            Text(
                pluralStringResource(Res.plurals.travel_partners_in, partners, partners, city),
                style = Kiko.type.bodyStrong,
                color = Kiko.colors.ok,
            )
        }
        KikoButton(
            when {
                busy -> stringResource(Res.string.common_one_moment)
                !plus -> stringResource(Res.string.travel_unlock)
                active -> stringResource(Res.string.travel_update)
                else -> stringResource(Res.string.travel_enable)
            },
            onUnlock,
            Modifier.fillMaxWidth().padding(top = 6.dp),
            style = KikoButtonStyle.Sun,
            enabled = city.isNotEmpty() && !busy,
        )
        if (error != null) SheetError(error)
        if (active) {
            KikoLinkButton(stringResource(Res.string.travel_stop), onStop)
        } else {
            KikoLinkButton(stringResource(Res.string.common_later), onLater)
        }
        Text(
            stringResource(
                Res.string.travel_note,
                city.ifEmpty { stringResource(Res.string.travel_destination_lower) },
            ),
            style = Kiko.type.micro,
            color = Kiko.colors.soft,
            textAlign = TextAlign.Center,
        )
    }
}

private const val TRAVEL_CITY_MAX = 80
