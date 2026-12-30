package app.kiko.main

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.kiko.FeatureFlags
import app.kiko.chats.SheetOverlay
import app.kiko.device.CrashConsent
import app.kiko.device.CrashReport
import app.kiko.device.CrashReports
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.notifications.NotificationPrimer
import app.kiko.notifications.widgetSnapshot
import app.kiko.plus.PlusRoute
import app.kiko.resources.Res
import app.kiko.resources.crash_dont_send
import app.kiko.resources.crash_message
import app.kiko.resources.crash_remember
import app.kiko.resources.crash_send
import app.kiko.resources.crash_title
import app.kiko.resources.note_proposal_sent
import app.kiko.resources.word_noted
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCheckRow
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Les réglages couvrent l'onglet Moi et sa barre ; la suppression du compte reste à deux touchers. */
@Composable
internal fun BoxScope.SettingsLayer(
    session: MainSession,
    nav: MainNavigator,
    onEnableAlerts: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: suspend (exitReason: String?) -> Unit,
) {
    var deleting by remember { mutableStateOf(false) }
    val section = nav.settings
    if (section != null && nav.tab == TAB_ME) {
        MeSettingsScreen(
            initialSection = section,
            alerts = session.alerts,
            onBack = { nav.settings = null },
            onEnableAlerts = onEnableAlerts,
            onSignOut = {
                session.scope.launch {
                    session.forgetDevice(accountDeleted = false)
                    onSignOut()
                }
            },
            onDeleteAccount = { deleting = true },
            profileService = session.services.profile,
            help = session.services.help,
            isPlus = session.plus.isMember,
            onOpenPlus = {
                nav.settings = null
                session.plusUi.route = PlusRoute.Paywall
            },
        )
    }
    if (deleting) {
        DeleteAccountLayer(session, onSignOut, onDeleteAccount) { deleting = false }
    }
}

@Composable
private fun BoxScope.DeleteAccountLayer(
    session: MainSession,
    onSignOut: () -> Unit,
    onDeleteAccount: suspend (exitReason: String?) -> Unit,
    onClose: () -> Unit,
) {
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    SheetOverlay(onDismiss = { if (!busy) onClose() }) {
        DeleteAccountSheet(
            busy = busy,
            error = error?.text(),
            onConfirm = { reason ->
                session.scope.launch {
                    busy = true
                    error = null
                    try {
                        val deleted = guarded({ error = it }) { onDeleteAccount(reason) }
                        if (deleted != null) {
                            session.forgetDevice(accountDeleted = true)
                            onClose()
                            onSignOut()
                        }
                    } finally {
                        busy = false
                    }
                }
            },
            onCancel = onClose,
        )
    }
}

/** Les écrans plein écran (note, parcours, publication, résumé d'appel…) couvrent l'onglet. */
@Composable
internal fun RouteLayer(session: MainSession, nav: MainNavigator, openConversation: (String) -> Unit) {
    val route = nav.routes.lastOrNull() ?: return
    val proposalSent = stringResource(Res.string.note_proposal_sent)
    val noted = stringResource(Res.string.word_noted)
    val actions =
        RouteActions(
            push = nav::push,
            pop = nav::pop,
            openConversation = openConversation,
            findPartners = { nav.selectTab(TAB_PARTNERS) },
            openChats = { nav.selectTab(TAB_CHATS) },
            onPublished = nav::published,
            onProfileSaved = { saved ->
                session.name = saved
                session.scope.launch { session.reloadSummary() }
                nav.pop()
            },
            onProposalSent = {
                nav.pop()
                nav.toast = proposalSent
            },
            joinSalon = session.salon::join,
            openPlus = { session.plusUi.route = PlusRoute.Paywall },
            practice = { conversation, phrase ->
                session.practice(conversation, phrase)
                openConversation(conversation)
            },
            onNoted = { nav.toast = noted },
        )
    // Le retour du téléphone ferme l'écran du dessus, comme sa flèche.
    KikoBackHandler(onBack = nav::pop)
    RouteHost(
        route = route,
        actions = actions,
        services = session.services,
        notebook = session.notebook,
        firstName = session.name,
        learning = session.learning,
        native = session.native,
        partners = session.pathPartners,
        isPlus = session.plus.isMember,
    )
}

