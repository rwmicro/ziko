@file:OptIn(ExperimentalTime::class)

package app.kiko.data

import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.delay

/**
 * Les salons de la démo, en mémoire (maquette design/explorations/salons.html) : Ayu anime un cours,
 * Putri un salon culture, Maya un café des débutants ; deux salons sont prévus. Lever la main
 * fait venir l'invitation d'Ayu quelques secondes plus tard ; de nouveaux mots s'épinglent.
 */
@Suppress("TooManyFunctions")
class DemoSalonService(private val clock: Clock = Clock.System) : SalonService {
    private val salons = demoSalons(clock.now()).toMutableList()
    private val rooms = mutableMapOf<String, DemoRoom>()
    private var nextPin = 100L
    private val following = mutableSetOf<String>()

    override suspend fun list(): List<SalonSummary> {
        delay(Latency)
        return salons.filter { !it.ended }.map { it.summary(listeners(it)) }
            .sortedWith(
                compareByDescending<SalonSummary> { it.live }
                    .thenByDescending { it.listeners }
                    .thenBy { it.startsAt },
            )
    }

    override suspend fun poll(salonId: String): SalonRoom {
        delay(Latency)
        val s = salon(salonId)
        val r = room(s)
        r.tick(clock.now())
        return r.view(s)
    }

    override suspend fun recap(salonId: String): SalonRecap {
        delay(Latency)
        val s = salon(salonId)
        val r = room(s)
        return SalonRecap(
            s.id, s.title, s.kind, s.host, r.listened, r.onStage, s.host.id in following,
            salons.filter { it.host.id == s.host.id && it.id != s.id }
                .filter { !it.live && !it.ended }
                .minOfOrNull { it.startsAt },
            r.pins.sortedBy { it.id },
        )
    }

    override suspend fun open(salon: NewSalon): String {
        delay(Latency)
        val id = "demo-mine-${salons.size}"
        val now = clock.now()
        salons += DemoSalon(
            id, salon.kind, salon.title.trim(), salon.language, salon.level, salon.captions,
            salon.startsAt ?: now, salon.startsAt == null, Me, baseListeners = 0, mine = true,
        )
        if (salon.startsAt == null) room(salons.last()).enter(SalonRole.Host, now)
        return id
    }

    override suspend fun start(salonId: String) {
        val s = salon(salonId)
        s.live = true
        room(s).enter(SalonRole.Host, clock.now())
    }

    override suspend fun end(salonId: String) {
        salon(salonId).ended = true
    }

    override suspend fun join(salonId: String): SalonRole {
        delay(Latency)
        val s = salon(salonId)
        if (s.ended || !s.live) throw SalonException(explainSalon("salon_over"))
        val role = if (s.mine) SalonRole.Host else SalonRole.Listener
        room(s).enter(role, clock.now())
        return role
    }

    override suspend fun leave(salonId: String) {
        val s = salon(salonId)
        room(s).present = false
        if (s.mine) s.ended = true
    }

    override suspend fun raiseHand(salonId: String, up: Boolean) {
        room(salon(salonId)).handAt = if (up) clock.now() else null
    }

    override suspend fun invite(salonId: String, userId: String) {
        room(salon(salonId)).guestOnStage(userId)
    }

    override suspend fun answerInvite(salonId: String, accept: Boolean): SalonRole {
        val r = room(salon(salonId))
        r.invited = false
        r.handAt = null
        if (accept) r.role = SalonRole.Speaker
        return r.role
    }

    override suspend fun leaveStage(salonId: String, userId: String?) {
        val r = room(salon(salonId))
        if (userId == null || userId == Me.id) r.role = SalonRole.Listener else r.guestOffStage(userId)
    }

    override suspend fun remove(salonId: String, userId: String) {
        room(salon(salonId)).guests.removeAll { it.id == userId }
    }

    override suspend fun pin(salonId: String, term: String, meaning: String?) {
        room(salon(salonId)).pins.add(0, SalonPin(nextPin++, term.trim(), meaning?.trim()?.ifBlank { null }))
    }

    override suspend fun remind(salonId: String, on: Boolean) {
        salon(salonId).reminded = on
    }

    override suspend fun follow(hostId: String, on: Boolean) {
        if (on) following += hostId else following -= hostId
    }

    /** La démo ne publie rien : la note partirait en relecture chez deux natifs. */
    override suspend fun proposeNote(salonId: String, title: String, blocks: List<NoteBlock>, writtenIn: String) {
        delay(300)
    }

