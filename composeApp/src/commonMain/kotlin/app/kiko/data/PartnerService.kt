@file:OptIn(ExperimentalTime::class)

package app.kiko.data

import androidx.compose.runtime.Immutable
import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.err_already_greeted
import app.kiko.resources.err_blocked
import app.kiko.resources.err_empty_greeting
import app.kiko.resources.err_greeting_limit
import app.kiko.resources.err_greeting_spam
import app.kiko.resources.err_invalid_partner
import app.kiko.resources.err_partner_migration
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Une personne proposée sur l'écran Partenaires. */
@Immutable
data class Partner(
    val id: String,
    val firstName: String,
    val age: Int,
    /** Null quand la personne a choisi de ne montrer que son pays. */
    val city: String?,
    val countryCode: String?,
    val timeZone: String,
    val verified: Boolean,
    val lastSeen: Instant?,
    /** Sa langue natale, celle que j'apprends. */
    val nativeLanguage: String,
    /** La langue qu'elle apprend, ma langue natale, et son niveau. */
    val learningLanguage: String,
    val learningLevel: String?,
    /** all, major_only ou none : comment la personne veut être corrigée. */
    val correction: String?,
    val interests: List<String>,
    val commonInterests: List<String>,
    /** Photo de profil et couverture (bucket des médias du fil) ; null sans photo. */
    val avatarPath: String? = null,
    val coverPath: String? = null,
    /** Le numéro de « Prénom#1234 », quand on l'a cherché ; null sinon. */
    val tag: Int? = null,
    /** Toutes les langues natales déclarées (au moins [nativeLanguage]). */
    val nativeLanguages: List<String> = listOf(nativeLanguage),
    /** Toutes les langues en cours d'apprentissage et leur niveau (au moins [learningLanguage]). */
    val learningLanguages: List<LearningLanguage> =
        listOf(LearningLanguage(learningLanguage, learningLevel ?: "A1")),
) {
    /** Liste garantie non vide des langues natales de la personne. */
    val allNativeLanguages: List<String> get() = nativeLanguages.ifEmpty { listOf(nativeLanguage) }

    /** Liste garantie non vide des langues apprises de la personne. */
    val allLearningLanguages: List<LearningLanguage>
        get() = learningLanguages.ifEmpty { listOf(LearningLanguage(learningLanguage, learningLevel ?: "A1")) }
}

/** Saluts gratuits restants avant la remise à zéro de 8 h (maquette 11). */
@Immutable
data class GreetingQuota(val remaining: Int, val daily: Int)

/** Partenaires, côté serveur. */
interface PartnerService {
    /** Null avec Plus (pas de limite) ou si le serveur ne répond pas : le compteur ne s'affiche pas. */
    suspend fun greetingQuota(): GreetingQuota? = null

    suspend fun suggestions(): List<Partner>

    /** Ma propre fiche, telle que les autres la voient (« Voir mon profil »). */
    suspend fun myCard(): Partner

    /**
     * La fiche de l'autre personne d'une discussion (toucher l'en-tête du chat).
     * Par défaut (démo) : retrouvée parmi les suggestions, par identifiant puis par prénom.
     */
    suspend fun conversationPartner(conversationId: String, partnerId: String, partnerName: String): Partner? =
        suggestions().let { list ->
            list.firstOrNull { it.id == partnerId } ?: list.firstOrNull { it.firstName == partnerName }
        }

    /** Envoie un premier message : ouvre la demande de discussion. */
    suspend fun greet(partnerId: String, message: String)

    /** Note que la personne connectée est active, pour la pastille « en ligne ». */
    suspend fun markActive()

    /** Mon numéro, pour « Prénom#1234 » ; null si le serveur ne répond pas. */
    suspend fun myTag(): Int? = null

    /** La personne désignée par « Prénom#1234 » ; null si personne (ou bloquée). */
    suspend fun findByTag(name: String, tag: Int): Partner? = null

