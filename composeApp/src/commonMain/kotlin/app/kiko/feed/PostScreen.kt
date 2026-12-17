package app.kiko.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.chats.CorrectSheet
import app.kiko.chats.SheetOverlay
import app.kiko.data.ChatMessage
import app.kiko.data.FeedService
import app.kiko.data.Post
import app.kiko.data.PostComment
import app.kiko.data.PostKind
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.media.audioType
import app.kiko.media.rememberVoicePlayer
import app.kiko.resources.Res
import app.kiko.resources.feed_report_sent
import app.kiko.resources.feed_thanks_correction
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.guarded
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface PostScreenSheet {
    data object More : PostScreenSheet

    data object Report : PostScreenSheet

    data object Correct : PostScreenSheet

    data object Corrections : PostScreenSheet

    data class ReportComment(
        val comment: PostComment,
    ) : PostScreenSheet
}

/**
 * Une publication ouverte depuis un profil : en plein écran, avec ses commentaires dessous
 * ([PostThread]) et les mêmes gestes que dans le Fil (j'aime, écouter, corriger, signaler).
 */
@Composable
internal fun PostScreen(
    feed: FeedService,
    start: Post,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var post by remember(start.id) { mutableStateOf(start) }
    var sheet by remember { mutableStateOf<PostScreenSheet?>(null) }
    var toast by remember { mutableStateOf<UiText?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var image by remember(start.id) { mutableStateOf<ByteArray?>(null) }
    val player = rememberVoicePlayer()
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { player.stop() } }

    LaunchedEffect(post.mediaPath) {
        val path = post.mediaPath?.takeIf { post.kind == PostKind.Photo } ?: return@LaunchedEffect
        image = guarded({}) { feed.media(path) }
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2500)
            toast = null
        }
    }

    fun like() {
        val liked = !post.liked
        post = post.copy(liked = liked, likes = post.likes + if (liked) 1 else -1)
        scope.launch {
            guarded({ toast = it }) { feed.like(post.id, liked) }?.let { post = post.copy(likes = it) }
        }
    }

    fun listen() {
        val path = post.mediaPath ?: return
        if (playing) {
            player.stop()
            playing = false
            return
        }
        scope.launch {
            guarded({ toast = it }) { feed.media(path) }?.let { bytes ->
                playing = true
                player.play(bytes, audioType(path)) { playing = false }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        KikoFullScreen {
            PostThread(
                post = post,
                feed = feed,
                reloadKey = reload,
                onBack = onBack,
                onCountChange = { post = post.copy(comments = it) },
                onReport = { sheet = PostScreenSheet.ReportComment(it) },
            ) {
                FeedPost(
                    post = post,
                    image = image,
                    playing = playing,
                    onLike = ::like,
                    onCorrect = { sheet = PostScreenSheet.Correct },
                    onCorrections = { sheet = PostScreenSheet.Corrections },
                    onComments = null,
                    onMore = { sheet = PostScreenSheet.More },
                    onListen = ::listen,
                )
            }
        }
        toast?.let { KikoToast(it.text(), Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp)) }
        sheet?.let { open ->
            SheetOverlay(onDismiss = { if (!busy) sheet = null }) {
                PostScreenSheetContent(
                    open = open,
                    post = post,
                    feed = feed,
                    busy = busy,
                    onBusy = { busy = it },
                    onToast = { toast = it },
                    onClose = { sheet = it },
                    onReloadComments = { reload++ },
                    onBack = onBack,
                )
            }
        }
    }
}

@Suppress("LongParameterList") // l'état de l'écran, partagé avec ses feuilles
@Composable
private fun PostScreenSheetContent(
    open: PostScreenSheet,
    post: Post,
    feed: FeedService,
    busy: Boolean,
    onBusy: (Boolean) -> Unit,
    onToast: (UiText) -> Unit,
    /** null ferme la feuille ; sinon, ouvre celle donnée. */
    onClose: (PostScreenSheet?) -> Unit,
    onReloadComments: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sent = UiText.Res(Res.string.feed_report_sent, emptyList())
    when (open) {
        PostScreenSheet.More ->
            PostMoreSheet(
                post = post,
                onReport = { onClose(PostScreenSheet.Report) },
                onDelete = {
                    onClose(null)
                    scope.launch { guarded(onToast) { feed.delete(post.id) }?.let { onBack() } }
                },
                onCancel = { onClose(null) },
            )
        PostScreenSheet.Report ->
            PostReportSheet(
                name = post.authorName,
                busy = busy,
                onSend = { reason, details, block ->
                    scope.launch {
                        onBusy(true)
                        val done = guarded(onToast) { feed.report(post.id, reason, details, block) }
                        onBusy(false)
                        if (done != null) {
                            onClose(null)
                            onBack()
                        }
                    }
                },
                onCancel = { onClose(null) },
            )
        PostScreenSheet.Correct ->
            CorrectSheet(
                message =
                    ChatMessage(
                        id = post.id,
                        conversationId = "",
                        senderId = post.authorId,
                        body = post.body.orEmpty(),
                        createdAt = post.createdAt,
                    ),
                name = post.authorName,
                onSend = { corrected, note, _ ->
                    onClose(null)
                    scope.launch {
                        guarded(onToast) {
                            feed.correct(post.id, post.body.orEmpty(), corrected, note.ifBlank { null })
                        }?.let { onToast(UiText.Res(Res.string.feed_thanks_correction, listOf(post.authorName))) }
                    }
                },
                onCancel = { onClose(null) },
            )
        PostScreenSheet.Corrections -> PostCorrectionsSheet(post, feed) { onClose(null) }
        is PostScreenSheet.ReportComment ->
            PostReportSheet(
                name = open.comment.authorName,
                busy = busy,
                onSend = { reason, details, block ->
                    scope.launch {
                        onBusy(true)
                        val done = guarded(onToast) { feed.reportComment(open.comment.id, reason, details, block) }
                        onBusy(false)
                        if (done != null) {
                            onClose(null)
                            onToast(sent)
                            onReloadComments()
                        }
                    }
                },
                onCancel = { onClose(null) },
            )
    }
}
