@file:OptIn(ExperimentalTime::class)

package app.kiko.partners

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.data.Partner
import app.kiko.i18n.interestLabel
import app.kiko.resources.Res
import app.kiko.resources.common_greet
import app.kiko.resources.name_age
import app.kiko.resources.partners_for_you
import app.kiko.resources.partners_for_you_common
import app.kiko.resources.partners_for_you_detail
import app.kiko.resources.partners_for_you_now
import app.kiko.resources.partners_pick
import app.kiko.resources.partners_pick_detail
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLanguageBar
import app.kiko.ui.components.KikoLocalTime
import app.kiko.ui.components.KikoScreenTitle
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.NameLine
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.components.kikoTabInsets
import app.kiko.ui.components.rememberPhoto
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import org.jetbrains.compose.resources.stringResource

private const val MAX_PICKS = 3
private const val MAX_PICK_TAGS = 4

/** Sous cette largeur, le bouton « Saluer » d'une carte passe sous le texte. */
private val WideCard = 460.dp

/** Les personnes à montrer en grand : disponibles d'abord, puis celles qui ont le plus en commun avec moi. */
internal fun partnerPicks(partners: List<Partner>, now: Instant): List<Partner> =
    partners
        .sortedWith(
            compareByDescending<Partner> { it.isAvailableNow(now) }.thenByDescending { it.commonInterests.size },
        ).take(MAX_PICKS)

/**
 * Le panneau de droite tant qu'aucune fiche n'est ouverte : deux ou trois personnes à saluer.
 * Montrer une carte ne laisse pas de visite ; seule l'ouverture de la fiche ([onOpen]) en laisse une.
 */
@Composable
internal fun PartnerPicksPane(
    load: PartnersLoad,
    /** L'onglet de langue choisi, comme dans la liste. */
    language: String,
    sheet: PartnerSheetFilter,
    onOpen: (Partner) -> Unit,
    onGreet: (Partner) -> Unit,
) {
    // Pendant le chargement, rien : la mascotte ne ferait que passer.
    if (load == PartnersLoad.Loading) return
    val now = Clock.System.now()
    val people = (load as? PartnersLoad.Ready)?.partners.orEmpty().filter { it.nativeLanguage == language }
    val picks = partnerPicks(people.filtered(PartnerFilter.All, "", now, sheet), now)
    if (picks.isEmpty()) {
        KikoEmptyState(
            title = stringResource(Res.string.partners_pick),
            message = stringResource(Res.string.partners_pick_detail),
        )
        return
    }
    val allNow = picks.all { it.isAvailableNow(now) }
    val title = if (allNow) Res.string.partners_for_you_now else Res.string.partners_for_you
    Column(
        Modifier
            .kikoTabInsets()
            .verticalScroll(rememberScrollState())
            .kikoCentered()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        KikoScreenTitle(stringResource(title), subtitle = stringResource(Res.string.partners_for_you_detail))
        picks.forEach { PartnerPickCard(it, now, { onOpen(it) }, { onGreet(it) }) }
    }
}

@Composable
private fun PartnerPickCard(partner: Partner, now: Instant, onOpen: () -> Unit, onGreet: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= WideCard
        KikoCard(Modifier.fillMaxWidth(), onClick = onOpen) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                KikoAvatar(
                    partner.firstName,
                    size = if (wide) 84.dp else 64.dp,
                    online = partner.isOnline(now),
                    image = rememberPhoto(partner.avatarPath),
                    flagCode = partner.countryCode?.uppercase() ?: partner.nativeLanguage,
                )
                PickIdentity(partner, now, Modifier.weight(1f))
                if (wide) GreetButton(onGreet)
            }
            PickInterests(partner)
            if (!wide) GreetButton(onGreet, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PickIdentity(partner: Partner, now: Instant, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        NameLine(stringResource(Res.string.name_age, partner.firstName, partner.age), partner.verified)
        KikoLanguageBar(partner.nativeLanguage, partner.learningLanguage, partner.learningLevel)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            localClock(partner.timeZone, now)?.let { KikoLocalTime(it.time, it.moment) }
            (partner.city ?: partner.countryCode?.let(::countryName))?.let { place ->
                Text(
                    place,
                    style = Kiko.type.micro,
                    color = Kiko.colors.mid,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Nos points communs, en vert ; à défaut, ce que la personne aime. */
@Composable
private fun PickInterests(partner: Partner) {
    val common = partner.commonInterests.isNotEmpty()
    val shown = (if (common) partner.commonInterests else partner.interests).take(MAX_PICK_TAGS)
    if (shown.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (common) {
            Text(
                stringResource(Res.string.partners_for_you_common),
                style = Kiko.type.micro,
                color = Kiko.colors.mid,
            )
        }
        shown.forEach { KikoTag(interestLabel(it), style = if (common) KikoTagStyle.Ok else KikoTagStyle.Neutral) }
    }
}

@Composable
private fun GreetButton(onGreet: () -> Unit, modifier: Modifier = Modifier) {
    KikoButton(
        stringResource(Res.string.common_greet),
        onGreet,
        modifier,
        style = KikoButtonStyle.Sun,
        size = KikoButtonSize.Small,
        icon = KikoIcons.Wave,
    )
}
