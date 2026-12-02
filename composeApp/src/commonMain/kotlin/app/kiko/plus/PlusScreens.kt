package app.kiko.plus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.relief
import app.kiko.ui.theme.Kiko
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Écran 1 · Ziko Plus : la mascotte, une phrase, deux formules et un bouton. */
@Composable
internal fun PlusPaywallScreen(
    offers: PlusOffers,
    selected: PlusPlan,
    busy: Boolean,
    error: String?,
    onSelect: (PlusPlan) -> Unit,
    onTry: () -> Unit,
    onRestore: () -> Unit,
    onCompare: () -> Unit,
    onClose: () -> Unit,
    /** Le texte du bouton : l'essai, ou « Changer de formule » depuis Mon abonnement. */
    cta: String = "Essayer ${offers.trialDays} jours gratuits",
) {
    PlusScaffold(
        onClose = onClose,
        trailing = { PlusTopLink("Restaurer", onRestore) },
        foot = {
            KikoButton(cta, onTry, Modifier.fillMaxWidth(), enabled = !busy)
            PlusFine("Annulable à tout moment")
            PlusError(error)
        },
    ) {
        PlusWordmark(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
        GlowingMascot(Modifier.align(Alignment.CenterHorizontally))
        PlusHeadline("Le monde entier, sans limite")
        PlusLead("Traductions et saluts illimités, mode voyage et visites du profil.")
        offers.plans.filter { it.plan != PlusPlan.Duo }.forEach { offer ->
            PlanOption(offer, selected = offer.plan == selected, onClick = { onSelect(offer.plan) })
        }
        KikoLinkButton(
            "Comparer gratuit et Plus",
            onCompare,
            Modifier.align(Alignment.CenterHorizontally),
            color = PlusColors.textMuted,
        )
    }
}

/** La mascotte qui rit, dans une lueur dorée et deux étincelles. */
@Composable
private fun GlowingMascot(modifier: Modifier = Modifier) {
    Box(modifier.size(220.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(210.dp).background(
                Brush.radialGradient(0f to Color(0x66F6B93B), 0.7f to Color(0x00F6B93B)),
                CircleShape,
            ),
        )
        KikoMascot(size = 170.dp, mood = KikoMascotMood.Yay)
        Text(
            "✦",
            color = PlusColors.gold,
            fontSize = 30.sp,
            modifier = Modifier.align(Alignment.TopStart).offset(x = 24.dp, y = 40.dp),
        )
        Text(
            "✦",
            color = PlusColors.gold,
            fontSize = 24.sp,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = (-20).dp, y = 20.dp),
        )
    }
}

/** Une formule à choisir (`.plan`) : crème et liseré or quand elle est choisie. */
@Composable
private fun PlanOption(
    offer: PlusOffer,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().padding(top = if (offer.badge != null) 10.dp else 0.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(
                    if (selected) {
                        Modifier.relief(
                            shape,
                            PlusColors.cream,
                            PlusColors.gold,
                            5.dp,
                            borderColor = PlusColors.gold,
                            borderWidth = 2.5.dp,
                        )
                    } else {
                        Modifier.background(Color(0xFF2A221D), shape).border(2.dp, Color(0xFF3E342D), shape)
                    },
                ).selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(26.dp).border(3.dp, if (selected) PlusColors.primary else Color(0xFF8A7D72), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Box(Modifier.size(11.dp).background(PlusColors.primary, CircleShape))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    offer.plan.title,
                    style = Kiko.type.name.copy(fontSize = 20.sp),
                    color = if (selected) PlusColors.ink else PlusColors.text,
                )
                Text(
                    offer.detail,
                    style = Kiko.type.caption.copy(fontSize = 16.sp),
                    color = if (selected) Color(0xFF6E6259) else PlusColors.textMuted,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    offer.perMonth,
                    style = Kiko.type.titleSmall.copy(fontSize = 25.sp),
                    color = if (selected) PlusColors.primary else PlusColors.text,
                )
                Text(
                    "par mois",
                    style = Kiko.type.caption.copy(fontSize = 16.sp),
                    color = if (selected) Color(0xFF6E6259) else PlusColors.textMuted,
                )
            }
        }
        if (offer.badge != null) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 120.dp, y = (-12).dp)
                    .background(PlusColors.primary, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 3.dp),
            ) {
                Text(
                    offer.badge,
                    style = Kiko.type.captionStrong.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White,
                )
            }
        }
    }
}

