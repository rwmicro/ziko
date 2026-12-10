package app.kiko.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Ce que l'onglet Moi montre de la personne connectée, en tête de page (maquette 10). */
data class MeSummary(
    val city: String? = null,
    /** Fuseau du profil, « Europe/Paris » ; null : celui du téléphone. */
    val timeZone: String? = null,
    val nativeLanguage: String? = null,
    val learningLanguage: String? = null,
    /** Niveau CECR dans la langue apprise, « A2 ». */
    val level: String? = null,
    /** Corrections reçues de ses partenaires, toutes discussions confondues. */
    val corrections: Int = 0,
    /** Mots gardés dans le carnet. Le carnet n'existe pas encore : toujours 0 pour l'instant. */
    val words: Int = 0,
    /** Mots du carnet à revoir aujourd'hui. */
    val wordsDueToday: Int = 0,
)

/** Le profil de la personne connectée et ses compteurs. */
fun interface MeService {
    suspend fun summary(): MeSummary
}

/** La démo : les chiffres de la maquette. */
class DemoMeService : MeService {
    override suspend fun summary() =
        MeSummary(
            city = "Lyon",
            nativeLanguage = "fr",
            learningLanguage = "id",
            level = "A2",
            corrections = 58,
        )
}

/**
 * Lit le profil (ville, fuseau), les langues et compte les corrections reçues.
 * Chaque morceau qui échoue retombe sur sa valeur par défaut : l'onglet Moi s'affiche toujours.
 */
class SupabaseMeService(
    private val client: SupabaseClient,
) : MeService {
    override suspend fun summary(): MeSummary {
        val me = client.auth.currentUserOrNull()?.id ?: return MeSummary()
        val profile =
            quietly {
                // La ville n'est plus lisible directement (durcissement) : my_profile ne renvoie que la mienne.
                client.postgrest.rpc("my_profile").decodeAs<MyProfileRow>()
            }
        val languages =
            quietly {
                client
                    .from("user_languages")
                    .select(Columns.list("language_code", "is_native", "level")) { filter { eq("user_id", me) } }
                    .decodeList<MyLanguageRow>()
            }.orEmpty()
        // Les règles d'accès ne laissent lire que les messages de ses propres discussions.
        val corrections =
            quietly {
                client
                    .from("messages")
                    .select(Columns.list("id")) {
                        head = true
                        count(Count.EXACT)
                        filter {
                            eq("kind", "correction")
                            neq("sender_id", me)
                        }
                    }.countOrNull()
                    ?.toInt()
            } ?: 0
        val learning = languages.firstOrNull { !it.isNative }
        return MeSummary(
            city = profile?.city?.takeIf { it.isNotBlank() },
            timeZone = profile?.timeZone,
            nativeLanguage = languages.firstOrNull { it.isNative }?.code,
            learningLanguage = learning?.code,
            level = learning?.level,
            corrections = corrections,
        )
    }

    private inline fun <T> quietly(block: () -> T?): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
}

@Serializable
private data class MyProfileRow(
    val city: String? = null,
    @SerialName("show_city") val showCity: Boolean = true,
    @SerialName("time_zone") val timeZone: String? = null,
)

@Serializable
private data class MyLanguageRow(
    @SerialName("language_code") val code: String,
    @SerialName("is_native") val isNative: Boolean,
    val level: String? = null,
)
