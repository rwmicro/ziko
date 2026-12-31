package app.kiko.data

import androidx.compose.runtime.staticCompositionLocalOf
import app.kiko.resources.Res
import app.kiko.resources.call_assist_err_failed
import app.kiko.resources.call_assist_err_quota
import app.kiko.resources.call_assist_err_unavailable
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.bodyAsText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.jetbrains.compose.resources.StringResource

@Serializable
data class SubtitleWord(
    val forme: String,
    val base: String,
    val sens: String,
)

@Serializable
data class SubtitleTranslationResult(
    val traduction: String? = null,
    val mots: List<SubtitleWord> = emptyList(),
)

@Serializable
data class PrompterProposition(
    val texte: String,
    val sens: String,
    val etiquette: String? = null,
)

@Serializable
data class PrompterResult(
    val intention: String? = null,
    val propositions: List<PrompterProposition> = emptyList(),
)

data class CallTranscriptLine(
    val id: String,
    val speakerName: String,
    val isMe: Boolean,
    val text: String,
    val isFinal: Boolean,
    val translation: String? = null,
    val words: List<SubtitleWord> = emptyList(),
    /** La langue parlée, connue avec la traduction : celle des [words]. */
    val language: String? = null,
    /** Heure d'arrivée (ms), pour donner au souffleur les 30 dernières secondes. */
    val atMillis: Long = 0,
)

/** Qui parle dans l'appel : langues et niveau, pour choisir l'apprenant de chaque phrase. */
@Serializable
data class CallPerson(
    @SerialName("first_name") val firstName: String = "",
    val native: String? = null,
    val learning: String? = null,
    val level: String? = null,
)

/** De quoi transcrire un appel (fonction call-transcribe-token). */
@Serializable
data class TranscriptionAccess(
    /** Flux temps réel et clé de quelques minutes ; null quand le téléphone transcrit lui-même. */
    val url: String? = null,
    val jwt: String? = null,
    val me: CallPerson = CallPerson(),
    val partner: CallPerson = CallPerson(),
    @SerialName("vocabulaire") val vocabulary: List<String> = emptyList(),
)

data class SubtitleTranslateRequest(
    val callLanguages: String = "fr, id",
    val speakerLabel: String,
    val readerNativeLanguage: String,
    val learnerDescription: String,
    val learnerLevel: String = "A2",
    val context: List<Pair<String, String>> = emptyList(),
    val phrase: String,
)

data class CallPrompterRequest(
    val learnerDescription: String,
    val partnerDescription: String,
    val recommendedRegister: String = "oral (sehari-hari)",
    val transcript30s: List<Pair<String, String>> = emptyList(),
    val unfinishedPhrase: String,
)

class CallAssistException(res: StringResource, cause: Throwable? = null) :
    AccountException(res, cause)

interface CallAssistService {
    suspend fun translateSubtitle(request: SubtitleTranslateRequest): SubtitleTranslationResult
    suspend fun askPrompter(request: CallPrompterRequest): PrompterResult

    /**
     * Clé de transcription de courte durée et vocabulaire de l'appel ; null en démo.
     * [local] : le téléphone transcrit lui-même, il ne faut que le vocabulaire et les prénoms.
     */
    suspend fun transcriptionAccess(callId: String, local: Boolean = false): TranscriptionAccess? = null
}

/** Service d'aide en appel (sous-titres traduits + souffleur) fourni par l'app. */
val LocalCallAssist = staticCompositionLocalOf<CallAssistService?> { null }

/** Garde au plus 2 mots et uniquement ceux dont `forme` apparaît dans `phrase`. */
internal fun sanitizeSubtitleResult(
    result: SubtitleTranslationResult,
    phrase: String,
): SubtitleTranslationResult {
    val lower = phrase.lowercase()
    val filtered = result.mots.filter { w ->
        w.forme.isNotBlank() &&
            w.base.isNotBlank() &&
            w.sens.isNotBlank() &&
            lower.contains(w.forme.trim().lowercase())
    }.take(MAX_WORDS)
    return result.copy(
        traduction = result.traduction?.trim()?.takeIf { it.isNotEmpty() },
        mots = filtered,
    )
}

/** Garde au plus 2 propositions valides pour le souffleur. */
internal fun sanitizePrompterResult(result: PrompterResult): PrompterResult {
    val filtered = result.propositions.filter { p ->
        p.texte.isNotBlank() && p.sens.isNotBlank()
    }.take(MAX_PROPOSITIONS)
    return result.copy(
        intention = result.intention?.trim()?.takeIf { it.isNotEmpty() },
        propositions = filtered,
    )
}

private const val MAX_WORDS = 2
private const val MAX_PROPOSITIONS = 2

class SupabaseCallAssistService(private val client: SupabaseClient) : CallAssistService {
    override suspend fun translateSubtitle(request: SubtitleTranslateRequest): SubtitleTranslationResult {
        val body = invokeFunction(
            "call-subtitle-translate",
            buildJsonObject {
                put("langues_appel", request.callLanguages)
                put("locuteur", request.speakerLabel)
                put("lecteur_natif", request.readerNativeLanguage)
                put("apprenant_de_cette_langue", request.learnerDescription)
                put("niveau_apprenant", request.learnerLevel)
                put("phrase", request.phrase.take(MAX_PHRASE))
                if (request.context.isNotEmpty()) {
                    putJsonArray("contexte") {
                        request.context.takeLast(MAX_CONTEXT).forEach { (auteur, texte) ->
                            addJsonObject {
                                put("auteur", auteur)
                                put("texte", texte.take(MAX_CONTEXT_TEXT))
                            }
                        }
                    }
                }
            },
        )
        val decoded = json.decodeFromString(SubtitleTranslationResult.serializer(), body)
        return sanitizeSubtitleResult(decoded, request.phrase)
    }