/** Écran 2 · Gratuit ou Plus : un tableau honnête, l'essentiel coché des deux côtés. */
@Composable
internal fun PlusCompareScreen(
    trialDays: Int,
    busy: Boolean,
    onTry: () -> Unit,
    onBack: () -> Unit,
) {
    PlusScaffold(
        onClose = onBack,
        back = true,
        trailing = { PlusTag("Plus") },
        foot = { KikoButton("Essayer $trialDays jours gratuits", onTry, Modifier.fillMaxWidth(), enabled = !busy) },
    ) {
        PlusHeadline("L'essentiel reste gratuit", center = false)
        PlusLead("Parler, corriger et être protégé ne seront jamais payants. Plus ajoute du confort.", center = false)
        PlusPanel {
            CompareRow("", Cell.Header("Gratuit"), Cell.Header("Plus"))
            CompareRow("Parler, s'appeler, corriger", Cell.Yes, Cell.Yes)
            CompareRow("Sécurité et signalement", Cell.Yes, Cell.Yes)
            CompareRow("Parcours et notes", Cell.Yes, Cell.Yes)
            CompareRow(
                "Traductions par jour",
                Cell.Text("${PlusLimits.FreeTranslationsPerDay}"),
                Cell.Text("illimitées"),
                tinted = true,
            )
            CompareRow(
                "Saluts par jour",
                Cell.Text("${PlusLimits.FreeGreetingsPerDay}"),
                Cell.Text("illimités"),
                tinted = true,
            )
            CompareRow("Qui a vu ton profil", Cell.Text("le dernier"), Cell.Text("tous"), tinted = true)
            CompareRow(
                "Gels de série",
                Cell.Text("${PlusLimits.FreeStreakFreezesPerMonth} par mois"),
                Cell.Text("${PlusLimits.PlusStreakFreezesPerMonth} par mois"),
                tinted = true,
            )
            CompareRow("Mode voyage", Cell.No, Cell.Yes, tinted = true)
            CompareRow("Badge et carte de membre", Cell.No, Cell.Yes, tinted = true, last = true)
        }
    }
}

private sealed interface Cell {
    data object Yes : Cell

    data object No : Cell

    data class Text(
        val value: String,
    ) : Cell

    data class Header(
        val value: String,
    ) : Cell
}

@Composable
private fun CompareRow(
    label: String,
    free: Cell,
    plus: Cell,
    tinted: Boolean = false,
    last: Boolean = false,
) {
    Column(Modifier.fillMaxWidth().background(if (tinted) Color(0x0FF6B93B) else Color.Transparent)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = Kiko.type.bodyStrong.copy(fontSize = 17.sp),
                color = PlusColors.text,
                modifier = Modifier.weight(1.3f),
            )
            CellView(free, gold = false, Modifier.weight(0.85f))
            CellView(plus, gold = true, Modifier.weight(0.85f))
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.5.dp).background(PlusColors.panelLine))
    }
}

@Composable
private fun CellView(
    cell: Cell,
    gold: Boolean,
    modifier: Modifier,
) {
    val color = if (gold) PlusColors.gold else PlusColors.textMuted
    Box(modifier, contentAlignment = Alignment.Center) {
        when (cell) {
            Cell.Yes -> Icon(KikoIcons.Check, contentDescription = "Oui", tint = color, modifier = Modifier.size(26.dp))
            Cell.No -> Text("–", style = Kiko.type.bodyStrong, color = PlusColors.textMuted)
            is Cell.Text ->
                Text(
                    cell.value,
                    style = Kiko.type.bodyStrong.copy(fontSize = 16.sp),
                    color = color,
                    textAlign = TextAlign.Center,
                )
            is Cell.Header ->
                Text(
                    cell.value.uppercase(),
                    style = Kiko.type.label.copy(fontSize = 14.sp, letterSpacing = 0.1.em),
                    color = color,
                )
        }
    }
}