    /** La démo n'a pas de serveur LiveKit : l'adresse dit à DemoSalonMedia quoi jouer. */
    override suspend fun access(salonId: String): SalonAccess {
        val s = salon(salonId)
        val stage = room(s).stageIds(s).joinToString(",")
        return SalonAccess("demo://${s.language}", stage, canPublish = room(s).role.onStage)
    }

    override suspend fun sync(salonId: String, userId: String) = Unit

    private fun salon(id: String) =
        salons.firstOrNull { it.id == id } ?: throw SalonException(explainSalon("salon_unavailable"))

    private fun room(s: DemoSalon) = rooms.getOrPut(s.id) { DemoRoom(s.cast, s.startPins) }

    private fun listeners(s: DemoSalon) = s.baseListeners + (rooms[s.id]?.let { if (it.present) 1 else 0 } ?: 0) +
        (rooms[s.id]?.joinedGuests ?: 0)

    companion object {
        val Latency = 120.milliseconds
        val Me = SalonFace("demo-me", "Martin")
    }
}

@Suppress("LongParameterList") // un salon de démo s'écrit en une ligne de données
private class DemoSalon(
    val id: String,
    val kind: SalonKind,
    val title: String,
    val language: String,
    val level: String?,
    val captions: Boolean,
    val startsAt: Instant,
    var live: Boolean,
    val host: SalonFace,
    val baseListeners: Int,
    val cast: List<SalonMember> = emptyList(),
    val startPins: List<SalonPin> = emptyList(),
    var reminded: Boolean = false,
    val mine: Boolean = false,
) {
    var ended = false

    fun summary(listeners: Int) = SalonSummary(
        id, kind, title, language, level, captions, startsAt, live, host, listeners,
        cast.filter { it.role.onStage }.take(3).map { SalonFace(it.id, it.name) }.ifEmpty { listOf(host) },
        reminded, mine,
    )
}

/** Ce qui bouge dans une salle de démo : la personne connectée, ses invitations, les épingles. */
private class DemoRoom(cast: List<SalonMember>, startPins: List<SalonPin>) {
    val guests = cast.toMutableList()
    val pins = startPins.toMutableList()
    var role = SalonRole.Listener
    var present = false
    var handAt: Instant? = null
    var invited = false
    var listened = 0
    var onStage = 0
    var joinedGuests = 0
    private var lastTick: Instant? = null
    private var enteredAt: Instant? = null
    private val later = DemoLaterPins.toMutableList()

    fun enter(asRole: SalonRole, now: Instant) {
        role = asRole
        present = true
        handAt = null
        invited = false
        enteredAt = now
        lastTick = now
    }

    fun tick(now: Instant) {
        val last = lastTick ?: now
        val secs = (now - last).inWholeSeconds.toInt().coerceIn(0, 60)
        if (present) {
            listened += secs
            if (role.onStage) onStage += secs
        }
        lastTick = now
        val hand = handAt
        // L'animatrice voit la main levée et invite au bout de 4 secondes.
        val waiting = role == SalonRole.Listener && !invited
        if (waiting && hand != null && now - hand > 4.seconds) invited = true
        val since = enteredAt?.let { now - it } ?: return
        if (role != SalonRole.Host && later.isNotEmpty() && since > later.first().first) {
            pins.add(0, later.removeAt(0).second)
        }
        // Dans son propre salon, la salle se remplit peu à peu et quelqu'un lève la main.
        if (role == SalonRole.Host) joinedGuests = (since.inWholeSeconds / 5).toInt().coerceAtMost(DemoAudience.size)
    }

    fun view(s: DemoSalon): SalonRoom {
        val me = SalonMember(
            DemoSalonService.Me.id, DemoSalonService.Me.name, null, "Lyon", role, handAt != null, invited,
        )
        // Les personnes déjà invitées sur scène sont dans [guests] : on ne les compte pas deux fois.
        val audience = if (role == SalonRole.Host) {
            DemoAudience.take(joinedGuests).filter { a -> guests.none { it.id == a.id } }
        } else {
            emptyList()
        }
        val all = (guests + audience + listOfNotNull(me.takeIf { present }))
            .sortedWith(
                compareByDescending<SalonMember> { it.role == SalonRole.Host }.thenByDescending { it.role.onStage },
            )
        return SalonRoom(
            SalonInfo(
                s.id, s.kind, s.title, s.language, s.level, s.captions, s.host.id, s.startsAt,
                endedAt = if (s.ended) lastTick ?: s.startsAt else null,
            ),
            DemoSalonService.Me.id, role, handAt != null, invited, removed = false,
            members = all, listeners = s.baseListeners + all.count { !it.role.onStage }, pins = pins.toList(),
        )
    }

