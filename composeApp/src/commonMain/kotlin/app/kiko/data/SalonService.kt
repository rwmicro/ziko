@file:OptIn(ExperimentalTime::class)

package app.kiko.data

import androidx.compose.runtime.Immutable
import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.salon_err_already_live
import app.kiko.resources.salon_err_full
import app.kiko.resources.salon_err_generic
import app.kiko.resources.salon_err_invalid
import app.kiko.resources.salon_err_invite_expired
import app.kiko.resources.salon_err_not_configured
import app.kiko.resources.salon_err_not_started
import app.kiko.resources.salon_err_over
import app.kiko.resources.salon_err_plus
import app.kiko.resources.salon_err_removed
import app.kiko.resources.salon_err_stage_full
import app.kiko.resources.salon_err_too_early
import app.kiko.resources.salon_err_too_many
import app.kiko.resources.salon_note_err_exists
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import io.ktor.client.statement.bodyAsText
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Les trois sortes de salons de la maquette : on apprend, on raconte, on pratique. */
enum class SalonKind(val wire: String) {
    Lesson("lesson"),
    Culture("culture"),
    Conversation("conversation"),
    ;

    companion object {
        fun of(wire: String?): SalonKind = entries.firstOrNull { it.wire == wire } ?: Conversation
    }
}

enum class SalonRole(val wire: String) {
    Host("host"),
    Speaker("speaker"),
    Listener("listener"),
    ;

    val onStage: Boolean get() = this != Listener

    companion object {
        fun of(wire: String?): SalonRole = entries.firstOrNull { it.wire == wire } ?: Listener
    }
}

@Immutable
data class SalonFace(val id: String, val name: String, val avatarPath: String? = null)

/** Un salon de la liste : en direct, ou prévu dans les 14 jours. */
@Immutable
data class SalonSummary(
    val id: String,
    val kind: SalonKind,
    val title: String,
    val language: String,
    val level: String?,
    val captions: Boolean,
    val startsAt: Instant,
    val live: Boolean,
    val host: SalonFace,
    val listeners: Int,
    /** Jusqu'à trois personnes sur scène, l'animateur d'abord. */
    val faces: List<SalonFace>,
    val reminded: Boolean,
    val mine: Boolean,
)

@Immutable
data class SalonMember(
    val id: String,
    val name: String,
    val avatarPath: String?,
    val city: String?,
    val role: SalonRole,
    val handRaised: Boolean,
    val invited: Boolean,
)

@Immutable
data class SalonPin(val id: Long, val term: String, val meaning: String?)

@Immutable
data class SalonInfo(
    val id: String,
    val kind: SalonKind,
    val title: String,
    val language: String,
    val level: String?,
    val captions: Boolean,
    val hostId: String,
    val startedAt: Instant?,
    val endedAt: Instant?,
)

/** La salle telle que la voit la personne connectée, relue toutes les 2 à 3 secondes. */
@Immutable
data class SalonRoom(
    val info: SalonInfo,
    /** L'identifiant du compte connecté (pour se reconnaître sur scène). */
    val myId: String?,
    val myRole: SalonRole,
    val handRaised: Boolean,
    val invited: Boolean,
    val removed: Boolean,
    val members: List<SalonMember>,
    val listeners: Int,
    /** Le plus récent d'abord. */
    val pins: List<SalonPin>,
) {
    val stage: List<SalonMember> get() = members.filter { it.role.onStage }
    val audience: List<SalonMember> get() = members.filter { !it.role.onStage }
    val hands: List<SalonMember> get() = members.filter { it.handRaised && !it.role.onStage }
    val ended: Boolean get() = info.endedAt != null
    val stageFull: Boolean get() = stage.size + members.count { it.invited } >= STAGE_MAX

    companion object {
        /** Comme salon_stage_max côté serveur. */
        const val STAGE_MAX = 6
    }
}

data class SalonRecap(
    val id: String,
    val title: String,
    val kind: SalonKind,
    val host: SalonFace,
    val listenedSeconds: Int,
    val stageSeconds: Int,
    val following: Boolean,
    val nextStartsAt: Instant?,
    val pins: List<SalonPin>,
)

