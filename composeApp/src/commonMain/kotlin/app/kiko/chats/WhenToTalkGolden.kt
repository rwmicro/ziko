@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.i18n.DateWords
import app.kiko.resources.Res
import app.kiko.resources.golden_duration_badge
import app.kiko.resources.when_to_talk_at_partner
import app.kiko.resources.when_to_talk_golden_eyebrow
import app.kiko.resources.when_to_talk_here
import app.kiko.resources.when_to_talk_others
import app.kiko.resources.when_to_talk_propose
import app.kiko.ui.components.KikoButton
import app.kiko.ui.theme.Kiko
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource

private val GoldSurfaceStart = Color(0xFFFFF8E1)
private val GoldSurfaceEnd = Color(0xFFFFF0C2)
private val GoldBorder = Color(0xFFE0B84C)
private val DurationOptions = listOf(15, 30, 45)

/** Le créneau proposé : l'heure des deux côtés, la raison, la durée et l'envoi. */
@Composable
internal fun GoldenHeroCard(
    slot: DisplaySlot,
    times: TalkTimes,
    selectedDuration: Int,
    onSelectDuration: (Int) -> Unit,
    onPropose: () -> Unit,
) {
    val c = Kiko.colors
    val dayLabel = DateWords.current().longDayDate(times.dayOf(slot)).uppercase()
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
                    times.here(slot.start),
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
                    times.there(slot.start),
                    style = Kiko.type.title.copy(fontSize = 26.sp),
                    color = c.ink,
                )
                Text(
                    stringResource(Res.string.when_to_talk_at_partner, times.partnerName),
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

        DurationPicker(slot.maxMinutes, selectedDuration, onSelectDuration)

        KikoButton(
            text = stringResource(Res.string.when_to_talk_propose, times.partnerName),
            onClick = onPropose,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 15, 30 ou 45 minutes, dans la limite du créneau. */
@Composable
private fun DurationPicker(maxMinutes: Int, selected: Int, onSelect: (Int) -> Unit) {
    val c = Kiko.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.paper.copy(alpha = 0.65f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DurationOptions.forEach { mins ->
            val enabled = mins <= maxMinutes
            val isSelected = mins == selected
            val pillShape = RoundedCornerShape(9.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(pillShape)
                    .background(if (isSelected) c.paper else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(mins) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(Res.string.golden_duration_badge, mins),
                    style = Kiko.type.captionStrong,
                    color = when {
                        !enabled -> c.mid.copy(alpha = 0.4f)
                        isSelected -> c.ink
                        else -> c.mid
                    },
                )
            }
        }
    }
}

/** Trois autres créneaux au plus ; en toucher un le met dans la carte dorée. */
@Composable
internal fun OtherSlots(slots: List<DisplaySlot>, times: TalkTimes, onSelect: (DisplaySlot) -> Unit) {
    if (slots.isEmpty()) return
    val c = Kiko.colors
    val dateWords = DateWords.current()
    Text(
        stringResource(Res.string.when_to_talk_others).uppercase(),
        style = Kiko.type.captionStrong.copy(fontSize = 11.sp),
        color = c.mid,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        slots.take(3).forEach { slot ->
            val shape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(c.surface)
                    .border(1.dp, c.hair, shape)
                    .clickable { onSelect(slot) }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    dateWords.shortDayDate(times.dayOf(slot)).uppercase(),
                    style = Kiko.type.caption.copy(fontSize = 11.sp),
                    color = c.mid,
                )
                Text(times.here(slot.start), style = Kiko.type.bodyStrong, color = c.ink)
                Text(
                    "${times.there(slot.start)} ${times.partnerName}",
                    style = Kiko.type.caption.copy(fontSize = 11.sp),
                    color = TealPartner,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
