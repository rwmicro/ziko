package app.kiko.plus

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.describe
import app.kiko.i18n.load
import app.kiko.resources.Res
import app.kiko.resources.err_store_no_answer
import app.kiko.resources.plus_change_plan
import app.kiko.resources.plus_member_since_long
import app.kiko.resources.plus_my_card
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Les écrans de Ziko Plus, dans l'ordre des maquettes. */
sealed interface PlusRoute {
    data object Paywall : PlusRoute

    data object Compare : PlusRoute

    data class Trial(
        val plan: PlusPlan,
    ) : PlusRoute

    data class TravelPerk(
        val city: String,
        val daysUntil: Int,
        val learners: Int,
    ) : PlusRoute

    data object Duo : PlusRoute

    data class Gift(
        val partnerId: String,
        val partnerName: String,
    ) : PlusRoute

    data object Welcome : PlusRoute

    data object Card : PlusRoute

    data object Manage : PlusRoute

    data object ChangePlan : PlusRoute

    data object BeforeCancel : PlusRoute

    data object Visits : PlusRoute
}

/** Qui regarde les écrans Plus : son prénom, sa paire de langues et un partenaire à inviter. */
data class PlusProfile(
    val firstName: String,
    val nativeCode: String,
    val targetCode: String,
    val level: String? = null,
    val partnerId: String? = null,
    val partnerName: String? = null,
)

/**
 * L'état de l'abonnement pour toute l'app : offres, statut, avantages, et l'achat en cours.
 * Une erreur du magasin s'affiche sous les boutons, jamais dans une fenêtre système.
 */
class PlusController(
    private val service: SubscriptionService,
    private val scope: CoroutineScope,
    /** Les vraies visites du profil, lues sur le serveur ; null : celles du service d'abonnement (démo). */
    private val visitsSource: (suspend () -> List<ProfileVisit>)? = null,
) {
    var offers by mutableStateOf(ProposedOffers)
        private set
    var status by mutableStateOf(PlusStatus())
        private set
    var impact by mutableStateOf(PlusImpact())
        private set
    var visits by mutableStateOf(emptyList<ProfileVisit>())
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    val isMember: Boolean get() = status.isMember

    suspend fun load() {
        runCatching { offers = service.offers() }
        runCatching { status = service.status() }
        val perks = runCatching { service.perks() }.getOrNull()
        perks?.let { impact = it.impact }
        val source = visitsSource
        if (source == null) {
            perks?.let { visits = it.visits }
        } else {
            runCatching { source() }.onSuccess { visits = it }
        }
    }

    fun clearError() {
        error = null
    }

    /** Lance un appel au magasin ; [then] reçoit la main si tout s'est bien passé. */
    fun run(
        block: suspend SubscriptionService.() -> PlusStatus?,
        then: () -> Unit = {},
    ) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            val result = runCatching { service.block() }
            busy = false
            val failure = result.exceptionOrNull()
            if (failure is CancellationException) throw failure
            // Fenêtre du magasin fermée sans acheter : on reste sur l'écran, sans message.
            if (failure is PurchaseCancelledException) return@launch
            if (failure != null) {
                error = failure.describe() ?: getString(Res.string.err_store_no_answer)
            } else {
                result.getOrNull()?.let { status = it }
                then()
            }
        }
    }
}

/** La pile d'écrans du parcours Plus et les choix faits en route. */
private class PlusNav(
    start: PlusRoute,
    private val controller: PlusController,
    private val onClose: () -> Unit,
) {
    var stack by mutableStateOf(listOf(start))
    var plan by mutableStateOf(PlusPlan.Yearly)
    var giftLength by mutableStateOf(GiftLength.OneMonth)
    var cancelChoice by mutableStateOf(CancelAlternative.Pause)

    fun push(route: PlusRoute) {
        controller.clearError()
        stack = stack + route
    }

    fun replace(route: PlusRoute) {
        controller.clearError()
        stack = stack.dropLast(1) + route
    }

    fun back() {
        controller.clearError()
        if (stack.size > 1) stack = stack.dropLast(1) else onClose()
    }
}