data class SalonAccess(val url: String, val token: String, val canPublish: Boolean)

/** Un salon à ouvrir : [startsAt] null, tout de suite. */
data class NewSalon(
    val kind: SalonKind,
    val title: String,
    val language: String,
    val level: String?,
    val startsAt: Instant?,
    val captions: Boolean,
)

/** Un refus du serveur, en mots simples, prêt à afficher. */
class SalonException(text: UiText, cause: Throwable? = null) : AccountException(text, cause)

/** Le côté serveur des salons (supabase/migrations/20261212000000_salons.sql, fonction salon-token). */
@Suppress("TooManyFunctions") // une fonction par geste du salon, comme côté serveur
interface SalonService {
    suspend fun list(): List<SalonSummary>
    suspend fun poll(salonId: String): SalonRoom
    suspend fun recap(salonId: String): SalonRecap
    suspend fun open(salon: NewSalon): String
    suspend fun start(salonId: String)
    suspend fun end(salonId: String)
    suspend fun join(salonId: String): SalonRole
    suspend fun leave(salonId: String)
    suspend fun raiseHand(salonId: String, up: Boolean)
    suspend fun invite(salonId: String, userId: String)
    suspend fun answerInvite(salonId: String, accept: Boolean): SalonRole
    /** Redescendre de la scène : soi-même ([userId] null) ou quelqu'un, pour l'animateur. */
    suspend fun leaveStage(salonId: String, userId: String? = null)
    suspend fun remove(salonId: String, userId: String)
    suspend fun pin(salonId: String, term: String, meaning: String?)
    suspend fun remind(salonId: String, on: Boolean)
    suspend fun follow(hostId: String, on: Boolean)
    /** De quoi entrer dans la salle LiveKit (micro seulement sur scène). */
    suspend fun access(salonId: String): SalonAccess
    /** Fait appliquer par LiveKit le rôle enregistré pour [userId] (micro donné, repris, retrait). */
    suspend fun sync(salonId: String, userId: String)
    /** Un salon fini devient une note, relue par deux natifs avant d'être publiée (propose_salon_note). */
    suspend fun proposeNote(salonId: String, title: String, blocks: List<NoteBlock>, writtenIn: String)
}

@Suppress("TooManyFunctions")
class SupabaseSalonService(private val client: SupabaseClient) : SalonService {
    override suspend fun list(): List<SalonSummary> = guard {
        client.postgrest.rpc("salons_list").decodeList<SummaryRow>().map { it.toSummary() }
    }

    override suspend fun poll(salonId: String): SalonRoom = guard {
        val raw = client.postgrest.rpc("salon_poll", salon(salonId)).data
        json.decodeFromString(RoomRow.serializer(), raw).toRoom()
    }

    override suspend fun recap(salonId: String): SalonRecap = guard {
        val raw = client.postgrest.rpc("salon_recap", salon(salonId)).data
        json.decodeFromString(RecapRow.serializer(), raw).toRecap()
    }

    override suspend fun open(salon: NewSalon): String = guard {
        val args = buildJsonObject {
            put("p_kind", salon.kind.wire)
            put("p_title", salon.title.trim())
            put("p_language", salon.language)
            put("p_level", salon.level)
            put("p_starts_at", salon.startsAt?.toString())
            put("p_captions", salon.captions)
        }
        client.postgrest.rpc("open_salon", args).data.trim().trim('"')
    }

    override suspend fun start(salonId: String) = call("start_salon", salon(salonId))

    override suspend fun end(salonId: String) = call("end_salon", salon(salonId))

    override suspend fun join(salonId: String): SalonRole = guard {
        SalonRole.of(client.postgrest.rpc("join_salon", salon(salonId)).data.trim().trim('"'))
    }

    override suspend fun leave(salonId: String) = call("leave_salon", salon(salonId))