/** Maquette 17 : la demande vient après le premier échange, avec le prénom de quelqu'un. */
@Composable
internal fun NotificationPrimerLayer(session: MainSession, onEnable: () -> Unit) {
    val partner = session.accepted.firstOrNull() ?: return
    if (session.chats.openId == null && session.alerts.shouldPrime(hasPartner = true)) {
        NotificationPrimer(
            partnerName = partner.partnerName,
            onEnable = onEnable,
            onLater = session.alerts::remindLater,
        )
    }
}

/** Ziko Plus : la limite de saluts, le mode voyage et les écrans en plein écran. */
@OptIn(ExperimentalTime::class)
@Composable
internal fun BoxScope.MainPlusLayer(session: MainSession, nav: MainNavigator, openConversation: (String) -> Unit) {
    if (!FeatureFlags.PLUS_ENABLED) return
    val conversations = session.chats.conversations
    PlusLayer(
        ui = session.plusUi,
        plus = session.plus,
        perks = session.perks,
        profile = session.plusProfile,
        incomingRequests = conversations.count { it.isIncomingRequest },
        streak = widgetSnapshot(conversations, emptyList(), Clock.System.now()).streak,
        onFindPartners = { nav.selectTab(TAB_PARTNERS) },
        onOpenConversation = openConversation,
        onStreakSaved = session.chats::reload,
    )
}

/** La série du jour : la bannière en haut à l'ouverture, puis « Ma série » si on la touche. */
@Composable
internal fun BoxScope.DailyStreakLayer(session: MainSession) {
    DailyStreakBanner(
        streak = session.daily,
        visible = session.dailyBanner,
        onDismiss = { session.dailyBanner = false },
        onOpen = {
            session.dailyBanner = false
            session.dailySheet = true
        },
    )
    session.daily?.takeIf { session.dailySheet }?.let { s ->
        SheetOverlay(onDismiss = { session.dailySheet = false }) { DailyStreakSheet(s) }
    }
}

/** Après un plantage : on demande avant d'envoyer quoi que ce soit, sauf si le choix est déjà fait. */
@Composable
internal fun BoxScope.CrashReportLayer(session: MainSession) {
    var report by remember { mutableStateOf<CrashReport?>(null) }
    LaunchedEffect(session) {
        val pending = CrashReports.pending() ?: return@LaunchedEffect
        when (CrashReports.consent) {
            CrashConsent.Always -> session.sendCrash(pending)
            CrashConsent.Never -> CrashReports.forget()
            CrashConsent.Ask -> report = pending
        }
    }
    val waiting = report ?: return
    var keepChoice by remember { mutableStateOf(false) }

    fun decline() {
        CrashReports.forget()
        report = null
    }
    SheetOverlay(onDismiss = ::decline) {
        KikoSheet(stringResource(Res.string.crash_title)) {
            Text(stringResource(Res.string.crash_message), style = Kiko.type.body, color = Kiko.colors.mid)
            KikoCheckRow(keepChoice, { keepChoice = it }, stringResource(Res.string.crash_remember))
            KikoButton(
                stringResource(Res.string.crash_send),
                {
                    if (keepChoice) CrashReports.consent = CrashConsent.Always
                    session.sendCrash(waiting)
                    report = null
                },
                Modifier.fillMaxWidth(),
            )
            KikoButton(
                stringResource(Res.string.crash_dont_send),
                {
                    if (keepChoice) CrashReports.consent = CrashConsent.Never
                    decline()
                },
                Modifier.fillMaxWidth(),
                style = KikoButtonStyle.White,
            )
        }
    }
}
