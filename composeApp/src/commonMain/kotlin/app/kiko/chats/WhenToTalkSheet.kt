@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.GoldenSlotService
import app.kiko.i18n.DateWords
import app.kiko.resources.Res
import app.kiko.resources.call_no_slot
import app.kiko.resources.call_now
import app.kiko.resources.common_back
import app.kiko.resources.golden_loading
import app.kiko.resources.when_to_talk_footer
import app.kiko.resources.when_to_talk_my_avail
import app.kiko.resources.when_to_talk_title
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCircleButton
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.theme.Kiko
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

/**
 * Écran « Quand parler ? » (inspiré de la maquette dédiée) :
 * - Fuseaux des deux partenaires en direct + accès « Mes dispos »
 * - Bandeau des 7 jours + frise horaire Toi / Partenaire avec double axe
 * - Carte « Créneau doré » avec sélecteur 15 / 30 / 45 min et raison IA
 * - Autres créneaux dorés sélectionnables en un appui.
 */
@Composable
internal fun WhenToTalkSheet(
    name: String,
    now: Instant,
    mine: TimeZone,
    theirs: TimeZone,
    onSend: (Instant, Int) -> Unit,
    onCancel: () -> Unit,
    onCallNow: (() -> Unit)? = null,
    partnerId: String? = null,
    uiLanguage: String = "fr",
    goldenService: GoldenSlotService? = null,
    onEditAvailability: (() -> Unit)? = null,
) {
    val times = TalkTimes(name, now, mine, theirs)
    KikoBackHandler(onBack = onCancel)
    val suggestions = rememberTalkSuggestions(goldenService, partnerId, uiLanguage)
    val slots = remember(suggestions.result, now.epochSeconds / 60) { times.slots(suggestions) }
    var selectedIndex by remember(slots) { mutableIntStateOf(0) }
    val active = slots.getOrNull(selectedIndex)
    val today = now.toLocalDateTime(mine).date
    var selectedDay by remember(active?.id, today) { mutableStateOf(active?.let(times::dayOf) ?: today) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Kiko.colors.paper)
            .safeDrawingPadding()
            .kikoCentered()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TalkHeader(onCancel, onEditAvailability)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onCallNow != null) {
                KikoButton(
                    stringResource(Res.string.call_now),
                    onCallNow,
                    Modifier.fillMaxWidth(),
                    style = KikoButtonStyle.Sun,
                    size = KikoButtonSize.Small,
                    icon = KikoIcons.Phone,
                )
            }
            TwoClocks(times)
            WeekStrip(today, selectedDay, slotDays = slots.map(times::dayOf).toSet()) { day ->
                selectedDay = day
                val index = slots.indexOfFirst { times.dayOf(it) == day }
                if (index >= 0) selectedIndex = index
            }
            TimelineCard(
                times = times,
                day = selectedDay,
                myAvailabilities = suggestions.myAvailabilities,
                daySlots = slots.filter { times.dayOf(it) == selectedDay },
            )
            TalkProposal(
                times,
                suggestions,
                active,
                others = slots.filterIndexed { index, _ -> index != selectedIndex },
                onSelect = { slot ->
                    selectedIndex = slots.indexOf(slot)
                    selectedDay = times.dayOf(slot)
                },
                onSend = onSend,
            )
        }
    }
}

