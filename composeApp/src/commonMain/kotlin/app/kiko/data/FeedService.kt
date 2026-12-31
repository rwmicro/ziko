@file:OptIn(ExperimentalTime::class)

package app.kiko.data

import androidx.compose.runtime.Immutable
import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.err_comment_not_found
import app.kiko.resources.err_comment_too_many
import app.kiko.resources.err_feed_migration
import app.kiko.resources.err_own_post
import app.kiko.resources.err_post_language
import app.kiko.resources.err_post_not_found
import app.kiko.resources.err_too_many_posts
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Les onglets du Fil (maquette 24). « Notes » est servi par [LearnService]. */
enum class FeedTab(
    val wire: String,
) {
    ForYou("for_you"),
    ToCorrect("to_correct"),
    Partners("partners"),
}

enum class PostKind(
    val wire: String,
) {
    Text("text"),
    Photo("photo"),
    Voice("voice"),
    ;

    companion object {
        fun of(wire: String?): PostKind = entries.firstOrNull { it.wire == wire } ?: Text
    }
}

/** La dernière correction reçue, montrée sous la publication. */
@Immutable
data class PostCorrectionPreview(
    val author: String,
    val city: String?,
    val original: String,
    val corrected: String,
    val note: String? = null,
)

@Immutable
data class Post(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorCity: String?,
    val authorVerified: Boolean,
    /** Langue dans laquelle c'est écrit. */
    val language: String,
    val kind: PostKind,
    val body: String?,
    val mediaPath: String?,
    val voiceSeconds: Int?,
    /** La question du jour à laquelle la publication répond. */
    val prompt: String?,
    val allowCorrections: Boolean,
    val createdAt: Instant,
    val likes: Int,
    val liked: Boolean,
    val corrections: Int,
    val lastCorrection: PostCorrectionPreview?,
    val mine: Boolean,
    /** Commentaires visibles pour moi (sans ceux des personnes bloquées). */
    val comments: Int = 0,
)

/** Un commentaire sous une publication. */
@Immutable
data class PostComment(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorAvatarPath: String?,
    val authorVerified: Boolean,
    val body: String,
    val createdAt: Instant,
    val mine: Boolean,
    /** Le mien, ou n'importe lequel sous ma publication. */
    val canDelete: Boolean,
)

@Immutable
data class PostCorrection(
    val id: String,
    val authorName: String,
    val authorCity: String?,
    val original: String,
    val corrected: String,
    val note: String?,
    val createdAt: Instant,
)

/** Ce qu'on publie (maquette 33). */
@Suppress("LongParameterList") // le contenu et les trois réglages de l'écran
class NewPost(
    val language: String,
    val kind: PostKind,
    val body: String,
    val media: ByteArray? = null,
    val mediaType: String? = null,
    val mediaExtension: String? = null,
    val voiceSeconds: Int? = null,
    val prompt: String? = null,
    val showOnProfile: Boolean = true,
    val allowCorrections: Boolean = true,
    val partnersOnly: Boolean = false,
)

/** Motifs de signalement d'une publication (maquette 25), dans l'ordre de l'écran. */
enum class PostReportReason(
    val wire: String,
) {
    Mockery("mockery"),
    Hateful("hateful"),
    Sexual("sexual"),
    Scam("scam"),
    Other("other"),
}

/** Le Fil public, côté serveur. */
@Suppress("TooManyFunctions") // une méthode par fonction serveur du Fil (publications, corrections, commentaires)
interface FeedService {
    /** [before] : pour la page suivante, la date de la dernière publication affichée. */
    suspend fun feed(
        tab: FeedTab,
        before: Instant? = null,
    ): List<Post>

    /** Les publications d'une personne affichées sur son profil ; [authorId] null : les miennes. */
    suspend fun profilePosts(authorId: String?): List<Post>

    suspend fun publish(post: NewPost): String

    suspend fun delete(postId: String)

    /** Renvoie le nouveau nombre de « j'aime ». */
    suspend fun like(
        postId: String,
        liked: Boolean,
    ): Int

    suspend fun correct(
        postId: String,
        original: String,
        corrected: String,
        note: String?,
    )

    suspend fun corrections(postId: String): List<PostCorrection>

    /** Les commentaires d'une publication, du plus ancien au plus récent. */
    suspend fun comments(postId: String): List<PostComment>

    /** Renvoie le commentaire publié. */
    suspend fun comment(
        postId: String,
        body: String,
    ): PostComment

    suspend fun deleteComment(commentId: String)

    suspend fun reportComment(
        commentId: String,
        reason: PostReportReason,
        details: String?,
        block: Boolean,
    )

    suspend fun report(
        postId: String,
        reason: PostReportReason,
        details: String?,
        block: Boolean,
    )

