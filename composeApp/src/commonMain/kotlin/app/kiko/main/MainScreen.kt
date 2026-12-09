package app.kiko.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.kiko.calls.CallOverlay
import app.kiko.chats.ChatCache
import app.kiko.chats.ChatStore
import app.kiko.chats.ChatsTab
import app.kiko.chats.MemoryChatCache
import app.kiko.chats.SheetOverlay
import app.kiko.chats.kindLabel
import app.kiko.data.ChatService
import app.kiko.data.DemoMeService
import app.kiko.data.MeService
import app.kiko.data.MeSummary
import app.kiko.data.MessageKind
import app.kiko.data.Partner
import app.kiko.data.PartnerService
import app.kiko.i18n.load
import app.kiko.notifications.AppVisibility
import app.kiko.notifications.DeepLinks
import app.kiko.notifications.NotificationController
import app.kiko.notifications.NotificationPrimer
import app.kiko.notifications.NotificationService
import app.kiko.notifications.PushRegistry
import app.kiko.notifications.UpcomingCall
import app.kiko.notifications.WidgetBridge
import app.kiko.notifications.rememberPushPermissionRequest
import app.kiko.notifications.widgetSnapshot
import app.kiko.onboarding.HomeScreen
import app.kiko.partners.PartnersTab
import app.kiko.plus.DemoPerksService
import app.kiko.plus.PerksService
import app.kiko.plus.PlusController
import app.kiko.plus.PlusProfile
import app.kiko.plus.StoreNotConnectedSubscriptionService
import app.kiko.plus.SubscriptionService
import app.kiko.resources.Res
import app.kiko.resources.challenges_soon_message
import app.kiko.resources.challenges_soon_title
import app.kiko.resources.delete_failed
import app.kiko.ui.components.KikoBottomBar
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoMainTabs
import app.kiko.ui.components.KikoTab
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Index des onglets, dans l'ordre de [KikoMainTabs]. */
private const val TabPartners = 0
private const val TabChats = 1
private const val TabFeed = 2
private const val TabChallenges = 3
private const val TabMe = 4

/** Hauteur réservée sous le contenu pour la barre d'onglets flottante. */
private val BarSpace = 100.dp

