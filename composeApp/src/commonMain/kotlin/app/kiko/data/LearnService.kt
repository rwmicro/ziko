@file:OptIn(ExperimentalTime::class)

package app.kiko.data

import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.err_learn_migration
import app.kiko.resources.err_natives_only
import app.kiko.resources.err_not_partners
import app.kiko.resources.err_nothing_changed
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Un bloc de note : paragraphe, exemples (une ligne par exemple) ou conseil de la mascotte.
 * Le texte accepte **gras**.
 */
sealed interface NoteBlock {
    data class Paragraph(
        val text: String,
    ) : NoteBlock

    data class Examples(
        val rows: List<NoteExample>,
    ) : NoteBlock

    data class Tip(
        val text: String,
    ) : NoteBlock
}

data class NoteExample(
    val text: String,
    val detail: String,
)

enum class NoteTopic(
    val wire: String,
) {
    Grammar("grammar"),
    Culture("culture"),
    Expressions("expressions"),
    Vocabulary("vocabulary"),
    Pronunciation("pronunciation"),
    ;

    companion object {
        fun of(wire: String?): NoteTopic = entries.firstOrNull { it.wire == wire } ?: Culture
    }
}

data class NoteSummary(
    val id: String,
    val language: String,
    val topic: NoteTopic,
    val level: String,
    val title: String,
    val summary: String?,
    val readMinutes: Int,
    val author: String?,
    val reviewers: Int,
    val contributors: Int,
    val likes: Int,
    val read: Boolean,
)

data class NoteDetail(
    val id: String,
    val language: String,
    val topic: NoteTopic,
    val level: String,
    val title: String,
    val blocks: List<NoteBlock>,
    val readMinutes: Int,
    val author: String?,
    val authorCity: String?,
    val reviewers: Int,
    val contributors: Int,
    val versions: Int,
    val lastEditor: String?,
    val likes: Int,
    val liked: Boolean,
    /** Natif·ve de la langue de la note : peut proposer une amélioration. */
    val canImprove: Boolean,
    val stepLevel: String?,
    val stepPosition: Int?,
)

enum class StepKind(
    val wire: String,
) {
    Note("note"),
    Mission("mission"),
    CallTest("call_test"),
    ;

    companion object {
        fun of(wire: String?): StepKind = entries.firstOrNull { it.wire == wire } ?: Note
    }
}

enum class StepStatus { Todo, Started, Done }

data class PathStep(
    val id: String,
    val position: Int,
    val kind: StepKind,
    val noteId: String?,
    val missionId: String?,
    /** Null pour l'appel test : l'écran met son propre titre. */
    val title: String?,
    val minutes: Int,
    val status: StepStatus,
    /** Mission ou appel test : qui a validé. */
    val validatedBy: String?,
    /** Quand elle a été commencée ou finie ; null si elle n'a pas bougé. */
    val updatedAt: Instant? = null,
)

data class PathView(
    val language: String,
    val level: String,
    val currentLevel: String?,
    val nextLevel: String,
    val done: Int,
    val total: Int,
    val steps: List<PathStep>,
    val levels: List<String>,
) {
    val progress: Float get() = if (total == 0) 0f else done.toFloat() / total

    /** L'étape à faire maintenant : la première pas encore faite. */
    val current: PathStep? get() = steps.firstOrNull { it.status != StepStatus.Done }
}

/** Un·e partenaire avec qui faire une mission. */
data class PathPartner(
    val id: String,
    val name: String,
    val conversationId: String,
    /** Sa langue maternelle : on pratique une note avec quelqu'un qui la parle. */
    val native: String? = null,
)

data class MissionExpression(
    val text: String,
    val meaning: String,
)

data class MissionAttempt(
    val id: String,
    val partnerId: String,
    val partnerName: String,
    val conversationId: String,
    val found: Set<Int>,
    val validated: Boolean,
)

