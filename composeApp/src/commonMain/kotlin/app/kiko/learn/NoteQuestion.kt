package app.kiko.learn

import app.kiko.data.NoteBlock
import app.kiko.data.NoteExample
import kotlin.random.Random

/** Une question sur une note : retrouver, parmi [choices], l'exemple qui va avec [clue]. */
internal data class NoteQuestion(val clue: String, val choices: List<String>, val answer: Int)

internal fun List<NoteBlock>.examples(): List<NoteExample> =
    filterIsInstance<NoteBlock.Examples>().flatMap { it.rows }.filter { it.text.isNotBlank() }

/**
 * Les questions d'une note, tirées de ses exemples. Vide s'il n'y en a pas assez de différents : lire suffit alors.
 * Deux exemples de même sens ne sont jamais proposés ensemble, il y aurait deux bonnes réponses.
 */
internal fun noteQuestions(blocks: List<NoteBlock>, random: Random): List<NoteQuestion> {
    val rows =
        blocks.examples()
            .filter { it.detail.isNotBlank() }
            .distinctBy { it.text.lowercase() }
            .distinctBy { it.detail.lowercase() }
    if (rows.size < NOTE_CHOICES) return emptyList()
    return rows.shuffled(random).take(NOTE_QUESTIONS).map { row ->
        val others = (rows - row).shuffled(random).take(NOTE_CHOICES - 1)
        val choices = (others + row).shuffled(random).map { it.text }
        NoteQuestion(row.detail, choices, choices.indexOf(row.text))
    }
}

private const val NOTE_CHOICES = 3
private const val NOTE_QUESTIONS = 3
