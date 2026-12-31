package app.kiko.learn

import androidx.compose.runtime.Composable
import app.kiko.data.NotebookEntry
import app.kiko.resources.Res
import app.kiko.resources.back_in_days
import app.kiko.resources.back_later_today
import app.kiko.resources.back_soon
import app.kiko.resources.back_tomorrow
import app.kiko.resources.word_learning
import app.kiko.resources.word_mastered
import app.kiko.resources.word_new
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Les trois marches d'un mot, de la première à la dernière. */
internal enum class WordStage { New, Learning, Known }

internal val NotebookEntry.stage: WordStage
    get() =
        when {
            mastered -> WordStage.Known
            box > 0 -> WordStage.Learning
            else -> WordStage.New
        }

@Composable
internal fun WordStage.label(): String =
    stringResource(
        when (this) {
            WordStage.New -> Res.string.word_new
            WordStage.Learning -> Res.string.word_learning
            WordStage.Known -> Res.string.word_mastered
        },
    )

/**
 * Dans combien de jours revient un mot de la boîte [box] si on le sait : 2, 4, 8, 16, puis 32. La règle est
 * celle de `review_word` sur le serveur ; oublié, il revient dans [MISSED_BACK_MINUTES] minutes.
 */
internal fun daysIfKnown(box: Int): Int = 2 shl box.coerceIn(0, LAST_BOX - 1)

internal const val MISSED_BACK_MINUTES = 10
private const val LAST_BOX = 5

/** Ce que devient un mot après une réponse, comme `review_word` sur le serveur. */
internal fun NotebookEntry.answered(known: Boolean, now: Instant): NotebookEntry =
    copy(
        box = if (known) (box + 1).coerceAtMost(LAST_BOX) else 0,
        due = false,
        dueAt = now + if (known) daysIfKnown(box).days else MISSED_BACK_MINUTES.minutes,
    )

/** Quand revient une carte, comme on le dirait. */
internal sealed interface Comeback {
    data object Now : Comeback

    /** Dans moins d'une heure. */
    data object Soon : Comeback

    data object LaterToday : Comeback

    data object Tomorrow : Comeback

    data class InDays(val days: Int) : Comeback
}

internal fun comeback(at: Instant, now: Instant, zone: TimeZone): Comeback {
    val days = now.toLocalDateTime(zone).date.daysUntil(at.toLocalDateTime(zone).date)
    return when {
        at <= now -> Comeback.Now
        at - now < 1.hours -> Comeback.Soon
        days == 0 -> Comeback.LaterToday
        days == 1 -> Comeback.Tomorrow
        else -> Comeback.InDays(days)
    }
}

/** « demain », « dans 4 jours » : la fin d'une phrase comme « Revient… » ; null si c'est maintenant. */
@Composable
internal fun Comeback.label(): String? =
    when (this) {
        Comeback.Now -> null
        Comeback.Soon -> stringResource(Res.string.back_soon)
        Comeback.LaterToday -> stringResource(Res.string.back_later_today)
        Comeback.Tomorrow -> stringResource(Res.string.back_tomorrow)
        is Comeback.InDays -> pluralStringResource(Res.plurals.back_in_days, days, days)
    }

/** Ce qu'on regarde dans « Tes mots » : tout, ce qui est à revoir, ou une seule marche. */
internal enum class WordFilter(val stage: WordStage?) {
    All(null),
    Due(null),
    New(WordStage.New),
    Learning(WordStage.Learning),
    Known(WordStage.Known),
    ;

    fun keeps(word: NotebookEntry): Boolean =
        when (this) {
            All -> true
            Due -> word.due
            else -> word.stage == stage
        }

    companion object {
        fun of(stage: WordStage?): WordFilter = entries.firstOrNull { it.stage == stage && stage != null } ?: All
    }
}

/** Les mots de [filter] qui contiennent [query], dans le mot ou dans son sens ; les plus récents d'abord. */
internal fun searchWords(words: List<NotebookEntry>, filter: WordFilter, query: String): List<NotebookEntry> {
    val asked = query.trim().plain()
    return words
        .filter { filter.keeps(it) && (asked in it.term.plain() || asked in it.meaning.orEmpty().plain()) }
        .newestFirst()
}

internal fun List<NotebookEntry>.newestFirst(): List<NotebookEntry> =
    sortedByDescending { it.addedAt?.toEpochMilliseconds() ?: 0L }

/** Sans majuscules ni accents : « epice » trouve « épicé ». */
private fun String.plain(): String = lowercase().map { PLAIN_LETTERS[it] ?: it }.joinToString("")

private val PLAIN_LETTERS: Map<Char, Char> =
    listOf("àâä" to 'a', "éèêë" to 'e', "îï" to 'i', "ôö" to 'o', "ùûü" to 'u', "ç" to 'c')
        .flatMap { (accented, plain) -> accented.map { it to plain } }
        .toMap()