data class MissionDetail(
    val id: String,
    val title: String,
    val description: String,
    val level: String,
    val expressions: List<MissionExpression>,
    val stepLevel: String?,
    val stepPosition: Int?,
    val attempt: MissionAttempt?,
)

/** Une mission qu'un·e partenaire fait avec moi : je la valide quand c'est fait. */
data class PartnerMission(
    val attemptId: String,
    val learner: String,
    val title: String,
    val expressions: List<MissionExpression>,
    val found: Set<Int>,
)

enum class WordSource(
    val wire: String,
) {
    Correction("correction"),
    Call("call"),
    Note("note"),
    Post("post"),
    Manual("manual"),
    Salon("salon"),
    Chat("chat"),
    ;

    companion object {
        fun of(wire: String?): WordSource = entries.firstOrNull { it.wire == wire } ?: Manual
    }
}

data class NotebookEntry(
    val id: String,
    val language: String,
    val term: String,
    val meaning: String?,
    /** Une phrase avec ce mot ; pour une correction, la phrase que j'avais écrite (voir [mistake]). */
    val example: String?,
    val sourceName: String?,
    val due: Boolean,
    /** Sa boîte de révision, de 0 (nouveau ou raté) à 5 : chaque « Je savais » le monte d'une boîte. */
    val box: Int = 0,
    val addedAt: Instant? = null,
    /** Quand il revient en révision. */
    val dueAt: Instant? = null,
    val source: WordSource = WordSource.Manual,
) {
    /** Ma phrase avant la correction : à ne jamais montrer comme un exemple à suivre. */
    val mistake: String? get() = example.takeIf { source == WordSource.Correction }

    /** Su plusieurs fois de suite : il ne revient plus que tous les huit jours ou davantage. */
    val mastered: Boolean get() = box >= MASTERED_BOX

    private companion object {
        const val MASTERED_BOX = 3
    }
}

/** Une correction reçue (discussion ou publication), à réviser. */
data class ReceivedCorrection(
    val id: String,
    val original: String,
    val corrected: String,
    val note: String?,
    val author: String,
    val language: String,
)

/** Un message gardé, à réviser comme un mot. [language] : celle dans laquelle il est écrit. */
@Serializable
data class KeptReview(
    val id: String,
    @SerialName("body") val text: String,
    val author: String,
    val mine: Boolean = false,
    val language: String = "",
    val due: Boolean = false,
    @SerialName("conversation_id") val conversationId: String? = null,
)

/** Ce qui change dans une proposition d'amélioration (maquette 27). */
enum class NoteChange(
    val wire: String,
) {
    Accuracy("accuracy"),
    Example("example"),
    Spelling("spelling"),
    Culture("culture"),
}

data class NoteProposal(
    val id: String,
    val noteTitle: String,
    val author: String,
    val changes: List<NoteChange>,
    val explanation: String?,
    val blocks: List<NoteBlock>,
    val approvals: Int,
)

/** Notes, parcours, missions et carnet, côté serveur. */
@Suppress("TooManyFunctions") // une fonction par appel serveur
interface LearnService {
    suspend fun notes(): List<NoteSummary>

    suspend fun note(id: String): NoteDetail?

    /** La note est ouverte : elle compte comme lue. */
    suspend fun markRead(noteId: String)

    /** Ses questions sont réussies : son étape de parcours est faite. */
    suspend fun finishNote(noteId: String)

    suspend fun likeNote(
        noteId: String,
        liked: Boolean,
    ): Int

    suspend fun proposeChange(
        noteId: String,
        blocks: List<NoteBlock>,
        changes: List<NoteChange>,
        explanation: String?,
    )

    suspend fun proposalsToReview(): List<NoteProposal>

    /** « accepted », « rejected » ou « pending ». */
    suspend fun vote(
        proposalId: String,
        approve: Boolean,
    ): String

    /** [language] null : la première langue apprise ; [level] null : mon niveau actuel. */
    suspend fun path(
        language: String? = null,
        level: String? = null,
    ): PathView?