    override suspend fun raiseHand(salonId: String, up: Boolean) =
        call("raise_hand", salon(salonId) { put("p_up", up) })

    override suspend fun invite(salonId: String, userId: String) =
        call("invite_to_stage", salon(salonId) { put("p_user", userId) })

    override suspend fun answerInvite(salonId: String, accept: Boolean): SalonRole = guard {
        val raw = client.postgrest.rpc("answer_stage_invite", salon(salonId) { put("p_accept", accept) }).data
        SalonRole.of(raw.trim().trim('"'))
    }

    override suspend fun leaveStage(salonId: String, userId: String?) =
        call("leave_stage", salon(salonId) { put("p_user", userId) })

    override suspend fun remove(salonId: String, userId: String) =
        call("remove_from_salon", salon(salonId) { put("p_user", userId) })

    override suspend fun pin(salonId: String, term: String, meaning: String?) =
        call("pin_salon_word", salon(salonId) {
            put("p_term", term.trim())
            put("p_meaning", meaning?.trim()?.ifBlank { null })
        })

    override suspend fun remind(salonId: String, on: Boolean) =
        call("set_salon_reminder", salon(salonId) { put("p_on", on) })

    override suspend fun follow(hostId: String, on: Boolean) =
        call("follow_salon_host", buildJsonObject {
            put("p_host", hostId)
            put("p_on", on)
        })

    override suspend fun access(salonId: String): SalonAccess = guard {
        val response = client.functions.invoke("salon-token", buildJsonObject { put("salon_id", salonId) })
        val body = json.decodeFromString(TokenRow.serializer(), response.bodyAsText())
        SalonAccess(
            body.url ?: throw SalonException(Res.string.salon_err_not_configured.ui()),
            body.token,
            body.canPublish,
        )
    }

    override suspend fun sync(salonId: String, userId: String) {
        guard {
            client.functions.invoke("salon-token", buildJsonObject {
                put("salon_id", salonId)
                put("sync", userId)
            })
        }
    }

    override suspend fun proposeNote(salonId: String, title: String, blocks: List<NoteBlock>, writtenIn: String) =
        call("propose_salon_note", salon(salonId) {
            put("p_title", title.trim())
            put("p_blocks", blocks.toJson())
            put("p_written_in", writtenIn)
        })

