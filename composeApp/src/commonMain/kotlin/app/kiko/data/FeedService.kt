@file:OptIn(ExperimentalTime::class)

package app.kiko.data

import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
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
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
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
data class PostCorrectionPreview(
    val author: String,
    val city: String?,
    val original: String,
    val corrected: String,
    val note: String? = null,
)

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
)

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

    suspend fun report(
        postId: String,
        reason: PostReportReason,
        details: String?,
        block: Boolean,
    )

    suspend fun media(path: String): ByteArray
}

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
                    client.storage.from(POST_BUCKET).upload(p, bytes) {
                        contentType = ContentType.parse(post.mediaType ?: "application/octet-stream")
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
        "post not found" in raw || "invalid report" in raw -> Res.string.err_post_not_found.ui()
        "could not find the function" in raw || "pgrst202" in raw -> Res.string.err_feed_migration.ui()
        else -> friendlyMessage(e)
    }
}

@Serializable
private data class CorrectionPreviewRow(
    val author: String,
    val city: String? = null,
    val original: String,
    val corrected: String,
    val note: String? = null,
)

@Serializable
private data class PostRow(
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

/** Le Fil de la démo : des partenaires indonésiens et une personne francophone qui apprend l'indonésien. */
class DemoFeedService : FeedService {
    private val now = Clock.System.now()
    private val posts =
        mutableListOf(
            demoPost(
                "d1",
                "Ayu",
                "Bandung",
                verified = true,
                language = "fr",
                ago = 2.hours,
                body = "Je suis très excitée pour mon voyage à Paris le mois prochain ! " +
                    "Des conseils pour un premier séjour ?",
                likes = 18,
                corrections = 2,
                last =
                    PostCorrectionPreview(
                        "Camille",
                        "Lyon",
                        "Je suis très excitée pour",
                        "J'ai trop hâte de faire",
                        "« Avoir hâte » est plus naturel à l'oral.",
                    ),
            ),
            demoPost(
                "d2",
                "Budi",
                "Jakarta",
                language = "id",
                ago = 3.hours,
                body = "Hari ini hujan terus di Jakarta. Cocok buat nonton film sambil minum teh. " +
                    "Ada rekomendasi film Prancis?",
                likes = 42,
                kind = PostKind.Text,
                allowCorrections = false,
            ),
            demoPost(
                "d3",
                "Sari",
                "Yogyakarta",
                verified = true,
                language = "fr",
                ago = 5.hours,
                body = "Hier, je suis allé au marché et j'ai acheté des mangues. Elles étaient très bonnes !",
                likes = 7,
            ),
            demoPost(
                "d4",
                "Putri",
                "Medan",
                language = "id",
                ago = 26.hours,
                body = "Siapa yang suka masak? Saya baru belajar bikin rendang, ternyata butuh 4 jam!",
                likes = 23,
                corrections = 0,
            ),
            demoPost(
                "d5",
                "Nadia",
                "Amsterdam",
                verified = true,
                language = "fr",
                ago = 7.hours,
                body = "Ce week-end, je suis allée à Paris en train. Il a pris seulement trois heures !",
                likes = 31,
                corrections = 1,
                last = PostCorrectionPreview("Martin", "Lyon", "Il a pris seulement", "Ça n'a pris que"),
            ),
            demoPost(
                "d6",
                "Maya",
                "Montréal",
                language = "id",
                ago = 30.hours,
                body = "Di Montréal sudah turun salju pertama. Kalian pernah lihat salju?",
                likes = 12,
            ),
            // Mes propres publications (onglet Moi > Mes publications, « Voir mon profil »).
            demoPost(
                "m1",
                "Martin",
                "Lyon",
                verified = true,
                language = "id",
                ago = 20.hours,
                body = "Kemarin saya masak nasi goreng untuk pertama kali. Rasanya enak sekali!",
                likes = 14,
                corrections = 2,
                last = PostCorrectionPreview("Ayu", "Bandung", "enak sekali", "enak banget"),
                mine = true,
            ),
            demoPost(
                "m2",
                "Martin",
                "Lyon",
                verified = true,
                language = "id",
                ago = 3.days,
                body = "Kota saya, Lyon, terkenal dengan makanannya. Kalau kamu datang, saya bisa jadi pemandu!",
                likes = 9,
                prompt = "Présente ta ville en trois phrases",
                mine = true,
            ),
            demoPost(
                "m3",
                "Martin",
                "Lyon",
                verified = true,
                language = "id",
                ago = 8.days,
                body = "Saya belajar bahasa Indonesia karena saya mau ke Bali tahun depan.",
                likes = 21,
                corrections = 1,
                last = PostCorrectionPreview("Budi", "Jakarta", "karena saya mau ke Bali", "karena saya ingin ke Bali"),
                mine = true,
            ),
        )

    override suspend fun feed(
        tab: FeedTab,
        before: Instant?,
    ): List<Post> {
        delay(250)
        if (before != null) return emptyList()
        return when (tab) {
            FeedTab.ForYou -> posts.sortedByDescending { it.createdAt }
            FeedTab.ToCorrect -> posts.filter { it.language == "fr" && !it.mine && it.allowCorrections }
            FeedTab.Partners -> posts.filter { it.authorName in setOf("Ayu", "Budi", "Nadia") }
        }
    }

    override suspend fun profilePosts(authorId: String?): List<Post> =
        posts.filter { if (authorId == null) it.mine else it.authorId == authorId }

    override suspend fun publish(post: NewPost): String {
        delay(300)
        val id = Uuid.random().toString()
        posts.add(
            0,
            Post(
                id,
                "me",
                "Martin",
                "Lyon",
                false,
                post.language,
                post.kind,
                post.body,
                null,
                post.voiceSeconds,
                post.prompt,
                post.allowCorrections,
                Clock.System.now(),
                0,
                false,
                0,
                null,
                mine = true,
            ),
        )
        return id
    }

    override suspend fun delete(postId: String) {
        posts.removeAll { it.id == postId }
    }

    override suspend fun like(
        postId: String,
        liked: Boolean,
    ): Int {
        val i = posts.indexOfFirst { it.id == postId }
        if (i < 0) return 0
        val p = posts[i]
        val n =
            (
                p.likes +
                    if (liked && !p.liked) {
                        1
                    } else if (!liked && p.liked) {
                        -1
                    } else {
                        0
                    }
            ).coerceAtLeast(0)
        posts[i] = p.copy(liked = liked, likes = n)
        return n
    }

    override suspend fun correct(
        postId: String,
        original: String,
        corrected: String,
        note: String?,
    ) {
        delay(300)
        val i = posts.indexOfFirst { it.id == postId }
        if (i < 0) return
        val p = posts[i]
        posts[i] =
            p.copy(
                corrections = p.corrections + 1,
                lastCorrection = PostCorrectionPreview("Martin", "Lyon", original, corrected, note),
            )
    }

    override suspend fun corrections(postId: String): List<PostCorrection> =
        posts
            .firstOrNull { it.id == postId }
            ?.lastCorrection
            ?.let {
                val at = now - 1.hours
                listOf(PostCorrection("c-$postId", it.author, it.city, it.original, it.corrected, it.note, at))
            }.orEmpty()

    override suspend fun report(
        postId: String,
        reason: PostReportReason,
        details: String?,
        block: Boolean,
    ) {
        delay(300)
        val author = posts.firstOrNull { it.id == postId }?.authorId
        posts.removeAll { it.id == postId || (block && it.authorId == author) }
    }

    override suspend fun media(path: String): ByteArray = DemoPhotos.bytes(path) ?: ByteArray(0)

    @Suppress("LongParameterList") // une publication de démo, champ par champ
    private fun demoPost(
        id: String,
        name: String,
        city: String,
        language: String,
        ago: kotlin.time.Duration,
        body: String,
        verified: Boolean = false,
        likes: Int = 0,
        corrections: Int = 0,
        kind: PostKind = PostKind.Text,
        allowCorrections: Boolean = true,
        last: PostCorrectionPreview? = null,
        prompt: String? = null,
        mine: Boolean = false,
    ) = Post(
        id = id,
        authorId = if (mine) "me" else name.lowercase(),
        authorName = name,
        authorCity = city,
        authorVerified = verified,
        language = language,
        kind = kind,
        body = body,
        mediaPath = null,
        voiceSeconds = null,
        prompt = prompt,
        allowCorrections = allowCorrections,
        createdAt = now - ago - 3.minutes,
        likes = likes,
        liked = false,
        corrections = corrections,
        lastCorrection = last,
        mine = mine,
    )
}
