package app.kiko

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.auth.AccountDeletion
import app.kiko.auth.rememberSocialSignIn
import app.kiko.chats.rememberChatCache
import app.kiko.data.AccountService
import app.kiko.data.SignedInUser
import app.kiko.data.SupabaseAccountService
import app.kiko.data.SupabaseProvider
import app.kiko.device.appVersionLabel
import app.kiko.i18n.ProvideAppLanguage
import app.kiko.i18n.uiLanguage
import app.kiko.main.AssistServices
import app.kiko.main.MainScreen
import app.kiko.main.MainServices
import app.kiko.main.ProvideAssist
import app.kiko.onboarding.OnboardingFlow
import app.kiko.onboarding.OnboardingState
import app.kiko.onboarding.OnboardingStep
import app.kiko.onboarding.ResetPasswordScreen
import app.kiko.onboarding.SignInScreen
import app.kiko.onboarding.WelcomeScreen
import app.kiko.onboarding.resumeFor
import app.kiko.plus.Store
import app.kiko.plus.StoreNotConnectedSubscriptionService
import app.kiko.plus.StoreSubscriptionService
import app.kiko.plus.SubscriptionService
import app.kiko.ui.catalog.DesignCatalog
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.ProvideKikoWindow
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoTheme
import io.github.jan.supabase.SupabaseClient
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/** La langue, le thème et la taille de la fenêtre, lus par tous les écrans. */
@Composable
private fun KikoApp(content: @Composable () -> Unit) {
    ProvideAppLanguage { KikoTheme { ProvideKikoWindow(content) } }
}

@OptIn(ExperimentalTime::class)
@Composable
fun App() {
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    val client = remember { runCatching { SupabaseProvider.shared() }.getOrNull() }
    val account: AccountService? = remember(client) { client?.let(::SupabaseAccountService) }
    var screen by rememberSaveable(stateSaver = Screen.Saver) { mutableStateOf<Screen>(Screen.Loading) }
    var beforeCatalog by remember { mutableStateOf<Screen>(Screen.Welcome) }
    val scope = rememberCoroutineScope()
    val sessionViewModels = rememberSessionViewModels()

    // Une personne déjà connectée retrouve son accueil, ou reprend l'inscription là où elle l'a laissée.
    LaunchedEffect(account) {
        if (screen != Screen.Loading) return@LaunchedEffect
        screen = screenFor(runCatching { account?.restore() }.getOrNull())
        // Demandé dès l'accueil : les boutons Apple et Google sont prêts quand on ouvre l'inscription.
        if (screen == Screen.Welcome) account?.socialProviders()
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

    KikoApp {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AppGateHost(client, exempt = screen == Screen.Demo || screen == Screen.Catalog) {
                when (val current = screen) {
                    Screen.Loading ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            KikoMascot(size = 96.dp)
                        }
                    Screen.Catalog ->
                        DesignCatalog(onClose = { screen = beforeCatalog }, startDark = Kiko.colors.isDark)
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
                            footnote = "${platformName()} · Ziko ${appVersionLabel()} · Supabase " +
                                if (account != null) "configuré" else "non configuré",
                        )
                    Screen.Demo ->
                        ProvideSessionViewModels(sessionViewModels) {
                            ProvideAssist(remember { AssistServices.demo() }) {
                                MainScreen(
                                    services = remember { MainServices.demo() },
                                    firstName = "Martin",
                                    onSignOut = {
                                        screen = Screen.Welcome
                                        sessionViewModels.clear()
                                    },
                                    onDeleteAccount = {},
                                    startOnPartners = true,
                                )
                            }
                        }
                    is Screen.Home ->
                        if (client != null && account != null) {
                            ProvideSessionViewModels(sessionViewModels) {
                                HomeScreen(
                                    client = client,
                                    account = account,
                                    firstName = current.firstName,
                                    onSignOut = {
                                        // L'accueil ne revient qu'une fois la session oubliée : se reconnecter
                                        // trop vite effacerait sinon la nouvelle.
                                        screen = Screen.Loading
                                        scope.launch {
                                            account.signOut()
                                            sessionViewModels.clear()
                                            screen = Screen.Welcome
                                        }
                                    },
                                )
                            }
                        }
                    else -> if (account != null) AccountScreens(current, account, today) { screen = it }
                }
            }
        }
    }
}

/** Connexion, mot de passe oublié et inscription. */
@Composable
private fun AccountScreens(
    current: Screen,
    account: AccountService,
    today: LocalDate,
    go: (Screen) -> Unit,
) {
    when (current) {
        Screen.SignIn ->
            SignInScreen(
                account = account,
                onBack = { go(Screen.Welcome) },
                onSignedIn = { go(screenFor(it)) },
                onCreateAccount = { go(Screen.Onboarding(OnboardingState())) },
                onNeedsCode = { email ->
                    go(Screen.Onboarding(OnboardingState(step = OnboardingStep.EmailCode, email = email)))
                },
                onForgotPassword = { email -> go(Screen.ResetPassword(email)) },
            )
        is Screen.ResetPassword ->
            ResetPasswordScreen(
                account = account,
                initialEmail = current.email,
                onBack = { go(Screen.SignIn) },
                onSignedIn = { go(screenFor(it)) },
            )
        is Screen.Onboarding ->
            if (!signupsOpen(current.state)) {
                SignupsClosedScreen(onSignIn = { go(Screen.SignIn) })
            } else {
                OnboardingFlow(
                    state = current.state,
                    today = today,
                    account = account,
                    onChange = {
                        val done = it.step == OnboardingStep.Done
                        go(if (done) Screen.Home(it.firstName.trim()) else Screen.Onboarding(it))
                    },
                    onExit = { go(Screen.Welcome) },
                    onSignIn = { go(Screen.SignIn) },
                    onSignedIn = { go(screenFor(it)) },
                )
            }
        else -> Unit
    }
}

/** Seule la création d'un compte se ferme : un compte déjà créé finit toujours son inscription. */
@Composable
private fun signupsOpen(state: OnboardingState): Boolean {
    if (state.accountCreated || state.step != OnboardingStep.Account) return true
    return LocalAppConfig.current.signupsOpen(state.nativeLanguages.ifEmpty { setOf(uiLanguage()) })
}

@Composable
private fun HomeScreen(
    client: SupabaseClient,
    account: AccountService,
    firstName: String,
    onSignOut: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Ziko Plus : le magasin de la plateforme quand il est posé (iPhone, Android), sinon les achats restent fermés.
    val subscriptions: SubscriptionService =
        remember(client) {
            Store.bridge?.let { StoreSubscriptionService(it, client, scope) } ?: StoreNotConnectedSubscriptionService()
        }
    val chatCache = rememberChatCache()
    val services = remember(client, chatCache, subscriptions) {
        MainServices.supabase(client, chatCache, subscriptions)
    }
    val socialSignIn = rememberSocialSignIn(account)
    val accountDeletion = remember(account, socialSignIn) { AccountDeletion(account, socialSignIn) }
    ProvideAssist(remember(client) { AssistServices.supabase(client) }) {
        MainScreen(
            services = services,
            firstName = firstName,
            onSignOut = onSignOut,
            onDeleteAccount = accountDeletion::delete,
        )
    }
}

private fun screenFor(user: SignedInUser?): Screen =
    when {
        user == null -> Screen.Welcome
        user.firstName != null -> Screen.Home(user.firstName)
        else -> Screen.Onboarding(OnboardingState().resumeFor(user))
    }