    suspend fun media(path: String): ByteArray
}

@Suppress("TooManyFunctions") // une méthode par fonction serveur du Fil (publications, corrections, commentaires)
class SupabaseFeedService(
    private val client: SupabaseClient,
) : FeedService {
    override suspend fun feed(
        tab: FeedTab,
        before: Instant?,
    ): List<Post> =
        guard {
            client.postgrest
                .rpc(
                    "feed",
                    buildJsonObject {
                        put("p_tab", tab.wire)
                        before?.let { put("p_before", it.toString()) }
                        put("p_limit", PAGE)
                    },
                ).decodeList<PostRow>()
                .map { it.toPost() }
        }

    override suspend fun profilePosts(authorId: String?): List<Post> =
        guard {
            client.postgrest
                .rpc(
                    "feed",
                    buildJsonObject {
                        if (authorId == null) {
                            put("p_tab", "mine")
                        } else {
                            put("p_tab", "profile")
                            put("p_author", authorId)
                        }
                        put("p_limit", PAGE)
                    },
                ).decodeList<PostRow>()
                .map { it.toPost() }
        }

    override suspend fun publish(post: NewPost): String =
        guard {
            val me = client.auth.currentUserOrNull()?.id ?: throw AccountException(Res.string.err_post_not_found.ui())
            val id = Uuid.random().toString()
            val path =
                post.media?.let { bytes ->
                    val p = "$me/$id.${post.mediaExtension ?: "bin"}"
                    if (post.mediaType?.startsWith("image/") == true) {
                        client.uploadPhoto(POST_BUCKET, p, bytes)
                    } else {
                        client.storage.from(POST_BUCKET).upload(p, bytes) {
                            contentType = ContentType.parse(post.mediaType ?: "application/octet-stream")
                        }
                    }
                    p
                }
            client.postgrest.rpc(
                "create_post",
                buildJsonObject {
                    put("p_id", id)
                    put("p_language", post.language)
                    put("p_kind", post.kind.wire)
                    put("p_body", post.body)
                    path?.let { put("p_media_path", it) }
                    post.voiceSeconds?.let { put("p_voice_seconds", it) }
                    post.prompt?.let { put("p_prompt", it) }
                    put("p_show_on_profile", post.showOnProfile)
                    put("p_allow_corrections", post.allowCorrections)
                    put("p_partners_only", post.partnersOnly)
                },
            )
            id
        }

    override suspend fun delete(postId: String): Unit =
        guard {
            client.postgrest.rpc("delete_post", buildJsonObject { put("p_post", postId) })
        }

    override suspend fun like(
        postId: String,
        liked: Boolean,
    ): Int =
        guard {
            client.postgrest
                .rpc(
                    "like_post",
                    buildJsonObject {
                        put("p_post", postId)
                        put("p_liked", liked)
                    },
                ).decodeAs<Int>()
        }

    override suspend fun correct(
        postId: String,
        original: String,
        corrected: String,
        note: String?,
    ): Unit =
        guard {
            client.postgrest.rpc(
                "correct_post",
                buildJsonObject {
                    put("p_post", postId)
                    put("p_original", original)
                    put("p_corrected", corrected)
                    note?.takeIf { it.isNotBlank() }?.let { put("p_note", it) }
                },
            )
        }

    override suspend fun corrections(postId: String): List<PostCorrection> =
        guard {
            client.postgrest
                .rpc("post_corrections_of", buildJsonObject { put("p_post", postId) })
                .decodeList<PostCorrectionRow>()
                .map {
                    PostCorrection(
                        it.id,
                        it.firstName,
                        it.city,
                        it.original,
                        it.corrected,
                        it.note,
                        parseTimestamp(it.createdAt) ?: Clock.System.now(),
                    )
                }
        }

    override suspend fun comments(postId: String): List<PostComment> =
        guard {
            client.postgrest
                .rpc("post_comments_of", buildJsonObject { put("p_post", postId) })
                .decodeList<PostCommentRow>()
                .map { it.toComment() }
        }

    override suspend fun comment(
        postId: String,
        body: String,
    ): PostComment =
        guard {
            val id =
                client.postgrest
                    .rpc(
                        "comment_post",
                        buildJsonObject {
                            put("p_post", postId)
                            put("p_body", body.trim())
                        },
                    ).decodeAs<String>()
            // Relire la liste donne le prénom et la photo tels que le serveur les montre.
            comments(postId).firstOrNull { it.id == id }
                ?: throw AccountException(Res.string.err_comment_not_found.ui())
        }

    override suspend fun deleteComment(commentId: String): Unit =
        guard {
            client.postgrest.rpc("delete_post_comment", buildJsonObject { put("p_comment", commentId) })
        }

    override suspend fun reportComment(
        commentId: String,
        reason: PostReportReason,
        details: String?,
        block: Boolean,
    ): Unit =
        guard {
            client.postgrest.rpc(
                "report_post_comment",
                buildJsonObject {
                    put("p_comment", commentId)
                    put("p_reason", reason.wire)
                    details?.takeIf { it.isNotBlank() }?.let { put("p_details", it) }
                    put("p_block", block)
                },
            )
        }

    override suspend fun report(
        postId: String,
        reason: PostReportReason,
        details: String?,
        block: Boolean,
    ): Unit =
        guard {
            client.postgrest.rpc(
                "report_post",
                buildJsonObject {
                    put("p_post", postId)
                    put("p_reason", reason.wire)
                    details?.takeIf { it.isNotBlank() }?.let { put("p_details", it) }
                    put("p_block", block)
                },
            )
        }

    override suspend fun media(path: String): ByteArray =
        guard {
            client.storage.from(POST_BUCKET).downloadAuthenticated(path)
        }

    @Suppress("TooGenericExceptionCaught") // toute erreur serveur devient un message lisible
    private inline fun <T> guard(block: () -> T): T =
        try {
            block()
        } catch (e: AccountException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AccountException(feedMessage(e), e)
        }

    private companion object {
        const val PAGE = 30
        const val POST_BUCKET = "post-media"
    }
}

