@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.AvailabilityDay
import app.kiko.data.AvailabilityRange
import app.kiko.data.GoldenSlotResult
import app.kiko.data.GoldenSlotService
import app.kiko.data.timeStringToMinutes
import app.kiko.i18n.DateWords
import app.kiko.resources.Res
import app.kiko.resources.call_no_slot
import app.kiko.resources.call_now
import app.kiko.resources.common_back
import app.kiko.resources.golden_duration_badge
import app.kiko.resources.golden_loading
import app.kiko.resources.when_to_talk_at_partner
import app.kiko.resources.when_to_talk_axis_note
import app.kiko.resources.when_to_talk_footer
import app.kiko.resources.when_to_talk_golden_eyebrow
import app.kiko.resources.when_to_talk_here
import app.kiko.resources.when_to_talk_my_avail
import app.kiko.resources.when_to_talk_others
import app.kiko.resources.when_to_talk_propose
import app.kiko.resources.when_to_talk_title
import app.kiko.resources.when_to_talk_you
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.theme.Kiko
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

private val TealPartner = Color(0xFF1F8A8C)
private val TerracottaYou = Color(0xFFC94A29)
private val GoldSurfaceStart = Color(0xFFFFF8E1)
private val GoldSurfaceEnd = Color(0xFFFFF0C2)
private val GoldBorder = Color(0xFFE0B84C)
private val GoldDot = Color(0xFFD49A1A)
private val DurationOptions = listOf(15, 30, 45)

private data class DisplaySlot(
    val id: String,
    val start: Instant,
    val end: Instant,
    val maxMinutes: Int,
    val defaultDuration: Int,
    val reason: String?,
)

private fun DayOfWeek.toAvailabilityDay(): AvailabilityDay = when (this) {
    DayOfWeek.MONDAY -> AvailabilityDay.Lun
    DayOfWeek.TUESDAY -> AvailabilityDay.Mar
    DayOfWeek.WEDNESDAY -> AvailabilityDay.Mer
    DayOfWeek.THURSDAY -> AvailabilityDay.Jeu
    DayOfWeek.FRIDAY -> AvailabilityDay.Ven
    DayOfWeek.SATURDAY -> AvailabilityDay.Sam
    DayOfWeek.SUNDAY -> AvailabilityDay.Dim
}

private fun TimeZone.shortCity(): String =
    id.substringAfterLast('/').replace('_', ' ').uppercase()

