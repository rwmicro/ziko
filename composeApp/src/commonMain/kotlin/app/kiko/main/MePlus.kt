package app.kiko.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.chats.SheetOverlay
import app.kiko.plus.GreetingLimitSheet
import app.kiko.plus.PlusBadge
import app.kiko.plus.PlusCardBand
import app.kiko.plus.PlusController
import app.kiko.plus.PlusFlow
import app.kiko.plus.PlusLimits
import app.kiko.plus.PlusProfile
import app.kiko.plus.PlusRoute
import app.kiko.plus.TravelModeSheet
import app.kiko.plus.goldRing
import app.kiko.plus.memberCard
import app.kiko.plus.untilHour
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMenuRow
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.theme.Kiko
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Plus dans l'onglet Moi (maquette 10). Membre : l'anneau doré, le badge et la carte rangée
 * en bandeau, sans bloc publicitaire. Sinon : trois lignes sobres qui mènent aux écrans Plus.
 */
@OptIn(ExperimentalTime::class)
@Composable
internal fun PlusSection(
    plus: PlusController,
    profile: PlusProfile,
    onPlus: (PlusRoute) -> Unit,
    onTravel: () -> Unit,
) {
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    val card = memberCard(profile, plus.status, today)
    // Un partenaire à qui offrir Plus (maquette 6), s'il y en a un.
    val giftTo = profile.partnerId?.let { id -> profile.partnerName?.let { PlusRoute.Gift(id, it) } }
    val visits = plus.visits.size
    val visitsLabel = if (visits == 0) null else "$visits cette semaine"
    if (plus.isMember) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KikoAvatar(card.firstName, Modifier.goldRing(3.dp), size = 56.dp)
                Text(card.firstName, style = Kiko.type.name, color = Kiko.colors.ink)
                PlusBadge()
            }
            KikoSectionLabel("Ma carte Plus")
            PlusCardBand(card, onClick = { onPlus(PlusRoute.Card) })
            KikoCard(contentPadding = PaddingValues(horizontal = 16.dp)) {
                KikoMenuRow(
                    "Visites du profil",
                    icon = KikoIcons.Partners,
                    value = visitsLabel,
                    onClick = { onPlus(PlusRoute.Visits) },
                )
                val plan = plus.status.plan?.let { "Plus · ${it.title}" } ?: "Plus"
                KikoMenuRow(
                    "Mon abonnement",
                    icon = KikoIcons.Settings,
                    value = plan,
                    onClick = { onPlus(PlusRoute.Manage) },
                )
                KikoMenuRow("Mode voyage", icon = KikoIcons.Flag, onClick = onTravel)
                giftTo?.let {
                    KikoMenuRow(
                        "Offrir Plus à ${it.partnerName}",
                        icon = KikoIcons.Plus,
                        onClick = { onPlus(it) },
                    )
                }
            }
        }
    } else {
        KikoCard(contentPadding = PaddingValues(horizontal = 16.dp)) {
            Row(
                Modifier.padding(top = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Ziko", style = Kiko.type.name, color = Kiko.colors.ink)
                PlusBadge()
            }
            KikoMenuRow(
                "Essayer Plus",
                icon = KikoIcons.Trophy,
                value = "${plus.offers.trialDays} jours gratuits",
                onClick = { onPlus(PlusRoute.Paywall) },
            )
            KikoMenuRow(
                "Visites du profil",
                icon = KikoIcons.Partners,
                value = visitsLabel,
                onClick = { onPlus(PlusRoute.Visits) },
            )
            KikoMenuRow("Mode voyage", icon = KikoIcons.Flag, onClick = onTravel)
            giftTo?.let {
                KikoMenuRow(
                    "Offrir Plus à ${it.partnerName}",
                    icon = KikoIcons.Plus,
                    onClick = { onPlus(it) },
                )
            }
        }
    }
}

/** Ce qui s'ouvre par-dessus l'app connectée pour Plus. */
internal class PlusUiState {
    var route by mutableStateOf<PlusRoute?>(null)
    var greetingLimit by mutableStateOf(false)
    var travel by mutableStateOf(false)
}

/**
 * Les fenêtres Plus de l'app connectée : la limite de saluts (maquette 11), le mode voyage
 * (maquette 13), puis les écrans Plus en plein écran, par-dessus les onglets.
 */
@OptIn(ExperimentalTime::class)
@Composable
internal fun BoxScope.PlusLayer(
    ui: PlusUiState,
    plus: PlusController,
    profile: PlusProfile,
    incomingRequests: Int,
    onFindPartners: () -> Unit,
) {
    if (ui.greetingLimit) {
        SheetOverlay(onDismiss = { ui.greetingLimit = false }) {
            val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
            GreetingLimitSheet(
                nextIn = untilHour(now, PlusLimits.GreetingsResetHour),
                pendingRequests = incomingRequests,
                trialDays = plus.offers.trialDays,
                onTry = {
                    ui.greetingLimit = false
                    ui.route = PlusRoute.Paywall
                },
                onWait = { ui.greetingLimit = false },
            )
        }
    }
    if (ui.travel) {
        SheetOverlay(onDismiss = { ui.travel = false }) {
            TravelModeSheet(
                destination = TRAVEL_CITY,
                dates = "dans 3 semaines",
                partners = TRAVEL_PARTNERS,
                plus = plus.isMember,
                onUnlock = {
                    ui.travel = false
                    if (!plus.isMember) {
                        ui.route =
                            PlusRoute.TravelPerk(TRAVEL_CITY, daysUntil = 21, learners = TRAVEL_PARTNERS)
                    }
                },
                onLater = { ui.travel = false },
            )
        }
    }
    ui.route?.let { route ->
        PlusFlow(
            controller = plus,
            start = route,
            profile = profile,
            onClose = { ui.route = null },
            onFindPartners = {
                ui.route = null
                onFindPartners()
            },
        )
    }
}

/** Exemple des maquettes, en attendant le choix de la destination et le compte côté serveur. */
private const val TRAVEL_CITY = "Jakarta"
private const val TRAVEL_PARTNERS = 86
