package app.kiko.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.kiko.data.FeedService
import app.kiko.data.Post
import app.kiko.data.PostKind
import app.kiko.data.ProfileService
import app.kiko.data.ProfileStats
import app.kiko.data.Review
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.media.audioType
import app.kiko.media.rememberVoicePlayer
import app.kiko.resources.Res
import app.kiko.resources.profile_media_empty
import app.kiko.resources.profile_posts_count
import app.kiko.resources.profile_my_voice
import app.kiko.resources.profile_posts_empty
import app.kiko.resources.profile_replies_empty
import app.kiko.resources.profile_tab_replies
import app.kiko.resources.profile_voice
import app.kiko.resources.profile_voice_delete
import app.kiko.resources.profile_rating
import app.kiko.resources.profile_reviews_count
import app.kiko.resources.profile_reviews_empty
import app.kiko.resources.profile_tab_media
import app.kiko.resources.profile_tab_posts
import app.kiko.resources.profile_tab_reviews
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.clockDuration
import app.kiko.ui.components.KikoTopTabs
import app.kiko.ui.components.agoLabel
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private enum class ProfileTab { Posts, Replies, Media, Reviews }

/**
 * Le bas d'une fiche de profil (maquette 12), façon Twitter : les compteurs « 12 publications ·
 * 14 avis », « Sa voix », puis les onglets Publications, Réponses (aux questions du jour), Médias
 * et Avis. [userId] null : mon propre profil, où l'on enregistre sa voix.
 */
