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
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.cancel_anyway
import app.kiko.resources.cancel_headline
import app.kiko.resources.cancel_lead
import app.kiko.resources.cancel_monthly_detail
import app.kiko.resources.cancel_nothing_billed
import app.kiko.resources.cancel_nothing_billed_until
import app.kiko.resources.cancel_pause_month
import app.kiko.resources.cancel_switch_monthly
import app.kiko.resources.common_later
import app.kiko.resources.duo_choose_other
import app.kiko.resources.duo_choose_partner
import app.kiko.resources.duo_each_per_month
import app.kiko.resources.duo_headline
import app.kiko.resources.duo_invite
import app.kiko.resources.duo_kicker
import app.kiko.resources.duo_own_account
import app.kiko.resources.duo_partner_gets
import app.kiko.resources.duo_share_payment
import app.kiko.resources.duo_your_partner
import app.kiko.resources.gift_corrected_times
import app.kiko.resources.gift_from
import app.kiko.resources.gift_give_to
import app.kiko.resources.gift_headline
import app.kiko.resources.gift_offered
import app.kiko.resources.gift_once
import app.kiko.resources.gift_thanks
import app.kiko.resources.gift_title
import app.kiko.resources.impact_greetings
import app.kiko.resources.impact_streaks
import app.kiko.resources.impact_travel
import app.kiko.resources.manage_active
import app.kiko.resources.manage_cancel
import app.kiko.resources.manage_cancelled
import app.kiko.resources.manage_duo_line
import app.kiko.resources.manage_each
import app.kiko.resources.manage_go_duo
import app.kiko.resources.manage_impact
import app.kiko.resources.manage_next_payment
import app.kiko.resources.manage_pause
import app.kiko.resources.manage_pause_up_to
import app.kiko.resources.manage_paused
import app.kiko.resources.manage_plan_line
import app.kiko.resources.manage_trial
import app.kiko.resources.plus_change_plan
import app.kiko.resources.plus_my_subscription
import app.kiko.resources.welcome_plus_card
import app.kiko.resources.welcome_plus_card_trial
import app.kiko.resources.welcome_plus_profile
import app.kiko.resources.welcome_plus_title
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
import org.jetbrains.compose.resources.stringResource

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
        PlusScaffold(
        onClose = onClose,
        trailing = { PlusTag("Duo") },
        foot = {
            KikoButton(
                if (partner != null) {
                    stringResource(Res.string.duo_invite, partner)
                } else {
                    stringResource(Res.string.duo_choose_partner)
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
            if (partner != null) KikoLinkButton(stringResource(Res.string.duo_choose_other), onOtherPartner)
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
            stringResource(Res.string.duo_kicker),
            style = Kiko.type.label.copy(fontSize = 16.sp, letterSpacing = 0.14.em),
            color = PlusColors.gold,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        PlusHeadline(stringResource(Res.string.duo_headline))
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
                    Text(stringResource(Res.string.duo_each_per_month), style = Kiko.type.body, color = PlusColors.text)
                    Text(offer.detail.text(), style = Kiko.type.body, color = PlusColors.text)
                }
            }
        }
        PlusCheckLine(stringResource(Res.string.duo_own_account))
        PlusCheckLine(
            stringResource(Res.string.duo_partner_gets, partner ?: stringResource(Res.string.duo_your_partner)),
        )
        PlusCheckLine(stringResource(Res.string.duo_share_payment))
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
        title = stringResource(Res.string.gift_title),
        foot = {
            KikoButton(
                stringResource(Res.string.gift_give_to, partner),
                onGive,
                Modifier.fillMaxWidth(),
                enabled = !busy,
            )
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
                stringResource(Res.string.gift_offered, stringResource(selected.title)),
                style = Kiko.type.titleSmall,
                color = PlusColors.text,
            )
            Text(stringResource(Res.string.gift_from, me), style = Kiko.type.caption, color = PlusColors.textMuted)
        }
        PlusHeadline(stringResource(Res.string.gift_headline, partner), center = false)
        val lead = if (corrections != null && corrections > 0) {
            stringResource(Res.string.gift_corrected_times, partner, corrections)
        } else {
            stringResource(Res.string.gift_thanks)
        }
        PlusLead(lead, center = false)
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
        Text(
            stringResource(gift.length.title),
            style = Kiko.type.name,
            color = if (selected) PlusColors.ink else PlusColors.text,
        )
        Text(gift.price, style = Kiko.type.titleSmall, color = if (selected) PlusColors.primary else PlusColors.text)
        Text(
            stringResource(Res.string.gift_once),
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
            KikoButton(stringResource(Res.string.welcome_plus_profile), onProfile, Modifier.fillMaxWidth())
            KikoLinkButton(stringResource(Res.string.common_later), onLater)
        },
    ) {
        PlusSpacer(30.dp)
        PlusMembershipCard(card, Modifier.padding(horizontal = 4.dp), tilted = true)
        PlusHeadline(stringResource(Res.string.welcome_plus_title))
        PlusLead(
            trialEndsAt?.let { stringResource(Res.string.welcome_plus_card_trial, it.longFr()) }
                ?: stringResource(Res.string.welcome_plus_card),
        )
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
    PlusScaffold(onClose = onBack, back = true, title = stringResource(Res.string.plus_my_subscription)) {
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
                    if (offer.plan == PlusPlan.Duo) {
                        stringResource(Res.string.manage_duo_line, offer.perMonth)
                    } else {
                        stringResource(Res.string.manage_plan_line, stringResource(offer.plan.title), offer.perMonth)
                    }
                Text(line, style = Kiko.type.titleSmall, color = PlusColors.text)
            }
            Text(manageSubtitle(status), style = Kiko.type.body, color = PlusColors.textMuted)
        }
        Text(
            stringResource(Res.string.manage_impact),
            style = Kiko.type.label.copy(fontSize = 15.sp, letterSpacing = 0.12.em),
            color = PlusColors.gold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ImpactTile(impact.partnersFromTravel, stringResource(Res.string.impact_travel), Modifier.weight(1f))
            ImpactTile(impact.streaksSaved, stringResource(Res.string.impact_streaks), Modifier.weight(1f))
            ImpactTile(impact.greetingsSent, stringResource(Res.string.impact_greetings), Modifier.weight(1f))
        }
        PlusPanel {
            if (status.plan != PlusPlan.Duo) {
                ManageRow(
                    KikoIcons.Partners,
                    stringResource(Res.string.manage_go_duo),
                    offers.offer(PlusPlan.Duo)?.let {
                        stringResource(Res.string.manage_each, it.perMonth)
                    },
                    onClick = onDuo,
                )
            }
            ManageRow(KikoIcons.Settings, stringResource(Res.string.plus_change_plan), null, onClick = onChangePlan)
            if (status.pausedUntil == null && !status.cancelled) {
                ManageRow(
                    KikoIcons.Pause,
                    stringResource(Res.string.manage_pause),
                    stringResource(Res.string.manage_pause_up_to, PlusLimits.MaxPauseMonths),
                    onClick = onPause,
                )
            }
            if (!status.cancelled) {
                ManageRow(
                    KikoIcons.Close,
                    stringResource(Res.string.manage_cancel),
                    null,
                    destructive = true,
                    last = true,
                    onClick = onCancel,
                )
            }
        }
    }
}

