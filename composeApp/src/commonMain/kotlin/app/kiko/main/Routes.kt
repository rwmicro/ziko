package app.kiko.main

import androidx.compose.runtime.Composable
import app.kiko.calls.CallEndScreen
import app.kiko.data.NoteDetail
import app.kiko.data.PathPartner
import app.kiko.feed.NewPostScreen
import app.kiko.feed.PostScreen
import app.kiko.learn.ImproveNoteScreen
import app.kiko.learn.MissionScreen
import app.kiko.learn.NoteActions
import app.kiko.learn.NoteScreen
import app.kiko.learn.NotebookPage
import app.kiko.learn.NotebookPageActions
import app.kiko.learn.NotebookScreen
import app.kiko.learn.NotebookState
import app.kiko.learn.PathScreen
import app.kiko.learn.ProposalsScreen
import app.kiko.learn.ReviewScreen
import app.kiko.learn.SavedScreen
import app.kiko.learn.WordStage
import app.kiko.partners.LearningTabs
import app.kiko.salons.SalonsScreen
import kotlinx.serialization.Serializable

/** Les écrans plein écran ouverts par-dessus les onglets, empilés : le retour ferme le dernier. */
internal sealed interface Route {
    /** Un formulaire en cours : sur tablette, le rail s'efface pour qu'un toucher à côté ne perde pas la saisie. */
    val hidesRail: Boolean get() = this is NewPost || this is ImproveNote || this == EditProfile

    /** Se retrouve après la mort du processus : l'écran recharge tout à partir d'un identifiant. */
    @Serializable
    sealed interface Restorable : Route

    @Serializable
    data class NewPost(
        val prompt: String?,
    ) : Restorable

    @Serializable
    data class Note(
        val id: String,
    ) : Restorable

    data class ImproveNote(
        val note: NoteDetail,
    ) : Route

    @Serializable
    data class Path(
        val language: String?,
        val level: String?,
    ) : Restorable

    @Serializable
    data class Mission(
        val id: String,
    ) : Restorable

    /** [stage] : la marche montrée d'abord dans « Tes mots ». */
    @Serializable
    data class Notebook(
        val page: NotebookPage = NotebookPage.Words,
        val stage: WordStage? = null,
    ) : Restorable

    /** La révision du jour : mots puis messages, d'une traite. */
    @Serializable
    data object Review : Restorable

    /** Les signets : notes et publications gardées. */
    @Serializable
    data object Saved : Restorable

    @Serializable
    data object Proposals : Restorable

    @Serializable
    data object MyProfile : Restorable

    @Serializable
    data object EditProfile : Restorable

    @Serializable
    data class CallEnd(
        val callId: String,
    ) : Restorable

    @Serializable
    data object Salons : Restorable

    /** Une publication ouverte depuis un profil ou les signets, avec ses commentaires. */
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
    /** Ouvrir une discussion avec une phrase déjà dans la saisie. */
    val practice: (conversationId: String, phrase: String) -> Unit = { _, _ -> },
    /** Un mot vient d'être noté. */
    val onNoted: () -> Unit = {},
)

@Composable
internal fun RouteHost(
    route: Route,
    actions: RouteActions,
    services: MainServices,
    notebook: NotebookState,
    firstName: String,
    learning: String,
    native: String,
    /** Les personnes avec qui je discute, pour les missions du parcours. */
    partners: List<PathPartner>,
    isPlus: Boolean,
) {
    val feed = services.feed
    val learn = services.learn
    val profile = services.profile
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
                notebook,
                route.id,
                partners,
                NoteActions(
                    onBack = actions.pop,
                    onImprove = { actions.push(Route.ImproveNote(it)) },
                    onOpenPath = { language, level -> actions.push(Route.Path(language, level)) },
                    // La note suivante prend la place de celle-ci : le retour ramène d'où l'on venait.
                    onNext = {
                        actions.pop()
                        actions.push(Route.Note(it))
                    },
                    onPractice = actions.practice,
                    onFindPartners = actions.findPartners,
                ),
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
        is Route.Notebook, Route.Review -> NotebookRoute(route, notebook, actions)
        Route.Saved ->
            SavedScreen(
                actions.pop,
                onOpenNote = { actions.push(Route.Note(it)) },
                onOpenPost = { actions.push(Route.Post(it)) },
            )
        Route.Proposals -> ProposalsScreen(learn, actions.pop)
        Route.MyProfile ->
            MyProfileScreen(services.partners, feed, profile, firstName, actions.pop) { actions.push(Route.Post(it)) }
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
                feedback = services.feedback,
            )
        Route.Salons ->
            SalonsScreen(
                services.salons,
                isPlus,
                learning,
                onBack = actions.pop,
                onListen = actions.joinSalon,
                onPaywall = actions.openPlus,
            )
    }
}

/** Le carnet à l'une de ses pages, ou la révision du jour. */
@Composable
private fun NotebookRoute(route: Route, notebook: NotebookState, actions: RouteActions) {
    if (route is Route.Notebook) {
        NotebookScreen(
            notebook,
            route.page,
            route.stage,
            NotebookPageActions(
                onBack = actions.pop,
                onReview = { actions.push(Route.Review) },
                onOpenConversation = actions.openConversation,
                onNoted = actions.onNoted,
            ),
        )
    } else {
        ReviewScreen(notebook, actions.pop)
    }
}
