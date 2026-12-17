package app.kiko.data

import androidx.compose.runtime.staticCompositionLocalOf
import app.kiko.Languages
import app.kiko.notifications.LocalStore
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Le ton de ce que j'écris : soutenu, courant ou familier. */
enum class WritingTone(val wire: String) {
    Formal("soutenu"),
    Everyday("courant"),
    Casual("familier"),
}

/** Mon réglage pour une discussion : dans quelle langue et sur quel ton traduire ce que j'écris. */
data class ComposeTranslateSettings(val language: String, val tone: WritingTone) {
    companion object {
        private fun key(conversationId: String) = "compose-translate:$conversationId"

        /** Réglé une fois, gardé sur le téléphone pour cette discussion. */
        fun load(conversationId: String): ComposeTranslateSettings? {
            val raw = LocalStore.get(key(conversationId)) ?: return null
            val (lang, tone) = raw.split('|').takeIf { it.size == 2 } ?: return null
            val t = WritingTone.entries.firstOrNull { it.wire == tone } ?: return null
            return if (Regex("^[a-z]{2,3}$").matches(lang)) ComposeTranslateSettings(lang, t) else null
        }

        fun save(conversationId: String, settings: ComposeTranslateSettings) {
            LocalStore.set(key(conversationId), "${settings.language}|${settings.tone.wire}")
        }

        fun clear(conversationId: String) {
            LocalStore.set(key(conversationId), null)
        }
    }
}

/** Traduire mon message dans une langue et sur un ton (fonction serveur « tone-translate »). */
interface ToneTranslateService {
    suspend fun translate(text: String, to: String, tone: WritingTone): String
}

val LocalToneTranslate = staticCompositionLocalOf<ToneTranslateService?> { null }

@Serializable
private data class ToneResponse(val text: String)

class SupabaseToneTranslateService(private val client: SupabaseClient) : ToneTranslateService {
    override suspend fun translate(text: String, to: String, tone: WritingTone): String {
        val response = client.functions.invoke(
            "tone-translate",
            buildJsonObject {
                put("text", text.take(MAX_CHARS))
                put("to", to)
                // Le nom en clair, pour que le modèle reconnaisse les dialectes (« ary » : arabe marocain).
                Languages.byCode(to)?.let { put("to_name", "${it.nameFr} (${it.nativeName})") }
                put("ton", tone.wire)
            },
        )
        return json.decodeFromString(ToneResponse.serializer(), response.bodyAsText()).text
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val MAX_CHARS = 1000
    }
}

/** Hors ligne : renvoie le texte tel quel, marqué du ton. */
class DemoToneTranslateService : ToneTranslateService {
    override suspend fun translate(text: String, to: String, tone: WritingTone): String =
        when (to) {
            "id" -> when (tone) {
                WritingTone.Formal -> "Selamat sore, apa kabar Anda?"
                WritingTone.Everyday -> "Halo, apa kabar?"
                WritingTone.Casual -> "Hai, gimana kabarmu?"
            }
            else -> text
        }
}
