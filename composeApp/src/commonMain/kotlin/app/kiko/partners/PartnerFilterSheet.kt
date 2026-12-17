@file:OptIn(ExperimentalTime::class)

package app.kiko.partners

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.chats.SheetOverlay
import app.kiko.data.Partner
import app.kiko.resources.Res
import app.kiko.resources.partners_filter
import app.kiko.resources.partners_filter_available
import app.kiko.resources.partners_filter_country
import app.kiko.resources.partners_filter_country_hint
import app.kiko.resources.partners_filter_country_search
import app.kiko.resources.partners_available_chip
import app.kiko.resources.partners_filter_language
import app.kiko.resources.partners_filter_near
import app.kiko.resources.partners_filter_reset
import app.kiko.resources.partners_filter_show
import app.kiko.resources.partners_filter_weekend
import app.kiko.resources.partners_filter_your_time
import app.kiko.ui.components.CheckItem
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoCheckList
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoDivider
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoSearchField
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Filtrer (maquette 11) : la langue parlée, la disponibilité à mon heure et les pays, chacun
 * avec le nombre de partenaires. Les choix viennent des partenaires suggérés ; le bouton
 * annonce combien il en restera.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PartnerFilterSheet(
    partners: List<Partner>,
    current: PartnerSheetFilter,
    onApply: (PartnerSheetFilter) -> Unit,
) {
    var draft by remember(current) { mutableStateOf(current) }
    var countryQuery by remember { mutableStateOf("") }
    val now = Clock.System.now()
    // Les langues parlées : natale ou apprise, avec le nombre de personnes qui la parlent.
    val languageCounts =
        partners
            .flatMap { listOfNotNull(it.nativeLanguage, it.learningLanguage).distinct() }
            .groupingBy { it }
            .eachCount()
    val languages =
        languageCounts.keys.sortedWith(
            compareByDescending<String> { languageCounts.getValue(it) }
                .thenBy { Languages.byCode(it)?.displayName() ?: it },
        )
    val countryCounts = partners.mapNotNull { it.countryCode?.uppercase() }.groupingBy { it }.eachCount()
    val countries =
        countryCounts.keys.sortedWith(compareByDescending<String> { countryCounts.getValue(it) }.thenBy(::countryName))
    val remaining = partners.count { draft.matches(it, now) }

    KikoSheet(
        stringResource(Res.string.partners_filter),
        Modifier.heightIn(max = 680.dp),
        action = {
            Text(
                stringResource(Res.string.partners_filter_reset),
                style = Kiko.type.bodyStrong,
                color = Kiko.colors.primary,
                modifier = Modifier
                    .clickable(role = Role.Button) { draft = PartnerSheetFilter() }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
            )
        },
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            KikoSectionLabel(stringResource(Res.string.partners_filter_language))
            KikoCheckList(
                items =
                    languages.map { code ->
                        CheckItem(code, Languages.byCode(code)?.displayName() ?: code.uppercase(), flag = code,
                            count = languageCounts[code])
                    },
                selected = draft.languages,
                onToggle = { code -> draft = draft.copy(languages = draft.languages.toggle(code)) },
            )
            SectionHeader(Res.string.partners_filter_available, Res.string.partners_filter_your_time)
            FlowRow(horizontalArrangement = ChipGap, verticalArrangement = ChipGap) {
                Availability.entries.forEach { slot ->
                    KikoChip(
                        stringResource(slot.label),
                        selected = slot in draft.availability,
                        onClick = { draft = draft.copy(availability = draft.availability.toggle(slot)) },
                    )
                }
            }
            if (countries.isNotEmpty()) {
                SectionHeader(Res.string.partners_filter_country, Res.string.partners_filter_country_hint)
                if (countries.size > COUNTRY_SEARCH_FROM) {
                    KikoSearchField(
                        countryQuery,
                        { countryQuery = it },
                        Modifier.fillMaxWidth(),
                        placeholder = stringResource(Res.string.partners_filter_country_search),
                    )
                }
                KikoCheckList(
                    items =
                        countries.filter { countryName(it).contains(countryQuery.trim(), ignoreCase = true) }.map {
                            CheckItem(it, countryName(it), flag = it, count = countryCounts[it])
                        },
                    selected = draft.countries,
                    onToggle = { code -> draft = draft.copy(countries = draft.countries.toggle(code)) },
                )
            }
        }
        KikoButton(
            pluralStringResource(Res.plurals.partners_filter_show, remaining, remaining),
            { onApply(draft) },
            Modifier.fillMaxWidth(),
        )
    }
}

private val Availability.label: StringResource
    get() = when (this) {
        Availability.Evenings -> Res.string.partners_available_chip
        Availability.Weekend -> Res.string.partners_filter_weekend
        Availability.NearZone -> Res.string.partners_filter_near
    }

/** « DISPONIBLE ……… à ton heure » : le titre de section et sa précision à droite. */
@Composable
private fun SectionHeader(title: StringResource, hint: StringResource) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        KikoSectionLabel(stringResource(title), Modifier.weight(1f))
        Text(stringResource(hint), style = Kiko.type.micro, color = Kiko.colors.mid)
    }
}

/** Ajoute [value] s'il manque, le retire sinon. */
internal fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value

private val ChipGap = Arrangement.spacedBy(8.dp)

/** Au-delà, une recherche aide à trouver le pays. */
private const val COUNTRY_SEARCH_FROM = 4

/** Le panneau par-dessus la liste et la barre d'onglets, quand il est ouvert et la liste chargée. */
@Composable
internal fun BoxScope.PartnerFilterHost(
    open: Boolean,
    partners: List<Partner>?,
    current: PartnerSheetFilter,
    onApply: (PartnerSheetFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!open || partners == null) return
    SheetOverlay(onDismiss = onDismiss) { PartnerFilterSheet(partners, current, onApply) }
}
