package app.kiko.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import app.kiko.challenges.ChallengesTab
import app.kiko.chats.ChatCache
import app.kiko.chats.ChatStore
import app.kiko.chats.ChatsTab
import app.kiko.chats.MemoryChatCache
import app.kiko.chats.SheetOverlay
import app.kiko.chats.kindLabel
import app.kiko.data.ChatService
import app.kiko.data.DailyStreak
import app.kiko.data.DailyStreakService
import app.kiko.data.DemoDailyStreakService
import app.kiko.data.DemoFeedService
import app.kiko.data.DemoLearnService
import app.kiko.data.DemoMeService
import app.kiko.data.DemoProfileService
import app.kiko.data.DemoSalonService
import app.kiko.data.FeedService
import app.kiko.data.LearnService
import app.kiko.data.MeService
import app.kiko.data.MeSummary
import app.kiko.data.MessageKind
import app.kiko.data.Partner
import app.kiko.data.PartnerService
import app.kiko.data.PathPartner
import app.kiko.data.ProfileService
import app.kiko.data.SalonService
import app.kiko.data.WordSource
import app.kiko.feed.FeedTabScreen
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
import app.kiko.partners.LearningTabs
import app.kiko.partners.PartnersTab
import app.kiko.plus.DemoPerksService
import app.kiko.plus.PerksService
import app.kiko.plus.PlusController
import app.kiko.plus.PlusProfile
import app.kiko.plus.PlusRoute
import app.kiko.plus.StoreNotConnectedSubscriptionService
import app.kiko.plus.SubscriptionService
import app.kiko.resources.Res
import app.kiko.salons.DemoSalonMedia
import app.kiko.salons.SalonController
import app.kiko.salons.SalonLayer
import app.kiko.salons.SalonMedia
import app.kiko.salons.SalonStrip
import app.kiko.resources.delete_failed
import app.kiko.resources.note_proposal_sent
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoBottomBar
import app.kiko.ui.components.KikoMainTabs
import app.kiko.ui.components.KikoTab
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.LocalPhotoLoader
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

/**
 * L'app une fois connecté : cinq onglets, en commençant par le Fil et ses premiers pas.
 * Surcharge simplifiée regroupant les services dans [MainServices].
 */
