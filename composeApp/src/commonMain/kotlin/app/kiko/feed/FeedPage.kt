package app.kiko.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.kiko.data.Post
import app.kiko.data.PostKind
import app.kiko.media.VoicePlayer
import app.kiko.media.audioType
import app.kiko.media.rememberVoicePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Ce que montre l'onglet Communauté, et ce qu'on peut y faire. */
internal data class FeedPage(
    val state: FeedUiState,
    val vm: FeedViewModel,
    val listening: FeedListening,
    val firstName: String,
    val learningLanguage: String,
    val hasPartner: Boolean,
    /** Les salons en direct ; null : pas encore ouverts. */
    val salonStrip: (@Composable (stacked: Boolean) -> Unit)?,
    val onNewPost: (prompt: String?) -> Unit,
    val onOpenNote: (String) -> Unit,
    val onFindPartners: () -> Unit,
) {
    val posted get() = (state.stats?.posts ?: 0) > 0

    /** Ni partenaire ni publication : le fil accueille et guide. */
    val firstDay get() = state.stats != null && !hasPartner && !posted
}

/** La publication vocale qu'on écoute dans le fil. */
@Stable
internal class FeedListening(
    private val player: VoicePlayer,
    private val scope: CoroutineScope,
    private val loadBytes: suspend (path: String) -> ByteArray?,
) {
    private var playing by mutableStateOf<String?>(null)

    fun isPlaying(post: Post) = playing == post.id

    fun toggle(post: Post) {
        val path = post.mediaPath ?: return
        if (isPlaying(post)) {
            player.stop()
            playing = null
        } else {
            scope.launch { loadBytes(path)?.let { play(post, it, path) } }
        }
    }

    private fun play(post: Post, bytes: ByteArray, path: String) {
        playing = post.id
        player.play(bytes, audioType(path)) { if (isPlaying(post)) playing = null }
    }
}

@Composable
internal fun rememberFeedListening(vm: FeedViewModel): FeedListening {
    val player = rememberVoicePlayer()
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { player.stop() } }
    return remember(player, vm) { FeedListening(player, scope, vm::loadVoiceBytes) }
}

/** Une publication, dans le fil ou en tête de ses commentaires. */
@Composable
internal fun FeedPageCard(
    page: FeedPage,
    post: Post,
    inThread: Boolean,
    /** Inutile quand l'onglet de langue la dit déjà. */
    showLanguage: Boolean = true,
) {
    val vm = page.vm
    val path = post.mediaPath?.takeIf { post.kind == PostKind.Photo }
    LaunchedEffect(path) { if (path != null) vm.loadMedia(path) }
    FeedPost(
        post = post,
        image = path?.let { page.state.media[it] },
        playing = page.listening.isPlaying(post),
        onLike = { vm.like(post) },
        onCorrect = { vm.openSheet(FeedSheet.Correct(post)) },
        onCorrections = { vm.openSheet(FeedSheet.Corrections(post)) },
        onComments = if (inThread) null else ({ vm.openPost(post) }),
        onMore = { vm.openSheet(FeedSheet.More(post)) },
        onListen = { page.listening.toggle(post) },
        onOpen = if (inThread) null else ({ vm.openPost(post) }),
        horizontalPadding = if (inThread) 0.dp else 16.dp,
        showLanguage = showLanguage,
    )
}
