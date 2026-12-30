package app.kiko.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.kiko.chats.kindLabel
import app.kiko.data.MessageKind
import app.kiko.data.ProfilePhotoChanges
import app.kiko.ui.components.guarded
import app.kiko.i18n.uiLanguage
import app.kiko.notifications.AppVisibility
import app.kiko.notifications.DeepLinks
import app.kiko.notifications.PushRegistry
import app.kiko.notifications.UpcomingCall
import app.kiko.notifications.WidgetBridge
import app.kiko.notifications.widgetSnapshot
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/** Tout ce que l'écran principal charge ou suit sans rien dessiner. */
@OptIn(ExperimentalTime::class)
@Composable
internal fun MainEffects(session: MainSession, nav: MainNavigator, openConversation: (String) -> Unit) {
    val services = session.services
    val chats = session.chats

    // À chaque retour dans l'app : la flamme du jour, les cartes à revoir, et les messages écrits hors ligne retentent.
    LifecycleResumeEffect(session) {
        val jobs = listOf(
            session.scope.launch { session.openToday() },
            session.scope.launch { session.notebook.loadCards() },
        )
        chats.wakeOutbox()
        onPauseOrDispose { jobs.forEach { it.cancel() } }
    }

    LaunchedEffect(session) { services.partners.markActive() }
    // La langue du téléphone a pu changer depuis la dernière fois : les notifications la suivent.
    val language = uiLanguage()
    LaunchedEffect(session, language) { guarded({}) { services.profile.setUiLanguage(language) } }
    LaunchedEffect(session) { session.plus.load() }
    LaunchedEffect(session, session.unlocked) { if (session.unlocked) session.rememberUnlocked() }
    LaunchedEffect(session) { chats.start() }
    LaunchedEffect(session) { session.bookmarks.load() }
    LaunchedEffect(session) { session.myTag = services.partners.myTag() }
    LaunchedEffect(session) {
        PushRegistry.attach(services.notifications)
        session.alerts.load()
    }

    // Ouvrir une fiche de partenaire laisse une visite : la personne la verra sur son écran « Visites du profil ».
    LaunchedEffect(nav.openedPartner?.id) { nav.openedPartner?.id?.let { services.partners.recordVisit(it) } }
    // Revenir sur Moi recharge la ville et les compteurs (une correction a pu arriver entre-temps).
    LaunchedEffect(session, nav.tab, session.name) { if (nav.tab == TAB_ME) session.reloadSummary() }
    val photoChanges by ProfilePhotoChanges.count.collectAsState()
    LaunchedEffect(session, photoChanges, session.name) {
        session.myAvatarPath = runCatching { services.profile.stats().avatarPath }.getOrNull()
    }

    // Les widgets et les activités en direct suivent la liste des discussions.
    LaunchedEffect(session) {
        var calls = emptyList<UpcomingCall>()
        snapshotFlow { chats.conversations }.collect { list ->
            if (chats.loading) return@collect
            calls = runCatching { services.notifications.upcomingCalls() }.getOrDefault(calls)
            val kinds = MessageKind.entries.mapNotNull { k -> kindLabel(k)?.let { k to getString(it) } }.toMap()
            WidgetBridge.publish(widgetSnapshot(list, calls, Clock.System.now(), kinds))
        }
    }

    // Les notifications de la discussion ouverte se taisent.
    LaunchedEffect(session) {
        snapshotFlow { chats.openId }.collect { AppVisibility.openConversation = it }
    }

    // Une notification touchée ouvre sa discussion, « Aide et contact », ou le Carnet.
    val tap by DeepLinks.taps.collectAsState()
    LaunchedEffect(tap) {
        val t = tap ?: return@LaunchedEffect
        DeepLinks.consume()
        if (t.opensHelp) {
            nav.selectTab(TAB_ME)
            nav.settings = SettingsSection.Help
        }
        if (t.opensNotebook) nav.selectTab(TAB_NOTEBOOK)
        val conv = t.conversationId ?: return@LaunchedEffect
        nav.selectTab(TAB_CHATS)
        if (chats.conversations.none { it.id == conv }) chats.refresh()
        if (chats.conversations.any { it.id == conv }) openConversation(conv)
    }

    LaunchedEffect(nav.toast) {
        if (nav.toast != null) {
            delay(TOAST_DURATION)
            nav.toast = null
        }
    }
}

private val TOAST_DURATION = 2500.milliseconds
