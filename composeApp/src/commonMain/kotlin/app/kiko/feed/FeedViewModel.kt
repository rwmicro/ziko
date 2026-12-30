package app.kiko.feed

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kiko.data.FeedService
import app.kiko.data.FeedTab
import app.kiko.data.LearnService
import app.kiko.data.NoteSummary
import app.kiko.data.PathView
import app.kiko.data.Post
import app.kiko.data.PostComment
import app.kiko.data.PostReportReason
import app.kiko.data.ProfileService
import app.kiko.data.ProfileStats
import app.kiko.i18n.UiText
import app.kiko.resources.Res
import app.kiko.resources.feed_report_sent
import app.kiko.resources.feed_tab_for_you
import app.kiko.resources.feed_tab_notes
import app.kiko.resources.feed_tab_partners
import app.kiko.resources.feed_tab_to_correct
import app.kiko.resources.feed_thanks_correction
import app.kiko.ui.components.guarded
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/** Les quatre onglets du haut du Fil ; « Notes » mène au blog. */
internal enum class FilTab(
    val label: StringResource,
) {
    ForYou(Res.string.feed_tab_for_you),
    Notes(Res.string.feed_tab_notes),
    ToCorrect(Res.string.feed_tab_to_correct),
    Partners(Res.string.feed_tab_partners),
}

@Immutable
internal data class FeedUiState(
    /** Rechargement demandé en tirant la liste. */
    val refreshing: Boolean = false,
    val tab: FilTab = FilTab.ForYou,
    val posts: List<Post>? = null,
    val notes: List<NoteSummary>? = null,
    /** Mon parcours dans chaque langue des notes : il dit mon niveau et la note à lire maintenant. */
    val paths: Map<String, PathView> = emptyMap(),
    val stats: ProfileStats? = null,
    val error: UiText? = null,
    val toast: UiText? = null,
    val busy: Boolean = false,
    val opened: Post? = null,
    val sheet: FeedSheet? = null,
    val threadReload: Int = 0,
    val media: Map<String, ByteArray> = emptyMap(),
)

/**
 * État et actions de l'onglet Communauté (chargement annulable par onglet, j'aime optimiste,
 * signalements, corrections, cache média LRU borné).
 */
