@file:OptIn(ExperimentalTime::class)

package app.kiko.partners

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.chats.SheetOverlay
import app.kiko.data.Partner
import app.kiko.resources.Res
import app.kiko.resources.partners_filter
import app.kiko.resources.partners_filter_awake
import app.kiko.resources.partners_filter_awake_detail
import app.kiko.resources.partners_filter_country
import app.kiko.resources.partners_filter_language
import app.kiko.resources.partners_filter_reset
import app.kiko.resources.partners_filter_show
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoToggleRow
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Filtrer (maquette 11) : par langue, par disponibilité à mon heure et par pays. Les choix
 * proposés viennent des partenaires suggérés ; le bouton annonce combien il en restera.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PartnerFilterSheet(
    partners: List<Partner>,
    current: PartnerSheetFilter,
    onApply: (PartnerSheetFilter) -> Unit,
) {
    var draft by remember(current) { mutableStateOf(current) }
    val now = Clock.System.now()
    val languages = partners.map { it.nativeLanguage }.distinct()
    val countries = partners.mapNotNull { it.countryCode?.uppercase() }.distinct().sortedBy(::countryName)
    val remaining = partners.count { draft.matches(it, now) }

    KikoSheet(
        stringResource(Res.string.partners_filter),
        Modifier.heightIn(max = 640.dp).verticalScroll(rememberScrollState()),
    ) {
        if (languages.size > 1) {
            KikoSectionLabel(stringResource(Res.string.partners_filter_language))
            FlowRow(horizontalArrangement = ChipGap, verticalArrangement = ChipGap) {
                languages.forEach { code ->
                    KikoChip(
                        Languages.byCode(code)?.displayName() ?: code.uppercase(),
                        selected = code in draft.languages,
                        onClick = { draft = draft.copy(languages = draft.languages.toggle(code)) },
                    )
                }
            }
        }
        KikoToggleRow(
            stringResource(Res.string.partners_filter_awake),
            checked = draft.awake,
            onCheckedChange = { draft = draft.copy(awake = it) },
            detail = stringResource(Res.string.partners_filter_awake_detail),
        )
        if (countries.isNotEmpty()) {
            KikoSectionLabel(stringResource(Res.string.partners_filter_country))
            FlowRow(horizontalArrangement = ChipGap, verticalArrangement = ChipGap) {
                countries.forEach { code ->
                    KikoChip(
                        countryName(code),
                        selected = code in draft.countries,
                        onClick = { draft = draft.copy(countries = draft.countries.toggle(code)) },
                        leading = countryFlag(code),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoButton(
                stringResource(Res.string.partners_filter_reset),
                { draft = PartnerSheetFilter() },
                Modifier.weight(1f),
                style = KikoButtonStyle.White,
                enabled = draft.count > 0,
            )
            KikoButton(
                pluralStringResource(Res.plurals.partners_filter_show, remaining, remaining),
                { onApply(draft) },
                Modifier.weight(1f),
            )
        }
    }
}

private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value

private val ChipGap = Arrangement.spacedBy(8.dp)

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
