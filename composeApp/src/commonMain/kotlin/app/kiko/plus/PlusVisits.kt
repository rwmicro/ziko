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
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.common_back
import app.kiko.resources.common_greet
import app.kiko.resources.plus_hidden_visitor
import app.kiko.resources.plus_try_days
import app.kiko.resources.visits_count
import app.kiko.resources.visits_hidden_many
import app.kiko.resources.visits_hidden_one
import app.kiko.resources.visits_none
import app.kiko.resources.visits_none_hint
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoScreenTitle
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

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
            KikoLinkButton(stringResource(Res.string.common_back), onBack, color = c.mid)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val n = visits.size
            KikoScreenTitle(
                if (n == 0) stringResource(
                    Res.string.visits_none,
                ) else pluralStringResource(Res.plurals.visits_count, n, n),
                subtitle = if (n == 0) stringResource(Res.string.visits_none_hint) else null,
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
                        hiddenVisitsLabel(hiddenCount).text(),
                        style = Kiko.type.bodyStrong,
                        color = PlusColors.text,
                    )
                }
                KikoButton(
                    stringResource(Res.string.plus_try_days, trialDays),
                    onTry,
                    Modifier.fillMaxWidth(),
                    style = KikoButtonStyle.Sun,
                )
            }
        }
    }
}

/** L'appel sous les visites floutées : « Vois les 3 autres et salue-les en premier ». */
internal fun hiddenVisitsLabel(count: Int): UiText =
    when (count) {
        1 -> Res.string.visits_hidden_one.ui()
        else -> Res.string.visits_hidden_many.ui(count)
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
            val name = if (visit.name == HIDDEN_VISITOR_NAME) stringResource(
                Res.string.plus_hidden_visitor,
            ) else visit.name
            Text("$name$age", style = Kiko.type.name, color = c.ink)
            Text(
                listOfNotNull(visit.city, visit.whenLabel).joinToString(" · "),
                style = Kiko.type.caption,
                color = c.mid,
            )
        }
        if (!hidden) {
            KikoButton(
                stringResource(Res.string.common_greet),
                onGreet,
                size = KikoButtonSize.Small,
                icon = KikoIcons.Wave,
            )
        } else {
            Box(Modifier.size(1.dp))
        }
    }
}
