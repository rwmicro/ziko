package app.kiko.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.kiko.FeatureFlags
import app.kiko.calls.CallOverlay
import app.kiko.notifications.rememberPushPermissionRequest
import app.kiko.salons.SalonLayer
import app.kiko.ui.components.KikoToast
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
    CompositionLocalProvider(LocalPhotoLoader provides loadPhoto) {
        Box(Modifier.fillMaxSize()) {
            MainTabContent(session, nav, openConversation)
            SettingsLayer(session, nav, askSystem, onSignOut, onDeleteAccount)
            RouteLayer(session, nav, openConversation)
            nav.toast?.let {
                KikoToast(it, Modifier.align(Alignment.BottomCenter).padding(bottom = BarSpace))
            }
            // Un salon en cours : sa salle, ou réduit au-dessus des onglets, puis son bilan.
            SalonLayer(session.salon, services.salons, BarSpace)
            NotificationPrimerLayer(session, askSystem)
            CrashReportLayer(session)
            MainPlusLayer(session, nav, openConversation)
            DailyStreakLayer(session)
            // Un appel audio, entrant ou sortant, passe par-dessus tout le reste ; à la fin, son résumé.
            CallOverlay(
                languages = session.learning to session.native,
                // Sous-titres et souffleur : Ziko Plus seulement.
                assistAllowed = FeatureFlags.PLUS_ENABLED && session.plus.isMember,
                onNoteWord = session::noteCallWord,
                onTalkEnded = { nav.push(Route.CallEnd(it)) },
            )
        }
    }
}
