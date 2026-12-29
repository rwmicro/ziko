package app.kiko.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Ce que le tableau de bord règle à distance (fonction SQL `app_config`), lisible sans être connecté.
 * Un réglage absent laisse l'app ouverte.
 *
 * Les interrupteurs « video » et « photos » du serveur ne sont pas lus : l'app n'a pas de vidéo, et
 * « photos » vaut `false` depuis l'origine alors que les photos sont ouvertes.
 */
@Serializable
data class AppConfig(
    val switches: AppSwitches = AppSwitches(),
    /** Texte libre, écrit en français dans le tableau de bord. */
    @SerialName("maintenance_message") val rawMaintenanceMessage: JsonElement? = null,
    /** Par plateforme : « android », « ios ». */
    val versions: Map<String, AppVersionRange> = emptyMap(),
) {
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
)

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