internal class FeedViewModel(
    private val feed: FeedService,
    private val learn: LearnService,
    private val profile: ProfileService,
    coroutineScope: CoroutineScope? = null,
) : ViewModel() {
    private val scope = coroutineScope ?: viewModelScope
    private val _uiState = MutableStateFlow(FeedUiState())
    val uiState: StateFlow<FeedUiState> = _uiState.asStateFlow()

    private val mediaOrder = ArrayDeque<String>()
    private val mediaLoading = mutableSetOf<String>()
    private var loadJob: Job? = null

    init {
        loadStats()
        reload()
    }

    private var shown = false

    /** L'onglet s'affiche : le premier chargement est déjà lancé, les suivants rafraîchissent. */
    fun onShown() {
        if (shown) {
            loadStats()
            reload()
        }
        shown = true
    }

    fun selectTab(tab: FilTab) {
        if (_uiState.value.tab == tab) return
        _uiState.update { it.copy(tab = tab) }
        reload()
    }

    /** Le fil tiré vers le bas : les publications restent affichées pendant qu'on recharge. */
    fun refresh() {
        loadStats()
        load(keep = true)
    }

    fun reload() = load(keep = false)

    private fun load(keep: Boolean) {
        loadJob?.cancel()
        val tab = _uiState.value.tab
        _uiState.update { it.copy(refreshing = keep) }
        loadJob = scope.launch {
            _uiState.update { it.copy(error = null) }
            if (tab == FilTab.Notes) {
                val list = guarded({ err -> _uiState.update { it.copy(error = err) } }) { learn.notes() }
                // Les parcours ne servent qu'à ranger : sans eux, les notes s'affichent quand même.
                val paths =
                    list.orEmpty().map { it.language }.distinct()
                        .map { code -> async { guarded({}) { learn.path(code) }?.takeIf { it.language == code } } }
                        .awaitAll().filterNotNull().associateBy { it.language }
                _uiState.update { it.copy(notes = list ?: it.notes, paths = it.paths + paths) }
            } else {
                val wire =
                    when (tab) {
                        FilTab.ToCorrect -> FeedTab.ToCorrect
                        FilTab.Partners -> FeedTab.Partners
                        else -> FeedTab.ForYou
                    }
                if (!keep) _uiState.update { it.copy(posts = null) }
                val list = guarded({ err -> _uiState.update { it.copy(error = err) } }) { feed.feed(wire) }
                _uiState.update { it.copy(posts = list ?: it.posts.takeIf { keep } ?: emptyList()) }
            }
            _uiState.update { it.copy(refreshing = false) }
        }
    }

    /** Ouvrir une note, c'est la lire : la liste le montre au retour, sans attendre le serveur. */
    fun noteOpened(id: String) {
        _uiState.update { state ->
            state.copy(notes = state.notes?.map { if (it.id == id) it.copy(read = true) else it })
        }
    }

    fun loadStats() {
        scope.launch {
            val s = guarded({}) { profile.stats() }
            if (s != null) _uiState.update { it.copy(stats = s) }
        }
    }

    fun like(post: Post) {
        val liked = !post.liked
        _uiState.update { state ->
            state.copy(
                posts = state.posts?.map {
                    if (it.id == post.id) it.copy(liked = liked, likes = it.likes + if (liked) 1 else -1) else it
                },
            )
        }
        scope.launch {
            val count = guarded({ showToast(it) }) { feed.like(post.id, liked) }
            if (count != null) {
                _uiState.update { state ->
                    state.copy(posts = state.posts?.map { if (it.id == post.id) it.copy(likes = count) else it })
                }
            } else {
                // Annuler le changement optimiste si le serveur a refusé.
                _uiState.update { state ->
                    state.copy(
                        posts = state.posts?.map {
                            if (it.id == post.id) it.copy(liked = post.liked, likes = post.likes) else it
                        },
                    )
                }
            }
        }
    }

    fun loadMedia(path: String) {
        if (_uiState.value.media.containsKey(path) || !mediaLoading.add(path)) return
        scope.launch {
            try {
                val bytes = guarded({}) { feed.media(path) } ?: return@launch
                cacheMedia(path, bytes)
            } finally {
                mediaLoading.remove(path)
            }
        }
    }

    suspend fun loadVoiceBytes(path: String): ByteArray? =
        _uiState.value.media[path]
            ?: guarded({ showToast(it) }) { feed.media(path) }?.also { cacheMedia(path, it) }

    fun openPost(post: Post) {
        _uiState.update { it.copy(opened = post) }
    }

    fun closePost() {
        _uiState.update { it.copy(opened = null) }
    }

    fun updateCommentCount(postId: String, count: Int) {
        _uiState.update { state ->
            state.copy(
                posts = state.posts?.map { if (it.id == postId) it.copy(comments = count) else it },
                opened = state.opened?.let { if (it.id == postId) it.copy(comments = count) else it },
            )
        }
    }

    fun openSheet(sheet: FeedSheet) {
        _uiState.update { it.copy(sheet = sheet) }
    }

    fun closeSheet() {
        if (!_uiState.value.busy) _uiState.update { it.copy(sheet = null) }
    }

    fun deletePost(post: Post) {
        _uiState.update { it.copy(sheet = null) }
        scope.launch {
            guarded({ showToast(it) }) { feed.delete(post.id) }?.let {
                _uiState.update { state ->
                    state.copy(
                        posts = state.posts?.filterNot { it.id == post.id },
                        opened = if (state.opened?.id == post.id) null else state.opened,
                    )
                }
            }
        }
    }

    fun reportPost(post: Post, reason: PostReportReason, details: String?, block: Boolean) {
        scope.launch {
            _uiState.update { it.copy(busy = true) }
            val done = guarded({ showToast(it) }) { feed.report(post.id, reason, details, block) }
            _uiState.update { state ->
                if (done != null) {
                    state.copy(
                        busy = false,
                        sheet = null,
                        toast = UiText.Res(Res.string.feed_report_sent, emptyList()),
                        opened = if (state.opened?.id == post.id) null else state.opened,
                        posts = state.posts?.filterNot {
                            it.id == post.id || (block && it.authorId == post.authorId)
                        },
                    )
                } else {
                    state.copy(busy = false)
                }
            }
        }
    }

    fun reportComment(comment: PostComment, reason: PostReportReason, details: String?, block: Boolean) {
        scope.launch {
            _uiState.update { it.copy(busy = true) }
            val done = guarded({ showToast(it) }) { feed.reportComment(comment.id, reason, details, block) }
            _uiState.update { state ->
                if (done != null) {
                    state.copy(
                        busy = false,
                        sheet = null,
                        toast = UiText.Res(Res.string.feed_report_sent, emptyList()),
                        threadReload = state.threadReload + 1,
                    )
                } else {
                    state.copy(busy = false)
                }
            }
        }
    }

    fun sendCorrection(post: Post, corrected: String, note: String) {
        _uiState.update { it.copy(sheet = null) }
        scope.launch {
            guarded({ showToast(it) }) {
                feed.correct(post.id, post.body.orEmpty(), corrected, note.ifBlank { null })
            }?.let {
                showToast(UiText.Res(Res.string.feed_thanks_correction, listOf(post.authorName)))
                reload()
            }
        }
    }

    fun showToast(text: UiText) {
        _uiState.update { it.copy(toast = text) }
    }

    fun dismissToast() {
        _uiState.update { it.copy(toast = null) }
    }

    private fun cacheMedia(path: String, bytes: ByteArray) {
        _uiState.update { state ->
            val next = state.media.toMutableMap()
            if (next.containsKey(path)) mediaOrder.remove(path)
            next[path] = bytes
            mediaOrder.addLast(path)
            while (mediaOrder.size > MAX_FEED_MEDIA_ENTRIES) {
                next.remove(mediaOrder.removeFirst())
            }
            state.copy(media = next)
        }
    }

    companion object {
        const val MAX_FEED_MEDIA_ENTRIES = 36
    }
}
