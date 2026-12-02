package app.kiko.plus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.relief
import app.kiko.ui.theme.Kiko
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Écran 5 · Plus Duo : on apprend en binôme, on paie en binôme. */
@Composable
internal fun PlusDuoScreen(
    me: String,
    partner: String?,
    offer: PlusOffer,
    busy: Boolean,
    error: String?,
    onInvite: () -> Unit,
    onOtherPartner: () -> Unit,
    onClose: () -> Unit,
) {
    val who = partner ?: "un partenaire"
    PlusScaffold(
        onClose = onClose,
        trailing = { PlusTag("Duo") },
        foot = {
            KikoButton(
                if (partner !=
                    null
                ) {
                    "Inviter $partner"
                } else {
                    "Choisir un partenaire"
                },
                if (partner !=
                    null
                ) {
                    onInvite
                } else {
                    onOtherPartner
                },
                Modifier.fillMaxWidth(),
                enabled = !busy,
            )
            if (partner != null) KikoLinkButton("Choisir un autre partenaire", onOtherPartner)
            PlusError(error)
        },
    ) {
        Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
            Row(
                horizontalArrangement = Arrangement.spacedBy((-24).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KikoAvatar(me, Modifier.goldRing(), size = 140.dp)
                KikoAvatar(partner ?: "?", Modifier.goldRing(), size = 140.dp)
            }
            Box(
                Modifier
                    .size(
                        52.dp,
                    ).background(
                        PlusColors.nightBottom,
                        CircleShape,
                    ).padding(5.dp)
                    .background(PlusColors.gold, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(KikoIcons.Plus, contentDescription = null, tint = PlusColors.ink, modifier = Modifier.size(22.dp))
            }
        }
        Text(
            "PLUS DUO",
            style = Kiko.type.label.copy(fontSize = 16.sp, letterSpacing = 0.14.em),
            color = PlusColors.gold,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        PlusHeadline("Apprenez à deux, payez moitié")
        PlusPanel(gold = true) {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    offer.perMonth,
                    style = Kiko.type.display.copy(fontSize = 44.sp, lineHeight = 46.sp),
                    color = PlusColors.gold,
                )
                Column {
                    Text("chacun, par mois", style = Kiko.type.body, color = PlusColors.text)
                    Text(offer.detail, style = Kiko.type.body, color = PlusColors.text)
                }
            }
        }
        PlusCheckLine("Chacun garde son compte et ses conversations.")
        PlusCheckLine(
            "${who.replaceFirstChar {
                it.uppercase()
            }} a Plus dès qu'${if (partner != null) "elle" else "il"} accepte ton invitation.",
        )
        PlusCheckLine("Vous pouvez partager le paiement, ou tu offres sa part.")
    }
}

