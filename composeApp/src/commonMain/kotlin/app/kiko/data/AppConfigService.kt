package app.kiko.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Ce que le tableau de bord règle à distance (fonction SQL `app_config`), lisible sans être connecté.
 * Un réglage absent laisse l'app ouverte.
 *
 * Les limites (messages, appels, demandes) sont appliquées par la base, l'app ne les lit pas.
 */
@Serializable
data class AppConfig(
    val switches: AppSwitches = AppSwitches(),
    /** Texte libre, écrit en français dans le tableau de bord. */
    @SerialName("maintenance_message") val rawMaintenanceMessage: JsonElement? = null,
    /** Par plateforme : « android », « ios ». */
    val versions: Map<String, AppVersionRange> = emptyMap(),
    /** L'annonce en cours, s'il y en a une. */
    val banner: AppBanner? = null,
    @SerialName("interests") private val rawInterests: JsonElement? = null,
    @SerialName("topics") private val rawTopics: JsonElement? = null,
) {
    /** Les centres d'intérêt proposés ; vide : ceux de l'app. */
    val interests: List<String>
        get() = (rawInterests as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }.distinct()

    /** Des idées de premier message, en français et en indonésien. Une idée incomplète est ignorée. */
    val topics: List<Map<String, String>>
        get() = (rawTopics as? JsonArray).orEmpty().mapNotNull { topic ->
            val texts = listOf("fr", "id").mapNotNull { lang ->
                ((topic as? JsonObject)?.get(lang) as? JsonPrimitive)?.contentOrNull?.trim()
                    ?.takeIf(String::isNotEmpty)?.let { lang to it }
            }
            texts.toMap().takeIf { it.size == 2 }
        }

    val maintenanceMessage: String?
        get() = (rawMaintenanceMessage as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)

    /** Les inscriptions ont leur interrupteur, et celles des personnes de langue indonésienne le leur. */
    fun signupsOpen(nativeLanguages: Set<String>): Boolean =
        switches.signups && (switches.signupsId || "id" !in nativeLanguages)

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        fun parse(body: String): AppConfig = json.decodeFromString(serializer(), body)
    }
}

@Serializable
data class AppSwitches(
    val signups: Boolean = true,
    @SerialName("signups_id") val signupsId: Boolean = true,
    val maintenance: Boolean = false,
    /** Envoyer des photos (discussions et Fil). La base refuse aussi quand c'est coupé. */
    val photos: Boolean = true,
)

/** Un bandeau écrit dans le tableau de bord. [key] : pour retenir qu'on l'a fermé. */
@Serializable
data class AppBanner(
    val key: String = "",
    val fr: String = "",
    val id: String = "",
    /** « all », « fr » ou « id » : la langue maternelle des personnes visées. */
    val audience: String = "all",
) {
    fun isFor(nativeLanguage: String): Boolean =
        key.isNotEmpty() && textIn(nativeLanguage).isNotBlank() && (audience == "all" || audience == nativeLanguage)

    fun textIn(language: String): String = if (language == "id") id.ifBlank { fr } else fr.ifBlank { id }
}

@Serializable
data class AppVersionRange(val min: String = "")

/** L'app peut-elle s'ouvrir ? */
sealed interface AppGate {
    data object Open : AppGate

    data object UpdateRequired : AppGate

    data class Maintenance(val message: String?) : AppGate
}

fun appGate(config: AppConfig, platform: String, version: String): AppGate =
    when {
        config.switches.maintenance -> AppGate.Maintenance(config.maintenanceMessage)
        isOlderThan(version, config.versions[platform]?.min.orEmpty()) -> AppGate.UpdateRequired
        else -> AppGate.Open
    }

/**
 * « 0.9.0 » est plus vieux que « 0.10 ». Une version illisible (« web », « ? », vide) ne l'est jamais :
 * mieux vaut laisser entrer que bloquer tout le monde sur une faute de frappe.
 */
fun isOlderThan(version: String, minimum: String): Boolean {
    val mine = versionNumbers(version)
    val least = versionNumbers(minimum)
    if (mine == null || least == null) return false
    val differences = List(maxOf(mine.size, least.size)) { i ->
        mine.getOrElse(i) { 0 }.compareTo(least.getOrElse(i) { 0 })
    }
    return (differences.firstOrNull { it != 0 } ?: 0) < 0
}

/** « 1.2.0-beta » → [1, 2, 0]. */
private fun versionNumbers(version: String): List<Int>? {
    val numbers = version.trim().substringBefore('-').substringBefore('+').split('.').map { it.toIntOrNull() ?: -1 }
    return numbers.takeIf { list -> list.all { it >= 0 } }
}

fun interface AppConfigService {
    suspend fun load(): AppConfig
}

class SupabaseAppConfigService(private val client: SupabaseClient) : AppConfigService {
    override suspend fun load(): AppConfig = AppConfig.parse(client.postgrest.rpc("app_config").data)
}
