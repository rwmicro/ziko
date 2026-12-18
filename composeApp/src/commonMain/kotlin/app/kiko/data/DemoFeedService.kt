@file:OptIn(ExperimentalTime::class)

package app.kiko.data

import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay

/** Le Fil de la démo : des partenaires indonésiens et une personne francophone qui apprend l'indonésien. */
@Suppress("TooManyFunctions") // une méthode par fonction serveur du Fil (publications, corrections, commentaires)
class DemoFeedService : FeedService {
    private val now = Clock.System.now()

    // Les commentaires d'abord : les publications en tirent leur compteur.
    private val demoComments =
        mutableMapOf(
            "d1" to
                mutableListOf(
                    demoComment("dc1", "Camille", "Commence par le Marais à pied, c'est magique !", 90.minutes),
                    demoComment("dc2", "Budi", "Aku juga mau ke Paris tahun depan 😄", 40.minutes),
                    demoComment(
                        "dc3",
                        "Martin",
                        "Prends un pass Navigo pour la semaine, et évite les restaurants autour de la tour Eiffel. " +
                            "Si tu passes par Lyon après, je te fais visiter le Vieux-Lyon !",
                        25.minutes,
                        mine = true,
                    ),
                    demoComment("dc4", "Fatima", "Le musée d'Orsay le jeudi soir, il y a moins de monde.", 10.minutes),
                ),
            "d2" to
                mutableListOf(
                    demoComment("dc5", "Nadia", "« Amélie » ! Filmnya lucu dan Parisnya cantik sekali.", 2.hours),
                    demoComment("dc6", "Martin", "Coba « Intouchables », saya suka sekali.", 1.hours, mine = true),
                ),
            "d3" to
                mutableListOf(
                    demoComment("dc7", "Camille", "Petite astuce : « je suis allée », avec un e 😉", 4.hours),
                ),
            "d5" to
                mutableListOf(
                    demoComment("dc8", "Lukas", "Le Thalys est super pratique, je le prends souvent.", 6.hours),
                    demoComment("dc9", "Ayu", "Wah, cepat sekali! Di Indonesia butuh lebih lama 😅", 5.hours),
                ),
            "f1" to
                mutableListOf(
                    demoComment("dc10", "Aminata", "Pareil au Sénégal, le thé à la menthe c'est sacré !", 50.minutes),
                ),
            // Sous mes publications : je peux supprimer ceux des autres.
            "m1" to
                mutableListOf(
                    demoComment("dc11", "Ayu", "Mantap! Nasi goreng pakai telur mata sapi?", 18.hours),
                    demoComment("dc12", "Putri", "Lain kali coba tambahkan kecap manis 😋", 16.hours),
                    demoComment("dc13", "Budi", "Kirim fotonya dong!", 12.hours),
                ),
            "m2" to
                mutableListOf(
                    demoComment("dc14", "Sari", "Aku mau ke Lyon! Bouchon lyonnais itu apa?", 2.days),
                ),
        )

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
            demoPost(
                "f1",
                "Fatima",
                "Casablanca",
                language = "fr",
                ago = 90.minutes,
                body = "Chez moi, on boit le thé à la menthe trois fois par jour. " +
                    "Et vous, quelle boisson est sacrée chez vous ?",
                likes = 27,
                prompt = "Une habitude de chez toi",
            ),
            demoPost(
                "f2",
                "Hiro",
                "Osaka",
                language = "id",
                ago = 9.hours,
                body = "Saya baru mulai belajar bahasa Indonesia. Selamat pagi semuanya!",
                likes = 15,
                corrections = 1,
                last =
                    PostCorrectionPreview(
                        "Rizky",
                        "Denpasar",
                        "Selamat pagi semuanya",
                        "Selamat pagi, semuanya",
                        "Une virgule avant ceux à qui l'on s'adresse.",
                    ),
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
            FeedTab.Partners -> posts.filter { it.authorName in setOf("Ayu", "Budi", "Nadia", "Putri", "Maya") }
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

    private fun demoComment(
        id: String,
        name: String,
        body: String,
        ago: kotlin.time.Duration,
        mine: Boolean = false,
    ) = PostComment(id, if (mine) "me" else name.lowercase(), name, null, name in Verified, body, now - ago, mine, mine)

    override suspend fun comments(postId: String): List<PostComment> {
        delay(200)
        val post = posts.firstOrNull { it.id == postId }
        return demoComments[postId].orEmpty().map { it.copy(canDelete = it.mine || post?.mine == true) }
    }

    override suspend fun comment(
        postId: String,
        body: String,
    ): PostComment {
        delay(300)
        val at = Clock.System.now()
        val c = PostComment("dc-${at.toEpochMilliseconds()}", "me", "Martin", null, false, body.trim(), at, true, true)
        demoComments.getOrPut(postId) { mutableListOf() } += c
        val i = posts.indexOfFirst { it.id == postId }
        if (i >= 0) posts[i] = posts[i].copy(comments = posts[i].comments + 1)
        return c
    }

    override suspend fun deleteComment(commentId: String) {
        delay(200)
        demoComments.forEach { (postId, list) ->
            if (list.removeAll { it.id == commentId }) {
                val i = posts.indexOfFirst { it.id == postId }
                if (i >= 0) posts[i] = posts[i].copy(comments = (posts[i].comments - 1).coerceAtLeast(0))
            }
        }
    }

    override suspend fun reportComment(
        commentId: String,
        reason: PostReportReason,
        details: String?,
        block: Boolean,
    ) {
        delay(300)
        demoComments.values.forEach { list -> list.removeAll { it.id == commentId } }
    }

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

    private companion object {
        /** Les personnes vérifiées de la démo : le badge suit dans les commentaires. */
        val Verified = setOf("Ayu", "Sari", "Nadia", "Maya", "Martin", "Fatima")
    }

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
        comments = demoComments[id]?.size ?: 0,
    )
}