/** Retour, le titre, et « Mes dispos ». */
@Composable
private fun TalkHeader(onCancel: () -> Unit, onEditAvailability: (() -> Unit)?) {
    val c = Kiko.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KikoCircleButton(
            icon = KikoIcons.Back,
            contentDescription = stringResource(Res.string.common_back),
            onClick = onCancel,
        )
        Text(
            stringResource(Res.string.when_to_talk_title),
            style = Kiko.type.title,
            color = c.ink,
            modifier = Modifier.weight(1f),
        )
        if (onEditAvailability != null) {
            Text(
                stringResource(Res.string.when_to_talk_my_avail),
                style = Kiko.type.captionStrong,
                color = c.ink,
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .border(1.dp, c.hair, RoundedCornerShape(18.dp))
                    .clickable(onClick = onEditAvailability)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

/** L'heure chez moi et chez l'autre. */
@Composable
private fun TwoClocks(times: TalkTimes) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TimezoneCard(
            initial = "M",
            badgeColor = TerracottaYou,
            subtitle = times.mine.shortCity(),
            time = times.here(times.now),
            modifier = Modifier.weight(1f),
        )
        TimezoneCard(
            initial = times.partnerName.firstOrNull()?.uppercaseChar()?.toString() ?: "P",
            badgeColor = GoldDot,
            subtitle = "${times.theirs.shortCity()} · ${times.offsetLabel()}",
            time = times.there(times.now),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TimezoneCard(
    initial: String,
    badgeColor: Color,
    subtitle: String,
    time: String,
    modifier: Modifier = Modifier,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.hair, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier.size(30.dp).clip(CircleShape).background(badgeColor),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                initial,
                style = Kiko.type.captionStrong,
                color = Color.White,
            )
        }
        Column {
            Text(
                subtitle,
                style = Kiko.type.caption.copy(fontSize = 10.sp),
                color = c.mid,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                time,
                style = Kiko.type.title.copy(fontSize = 18.sp),
                color = c.ink,
            )
        }
    }
}

/** Les sept jours à venir ; un point doré quand un créneau y tombe. */
@Composable
private fun WeekStrip(today: LocalDate, selected: LocalDate, slotDays: Set<LocalDate>, onSelect: (LocalDate) -> Unit) {
    val days = remember(today) { (0 until 7).map { today + DatePeriod(days = it) } }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        days.forEach { day ->
            DayCell(day, day == selected, day in slotDays, Modifier.weight(1f)) { onSelect(day) }
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    selected: Boolean,
    hasSlot: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) c.ink else c.surface)
            .border(1.dp, if (selected) c.ink else c.hair, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            DateWords.current().shortDay(day.dayOfWeek).uppercase(),
            style = Kiko.type.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = if (selected) c.paper.copy(alpha = 0.75f) else c.mid,
        )
        Text(
            day.day.toString(),
            style = Kiko.type.bodyStrong,
            color = if (selected) c.paper else c.ink,
        )
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (hasSlot) GoldDot else Color.Transparent),
        )
    }
}

/** Le créneau [active] à proposer et les [others] ; sinon l'attente, un conseil, ou rien en commun. */
@Composable
private fun TalkProposal(
    times: TalkTimes,
    suggestions: TalkSuggestions,
    active: DisplaySlot?,
    others: List<DisplaySlot>,
    onSelect: (DisplaySlot) -> Unit,
    onSend: (Instant, Int) -> Unit,
) {
    val c = Kiko.colors
    var duration by remember(active?.id) { mutableIntStateOf(active?.defaultDuration ?: 30) }
    val advice = suggestions.advice
    when {
        suggestions.loading -> KikoMascotNote(stringResource(Res.string.golden_loading))
        advice != null -> KikoMascotNote(advice)
        active == null -> Text(stringResource(Res.string.call_no_slot), style = Kiko.type.caption, color = c.mid)
        else -> {
            GoldenHeroCard(
                slot = active,
                times = times,
                selectedDuration = duration,
                onSelectDuration = { duration = it },
                onPropose = { onSend(active.start, duration) },
            )
            OtherSlots(others, times, onSelect)
            Text(
                stringResource(Res.string.when_to_talk_footer, times.partnerName),
                style = Kiko.type.caption,
                color = c.mid,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
            )
        }
    }
}

private fun TimeZone.shortCity(): String =
    id.substringAfterLast('/').replace('_', ' ').uppercase()

private fun TalkTimes.offsetLabel(): String {
    return when {
        offsetHours > 0 -> "+$offsetHours H"
        offsetHours < 0 -> "$offsetHours H"
        else -> "0 H"
    }
}
