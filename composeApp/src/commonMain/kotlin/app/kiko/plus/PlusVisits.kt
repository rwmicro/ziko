package app.kiko.plus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoCircleButton
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Écran 14 · Qui a vu ton profil : le dernier visiteur en clair dans une carte mise en avant,
 * les visiteurs verrouillés réunis dans une carte groupée floutée avec badge PLUS, et un encart
 * flottant arrondi en bas pour débloquer Ziko Plus.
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
    val indexed = visits.withIndex()
    val visibleVisits = indexed.filter { (i, v) -> !(v.hidden || (!plus && i > 0)) }.map { it.value }
    val hiddenVisits = indexed.filter { (i, v) -> v.hidden || (!plus && i > 0) }.map { it.value }

    KikoBackHandler(onBack = onBack)

    Column(Modifier.fillMaxSize().background(c.paper).safeDrawingPadding().kikoCentered()) {
        // En-tête moderne : bouton retour circulaire + compteur de vues discret
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KikoCircleButton(
                icon = KikoIcons.Back,
                contentDescription = stringResource(Res.string.common_back),
                onClick = onBack,
            )
            Spacer(Modifier.weight(1f))
            if (visits.isNotEmpty()) {
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(c.sunLight)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(KikoIcons.Eye, contentDescription = null, tint = c.sunInk, modifier = Modifier.size(16.dp))
                    Text(
                        visits.size.toString(),
                        style = Kiko.type.captionStrong,
                        color = c.sunInk,
                    )
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (visits.isEmpty()) {
                Box(Modifier.padding(top = 24.dp)) {
                    KikoEmptyState(
                        title = stringResource(Res.string.visits_none),
                        message = stringResource(Res.string.visits_none_hint),
                    )
                }
            } else {
                Text(
                    pluralStringResource(Res.plurals.visits_count, visits.size, visits.size),
                    style = Kiko.type.title.copy(fontSize = 26.sp, lineHeight = 31.sp),
                    color = c.ink,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )

                // Visiteurs visibles : cartes individuelles claires avec bouton Saluer
                visibleVisits.forEach { visit ->
                    KikoCard(Modifier.fillMaxWidth()) {
                        VisibleVisitRow(visit, onGreet = { onGreet(visit) })
                    }
                }

                // Visiteurs verrouillés : regroupés dans une seule carte soignée avec badge PLUS
                if (hiddenVisits.isNotEmpty()) {
                    KikoCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            hiddenVisits.forEachIndexed { idx, visit ->
                                LockedVisitRow(visit, onClick = onTry)
                                if (idx < hiddenVisits.lastIndex) {
                                    HorizontalDivider(
                                        color = c.hair,
                                        thickness = 0.75.dp,
                                        modifier = Modifier.padding(start = 74.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Carte flottante arrondie Ziko Plus (remplace l'ancien bloc noir brut collé au bord)
        if (hiddenVisits.isNotEmpty()) {
            val shape = RoundedCornerShape(24.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .clip(shape)
                    .background(PlusColors.night)
                    .border(1.dp, PlusColors.gold.copy(alpha = 0.28f), shape)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PlusBadge()
                    Text(
                        hiddenVisitsLabel(hiddenVisits.size).text(),
                        style = Kiko.type.bodyStrong.copy(fontSize = 14.5.sp, lineHeight = 19.sp),
                        color = PlusColors.text,
                        modifier = Modifier.weight(1f),
                    )
                }
                KikoButton(
                    text = stringResource(Res.string.plus_try_days, trialDays),
                    onClick = onTry,
                    modifier = Modifier.fillMaxWidth(),
                    style = KikoButtonStyle.Sun,
                    keepCase = true,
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
private fun VisibleVisitRow(
    visit: ProfileVisit,
    onGreet: () -> Unit,
) {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KikoAvatar(visit.name, size = 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val age = visit.age?.let { ", $it" } ?: ""
            Text(
                "${visit.name}$age",
                style = Kiko.type.bodyStrong.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                color = c.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(visit.city, visit.whenLabel).joinToString(" · "),
                style = Kiko.type.caption,
                color = c.mid,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        KikoButton(
            text = stringResource(Res.string.common_greet),
            onClick = onGreet,
            size = KikoButtonSize.Small,
            icon = KikoIcons.Wave,
            keepCase = true,
        )
    }
}

@Composable
private fun LockedVisitRow(
    visit: ProfileVisit,
    onClick: () -> Unit,
) {
    val c = Kiko.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KikoAvatar(visit.name, Modifier.blur(7.dp), size = 46.dp)
        Column(Modifier.weight(1f).blur(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val age = visit.age?.let { ", $it" } ?: ""
            val name =
                if (visit.name == HIDDEN_VISITOR_NAME) {
                    stringResource(Res.string.plus_hidden_visitor)
                } else {
                    visit.name
                }
            Text("$name$age", style = Kiko.type.bodyStrong, color = c.ink, maxLines = 1)
            Text(
                listOfNotNull(visit.city, visit.whenLabel).joinToString(" · "),
                style = Kiko.type.caption,
                color = c.mid,
                maxLines = 1,
            )
        }
        KikoTag("PLUS", style = KikoTagStyle.Sun)
    }
}
