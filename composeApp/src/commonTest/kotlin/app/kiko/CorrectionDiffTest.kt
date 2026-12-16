package app.kiko

import app.kiko.feed.DiffKind
import app.kiko.feed.DiffPart
import app.kiko.feed.correctionDiff
import kotlin.test.Test
import kotlin.test.assertEquals

class CorrectionDiffTest {
    private fun same(t: String) = DiffPart(t, DiffKind.Same)
    private fun removed(t: String) = DiffPart(t, DiffKind.Removed)
    private fun added(t: String) = DiffPart(t, DiffKind.Added)

    @Test
    fun unMotRemplaceGardeLaFinDePhraseSurLesDeuxLignes() {
        val d = correctionDiff("karena saya mau ke Bali", "karena saya ingin ke Bali")
        assertEquals(listOf(same("karena saya "), removed("mau"), same(" ke Bali")), d.original)
        assertEquals(listOf(same("karena saya "), added("ingin"), same(" ke Bali")), d.corrected)
    }

    @Test
    fun plusieursMotsChangesFormentUnSeulPassage() {
        val d = correctionDiff("Je suis très excitée pour", "J'ai trop hâte de faire")
        assertEquals(listOf(removed("Je suis très excitée pour")), d.original)
        assertEquals(listOf(added("J'ai trop hâte de faire")), d.corrected)
    }

    @Test
    fun unMotDeplaceEstRetireIciEtAjouteLa() {
        val d = correctionDiff("Saya suka film itu sangat.", "Saya sangat suka film itu.")
        assertEquals("Saya suka film itu sangat.", d.original.joinToString("") { it.text })
        assertEquals("Saya sangat suka film itu.", d.corrected.joinToString("") { it.text })
        assertEquals(listOf("sangat"), d.original.filter { it.kind == DiffKind.Removed }.map { it.text.trim() })
        assertEquals(listOf("sangat"), d.corrected.filter { it.kind == DiffKind.Added }.map { it.text.trim() })
    }

    @Test
    fun laPonctuationEstUnMorceauASoi() {
        val d = correctionDiff("Merci beaucoup!", "Merci beaucoup !")
        assertEquals(listOf(same("Merci beaucoup!")), d.original)
        assertEquals(listOf(same("Merci beaucoup"), added(" "), same("!")), d.corrected)
    }

    @Test
    fun rienNeChangeQuandLaPhraseEstJuste() {
        val d = correctionDiff("enak sekali", "enak sekali")
        assertEquals(listOf(same("enak sekali")), d.original)
        assertEquals(listOf(same("enak sekali")), d.corrected)
    }

    @Test
    fun uneFinRemplaceeResteAlignee() {
        val d = correctionDiff("enak sekali", "enak banget")
        assertEquals(listOf(same("enak "), removed("sekali")), d.original)
        assertEquals(listOf(same("enak "), added("banget")), d.corrected)
    }
}
