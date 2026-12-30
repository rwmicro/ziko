package app.kiko.calls

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Le minuteur moitié-moitié : la durée réservée divisée par deux, la même sur les deux téléphones.
 * Le serveur donne le point de départ (call_plan) ; « +2 min » et « Passer maintenant »
 * passent ensuite par LiveKit, et la version la plus récente gagne.
 */
@Serializable
data class HalfPlan(
    val first: String,
    val second: String,
    /** Début de l'appel (décroché), en ms depuis 1970. */
    val startedAt: Long,
    /** Début de la seconde moitié. */
    val switchAt: Long,
    /** Fin du temps réservé. */
    val endAt: Long,
    val version: Int = 0,
    /** Qui a fait le dernier changement : départage deux changements simultanés. */
    val by: String = "",
) {
    /** La langue d'un mot noté à l'instant [now] : celle du moment ; dans ma langue, on note un mot de l'autre. */
    fun noteLanguage(now: Long, native: String?): String =
        languageAt(now).takeIf { it != native } ?: if (first != native) first else second

    fun inSecondHalf(now: Long): Boolean = now >= switchAt

    fun languageAt(now: Long): String = if (inSecondHalf(now)) second else first

    /** Temps restant dans la moitié en cours (0 une fois le temps réservé écoulé). */
    fun leftMillis(now: Long): Long = ((if (inSecondHalf(now)) endAt else switchAt) - now).coerceAtLeast(0)

    fun isOver(now: Long): Boolean = now >= endAt

    /** 0 pour la première moitié, 1 pour la seconde. */
    fun halfIndex(now: Long): Int = if (inSecondHalf(now)) 1 else 0

    /** « +2 min » : la moitié en cours dure deux minutes de plus ; la suivante garde sa durée. */
    fun plusTwoMinutes(now: Long, me: String): HalfPlan =
        if (inSecondHalf(now)) {
            copy(endAt = maxOf(endAt, now) + EXTRA_MS, version = version + 1, by = me)
        } else {
            copy(switchAt = switchAt + EXTRA_MS, endAt = endAt + EXTRA_MS, version = version + 1, by = me)
        }

    /** « Passer maintenant » : la seconde moitié commence tout de suite, avec sa durée entière. */
    fun skipNow(now: Long, me: String): HalfPlan =
        if (inSecondHalf(now)) {
            copy(endAt = minOf(endAt, now), version = version + 1, by = me)
        } else {
            copy(switchAt = now, endAt = now + (endAt - switchAt), version = version + 1, by = me)
        }

    fun isNewerThan(other: HalfPlan?): Boolean =
        other == null || version > other.version || (version == other.version && by > other.by)

    /** Secondes passées dans chaque langue d'après le minuteur (sans sous-titres). */
    fun timerSeconds(now: Long): Map<String, Int> {
        val firstMs = (minOf(now, switchAt) - startedAt).coerceAtLeast(0)
        val secondMs = (now - switchAt).coerceAtLeast(0)
        return buildMap {
            put(first, (firstMs / 1000).toInt())
            put(second, ((secondMs / 1000).toInt()) + (get(second) ?: 0))
        }.filterValues { it > 0 }
    }

    companion object {
        const val EXTRA_MS = 2 * 60_000L

        fun of(first: String, second: String, startedAt: Long, minutes: Int): HalfPlan {
            val half = minutes.coerceIn(2, 240) * 60_000L / 2
            return HalfPlan(first, second, startedAt, startedAt + half, startedAt + 2 * half)
        }
    }
}

/** Ce qui passe entre les deux téléphones pour le minuteur. */
interface CallPlanChannel {
    fun sendPlan(payload: ByteArray)
    fun setPlanListener(listener: ((payload: ByteArray) -> Unit)?)
}

/** Le minuteur partagé : un changement local part chez l'autre, un changement reçu plus récent s'applique. */
class HalfSync(private val channel: CallPlanChannel?, private val me: String) {
    private val current = MutableStateFlow<HalfPlan?>(null)
    val plan: StateFlow<HalfPlan?> = current

    fun start() {
        channel?.setPlanListener { bytes ->
            val incoming = runCatching { json.decodeFromString(HalfPlan.serializer(), bytes.decodeToString()) }
                .getOrNull() ?: return@setPlanListener
            val mine = current.value
            when {
                incoming.isNewerThan(mine) -> current.value = incoming
                // L'autre a manqué un changement (reconnexion) : on lui renvoie le nôtre.
                mine != null && mine.isNewerThan(incoming) && mine.version > 0 -> send(mine)
            }
        }
    }

    /** Le plan du serveur : seulement s'il n'y a encore rien (un changement reçu passe devant). */
    fun base(plan: HalfPlan) {
        if (current.value == null) current.value = plan
    }

    fun change(update: (HalfPlan) -> HalfPlan) {
        val next = current.value?.let(update) ?: return
        current.value = next
        send(next)
    }

    fun stop() {
        channel?.setPlanListener(null)
    }

    private fun send(plan: HalfPlan) {
        runCatching { channel?.sendPlan(json.encodeToString(HalfPlan.serializer(), plan).encodeToByteArray()) }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