    suspend fun mission(id: String): MissionDetail?

    suspend fun startMission(
        missionId: String,
        partnerId: String,
    )

    suspend fun partnerMissions(conversationId: String): List<PartnerMission>

    suspend fun validateMission(attemptId: String)

    /** L'appel test : je valide le passage de [learnerId] au niveau suivant. Renvoie le nouveau niveau. */
    suspend fun validateLevel(
        learnerId: String,
        language: String,
    ): String

    suspend fun notebook(dueOnly: Boolean = false): List<NotebookEntry>

    @Suppress("LongParameterList")
    suspend fun addWord(
        term: String,
        language: String,
        meaning: String? = null,
        example: String? = null,
        source: WordSource = WordSource.Manual,
        sourceName: String? = null,
    )

    suspend fun reviewWord(
        id: String,
        known: Boolean,
    )

    suspend fun deleteWord(id: String)

    /** Ce que les autres m'ont corrigé, le plus récent d'abord (my_corrections). */
    suspend fun myCorrections(): List<ReceivedCorrection>

    /** Mes messages gardés, ceux à revoir d'abord. */
    suspend fun keptReviews(): List<KeptReview>

    suspend fun reviewKept(
        messageId: String,
        known: Boolean,
    )
}

/** Les blocs d'une note, depuis le JSON de la base. Un bloc inconnu est ignoré. */
internal fun parseBlocks(element: JsonElement?): List<NoteBlock> {
    val array = element as? JsonArray ?: return emptyList()
    return array.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val text = o["text"]?.jsonPrimitive?.contentOrNull
        when (o["type"]?.jsonPrimitive?.contentOrNull) {
            "p" -> text?.let { NoteBlock.Paragraph(it) }
            "tip" -> text?.let { NoteBlock.Tip(it) }
            "examples" ->
                NoteBlock.Examples(
                    (o["rows"] as? JsonArray).orEmpty().mapNotNull { r ->
                        val row = r as? JsonObject ?: return@mapNotNull null
                        val t = row["text"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        NoteExample(t, row["detail"]?.jsonPrimitive?.contentOrNull.orEmpty())
                    },
                )
            else -> null
        }
    }
}

internal fun List<NoteBlock>.toJson(): JsonArray =
    buildJsonArray {
        forEach { b ->
            add(
                when (b) {
                    is NoteBlock.Paragraph ->
                        buildJsonObject {
                            put("type", "p")
                            put("text", b.text)
                        }
                    is NoteBlock.Tip ->
                        buildJsonObject {
                            put("type", "tip")
                            put("text", b.text)
                        }
                    is NoteBlock.Examples ->
                        buildJsonObject {
                            put("type", "examples")
                            put(
                                "rows",
                                buildJsonArray {
                                    b.rows.forEach { r ->
                                        add(
                                            buildJsonObject {
                                                put("text", r.text)
                                                put("detail", r.detail)
                                            },
                                        )
                                    }
                                },
                            )
                        }
                },
            )
        }
    }

private fun parseExpressions(element: JsonElement?): List<MissionExpression> =
    (element as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val text = o["text"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        MissionExpression(text, o["meaning"]?.jsonPrimitive?.contentOrNull.orEmpty())
    }

private fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)
        ?.takeUnless { it is JsonNull }
        ?.contentOrNull

private fun JsonObject.int(key: String): Int? = str(key)?.toDoubleOrNull()?.toInt()

private fun JsonObject.bool(key: String): Boolean = str(key) == "true"