@Composable
fun MainScreen(
    services: MainServices,
    firstName: String,
    onSignOut: () -> Unit,
    onDeleteAccount: suspend (exitReason: String?) -> Unit,
    startOnPartners: Boolean = false,
    nativeLanguage: String = "fr",
    learningLanguage: String = "id",
) {
    MainScreen(
        firstName = firstName,
        partners = services.partners,
        chats = services.chats,
        notifications = services.notifications,
        onSignOut = onSignOut,
        onDeleteAccount = onDeleteAccount,
        startOnPartners = startOnPartners,
        chatCache = services.chatCache,
        subscriptions = services.subscriptions,
        perks = services.perks,
        nativeLanguage = nativeLanguage,
        learningLanguage = learningLanguage,
        me = services.me,
        feed = services.feed,
        learn = services.learn,
        profile = services.profile,
        dailyStreak = services.dailyStreak,
        salons = services.salons,
        salonMedia = services.salonMedia,
    )
}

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
    /** Le Fil public, les notes et le parcours, les profils et défis ; la démo reste en mémoire. */
    feed: FeedService = remember { DemoFeedService() },
    learn: LearnService = remember { DemoLearnService() },
    profile: ProfileService = remember { DemoProfileService() },
    /** La série du jour (une flamme par jour d'ouverture) ; la démo montre le cadeau du 7ᵉ jour. */
    dailyStreak: DailyStreakService = remember { DemoDailyStreakService() },
    /** Les salons vocaux ; la démo joue une salle scénarisée, avec sous-titres. */
    salons: SalonService = remember { DemoSalonService() },
    /** Le son des salons (LiveKit sur Android) ; null : la salle sans le son. */
    salonMedia: SalonMedia? = remember { DemoSalonMedia() },
) {
    var tab by remember { mutableIntStateOf(if (startOnPartners) TabPartners else TabFeed) }
    // Le prénom peut changer depuis « Modifier le profil » : on garde la dernière valeur enregistrée.
    var name by remember(firstName) { mutableStateOf(firstName) }
    var meRefresh by remember { mutableIntStateOf(0) }
    val routes = remember { mutableStateListOf<Route>() }
    var feedRefresh by remember { mutableIntStateOf(0) }
    var routeToast by remember { mutableStateOf<String?>(null) }
    var openedPartner by remember { mutableStateOf<Partner?>(null) }
    val scope = rememberCoroutineScope()
    val chatStore = remember(chats) { ChatStore(chats, scope, chatCache) }
    val alerts = remember(notifications) { NotificationController(notifications, scope) }
    val askSystem = rememberPushPermissionRequest(alerts::onSystemAnswer)
    var deleting by remember { mutableStateOf(false) }
    var deleteBusy by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    val plus =
        remember(subscriptions, perks) {
            PlusController(subscriptions, scope, visitsSource = perks?.let { p -> { p.profileVisits() } })
        }
    val plusUi = remember { PlusUiState() }
    val salon =
        remember(salons, salonMedia, learn) {
            SalonController(salons, scope, salonMedia) { pin, language, title ->
                learn.addWord(pin.term, language, pin.meaning, source = WordSource.Salon, sourceName = title)
            }
        }
    val plusPerks = remember(perks) { perks ?: DemoPerksService { plus.isMember } }
    var summary by remember { mutableStateOf(MeSummary()) }
    var settingsSection by remember { mutableStateOf<SettingsSection?>(null) }
    val plusProfile =
        plusProfileOf(
            name,
            summary.nativeLanguage ?: nativeLanguage,
            summary.learningLanguage ?: learningLanguage,
            summary.level,
            chatStore,
        )

    var daily by remember { mutableStateOf<DailyStreak?>(null) }
    var dailyBanner by remember { mutableStateOf(false) }
    var dailySheet by remember { mutableStateOf(false) }
    // À chaque retour dans l'app : la première ouverture du jour ajoute une flamme et montre la bannière.
    LifecycleResumeEffect(dailyStreak) {
        val job = scope.launch {
            val s = dailyStreak.openToday() ?: return@launch
            daily = s
            if (s.firstOpen) dailyBanner = true
        }
        onPauseOrDispose { job.cancel() }
    }

    LaunchedEffect(Unit) { partners.markActive() }
    // Ouvrir une fiche de partenaire laisse une visite : la personne la verra sur son écran « Visites du profil ».
    LaunchedEffect(openedPartner?.id) { openedPartner?.id?.let { partners.recordVisit(it) } }
    LaunchedEffect(plus) { plus.load() }
    // Revenir sur Moi recharge la ville et les compteurs (une correction a pu arriver entre-temps).
    LaunchedEffect(me, tab, meRefresh) {
        if (tab == TabMe) summary = runCatching { me.summary() }.getOrDefault(summary)
    }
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
        settingsSection = null
        routes.clear()
    }
    // Mon identifiant « Prénom#1234 » et ma photo de profil (pour le bouton « Moi » de la barre).
    var myTag by remember(partners) { mutableStateOf<Int?>(null) }
    var myAvatarPath by remember(profile) { mutableStateOf<String?>(null) }
    val photoChanges by app.kiko.data.ProfilePhotoChanges.count.collectAsState()
    LaunchedEffect(partners) { myTag = partners.myTag() }
    LaunchedEffect(profile, photoChanges, meRefresh) {
        myAvatarPath = runCatching { profile.stats().avatarPath }.getOrNull()
    }
    val learning = summary.learningLanguage ?: learningLanguage
    val native = summary.nativeLanguage ?: nativeLanguage
    val openConversation: (String) -> Unit = { conv ->
        routes.clear()
        settingsSection = null
        tab = TabChats
        openedPartner = null
        chatStore.openConversation(conv)
    }
    val accepted = chatStore.conversations.filter { it.status == app.kiko.data.ConversationStatus.Accepted }
    val proposalSent = stringResource(Res.string.note_proposal_sent)
    val routeActions =
        RouteActions(
            push = { routes.add(it) },
            pop = { if (routes.isNotEmpty()) routes.removeAt(routes.lastIndex) },
            openConversation = openConversation,
            findPartners = { selectTab(TabPartners) },
            openChats = { selectTab(TabChats) },
            onPublished = {
                routes.clear()
                feedRefresh++
            },
            onProfileSaved = { saved ->
                name = saved
                meRefresh++
                routes.removeAt(routes.lastIndex)
            },
            onProposalSent = {
                routes.removeAt(routes.lastIndex)
                routeToast = proposalSent
            },
            joinSalon = salon::join,
            openPlus = { plusUi.route = PlusRoute.Paywall },
        )
    LaunchedEffect(routeToast) {
        if (routeToast != null) {
            kotlinx.coroutines.delay(2500)
            routeToast = null
        }
    }

    // Les photos de profil se téléchargent comme les médias du fil (même bucket).
    val loadPhoto: suspend (String) -> ByteArray = remember(feed) { { path -> feed.media(path) } }
    CompositionLocalProvider(LocalPhotoLoader provides loadPhoto) {
        Box(Modifier.fillMaxSize()) {
            when (tab) {
                TabPartners ->
                    PartnersTab(
                        service = partners,
                        opened = openedPartner,
                        onOpen = { openedPartner = it },
                        contentPadding = PaddingValues(bottom = BarSpace),
                        onGreeted = { partnerId ->
                            scope.launch {
                                chatStore.refresh()
                                chatStore.conversations.firstOrNull { it.partnerId == partnerId }?.let {
                                    openConversation(it.id)
                                }
                            }
                        },
                        onGreetingLimit = { plusUi.greetingLimit = true },
                        bottomBar = { Box(Modifier.fillMaxSize()) { Bar(tabs, tab, selectTab, name, myAvatarPath) } },
                        feed = feed,
                        profile = profile,
                        onOpenPost = { routes.add(Route.Post(it)) },
                        learning = learning,
                    )
                TabChats ->
                    ChatsTab(
                        store = chatStore,
                        learn = learn,
                        contentPadding = PaddingValues(bottom = BarSpace),
                        onFindPartners = { tab = TabPartners },
                        bottomBar = { Box(Modifier.fillMaxSize()) { Bar(tabs, tab, selectTab, name, myAvatarPath) } },
                        partners = partners,
                        feed = feed,
                        profile = profile,
                        onOpenPost = { routes.add(Route.Post(it)) },
                    )
                TabFeed ->
                    FeedTabScreen(
                        feed = feed,
                        learn = learn,
                        profile = profile,
                        firstName = name,
                        learningLanguage = learning,
                        hasPartner = accepted.isNotEmpty(),
                        refreshKey = feedRefresh,
                        bottomPadding = BarSpace,
                        onNewPost = { routes.add(Route.NewPost(it)) },
                        onOpenNote = { routes.add(Route.Note(it)) },
                        onFindPartners = { selectTab(TabPartners) },
                        bottomBar = { Box(Modifier.fillMaxSize()) { Bar(tabs, tab, selectTab, name, myAvatarPath) } },
                        salonStrip = {
                            SalonStrip(
                                salons,
                                onListen = { salon.join(it.id) },
                                onSeeAll = { routes.add(Route.Salons) },
                                language = LearningTabs.selected(learning),
                            )
                        },
                    )
                TabChallenges ->
                    ChallengesTab(
                        profile = profile,
                        firstName = name,
                        refreshKey = chatStore.conversations.size,
                        bottomPadding = BarSpace,
                        onOpenConversation = openConversation,
                        onFindPartners = { selectTab(TabPartners) },
                        learningLanguage = learning,
                        onAnswerQuestion = { routes.add(Route.NewPost(it)) },
                    )
                TabMe ->
                    MeTab(
                        myTag = myTag,
                        firstName = name,
                        summary = summary,
                        streaks = chatStore.conversations.count { it.streak > 0 },
                        plus = plus,
                        profile = plusProfile,
                        bottomPadding = BarSpace,
                        onSettings = { settingsSection = it },
                        onPlus = { plusUi.route = it },
                        onTravel = { plusUi.travel = true },
                        onNotebook = { routes.add(Route.Notebook) },
                        profileService = profile,
                        learn = learn,
                        onPath = { routes.add(Route.Path(learning, null)) },
                        onMyProfile = { routes.add(Route.MyProfile) },
                        onProposals = { routes.add(Route.Proposals) },
                        onEditProfile = { routes.add(Route.EditProfile) },
                        dailyStreak = daily,
                        onDailyStreak = { dailySheet = true },
                    )
            }

            // Partenaires, Discussions et Fil dessinent la barre eux-mêmes, sous leurs feuilles.
            if (tab != TabPartners && tab != TabChats && tab != TabFeed) Bar(tabs, tab, selectTab, name, myAvatarPath)

            // Les réglages couvrent l'onglet Moi et sa barre ; la suppression du compte reste à deux touchers.
            val currentSettings = settingsSection
            if (currentSettings != null && tab == TabMe) {
                MeSettingsScreen(
                    initialSection = currentSettings,
                    alerts = alerts,
                    onBack = { settingsSection = null },
                    onEnableAlerts = askSystem,
                    onSignOut = {
                        scope.launch {
                            runCatching { PushRegistry.signOut() }
                            WidgetBridge.clear()
                            chatStore.forgetDevice()
                            onSignOut()
                        }
                    },
                    onDeleteAccount = {
                        deleteError = null
                        deleting = true
                    },
                    profileService = profile,
                    isPlus = plus.isMember,
                    onOpenPlus = {
                        settingsSection = null
                        plusUi.route = PlusRoute.Paywall
                    },
                )
            }

            // Les écrans plein écran (note, parcours, publication, résumé d'appel…) couvrent l'onglet.
            routes.lastOrNull()?.let { route ->
                // Le retour du téléphone ferme l'écran du dessus, comme sa flèche.
                KikoBackHandler(onBack = routeActions.pop)
                RouteHost(
                    route = route,
                    actions = routeActions,
                    feed = feed,
                    learn = learn,
                    profile = profile,
                    firstName = name,
                    learning = learning,
                    native = native,
                    partners = accepted.map { PathPartner(it.partnerId, it.partnerName, it.id) },
                    partnerService = partners,
                    salons = salons,
                    isPlus = plus.isMember,
                )
            }
            routeToast?.let {
                KikoToast(it, Modifier.align(Alignment.BottomCenter).padding(bottom = BarSpace))
            }

            // Un salon en cours : sa salle, ou réduit au-dessus des onglets, puis son bilan.
            SalonLayer(salon, salons, BarSpace)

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
            if (app.kiko.FeatureFlags.PLUS_ENABLED) PlusLayer(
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

            // La série du jour : la bannière en haut à l'ouverture, puis « Ma série » si on la touche.
            DailyStreakBanner(
                streak = daily,
                visible = dailyBanner,
                onDismiss = { dailyBanner = false },
                onOpen = {
                    dailyBanner = false
                    dailySheet = true
                },
            )
            daily?.takeIf { dailySheet }?.let { s ->
                SheetOverlay(onDismiss = { dailySheet = false }) { DailyStreakSheet(s) }
            }

            // Un appel audio, entrant ou sortant, passe par-dessus tout le reste ; à la fin, son résumé.
            CallOverlay(
                languages = learning to native,
                // Sous-titres et souffleur : Ziko Plus seulement.
                assistAllowed = app.kiko.FeatureFlags.PLUS_ENABLED && plus.isMember,
                onNoteWord = { word, partnerName ->
                    scope.launch {
                        runCatching {
                            learn.addWord(word, learning, source = WordSource.Call, sourceName = partnerName)
                        }
                    }
                },
                onTalkEnded = { routes.add(Route.CallEnd(it)) },
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Bar(
    tabs: List<KikoTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    meAvatarName: String? = null,
    meAvatarPath: String? = null,
) {
    KikoBottomBar(
        tabs = tabs,
        selected = selected,
        onSelect = onSelect,
        modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars),
        meAvatarName = meAvatarName,
        meAvatarPath = meAvatarPath,
    )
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
