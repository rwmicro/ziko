package app.kiko

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Garde-fou CI sur les ressources de traduction Compose :
 * - toutes les clés existent en français (`values`) et en indonésien (`values-id` et `values-in`) ;
 * - `values-id` et `values-in` restent strictement synchronisés ;
 * - aucune chaîne utilisateur ne mentionne encore l'ancien nom « Lézo ».
 */
class I18nParityTest {
    private fun resourcesRoot(): File {
        val candidates =
            listOf(
                File("src/commonMain/composeResources"),
                File("composeApp/src/commonMain/composeResources"),
            )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Dossier composeResources introuvable depuis ${File(".").absolutePath}")
    }

    private fun keysOf(file: File): Set<String> =
        Regex("""<(?:string|plurals)\s+name="([^"]+)"""")
            .findAll(file.readText())
            .map { it.groupValues[1] }
            .toSet()

    private fun resourcesBody(file: File): String =
        file.readText().substringAfter("<resources>")

    @Test
    fun `values-id et values-in restent identiques et complets par rapport au francais`() {
        val root = resourcesRoot()
        val fr = File(root, "values/strings.xml")
        val id = File(root, "values-id/strings.xml")
        val legacyIn = File(root, "values-in/strings.xml")

        assertTrue(fr.isFile && id.isFile && legacyIn.isFile, "Fichiers strings.xml introuvables")

        val frKeys = keysOf(fr)
        val idKeys = keysOf(id)
        val inKeys = keysOf(legacyIn)

        assertEquals(frKeys, idKeys, "Clés manquantes ou en trop dans values-id/strings.xml")
        assertEquals(frKeys, inKeys, "Clés manquantes ou en trop dans values-in/strings.xml")
        assertEquals(resourcesBody(id), resourcesBody(legacyIn), "values-id et values-in ont divergé")
    }

    @Test
    fun `aucune chaine utilisateur ne mentionne encore Lezo`() {
        val root = resourcesRoot()
        val forbidden = Regex("""\bL[ée]zo\b""", RegexOption.IGNORE_CASE)
        listOf("values/strings.xml", "values-id/strings.xml", "values-in/strings.xml").forEach { rel ->
            val text = File(root, rel).readText()
            assertTrue(!forbidden.containsMatchIn(text), "Ancien nom « Lézo » encore présent dans $rel")
        }
    }
}
