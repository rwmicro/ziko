package app.kiko.main

import app.kiko.data.describe
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.chats.SheetOverlay
import app.kiko.notifications.LocalStore
import app.kiko.notifications.WidgetStreak
import app.kiko.plus.GreetingLimitSheet
import app.kiko.plus.PerksService
import app.kiko.plus.PlusBadge
import app.kiko.plus.PlusCardBand
import app.kiko.plus.PlusController
import app.kiko.plus.PlusFlow
import app.kiko.plus.PlusLimits
import app.kiko.plus.PlusProfile
import app.kiko.plus.PlusRoute
import app.kiko.plus.StreakDangerSheet
import app.kiko.plus.TravelModeSheet
import app.kiko.plus.TravelPlan
import app.kiko.plus.TravelWhen
import app.kiko.plus.goldRing
import app.kiko.plus.memberCard
import app.kiko.plus.untilHour
import app.kiko.resources.Res
import app.kiko.resources.plus_free_days
import app.kiko.resources.plus_gift_to
import app.kiko.resources.plus_my_card
import app.kiko.resources.plus_my_subscription
import app.kiko.resources.plus_plan_value
import app.kiko.resources.plus_profile_visits
import app.kiko.resources.plus_travel_mode
import app.kiko.resources.plus_try
import app.kiko.resources.plus_visits_week
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMenuRow
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.theme.Kiko
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.stringResource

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
    val visitsLabel = if (visits == 0) null else stringResource(Res.string.plus_visits_week, visits)
    if (plus.isMember) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KikoAvatar(card.firstName, Modifier.goldRing(3.dp), size = 56.dp)
                Text(card.firstName, style = Kiko.type.name, color = Kiko.colors.ink)
                PlusBadge()
            }
            KikoSectionLabel(stringResource(Res.string.plus_my_card))
            PlusCardBand(card, onClick = { onPlus(PlusRoute.Card) })
            KikoCard(contentPadding = PaddingValues(horizontal = 16.dp)) {
                KikoMenuRow(
                    stringResource(Res.string.plus_profile_visits),
                    icon = KikoIcons.Partners,
                    value = visitsLabel,
                    onClick = { onPlus(PlusRoute.Visits) },
                )
                val plan = plus.status.plan?.let { stringResource(
                    Res.string.plus_plan_value,
                    stringResource(it.title),
                ) } ?: "Plus"
                KikoMenuRow(
                    stringResource(Res.string.plus_my_subscription),
                    icon = KikoIcons.Settings,
                    value = plan,
                    onClick = { onPlus(PlusRoute.Manage) },
                )
                KikoMenuRow(stringResource(Res.string.plus_travel_mode), icon = KikoIcons.Flag, onClick = onTravel)
                giftTo?.let {
                    KikoMenuRow(
                        stringResource(Res.string.plus_gift_to, it.partnerName),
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
                stringResource(Res.string.plus_try),
                icon = KikoIcons.Trophy,
                value = stringResource(Res.string.plus_free_days, plus.offers.trialDays),
                onClick = { onPlus(PlusRoute.Paywall) },
            )
            KikoMenuRow(
                stringResource(Res.string.plus_profile_visits),
                icon = KikoIcons.Partners,
                value = visitsLabel,
                onClick = { onPlus(PlusRoute.Visits) },
            )
            KikoMenuRow(stringResource(Res.string.plus_travel_mode), icon = KikoIcons.Flag, onClick = onTravel)
            giftTo?.let {
                KikoMenuRow(
                    stringResource(Res.string.plus_gift_to, it.partnerName),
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
    var streakDanger by mutableStateOf<WidgetStreak?>(null)

    /** Voyage choisi avant de prendre Plus : enregistré dès que l'abonnement est ouvert. */
    var pendingTravel by mutableStateOf<TravelPlan?>(null)
}

/** La série à sauver ce soir : en attente de ma réponse, à partir de 21 h, une fois par jour. */
internal fun shouldWarnStreak(
    streak: WidgetStreak?,
    now: LocalDateTime,
    lastWarnedDay: String?,
): Boolean =
    streak != null &&
        streak.waitingForMe &&
        streak.days >= 2 &&
        now.hour >= STREAK_WARNING_HOUR &&
        lastWarnedDay != now.date.toString()

/**
 * Les fenêtres Plus de l'app connectée : la limite de saluts (maquette 11), la série en danger
 * (maquette 12), le mode voyage (maquette 13), puis les écrans Plus en plein écran.
 */
@OptIn(ExperimentalTime::class)
@Composable
internal fun BoxScope.PlusLayer(
    ui: PlusUiState,
    plus: PlusController,
    perks: PerksService,
    profile: PlusProfile,
    incomingRequests: Int,
    streak: WidgetStreak?,
    onFindPartners: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onStreakSaved: () -> Unit,
) {
    val zone = TimeZone.currentSystemDefault()
    LaunchedEffect(streak) {
        while (true) {
            val now = Clock.System.now().toLocalDateTime(zone)
            if (ui.streakDanger == null && shouldWarnStreak(streak, now, LocalStore.get(STREAK_WARNED_KEY))) {
                LocalStore.set(STREAK_WARNED_KEY, now.date.toString())
                ui.streakDanger = streak
            }
            delay(STREAK_CHECK_MS)
        }
    }
    // Le voyage choisi avant l'achat part dès que Plus est ouvert.
    LaunchedEffect(plus.isMember, ui.pendingTravel) {
        val pending = ui.pendingTravel ?: return@LaunchedEffect
        if (plus.isMember && runCatching { perks.setTravel(pending.city, pending.arrives) }.isSuccess) {
            ui.pendingTravel = null
        }
    }
    if (ui.greetingLimit) {
        SheetOverlay(onDismiss = { ui.greetingLimit = false }) {
            val now = Clock.System.now().toLocalDateTime(zone)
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
    ui.streakDanger?.let { danger ->
        StreakDangerLayer(ui, danger, plus.isMember, perks, onOpenConversation, onStreakSaved)
    }
    if (ui.travel) TravelLayer(ui, plus, perks)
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

// Une erreur du serveur s'affiche dans la feuille, quelle qu'elle soit.
@Suppress("TooGenericExceptionCaught")
@OptIn(ExperimentalTime::class)
@Composable
private fun BoxScope.StreakDangerLayer(
    ui: PlusUiState,
    danger: WidgetStreak,
    member: Boolean,
    perks: PerksService,
    onOpenConversation: (String) -> Unit,
    onStreakSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var freezes by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(danger) { freezes = runCatching { perks.freezesLeft() }.getOrNull() }
    SheetOverlay(onDismiss = { if (!busy) ui.streakDanger = null }) {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        StreakDangerSheet(
            partner = danger.partnerName,
            days = danger.days,
            clock = "${now.hour}:${now.minute.toString().padStart(2, '0')}",
            freezesLeft = freezes ?: 0,
            plus = member,
            busy = busy,
            error = error,
            onWrite = {
                ui.streakDanger = null
                onOpenConversation(danger.conversationId)
            },
            onFreeze = {
                scope.launch {
                    busy = true
                    error = null
                    try {
                        freezes = perks.useFreeze(danger.conversationId)
                        ui.streakDanger = null
                        onStreakSaved()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = e.describe()
                    } finally {
                        busy = false
                    }
                }
            },
        )
    }
}

/** Maquette 13 : la destination et l'arrivée choisies par la personne, et le vrai nombre de partenaires. */
@Suppress("TooGenericExceptionCaught")
@OptIn(ExperimentalTime::class)
@Composable
private fun BoxScope.TravelLayer(
    ui: PlusUiState,
    plus: PlusController,
    perks: PerksService,
) {
    val scope = rememberCoroutineScope()
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    var city by remember { mutableStateOf(ui.pendingTravel?.city.orEmpty()) }
    var arrival by remember { mutableStateOf(TravelWhen.ThreeWeeks) }
    var active by remember { mutableStateOf(false) }
    var partners by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        runCatching { perks.travel() }.getOrNull()?.let { current ->
            city = current.city
            val daysAway = (current.arrives.toEpochDays() - today.toEpochDays()).toInt()
            arrival = TravelWhen.entries.minBy { abs(it.days - daysAway) }
            active = true
        }
    }
    LaunchedEffect(city) {
        partners = null
        if (city.isBlank()) return@LaunchedEffect
        delay(TRAVEL_COUNT_DEBOUNCE_MS)
        partners = runCatching { perks.travelPartners(city.trim()) }.getOrNull()
    }
    val save: (String?) -> Unit = { destination ->
        scope.launch {
            busy = true
            error = null
            try {
                perks.setTravel(destination, destination?.let { today.plus(DatePeriod(days = arrival.days)) })
                ui.travel = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.describe()
            } finally {
                busy = false
            }
        }
    }
    SheetOverlay(onDismiss = { if (!busy) ui.travel = false }) {
        TravelModeSheet(
            destination = city,
            onDestination = { city = it },
            arrival = arrival,
            onArrival = { arrival = it },
            partners = partners,
            plus = plus.isMember,
            active = active,
            busy = busy,
            error = error,
            onUnlock = {
                val destination = city.trim()
                if (plus.isMember) {
                    save(destination)
                } else {
                    ui.pendingTravel = TravelPlan(destination, today.plus(DatePeriod(days = arrival.days)))
                    ui.travel = false
                    ui.route = PlusRoute.TravelPerk(destination, daysUntil = arrival.days, learners = partners ?: 0)
                }
            },
            onStop = { save(null) },
            onLater = { ui.travel = false },
        )
    }
}

private const val STREAK_WARNING_HOUR = 21
private const val STREAK_WARNED_KEY = "plus.streak_warned_day"
private const val STREAK_CHECK_MS = 60_000L
private const val TRAVEL_COUNT_DEBOUNCE_MS = 400L
