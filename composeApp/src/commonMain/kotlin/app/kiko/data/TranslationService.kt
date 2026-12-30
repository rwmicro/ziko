package app.kiko.data

import app.kiko.feed.Translator
import app.kiko.resources.Res
import app.kiko.resources.translate_err_failed
import app.kiko.resources.translate_err_quota
import app.kiko.resources.translate_err_unavailable
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.coroutines.cancellation.CancellationException

/** Un refus de traduction, en mots simples. */
class TranslationException(res: org.jetbrains.compose.resources.StringResource, cause: Throwable? = null) :
    AccountException(res, cause)

/**
 * La traduction par le serveur (supabase/functions/translate) : DeepL ou Google, avec un quota
 * de caractères par jour. Le texte n'est pas gardé.
 */
class SupabaseTranslator(private val client: SupabaseClient) : Translator {
    override suspend fun translate(text: String, from: String, to: String): String {
        if (from == to) return text
        val response =
            try {
                client.functions.invoke(
                    "translate",
                    buildJsonObject {
                        put("text", text.take(MAX_CHARS))
                        put("from", from)
                        put("to", to)
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: RestException) {
                throw TranslationException(
                    when (e.statusCode) {
                        STATUS_QUOTA -> Res.string.translate_err_quota
                        STATUS_UNAVAILABLE -> Res.string.translate_err_unavailable
                        else -> Res.string.translate_err_failed
                    },
                    e,
                )
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception, // réseau coupé, réponse illisible
            ) {
                throw TranslationException(Res.string.translate_err_failed, e)
            }
        return json.decodeFromString(Reply.serializer(), response.bodyAsText()).text
    }

    @Serializable
    private data class Reply(val text: String)

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val MAX_CHARS = 2000
        const val STATUS_QUOTA = 429
        const val STATUS_UNAVAILABLE = 503
    }
}

/**
 * La démo sans compte, sans serveur : quelques phrases connues des données de démo, et pour le
 * reste un mot à mot grossier (assez pour voir l'écran, pas pour apprendre).
 */
class DemoTranslator : Translator {
    override suspend fun translate(text: String, from: String, to: String): String =
        if (from == to) text else phrases[text.trim().lowercase()] ?: wordByWord(text)

    private fun wordByWord(text: String): String =
        Regex("[\\p{L}']+|[^\\p{L}']+")
            .findAll(text)
            .joinToString("") { m -> dictionary[m.value.lowercase()] ?: m.value }

    private val phrases =
        mapOf(
            "halo! apa kabar?" to "Salut ! Comment ça va ?",
            "kemarin saya makan nasi goreng di pasar, enak sekali!" to
                "Hier j'ai mangé du riz frit au marché, c'était délicieux !",
            "aku suka sekali makan pedas" to "J'adore manger épicé",
            "terima kasih banyak!" to "Merci beaucoup !",
            "sebentar lagi" to "bientôt",
            "jangan lupa bawa payung, nanti sore hujan!" to
                "N'oublie pas ton parapluie, il va pleuvoir cet après-midi !",
            "semoga harimu menyenangkan 🌿" to "Passe une bonne journée 🌿",
            "bonjour, je veux apprendre l'indonésien" to "Halo, saya mau belajar bahasa Indonesia",
            "tu fais quoi ce soir ?" to "Kamu ngapain malam ini?",
            "kamu ngapain malam ini?" to "Tu fais quoi ce soir ?",
            "ça te dit d'appeler demain ?" to "Mau telepon besok?",
            "j'ai adoré ce film" to "Aku suka sekali film itu",
        )

    private val dictionary =
        mapOf(
            "halo" to "salut", "apa" to "quoi", "kabar" to "nouvelles", "saya" to "je", "aku" to "je",
            "kamu" to "tu", "makan" to "manger", "nasi" to "riz", "kemarin" to "hier", "besok" to "demain",
            "suka" to "aimer", "sekali" to "beaucoup", "pedas" to "épicé", "terima" to "recevoir",
            "kasih" to "donner", "banyak" to "beaucoup", "mau" to "vouloir", "belajar" to "apprendre",
            "bahasa" to "langue", "jalan" to "rue", "ke" to "à", "pasar" to "marché", "rumah" to "maison",
            "teman" to "ami", "senang" to "content", "goreng" to "frit", "di" to "à", "enak" to "bon",
            "hari" to "jour", "ini" to "ce", "itu" to "ça",
            "bonjour" to "halo", "merci" to "terima kasih", "je" to "saya", "tu" to "kamu", "manger" to "makan",
            "hier" to "kemarin", "demain" to "besok", "ami" to "teman", "maison" to "rumah",
        )
}
