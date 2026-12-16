@file:OptIn(ExperimentalTime::class)

package app.kiko.salons

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.CefrLevel
import app.kiko.Languages
import app.kiko.data.NewSalon
import app.kiko.data.SalonKind
import app.kiko.resources.Res
import app.kiko.resources.salon_captions_detail
import app.kiko.resources.salon_captions_title
import app.kiko.resources.salon_create_go_live
import app.kiko.resources.salon_create_schedule
import app.kiko.resources.salon_create_title
import app.kiko.resources.salon_field_kind
import app.kiko.resources.salon_field_language
import app.kiko.resources.salon_field_level
import app.kiko.resources.salon_field_title
import app.kiko.resources.salon_field_title_hint
import app.kiko.resources.salon_field_when
import app.kiko.resources.salon_level_all
import app.kiko.resources.salon_when_hour
import app.kiko.resources.salon_when_now
import app.kiko.resources.salon_when_tomorrow
import app.kiko.resources.salon_when_tonight
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoFilterChips
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoToggleRow
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Quand le salon commence : tout de suite, ou plus tard dans la journée ou le lendemain. */
private enum class When(val label: StringResource) {
    Now(Res.string.salon_when_now),
    InAnHour(Res.string.salon_when_hour),
    Tonight(Res.string.salon_when_tonight),
    Tomorrow(Res.string.salon_when_tomorrow),
}

/** « Ouvrir un salon » (membres Plus) : la sorte, le titre, la langue, le niveau, l'heure, les sous-titres. */
@Composable
internal fun CreateSalonSheet(learning: String, onSubmit: (NewSalon) -> Unit) {
    var kind by remember { mutableStateOf(SalonKind.Lesson) }
    var title by remember { mutableStateOf("") }
    // On anime d'habitude dans sa langue : celle qu'on n'apprend pas.
    var language by remember {
        mutableStateOf(Languages.beta.firstOrNull { it.code != learning }?.code ?: learning)
    }
    var level by remember { mutableStateOf<String?>(null) }
    var start by remember { mutableStateOf(When.Now) }
    var captions by remember { mutableStateOf(true) }
    val now = remember { Clock.System.now() }
    val choices = When.entries.filter { startOf(it, now) != NOT_TODAY }

    KikoSheet(stringResource(Res.string.salon_create_title)) {
        androidx.compose.foundation.layout.Column(
            Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            KikoSectionLabel(stringResource(Res.string.salon_field_kind))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SalonKind.entries.forEach { k ->
                    val look = k.look()
                    KikoChip(stringResource(look.label), kind == k, { kind = k }, leading = look.emoji)
                }
            }
            KikoTextField(
                title,
                { title = it.take(TITLE_MAX) },
                label = stringResource(Res.string.salon_field_title),
                placeholder = stringResource(Res.string.salon_field_title_hint),
            )
            KikoSectionLabel(stringResource(Res.string.salon_field_language))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Languages.beta.forEach { l ->
                    KikoChip(l.displayName(), language == l.code, { language = l.code }, flag = l.code)
                }
            }
            KikoSectionLabel(stringResource(Res.string.salon_field_level))
            val all = stringResource(Res.string.salon_level_all)
            KikoFilterChips(
                options = listOf(all) + CefrLevel.entries.map { it.name },
                selected = level ?: all,
                onSelect = { level = it.takeIf { l -> l != all } },
            )
            KikoSectionLabel(stringResource(Res.string.salon_field_when))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { w -> KikoChip(stringResource(w.label), start == w, { start = w }) }
            }
            KikoToggleRow(
                stringResource(Res.string.salon_captions_title),
                captions,
                { captions = it },
                detail = stringResource(Res.string.salon_captions_detail),
            )
            KikoButton(
                stringResource(
                    if (start == When.Now) Res.string.salon_create_go_live else Res.string.salon_create_schedule,
                ),
                {
                    onSubmit(NewSalon(kind, title.trim(), language, level, startOf(start, now), captions))
                },
                Modifier.fillMaxWidth().padding(top = 4.dp),
                enabled = title.trim().length >= TITLE_MIN,
            )
        }
    }
}

/** L'heure de début choisie ; null pour « maintenant ». « Ce soir » n'est plus proposé après 18 h. */
private fun startOf(w: When, now: Instant): Instant? {
    val zone = TimeZone.currentSystemDefault()
    val today = now.toLocalDateTime(zone).date
    val evening = LocalDateTime(today, LocalTime(EVENING_HOUR, 0)).toInstant(zone)
    return when (w) {
        When.Now -> null
        When.InAnHour -> now + 1.hours
        When.Tonight -> if (now + 1.hours > evening) NOT_TODAY else evening
        When.Tomorrow -> LocalDateTime(today.plusOneDay(), LocalTime(EVENING_HOUR, 0)).toInstant(zone)
    }
}

private fun kotlinx.datetime.LocalDate.plusOneDay() = kotlinx.datetime.LocalDate.fromEpochDays(toEpochDays() + 1)

private val NOT_TODAY = Instant.DISTANT_PAST
private const val EVENING_HOUR = 19
private const val TITLE_MIN = 3
private const val TITLE_MAX = 80