@Suppress("CyclomaticComplexMethod", "LongMethod") // quatre onglets, chacun avec son état vide, et la voix
@Composable
internal fun ProfileActivity(
    feed: FeedService,
    profile: ProfileService,
    userId: String?,
    firstName: String,
    modifier: Modifier = Modifier,
    /** Ouvrir une publication avec ses commentaires (null : les publications ne s'ouvrent pas). */
    onOpenPost: ((Post) -> Unit)? = null,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var tab by remember(userId) { mutableStateOf(ProfileTab.Posts) }
    var stats by remember(userId) { mutableStateOf<ProfileStats?>(null) }
    var posts by remember(userId) { mutableStateOf<List<Post>?>(null) }
    var reviews by remember(userId) { mutableStateOf<List<Review>?>(null) }
    var error by remember(userId) { mutableStateOf<UiText?>(null) }
    val media = remember(userId) { mutableStateMapOf<String, ByteArray>() }
    val player = rememberVoicePlayer()
    var playing by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { player.stop() } }

    LaunchedEffect(userId) {
        stats = guarded({}) { profile.stats(userId) }
        posts = guarded({ error = it }) { feed.profilePosts(userId) } ?: emptyList()
        reviews = guarded({ error = it }) { profile.reviews(userId) } ?: emptyList()
    }

    fun like(post: Post) {
        val liked = !post.liked
        posts =
            posts?.map { if (it.id == post.id) it.copy(liked = liked, likes = it.likes + if (liked) 1 else -1) else it }
        scope.launch {
            guarded({ error = it }) { feed.like(post.id, liked) }?.let { count ->
                posts = posts?.map { if (it.id == post.id) it.copy(likes = count) else it }
            }
        }
    }

    fun play(key: String, path: String) {
        if (playing == key) {
            player.stop()
            playing = null
            return
        }
        scope.launch {
            val bytes = media[path] ?: guarded({ error = it }) { feed.media(path) }?.also { media[path] = it }
            if (bytes != null) {
                playing = key
                player.play(bytes, audioType(path)) { if (playing == key) playing = null }
            }
        }
    }

    fun listen(post: Post) {
        post.mediaPath?.let { play(post.id, it) }
    }

    fun reloadStats() {
        scope.launch { stats = guarded({}) { profile.stats(userId) } }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val postCount = stats?.posts ?: posts?.size ?: 0
        val reviewCount = stats?.reviews ?: reviews?.size ?: 0
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Counter(postCount, pluralStringResource(Res.plurals.profile_posts_count, postCount))
            Counter(reviewCount, pluralStringResource(Res.plurals.profile_reviews_count, reviewCount))
            stats?.rating?.let { r ->
                Text(stringResource(Res.string.profile_rating, rating(r)), style = Kiko.type.caption, color = c.mid)
            }
        }

        val voicePath = stats?.voicePath
        val voiceSeconds = stats?.voiceSeconds
        if (voicePath != null && voiceSeconds != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                VoicePill(
                    stringResource(
                        if (userId == null) Res.string.profile_my_voice else Res.string.profile_voice,
                        clockDuration(voiceSeconds),
                    ),
                    playing = playing == VOICE_KEY,
                    onToggle = { play(VOICE_KEY, voicePath) },
                )
                if (userId == null) {
                    KikoLinkButton(stringResource(Res.string.profile_voice_delete), {
                        player.stop()
                        scope.launch {
                            guarded({ error = it }) { profile.clearVoiceIntro() }
                            reloadStats()
                        }
                    })
                }
            }
        }
        if (userId == null) MyVoiceRecorder(profile, onSaved = ::reloadStats, onError = { error = it })

        val labels =
            listOf(
                ProfileTab.Posts to stringResource(Res.string.profile_tab_posts),
                ProfileTab.Replies to stringResource(Res.string.profile_tab_replies),
                ProfileTab.Media to stringResource(Res.string.profile_tab_media),
                ProfileTab.Reviews to stringResource(Res.string.profile_tab_reviews),
            )
        KikoTopTabs(
            tabs = labels.map { it.second },
            selected = labels.first { it.first == tab }.second,
            onSelect = { label -> tab = labels.first { it.second == label }.first },
        )
        error?.let { KikoErrorText(it.text()) }

        when (tab) {
            ProfileTab.Reviews -> {
                val list = reviews
                if (list?.isEmpty() == true) Empty(stringResource(Res.string.profile_reviews_empty))
                list.orEmpty().forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider(color = c.hair)
                    ReviewRow(r)
                }
            }
            else -> {
                // Comme sur Twitter : les réponses (ici aux questions du jour) ont leur onglet.
                val shown =
                    posts?.filter { post ->
                        when (tab) {
                            ProfileTab.Media -> post.kind != PostKind.Text
                            ProfileTab.Replies -> post.prompt != null
                            else -> post.prompt == null
                        }
                    }
                if (shown?.isEmpty() == true) {
                    Empty(
                        when (tab) {
                            ProfileTab.Media -> stringResource(Res.string.profile_media_empty)
                            ProfileTab.Replies -> stringResource(Res.string.profile_replies_empty, firstName)
                            else -> stringResource(Res.string.profile_posts_empty, firstName)
                        },
                    )
                }
                shown.orEmpty().forEachIndexed { i, post ->
                    if (i > 0) HorizontalDivider(color = c.hair)
                    val path = post.mediaPath?.takeIf { post.kind == PostKind.Photo }
                    if (path != null) {
                        LaunchedEffect(path) {
                            if (media[path] == null) guarded({}) { feed.media(path) }?.let { media[path] = it }
                        }
                    }
                    FeedPost(
                        post = post,
                        image = path?.let { media[it] },
                        playing = playing == post.id,
                        onLike = { like(post) },
                        onCorrect = {},
                        onCorrections = {},
                        onComments = onOpenPost?.let { open -> { open(post) } },
                        onMore = null,
                        onListen = { listen(post) },
                        onOpen = onOpenPost?.let { open -> { open(post) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun Counter(
    value: Int,
    label: String,
) {
    val c = Kiko.colors
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = c.ink)) { append(value.toString()) }
            append(" ")
            append(label)
        },
        style = Kiko.type.body,
        color = c.mid,
    )
}

@Composable
private fun ReviewRow(r: Review) {
    val c = Kiko.colors
    Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(r.authorName, style = Kiko.type.bodyStrong, color = c.ink)
            Text("★".repeat(r.rating) + "☆".repeat(MAX_STARS - r.rating), style = Kiko.type.caption, color = c.sun)
            Text(agoLabel(r.createdAt), style = Kiko.type.micro, color = c.soft)
        }
        r.body?.let { Text(it, style = Kiko.type.body, color = c.ink) }
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, style = Kiko.type.body, color = Kiko.colors.mid, modifier = Modifier.padding(vertical = 16.dp))
}

/** « 4,9 » : une décimale, virgule à la française. */
private fun rating(r: Double): String {
    val tenth = (r * 10).toInt()
    return "${tenth / 10},${tenth % 10}"
}

private const val MAX_STARS = 5

/** Clé de lecture de « Sa voix », à côté des identifiants de publications. */
private const val VOICE_KEY = "profile-voice"
