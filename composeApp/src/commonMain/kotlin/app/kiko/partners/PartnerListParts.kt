@file:OptIn(ExperimentalTime::class)

package app.kiko.partners

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.kiko.data.GreetingQuota
import app.kiko.data.Partner
import app.kiko.i18n.interestLabel
import app.kiko.resources.Res
import app.kiko.resources.partners_filter
import app.kiko.resources.partners_greetings_left
import app.kiko.resources.partners_greetings_left_desc
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoPartnerRow
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoTagData
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.KikoTimeOfDay
import app.kiko.ui.components.kikoSelectedRow
import app.kiko.ui.theme.Kiko
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Une ligne : le drapeau du pays, la ville et le niveau, puis les intérêts communs en vert. */
@Composable
internal fun PartnerItem(
    partner: Partner,
    now: Instant,
    onOpen: (Partner) -> Unit,
    onGreet: (Partner) -> Unit,
    selected: Boolean = false,
) {
    val clock = localClock(partner.timeZone, now)
    KikoPartnerRow(
        name = partner.firstName,
        age = partner.age,
        meta = partner.city.orEmpty(),
        verified = partner.verified,
        online = partner.isOnline(now),
        flag = partner.countryCode?.uppercase() ?: partner.nativeLanguage,
        nativeLanguage = partner.nativeLanguage,
        learningLanguage = partner.learningLanguage,
        learningLevel = partner.learningLevel,
        tags = partner.commonInterests.take(2).map { KikoTagData(interestLabel(it), KikoTagStyle.Ok) },
        localTime = clock?.time,
        timeOfDay = clock?.moment ?: KikoTimeOfDay.Day,
        onClick = { onOpen(partner) },
        onWave = { onGreet(partner) },
        avatarPath = partner.avatarPath,
        modifier = kikoSelectedRow(selected),
        selected = selected,
    )
}

/** « ● Disponibles maintenant · 3 », avec la pastille verte de présence. */
@Composable
internal fun AvailableLabel(text: String) {
    Row(
        Modifier.padding(top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(8.dp).background(Kiko.colors.ok, CircleShape))
        KikoSectionLabel(text)
    }
}

/** Saluts gratuits restants : la même main que les boutons « Saluer » de la liste. */
@Composable
internal fun GreetingQuotaPill(quota: GreetingQuota) {
    val c = Kiko.colors
    val description = stringResource(Res.string.partners_greetings_left_desc, quota.remaining, quota.daily)
    Row(
        Modifier
            .background(c.primaryLight, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(KikoIcons.Wave, contentDescription = null, tint = c.primaryDark, modifier = Modifier.size(16.dp))
        Text(
            pluralStringResource(Res.plurals.partners_greetings_left, quota.remaining, quota.remaining),
            style = Kiko.type.captionStrong,
            color = c.primaryDark,
        )
    }
}

/** Ouvre le panneau Filtrer ; de la hauteur du champ de recherche, à sa droite. */
@Composable
internal fun FilterButton(onClick: () -> Unit) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(17.dp)
    val label = stringResource(Res.string.partners_filter)
    Box(
        Modifier
            .size(48.dp)
            .clip(shape)
            .background(c.surface)
            .border(2.75.dp, c.hair, shape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(KikoIcons.Filter, label, tint = c.ink, modifier = Modifier.size(22.dp))
    }
}