/** Écran 3 · L'essai, expliqué : vraies dates, vrai montant. */
@Composable
internal fun PlusTrialScreen(
    offer: PlusOffer,
    trialDays: Int,
    today: LocalDate,
    busy: Boolean,
    error: String?,
    onTry: () -> Unit,
    onPlans: () -> Unit,
    onBack: () -> Unit,
) {
    val end = today.plus(DatePeriod(days = trialDays))
    val reminder = end.minus(DatePeriod(days = 2))
    PlusScaffold(
        onClose = onBack,
        back = true,
        trailing = { PlusTag("Plus") },
        foot = {
            KikoButton("Essayer $trialDays jours gratuits", onTry, Modifier.fillMaxWidth(), enabled = !busy)
            KikoLinkButton("Voir les formules", onPlans)
            PlusError(error)
        },
    ) {
        PlusHeadline("Comment marche l'essai", center = false)
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            TimelineStep(
                "Aujourd'hui · ${today.shortFr()}",
                "Tout Plus est débloqué. Tu ne paies rien.",
                KikoIcons.Check,
                line = true,
            )
            TimelineStep(
                reminder.shortFr(),
                "On t'envoie un rappel : l'essai se termine dans 2 jours.",
                KikoIcons.Bell,
                line = true,
            )
            val price =
                if (offer.plan ==
                    PlusPlan.Monthly
                ) {
                    "${offer.price} pour le mois"
                } else {
                    "${offer.price} pour l'année, soit ${offer.perMonth} par mois"
                }
            TimelineStep(end.shortFr(), "$price. Annule avant, sans frais.", KikoIcons.Flame, line = false)
        }
        PlusPanel {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "« J'ai trouvé 4 partenaires à Madrid avant mon voyage. »",
                    style = Kiko.type.bodyStrong.copy(fontSize = 17.sp),
                    color = PlusColors.text,
                )
                Text("Inès, Plus depuis mars", style = Kiko.type.caption, color = PlusColors.textMuted)
            }
        }
    }
}

@Composable
private fun TimelineStep(
    date: String,
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    line: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(44.dp).background(Color(0x33F6B93B), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = PlusColors.gold, modifier = Modifier.size(22.dp))
            }
            if (line) Box(Modifier.width(3.dp).height(36.dp).background(Color(0x55F6B93B)))
        }
        Column(Modifier.weight(1f).padding(top = 8.dp, bottom = 10.dp)) {
            Text(date, style = Kiko.type.bodyStrong.copy(fontSize = 17.sp), color = PlusColors.text)
            Text(text, style = Kiko.type.body, color = PlusColors.textMuted)
        }
    }
}

/** Écran 4 · Découvrir un avantage : ici le mode voyage, plein écran. */
@Composable
internal fun PlusTravelPerkScreen(
    city: String,
    daysUntil: Int,
    learners: Int,
    onContinue: () -> Unit,
    onBack: () -> Unit,
) {
    PlusScaffold(
        onClose = onBack,
        back = true,
        foot = { KikoButton("Continuer", onContinue, Modifier.fillMaxWidth()) },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF3A2A20), Color(0xFF2A1F1A)))),
        ) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    city.uppercase(),
                    style = Kiko.type.label.copy(fontSize = 16.sp, letterSpacing = 0.2.em),
                    color = PlusColors.gold,
                )
                KikoMascot(size = 110.dp)
                Box(
                    Modifier
                        .background(
                            PlusColors.cream,
                            RoundedCornerShape(14.dp),
                        ).padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text("Toi, dans $daysUntil jours", style = Kiko.type.captionStrong, color = PlusColors.ink)
                }
            }
        }
        Text(
            "MODE VOYAGE",
            style = Kiko.type.label.copy(fontSize = 15.sp, letterSpacing = 0.12.em),
            color = PlusColors.gold,
        )
        PlusHeadline("Fais-toi des amis à $city avant d'y être", center = false)
        PlusLead(
            "Ton profil apparaît là-bas une semaine avant ton arrivée. $learners personnes y apprennent le français.",
            center = false,
        )
    }
}
