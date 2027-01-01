@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.AvailabilityDay
import app.kiko.data.AvailabilityRange
import app.kiko.data.timeStringToMinutes
import app.kiko.resources.Res
import app.kiko.resources.when_to_talk_axis_note
import app.kiko.resources.when_to_talk_you
import app.kiko.ui.theme.Kiko
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

/** La frise du [day] choisi : ma ligne et la sienne, entre mon heure et la sienne. */
@Composable
internal fun TimelineCard(
    times: TalkTimes,
    day: LocalDate,
    myAvailabilities: List<AvailabilityRange>,
    daySlots: List<DisplaySlot>,
) {
    val c = Kiko.colors
    val mine = times.mine
    val shape = RoundedCornerShape(16.dp)
    val availDay = day.dayOfWeek.toAvailabilityDay()
    val windowStartMin = 8 * 60
    val windowTotalMin = 16 * 60 // 08:00 à 24:00 chez moi

    val myBars = remember(myAvailabilities, availDay, daySlots) {
        declaredBars(myAvailabilities, availDay).ifEmpty { daySlots.map { it.bar(mine) } }
    }
    val overlapBars = remember(daySlots, mine) {
        daySlots.map { slot -> slot.startMinute(mine).let { it to it + slot.maxMinutes } }
    }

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
            label = times.partnerName,
            bars = overlapBars,
            barColor = TealPartner,
            windowStartMin = windowStartMin,
            windowTotalMin = windowTotalMin,
        )

        // Axe du bas : heure du partenaire
        Row(Modifier.fillMaxWidth().padding(start = 46.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            myAxisHours.forEach { h ->
                val pHour = ((h + times.offsetHours) % 24 + 24) % 24
                Text("${pHour} h", style = Kiko.type.caption.copy(fontSize = 10.sp), color = TealPartner)
            }
        }

        Text(
            stringResource(Res.string.when_to_talk_axis_note, times.partnerName),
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

/** Mes disponibilités de ce jour, en minutes depuis minuit. */
private fun declaredBars(ranges: List<AvailabilityRange>, day: AvailabilityDay): List<Pair<Int, Int>> =
    ranges.filter { it.jour == day }.mapNotNull { range ->
        val start = timeStringToMinutes(range.debut) ?: return@mapNotNull null
        val end = timeStringToMinutes(range.fin) ?: return@mapNotNull null
        start to end
    }

private fun DisplaySlot.startMinute(zone: TimeZone): Int =
    start.toLocalDateTime(zone).let { it.hour * 60 + it.minute }

/** Un créneau qui passe minuit s'arrête à sa durée. */
private fun DisplaySlot.bar(zone: TimeZone): Pair<Int, Int> {
    val from = startMinute(zone)
    val to = end.toLocalDateTime(zone).let { it.hour * 60 + it.minute }
    return from to if (to <= from) from + maxMinutes else to
}

private fun DayOfWeek.toAvailabilityDay(): AvailabilityDay = when (this) {
    DayOfWeek.MONDAY -> AvailabilityDay.Lun
    DayOfWeek.TUESDAY -> AvailabilityDay.Mar
    DayOfWeek.WEDNESDAY -> AvailabilityDay.Mer
    DayOfWeek.THURSDAY -> AvailabilityDay.Jeu
    DayOfWeek.FRIDAY -> AvailabilityDay.Ven
    DayOfWeek.SATURDAY -> AvailabilityDay.Sam
    DayOfWeek.SUNDAY -> AvailabilityDay.Dim
}
