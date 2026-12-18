package app.kiko

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.chats.rememberChatCache
import app.kiko.data.AccountException
import app.kiko.data.AccountService
import app.kiko.data.ChatService
import app.kiko.data.DailyStreakService
import app.kiko.data.DemoChatService
import app.kiko.data.DemoDailyStreakService
import app.kiko.data.DemoCallAssistService
import app.kiko.data.DemoFeedService
import app.kiko.data.DemoLearnService
import app.kiko.data.DemoMeService
import app.kiko.data.DemoPartnerService
import app.kiko.data.DemoProfileService
import app.kiko.data.DemoSalonService
import app.kiko.data.DemoBalanceService
import app.kiko.data.DemoGoldenSlotService
import app.kiko.data.LocalBalance
import app.kiko.data.LocalToneTranslate
import app.kiko.data.DemoToneTranslateService
import app.kiko.data.SupabaseToneTranslateService
import app.kiko.data.SupabaseBalanceService
import app.kiko.data.DemoThreeRegistersService
import app.kiko.data.DemoTranslator
import app.kiko.data.FeedService
import app.kiko.data.LearnService
import app.kiko.data.LocalCallAssist
import app.kiko.data.LocalGoldenSlot
import app.kiko.data.LocalThreeRegisters
import app.kiko.data.MeService
import app.kiko.data.PartnerService
import app.kiko.data.ProfileService
import app.kiko.data.SalonService
import app.kiko.data.SignedInUser
import app.kiko.data.SupabaseAccountService
import app.kiko.data.SupabaseCallAssistService
import app.kiko.data.SupabaseChatService
import app.kiko.data.SupabaseDailyStreakService
import app.kiko.data.SupabaseFeedService
import app.kiko.data.SupabaseGoldenSlotService
import app.kiko.data.SupabaseLearnService
import app.kiko.data.SupabaseMeService
import app.kiko.data.SupabasePartnerService
import app.kiko.data.SupabaseProfileService
import app.kiko.data.SupabaseProvider
import app.kiko.data.SupabaseSalonService
import app.kiko.data.SupabaseThreeRegistersService
import app.kiko.data.SupabaseTranslator
import app.kiko.feed.LocalRemoteTranslator
import app.kiko.main.MainScreen
import app.kiko.main.MainServices
import app.kiko.notifications.DemoNotificationService
import app.kiko.notifications.NotificationService
import app.kiko.notifications.SupabaseNotificationService
import app.kiko.onboarding.OnboardingFlow
import app.kiko.onboarding.OnboardingState
import app.kiko.onboarding.OnboardingStep
import app.kiko.onboarding.SignInScreen
import app.kiko.onboarding.WelcomeScreen
import app.kiko.onboarding.resumeFor
import app.kiko.plus.DemoSubscriptionService
import app.kiko.plus.PerksService
import app.kiko.plus.Store
import app.kiko.plus.StoreNotConnectedSubscriptionService
import app.kiko.plus.StoreSubscriptionService
import app.kiko.plus.SubscriptionService
import app.kiko.plus.SupabasePerksService
import app.kiko.resources.Res
import app.kiko.resources.err_server_unreachable
import app.kiko.salons.Salons
import app.kiko.ui.catalog.DesignCatalog
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoTheme
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/** Écran affiché par l'app. */
private sealed interface Screen {
    data object Loading : Screen

    data object Welcome : Screen

    data object SignIn : Screen

    data object Catalog : Screen

    /** L'app avec des partenaires d'exemple, sans compte ni serveur. */
    data object Demo : Screen

    data class Onboarding(
        val state: OnboardingState,
    ) : Screen

    data class Home(
        val firstName: String,
    ) : Screen
}