/** Erreurs du Fil, en phrases claires. */
internal fun feedMessage(e: Throwable): UiText {
    val raw = (e.message ?: "").lowercase()
    return when {
        "too many posts" in raw -> Res.string.err_too_many_posts.ui()
        "invalid language" in raw -> Res.string.err_post_language.ui()
        "own post" in raw -> Res.string.err_own_post.ui()
        "too many comments" in raw -> Res.string.err_comment_too_many.ui()
        "comment not found" in raw -> Res.string.err_comment_not_found.ui()
        "post not found" in raw || "invalid report" in raw -> Res.string.err_post_not_found.ui()
        "could not find the function" in raw || "pgrst202" in raw -> Res.string.err_feed_migration.ui()
        else -> friendlyMessage(e)
    }
}

@Serializable
internal data class CorrectionPreviewRow(
    val author: String,
    val city: String? = null,
    val original: String,
    val corrected: String,
    val note: String? = null,
)

@Serializable
internal data class PostRow(
    val id: String,
    @SerialName("author_id") val authorId: String,
    @SerialName("first_name") val firstName: String,
    val city: String? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
    val language: String,
    val kind: String = "text",
    val body: String? = null,
    @SerialName("media_path") val mediaPath: String? = null,
    @SerialName("voice_seconds") val voiceSeconds: Int? = null,
    val prompt: String? = null,
    @SerialName("allow_corrections") val allowCorrections: Boolean = true,
    @SerialName("created_at") val createdAt: String,
    val likes: Int = 0,
    val liked: Boolean = false,
    val corrections: Int = 0,
    @SerialName("last_correction") val lastCorrection: CorrectionPreviewRow? = null,
    val mine: Boolean = false,
    val comments: Int = 0,
) {
    fun toPost() =
        Post(
            id = id,
            authorId = authorId,
            authorName = firstName,
            authorCity = city?.takeIf { it.isNotBlank() },
            authorVerified = isVerified,
            language = language,
            kind = PostKind.of(kind),
            body = body,
            mediaPath = mediaPath,
            voiceSeconds = voiceSeconds,
            prompt = prompt,
            allowCorrections = allowCorrections,
            createdAt = parseTimestamp(createdAt) ?: Clock.System.now(),
            likes = likes,
            liked = liked,
            corrections = corrections,
            lastCorrection =
                lastCorrection?.let {
                    PostCorrectionPreview(
                        it.author,
                        it.city,
                        it.original,
                        it.corrected,
                        it.note,
                    )
                },
            mine = mine,
            comments = comments,
        )
}

@Serializable
private data class PostCommentRow(
    val id: String,
    @SerialName("author_id") val authorId: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("avatar_path") val avatarPath: String? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
    val body: String,
    @SerialName("created_at") val createdAt: String,
    val mine: Boolean = false,
    @SerialName("can_delete") val canDelete: Boolean = false,
) {
    fun toComment() =
        PostComment(
            id = id,
            authorId = authorId,
            authorName = firstName,
            authorAvatarPath = avatarPath,
            authorVerified = isVerified,
            body = body,
            createdAt = parseTimestamp(createdAt) ?: Clock.System.now(),
            mine = mine,
            canDelete = canDelete,
        )
}

@Serializable
private data class PostCorrectionRow(
    val id: String,
    @SerialName("first_name") val firstName: String,
    val city: String? = null,
    val original: String,
    val corrected: String,
    val note: String? = null,
    @SerialName("created_at") val createdAt: String,
)