/**
 * Le parcours Plus en plein écran, avec sa propre pile : [start] est le premier écran,
 * Retour revient au précédent, et la croix ferme tout.
 */
@OptIn(ExperimentalTime::class)
@Composable
fun PlusFlow(
    controller: PlusController,
    start: PlusRoute,
    profile: PlusProfile,
    onClose: () -> Unit,
    onFindPartners: () -> Unit,
) {
    val nav = remember(start) { PlusNav(start, controller, onClose) }
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    LaunchedEffect(Unit) { controller.load() }
    when (val route = nav.stack.last()) {
        PlusRoute.Paywall, PlusRoute.Compare, is PlusRoute.Trial,
        is PlusRoute.TravelPerk, PlusRoute.Welcome, PlusRoute.Card,
        ->
            JoinRoute(route, nav, controller, profile, today, onClose)
        else -> MemberRoute(route, nav, controller, profile, onFindPartners)
    }
}

/** Les écrans pour rejoindre Plus : formules, comparaison, essai, avantage, bienvenue et carte. */
@Composable
private fun JoinRoute(
    route: PlusRoute,
    nav: PlusNav,
    c: PlusController,
    profile: PlusProfile,
    today: LocalDate,
    onClose: () -> Unit,
) {
    when (route) {
        PlusRoute.Paywall ->
            PlusPaywallScreen(
                offers = c.offers,
                selected = nav.plan,
                busy = c.busy,
                error = c.error,
                onSelect = { nav.plan = it },
                onTry = { nav.push(PlusRoute.Trial(nav.plan)) },
                onRestore = { c.run({ restore() }) { if (c.isMember) nav.replace(PlusRoute.Welcome) } },
                onCompare = { nav.push(PlusRoute.Compare) },
                onClose = nav::back,
            )
        PlusRoute.Compare ->
            PlusCompareScreen(
                c.offers.trialDays,
                c.busy,
                onTry = { nav.push(PlusRoute.Trial(nav.plan)) },
                onBack = nav::back,
            )
        is PlusRoute.Trial ->
            PlusTrialScreen(
                offer = c.offers.offer(route.plan) ?: c.offers.plans.first(),
                trialDays = c.offers.trialDays,
                today = today,
                busy = c.busy,
                error = c.error,
                onTry = { c.run({ subscribe(route.plan) }) { nav.stack = listOf(PlusRoute.Welcome) } },
                onPlans = { if (PlusRoute.Paywall in nav.stack) nav.back() else nav.replace(PlusRoute.Paywall) },
                onBack = nav::back,
            )
        is PlusRoute.TravelPerk ->
            PlusTravelPerkScreen(
                city = route.city,
                daysUntil = route.daysUntil,
                learners = route.learners,
                onContinue = { if (c.isMember) onClose() else nav.push(PlusRoute.Trial(PlusPlan.Yearly)) },
                onBack = nav::back,
            )
        PlusRoute.Welcome ->
            PlusWelcomeScreen(
                card = memberCard(profile, c.status, today),
                trialEndsAt = c.status.trialEndsAt,
                onProfile = onClose,
                onLater = onClose,
            )
        else ->
            PlusScaffold(onClose = nav::back, back = true, title = stringResource(Res.string.plus_my_card)) {
                PlusSpacer(24.dp)
                PlusMembershipCard(memberCard(profile, c.status, today), Modifier.padding(horizontal = 4.dp))
                c.status.memberSince?.let { PlusLead(
                    stringResource(Res.string.plus_member_since_long, it.longFr(), it.year),
                ) }
            }
    }
}

