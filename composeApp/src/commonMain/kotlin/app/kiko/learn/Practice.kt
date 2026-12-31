package app.kiko.learn

import app.kiko.data.NotebookEntry
import app.kiko.data.WordSource
import kotlin.random.Random

/** Les exercices du carnet : retrouver le mot d'après son sens, ou compléter son exemple. */
enum class DrillKind { FindWord, FillBlank }

/**
 * Une question : [prompt] (le sens, ou l'exemple avec un trou), quatre [choices] et l'indice de
 * la bonne réponse. [hint] : le sens, donné en plus pour un texte à trous.
 */
data class DrillQuestion(
    val entryId: String,
    val kind: DrillKind,
    val prompt: String,
    val hint: String?,
    val choices: List<String>,
    val answer: Int,
)

/** Le trou d'un texte à trous. */
const val BLANK = "_____"

/** Il faut au moins ce nombre de mots avec leur sens pour proposer des exercices. */
const val MIN_DRILL_WORDS = 4

private const val CHOICES = 4

/**
 * Les mots dont on peut faire une question : avec leur sens, une seule fois chacun. Pas les corrections :
 * leur « sens » est une explication, et leur exemple ma phrase fautive.
 */
internal fun drillWords(entries: List<NotebookEntry>): List<NotebookEntry> =
    entries.filter { !it.meaning.isNullOrBlank() && it.source != WordSource.Correction }
        .distinctBy { it.term.lowercase() }

/**
 * Une série d'exercices à partir de mes mots : ceux qui ont un sens, ceux à revoir d'abord.
 * Vide s'il y a moins de [MIN_DRILL_WORDS] mots utilisables.
 */
fun buildDrills(entries: List<NotebookEntry>, random: Random = Random.Default, count: Int = 10): List<DrillQuestion> {
    val usable = drillWords(entries)
    if (usable.size < MIN_DRILL_WORDS) return emptyList()
    val order = usable.filter { it.due }.shuffled(random) + usable.filterNot { it.due }.shuffled(random)
    return order.take(count).map { entry ->
        val others = usable.filter { it.id != entry.id }.shuffled(random).take(CHOICES - 1).map { it.term }
        val choices = (others + entry.term).shuffled(random)
        val blanked = entry.example?.let { blankOut(it, entry.term) }
        DrillQuestion(
            entryId = entry.id,
            kind = if (blanked != null) DrillKind.FillBlank else DrillKind.FindWord,
            prompt = blanked ?: entry.meaning.orEmpty(),
            hint = if (blanked != null) entry.meaning else null,
            choices = choices,
            answer = choices.indexOf(entry.term),
        )
    }
}

/** [example] avec la première occurrence de [term] remplacée par un trou ; null si absent. */
fun blankOut(example: String, term: String): String? {
    val at = if (term.isBlank()) -1 else example.indexOf(term, ignoreCase = true)
    return if (at < 0) null else example.substring(0, at) + BLANK + example.substring(at + term.length)
}

/**
 * Les mots d'un message qu'on peut toucher : lettres (accents compris), apostrophes et traits
 * d'union à l'intérieur d'un mot. Les nombres, émojis et la ponctuation sont laissés de côté.
 */
fun tappableWords(text: String): List<String> =
    WordPattern.findAll(text).map { it.value.trim('\'', '’', '-') }.filter { it.isNotEmpty() }.toList()

private val WordPattern = Regex("[\\p{L}][\\p{L}'’-]*")

/**
 * Vrai si la « traduction » ne change rien : le message était déjà dans la langue visée
 * (en ignorant la casse, les espaces et la ponctuation).
 */
fun sameText(a: String, b: String): Boolean = normalize(a) == normalize(b)

private fun normalize(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }
