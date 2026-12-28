package app.kiko.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.kiko.data.Partner
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Index des onglets, dans l'ordre de KikoMainTabs. */
internal const val TAB_PARTNERS = 0
internal const val TAB_CHATS = 1
internal const val TAB_FEED = 2
internal const val TAB_CHALLENGES = 3
internal const val TAB_ME = 4

/**
 * Où en est la personne dans l'app : l'onglet, les écrans empilés dessus, les réglages et la fiche ouverte.
 * Survit à la mort du processus (voir [Saver]), sauf ce qui porte un objet chargé du serveur.
 */
@Stable
internal class MainNavigator(startTab: Int) {
    var tab by mutableIntStateOf(startTab)
        private set
    val routes = mutableStateListOf<Route>()
    var settings by mutableStateOf<SettingsSection?>(null)
    var openedPartner by mutableStateOf<Partner?>(null)

    /** Un message bref, montré au-dessus de la barre d'onglets. */
    var toast by mutableStateOf<String?>(null)

    /** Augmente quand le Fil doit se recharger (publication envoyée). */
    var feedRefresh by mutableIntStateOf(0)
        private set

    /** Change d'onglet et ferme tout ce qui le couvrait. */
    fun selectTab(index: Int) {
        tab = index
        openedPartner = null
        settings = null
        routes.clear()
    }

    fun push(route: Route) {
        routes.add(route)
    }

    fun pop() {
        if (routes.isNotEmpty()) routes.removeAt(routes.lastIndex)
    }

    fun published() {
        routes.clear()
        feedRefresh++
    }

    internal fun save(): String {
        // Une publication ou une note ouverte porte l'objet entier : la pile s'arrête juste avant.
        val kept = routes.takeWhile { it is Route.Restorable }.map { it as Route.Restorable }
        return Json.encodeToString(SavedNavigation(tab, settings, kept))
    }

    companion object {
        internal fun restore(saved: String): MainNavigator? =
            runCatching { Json.decodeFromString<SavedNavigation>(saved) }.getOrNull()?.let { s ->
                MainNavigator(s.tab).apply {
                    settings = s.settings
                    routes.addAll(s.routes)
                }
            }

        val Saver: Saver<MainNavigator, String> = Saver(save = { it.save() }, restore = { restore(it) })
    }
}

@Serializable
private data class SavedNavigation(
    val tab: Int,
    val settings: SettingsSection?,
    val routes: List<Route.Restorable>,
)

@Composable
internal fun rememberMainNavigator(startTab: Int): MainNavigator =
    rememberSaveable(saver = MainNavigator.Saver) { MainNavigator(startTab) }