    fun stageIds(s: DemoSalon): List<String> = view(s).stage.map { it.id }

    fun guestOnStage(id: String) {
        val i = guests.indexOfFirst { it.id == id }
        if (i >= 0) guests[i] = guests[i].copy(role = SalonRole.Speaker, handRaised = false)
        val a = DemoAudience.indexOfFirst { it.id == id }
        if (a >= 0 && i < 0) guests += DemoAudience[a].copy(role = SalonRole.Speaker, handRaised = false)
    }

    fun guestOffStage(id: String) {
        val i = guests.indexOfFirst { it.id == id }
        if (i >= 0) guests[i] = guests[i].copy(role = SalonRole.Listener)
    }
}

private fun member(
    id: String,
    name: String,
    city: String,
    role: SalonRole = SalonRole.Listener,
    hand: Boolean = false,
) =
    SalonMember(id, name, null, city, role, hand, invited = false)

/** Les personnes qui arrivent dans le salon qu'on anime soi-même (la deuxième lève la main). */
private val DemoAudience = listOf(
    member("demo-nadia", "Nadia", "Amsterdam"),
    member("demo-kevin", "Kevin", "Singapour", hand = true),
    member("demo-sari", "Sari", "Yogyakarta"),
    member("demo-dewi", "Dewi", "Bandung"),
    member("demo-yosef", "Yosef", "Jayapura"),
)

/** De nouveaux mots qu'Ayu épingle pendant qu'on écoute. */
private val DemoLaterPins = listOf(
    20.seconds to SalonPin(2, "santai aja", "détends-toi"),
    45.seconds to SalonPin(3, "mager", "la flemme de bouger"),
)

private fun demoSalons(now: Instant): List<DemoSalon> = listOf(
    DemoSalon(
        "demo-gaul", SalonKind.Lesson, "Bahasa gaul : parler comme à Jakarta", "id", "B1", true,
        now - 24.minutes, live = true, SalonFace("demo-ayu", "Ayu"), baseListeners = 33,
        cast = listOf(
            member("demo-ayu", "Ayu", "Bandung", SalonRole.Host),
            member("demo-budi", "Budi", "Jakarta", SalonRole.Speaker),
            member("demo-nadia", "Nadia", "Amsterdam", SalonRole.Speaker),
            member("demo-lea", "Léa", "Nantes", SalonRole.Speaker),
            member("demo-rizky", "Rizky", "Denpasar", SalonRole.Speaker),
            member("demo-sari", "Sari", "Yogyakarta"),
            member("demo-maya", "Maya", "Montréal"),
            member("demo-dewi", "Dewi", "Bandung"),
            member("demo-kevin", "Kevin", "Singapour"),
        ),
        startPins = listOf(SalonPin(1, "gue / lo", "je / tu, en familier à Jakarta")),
    ),
    DemoSalon(
        "demo-imlek", SalonKind.Culture, "Le Nouvel An chinois à Medan", "fr", null, true,
        now - 10.minutes, live = true, SalonFace("demo-putri", "Putri"), baseListeners = 19,
        cast = listOf(
            member("demo-putri", "Putri", "Medan", SalonRole.Host),
            member("demo-rizky", "Rizky", "Denpasar", SalonRole.Speaker),
        ),
    ),
    DemoSalon(
        "demo-cafe", SalonKind.Conversation, "Café des débutants : se présenter sans stress", "id", "A1", true,
        now - 5.minutes, live = true, SalonFace("demo-maya", "Maya"), baseListeners = 10,
        cast = listOf(
            member("demo-maya", "Maya", "Montréal", SalonRole.Host),
            member("demo-sari", "Sari", "Yogyakarta", SalonRole.Speaker),
        ),
    ),
    DemoSalon(
        "demo-rendang", SalonKind.Lesson, "Cuisiner un rendang, mot à mot", "id", "A2", true,
        now + 1.days, live = false, SalonFace("demo-rizky", "Rizky"), baseListeners = 0, reminded = true,
    ),
    DemoSalon(
        "demo-fromages", SalonKind.Culture, "Les fromages, région par région", "fr", "B2", true,
        now + 2.days + 2.hours, live = false, SalonFace("demo-lea", "Léa"), baseListeners = 0,
    ),
)
