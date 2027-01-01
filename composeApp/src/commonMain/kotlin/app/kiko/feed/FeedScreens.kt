package app.kiko.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kiko.data.FeedService
import app.kiko.data.LearnService
import app.kiko.data.Post
import app.kiko.data.ProfileService
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.feed_new_post
import app.kiko.resources.feed_pick_detail
import app.kiko.resources.notes_about
import app.kiko.ui.components.KikoBottomBarHeight
import app.kiko.ui.components.KikoFab
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoPaneDivider
import app.kiko.ui.components.KikoPullToRefresh
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.components.kikoTabInsets
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * L'onglet Communauté : timeline éditoriale pilotée par [FeedViewModel] (Pour toi · Notes · À corriger · Partenaires),
 * lecteur vocal intégré, fil de commentaires plein écran et feuilles d'actions.
 */
@Composable
internal fun FeedTabScreen(
    feed: FeedService,
    learn: LearnService,
    profile: ProfileService,
    firstName: String,
    learningLanguage: String,
    hasPartner: Boolean,
    refreshKey: Int,
    onNewPost: (prompt: String?) -> Unit,
    onOpenNote: (String) -> Unit,
    onFindPartners: () -> Unit,
    /** Hauteur de la barre d'onglets sur téléphone : le bouton crayon flotte au-dessus. */
    bottomPadding: Dp = 0.dp,
    bottomBar: @Composable () -> Unit = {},
    /** Les salons en direct, en haut de « Pour toi » ; null : pas encore ouverts (première discussion). */
    salonStrip: (@Composable (stacked: Boolean) -> Unit)? = null,
) {
    val vm = viewModel { FeedViewModel(feed, learn, profile) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val page = FeedPage(
        state = state,
        vm = vm,
        listening = rememberFeedListening(vm),
        firstName = firstName,
        learningLanguage = learningLanguage,
        hasPartner = hasPartner,
        salonStrip = salonStrip,
        onNewPost = onNewPost,
        onOpenNote = onOpenNote,
        onFindPartners = onFindPartners,
    )

    // Au retour sur l'onglet, et après une publication envoyée.
    LaunchedEffect(refreshKey) { vm.onShown() }
    LaunchedEffect(state.toast) {
        if (state.toast != null) {
            delay(2800)
            vm.dismissToast()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Kiko.colors.paper)) {
        // Tablette couchée : le fil d'un côté, les commentaires (ou les salons en direct) de l'autre.
        val wide = maxWidth >= SidePaneFrom
        val sideWidth = feedSideWidth(maxWidth)
        Row(Modifier.fillMaxSize()) {
            FeedColumn(
                page,
                wide = wide,
                fabBottom = (if (bottomPadding > 0.dp) KikoBottomBarHeight else 0.dp) + FabGap,
                bottomBar = bottomBar,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            if (wide) {
                KikoPaneDivider()
                Box(
                    Modifier
                        .width(sideWidth)
                        .fillMaxHeight()
                        .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                        .safeDrawingPadding(),
                ) {
                    val opened = state.opened
                    if (opened != null) {
                        key(opened.id) { OpenedPost(page, opened, feed) }
                    } else {
                        FeedSide(salonStrip, state.tab)
                    }
                }
            }
        }
        if (!wide) state.opened?.let { KikoFullScreen { OpenedPost(page, it, feed) } }
        FeedTabSheet(state, vm, feed, learningLanguage)
    }
}

/** Le fil, le crayon qui flotte au-dessus et le message de confirmation. */
@Composable
private fun FeedColumn(
    page: FeedPage,
    wide: Boolean,
    fabBottom: Dp,
    bottomBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = page.state
    val notesFilter = remember { NotesFilter() }
    val noteLanguages = state.notes.orEmpty().map { it.language }.distinct()
    val navigationBar = if (LocalKikoWindow.current.hasRail) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    } else {
        0.dp
    }
    Box(modifier) {
        KikoPullToRefresh(state.refreshing, page.vm::refresh, Modifier.fillMaxSize().kikoTabInsets()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = fabBottom + FabSize + FabGap + navigationBar),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                feedHeader(page, noteLanguages)
                feedError(page)
                if (state.tab == FilTab.Notes) {
                    feedNotes(page, noteLanguages, notesFilter)
                } else {
                    feedPosts(page, wide)
                }
            }
        }

        // Les notes ne s'écrivent pas ici : le crayon publie dans le fil.
        if (state.tab != FilTab.Notes) {
            Box(
                // Au bord du fil, pas dans la marge.
                Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = FeedWidth)
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(end = 20.dp, bottom = fabBottom),
            ) {
                KikoFab(
                    KikoIcons.Pencil,
                    stringResource(Res.string.feed_new_post),
                    { page.onNewPost(null) },
                    Modifier.align(Alignment.BottomEnd),
                    size = DpSize(FabSize, FabSize),
                )
            }
        }

        bottomBar()

        state.toast?.let {
            KikoToast(
                it.text(),
                Modifier.align(Alignment.BottomCenter).padding(bottom = fabBottom + FabSize + 8.dp),
            )
        }
    }
}

/** La publication ouverte ([start]) et ses commentaires, à jour de ce que dit le fil. */
@Composable
private fun OpenedPost(page: FeedPage, start: Post, feed: FeedService) {
    val vm = page.vm
    val post = page.state.posts?.firstOrNull { it.id == start.id } ?: start
    PostThread(
        post = post,
        feed = feed,
        reloadKey = page.state.threadReload,
        onBack = vm::closePost,
        onCountChange = { n -> vm.updateCommentCount(post.id, n) },
        onReport = { vm.openSheet(FeedSheet.ReportComment(post, it)) },
    ) { FeedPageCard(page, post, inThread = true) }
}

/** Le panneau de droite tant qu'aucune publication n'est ouverte : les salons, et à quoi il sert. */
@Composable
private fun FeedSide(salonStrip: (@Composable (stacked: Boolean) -> Unit)?, tab: FilTab) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        salonStrip?.invoke(true)
        val hint = if (tab == FilTab.Notes) Res.string.notes_about else Res.string.feed_pick_detail
        KikoMascotNote(stringResource(hint))
    }
}

/** Fil de 640 dp au plus et panneau : en dessous, les deux seraient à l'étroit. */
private val SidePaneFrom = 960.dp

/** Le fil : un peu plus large qu'un texte suivi, ses lignes commencent après la photo. */
internal val FeedWidth = 720.dp

/** Le panneau des commentaires dans [total] : ils y respirent, et le fil garde la plus grande part. */
internal fun feedSideWidth(total: Dp): Dp = (total * 0.4f).coerceIn(420.dp, 480.dp)

private val FabSize = 56.dp
private val FabGap = 16.dp
