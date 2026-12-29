package app.kiko.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.common_greet
import app.kiko.resources.moment_dawn
import app.kiko.resources.moment_day
import app.kiko.resources.moment_dusk
import app.kiko.resources.moment_night
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Une étiquette sous un nom de partenaire. */
data class KikoTagData(val text: String, val style: KikoTagStyle = KikoTagStyle.Neutral)

/** Moment de la journée chez le partenaire, et sa phrase : « c'est la nuit ». */
enum class KikoTimeOfDay(val label: StringResource) {
    Dawn(Res.string.moment_dawn),
    Day(Res.string.moment_day),
    Dusk(Res.string.moment_dusk),
    Night(Res.string.moment_night),
}

/** L'heure qu'il est chez quelqu'un, avec un soleil ou une lune. */
@Composable
fun KikoLocalTime(time: String, moment: KikoTimeOfDay, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    val night = moment == KikoTimeOfDay.Night
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            if (night) KikoIcons.Moon else KikoIcons.Sun,
            contentDescription = stringResource(moment.label),
            tint = if (night) c.mid else c.apricot,
            modifier = Modifier.size(14.dp),
        )
        Text(time, style = Kiko.type.micro.copy(fontWeight = FontWeight.Medium), color = c.mid)
    }
}

/** Filet fin entre deux personnes ; [start] l'aligne sur le texte, jamais sous la photo. */
@Composable
fun KikoThinDivider(start: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = start)
            .height(0.5.dp)
            .background(Kiko.colors.hair.copy(alpha = 0.75f)),
    )
}

/**
 * Ligne de partenaire (`.lrow`) : avatar avec présence, prénom et âge, badge vérifié,
 * heure locale à droite (soleil ou lune), ligne de méta
 * précédée du drapeau (le pays de la personne), étiquettes facultatives (intérêts communs),
 * et un bouton « saluer » discret à droite : la main sur un fond clair, pas un gros bouton jaune.
 */
@Composable
fun KikoPartnerRow(
    name: String,
    meta: String,
    modifier: Modifier = Modifier,
    age: Int? = null,
    verified: Boolean = false,
    online: Boolean = false,
    tags: List<KikoTagData> = emptyList(),
    flag: String? = null,
    nativeLanguage: String? = null,
    learningLanguage: String? = null,
    learningLevel: String? = null,
    localTime: String? = null,
    timeOfDay: KikoTimeOfDay = KikoTimeOfDay.Night,
    onClick: () -> Unit = {},
    onWave: (() -> Unit)? = null,
    avatarPath: String? = null,
    /** Ouverte à côté, sur fond rose : la main passe sur du blanc pour rester un bouton. */
    selected: Boolean = false,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            KikoAvatar(name, size = 54.dp, online = online, image = rememberPhoto(avatarPath), flagCode = flag)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.weight(1f)) { NameLine(name + (age?.let { ", $it" } ?: ""), verified) }
                    if (localTime != null) KikoLocalTime(localTime, timeOfDay)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (nativeLanguage != null && learningLanguage != null) {
                        KikoLanguageBar(nativeLanguage, learningLanguage, learningLevel)
                        if (meta.isNotBlank()) MetaText("· $meta")
                    } else {
                        if (flag != null) KikoFlag(flag)
                        MetaText(meta)
                    }
                }
                if (tags.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        tags.take(3).forEach { KikoTag(it.text, style = it.style) }
                    }
                }
            }
            if (onWave != null) WaveButton(onWave, onTint = selected)
        }
        // 54 dp d'avatar et 14 dp d'espacement.
        KikoThinDivider(start = 68.dp)
    }
}

@Composable
private fun MetaText(text: String) {
    Text(
        text,
        style = Kiko.type.micro,
        color = Kiko.colors.mid,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun WaveButton(onWave: () -> Unit, onTint: Boolean) {
    val c = Kiko.colors
    Box(
        Modifier
            .pressableRelief(
                RoundedCornerShape(14.dp),
                if (onTint) c.surface else c.primaryLight,
                c.primaryLightEdge,
                KikoDepth.small,
                true,
                onWave,
                borderColor = c.primaryLightEdge.takeIf { onTint },
                borderWidth = 1.5.dp,
            )
            .size(44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            KikoIcons.Wave,
            contentDescription = stringResource(Res.string.common_greet),
            tint = c.primaryDark,
            modifier = Modifier.size(19.dp),
        )
    }
}
