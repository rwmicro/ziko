@file:OptIn(ExperimentalTime::class)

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kiko.chats.CorrectSheet
import app.kiko.chats.SheetOverlay
import app.kiko.data.ChatMessage
import app.kiko.data.FeedService
import app.kiko.data.LearnService
import app.kiko.data.Post
import app.kiko.data.PostKind
import app.kiko.data.ProfileService
import app.kiko.i18n.text
import app.kiko.media.audioType
import app.kiko.media.rememberVoicePlayer
import app.kiko.partners.LearningLanguageTabs
import app.kiko.partners.LearningTabs
import app.kiko.partners.LearningTabsSheet
import app.kiko.resources.Res
import app.kiko.resources.common_retry
import app.kiko.resources.feed_empty_message
import app.kiko.resources.feed_empty_title
import app.kiko.resources.feed_new_post
import app.kiko.resources.feed_pick_detail
import app.kiko.resources.feed_title
import app.kiko.resources.feed_welcome
import app.kiko.resources.notes_about
import app.kiko.ui.components.KikoBottomBarHeight
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFab
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoPaneDivider
import app.kiko.ui.components.KikoPullToRefresh
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.KikoTopTabs
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.components.kikoTabInsets
import app.kiko.ui.theme.Kiko
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * L'onglet Communauté : timeline éditoriale pilotée par [FeedViewModel] (Pour toi · Notes · À corriger · Partenaires),
 * lecteur vocal intégré, fil de commentaires plein écran et feuilles d'actions.
 */
