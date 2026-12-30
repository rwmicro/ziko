package app.kiko.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.FeatureFlags
import app.kiko.calls.CallOverlay
import app.kiko.learn.BookmarkToast
import app.kiko.learn.LocalBookmarks
import app.kiko.notifications.rememberPushPermissionRequest
import app.kiko.salons.SalonLayer
import app.kiko.ui.components.KikoSheetHost
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.LocalKikoSheetHost
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.components.LocalPhotoLoader

/**
 * L'app une fois connecté : cinq onglets, en commençant par le Fil et ses premiers pas.
 *
 * - [MainSession] : ce qui vit le temps de la connexion (discussions, Plus, salon, profil) ;
 * - [MainNavigator] : où en est la personne (onglet, écrans empilés) ;
 * - [MainEffects] : ce qui se charge sans rien dessiner ;
 * - MainTabContent.kt et MainOverlays.kt : ce qui se dessine, de bas en haut.
 */
@Composable
fun MainScreen(
    services: MainServices,
    firstName: String,
    onSignOut: () -> Unit,
    /** Supprime le compte côté serveur, avec la raison choisie ; une erreur est montrée dans la feuille. */
    onDeleteAccount: suspend (exitReason: String?) -> Unit,
    startOnPartners: Boolean = false,
    nativeLanguage: String = "fr",
    learningLanguage: String = "id",
) {
    val session = rememberMainSession(services, firstName, nativeLanguage, learningLanguage)
    val nav = rememberMainNavigator(if (startOnPartners) TAB_PARTNERS else TAB_FEED)
    val askSystem = rememberPushPermissionRequest(session.alerts::onSystemAnswer)
    val openConversation: (String) -> Unit = { conv ->
        nav.selectTab(TAB_CHATS)
        session.chats.openConversation(conv)
    }
    MainEffects(session, nav, openConversation)

    // Les photos de profil se téléchargent comme les médias du fil (même bucket).
    val loadPhoto: suspend (String) -> ByteArray =
        remember(services) { { path -> services.feed.media(path) } }
    CompositionLocalProvider(LocalPhotoLoader provides loadPhoto, LocalBookmarks provides session.bookmarks) {
        val sheets = remember { KikoSheetHost() }
        val rail = LocalKikoWindow.current.hasRail && nav.routes.lastOrNull()?.hidesRail != true
        Box(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxSize()) {
                if (rail) MainRail(session, nav)
                // Le rail a déjà pris la marge de gauche (encoche d'un téléphone couché).
                val inset =
                    if (rail) {
                        Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                    } else {
                        Modifier
                    }
                Box(Modifier.weight(1f).fillMaxHeight().then(inset)) {
                    CompositionLocalProvider(LocalKikoSheetHost provides sheets) {
                        TabsWithAnnouncement(session, nav, openConversation)
                        SettingsLayer(session, nav, askSystem, onSignOut, onDeleteAccount)
                        RouteLayer(session, nav, openConversation)
                    }
                    // Au-dessus de la barre du bas d'une note.
                    BookmarkToast(session.bookmarks, barSpace() + 56.dp)
                    nav.toast?.let {
                        KikoToast(it, Modifier.align(Alignment.BottomCenter).padding(bottom = barSpace()))
                    }
                }
            }
            // Les feuilles de l'onglet et de ses écrans, par-dessus le rail.
            with(sheets) { Sheets() }
            // Un salon en cours : sa salle, ou réduit au-dessus des onglets (ou de la saisie), puis son bilan.
            SalonLayer(session.salon, services.salons, BarSpace)
            NotificationPrimerLayer(session, askSystem)
            CrashReportLayer(session)
            MainPlusLayer(session, nav, openConversation)
            DailyStreakLayer(session)
            // Un appel, entrant ou sortant, passe par-dessus tout le reste ; à la fin, son résumé.
            CallOverlay(
                languages = session.learning to session.native,
                // Sous-titres et souffleur : Ziko Plus seulement.
                assistAllowed = FeatureFlags.PLUS_ENABLED && session.plus.isMember,
                onNoteWord = session::noteCallWord,
                onTalkEnded = { nav.push(Route.CallEnd(it)) },
                onReport = session.chats::reportFromCall,
            )
        }
    }
}

/** L'onglet, sous l'annonce de l'équipe s'il y en a une. Une discussion ou une fiche ouverte la cache. */
@Composable
private fun TabsWithAnnouncement(session: MainSession, nav: MainNavigator, openConversation: (String) -> Unit) {
    val announcement = rememberAnnouncement(session.native)
        ?.takeIf { session.chats.openId == null && nav.openedPartner == null }
    Column(Modifier.fillMaxSize()) {
        announcement?.let { AnnouncementBanner(it) }
        val inset =
            if (announcement == null) {
                Modifier
            } else {
                // Le bandeau a déjà pris la place de la barre d'état.
                Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            }
        Box(Modifier.weight(1f).fillMaxWidth().then(inset)) { MainTabContent(session, nav, openConversation) }
    }
}
