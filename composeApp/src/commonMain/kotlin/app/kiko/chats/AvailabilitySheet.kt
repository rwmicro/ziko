package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kiko.data.AvailabilityDay
import app.kiko.data.AvailabilityRange
import app.kiko.data.GoldenSlotService
import app.kiko.data.timeStringToMinutes
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.availability_analyze
import app.kiko.resources.availability_analyzing
import app.kiko.resources.availability_day_fri
import app.kiko.resources.availability_day_mon
import app.kiko.resources.availability_day_sat
import app.kiko.resources.availability_day_sun
import app.kiko.resources.availability_day_thu
import app.kiko.resources.availability_day_tue
import app.kiko.resources.availability_day_wed
import app.kiko.resources.availability_empty
import app.kiko.resources.availability_grid_title
import app.kiko.resources.availability_hint
import app.kiko.resources.availability_period_afternoon
import app.kiko.resources.availability_period_evening
import app.kiko.resources.availability_period_morning
import app.kiko.resources.availability_period_noon
import app.kiko.resources.availability_placeholder
import app.kiko.resources.availability_save
import app.kiko.resources.availability_title
import app.kiko.resources.common_cancel
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private data class GridPeriod(
    val label: StringResource,
    val debut: String,
    val fin: String,
)

private val GridPeriods = listOf(
    GridPeriod(Res.string.availability_period_morning, "08:00", "12:00"),
    GridPeriod(Res.string.availability_period_noon, "12:00", "14:00"),
    GridPeriod(Res.string.availability_period_afternoon, "14:00", "18:00"),
    GridPeriod(Res.string.availability_period_evening, "18:00", "22:00"),
)

private val DayLabels = listOf(
    AvailabilityDay.Lun to Res.string.availability_day_mon,
    AvailabilityDay.Mar to Res.string.availability_day_tue,
    AvailabilityDay.Mer to Res.string.availability_day_wed,
    AvailabilityDay.Jeu to Res.string.availability_day_thu,
    AvailabilityDay.Ven to Res.string.availability_day_fri,
    AvailabilityDay.Sam to Res.string.availability_day_sat,
    AvailabilityDay.Dim to Res.string.availability_day_sun,
)

private fun overlapsPeriod(range: AvailabilityRange, period: GridPeriod): Boolean {
    val rStart = timeStringToMinutes(range.debut) ?: return false
    val rEnd = timeStringToMinutes(range.fin) ?: return false
    val pStart = timeStringToMinutes(period.debut) ?: return false
    val pEnd = timeStringToMinutes(period.fin) ?: return false
    return rStart < pEnd && pStart < rEnd
}

/**
 * Feuille « Mes disponibilités » (Prompt A) :
 * - Saisie en une phrase traduite par l'IA en plages hebdomadaires.
 * - Grille hebdomadaire interactive pour vérifier et corriger d'un appui avant d'enregistrer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AvailabilitySheet(
    service: GoldenSlotService,
    timeZone: TimeZone,
    uiLanguage: String,
    onSaved: () -> Unit,
    onClose: () -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var phrase by remember { mutableStateOf("") }
    var parsing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var aPreciser by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<UiText?>(null) }
    val ranges = remember { mutableStateListOf<AvailabilityRange>() }

    LaunchedEffect(Unit) {
        val loaded = guarded({ error = it }) { service.myAvailabilities() }
        if (loaded != null) {
            ranges.clear()
            ranges.addAll(loaded)
        }
    }

    KikoSheet(
        stringResource(Res.string.availability_title),
        Modifier.heightIn(max = 660.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(Res.string.availability_hint),
                style = Kiko.type.caption,
                color = c.mid,
            )

        KikoTextField(
            value = phrase,
            onValueChange = { phrase = it },
            placeholder = stringResource(Res.string.availability_placeholder),
            singleLine = false,
        )

        KikoButton(
            text = stringResource(
                if (parsing) Res.string.availability_analyzing else Res.string.availability_analyze,
            ),
            onClick = {
                if (phrase.isBlank() || parsing) return@KikoButton
                scope.launch {
                    parsing = true
                    error = null
                    aPreciser = null
                    val parsed = guarded({ error = it }) {
                        service.parseAvailability(phrase, timeZone.id, uiLanguage)
                    }
                    if (parsed != null) {
                        ranges.clear()
                        ranges.addAll(parsed.plages)
                        aPreciser = parsed.aPreciser
                    }
                    parsing = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            style = KikoButtonStyle.Sun,
            size = KikoButtonSize.Small,
            enabled = phrase.isNotBlank() && !parsing && !saving,
        )

        aPreciser?.let { question ->
            KikoMascotNote(question)
        }

        error?.let { err ->
            KikoErrorText(err.text())
        }

        Text(
            stringResource(Res.string.availability_grid_title),
            style = Kiko.type.captionStrong,
            color = c.ink,
        )

        // Grille 7 jours × 4 plages : un appui active ou retire la plage.
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.weight(1.3f))
                DayLabels.forEach { (_, labelRes) ->
                    Text(
                        stringResource(labelRes),
                        style = Kiko.type.captionStrong,
                        color = c.mid,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            GridPeriods.forEach { period ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        stringResource(period.label),
                        style = Kiko.type.caption,
                        color = c.mid,
                        modifier = Modifier.weight(1.3f),
                    )
                    DayLabels.forEach { (day, _) ->
                        val active = ranges.any { it.jour == day && overlapsPeriod(it, period) }
                        val shape = RoundedCornerShape(8.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(if (active) c.ink else c.surface)
                                .border(1.dp, if (active) c.ink else c.hair, shape)
                                .clickable {
                                    if (active) {
                                        ranges.removeAll { it.jour == day && overlapsPeriod(it, period) }
                                    } else {
                                        ranges.add(AvailabilityRange(day, period.debut, period.fin))
                                    }
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (active) "✓" else "",
                                style = Kiko.type.caption.copy(fontWeight = FontWeight.Bold),
                                color = if (active) c.paper else c.mid,
                            )
                        }
                    }
                }
            }
        }

        if (ranges.isEmpty()) {
            Text(
                stringResource(Res.string.availability_empty),
                style = Kiko.type.caption,
                color = c.mid,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ranges.forEach { r ->
                    val dayRes = DayLabels.firstOrNull { it.first == r.jour }?.second
                    val label = if (dayRes != null) {
                        "${stringResource(dayRes)} ${r.debut}-${r.fin}"
                    } else {
                        "${r.jour.wire} ${r.debut}-${r.fin}"
                    }
                    Text(
                        label,
                        style = Kiko.type.caption,
                        color = c.ink,
                        modifier = Modifier
                            .background(c.surface, RoundedCornerShape(10.dp))
                            .border(1.dp, c.hair, RoundedCornerShape(10.dp))
                            .clickable { ranges.remove(r) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoLinkButton(
                stringResource(Res.string.common_cancel),
                onClose,
                Modifier.weight(1f),
                color = c.mid,
            )
            KikoButton(
                stringResource(Res.string.availability_save),
                onClick = {
                    if (saving) return@KikoButton
                    scope.launch {
                        saving = true
                        error = null
                        val saved = guarded({ error = it }) {
                            service.saveAvailabilities(ranges.toList())
                        }
                        saving = false
                        if (saved != null) onSaved()
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !saving && !parsing,
            )
        }
    }
}