    private fun salon(id: String, more: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}): JsonObject =
        buildJsonObject {
            put("p_salon", id)
            more()
        }

    private suspend fun call(fn: String, args: JsonObject) {
        guard { client.postgrest.rpc(fn, args) }
    }

    @Suppress("TooGenericExceptionCaught") // toute erreur devient un message lisible
    private inline fun <T> guard(block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: SalonException) {
        throw e
    } catch (e: Exception) {
        throw SalonException(explainSalon(e.message.orEmpty()), e)
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** Les refus du serveur, en mots simples. */
internal fun explainSalon(raw: String): UiText {
    val known = listOf(
        "plus_required" to Res.string.salon_err_plus,
        "salon_already_live" to Res.string.salon_err_already_live,
        "too_many_salons" to Res.string.salon_err_too_many,
        "too_many_pins" to Res.string.salon_err_too_many,
        "salon_too_early" to Res.string.salon_err_too_early,
        "salon_invalid" to Res.string.salon_err_invalid,
        "salon_full" to Res.string.salon_err_full,
        "stage_full" to Res.string.salon_err_stage_full,
        "salon_removed" to Res.string.salon_err_removed,
        "salon_invite_expired" to Res.string.salon_err_invite_expired,
        "salon_not_started" to Res.string.salon_err_not_started,
        "salon_over" to Res.string.salon_err_over,
        "salon_unavailable" to Res.string.salon_err_over,
        "note_exists" to Res.string.salon_note_err_exists,
        "salon_not_ended" to Res.string.salon_err_not_started,
        "LiveKit" to Res.string.salon_err_not_configured,
        "503" to Res.string.salon_err_not_configured,
    )
    return (known.firstOrNull { it.first in raw }?.second ?: Res.string.salon_err_generic).ui()
}

@Serializable
private data class FaceRow(
    val id: String,
    val name: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
) {
    fun toFace() = SalonFace(id, name.orEmpty(), avatarPath)
}

@Serializable
private data class SummaryRow(
    val id: String,
    val kind: String,
    val title: String,
    val language: String,
    val level: String? = null,
    val captions: Boolean = true,
    @SerialName("starts_at") val startsAt: String,
    val live: Boolean,
    @SerialName("host_id") val hostId: String,
    @SerialName("host_name") val hostName: String? = null,
    @SerialName("host_avatar_path") val hostAvatarPath: String? = null,
    val listeners: Int = 0,
    val faces: List<FaceRow> = emptyList(),
    val reminded: Boolean = false,
    val mine: Boolean = false,
) {
    fun toSummary() = SalonSummary(
        id, SalonKind.of(kind), title, language, level, captions,
        parseTimestamp(startsAt) ?: Instant.DISTANT_PAST, live,
        SalonFace(hostId, hostName.orEmpty(), hostAvatarPath), listeners, faces.map { it.toFace() }, reminded, mine,
    )
}

@Serializable
private data class InfoRow(
    val id: String,
    val kind: String,
    val title: String,
    val language: String,
    val level: String? = null,
    val captions: Boolean = true,
    @SerialName("host_id") val hostId: String,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("ended_at") val endedAt: String? = null,
)

@Serializable
private data class MeRow(
    val id: String? = null,
    val role: String = "listener",
    @SerialName("hand_raised") val handRaised: Boolean = false,
    val invited: Boolean = false,
    val removed: Boolean = false,
)

@Serializable
private data class MemberRow(
    val id: String,
    val name: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val city: String? = null,
    val role: String = "listener",
    @SerialName("hand_raised_at") val handRaisedAt: String? = null,
    val invited: Boolean = false,
)

@Serializable
private data class PinRow(val id: Long, val term: String, val meaning: String? = null) {
    fun toPin() = SalonPin(id, term, meaning)
}

@Serializable
private data class RoomRow(
    val salon: InfoRow,
    val me: MeRow,
    val members: List<MemberRow> = emptyList(),
    val listeners: Int = 0,
    val pins: List<PinRow> = emptyList(),
) {
    fun toRoom() = SalonRoom(
        info = SalonInfo(
            salon.id, SalonKind.of(salon.kind), salon.title, salon.language, salon.level, salon.captions,
            salon.hostId, salon.startedAt?.let(::parseTimestamp), salon.endedAt?.let(::parseTimestamp),
        ),
        myId = me.id,
        myRole = SalonRole.of(me.role),
        handRaised = me.handRaised,
        invited = me.invited,
        removed = me.removed,
        members = members.map {
            SalonMember(
                it.id, it.name.orEmpty(), it.avatarPath, it.city, SalonRole.of(it.role),
                it.handRaisedAt != null, it.invited,
            )
        },
        listeners = listeners,
        pins = pins.map { it.toPin() },
    )
}

@Serializable
private data class RecapRow(
    val id: String,
    val title: String,
    val kind: String,
    @SerialName("host_id") val hostId: String,
    @SerialName("host_name") val hostName: String? = null,
    @SerialName("host_avatar_path") val hostAvatarPath: String? = null,
    @SerialName("listened_seconds") val listenedSeconds: Int = 0,
    @SerialName("stage_seconds") val stageSeconds: Int = 0,
    val following: Boolean = false,
    @SerialName("next_starts_at") val nextStartsAt: String? = null,
    val pins: List<PinRow> = emptyList(),
) {
    fun toRecap() = SalonRecap(
        id, title, SalonKind.of(kind), SalonFace(hostId, hostName.orEmpty(), hostAvatarPath),
        listenedSeconds, stageSeconds, following, nextStartsAt?.let(::parseTimestamp), pins.map { it.toPin() },
    )
}

@Serializable
private data class TokenRow(
    val url: String? = null,
    val token: String,
    @SerialName("can_publish") val canPublish: Boolean = false,
)