@Composable
private fun manageSubtitle(status: PlusStatus): String =
    when {
        status.pausedUntil != null -> stringResource(Res.string.manage_paused, status.pausedUntil.longFr())
        status.cancelled && status.renewsAt != null ->
            stringResource(Res.string.manage_cancelled, status.renewsAt.shortFrWithYear())
        status.trialEndsAt != null && status.renewalPrice != null ->
            stringResource(Res.string.manage_trial, status.trialEndsAt.shortFr(), status.renewalPrice)
        status.renewsAt != null && status.renewalPrice != null ->
            stringResource(Res.string.manage_next_payment, status.renewalPrice, status.renewsAt.shortFrWithYear())
        else -> stringResource(Res.string.manage_active)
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
                if (choice == CancelAlternative.Pause) {
                    stringResource(Res.string.manage_pause)
                } else {
                    stringResource(Res.string.cancel_switch_monthly)
                },
                onConfirmAlternative,
                Modifier.fillMaxWidth(),
                enabled = !busy,
            )
            KikoButton(
                stringResource(Res.string.cancel_anyway),
                onCancelAnyway,
                Modifier.fillMaxWidth(),
                style = app.kiko.ui.components.KikoButtonStyle.White,
                enabled = !busy,
            )
            PlusError(error)
        },
    ) {
        KikoMascot(size = 150.dp, modifier = Modifier.align(Alignment.CenterHorizontally))
        PlusHeadline(stringResource(Res.string.cancel_headline))
        PlusLead(stringResource(Res.string.cancel_lead))
        AlternativeOption(
            stringResource(Res.string.cancel_pause_month),
            resumeOn?.let { stringResource(Res.string.cancel_nothing_billed_until, it.longFr()) }
                ?: stringResource(Res.string.cancel_nothing_billed),
            selected = choice == CancelAlternative.Pause,
            onClick = { onChoice(CancelAlternative.Pause) },
        )
        if (monthly != null) {
            AlternativeOption(
                stringResource(Res.string.cancel_switch_monthly),
                stringResource(Res.string.cancel_monthly_detail, monthly.price),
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
