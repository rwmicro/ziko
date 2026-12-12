@file:OptIn(ExperimentalTime::class)

package app.kiko.data

import app.kiko.chats.MediaFile
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Les chiffres d'un profil (maquettes 12 et 31). */
data class ProfileStats(
    val posts: Int = 0,
    val reviews: Int = 0,
    /** Moyenne des avis, sur 5 ; null sans avis. */
    val rating: Double? = null,
    val reviewedByMe: Boolean = false,
    /** Seulement pour soi : mots du carnet, et ceux à revoir aujourd'hui. */
    val words: Int = 0,
    val wordsDue: Int = 0,
    /** « Sa voix » : le fichier (bucket des médias du fil) et sa durée ; null sans voix. */
    val voicePath: String? = null,
    val voiceSeconds: Int? = null,
    /** Photo de profil et photo de couverture (bucket des médias du fil) ; null sans photo. */
    val avatarPath: String? = null,
    val coverPath: String? = null,
)

/** Les deux photos du profil : la ronde, et la bannière en haut de la fiche. */
enum class ProfilePhotoKind(val wire: String) { Avatar("avatar"), Cover("cover") }

data class Review(
    val authorName: String,
    val rating: Int,
    val body: String?,
    val createdAt: Instant,
)

/** Une série à deux : avec qui, combien de jours, et qui a déjà écrit aujourd'hui. */
data class DuoStreak(
    val conversationId: String,
    val partnerId: String,
    val partnerName: String,
    val days: Int,
    val meToday: Boolean,
    val partnerToday: Boolean,
)

/** Défis à deux (maquette 30) : la série principale, la quête de la semaine et les autres séries. */
data class DuoView(
    val main: DuoStreak?,
    /** Quête de la semaine avec [main] : messages échangés, corrections données, plus long appel (secondes). */
    val messages: Int = 0,
    val corrections: Int = 0,
    val callSeconds: Int = 0,
    val others: List<DuoStreak> = emptyList(),
) {
    companion object {
        const val GOAL_MESSAGES = 20
        const val GOAL_CORRECTIONS = 5
        const val GOAL_CALL_SECONDS = 600
    }
}

/** Cette semaine (maquette 31) : du lundi au dimanche, et le temps passé en appel. */
data class WeekView(
    val days: List<Boolean> = List(7) { false },
    val today: Int = 0,
    val talkSeconds: Int = 0,
) {
    val activeDays: Int get() = days.count { it }
}

data class CallWord(
    val id: String,
    val term: String,
    val meaning: String?,
)

data class CallCorrection(
    val original: String,
    val corrected: String,
    val important: Boolean,
)

/** Le résumé d'un appel (maquettes 21 et 22). */
data class CallSummary(
    val callId: String,
    val conversationId: String,
    val partnerId: String,
    val partnerName: String,
    val seconds: Int,
    val words: List<CallWord>,
    val corrections: List<CallCorrection>,
    val streak: Int,
    val reviewed: Boolean,
)

data class BlockedUser(
    val id: String,
    val firstName: String,
)

/** Comment je veux être corrigé·e (le choix fait à l'inscription). */
enum class CorrectionPreference(
    val wire: String,
) {
    All("all"),
    MajorOnly("major_only"),
    None("none"),
    ;

    companion object {
        fun of(wire: String?): CorrectionPreference = entries.firstOrNull { it.wire == wire } ?: All
    }
}

/** Qui peut m'écrire. */
enum class ContactPolicy(
    val wire: String,
) {
    Everyone("everyone"),
    Verified("verified"),
    ;

    companion object {
        fun of(wire: String?): ContactPolicy = entries.firstOrNull { it.wire == wire } ?: Everyone
    }
}

data class MySettings(
    val correction: CorrectionPreference = CorrectionPreference.All,
    val contact: ContactPolicy = ContactPolicy.Everyone,
)

/** Ce que « Modifier le profil » change : prénom, ville, centres d'intérêt et niveau dans la langue apprise. */
data class EditableProfile(
    val firstName: String = "",
    val city: String = "",
    val showCity: Boolean = true,
    val interests: List<String> = emptyList(),
    /** Langue apprise (code ISO) ; null si le profil n'en a pas encore. */
    val learning: String? = null,
    /** Niveau CECR dans la langue apprise, « A2 ». */
    val level: String? = null,
)