@Suppress("TooManyFunctions")
class SupabaseLearnService(
    private val client: SupabaseClient,
) : LearnService {
    override suspend fun notes(): List<NoteSummary> =
        guard {
            client.postgrest
                .rpc("notes_for_me", buildJsonObject { put("p_limit", 50) })
                .decodeList<NoteRow>()
                .map { it.toSummary() }
        }

    override suspend fun note(id: String): NoteDetail? =
        guard {
            val o =
                client.postgrest
                    .rpc("note_detail", buildJsonObject { put("p_note", id) })
                    .decodeAs<JsonElement>() as? JsonObject ?: return@guard null
            val step = o["step"] as? JsonObject
            NoteDetail(
                id = o.str("id") ?: id,
                language = o.str("language").orEmpty(),
                topic = NoteTopic.of(o.str("topic")),
                level = o.str("level").orEmpty(),
                title = o.str("title").orEmpty(),
                blocks = parseBlocks(o["blocks"]),
                readMinutes = o.int("read_minutes") ?: 3,
                author = o.str("author"),
                authorCity = o.str("author_city"),
                reviewers = o.int("reviewers") ?: 0,
                contributors = o.int("contributors") ?: 0,
                versions = o.int("versions") ?: 1,
                lastEditor = o.str("last_editor"),
                likes = o.int("likes") ?: 0,
                liked = o.bool("liked"),
                canImprove = o.bool("can_improve"),
                stepLevel = step?.str("level"),
                stepPosition = step?.int("position"),
            )
        }

    override suspend fun markRead(noteId: String): Unit =
        guard {
            client.postgrest.rpc("mark_note_read", buildJsonObject { put("p_note", noteId) })
        }

    override suspend fun finishNote(noteId: String): Unit =
        guard {
            client.postgrest.rpc("mark_note_step", buildJsonObject { put("p_note", noteId) })
        }

    override suspend fun likeNote(
        noteId: String,
        liked: Boolean,
    ): Int =
        guard {
            client.postgrest
                .rpc(
                    "like_note",
                    buildJsonObject {
                        put("p_note", noteId)
                        put("p_liked", liked)
                    },
                ).decodeAs<Int>()
        }

    override suspend fun proposeChange(
        noteId: String,
        blocks: List<NoteBlock>,
        changes: List<NoteChange>,
        explanation: String?,
    ): Unit =
        guard {
            client.postgrest.rpc(
                "propose_note_change",
                buildJsonObject {
                    put("p_note", noteId)
                    put("p_blocks", blocks.toJson())
                    put("p_changes", buildJsonArray { changes.forEach { add(JsonPrimitive(it.wire)) } })
                    explanation?.takeIf { it.isNotBlank() }?.let { put("p_explanation", it) }
                },
            )
        }

    override suspend fun proposalsToReview(): List<NoteProposal> =
        guard {
            client.postgrest.rpc("proposals_to_review").decodeList<ProposalRow>().map { r ->
                NoteProposal(
                    r.id,
                    r.noteTitle,
                    r.author,
                    r.changes.mapNotNull { c -> NoteChange.entries.firstOrNull { it.wire == c } },
                    r.explanation,
                    parseBlocks(r.blocks),
                    r.approvals,
                )
            }
        }

    override suspend fun vote(
        proposalId: String,
        approve: Boolean,
    ): String =
        guard {
            client.postgrest
                .rpc(
                    "vote_proposal",
                    buildJsonObject {
                        put("p_proposal", proposalId)
                        put("p_approve", approve)
                    },
                ).decodeAs<String>()
        }

    override suspend fun path(
        language: String?,
        level: String?,
    ): PathView? =
        guard {
            val o =
                client.postgrest
                    .rpc(
                        "my_path",
                        buildJsonObject {
                            language?.let { put("p_language", it) }
                            level?.let { put("p_level", it) }
                        },
                    ).decodeAs<JsonElement>() as? JsonObject ?: return@guard null
            PathView(
                language = o.str("language").orEmpty(),
                level = o.str("level").orEmpty(),
                currentLevel = o.str("current_level"),
                nextLevel = o.str("next_level").orEmpty(),
                done = o.int("done") ?: 0,
                total = o.int("total") ?: 0,
                steps =
                    (o["steps"] as? JsonArray).orEmpty().mapNotNull { e ->
                        val s = e as? JsonObject ?: return@mapNotNull null
                        PathStep(
                            id = s.str("id") ?: return@mapNotNull null,
                            position = s.int("position") ?: 0,
                            kind = StepKind.of(s.str("kind")),
                            noteId = s.str("note_id"),
                            missionId = s.str("mission_id"),
                            title = s.str("title"),
                            minutes = s.int("minutes") ?: 10,
                            status =
                                when (s.str("status")) {
                                    "done" -> StepStatus.Done
                                    "started" -> StepStatus.Started
                                    else -> StepStatus.Todo
                                },
                            validatedBy = s.str("validated_by"),
                            updatedAt = s.str("updated_at")?.let(::parseTimestamp),
                        )
                    },
                levels = (o["levels"] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull },
            )
        }

    override suspend fun mission(id: String): MissionDetail? =
        guard {
            val o =
                client.postgrest
                    .rpc("mission_detail", buildJsonObject { put("p_mission", id) })
                    .decodeAs<JsonElement>() as? JsonObject ?: return@guard null
            val step = o["step"] as? JsonObject
            val a = o["attempt"] as? JsonObject
            MissionDetail(
                id = o.str("id") ?: id,
                title = o.str("title").orEmpty(),
                description = o.str("description").orEmpty(),
                level = o.str("level").orEmpty(),
                expressions = parseExpressions(o["expressions"]),
                stepLevel = step?.str("level"),
                stepPosition = step?.int("position"),
                attempt =
                    a?.let {
                        MissionAttempt(
                            id = it.str("id").orEmpty(),
                            partnerId = it.str("partner_id").orEmpty(),
                            partnerName = it.str("partner").orEmpty(),
                            conversationId = it.str("conversation_id").orEmpty(),
                            found =
                                (it["found"] as? JsonArray)
                                    .orEmpty()
                                    .mapNotNull { f ->
                                        f.jsonPrimitive.contentOrNull?.toIntOrNull()
                                    }.toSet(),
                            validated = it.str("status") == "validated",
                        )
                    },
            )
        }

    override suspend fun startMission(
        missionId: String,
        partnerId: String,
    ): Unit =
        guard {
            client.postgrest.rpc(
                "start_mission",
                buildJsonObject {
                    put("p_mission", missionId)
                    put("p_partner", partnerId)
                },
            )
        }

    override suspend fun partnerMissions(conversationId: String): List<PartnerMission> =
        guard {
            client.postgrest
                .rpc("partner_missions", buildJsonObject { put("p_conversation", conversationId) })
                .decodeList<PartnerMissionRow>()
                .map {
                    PartnerMission(
                        it.attemptId,
                        it.learner,
                        it.title,
                        parseExpressions(it.expressions),
                        it.found.toSet(),
                    )
                }
        }

    override suspend fun validateMission(attemptId: String): Unit =
        guard {
            client.postgrest.rpc("validate_mission", buildJsonObject { put("p_attempt", attemptId) })
        }

    override suspend fun validateLevel(
        learnerId: String,
        language: String,
    ): String =
        guard {
            client.postgrest
                .rpc(
                    "validate_level",
                    buildJsonObject {
                        put("p_learner", learnerId)
                        put("p_language", language)
                    },
                ).decodeAs<String>()
        }

    override suspend fun notebook(dueOnly: Boolean): List<NotebookEntry> =
        guard {
            client.postgrest
                .rpc("my_notebook", buildJsonObject { put("p_due_only", dueOnly) })
                .decodeList<NotebookRow>()
                .map {
                    val dueAt = parseTimestamp(it.dueAt)
                    NotebookEntry(
                        it.id,
                        it.language,
                        it.term,
                        it.meaning,
                        it.example,
                        it.sourceName,
                        due = dueAt == null || dueAt <= Clock.System.now(),
                        box = it.box,
                        addedAt = it.createdAt?.let(::parseTimestamp),
                        dueAt = dueAt,
                        source = WordSource.of(it.source),
                    )
                }
        }

    override suspend fun addWord(
        term: String,
        language: String,
        meaning: String?,
        example: String?,
        source: WordSource,
        sourceName: String?,
    ): Unit =
        guard {
            client.postgrest.rpc(
                "add_to_notebook",
                buildJsonObject {
                    put("p_term", term)
                    put("p_language", language)
                    meaning?.let { put("p_meaning", it) }
                    example?.let { put("p_example", it) }
                    put("p_source", source.wire)
                    sourceName?.let { put("p_source_name", it) }
                },
            )
        }

    override suspend fun reviewWord(
        id: String,
        known: Boolean,
    ): Unit =
        guard {
            client.postgrest.rpc(
                "review_word",
                buildJsonObject {
                    put("p_entry", id)
                    put("p_known", known)
                },
            )
        }

    override suspend fun deleteWord(id: String): Unit =
        guard {
            client.postgrest.rpc("delete_word", buildJsonObject { put("p_entry", id) })
        }

    override suspend fun myCorrections(): List<ReceivedCorrection> =
        guard {
            client.postgrest
                .rpc("my_corrections")
                .decodeList<CorrectionRow>()
                .map { ReceivedCorrection(it.id, it.original, it.corrected, it.note, it.author, it.language) }
        }

    override suspend fun keptReviews(): List<KeptReview> =
        guard { client.postgrest.rpc("my_kept_reviews").decodeList<KeptReview>() }

    override suspend fun reviewKept(
        messageId: String,
        known: Boolean,
    ): Unit =
        guard {
            client.postgrest.rpc(
                "review_kept_message",
                buildJsonObject {
                    put("p_message", messageId)
                    put("p_known", known)
                },
            )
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
            throw AccountException(learnMessage(e), e)
        }
}