/** L'app une fois connecté : cinq onglets, en commençant par le Fil et ses premiers pas. */
@OptIn(ExperimentalTime::class)
@Composable
fun MainScreen(
    firstName: String,
    partners: PartnerService,
    chats: ChatService,
    notifications: NotificationService,
    onSignOut: () -> Unit,
    /** Supprime le compte côté serveur, avec la raison choisie ; une erreur est montrée dans la feuille. */
    onDeleteAccount: suspend (exitReason: String?) -> Unit,
    startOnPartners: Boolean = false,
    /** Ce que l'appareil garde des discussions ; la démo reste en mémoire. */
    chatCache: ChatCache = remember { MemoryChatCache() },
    /** Ziko Plus : le magasin de la plateforme quand il sera branché, la démo sinon. */
    subscriptions: SubscriptionService = remember { StoreNotConnectedSubscriptionService() },
    /** Gels de série et mode voyage, tenus par le serveur ; null : la démo, en mémoire. */
    perks: PerksService? = null,
    nativeLanguage: String = "fr",
    learningLanguage: String = "id",
    /** Ville, heure et compteurs de l'onglet Moi ; la démo montre les chiffres de la maquette. */
    me: MeService = remember { DemoMeService() },
) {
    var tab by remember { mutableIntStateOf(if (startOnPartners) TabPartners else TabFeed) }
    var openedPartner by remember { mutableStateOf<Partner?>(null) }
    val scope = rememberCoroutineScope()
    val chatStore = remember(chats) { ChatStore(chats, scope, chatCache) }
    val alerts = remember(notifications) { NotificationController(notifications, scope) }
    val askSystem = rememberPushPermissionRequest(alerts::onSystemAnswer)
    var deleting by remember { mutableStateOf(false) }
    var deleteBusy by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    val plus = remember(subscriptions, perks) {
        PlusController(subscriptions, scope, visitsSource = perks?.let { p -> { p.profileVisits() } })
    }
    val plusUi = remember { PlusUiState() }
    val plusPerks = remember(perks) { perks ?: DemoPerksService { plus.isMember } }
    var summary by remember { mutableStateOf(MeSummary()) }
    var settingsOpen by remember { mutableStateOf(false) }
    val plusProfile = plusProfileOf(
        firstName,
        summary.nativeLanguage ?: nativeLanguage,
        summary.learningLanguage ?: learningLanguage,
        summary.level,
        chatStore,
    )

    LaunchedEffect(Unit) { partners.markActive() }
    // Ouvrir une fiche de partenaire laisse une visite : la personne la verra sur son écran « Visites du profil ».
    LaunchedEffect(openedPartner?.id) { openedPartner?.id?.let { partners.recordVisit(it) } }
    LaunchedEffect(plus) { plus.load() }
    // Revenir sur Moi recharge la ville et les compteurs (une correction a pu arriver entre-temps).
    LaunchedEffect(me, tab) { if (tab == TabMe) summary = runCatching { me.summary() }.getOrDefault(summary) }
    LaunchedEffect(chatStore) { chatStore.start() }
    // De retour dans l'app : les messages écrits hors ligne retentent tout de suite.
    LifecycleResumeEffect(chatStore) {
        chatStore.wakeOutbox()
        onPauseOrDispose {}
    }
    LaunchedEffect(notifications) {
        PushRegistry.attach(notifications)
        alerts.load()
    }

    // Les widgets et les activités en direct suivent la liste des discussions.
    LaunchedEffect(chatStore, notifications) {
        var calls = emptyList<UpcomingCall>()
        snapshotFlow { chatStore.conversations }.collect { list ->
            if (chatStore.loading) return@collect
            calls = runCatching { notifications.upcomingCalls() }.getOrDefault(calls)
            val kinds = MessageKind.entries.mapNotNull { k -> kindLabel(k)?.let { k to getString(it) } }.toMap()
            WidgetBridge.publish(widgetSnapshot(list, calls, Clock.System.now(), kinds))
        }
    }

    // Les notifications de la discussion ouverte se taisent.
    LaunchedEffect(chatStore) {
        snapshotFlow { chatStore.openId }.collect { AppVisibility.openConversation = it }
    }

    // Une notification touchée ouvre sa discussion.
    val tap by DeepLinks.taps.collectAsState()
    LaunchedEffect(tap) {
        val t = tap ?: return@LaunchedEffect
        DeepLinks.consume()
        val conv = t.conversationId ?: return@LaunchedEffect
        tab = TabChats
        openedPartner = null
        if (chatStore.conversations.none { it.id == conv }) chatStore.refresh()
        if (chatStore.conversations.any { it.id == conv }) chatStore.openConversation(conv)
    }

    // Le compteur de l'onglet Discussions : messages non lus, demandes comprises.
    val tabs = KikoMainTabs.mapIndexed { i, t -> if (i == TabChats) t.copy(badge = chatStore.unreadTotal) else t }
    val selectTab: (Int) -> Unit = {
        tab = it
        openedPartner = null
        settingsOpen = false
    }

    Box(Modifier.fillMaxSize()) {
        when (tab) {
            TabPartners -> PartnersTab(
                service = partners,
                opened = openedPartner,
                onOpen = { openedPartner = it },
                contentPadding = PaddingValues(bottom = BarSpace),
                onGreeted = chatStore::reload,
                onGreetingLimit = { plusUi.greetingLimit = true },
                bottomBar = { Box(Modifier.fillMaxSize()) { Bar(tabs, tab, selectTab) } },
            )
            TabChats -> ChatsTab(
                store = chatStore,
                contentPadding = PaddingValues(bottom = BarSpace),
                onFindPartners = { tab = TabPartners },
                bottomBar = { Box(Modifier.fillMaxSize()) { Bar(tabs, tab, selectTab) } },
            )
            TabFeed -> HomeScreen(firstName = firstName, onGreet = { tab = TabPartners }, bottomPadding = BarSpace)
            TabChallenges -> Placeholder(
                title = stringResource(Res.string.challenges_soon_title),
                message = stringResource(Res.string.challenges_soon_message),
            )
            TabMe -> MeTab(
                firstName = firstName,
                summary = summary,
                streaks = chatStore.conversations.count { it.streak > 0 },
                plus = plus,
                profile = plusProfile,
                bottomPadding = BarSpace,
                onSettings = { settingsOpen = true },
                onPlus = { plusUi.route = it },
                onTravel = { plusUi.travel = true },
                onNotebook = { tab = TabChats },
            )
        }

        if (tab != TabPartners && tab != TabChats) Bar(tabs, tab, selectTab)

        // Les réglages couvrent l'onglet Moi et sa barre ; la suppression du compte reste à deux touchers.
        if (settingsOpen && tab == TabMe) {
            MeSettingsScreen(
                alerts = alerts,
                onBack = { settingsOpen = false },
                onEnableAlerts = askSystem,
                onSignOut = {
                    scope.launch {
                        runCatching { PushRegistry.signOut() }
                        WidgetBridge.clear()
                        chatStore.forgetDevice()
                        onSignOut()
                    }
                },
                onDeleteAccount = { deleteError = null; deleting = true },
            )
        }

        if (deleting) {
            SheetOverlay(onDismiss = { if (!deleteBusy) deleting = false }) {
                DeleteAccountSheet(
                    busy = deleteBusy,
                    error = deleteError,
                    onConfirm = { reason ->
                        scope.launch {
                            deleteBusy = true
                            try {
                                onDeleteAccount(reason)
                                PushRegistry.detach()
                                WidgetBridge.clear()
                                chatStore.forgetDevice()
                                deleting = false
                                onSignOut()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                deleteError = e.message ?: getString(Res.string.delete_failed)
                            } finally {
                                deleteBusy = false
                            }
                        }
                    },
                    onCancel = { deleting = false },
                )
            }
        }

        // Maquette 17 : la demande vient après le premier échange, avec le prénom de quelqu'un.
        val partner = chatStore.conversations.firstOrNull { it.status == app.kiko.data.ConversationStatus.Accepted }
        if (partner != null && chatStore.openId == null && alerts.shouldPrime(hasPartner = true)) {
            NotificationPrimer(
                partnerName = partner.partnerName,
                onEnable = askSystem,
                onLater = alerts::remindLater,
            )
        }

        // Ziko Plus : la limite de saluts, le mode voyage et les écrans en plein écran.
        PlusLayer(
            ui = plusUi,
            plus = plus,
            perks = plusPerks,
            profile = plusProfile,
            incomingRequests = chatStore.conversations.count { it.isIncomingRequest },
            streak = widgetSnapshot(chatStore.conversations, emptyList(), Clock.System.now()).streak,
            onFindPartners = { tab = TabPartners },
            onOpenConversation = { conv ->
                tab = TabChats
                openedPartner = null
                chatStore.openConversation(conv)
            },
            onStreakSaved = chatStore::reload,
        )

        // Un appel audio, entrant ou sortant, passe par-dessus tout le reste.
        CallOverlay()
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Bar(
    tabs: List<KikoTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    KikoBottomBar(
        tabs = tabs,
        selected = selected,
        onSelect = onSelect,
        modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars),
    )
}

@Composable
private fun Placeholder(title: String, message: String, action: String? = null, onAction: () -> Unit = {}) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = BarSpace), contentAlignment = Alignment.Center) {
        KikoEmptyState(title = title, message = message, action = action, onAction = onAction)
    }
}

/** Ce que les écrans Plus savent de la personne : le premier partenaire accepté sert au Duo. */
private fun plusProfileOf(
    firstName: String,
    native: String,
    learning: String,
    level: String?,
    store: ChatStore,
): PlusProfile {
    val partner = store.conversations.firstOrNull { it.status == app.kiko.data.ConversationStatus.Accepted }
    return PlusProfile(
        firstName.trim(),
        native,
        learning,
        level = level,
        partnerId = partner?.partnerId,
        partnerName = partner?.partnerName,
    )
}