/** Profils, avis, séries, semaine, résumés d'appel et réglages, côté serveur. */
@Suppress("TooManyFunctions") // une fonction par appel serveur
interface ProfileService {
    /** [userId] null : moi. */
    suspend fun stats(userId: String? = null): ProfileStats

    suspend fun reviews(userId: String? = null): List<Review>

    suspend fun leaveReview(
        partnerId: String,
        rating: Int,
        body: String?,
    )

    suspend fun duo(): DuoView

    suspend fun week(): WeekView

    suspend fun callSummary(callId: String): CallSummary?

    suspend fun blockedUsers(): List<BlockedUser>

    suspend fun unblock(userId: String)

    suspend fun settings(): MySettings

    suspend fun setCorrection(preference: CorrectionPreference)

    suspend fun setContact(policy: ContactPolicy)

    /** Demande l'export RGPD : l'équipe prépare l'archive et l'envoie par e-mail. */
    suspend fun requestDataExport()

    /** Pose ma voix de profil (quelques secondes), en remplaçant l'ancienne. */
    suspend fun setVoiceIntro(
        audio: ByteArray,
        type: String,
        extension: String,
        seconds: Int,
    )

    suspend fun clearVoiceIntro()

    /** Pose (ou retire, avec null) ma photo de profil ou ma couverture, en remplaçant l'ancienne. */
    suspend fun setProfilePhoto(kind: ProfilePhotoKind, photo: MediaFile?)

    suspend fun editableProfile(): EditableProfile

    suspend fun saveEditableProfile(profile: EditableProfile)
}

private fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)
        ?.takeUnless {
            it is JsonNull
        }?.contentOrNull

private fun JsonObject.int(key: String): Int = str(key)?.toDoubleOrNull()?.toInt() ?: 0

private fun JsonObject.bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull == true

private fun JsonObject.streak(): DuoStreak? =
    DuoStreak(
        conversationId = str("conversation_id") ?: return null,
        partnerId = str("partner_id").orEmpty(),
        partnerName = str("partner").orEmpty(),
        days = int("streak"),
        meToday = bool("me_today"),
        partnerToday = bool("partner_today"),
    )

