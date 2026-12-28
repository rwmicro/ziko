package app.kiko.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Réponse publique de Supabase (« /auth/v1/settings ») : les façons de se connecter activées sur le projet. */
@Serializable
private data class AuthSettings(val external: Map<String, Boolean>)

private val settingsJson = Json { ignoreUnknownKeys = true }

/**
 * Les connexions Apple et Google activées, lues dans la réponse de Supabase.
 * Lève une erreur si la réponse n'est pas celle attendue : on ne sait alors rien, on ne conclut pas « aucune ».
 */
internal fun enabledSocialProviders(settings: String): Set<SocialProvider> {
    val external = settingsJson.decodeFromString<AuthSettings>(settings).external
    return SocialProvider.entries.filterTo(mutableSetOf()) { external[it.name.lowercase()] == true }
}