@Suppress("CyclomaticComplexMethod") // un état par onglet du fil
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
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    val vm = viewModel { FeedViewModel(feed, learn, profile) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val player = rememberVoicePlayer()
    var playing by remember { mutableStateOf<String?>(null) }
    val notesFilter = remember { NotesFilter() }
    val noteLanguages = state.notes.orEmpty().map { it.language }.distinct()

    // Au retour sur l'onglet, et après une publication envoyée.
    LaunchedEffect(refreshKey) { vm.onShown() }
    LaunchedEffect(state.toast) {
        if (state.toast != null) {
            delay(2800)
            vm.dismissToast()
        }
    }
    DisposableEffect(Unit) { onDispose { player.stop() } }

    val firstDay = state.stats != null && !hasPartner && (state.stats?.posts ?: 0) == 0

    fun listen(post: Post) {
        val path = post.mediaPath ?: return
        if (playing == post.id) {
            player.stop()
            playing = null
            return
        }
        scope.launch {
            val bytes = vm.loadVoiceBytes(path)
            if (bytes != null) {
                playing = post.id
                player.play(bytes, audioType(path)) { if (playing == post.id) playing = null }
            }
        }
    }

    @Composable
    fun PostCard(
        post: Post,
        inThread: Boolean,
        /** Inutile quand l'onglet de langue la dit déjà. */
        showLanguage: Boolean = true,
    ) {
        val path = post.mediaPath?.takeIf { post.kind == PostKind.Photo }
        LaunchedEffect(path) { if (path != null) vm.loadMedia(path) }
        FeedPost(
            post = post,
            image = path?.let { state.media[it] },
            playing = playing == post.id,
            onLike = { vm.like(post) },
            onCorrect = { vm.openSheet(FeedSheet.Correct(post)) },
            onCorrections = { vm.openSheet(FeedSheet.Corrections(post)) },
            onComments = if (inThread) null else ({ vm.openPost(post) }),
            onMore = { vm.openSheet(FeedSheet.More(post)) },
            onListen = { listen(post) },
            onOpen = if (inThread) null else ({ vm.openPost(post) }),
            horizontalPadding = if (inThread) 0.dp else 16.dp,
            showLanguage = showLanguage,
        )
    }

    val navigationBar =
        if (LocalKikoWindow.current.hasRail) {
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        } else {
            0.dp
        }
    val fabBottom = (if (bottomPadding > 0.dp) KikoBottomBarHeight else 0.dp) + FabGap
    @Composable
    fun Thread(start: Post) {
        val post = state.posts?.firstOrNull { it.id == start.id } ?: start
        PostThread(
            post = post,
            feed = feed,
            reloadKey = state.threadReload,
            onBack = vm::closePost,
            onCountChange = { n -> vm.updateCommentCount(post.id, n) },
            onReport = { vm.openSheet(FeedSheet.ReportComment(post, it)) },
        ) { PostCard(post, inThread = true) }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.paper)) {
        // Tablette couchée : le fil d'un côté, les commentaires (ou les salons en direct) de l'autre.
        val wide = maxWidth >= SidePaneFrom
        val sideWidth = feedSideWidth(maxWidth)
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                KikoPullToRefresh(state.refreshing, vm::refresh, Modifier.fillMaxSize().kikoTabInsets()) {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = 8.dp,
                            bottom = fabBottom + FabSize + FabGap + navigationBar,
                        ),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        item(key = "header") {
                            Column(Modifier.widthIn(max = FeedWidth).fillMaxWidth()) {
                                Column(
                                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        if (firstDay) {
                                            stringResource(Res.string.feed_welcome, firstName.trim())
                                        } else {
                                            stringResource(Res.string.feed_title)
                                        },
                                        style = Kiko.type.title.copy(fontSize = 32.sp, lineHeight = 36.sp),
                                        color = c.ink,
                                    )
                                    val labels = FilTab.entries.map { stringResource(it.label) }
                                    KikoTopTabs(
                                        tabs = labels,
                                        selected = labels[state.tab.ordinal],
                                        onSelect = { label ->
                                            vm.selectTab(FilTab.entries[labels.indexOf(label).coerceAtLeast(0)])
                                        },
                                        sentenceCase = true,
                                    )
                                    if (state.tab != FilTab.ToCorrect) {
                                        LearningLanguageTabs(
                                            learningLanguage,
                                            onAdd = { vm.openSheet(FeedSheet.AddLanguage) },
                                            also = if (state.tab == FilTab.Notes) noteLanguages else emptyList(),
                                        )
                                    }
                                }
                            }
                        }
                        state.error?.let { e ->
                            item(key = "error") {
                                Column(
                                    Modifier
                                        .widthIn(max = FeedWidth)
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    KikoErrorText(e.text())
                                    KikoButton(
                                        stringResource(Res.string.common_retry),
                                        vm::reload,
                                        size = KikoButtonSize.Small,
                                        style = KikoButtonStyle.White,
                                    )
                                }
                            }
                        }
                        if (state.tab == FilTab.Notes) {
                            val notes = state.notes
                            val notesLanguage = LearningTabs.selected(learningLanguage, noteLanguages)
                            if (notes != null) {
                                notesPage(
                                    notes,
                                    state.paths[notesLanguage],
                                    notesLanguage,
                                    notesFilter,
                                ) { id ->
                                    vm.noteOpened(id)
                                    onOpenNote(id)
                                }
                            } else if (state.error == null) {
                                items(3, key = { "notes-skeleton-$it" }) {
                                    Box(Modifier.widthIn(max = FeedWidth)) { FeedSkeletonPost() }
                                }
                            }
                        } else {
                            val language = LearningTabs.selected(learningLanguage)
                            // Dans la langue de mon profil : c'est celle de la publication qui y répond.
                            val question = DailyQuestions.of(learningLanguage).takeIf { language == learningLanguage }
                            if (state.tab == FilTab.ForYou && question != null && !firstDay) {
                                item(key = "daily-question") {
                                    CompactQuestionOfDay(
                                        question,
                                        onAnswer = { onNewPost(question) },
                                        Modifier
                                            .widthIn(max = FeedWidth)
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            if (state.tab == FilTab.ForYou && salonStrip != null && !wide) {
                                item(key = "salon-strip") {
                                    Box(
                                        Modifier
                                            .widthIn(max = FeedWidth)
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                    ) { salonStrip(false) }
                                }
                            }
                            if (state.tab == FilTab.ForYou && firstDay) {
                                item(key = "first-steps") {
                                    Box(Modifier.widthIn(max = FeedWidth).fillMaxWidth().padding(16.dp)) {
                                        FirstSteps(
                                            hasPartner = hasPartner,
                                            posted = (state.stats?.posts ?: 0) > 0,
                                            onGreet = onFindPartners,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            question?.let { CompactQuestionOfDay(it, onAnswer = { onNewPost(it) }) }
                                        }
                                    }
                                }
                            }
                            val byLanguage = state.tab == FilTab.ForYou || state.tab == FilTab.Partners
                            val list =
                                if (byLanguage) {
                                    state.posts?.filter { it.language == language }
                                } else {
                                    state.posts
                                }
                            if (list == null && state.error == null) {
                                items(3, key = { "skeleton-$it" }) {
                                    Column(Modifier.widthIn(max = FeedWidth).fillMaxWidth()) {
                                        FeedSkeletonPost()
                                        HorizontalDivider(color = c.hair, thickness = 0.75.dp)
                                    }
                                }
                            }
                            val nothing = list?.isEmpty() == true && state.error == null
                            if (nothing && !firstDay) {
                                item(key = "feed-empty") {
                                    Box(Modifier.padding(24.dp)) {
                                        KikoEmptyState(
                                            stringResource(Res.string.feed_empty_title),
                                            stringResource(Res.string.feed_empty_message),
                                            action = stringResource(Res.string.feed_new_post),
                                            onAction = { onNewPost(null) },
                                        )
                                    }
                                }
                            }
                            items(list.orEmpty(), key = { it.id }) { post ->
                                Column(Modifier.widthIn(max = FeedWidth).fillMaxWidth()) {
                                    PostCard(post, inThread = false, showLanguage = !byLanguage)
                                    HorizontalDivider(color = c.hair, thickness = 0.75.dp)
                                }
                            }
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
                            { onNewPost(null) },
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
                    if (opened != null) key(opened.id) { Thread(opened) } else FeedSide(salonStrip, state.tab)
                }
            }
        }
        if (!wide) state.opened?.let { KikoFullScreen { Thread(it) } }

        state.sheet?.let { open ->
            SheetOverlay(onDismiss = vm::closeSheet) {
                when (open) {
                    is FeedSheet.More ->
                        PostMoreSheet(
                            post = open.post,
                            onReport = { vm.openSheet(FeedSheet.Report(open.post)) },
                            onDelete = { vm.deletePost(open.post) },
                            onCancel = vm::closeSheet,
                        )
                    is FeedSheet.Report ->
                        PostReportSheet(
                            name = open.post.authorName,
                            busy = state.busy,
                            onSend = { reason, details, block -> vm.reportPost(open.post, reason, details, block) },
                            onCancel = vm::closeSheet,
                        )
                    is FeedSheet.Correct ->
                        CorrectSheet(
                            message =
                                ChatMessage(
                                    id = open.post.id,
                                    conversationId = "",
                                    senderId = open.post.authorId,
                                    body = open.post.body.orEmpty(),
                                    createdAt = open.post.createdAt,
                                ),
                            name = open.post.authorName,
                            onSend = { corrected, note, _ -> vm.sendCorrection(open.post, corrected, note) },
                            onCancel = vm::closeSheet,
                        )
                    is FeedSheet.Corrections -> PostCorrectionsSheet(open.post, feed, vm::closeSheet)
                    FeedSheet.AddLanguage -> LearningTabsSheet(learningLanguage, vm::closeSheet)
                    is FeedSheet.ReportComment ->
                        PostReportSheet(
                            name = open.comment.authorName,
                            busy = state.busy,
                            onSend = { reason, details, block ->
                                vm.reportComment(open.comment, reason, details, block)
                            },
                            onCancel = vm::closeSheet,
                        )
                }
            }
        }
    }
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