internal fun learnMessage(e: Throwable): UiText {
    val raw = (e.message ?: "").lowercase()
    return when {
        "natives only" in raw -> Res.string.err_natives_only.ui()
        "not partners" in raw -> Res.string.err_not_partners.ui()
        "nothing changed" in raw -> Res.string.err_nothing_changed.ui()
        "could not find the function" in raw || "pgrst202" in raw -> Res.string.err_learn_migration.ui()
        else -> friendlyMessage(e)
    }
}

@Serializable
internal data class NoteRow(
    val id: String,
    val language: String,
    val topic: String? = null,
    val level: String,
    val title: String,
    val summary: String? = null,
    @SerialName("read_minutes") val readMinutes: Int = 3,
    val author: String? = null,
    val reviewers: Int = 0,
    val contributors: Int = 0,
    val likes: Int = 0,
    val read: Boolean = false,
) {
    fun toSummary() =
        NoteSummary(
            id,
            language,
            NoteTopic.of(topic),
            level,
            title,
            summary,
            readMinutes,
            author,
            reviewers,
            contributors,
            likes,
            read,
        )
}

@Serializable
private data class ProposalRow(
    val id: String,
    @SerialName("note_title") val noteTitle: String,
    val author: String,
    val changes: List<String> = emptyList(),
    val explanation: String? = null,
    val blocks: JsonElement? = null,
    val approvals: Int = 0,
)

@Serializable
private data class PartnerMissionRow(
    @SerialName("attempt_id") val attemptId: String,
    val learner: String,
    val title: String,
    val expressions: JsonElement? = null,
    val found: List<Int> = emptyList(),
)

@Serializable
private data class NotebookRow(
    val id: String,
    val language: String,
    val term: String,
    val meaning: String? = null,
    val example: String? = null,
    val source: String? = null,
    @SerialName("source_name") val sourceName: String? = null,
    @SerialName("due_at") val dueAt: String,
    val box: Int = 0,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
private data class CorrectionRow(
    val id: String,
    val original: String,
    val corrected: String,
    val note: String? = null,
    val author: String,
    val language: String,
)
