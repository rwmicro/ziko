package app.kiko

import app.kiko.data.DemoTranslator
import app.kiko.data.NotebookEntry
import app.kiko.feed.HybridTranslator
import app.kiko.feed.Translator
import app.kiko.learn.BLANK
import app.kiko.learn.DrillKind
import app.kiko.learn.blankOut
import app.kiko.learn.buildDrills
import app.kiko.learn.sameText
import app.kiko.learn.tappableWords
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class PracticeTest {
    private fun word(id: String, term: String, meaning: String?, example: String? = null, due: Boolean = false) =
        NotebookEntry(id, "id", term, meaning, example, null, due)

    private val words =
        listOf(
            word("1", "kemarin", "hier", "Kemarin hujan deras.", due = true),
            word("2", "pasar", "marché"),
            word("3", "enak", "bon", "Nasi ini enak sekali."),
            word("4", "pedas", "épicé"),
            word("5", "rumah", null),
        )

    @Test
    fun drillsNeedFourWordsWithMeaning() {
        assertTrue(buildDrills(words.take(3)).isEmpty())
        assertTrue(buildDrills(words.filter { it.id in setOf("1", "2", "3", "5") }).isEmpty())
    }

    @Test
    fun drillsHaveFourChoicesWithTheRightAnswer() {
        val drills = buildDrills(words, Random(7))
        assertEquals(4, drills.size) // le mot sans sens est écarté
        assertEquals("1", drills.first().entryId) // le mot à revoir passe en premier
        drills.forEach { q ->
            assertEquals(4, q.choices.size)
            assertEquals(4, q.choices.toSet().size)
            val entry = words.first { it.id == q.entryId }
            assertEquals(entry.term, q.choices[q.answer])
        }
    }

    @Test
    fun exampleBecomesFillInTheBlank() {
        val drills = buildDrills(words, Random(1)).associateBy { it.entryId }
        val kemarin = drills.getValue("1")
        assertEquals(DrillKind.FillBlank, kemarin.kind)
        assertEquals("$BLANK hujan deras.", kemarin.prompt)
        assertEquals("hier", kemarin.hint)
        val pasar = drills.getValue("2")
        assertEquals(DrillKind.FindWord, pasar.kind)
        assertEquals("marché", pasar.prompt)
        assertNull(pasar.hint)
    }

    @Test
    fun blankOutIgnoresCase() {
        assertEquals("Saya suka $BLANK.", blankOut("Saya suka Pedas.", "pedas"))
        assertNull(blankOut("Saya suka manis.", "pedas"))
        assertNull(blankOut("Saya suka manis.", " "))
    }

    @Test
    fun tappableWordsSkipPunctuationAndNumbers() {
        assertEquals(
            listOf("Kemarin", "saya", "makan", "nasi", "goreng", "enak", "sekali"),
            tappableWords("Kemarin saya makan nasi goreng, enak sekali! 🍛 12"),
        )
        assertEquals(listOf("aujourd'hui", "c'est", "peut-être"), tappableWords("« aujourd'hui, c'est peut-être »"))
    }

    @Test
    fun sameTextIgnoresCaseAndPunctuation() {
        assertTrue(sameText("Tu fais quoi ce soir ?", "tu fais quoi ce soir"))
        assertFalse(sameText("Kemarin hujan", "Hier il pleuvait"))
    }

    @Test
    fun hybridFallsBackToTheServer() =
        runTest {
            val local =
                object : Translator {
                    override suspend fun translate(text: String, from: String, to: String): String =
                        if (from == "id") "local:$text" else throw UnsupportedOperationException(from)
                }
            val remote =
                object : Translator {
                    override suspend fun translate(text: String, from: String, to: String) = "serveur:$text"
                }
            val both = HybridTranslator.of(local, remote)!!
            assertEquals("local:halo", both.translate("halo", "id", "fr"))
            assertEquals("serveur:salam", both.translate("salam", "ar", "fr"))
            assertEquals("même", both.translate("même", "fr", "fr"))
            val localOnly = HybridTranslator.of(local, null)!!
            assertFailsWith<UnsupportedOperationException> { localOnly.translate("salam", "ar", "fr") }
            assertNull(HybridTranslator.of(null, null))
        }

    @Test
    fun demoTranslatorKnowsTheDemoPhrases() =
        runTest {
            val demo = DemoTranslator()
            assertEquals(
                "Hier j'ai mangé du riz frit au marché, c'était délicieux !",
                demo.translate("Kemarin saya makan nasi goreng di pasar, enak sekali!", "id", "fr"),
            )
            assertEquals("hier", demo.translate("kemarin", "id", "fr"))
        }
}