@Suppress("TooManyFunctions")
class SupabaseProfileService(
    private val client: SupabaseClient,
) : ProfileService {
    private val me: String? get() = client.auth.currentUserOrNull()?.id

    override suspend fun stats(userId: String?): ProfileStats =
        guard {
            val id = userId ?: me ?: return@guard ProfileStats()
            val o =
                client.postgrest
                    .rpc("profile_summary", buildJsonObject { put("p_user", id) })
                    .decodeAs<JsonElement>() as? JsonObject ?: return@guard ProfileStats()
            ProfileStats(
                posts = o.int("posts"),
                reviews = o.int("reviews"),
                rating = o.str("rating")?.toDoubleOrNull(),
                reviewedByMe = o.bool("reviewed_by_me"),
                words = o.int("words"),
                wordsDue = o.int("words_due"),
                voicePath = o.str("voice_path"),
                voiceSeconds = o.str("voice_seconds")?.toIntOrNull(),
                avatarPath = o.str("avatar_path"),
                coverPath = o.str("cover_path"),
            )
        }

    override suspend fun reviews(userId: String?): List<Review> =
        guard {
            val id = userId ?: me ?: return@guard emptyList()
            client.postgrest
                .rpc("profile_reviews", buildJsonObject { put("p_user", id) })
                .decodeList<ReviewRow>()
                .map { Review(it.firstName, it.rating, it.body, parseTimestamp(it.createdAt) ?: Clock.System.now()) }
        }

    override suspend fun leaveReview(
        partnerId: String,
        rating: Int,
        body: String?,
    ): Unit =
        guard {
            client.postgrest.rpc(
                "leave_review",
                buildJsonObject {
                    put("p_partner", partnerId)
                    put("p_rating", rating.coerceIn(1, 5))
                    body?.takeIf { it.isNotBlank() }?.let { put("p_body", it) }
                },
            )
        }

    override suspend fun duo(): DuoView =
        guard {
            val o = client.postgrest.rpc("my_duo").decodeAs<JsonElement>() as? JsonObject ?: return@guard DuoView(null)
            val main = o["duo"] as? JsonObject
            DuoView(
                main = main?.streak(),
                messages = main?.int("messages") ?: 0,
                corrections = main?.int("corrections") ?: 0,
                callSeconds = main?.int("call_seconds") ?: 0,
                others = (o["others"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.streak() },
            )
        }

    override suspend fun week(): WeekView =
        guard {
            val o = client.postgrest.rpc("my_week").decodeAs<JsonElement>() as? JsonObject ?: return@guard WeekView()
            WeekView(
                days = (o["days"] as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.booleanOrNull == true },
                today = o.int("today"),
                talkSeconds = o.int("talk_seconds"),
            )
        }

    override suspend fun callSummary(callId: String): CallSummary? =
        guard {
            val o =
                client.postgrest
                    .rpc("call_summary", buildJsonObject { put("p_call", callId) })
                    .decodeAs<JsonElement>() as? JsonObject ?: return@guard null
            CallSummary(
                callId = callId,
                conversationId = o.str("conversation_id").orEmpty(),
                partnerId = o.str("partner_id").orEmpty(),
                partnerName = o.str("partner").orEmpty(),
                seconds = o.int("seconds"),
                words =
                    (o["words"] as? JsonArray).orEmpty().mapNotNull { e ->
                        val w = e as? JsonObject ?: return@mapNotNull null
                        CallWord(w.str("id").orEmpty(), w.str("term") ?: return@mapNotNull null, w.str("meaning"))
                    },
                corrections =
                    (o["corrections"] as? JsonArray).orEmpty().mapNotNull { e ->
                        val c = e as? JsonObject ?: return@mapNotNull null
                        val tags =
                            (c["tags"] as? JsonArray).orEmpty().mapNotNull {
                                (it as? JsonPrimitive)
                                    ?.contentOrNull
                            }
                        CallCorrection(
                            c.str("original") ?: return@mapNotNull null,
                            c.str("corrected") ?: return@mapNotNull null,
                            important = tags.any { it != CorrectionPayload.TagNatural },
                        )
                    },
                streak = o.int("streak"),
                reviewed = o.bool("reviewed"),
            )
        }

    override suspend fun blockedUsers(): List<BlockedUser> =
        guard {
            client.postgrest
                .rpc("my_blocked_users")
                .decodeList<BlockedRow>()
                .map { BlockedUser(it.userId, it.firstName) }
        }

    override suspend fun unblock(userId: String): Unit =
        guard {
            val id = me ?: return@guard
            client.from("blocks").delete {
                filter {
                    eq("blocker_id", id)
                    eq("blocked_id", userId)
                }
            }
        }

    override suspend fun editableProfile(): EditableProfile =
        guard {
            val id = me ?: return@guard EditableProfile()
            // my_profile : ma ligne, ville cachée comprise (la colonne n'est pas lisible directement).
            val row = client.postgrest.rpc("my_profile").decodeAs<EditableRow?>() ?: return@guard EditableProfile()
            val learning =
                client
                    .from("user_languages")
                    .select(Columns.list("language_code", "level")) {
                        filter {
                            eq("user_id", id)
                            eq("is_native", false)
                        }
                    }.decodeList<LearningRow>()
                    .firstOrNull()
            EditableProfile(
                firstName = row.firstName,
                city = row.city.orEmpty(),
                showCity = row.showCity,
                interests = row.interests,
                learning = learning?.code,
                level = learning?.level,
            )
        }

    override suspend fun saveEditableProfile(profile: EditableProfile): Unit =
        guard {
            val id = me ?: return@guard
            // Seules ces colonnes sont ouvertes à la modification (voir les grants des migrations).
            client.from("profiles").update({
                set("first_name", profile.firstName.trim())
                set("city", profile.city.trim().ifEmpty { null })
                set("show_city", profile.showCity)
                set("interests", profile.interests)
            }) { filter { eq("id", id) } }
            val learning = profile.learning
            val level = profile.level
            if (learning != null && level != null) {
                client.from("user_languages").update({ set("level", level) }) {
                    filter {
                        eq("user_id", id)
                        eq("language_code", learning)
                    }
                }
            }
        }

    override suspend fun settings(): MySettings =
        guard {
            val id = me ?: return@guard MySettings()
            val row =
                client
                    .from("profiles")
                    .select(Columns.list("correction_preference", "contact_policy")) { filter { eq("id", id) } }
                    .decodeSingleOrNull<SettingsRow>() ?: return@guard MySettings()
            MySettings(CorrectionPreference.of(row.correction), ContactPolicy.of(row.contact))
        }

    override suspend fun setCorrection(preference: CorrectionPreference): Unit =
        guard {
            val id = me ?: return@guard
            client
                .from(
                    "profiles",
                ).update({ set("correction_preference", preference.wire) }) { filter { eq("id", id) } }
        }

    override suspend fun setContact(policy: ContactPolicy): Unit =
        guard {
            val id = me ?: return@guard
            client.from("profiles").update({ set("contact_policy", policy.wire) }) { filter { eq("id", id) } }
        }

    override suspend fun requestDataExport(): Unit =
        guard {
            client.postgrest.rpc("request_my_data", buildJsonObject { put("p_kind", "export") })
        }

    override suspend fun setVoiceIntro(
        audio: ByteArray,
        type: String,
        extension: String,
        seconds: Int,
    ): Unit =
        guard {
            val id = me ?: return@guard
            val old = stats(id).voicePath
            val path = "$id/voice-${Uuid.random()}.$extension"
            client.storage.from(VOICE_BUCKET).upload(path, audio) { contentType = ContentType.parse(type) }
            client.postgrest.rpc(
                "set_voice_intro",
                buildJsonObject {
                    put("p_path", path)
                    put("p_seconds", seconds)
                },
            )
            old?.let { deleteQuietly(it) }
        }

    override suspend fun clearVoiceIntro(): Unit =
        guard {
            val id = me ?: return@guard
            val old = stats(id).voicePath
            client.postgrest.rpc(
                "set_voice_intro",
                buildJsonObject {
                    put("p_path", JsonNull)
                    put("p_seconds", JsonNull)
                },
            )
            old?.let { deleteQuietly(it) }
        }

    override suspend fun setProfilePhoto(kind: ProfilePhotoKind, photo: MediaFile?): Unit =
        guard {
            val id = me ?: return@guard
            val current = stats(id)
            val old = if (kind == ProfilePhotoKind.Avatar) current.avatarPath else current.coverPath
            val path =
                photo?.let {
                    val p = "$id/${kind.wire}-${Uuid.random()}.${it.extension}"
                    client.storage.from(VOICE_BUCKET).upload(p, it.bytes) {
                        contentType = ContentType.parse(it.contentType)
                    }
                    p
                }
            client.postgrest.rpc(
                "set_profile_photo",
                buildJsonObject {
                    put("p_kind", kind.wire)
                    put("p_path", path?.let(::JsonPrimitive) ?: JsonNull)
                },
            )
            old?.let { deleteQuietly(it) }
        }

    /** L'ancien fichier n'est plus référencé : s'il reste, il ne se lit plus. Un échec ne bloque rien. */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private suspend fun deleteQuietly(path: String) {
        try {
            client.storage.from(VOICE_BUCKET).delete(path)
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Exception) {
            // le fichier orphelin reste dans mon dossier, sans lien depuis le profil
        }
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
            throw AccountException(friendlyMessage(e), e)
        }
}

@Serializable
private data class ReviewRow(
    @SerialName("first_name") val firstName: String,
    val rating: Int,
    val body: String? = null,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
private data class BlockedRow(
    @SerialName("user_id") val userId: String,
    @SerialName("first_name") val firstName: String,
)

@Serializable
private data class EditableRow(
    @SerialName("first_name") val firstName: String = "",
    val city: String? = null,
    @SerialName("show_city") val showCity: Boolean = true,
    val interests: List<String> = emptyList(),
)

@Serializable
private data class LearningRow(
    @SerialName("language_code") val code: String,
    val level: String? = null,
)

@Serializable
private data class SettingsRow(
    @SerialName("correction_preference") val correction: String? = null,
    @SerialName("contact_policy") val contact: String? = null,
)

/** La démo : les chiffres des maquettes. */
@Suppress("TooManyFunctions")
class DemoProfileService : ProfileService {
    private var settings = MySettings(CorrectionPreference.MajorOnly, ContactPolicy.Verified)
    private val blocked = mutableListOf(BlockedUser("x1", "Rudi"), BlockedUser("x2", "Tono"))
    private val now = Clock.System.now()

    override suspend fun stats(userId: String?): ProfileStats =
        if (userId == null) {
            ProfileStats(
                posts = 3,
                reviews = 6,
                rating = 4.8,
                words = 47,
                wordsDue = 8,
                voicePath = myVoiceSeconds?.let { "demo/me-voice.m4a" },
                avatarPath = DemoPhotos.avatarPath,
                coverPath = DemoPhotos.coverPath,
                voiceSeconds = myVoiceSeconds,
            )
        } else {
            ProfileStats(posts = 12, reviews = 14, rating = 4.8, voicePath = "demo/voice.m4a", voiceSeconds = 14)
        }

    override suspend fun reviews(userId: String?): List<Review> =
        listOf(
            Review("Ayu", 5, "Très patient, et il explique bien les expressions françaises.", now - 2.days),
            Review("Budi", 5, "Seru banget ngobrol sama Martin!", now - 6.days),
            Review("Sari", 4, null, now - 12.days),
            Review("Nadia", 5, "On a parlé une heure sans voir le temps passer.", now - 15.days),
            Review("Putri", 5, "Martin corrige avec gentillesse. Terima kasih!", now - 21.days),
            Review("Maya", 5, null, now - 30.days),
        )

    override suspend fun leaveReview(
        partnerId: String,
        rating: Int,
        body: String?,
    ) {
        delay(300)
    }

    override suspend fun duo(): DuoView =
        DuoView(
            main = DuoStreak("c-ayu", "ayu", "Ayu", 6, meToday = true, partnerToday = false),
            messages = 20,
            corrections = 3,
            callSeconds = 0,
            others =
                listOf(
                    DuoStreak("c-budi", "budi", "Budi", 3, meToday = false, partnerToday = true),
                    DuoStreak("c-sari", "sari", "Sari", 2, meToday = true, partnerToday = true),
                ),
        )

    override suspend fun week(): WeekView =
        WeekView(listOf(true, true, false, true, true, false, true), today = 6, talkSeconds = 2 * 3600 + 40 * 60)

    override suspend fun callSummary(callId: String): CallSummary =
        CallSummary(
            callId,
            "c-ayu",
            "ayu",
            "Ayu",
            24 * 60,
            listOf(CallWord("w1", "madrugar", "se lever tôt"), CallWord("w2", "seru banget", "c'était génial")),
            listOf(CallCorrection("Saya sudah pergi kemarin", "Kemarin saya pergi", important = true)),
            streak = 7,
            reviewed = false,
        )

    override suspend fun blockedUsers(): List<BlockedUser> = blocked.toList()

    override suspend fun unblock(userId: String) {
        blocked.removeAll { it.id == userId }
    }

    override suspend fun settings(): MySettings = settings

    override suspend fun setCorrection(preference: CorrectionPreference) {
        settings = settings.copy(correction = preference)
    }

    override suspend fun setContact(policy: ContactPolicy) {
        settings = settings.copy(contact = policy)
    }

    override suspend fun requestDataExport() {
        delay(400)
    }

    private var myVoiceSeconds: Int? = null

    override suspend fun setVoiceIntro(
        audio: ByteArray,
        type: String,
        extension: String,
        seconds: Int,
    ) {
        delay(300)
        myVoiceSeconds = seconds
    }

    override suspend fun clearVoiceIntro() {
        myVoiceSeconds = null
    }

    override suspend fun setProfilePhoto(kind: ProfilePhotoKind, photo: MediaFile?) {
        delay(300)
        DemoPhotos.set(kind, photo?.bytes)
    }

    private var editable =
        EditableProfile("Martin", "Lyon", showCity = true, listOf("Cuisine", "Voyage", "Musique"), "id", "A2")

    override suspend fun editableProfile(): EditableProfile = editable

    override suspend fun saveEditableProfile(profile: EditableProfile) {
        delay(300)
        editable = profile
    }
}

/** La voix du profil est rangée avec les médias du fil (même bucket, mêmes règles de dossier). */
private const val VOICE_BUCKET = "post-media"
