package app.kiko.learn

import app.kiko.data.DuoStreak
import app.kiko.data.DuoView
import app.kiko.data.KeptReview
import app.kiko.data.NotebookEntry
import app.kiko.data.PathView
import app.kiko.data.StepStatus
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Une étape de la journée. L'ordre est celui qui aide à retenir : retrouver ce qu'on a déjà vu, apprendre
 * une chose nouvelle, puis s'en servir avec quelqu'un.
 */
internal sealed interface DayStep {
    val done: Boolean

    /** Les cartes à revoir. [next] : quand revient la prochaine, si on le sait. */
    data class Review(val words: Int, val messages: Int, val next: Instant?) : DayStep {
        val due: Int get() = words + messages
        override val done: Boolean get() = due == 0
    }

    /** Le parcours ; [done] dès qu'une étape a été faite aujourd'hui. */
    data class Advance(val path: PathView, override val done: Boolean) : DayStep

    /** Écrire au partenaire de la série. [word] : un mot en cours, à placer dans le message. */
    data class Write(val partner: DuoStreak, val word: String?) : DayStep {
        override val done: Boolean get() = partner.meToday
    }

    /** Personne à qui écrire. */
    data object FindPartner : DayStep {
        override val done: Boolean get() = false
    }

    /** Carnet vide. Il se remplit en lisant et en parlant : l'étape vient donc après. */
    data object FirstWord : DayStep {
        override val done: Boolean get() = false
    }
}

/** Ce que la journée regarde ; null : pas encore reçu, ou le serveur n'a pas répondu. */
internal class DayFacts(
    val words: List<NotebookEntry>?,
    val kept: List<KeptReview>?,
    /** Un parcours par langue apprise, celle du profil d'abord. */
    val paths: List<PathView>,
    val duo: DuoView?,
    /** Les langues que j'apprends. */
    val languages: List<String>,
    /** Faux avant la première discussion : le parcours et la série à deux attendent. */
    val unlocked: Boolean,
)

/** Les étapes du jour, dans l'ordre. Ce qui manque est laissé de côté plutôt qu'inventé. */
internal fun dayPlan(facts: DayFacts, now: Instant, zone: TimeZone): List<DayStep> {
    val today = now.toLocalDateTime(zone).date
    return listOfNotNull(
        reviewStep(facts.words.orEmpty(), facts.kept.orEmpty()),
        advanceStep(facts, today, zone),
        talkStep(facts, today),
        DayStep.FirstWord.takeIf { facts.words?.isEmpty() == true && facts.kept?.isEmpty() == true },
    )
}

private fun reviewStep(words: List<NotebookEntry>, kept: List<KeptReview>): DayStep.Review? =
    if (words.isEmpty() && kept.isEmpty()) {
        null
    } else {
        DayStep.Review(
            words = words.count { it.due },
            messages = kept.count { it.due },
            next = words.filterNot { it.due }.mapNotNull { it.dueAt }.minOrNull(),
        )
    }

/** Une étape faite aujourd'hui suffit, dans n'importe quelle langue ; sinon, le premier parcours à continuer. */
private fun advanceStep(facts: DayFacts, today: LocalDate, zone: TimeZone): DayStep.Advance? {
    val paths = facts.paths.filter { facts.unlocked && it.total > 0 }
    val moved = paths.firstOrNull { it.movedOn(today, zone) }
    val path = moved ?: paths.firstOrNull { it.current != null } ?: paths.firstOrNull()
    return path?.let { DayStep.Advance(it, done = moved != null || it.current == null) }
}

private fun PathView.movedOn(day: LocalDate, zone: TimeZone): Boolean =
    steps.any { it.status == StepStatus.Done && it.updatedAt?.toLocalDateTime(zone)?.date == day }

private fun talkStep(facts: DayFacts, today: LocalDate): DayStep? {
    val partner = facts.duo?.main
    // Avec plusieurs langues, on ne sait pas laquelle ce partenaire parle : pas de mot proposé.
    val word = facts.languages.singleOrNull()?.let { wordToUse(facts.words, it, today) }
    return when {
        partner != null -> DayStep.Write(partner, word)
        // La réponse est là, et il n'y a personne : la discussion a pu être supprimée depuis.
        !facts.unlocked || facts.duo != null -> DayStep.FindPartner
        else -> null
    }
}

/**
 * Un mot en cours, à placer dans le message du jour : s'en servir le fixe mieux que le relire. Un autre
 * chaque jour. Pas un mot à revoir : le montrer donnerait la réponse de la révision.
 */
internal fun wordToUse(words: List<NotebookEntry>?, language: String, today: LocalDate): String? {
    val candidates =
        words.orEmpty()
            .filter { it.language == language && it.stage == WordStage.Learning && !it.due && it.term.isShort() }
            .sortedBy { it.id }
    return if (candidates.isEmpty()) null else candidates[today.toEpochDays().mod(candidates.size)].term
}

/** Un mot ou une petite expression ; une phrase corrigée ne se replace pas telle quelle. */
private fun String.isShort(): Boolean = length <= SHORT_TERM && count { it == ' ' } < SHORT_WORDS

private const val SHORT_TERM = 28
private const val SHORT_WORDS = 3
