package app.kiko.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.challenges.ChallengesTab
import app.kiko.chats.ChatsTab
import app.kiko.feed.FeedTabScreen
import app.kiko.partners.LearningTabs
import app.kiko.partners.PartnersTab
import app.kiko.salons.SalonStrip
import app.kiko.ui.components.KikoBottomBar
import app.kiko.ui.components.KikoMainTabs
import kotlinx.coroutines.launch

/** Hauteur réservée sous le contenu pour la barre d'onglets flottante. */
internal val BarSpace = 100.dp

/** Le contenu de l'onglet choisi. Partenaires, Discussions et Fil dessinent la barre eux-mêmes, sous leurs feuilles. */
@Composable
internal fun MainTabContent(session: MainSession, nav: MainNavigator, openConversation: (String) -> Unit) {
    val services = session.services
    val padding = PaddingValues(bottom = BarSpace)
    val bar: @Composable () -> Unit = { Box(Modifier.fillMaxSize()) { MainBar(session, nav) } }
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
        TAB_CHALLENGES -> {
            ChallengesTab(
                profile = services.profile,
                firstName = session.name,
                refreshKey = session.chats.conversations.size,
                bottomPadding = BarSpace,
                onOpenConversation = openConversation,
                onFindPartners = { nav.selectTab(TAB_PARTNERS) },
                learningLanguage = session.learning,
                onAnswerQuestion = { nav.push(Route.NewPost(it)) },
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
                bottomPadding = BarSpace,
                onSettings = { nav.settings = it },
                onPlus = { session.plusUi.route = it },
                onTravel = { session.plusUi.travel = true },
                onNotebook = { nav.push(Route.Notebook) },
                profileService = services.profile,
                learn = services.learn,
                onPath = if (session.unlocked) ({ nav.push(Route.Path(session.learning, null)) }) else null,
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
        bottomPadding = BarSpace,
        onNewPost = { nav.push(Route.NewPost(it)) },
        onOpenNote = { nav.push(Route.Note(it)) },
        onFindPartners = { nav.selectTab(TAB_PARTNERS) },
        bottomBar = bar,
        salonStrip = if (session.unlocked) {
            {
                SalonStrip(
                    services.salons,
                    onListen = { session.salon.join(it.id) },
                    onSeeAll = { nav.push(Route.Salons) },
                    language = LearningTabs.selected(session.learning),
                )
            }
        } else {
            null
        },
    )
}

/** La barre d'onglets ; Discussions porte le compteur des messages non lus, demandes comprises. */
@Composable
private fun BoxScope.MainBar(session: MainSession, nav: MainNavigator) {
    val unread = session.chats.unreadTotal
    val shown = KikoMainTabs.indices.filter { session.unlocked || it != TAB_CHALLENGES }
    KikoBottomBar(
        tabs = shown.map { i -> KikoMainTabs[i].let { if (i == TAB_CHATS) it.copy(badge = unread) else it } },
        selected = shown.indexOf(nav.tab),
        onSelect = { nav.selectTab(shown[it]) },
        modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars),
        meAvatarName = session.name,
        meAvatarPath = session.myAvatarPath,
    )
}
