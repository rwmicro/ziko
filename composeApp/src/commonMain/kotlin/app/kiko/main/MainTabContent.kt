package app.kiko.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.data.PathStep
import app.kiko.chats.ChatsTab
import app.kiko.feed.FeedTabScreen
import app.kiko.learn.NotebookActions
import app.kiko.learn.NotebookTab
import app.kiko.partners.LearningTabs
import app.kiko.partners.PartnersTab
import app.kiko.resources.Res
import app.kiko.resources.word_noted
import app.kiko.salons.SalonStrip
import app.kiko.ui.components.KikoBottomBar
import app.kiko.ui.components.KikoMainTabs
import app.kiko.ui.components.KikoNavRail
import app.kiko.ui.components.LocalKikoWindow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Hauteur réservée sous le contenu pour la barre d'onglets flottante. */
internal val BarSpace = 100.dp

/** Avec le rail, rien ne flotte en bas : une simple marge suffit, plus la barre de gestes. */
@Composable
internal fun barSpace(): Dp =
    if (LocalKikoWindow.current.hasRail) {
        24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    } else {
        BarSpace
    }

/** Le contenu de l'onglet choisi. Partenaires, Discussions et Fil dessinent la barre eux-mêmes, sous leurs feuilles. */
@Composable
internal fun MainTabContent(session: MainSession, nav: MainNavigator, openConversation: (String) -> Unit) {
    val services = session.services
    val space = barSpace()
    val rail = LocalKikoWindow.current.hasRail
    val padding = PaddingValues(bottom = space)
    val bar: @Composable () -> Unit = { if (!rail) Box(Modifier.fillMaxSize()) { MainBar(session, nav) } }
    when (nav.tab) {
        TAB_PARTNERS ->
            PartnersTab(
                service = services.partners,
                opened = nav.openedPartner,
                onOpen = { nav.openedPartner = it },
                contentPadding = padding,
                onGreeted = { partnerId ->
                    session.scope.launch {
                        session.chats.refresh()
                        session.chats.conversations.firstOrNull { it.partnerId == partnerId }
                            ?.let { openConversation(it.id) }
                    }
                },
                onGreetingLimit = { session.plusUi.greetingLimit = true },
                bottomBar = bar,
                feed = services.feed,
                profile = services.profile,
                onOpenPost = { nav.push(Route.Post(it)) },
                learning = session.learning,
                onInvite = session::invite,
            )
        TAB_CHATS ->
            ChatsTab(
                store = session.chats,
                learn = services.learn,
                contentPadding = padding,
                onFindPartners = { nav.selectTab(TAB_PARTNERS) },
                bottomBar = bar,
                partners = services.partners,
                feed = services.feed,
                profile = services.profile,
                onOpenPost = { nav.push(Route.Post(it)) },
            )
        TAB_FEED -> FeedTab(session, nav, bar)
        TAB_NOTEBOOK -> {
            val noted = stringResource(Res.string.word_noted)
            NotebookTab(
                notebook = session.notebook,
                firstName = session.name,
                unlocked = session.unlocked,
                // Au retour d'une révision ou d'un parcours, les compteurs ont changé.
                refreshKey = session.chats.conversations.size to nav.routes.isEmpty(),
                bottomPadding = space,
                actions =
                    NotebookActions(
                        onReview = { nav.push(Route.Review) },
                        onPage = { page, stage -> nav.push(Route.Notebook(page, stage)) },
                        onSaved = { nav.push(Route.Saved) },
                        onPath = { nav.push(Route.Path(it, null)) },
                        onStep = { step, language -> nav.push(stepRoute(step, language)) },
                        onOpenConversation = openConversation,
                        onFindPartners = { nav.selectTab(TAB_PARTNERS) },
                        onNoted = { nav.toast = noted },
                    ),
            )
            bar()
        }
        TAB_ME -> {
            MeTab(
                myTag = session.myTag,
                firstName = session.name,
                summary = session.summary,
                streaks = session.chats.conversations.count { it.streak > 0 },
                plus = session.plus,
                profile = session.plusProfile,
                bottomPadding = space,
                onSettings = { nav.settings = it },
                onPlus = { session.plusUi.route = it },
                onTravel = { session.plusUi.travel = true },
                profileService = services.profile,
                learn = services.learn,
                onInvite = session::invite,
                onMyProfile = { nav.push(Route.MyProfile) },
                onProposals = { nav.push(Route.Proposals) },
                onEditProfile = { nav.push(Route.EditProfile) },
                dailyStreak = session.daily,
                onDailyStreak = { session.dailySheet = true },
            )
            bar()
        }
    }
}

@Composable
private fun FeedTab(session: MainSession, nav: MainNavigator, bar: @Composable () -> Unit) {
    val services = session.services
    FeedTabScreen(
        feed = services.feed,
        learn = services.learn,
        profile = services.profile,
        firstName = session.name,
        learningLanguage = session.learning,
        hasPartner = session.accepted.isNotEmpty(),
        refreshKey = nav.feedRefresh,
        // Le bouton crayon ne s'élève que s'il y a une barre dessous.
        bottomPadding = if (LocalKikoWindow.current.hasRail) 0.dp else BarSpace,
        onNewPost = { nav.push(Route.NewPost(it)) },
        onOpenNote = { nav.push(Route.Note(it)) },
        onFindPartners = { nav.selectTab(TAB_PARTNERS) },
        bottomBar = bar,
        salonStrip = if (session.unlocked) {
            { stacked ->
                SalonStrip(
                    services.salons,
                    onListen = { session.salon.join(it.id) },
                    onSeeAll = { nav.push(Route.Salons) },
                    language = LearningTabs.selected(session.learning),
                    stacked = stacked,
                )
            }
        } else {
            null
        },
    )
}

/**
 * Les onglets montrés ; Discussions porte le compteur des messages non lus, demandes comprises, et Carnet celui
 * des cartes à revoir.
 */
private class ShownTabs(session: MainSession, private val nav: MainNavigator) {
    val tabs = KikoMainTabs.mapIndexed { i, tab ->
        when (i) {
            TAB_CHATS -> tab.copy(badge = session.chats.unreadTotal)
            TAB_NOTEBOOK -> tab.copy(badge = session.notebook.dueTotal)
            else -> tab
        }
    }
    val selected = nav.tab

    fun select(position: Int) = nav.selectTab(position)
}

/** La barre d'onglets du téléphone. */
@Composable
private fun BoxScope.MainBar(session: MainSession, nav: MainNavigator) {
    val shown = ShownTabs(session, nav)
    KikoBottomBar(
        tabs = shown.tabs,
        selected = shown.selected,
        onSelect = shown::select,
        modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars),
        meAvatarName = session.name,
        meAvatarPath = session.myAvatarPath,
    )
}

/** Les mêmes onglets, à gauche, sur tablette et pliant ouvert. */
@Composable
internal fun MainRail(session: MainSession, nav: MainNavigator) {
    val shown = ShownTabs(session, nav)
    KikoNavRail(
        tabs = shown.tabs,
        selected = shown.selected,
        onSelect = shown::select,
        meAvatarName = session.name,
        meAvatarPath = session.myAvatarPath,
    )
}

/** Où mène l'étape du parcours : la note ou la mission en cours ; l'appel test s'explique sur le parcours. */
internal fun stepRoute(step: PathStep, language: String): Route =
    step.noteId?.let { Route.Note(it) }
        ?: step.missionId?.let { Route.Mission(it) }
        ?: Route.Path(language, null)