    /** J'ai ouvert la fiche de [partnerId] : la visite compte pour son écran « Visites du profil ». */
    suspend fun recordVisit(partnerId: String)
}

// Une fonction par appel au serveur : les regrouper cacherait seulement la correspondance.
@Suppress("TooManyFunctions")
class SupabasePartnerService(private val client: SupabaseClient) : PartnerService {

    override suspend fun suggestions(): List<Partner> = guard {
        client.postgrest.rpc("partner_suggestions", buildJsonObject { put("max_results", 50) })
            .decodeList<PartnerRow>()
            .map { it.toPartner() }
            .withPhotos()
    }

    override suspend fun greetingQuota(): GreetingQuota? = try {
        client.postgrest.rpc("greetings_quota").decodeList<QuotaRow>().firstOrNull()
            ?.takeIf { !it.plus }
            ?.let { GreetingQuota(it.remaining, it.daily) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override suspend fun myCard(): Partner = guard {
        client.postgrest.rpc("my_public_card")
            .decodeList<PartnerRow>()
            .take(1)
            .map { it.toPartner() }
            .withPhotos()
            .first()
    }

    override suspend fun conversationPartner(conversationId: String, partnerId: String, partnerName: String): Partner? =
        guard {
            client.postgrest.rpc("conversation_partner_card", buildJsonObject { put("p_conversation", conversationId) })
                .decodeList<PartnerRow>()
                .take(1)
                .map { it.toPartner() }
                .withPhotos()
                .firstOrNull()
        }

    /** Les photos et l'ensemble des langues (natales et apprises) ne passent pas tous par les RPC : on les complète ici. */
    private suspend fun List<Partner>.withPhotos(): List<Partner> {
        if (isEmpty()) return this
        val ids = map { it.id }
        val photos =
            client.from("profiles")
                .select(Columns.list("id", "avatar_path", "cover_path")) { filter { isIn("id", ids) } }
                .decodeList<PhotoRow>()
                .associateBy { it.id }
        val langsByUser = runCatching {
            client.from("user_languages")
                .select(Columns.list("user_id", "language_code", "is_native", "level")) {
                    filter { isIn("user_id", ids) }
                }
                .decodeList<UserLanguageRow>()
                .groupBy { it.userId }
        }.getOrDefault(emptyMap())
        return map { p ->
            val photo = photos[p.id]
            val userLangs = langsByUser[p.id].orEmpty()
            val natives = userLangs.filter { it.isNative }.map { it.code }.distinct()
            val learnings = userLangs.filter { !it.isNative }
                .distinctBy { it.code }
                .map { LearningLanguage(it.code, it.level ?: "A1") }
            p.copy(
                avatarPath = photo?.avatarPath ?: p.avatarPath,
                coverPath = photo?.coverPath ?: p.coverPath,
                nativeLanguages = if (natives.isNotEmpty()) natives else listOf(p.nativeLanguage),
                learningLanguages = if (learnings.isNotEmpty()) {
                    learnings
                } else {
                    listOf(LearningLanguage(p.learningLanguage, p.learningLevel ?: "A1"))
                },
            )
        }
    }

    override suspend fun greet(partnerId: String, message: String): Unit = guard {
        client.postgrest.rpc(
            "send_greeting",
            buildJsonObject {
                put("partner", partnerId)
                put("greeting", message.trim())
            },
        )
    }

    override suspend fun myTag(): Int? = try {
        client.postgrest.rpc("my_tag").decodeAs<Int?>()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override suspend fun findByTag(name: String, tag: Int): Partner? = guard {
        client.postgrest.rpc(
            "find_partner_by_tag",
            buildJsonObject {
                put("p_name", name.trim())
                put("p_tag", tag)
            },
        )
            .decodeList<PartnerRow>()
            .take(1)
            .map { it.toPartner() }
            .withPhotos()
            .firstOrNull()
    }

    override suspend fun markActive() {
        if (client.auth.currentUserOrNull() == null) return
        // L'heure est posée par le serveur (fonction mark_active), pas par l'horloge du téléphone.
        try {
            client.postgrest.rpc("mark_active")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // La présence est un bonus : un échec ne doit rien bloquer.
        }
    }

    override suspend fun recordVisit(partnerId: String) {
        if (client.auth.currentUserOrNull() == null) return
        try {
            client.postgrest.rpc("record_profile_visit", buildJsonObject { put("viewed", partnerId) })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Une visite perdue n'empêche pas de lire la fiche.
        }
    }

    private inline fun <T> guard(block: () -> T): T = try {
        block()
    } catch (e: AccountException) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw AccountException(partnerMessage(e), e)
    }
}

/**
 * Les saluts gratuits du jour sont épuisés (« free greeting limit », levée par Plus) :
 * l'onglet Partenaires ouvre la feuille Plus (maquette 11).
 */
internal val GREETING_LIMIT_MESSAGE: UiText = Res.string.err_greeting_limit.ui()

/** Le garde-fou anti-spam, pour tout le monde, membres Plus compris : pas de feuille Plus. */
internal val GREETING_SPAM_MESSAGE: UiText = Res.string.err_greeting_spam.ui()

/** Erreurs des fonctions Partenaires, en phrases claires. */
internal fun partnerMessage(e: Throwable): UiText {
    val raw = (e.message ?: "").lowercase()
    return when {
        "already greeted" in raw -> Res.string.err_already_greeted.ui()
        "blocked" in raw -> Res.string.err_blocked.ui()
        "free greeting limit" in raw -> GREETING_LIMIT_MESSAGE
        "too many greetings" in raw -> GREETING_SPAM_MESSAGE
        "empty greeting" in raw -> Res.string.err_empty_greeting.ui()
        "invalid partner" in raw -> Res.string.err_invalid_partner.ui()
        "could not find the function" in raw || "pgrst202" in raw ->
            Res.string.err_partner_migration.ui()
        else -> friendlyMessage(e)
    }
}

@Serializable
private data class QuotaRow(val plus: Boolean = false, val remaining: Int = 0, val daily: Int = 0)

@Serializable
private data class PhotoRow(
    val id: String,
    @SerialName("avatar_path") val avatarPath: String? = null,
    @SerialName("cover_path") val coverPath: String? = null,
)

@Serializable
private data class UserLanguageRow(
    @SerialName("user_id") val userId: String,
    @SerialName("language_code") val code: String,
    @SerialName("is_native") val isNative: Boolean = false,
    val level: String? = null,
)

@Serializable
private data class PartnerRow(
    val id: String,
    @SerialName("first_name") val firstName: String,
    val age: Int,
    val city: String? = null,
    @SerialName("country_code") val countryCode: String? = null,
    @SerialName("time_zone") val timeZone: String = "UTC",
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("native_language") val nativeLanguage: String,
    @SerialName("learning_language") val learningLanguage: String,
    @SerialName("learning_level") val learningLevel: String? = null,
    @SerialName("correction_preference") val correctionPreference: String? = null,
    val interests: List<String> = emptyList(),
    @SerialName("common_interests") val commonInterests: List<String> = emptyList(),
    val tag: Int? = null,
) {
    fun toPartner() = Partner(
        id = id,
        firstName = firstName,
        age = age,
        city = city?.takeIf { it.isNotBlank() },
        countryCode = countryCode?.trim()?.takeIf { it.isNotEmpty() },
        timeZone = timeZone,
        verified = isVerified,
        lastSeen = lastSeenAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
        nativeLanguage = nativeLanguage,
        learningLanguage = learningLanguage,
        learningLevel = learningLevel,
        correction = correctionPreference,
        interests = interests,
        commonInterests = commonInterests,
        tag = tag,
    )
}