/** Les écrans des membres : Duo, cadeau, abonnement, changement de formule, résiliation, visites. */
@Composable
private fun MemberRoute(
    route: PlusRoute,
    nav: PlusNav,
    c: PlusController,
    profile: PlusProfile,
    onFindPartners: () -> Unit,
) {
    when (route) {
        PlusRoute.Duo ->
            PlusDuoScreen(
                me = profile.firstName,
                partner = profile.partnerName,
                offer = c.offers.offer(PlusPlan.Duo) ?: c.offers.plans.first(),
                busy = c.busy,
                error = c.error,
                onInvite = {
                    val id = profile.partnerId
                    if (id == null) {
                        onFindPartners()
                    } else {
                        c.run({
                            inviteDuo(id)
                            status()
                        }, then = nav::back)
                    }
                },
                onOtherPartner = onFindPartners,
                onClose = nav::back,
            )
        is PlusRoute.Gift ->
            PlusGiftScreen(
                me = profile.firstName,
                partner = route.partnerName,
                corrections = null,
                gifts = c.offers.gifts,
                selected = nav.giftLength,
                busy = c.busy,
                error = c.error,
                onSelect = { nav.giftLength = it },
                onGive = {
                    c.run({
                        gift(route.partnerId, nav.giftLength)
                        null
                    }, then = nav::back)
                },
                onBack = nav::back,
            )
        PlusRoute.Manage ->
            PlusManageScreen(
                status = c.status,
                offers = c.offers,
                impact = c.impact,
                onDuo = { nav.push(PlusRoute.Duo) },
                onChangePlan = {
                    nav.plan = c.status.plan?.takeIf { it != PlusPlan.Duo } ?: PlusPlan.Yearly
                    nav.push(PlusRoute.ChangePlan)
                },
                onPause = {
                    nav.cancelChoice = CancelAlternative.Pause
                    nav.push(PlusRoute.BeforeCancel)
                },
                onCancel = { nav.push(PlusRoute.BeforeCancel) },
                onBack = nav::back,
            )
        PlusRoute.ChangePlan ->
            PlusPaywallScreen(
                offers = c.offers,
                selected = nav.plan,
                busy = c.busy,
                error = c.error,
                onSelect = { nav.plan = it },
                onTry = { c.run({ changePlan(nav.plan) }, then = nav::back) },
                onRestore = { c.run({ restore() }) },
                onCompare = { nav.push(PlusRoute.Compare) },
                onClose = nav::back,
                cta = stringResource(Res.string.plus_change_plan),
            )
        PlusRoute.BeforeCancel ->
            PlusBeforeCancelScreen(
                resumeOn = c.status.renewsAt,
                monthly = c.offers.offer(PlusPlan.Monthly),
                busy = c.busy,
                error = c.error,
                choice = nav.cancelChoice,
                onChoice = { nav.cancelChoice = it },
                onConfirmAlternative = {
                    val wantsPause = nav.cancelChoice == CancelAlternative.Pause
                    c.run({ if (wantsPause) pause(1) else changePlan(PlusPlan.Monthly) }, then = nav::back)
                },
                onCancelAnyway = { c.run({ cancel() }, then = nav::back) },
                onBack = nav::back,
            )
        else ->
            ProfileVisitsScreen(
                visits = c.visits,
                plus = c.isMember,
                trialDays = c.offers.trialDays,
                onGreet = { onFindPartners() },
                onTry = { nav.push(PlusRoute.Paywall) },
                onBack = nav::back,
            )
    }
}

/** La carte de membre à partir du statut ; avant le premier achat, elle porte la date du jour. */
internal fun memberCard(
    profile: PlusProfile,
    status: PlusStatus,
    today: LocalDate,
) = PlusMemberCard(
    firstName = profile.firstName,
    memberSince = status.memberSince ?: today,
    number = status.memberNumber ?: 0,
    nativeCode = profile.nativeCode,
    targetCode = profile.targetCode,
    level = profile.level,
)
