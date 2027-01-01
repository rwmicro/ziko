@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import app.kiko.data.AvailabilityRange
import app.kiko.data.GoldenSlotResult
import app.kiko.data.GoldenSlotService
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime

internal val TealPartner = Color(0xFF1F8A8C)
internal val TerracottaYou = Color(0xFFC94A29)
internal val GoldDot = Color(0xFFD49A1A)

/** Un moment où les deux sont libres. */
internal data class DisplaySlot(
    val id: String,
    val start: Instant,
    val end: Instant,
    val maxMinutes: Int,
    val defaultDuration: Int,
    val reason: String?,
)

/** Les deux horloges : la mienne et celle de [partnerName]. */
internal data class TalkTimes(val partnerName: String, val now: Instant, val mine: TimeZone, val theirs: TimeZone) {
    fun here(at: Instant) = clockTime(at, mine)

    fun there(at: Instant) = clockTime(at, theirs)

    /** Son décalage avec moi, à l'heure près. */
    val offsetHours: Int
        get() = ((theirs.offsetAt(now).totalSeconds - mine.offsetAt(now).totalSeconds) / 3600.0).roundToInt()

    /** Le jour du créneau, chez moi. */
    fun dayOf(slot: DisplaySlot): LocalDate = slot.start.toLocalDateTime(mine).date
}

/** Ce que le serveur propose, et mes disponibilités. */
internal data class TalkSuggestions(
    val loading: Boolean,
    val result: GoldenSlotResult?,
    val myAvailabilities: List<AvailabilityRange>,
) {
    /** Aucun créneau commun, mais un conseil pour en trouver un. */
    val advice get() = result?.takeIf { it.choix.isEmpty() }?.conseil
}

@Composable
internal fun rememberTalkSuggestions(
    service: GoldenSlotService?,
    partnerId: String?,
    uiLanguage: String,
): TalkSuggestions {
    var loading by remember(partnerId) { mutableStateOf(service != null && partnerId != null) }
    var result by remember(partnerId) { mutableStateOf<GoldenSlotResult?>(null) }
    var myAvailabilities by remember { mutableStateOf<List<AvailabilityRange>>(emptyList()) }
    LaunchedEffect(partnerId, service, uiLanguage) {
        if (service == null) return@LaunchedEffect
        myAvailabilities = runCatching { service.myAvailabilities() }.getOrDefault(emptyList())
        if (partnerId != null) {
            loading = true
            result = runCatching { service.suggestGoldenSlots(partnerId, uiLanguage) }.getOrNull()
            loading = false
        }
    }
    return TalkSuggestions(loading, result, myAvailabilities)
}

/** Les créneaux choisis par le serveur ; sans lui, des heures raisonnables des deux côtés. */
internal fun TalkTimes.slots(suggestions: TalkSuggestions): List<DisplaySlot> = when {
    suggestions.result?.choix?.isNotEmpty() == true -> goldenSlots(suggestions.result)
    suggestions.advice != null -> emptyList()
    else -> callSlots(now, mine, theirs, count = 4).mapIndexed { index, at ->
        DisplaySlot("fallback_$index", at, at + 60.minutes, maxMinutes = 60, defaultDuration = 30, reason = null)
    }
}

private fun goldenSlots(result: GoldenSlotResult): List<DisplaySlot> {
    val byId = result.slots.associateBy { it.slotId }
    return result.choix.mapNotNull { choice ->
        val raw = byId[choice.id] ?: return@mapNotNull null
        DisplaySlot(
            id = choice.id,
            start = parseInstant(raw.startsAt) ?: return@mapNotNull null,
            end = parseInstant(raw.endsAt) ?: return@mapNotNull null,
            maxMinutes = raw.durationMinutes,
            defaultDuration = choice.dureeMin,
            reason = choice.raison,
        )
    }
}

private fun parseInstant(text: String): Instant? = runCatching { Instant.parse(text) }.getOrNull()