    override suspend fun askPrompter(request: CallPrompterRequest): PrompterResult {
        val body = invokeFunction(
            "call-prompter",
            buildJsonObject {
                put("apprenant", request.learnerDescription)
                put("partenaire", request.partnerDescription)
                put("registre_conseille", request.recommendedRegister)
                put("phrase_inachevee", request.unfinishedPhrase.take(MAX_PHRASE))
                if (request.transcript30s.isNotEmpty()) {
                    putJsonArray("transcription_30s") {
                        request.transcript30s.takeLast(MAX_TRANSCRIPT).forEach { (auteur, texte) ->
                            addJsonObject {
                                put("auteur", auteur)
                                put("texte", texte.take(MAX_CONTEXT_TEXT))
                            }
                        }
                    }
                }
            },
        )
        val decoded = json.decodeFromString(PrompterResult.serializer(), body)
        return sanitizePrompterResult(decoded)
    }

    override suspend fun transcriptionAccess(callId: String, local: Boolean): TranscriptionAccess {
        val body = invokeFunction(
            "call-transcribe-token",
            buildJsonObject {
                put("call_id", callId)
                put("local", local)
            },
        )
        return json.decodeFromString(TranscriptionAccess.serializer(), body)
    }

    private suspend fun invokeFunction(name: String, payload: JsonObject): String {
        val response =
            try {
                client.functions.invoke(name, payload)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RestException) {
                throw CallAssistException(
                    when (e.statusCode) {
                        STATUS_QUOTA -> Res.string.call_assist_err_quota
                        STATUS_UNAVAILABLE -> Res.string.call_assist_err_unavailable
                        else -> Res.string.call_assist_err_failed
                    },
                    e,
                )
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                throw CallAssistException(Res.string.call_assist_err_failed, e)
            }
        return response.bodyAsText()
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val MAX_PHRASE = 500
        const val MAX_CONTEXT = 6
        const val MAX_TRANSCRIPT = 8
        const val MAX_CONTEXT_TEXT = 250
        const val STATUS_QUOTA = 429
        const val STATUS_UNAVAILABLE = 503
    }
}

/** Service de démonstration hors ligne reprenant les exemples du prompt. */
class DemoCallAssistService : CallAssistService {
    override suspend fun translateSubtitle(request: SubtitleTranslateRequest): SubtitleTranslationResult {
        val lower = request.phrase.lowercase()
        return when {
            "gudeg" in lower -> SubtitleTranslationResult(
                traduction = "Oh ! À Jogja tu dois goûter le gudeg.",
                mots = listOf(
                    SubtitleWord(forme = "gudeg", base = "gudeg", sens = "ragoût de jacquier"),
                    SubtitleWord(forme = "coba", base = "coba", sens = "essayer, goûter"),
                ),
            )
            "tinggal di lyon" in lower -> SubtitleTranslationResult(
                traduction = "Donc tu habites à Lyon ?",
            )
            "pernah ke indonesia" in lower -> SubtitleTranslationResult(
                traduction = "Tu es déjà allé en Indonésie ?",
            )
            "tahun depan" in lower -> SubtitleTranslationResult(
                traduction = "Pas encore, mais l'an prochain à Jogja.",
            )
            else -> SubtitleTranslationResult(
                traduction = request.phrase,
            )
        }.let { sanitizeSubtitleResult(it, request.phrase) }
    }

    override suspend fun askPrompter(request: CallPrompterRequest): PrompterResult {
        val unfinished = request.unfinishedPhrase.trim()
        if (unfinished.isEmpty()) {
            return PrompterResult(
                intention = null,
                propositions = listOf(
                    PrompterProposition("Tunggu, aku cari katanya.", "Attends, je cherche le mot.", null),
                    PrompterProposition("Apa artinya itu?", "Qu'est-ce que ça veut dire ?", "question simple"),
                ),
            )
        }
        return PrompterResult(
            intention = "Tu veux dire « j'aimerais goûter » ?",
            propositions = listOf(
                PrompterProposition("Aku mau coba!", "J'ai envie de goûter !", null),
                PrompterProposition("Pengen nyobain!", "Trop envie de goûter !", "Plus familier, très naturel"),
            ),
        )
    }

    companion object {
        /** Lignes de démonstration affichées quand les sous-titres sont activés en mode Démo. */
        fun demoLines(partnerName: String): List<CallTranscriptLine> = listOf(
            CallTranscriptLine(
                id = "d1",
                speakerName = partnerName,
                isMe = false,
                text = "Jadi kamu tinggal di Lyon?",
                isFinal = true,
                translation = "Donc tu habites à Lyon ?",
            ),
            CallTranscriptLine(
                id = "d2",
                speakerName = partnerName,
                isMe = false,
                text = "Kamu pernah ke Indonesia?",
                isFinal = true,
                translation = "Tu es déjà allé en Indonésie ?",
            ),
            CallTranscriptLine(
                id = "d3",
                speakerName = "Moi",
                isMe = true,
                text = "Belum, tapi tahun depan ke Jogja.",
                isFinal = true,
                translation = "Pas encore, mais l'an prochain à Jogja.",
            ),
            CallTranscriptLine(
                id = "d4",
                speakerName = partnerName,
                isMe = false,
                text = "Wah! Di Jogja kamu harus coba gudeg.",
                isFinal = true,
                translation = "Oh ! À Jogja tu dois goûter le gudeg.",
                words = listOf(
                    SubtitleWord("gudeg", "gudeg", "ragoût de jacquier"),
                ),
            ),
            CallTranscriptLine(
                id = "d5",
                speakerName = "Moi",
                isMe = true,
                text = "Aku mau… euh…",
                isFinal = false,
            ),
        )
    }
}