/** Écran 6 · Offrir Plus à son partenaire, pour le remercier. Paiement unique. */
@Composable
internal fun PlusGiftScreen(
    me: String,
    partner: String,
    corrections: Int?,
    gifts: List<GiftOffer>,
    selected: GiftLength,
    busy: Boolean,
    error: String?,
    onSelect: (GiftLength) -> Unit,
    onGive: () -> Unit,
    onBack: () -> Unit,
) {
    PlusScaffold(
        onClose = onBack,
        back = true,
        title = "Offrir",
        foot = {
            KikoButton("Offrir à $partner", onGive, Modifier.fillMaxWidth(), enabled = !busy)
            PlusError(error)
        },
    ) {
        // La carte cadeau, inclinée.
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .relief(
                    RoundedCornerShape(22.dp),
                    Color(0xFF2A1F1A),
                    Color(0xFF0E0A08),
                    6.dp,
                    borderColor = PlusColors.gold,
                    borderWidth = 2.dp,
                ).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlusWordmark(big = 26.sp, small = 14.sp)
            Text(
                "${selected.title} offert${if (selected.months > 1) "s" else ""}",
                style = Kiko.type.titleSmall,
                color = PlusColors.text,
            )
            Text("de la part de $me", style = Kiko.type.caption, color = PlusColors.textMuted)
        }
        PlusHeadline("Offre Plus à $partner", center = false)
        val thanks = if (corrections != null && corrections > 0) "Elle t'a corrigé $corrections fois. " else ""
        PlusLead("${thanks}Un mois de Plus, c'est une belle façon de dire merci.", center = false)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            gifts.forEach { g ->
                GiftOption(
                    g,
                    selected = g.length == selected,
                    onClick = { onSelect(g.length) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun GiftOption(
    gift: GiftOffer,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(gift.length.title, style = Kiko.type.name, color = if (selected) PlusColors.ink else PlusColors.text)
        Text(gift.price, style = Kiko.type.titleSmall, color = if (selected) PlusColors.primary else PlusColors.text)
        Text(
            "une seule fois",
            style = Kiko.type.caption,
            color = if (selected) Color(0xFF6E6259) else PlusColors.textMuted,
        )
    }
}

/** Écran 7 · Bienvenue dans Plus : la carte de membre et la fin de l'essai. */
@Composable
internal fun PlusWelcomeScreen(
    card: PlusMemberCard,
    trialEndsAt: LocalDate?,
    onProfile: () -> Unit,
    onLater: () -> Unit,
) {
    PlusScaffold(
        onClose = onLater,
        foot = {
            KikoButton("Voir mon profil", onProfile, Modifier.fillMaxWidth())
            KikoLinkButton("Plus tard", onLater)
        },
    ) {
        PlusSpacer(30.dp)
        PlusMembershipCard(card, Modifier.padding(horizontal = 4.dp), tilted = true)
        PlusHeadline("Bienvenue dans Plus !")
        val trial = trialEndsAt?.let { " Ton essai court jusqu'au ${it.longFr()}." } ?: ""
        PlusLead("Ta carte est rangée dans ton profil.$trial")
    }
}

/** Écran 8 · Mon abonnement : tout au même endroit, Résilier visible. */
@Composable
internal fun PlusManageScreen(
    status: PlusStatus,
    offers: PlusOffers,
    impact: PlusImpact,
    onDuo: () -> Unit,
    onChangePlan: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit,
) {
    val offer = status.plan?.let(offers::offer)
    PlusScaffold(onClose = onBack, back = true, title = "Mon abonnement") {
        Column(
            Modifier
                .fillMaxWidth()
                .relief(
                    RoundedCornerShape(26.dp),
                    Color(0xFF3A2A20),
                    PlusColors.goldEdge,
                    6.dp,
                    borderColor = Color(0xFF8A6A2A),
                    borderWidth = 2.dp,
                ).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlusWordmark(big = 26.sp, small = 15.sp, plusColor = PlusColors.text)
            if (offer != null) {
                val line =
                    if (offer.plan ==
                        PlusPlan.Duo
                    ) {
                        "Duo · ${offer.perMonth} chacun par mois"
                    } else {
                        "${offer.plan.title} · ${offer.perMonth} par mois"
                    }
                Text(line, style = Kiko.type.titleSmall, color = PlusColors.text)
            }
            Text(manageSubtitle(status), style = Kiko.type.body, color = PlusColors.textMuted)
        }
        Text(
            "CE QUE PLUS T'A APPORTÉ",
            style = Kiko.type.label.copy(fontSize = 15.sp, letterSpacing = 0.12.em),
            color = PlusColors.gold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ImpactTile(impact.partnersFromTravel, "partenaires grâce au voyage", Modifier.weight(1f))
            ImpactTile(impact.streaksSaved, "séries sauvées", Modifier.weight(1f))
            ImpactTile(impact.greetingsSent, "saluts envoyés", Modifier.weight(1f))
        }
        PlusPanel {
            if (status.plan != PlusPlan.Duo) {
                ManageRow(
                    KikoIcons.Partners,
                    "Passer en Duo",
                    offers.offer(PlusPlan.Duo)?.let {
                        "${it.perMonth} chacun"
                    },
                    onClick = onDuo,
                )
            }
            ManageRow(KikoIcons.Settings, "Changer de formule", null, onClick = onChangePlan)
            if (status.pausedUntil == null && !status.cancelled) {
                ManageRow(
                    KikoIcons.Pause,
                    "Mettre en pause",
                    "jusqu'à ${PlusLimits.MaxPauseMonths} mois",
                    onClick = onPause,
                )
            }
            if (!status.cancelled) {
                ManageRow(
                    KikoIcons.Close,
                    "Résilier",
                    null,
                    destructive = true,
                    last = true,
                    onClick = onCancel,
                )
            }
        }
    }
}

private fun manageSubtitle(status: PlusStatus): String =
    when {
        status.pausedUntil != null -> "En pause. Plus revient le ${status.pausedUntil.longFr()}."
        status.cancelled && status.renewsAt != null ->
            "Résilié. Plus reste actif jusqu'au ${status.renewsAt.shortFrWithYear()}."
        status.trialEndsAt != null && status.renewalPrice != null ->
            "Essai gratuit jusqu'au ${status.trialEndsAt.shortFr()}, puis ${status.renewalPrice}."
        status.renewsAt != null && status.renewalPrice != null ->
            "Prochain paiement : ${status.renewalPrice} le ${status.renewsAt.shortFrWithYear()}"
        else -> "Abonnement actif"
    }

@Composable
private fun ImpactTile(
    value: Int,
    label: String,
    modifier: Modifier,
) {
    Column(
        modifier.background(PlusColors.panel, RoundedCornerShape(20.dp)).padding(vertical = 16.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("$value", style = Kiko.type.title, color = PlusColors.gold)
        Text(label, style = Kiko.type.caption, color = PlusColors.textMuted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ManageRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String?,
    destructive: Boolean = false,
    last: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (destructive) PlusColors.pink else PlusColors.gold
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .selectable(
                    selected = false,
                    role = Role.Button,
                    onClick = onClick,
                ).padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Text(
                label,
                style = Kiko.type.bodyStrong.copy(fontSize = 18.sp),
                color = if (destructive) PlusColors.pink else PlusColors.text,
                modifier = Modifier.weight(1f),
            )
            if (value !=
                null
            ) {
                Text(value, style = Kiko.type.caption.copy(fontSize = 16.sp), color = PlusColors.textSoft)
            }
            Icon(
                KikoIcons.Chevron,
                contentDescription = null,
                tint = PlusColors.textSoft,
                modifier = Modifier.size(18.dp),
            )
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.5.dp).background(PlusColors.panelLine))
    }
}

/** Écran 9 · Avant de résilier : une seule proposition, puis la sortie. Deux boutons de même taille. */
@Composable
internal fun PlusBeforeCancelScreen(
    resumeOn: LocalDate?,
    monthly: PlusOffer?,
    busy: Boolean,
    error: String?,
    choice: CancelAlternative,
    onChoice: (CancelAlternative) -> Unit,
    onConfirmAlternative: () -> Unit,
    onCancelAnyway: () -> Unit,
    onBack: () -> Unit,
) {
    PlusScaffold(
        onClose = onBack,
        back = true,
        foot = {
            KikoButton(
                if (choice ==
                    CancelAlternative.Pause
                ) {
                    "Mettre en pause"
                } else {
                    "Passer au mois"
                },
                onConfirmAlternative,
                Modifier.fillMaxWidth(),
                enabled = !busy,
            )
            KikoButton(
                "Résilier quand même",
                onCancelAnyway,
                Modifier.fillMaxWidth(),
                style = app.kiko.ui.components.KikoButtonStyle.White,
                enabled = !busy,
            )
            PlusError(error)
        },
    ) {
        KikoMascot(size = 150.dp, modifier = Modifier.align(Alignment.CenterHorizontally))
        PlusHeadline("Une pause plutôt qu'un au revoir ?")
        PlusLead("Tes séries, ton carnet et ta carte de membre restent là, quoi que tu choisisses.")
        AlternativeOption(
            "Pause d'un mois",
            "Rien n'est facturé." + (resumeOn?.let { " Plus revient le ${it.longFr()}." } ?: ""),
            selected = choice == CancelAlternative.Pause,
            onClick = { onChoice(CancelAlternative.Pause) },
        )
        if (monthly != null) {
            AlternativeOption(
                "Passer au mois",
                "${monthly.price} sans engagement, arrêt quand tu veux.",
                selected = choice == CancelAlternative.Monthly,
                onClick = { onChoice(CancelAlternative.Monthly) },
            )
        }
    }
}

enum class CancelAlternative { Pause, Monthly }

@Composable
private fun AlternativeOption(
    title: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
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
            .padding(18.dp),
    ) {
        Text(title, style = Kiko.type.name, color = if (selected) PlusColors.ink else PlusColors.text)
        Text(detail, style = Kiko.type.body, color = if (selected) Color(0xFF6E6259) else PlusColors.textMuted)
    }
}