private fun formatOffsetDiff(now: Instant, mine: TimeZone, theirs: TimeZone): String {
    val diffHours = (theirs.offsetAt(now).totalSeconds - mine.offsetAt(now).totalSeconds) / 3600.0
    val rounded = diffHours.roundToInt()
    return when {
        rounded > 0 -> "+$rounded H"
        rounded < 0 -> "$rounded H"
        else -> "0 H"
    }
}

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
    val c = Kiko.colors
    var goldenLoading by remember(partnerId) {
        mutableStateOf(goldenService != null && partnerId != null)
    }
    var goldenResult by remember(partnerId) { mutableStateOf<GoldenSlotResult?>(null) }
    var myAvailabilities by remember { mutableStateOf<List<AvailabilityRange>>(emptyList()) }

    LaunchedEffect(partnerId, goldenService, uiLanguage) {
        if (goldenService == null) return@LaunchedEffect
        myAvailabilities = runCatching { goldenService.myAvailabilities() }.getOrDefault(emptyList())
        if (partnerId != null) {
            goldenLoading = true
            goldenResult = runCatching {
                goldenService.suggestGoldenSlots(partnerId, uiLanguage)
            }.getOrNull()
            goldenLoading = false
        }
    }

    val displaySlots = remember(goldenResult, now.epochSeconds / 60) {
        val res = goldenResult
        if (res != null && res.choix.isNotEmpty()) {
            val byId = res.slots.associateBy { it.slotId }
            res.choix.mapNotNull { choice ->
                val raw = byId[choice.id] ?: return@mapNotNull null
                val s = runCatching { Instant.parse(raw.startsAt) }.getOrNull() ?: return@mapNotNull null
                val e = runCatching { Instant.parse(raw.endsAt) }.getOrNull() ?: return@mapNotNull null
                DisplaySlot(
                    id = choice.id,
                    start = s,
                    end = e,
                    maxMinutes = raw.durationMinutes,
                    defaultDuration = choice.dureeMin,
                    reason = choice.raison,
                )
            }
        } else if (res != null && res.choix.isEmpty() && res.conseil != null) {
            emptyList()
        } else {
            callSlots(now, mine, theirs, count = 4).mapIndexed { idx, at ->
                DisplaySlot(
                    id = "fallback_$idx",
                    start = at,
                    end = at + kotlin.time.Duration.parse("60m"),
                    maxMinutes = 60,
                    defaultDuration = 30,
                    reason = null,
                )
            }
        }
    }

    var selectedSlotIndex by remember(displaySlots) { mutableIntStateOf(0) }
    val activeSlot = displaySlots.getOrNull(selectedSlotIndex)
    var selectedDuration by remember(activeSlot?.id) {
        mutableIntStateOf(activeSlot?.defaultDuration ?: 30)
    }

    val today = now.toLocalDateTime(mine).date
    val days = remember(today) { (0 until 7).map { today + DatePeriod(days = it) } }
    var selectedDay by remember(activeSlot?.id, today) {
        mutableStateOf(activeSlot?.start?.toLocalDateTime(mine)?.date ?: today)
    }

    val emptyConseil = goldenResult?.takeIf { it.choix.isEmpty() }?.conseil
    val dateWords = DateWords.current()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.paper)
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // En-tête : < Quand parler ? · [Mes dispos]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    KikoIcons.Back,
                    contentDescription = stringResource(Res.string.common_back),
                    tint = c.ink,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                stringResource(Res.string.when_to_talk_title),
                style = Kiko.type.title,
                color = c.ink,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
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

            // Deux cartes de fuseaux horaires
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TimezoneCard(
                    initial = "M",
                    badgeColor = TerracottaYou,
                    subtitle = mine.shortCity(),
                    time = clockTime(now, mine),
                    modifier = Modifier.weight(1f),
                )
                TimezoneCard(
                    initial = name.firstOrNull()?.uppercaseChar()?.toString() ?: "P",
                    badgeColor = GoldDot,
                    subtitle = "${theirs.shortCity()} · ${formatOffsetDiff(now, mine, theirs)}",
                    time = clockTime(now, theirs),
                    modifier = Modifier.weight(1f),
                )
            }

            // Bandeau des 7 jours
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val slotDates = remember(displaySlots, mine) {
                    displaySlots.map { it.start.toLocalDateTime(mine).date }.toSet()
                }
                days.forEach { day ->
                    val isSelected = day == selectedDay
                    val hasSlot = day in slotDates
                    val shape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(if (isSelected) c.ink else c.surface)
                            .border(1.dp, if (isSelected) c.ink else c.hair, shape)
                            .clickable {
                                selectedDay = day
                                val idx = displaySlots.indexOfFirst {
                                    it.start.toLocalDateTime(mine).date == day
                                }
                                if (idx >= 0) selectedSlotIndex = idx
                            }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            dateWords.shortDay(day.dayOfWeek).uppercase(),
                            style = Kiko.type.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                            color = if (isSelected) c.paper.copy(alpha = 0.75f) else c.mid,
                        )
                        Text(
                            day.day.toString(),
                            style = Kiko.type.bodyStrong,
                            color = if (isSelected) c.paper else c.ink,
                        )
                        Box(
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (hasSlot) GoldDot else Color.Transparent),
                        )
                    }
                }
            }

            // Frise horaire Toi / Partenaire pour le jour sélectionné
            TimelineCard(
                partnerName = name,
                day = selectedDay,
                now = now,
                mine = mine,
                theirs = theirs,
                myAvailabilities = myAvailabilities,
                daySlots = displaySlots.filter { it.start.toLocalDateTime(mine).date == selectedDay },
            )

            // État chargement / conseil / carte Créneau Doré
            when {
                goldenLoading -> {
                    KikoMascotNote(stringResource(Res.string.golden_loading))
                }
                emptyConseil != null -> {
                    KikoMascotNote(emptyConseil)
                }
                activeSlot == null -> {
                    Text(
                        stringResource(Res.string.call_no_slot),
                        style = Kiko.type.caption,
                        color = c.mid,
                    )
                }
                else -> {
                    GoldenHeroCard(
                        slot = activeSlot,
                        partnerName = name,
                        mine = mine,
                        theirs = theirs,
                        dateWords = dateWords,
                        selectedDuration = selectedDuration,
                        onSelectDuration = { selectedDuration = it },
                        onPropose = { onSend(activeSlot.start, selectedDuration) },
                    )

                    val others = displaySlots.withIndex().filter { it.index != selectedSlotIndex }
                    if (others.isNotEmpty()) {
                        Text(
                            stringResource(Res.string.when_to_talk_others).uppercase(),
                            style = Kiko.type.captionStrong.copy(fontSize = 11.sp),
                            color = c.mid,
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            others.take(3).forEach { (idx, s) ->
                                val d = s.start.toLocalDateTime(mine).date
                                val shape = RoundedCornerShape(14.dp)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(shape)
                                        .background(c.surface)
                                        .border(1.dp, c.hair, shape)
                                        .clickable {
                                            selectedSlotIndex = idx
                                            selectedDay = d
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        "${dateWords.shortDay(d.dayOfWeek).uppercase()} ${d.day}",
                                        style = Kiko.type.caption.copy(fontSize = 11.sp),
                                        color = c.mid,
                                    )
                                    Text(
                                        clockTime(s.start, mine),
                                        style = Kiko.type.bodyStrong,
                                        color = c.ink,
                                    )
                                    Text(
                                        "${clockTime(s.start, theirs)} $name",
                                        style = Kiko.type.caption.copy(fontSize = 11.sp),
                                        color = TealPartner,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        stringResource(Res.string.when_to_talk_footer, name),
                        style = Kiko.type.caption,
                        color = c.mid,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
                    )
                }
            }
        }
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

@Composable
private fun TimelineCard(
    partnerName: String,
    day: LocalDate,
    now: Instant,
    mine: TimeZone,
    theirs: TimeZone,
    myAvailabilities: List<AvailabilityRange>,
    daySlots: List<DisplaySlot>,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(16.dp)
    val availDay = day.dayOfWeek.toAvailabilityDay()
    val windowStartMin = 8 * 60
    val windowTotalMin = 16 * 60 // 08:00 à 24:00 chez moi

    val myBars = remember(myAvailabilities, availDay, daySlots) {
        val fromProfile = myAvailabilities
            .filter { it.jour == availDay }
            .mapNotNull { r ->
                val s = timeStringToMinutes(r.debut) ?: return@mapNotNull null
                val e = timeStringToMinutes(r.fin) ?: return@mapNotNull null
                s to e
            }
        if (fromProfile.isNotEmpty()) {
            fromProfile
        } else {
            daySlots.map { slot ->
                val l = slot.start.toLocalDateTime(mine)
                val r = slot.end.toLocalDateTime(mine)
                val sMin = l.hour * 60 + l.minute
                val eMin = (r.hour * 60 + r.minute).let { if (it <= sMin) sMin + slot.maxMinutes else it }
                sMin to eMin
            }
        }
    }

    val overlapBars = remember(daySlots, mine) {
        daySlots.map { slot ->
            val l = slot.start.toLocalDateTime(mine)
            val sMin = l.hour * 60 + l.minute
            val eMin = sMin + slot.maxMinutes
            sMin to eMin
        }
    }

    val offsetHours = ((theirs.offsetAt(now).totalSeconds - mine.offsetAt(now).totalSeconds) / 3600.0).roundToInt()
    val myAxisHours = listOf(8, 12, 16, 20, 24)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.hair, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Axe du haut : mon heure
        Row(Modifier.fillMaxWidth().padding(start = 46.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            myAxisHours.forEach { h ->
                Text("${h} h", style = Kiko.type.caption.copy(fontSize = 10.sp), color = c.mid)
            }
        }

        // Ligne Toi
        TimelineBarRow(
            label = stringResource(Res.string.when_to_talk_you),
            bars = myBars,
            barColor = TerracottaYou,
            windowStartMin = windowStartMin,
            windowTotalMin = windowTotalMin,
        )

        // Ligne Partenaire (chevauchement commun)
        TimelineBarRow(
            label = partnerName,
            bars = overlapBars,
            barColor = TealPartner,
            windowStartMin = windowStartMin,
            windowTotalMin = windowTotalMin,
        )

        // Axe du bas : heure du partenaire
        Row(Modifier.fillMaxWidth().padding(start = 46.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            myAxisHours.forEach { h ->
                val pHour = ((h + offsetHours) % 24 + 24) % 24
                Text("${pHour} h", style = Kiko.type.caption.copy(fontSize = 10.sp), color = TealPartner)
            }
        }

        Text(
            stringResource(Res.string.when_to_talk_axis_note, partnerName),
            style = Kiko.type.caption.copy(fontSize = 11.sp),
            color = c.mid,
        )
    }
}

@Composable
private fun TimelineBarRow(
    label: String,
    bars: List<Pair<Int, Int>>,
    barColor: Color,
    windowStartMin: Int,
    windowTotalMin: Int,
) {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = Kiko.type.captionStrong,
            color = c.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(46.dp),
        )
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(18.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(c.paper),
        ) {
            val totalWidth = maxWidth
            bars.forEach { (startMin, endMin) ->
                val clampedStart = (startMin - windowStartMin).coerceIn(0, windowTotalMin)
                val clampedEnd = (endMin - windowStartMin).coerceIn(0, windowTotalMin)
                if (clampedEnd > clampedStart) {
                    val startFrac = clampedStart.toFloat() / windowTotalMin
                    val widthFrac = (clampedEnd - clampedStart).toFloat() / windowTotalMin
                    Box(
                        modifier = Modifier
                            .offset(x = totalWidth * startFrac)
                            .width((totalWidth * widthFrac).coerceAtLeast(10.dp))
                            .height(18.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(barColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun GoldenHeroCard(
    slot: DisplaySlot,
    partnerName: String,
    mine: TimeZone,
    theirs: TimeZone,
    dateWords: DateWords,
    selectedDuration: Int,
    onSelectDuration: (Int) -> Unit,
    onPropose: () -> Unit,
) {
    val c = Kiko.colors
    val myLocal = slot.start.toLocalDateTime(mine)
    val dayLabel = "${dateWords.longDay(myLocal.date.dayOfWeek).uppercase()} ${myLocal.date.day}"
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(GoldSurfaceStart, GoldSurfaceEnd)))
            .border(1.5.dp, GoldBorder, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(Res.string.when_to_talk_golden_eyebrow, dayLabel),
            style = Kiko.type.captionStrong.copy(fontSize = 11.sp),
            color = GoldDot,
        )

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    clockTime(slot.start, mine),
                    style = Kiko.type.title.copy(fontSize = 26.sp),
                    color = c.ink,
                )
                Text(
                    stringResource(Res.string.when_to_talk_here),
                    style = Kiko.type.caption,
                    color = c.mid,
                )
            }
            Text(
                "→",
                style = Kiko.type.title,
                color = c.mid,
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    clockTime(slot.start, theirs),
                    style = Kiko.type.title.copy(fontSize = 26.sp),
                    color = c.ink,
                )
                Text(
                    stringResource(Res.string.when_to_talk_at_partner, partnerName),
                    style = Kiko.type.caption,
                    color = c.mid,
                )
            }
        }

        slot.reason?.let { reason ->
            Text(
                reason,
                style = Kiko.type.caption,
                color = c.ink,
            )
        }

        // Sélecteur de durée : 15 min | 30 min | 45 min
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.paper.copy(alpha = 0.65f))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DurationOptions.forEach { mins ->
                val enabled = mins <= slot.maxMinutes
                val selected = mins == selectedDuration
                val pillShape = RoundedCornerShape(9.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(pillShape)
                        .background(if (selected) c.paper else Color.Transparent)
                        .clickable(enabled = enabled) { onSelectDuration(mins) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(Res.string.golden_duration_badge, mins),
                        style = Kiko.type.captionStrong,
                        color = when {
                            !enabled -> c.mid.copy(alpha = 0.4f)
                            selected -> c.ink
                            else -> c.mid
                        },
                    )
                }
            }
        }

        KikoButton(
            text = stringResource(Res.string.when_to_talk_propose, partnerName),
            onClick = onPropose,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
