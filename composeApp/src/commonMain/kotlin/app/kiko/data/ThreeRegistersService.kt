package app.kiko.data

import androidx.compose.runtime.staticCompositionLocalOf
import app.kiko.resources.Res
import app.kiko.resources.registers_err_failed
import app.kiko.resources.registers_err_quota
import app.kiko.resources.registers_err_unavailable
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.jetbrains.compose.resources.StringResource
import kotlin.coroutines.cancellation.CancellationException

@Serializable
enum class RegisterKind(val wire: String) {
    @SerialName("soigne")
    Soigne("soigne"),

    @SerialName("oral")
    Oral("oral"),

    @SerialName("potes")
    Potes("potes"),
}

@Serializable
data class RegisterChange(
    val avant: String,
    val apres: String,
    val pourquoi: String,
)

@Serializable
data class RegisterVersion(
    val texte: String,
    @SerialName("quand_utiliser")
    val quandUtiliser: String,
    val changements: List<RegisterChange> = emptyList(),
)

@Serializable
data class RegisterVersions(
    val soigne: RegisterVersion,
    val oral: RegisterVersion,
    val potes: RegisterVersion? = null,
)

@Serializable
data class ThreeRegistersResult(
    @SerialName("deja_juste")
    val dejaJuste: RegisterKind? = null,
    val recommande: RegisterKind,
    @SerialName("raison_recommandation")
    val raisonRecommandation: String,
    val versions: RegisterVersions,
    val note: String? = null,
)

data class RegisterContextMessage(
    val author: String,
    val text: String,
)

data class ThreeRegistersRequest(
    val learnedLanguage: String,
    val uiLanguage: String,
    val phrase: String,
    val nativeCorrection: String? = null,
    val level: String? = null,
    val relation: String? = null,
    val context: List<RegisterContextMessage> = emptyList(),
)

/** Un refus du moteur « Trois façons de le dire », en mots simples. */
class ThreeRegistersException(res: StringResource, cause: Throwable? = null) :
    AccountException(res, cause)

interface ThreeRegistersService {
    suspend fun explain(request: ThreeRegistersRequest): ThreeRegistersResult
}

/** Le service des trois registres fourni par l'app ; null hors session connectée ou démo. */
val LocalThreeRegisters = staticCompositionLocalOf<ThreeRegistersService?> { null }

/**
 * Appel côté serveur (supabase/functions/three-registers) pour obtenir les trois registres
 * (soigné, oral, potes) d'une phrase écrite par l'apprenant.
 */
