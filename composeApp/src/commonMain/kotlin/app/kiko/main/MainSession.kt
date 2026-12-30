package app.kiko.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.kiko.calls.CallWord
import app.kiko.chats.ChatStore
import app.kiko.data.AccountException
import app.kiko.data.Conversation
import app.kiko.data.ConversationStatus
import app.kiko.data.DailyStreak
import app.kiko.data.MeSummary
import app.kiko.data.PathPartner
import app.kiko.data.WordSource
import app.kiko.data.formatHandle
import app.kiko.data.isTemporaryFailure
import app.kiko.device.CrashReport
import app.kiko.device.CrashReports
import app.kiko.device.Sharing
import app.kiko.learn.Bookmarks
import app.kiko.learn.NotebookState
import app.kiko.notifications.LocalStore
import app.kiko.notifications.NotificationController
import app.kiko.notifications.PushRegistry
import app.kiko.notifications.WidgetBridge
import app.kiko.plus.DemoPerksService
import app.kiko.plus.PlusController
import app.kiko.plus.PlusProfile
import app.kiko.resources.Res
import app.kiko.resources.invite_text
import app.kiko.resources.invite_text_plain
import app.kiko.salons.SalonController
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString

/** Ce qui vit tant que la personne reste connectée : discussions, notifications, Plus, salon, profil. */
@Stable
internal class MainSession(
    val services: MainServices,
    val scope: CoroutineScope,
    firstName: String,
    private val defaultNative: String,
    private val defaultLearning: String,
) {
    val chats = ChatStore(services.chats, scope, services.chatCache)
    val alerts = NotificationController(services.notifications, scope)
    val plus = PlusController(
        services.subscriptions,
        scope,
        visitsSource = services.perks?.let { p -> { p.profileVisits() } },
    )
    val plusUi = PlusUiState()
    val bookmarks = Bookmarks(services.bookmarks, scope)
    val notebook = NotebookState(services.learn, services.profile, { learning }, { native })
    val perks = services.perks ?: DemoPerksService { plus.isMember }
    val salon = SalonController(services.salons, scope, services.salonMedia) { pin, language, title ->
        services.learn.addWord(pin.term, language, pin.meaning, source = WordSource.Salon, sourceName = title)
    }

    /** Le prénom peut changer depuis « Modifier le profil ». */
    var name by mutableStateOf(firstName)
    var summary by mutableStateOf(MeSummary())

    /** Mon identifiant « Prénom#1234 ». */
    var myTag by mutableStateOf<Int?>(null)

    /** Ma photo de profil, pour le bouton « Moi » de la barre. */
    var myAvatarPath by mutableStateOf<String?>(null)

    var daily by mutableStateOf<DailyStreak?>(null)
    var dailyBanner by mutableStateOf(false)
    var dailySheet by mutableStateOf(false)

    val learning: String get() = summary.learningLanguage ?: defaultLearning
    val native: String get() = summary.nativeLanguage ?: defaultNative

    val accepted: List<Conversation>
        get() = chats.conversations.filter { it.status == ConversationStatus.Accepted }

    private var unlockedBefore by mutableStateOf(LocalStore.get(UNLOCKED_KEY) != null)

    /**
     * Salons, série à deux et parcours n'apparaissent qu'après la première discussion acceptée : le premier
     * jour, une seule chose à faire, saluer quelqu'un. Une fois ouverts, ils le restent.
     */
    val unlocked: Boolean get() = unlockedBefore || accepted.isNotEmpty()

    fun rememberUnlocked() {
        if (unlockedBefore) return
        unlockedBefore = true
        LocalStore.set(UNLOCKED_KEY, "1")
    }

    val pathPartners: List<PathPartner>
        get() = accepted.map { PathPartner(it.partnerId, it.partnerName, it.id, it.partnerNativeLanguage) }

    /** Ce que les écrans Plus savent de la personne : le premier partenaire accepté sert au Duo. */
    val plusProfile: PlusProfile
        get() {
            val partner = accepted.firstOrNull()
            return PlusProfile(
                name.trim(),
                native,
                learning,
                level = summary.level,
                partnerId = partner?.partnerId,
                partnerName = partner?.partnerName,
            )
        }

    /** La première ouverture du jour ajoute une flamme et montre la bannière. */
    suspend fun openToday() {
        val s = services.dailyStreak.openToday() ?: return
        daily = s
        if (s.firstOpen) dailyBanner = true
    }

    suspend fun reloadSummary() {
        summary = runCatching { services.me.summary() }.getOrDefault(summary)
    }

    /** Dans la langue de l'appel, pas celle du profil : on peut en apprendre deux. */
    fun noteCallWord(word: CallWord) {
        scope.launch {
            notebook.addWord(
                word.term,
                word.language ?: learning,
                word.meaning,
                source = WordSource.Call,
                sourceName = word.partnerName,
            )
        }
    }

    /** Pratiquer une note : la discussion s'ouvre avec [phrase] dans la saisie, rien n'est envoyé. */
    fun practice(conversationId: String, phrase: String) = chats.suggestDraft(conversationId, phrase)

    /** « Rejoins-moi sur Ziko », avec mon identifiant pour qu'on me retrouve. */
    fun invite() {
        scope.launch {
            val tag = myTag
            Sharing.text(
                if (tag == null) {
                    getString(Res.string.invite_text_plain)
                } else {
                    getString(Res.string.invite_text, formatHandle(name, tag))
                },
            )
        }
    }

    /** Envoie le rapport ; sans réseau, il attend la prochaine ouverture. */
    fun sendCrash(report: CrashReport) {
        scope.launch {
            try {
                services.feedback.reportCrash(report)
                CrashReports.forget()
            } catch (e: AccountException) {
                if (!e.isTemporaryFailure()) CrashReports.forget()
            }
        }
    }

    /** Ce téléphone oublie la personne : notifications, widgets et discussions gardées. */
    suspend fun forgetDevice(accountDeleted: Boolean) {
        if (accountDeleted) {
            PushRegistry.detach()
        } else {
            // Hors ligne, on n'attend pas le serveur pour se déconnecter.
            withTimeoutOrNull(PUSH_SIGN_OUT_TIMEOUT) { runCatching { PushRegistry.signOut() } }
        }
        LocalStore.set(UNLOCKED_KEY, null)
        WidgetBridge.clear()
        chats.forgetDevice()
    }
}

private const val UNLOCKED_KEY = "first_chat_done"
private val PUSH_SIGN_OUT_TIMEOUT = 3.seconds

@Composable
internal fun rememberMainSession(
    services: MainServices,
    firstName: String,
    native: String,
    learning: String,
): MainSession {
    val scope = rememberCoroutineScope()
    return remember(services, firstName) { MainSession(services, scope, firstName, native, learning) }
}
