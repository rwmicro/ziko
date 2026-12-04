package app.kiko.plus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.dp
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoScreenTitle
import app.kiko.ui.theme.Kiko

/**
 * Écran 14 · Qui a vu ton profil : le dernier visiteur en clair, les autres floutés sans Plus.
 * Avec Plus, tout le monde est visible et chacun peut être salué en premier.
 */
@Composable
internal fun ProfileVisitsScreen(
    visits: List<ProfileVisit>,
    plus: Boolean,
    trialDays: Int,
    onGreet: (ProfileVisit) -> Unit,
    onTry: () -> Unit,
    onBack: () -> Unit,
) {
    val c = Kiko.colors
    Column(Modifier.fillMaxSize().background(c.paper).safeDrawingPadding()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            KikoLinkButton("Retour", onBack, color = c.mid)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val n = visits.size
            KikoScreenTitle(
                if (n ==
                    0
                ) {
                    "Personne n'a encore vu ton profil"
                } else {
                    "$n personne${if (n > 1) "s ont" else " a"} vu ton profil cette semaine"
                },
                subtitle = if (n == 0) "Salue quelqu'un : on regarde souvent le profil de qui nous a salué." else null,
            )
            visits.forEachIndexed { i, v ->
                VisitRow(v, hidden = v.hidden || (!plus && i > 0), onGreet = { onGreet(v) })
            }
        }
        val hiddenCount = visits.withIndex().count { (i, v) -> v.hidden || (!plus && i > 0) }
        if (hiddenCount > 0) {
            Column(
                Modifier.fillMaxWidth().background(PlusColors.night).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlusBadge()
                    Text(
                        hiddenVisitsLabel(hiddenCount),
                        style = Kiko.type.bodyStrong,
                        color = PlusColors.text,
                    )
                }
                KikoButton("Essayer Plus $trialDays jours", onTry, Modifier.fillMaxWidth(), style = KikoButtonStyle.Sun)
            }
        }
    }
}

/** L'appel sous les visites floutées : « Vois les 3 autres et salue-les en premier ». */
internal fun hiddenVisitsLabel(count: Int): String =
    when (count) {
        1 -> "Vois qui d'autre est passé et salue en premier"
        else -> "Vois les $count autres et salue-les en premier"
    }

@Composable
private fun VisitRow(
    visit: ProfileVisit,
    hidden: Boolean,
    onGreet: () -> Unit,
) {
    val c = Kiko.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                c.surface,
                RoundedCornerShape(20.dp),
            ).border(2.dp, c.hair, RoundedCornerShape(20.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val blur = if (hidden) Modifier.blur(8.dp) else Modifier
        KikoAvatar(visit.name, blur, size = 48.dp)
        Column(Modifier.weight(1f).then(blur)) {
            val age = visit.age?.let { ", $it" } ?: ""
            Text("${visit.name}$age", style = Kiko.type.name, color = c.ink)
            Text(
                listOfNotNull(visit.city, visit.whenLabel).joinToString(" · "),
                style = Kiko.type.caption,
                color = c.mid,
            )
        }
        if (!hidden) {
            KikoButton("Saluer", onGreet, size = KikoButtonSize.Small, icon = KikoIcons.Wave)
        } else {
            Box(Modifier.size(1.dp))
        }
    }
}