class SupabaseThreeRegistersService(private val client: SupabaseClient) : ThreeRegistersService {
    override suspend fun explain(request: ThreeRegistersRequest): ThreeRegistersResult {
        val response =
            try {
                client.functions.invoke(
                    "three-registers",
                    buildJsonObject {
                        put("langue_apprise", request.learnedLanguage)
                        put("langue_interface", request.uiLanguage)
                        put("phrase_apprenant", request.phrase.take(MAX_PHRASE))
                        request.nativeCorrection?.takeIf { it.isNotBlank() }?.let {
                            put("correction_du_natif", it.take(MAX_PHRASE))
                        }
                        request.level?.takeIf { it.isNotBlank() }?.let { put("niveau", it) }
                        request.relation?.takeIf { it.isNotBlank() }?.let { put("relation", it) }
                        if (request.context.isNotEmpty()) {
                            putJsonArray("contexte") {
                                request.context.takeLast(MAX_CONTEXT).forEach { msg ->
                                    addJsonObject {
                                        put("auteur", msg.author)
                                        put("texte", msg.text.take(MAX_CONTEXT_TEXT))
                                    }
                                }
                            }
                        }
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: RestException) {
                throw ThreeRegistersException(
                    when (e.statusCode) {
                        STATUS_QUOTA -> Res.string.registers_err_quota
                        STATUS_UNAVAILABLE -> Res.string.registers_err_unavailable
                        else -> Res.string.registers_err_failed
                    },
                    e,
                )
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception, // réseau coupé, réponse illisible
            ) {
                throw ThreeRegistersException(Res.string.registers_err_failed, e)
            }
        return json.decodeFromString(ThreeRegistersResult.serializer(), response.bodyAsText())
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val MAX_PHRASE = 1000
        const val MAX_CONTEXT = 6
        const val MAX_CONTEXT_TEXT = 300
        const val STATUS_QUOTA = 429
        const val STATUS_UNAVAILABLE = 503
    }
}

/** Réponse d'exemple pour le mode démo sans serveur. */
class DemoThreeRegistersService : ThreeRegistersService {
    override suspend fun explain(request: ThreeRegistersRequest): ThreeRegistersResult {
        val isId = request.learnedLanguage == "id"
        val uiId = request.uiLanguage == "id"
        val base = request.nativeCorrection?.takeIf { it.isNotBlank() } ?: request.phrase.trim()
        return if (isId) {
            ThreeRegistersResult(
                dejaJuste = RegisterKind.Soigne,
                recommande = RegisterKind.Oral,
                raisonRecommandation = if (uiId) {
                    "Kalian sebaya dan suasananya santai."
                } else {
                    "Vous avez le même âge et l'échange est détendu."
                },
                versions = RegisterVersions(
                    soigne = RegisterVersion(
                        texte = base,
                        quandUtiliser = if (uiId) {
                            "Email, kerja, orang yang lebih tua."
                        } else {
                            "Mail, travail, aînés, inconnus."
                        },
                        changements = emptyList(),
                    ),
                    oral = RegisterVersion(
                        texte = base.replace("Saya", "Aku", ignoreCase = true)
                            .replace("tidak", "nggak", ignoreCase = true),
                        quandUtiliser = if (uiId) {
                            "Antara teman atau partner sebaya."
                        } else {
                            "Entre amis ou partenaires du même âge."
                        },
                        changements = listOf(
                            RegisterChange(
                                avant = "Saya",
                                apres = "Aku",
                                pourquoi = if (uiId) "Untuk teman sebaya." else "Entre personnes du même âge.",
                            ),
                            RegisterChange(
                                avant = "tidak",
                                apres = "nggak",
                                pourquoi = if (uiId) "Bentuk lisan sehari-hari." else "Ce qu'on entend à l'oral.",
                            ),
                        ),
                    ),
                    potes = RegisterVersion(
                        texte = base.replace("Saya", "Gue", ignoreCase = true)
                            .replace("tidak", "nggak", ignoreCase = true),
                        quandUtiliser = if (uiId) {
                            "Antara teman dekat, khas Jakarta."
                        } else {
                            "Entre jeunes, surtout à Jakarta."
                        },
                        changements = listOf(
                            RegisterChange(
                                avant = "Saya",
                                apres = "Gue",
                                pourquoi = if (uiId) {
                                    "Khas Jakarta, hindari untuk yang lebih tua."
                                } else {
                                    "Très jakartanais, à éviter avec les aînés."
                                },
                            ),
                        ),
                    ),
                ),
                note = null,
            )
        } else {
            ThreeRegistersResult(
                dejaJuste = RegisterKind.Soigne,
                recommande = RegisterKind.Oral,
                raisonRecommandation = if (uiId) {
                    "Kalian sebaya dan obrolannya santai."
                } else {
                    "Vous avez le même âge et l'échange est détendu."
                },
                versions = RegisterVersions(
                    soigne = RegisterVersion(
                        texte = base,
                        quandUtiliser = if (uiId) {
                            "Email, kerja, orang yang lebih tua."
                        } else {
                            "Mail, travail, aînés, inconnus."
                        },
                        changements = emptyList(),
                    ),
                    oral = RegisterVersion(
                        texte = base.replace("nous ", "on ", ignoreCase = true)
                            .replace("ne ", "", ignoreCase = true),
                        quandUtiliser = if (uiId) "Percakapan sehari-hari." else "Français parlé courant entre pairs.",
                        changements = listOf(
                            RegisterChange(
                                avant = "ne … pas",
                                apres = "… pas",
                                pourquoi = if (uiId) {
                                    "Di lisan, « ne » sering dihilangkan."
                                } else {
                                    "À l'oral, « ne » disparaît souvent."
                                },
                            ),
                        ),
                    ),
                    potes = RegisterVersion(
                        texte = base.replace("je ne ", "j'", ignoreCase = true)
                            .replace("tu as ", "t'as ", ignoreCase = true),
                        quandUtiliser = if (uiId) "Sesama teman dekat." else "Entre amis proches.",
                        changements = listOf(
                            RegisterChange(
                                avant = "tu as / je ne",
                                apres = "t'as / j'",
                                pourquoi = if (uiId) {
                                    "Penyingkatan khas obrolan teman."
                                } else {
                                    "Élisions courantes entre amis."
                                },
                            ),
                        ),
                    ),
                ),
                note = null,
            )
        }
    }
}
