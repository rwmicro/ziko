package app.kiko.main

import androidx.compose.runtime.Composable
import app.kiko.calls.CallEndScreen
import app.kiko.data.FeedService
import app.kiko.data.LearnService
import app.kiko.data.NoteDetail
import app.kiko.data.PartnerService
import app.kiko.data.PathPartner
import app.kiko.data.ProfileService
import app.kiko.data.SalonService
import app.kiko.feed.NewPostScreen
import app.kiko.feed.PostScreen
import app.kiko.learn.ImproveNoteScreen
import app.kiko.learn.MissionScreen
import app.kiko.learn.NoteScreen
import app.kiko.learn.NotebookScreen
import app.kiko.learn.PathScreen
import app.kiko.learn.ProposalsScreen
import app.kiko.salons.SalonsScreen

/** Les écrans plein écran ouverts par-dessus les onglets, empilés : le retour ferme le dernier. */
internal sealed interface Route {
    data class NewPost(
        val prompt: String?,
    ) : Route

    data class Note(
        val id: String,
    ) : Route

    data class ImproveNote(
        val note: NoteDetail,
    ) : Route

    data class Path(
        val language: String?,
        val level: String?,
    ) : Route

    data class Mission(
        val id: String,
    ) : Route

    data object Notebook : Route

    data object Proposals : Route

    data object MyProfile : Route

    data object EditProfile : Route

    data class CallEnd(
        val callId: String,
    ) : Route

    data object Salons : Route

    /** Une publication ouverte depuis un profil, avec ses commentaires. */
    data class Post(
        val post: app.kiko.data.Post,
    ) : Route
}

/** Ce que les écrans empilés peuvent demander à l'écran principal. */
@Suppress("LongParameterList") // un rappel par destination
internal class RouteActions(
    val push: (Route) -> Unit,
    val pop: () -> Unit,
    val openConversation: (String) -> Unit,
    val findPartners: () -> Unit,
    val openChats: () -> Unit,
    val onPublished: () -> Unit,
    val onProposalSent: () -> Unit,
    /** Le profil est enregistré : le nouveau prénom remonte à l'écran principal. */
    val onProfileSaved: (String) -> Unit,
    /** Entrer dans un salon (l'écran de la salle passe par-dessus). */
    val joinSalon: (String) -> Unit = {},
    /** L'abonnement Plus, pour animer un salon. */
    val openPlus: () -> Unit = {},
)

@Composable
internal fun RouteHost(
    route: Route,
    actions: RouteActions,
    feed: FeedService,
    learn: LearnService,
    profile: ProfileService,
    firstName: String,
    learning: String,
    native: String,
    partners: List<PathPartner>,
    partnerService: PartnerService,
    salons: SalonService,
    isPlus: Boolean,
) {
    when (route) {
        is Route.NewPost ->
            NewPostScreen(
                feed = feed,
                language = learning,
                prompt = route.prompt,
                onClose = actions.pop,
                onPublished = actions.onPublished,
                authorName = firstName,
            )
        is Route.Note ->
            NoteScreen(
                learn,
                route.id,
                onBack = actions.pop,
                onImprove = { actions.push(Route.ImproveNote(it)) },
                onPractice = actions.findPartners,
                onOpenPath = { language, level -> actions.push(Route.Path(language, level)) },
            )
        is Route.ImproveNote -> ImproveNoteScreen(learn, route.note, actions.pop, actions.onProposalSent)
        is Route.Path ->
            PathScreen(
                learn,
                route.language,
                route.level,
                onBack = actions.pop,
                onOpenNote = { actions.push(Route.Note(it)) },
                onOpenMission = { actions.push(Route.Mission(it)) },
                onCallTest = actions.openChats,
            )
        is Route.Mission ->
            MissionScreen(
                learn,
                route.id,
                partners,
                onBack = actions.pop,
                onOpenConversation = actions.openConversation,
                onFindPartner = actions.findPartners,
            )
        Route.Notebook -> NotebookScreen(learn, learning, actions.pop)
        Route.Proposals -> ProposalsScreen(learn, actions.pop)
        Route.MyProfile ->
            MyProfileScreen(partnerService, feed, profile, firstName, actions.pop) { actions.push(Route.Post(it)) }
        is Route.Post -> PostScreen(feed, route.post, actions.pop)
        Route.EditProfile -> EditProfileScreen(profile, actions.pop, actions.onProfileSaved)
        is Route.CallEnd ->
            CallEndScreen(
                profile,
                route.callId,
                learning,
                native,
                onClose = actions.pop,
                onProposeCall = actions.openConversation,
            )
        Route.Salons ->
            SalonsScreen(
                salons,
                isPlus,
                learning,
                onBack = actions.pop,
                onListen = actions.joinSalon,
                onPaywall = actions.openPlus,
            )
    }
}