@OptIn(ExperimentalTime::class)
@Composable
fun App() {
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    val client = remember { runCatching { SupabaseProvider.shared() }.getOrNull() }
    val account: AccountService? = remember(client) { client?.let(::SupabaseAccountService) }
    val partners: PartnerService? = remember(client) { client?.let(::SupabasePartnerService) }
    val chats: ChatService? = remember(client) { client?.let(::SupabaseChatService) }
    // Sans serveur, l'écran Home n'est pas montré : la démo ne sert que de valeur par défaut.
    val me: MeService = remember(client) { client?.let(::SupabaseMeService) ?: DemoMeService() }
    val notifications: NotificationService? = remember(client) { client?.let(::SupabaseNotificationService) }
    val feed: FeedService = remember(client) { client?.let(::SupabaseFeedService) ?: DemoFeedService() }
    val learn: LearnService = remember(client) { client?.let(::SupabaseLearnService) ?: DemoLearnService() }
    val profile: ProfileService = remember(client) { client?.let(::SupabaseProfileService) ?: DemoProfileService() }
    val dailyStreak: DailyStreakService =
        remember(client) { client?.let(::SupabaseDailyStreakService) ?: DemoDailyStreakService() }
    val salons: SalonService = remember(client) { client?.let(::SupabaseSalonService) ?: DemoSalonService() }
    var screen by remember { mutableStateOf<Screen>(if (account == null) Screen.Welcome else Screen.Loading) }
    val scope = rememberCoroutineScope()
    // Ziko Plus : le magasin de la plateforme quand il est posé (iPhone, Android), sinon les achats restent fermés.
    val subscriptions: SubscriptionService =
        remember(client) {
            val store = Store.bridge
            if (client != null && store != null) {
                StoreSubscriptionService(store, client, scope)
            } else {
                StoreNotConnectedSubscriptionService()
            }
        }
    val perks: PerksService? = remember(client) { client?.let(::SupabasePerksService) }
    var beforeCatalog by remember { mutableStateOf<Screen>(Screen.Welcome) }

    // Une personne déjà connectée retrouve son accueil, ou reprend l'inscription là où elle l'a laissée.
    LaunchedEffect(account) {
        if (account == null) return@LaunchedEffect
        val user = runCatching { account.restore() }.getOrNull()
        screen = screenFor(user)
    }

    // Connexion Apple ou Google terminée dans le navigateur (retour par ziko://login) :
    // on quitte l'accueil ou le formulaire, jamais un écran déjà connecté.
    LaunchedEffect(account) {
        account?.signedInFromBrowser()?.collect { user ->
            val current = screen
            val waiting =
                current is Screen.Welcome ||
                    current is Screen.SignIn ||
                    (current is Screen.Onboarding && !current.state.accountCreated)
            if (waiting) screen = screenFor(user)
        }
    }

    KikoTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when (val current = screen) {
                Screen.Loading ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        KikoMascot(size = 96.dp)
                    }
                Screen.Catalog -> DesignCatalog(onClose = { screen = beforeCatalog }, startDark = Kiko.colors.isDark)
                Screen.Welcome ->
                    WelcomeScreen(
                        supabaseReady = account != null,
                        onStart = { native ->
                            screen = Screen.Onboarding(OnboardingState(nativeLanguages = setOf(native)))
                        },
                        onSignIn = { screen = Screen.SignIn },
                        onCatalog = {
                            beforeCatalog = screen
                            screen = Screen.Catalog
                        },
                        onDemo = { screen = Screen.Demo },
                        footnote = "${platformName()} · Supabase " +
                            if (account != null) "configuré" else "non configuré",
                    )
                Screen.SignIn ->
                    if (account != null) {
                        SignInScreen(
                            account = account,
                            onBack = { screen = Screen.Welcome },
                            onSignedIn = { screen = screenFor(it) },
                            onCreateAccount = { screen = Screen.Onboarding(OnboardingState()) },
                            onNeedsCode = { email ->
                                screen =
                                    Screen.Onboarding(OnboardingState(step = OnboardingStep.EmailCode, email = email))
                            },
                        )
                    }
                is Screen.Onboarding ->
                    if (account != null) {
                        OnboardingFlow(
                            state = current.state,
                            today = today,
                            account = account,
                            onChange = {
                                screen =
                                    if (it.step ==
                                        OnboardingStep.Done
                                    ) {
                                        Screen.Home(it.firstName.trim())
                                    } else {
                                        Screen.Onboarding(it)
                                    }
                            },
                            onExit = { screen = Screen.Welcome },
                            onSignIn = { screen = Screen.SignIn },
                            onSignedIn = { screen = screenFor(it) },
                        )
                    }
                Screen.Demo ->
                    CompositionLocalProvider(
                        LocalRemoteTranslator provides remember { DemoTranslator() },
                        LocalThreeRegisters provides remember { DemoThreeRegistersService() },
                        LocalGoldenSlot provides remember { DemoGoldenSlotService() },
                        LocalCallAssist provides remember { DemoCallAssistService() },
                        LocalBalance provides remember { DemoBalanceService() },
                        LocalToneTranslate provides remember { DemoToneTranslateService() },
                    ) {
                        MainScreen(
                            services = remember { MainServices.demo() },
                            firstName = "Martin",
                            onSignOut = { screen = Screen.Welcome },
                            onDeleteAccount = {},
                            startOnPartners = true,
                        )
                    }
                is Screen.Home ->
                    if (partners != null && chats != null && notifications != null) {
                        // Traduire par le serveur quand le téléphone ne sait pas (voir HybridTranslator).
                        val remoteTranslator = remember(client) { client?.let(::SupabaseTranslator) }
                        val threeRegisters = remember(client) { client?.let(::SupabaseThreeRegistersService) }
                        val goldenSlot = remember(client) { client?.let(::SupabaseGoldenSlotService) }
                        val callAssist = remember(client) { client?.let(::SupabaseCallAssistService) }
                        val balance = remember(client) { client?.let(::SupabaseBalanceService) }
                        val tone = remember(client) { client?.let(::SupabaseToneTranslateService) }
                        val chatCache = rememberChatCache()
                        val homeServices =
                            remember(
                                partners,
                                chats,
                                notifications,
                                subscriptions,
                                perks,
                                me,
                                feed,
                                learn,
                                profile,
                                dailyStreak,
                                salons,
                            ) {
                                MainServices(
                                    partners = partners,
                                    chats = chats,
                                    notifications = notifications,
                                    chatCache = chatCache,
                                    subscriptions = subscriptions,
                                    perks = perks,
                                    me = me,
                                    feed = feed,
                                    learn = learn,
                                    profile = profile,
                                    dailyStreak = dailyStreak,
                                    salons = salons,
                                    salonMedia = Salons.media,
                                )
                            }
                        CompositionLocalProvider(
                            LocalRemoteTranslator provides remoteTranslator,
                            LocalThreeRegisters provides threeRegisters,
                            LocalGoldenSlot provides goldenSlot,
                            LocalCallAssist provides callAssist,
                            LocalBalance provides balance,
                            LocalToneTranslate provides tone,
                        ) {
                            MainScreen(
                                services = homeServices,
                                firstName = current.firstName,
                                onSignOut = {
                                    screen = Screen.Welcome
                                    account?.let { a -> scope.launch { runCatching { a.signOut() } } }
                                },
                                onDeleteAccount = { reason ->
                                    account?.deleteAccount(reason)
                                        ?: throw AccountException(Res.string.err_server_unreachable)
                                },
                            )
                        }
                    }
            }
        }
    }
}

private fun screenFor(user: SignedInUser?): Screen =
    when {
        user == null -> Screen.Welcome
        user.firstName != null -> Screen.Home(user.firstName)
        else -> Screen.Onboarding(OnboardingState().resumeFor(user))
    }
