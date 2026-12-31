package app.kiko

import app.kiko.i18n.AppLanguage
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.w3c.dom.Element

/**
 * Garde-fou CI sur les textes de l'app (Compose, Android natif, iPhone) :
 * - chaque langue d'[AppLanguage] a toutes les clés, avec les mêmes paramètres que l'anglais (`values`) ;
 * - `values-id` et `values-in` (ancien code Android) restent identiques ;
 * - aucun texte ne mentionne « Lézo » ou « Kiko » : l'app s'appelle Ziko.
 */
class I18nParityTest {
    private val root = listOf(File("."), File("..")).first { File(it, "composeApp/src").isDirectory }
    private val compose = File(root, "composeApp/src/commonMain/composeResources")
    private val android = File(root, "androidApp/src/main/res")

    private fun folder(language: AppLanguage) =
        if (language == AppLanguage.Default) "values" else "values-${language.code}"

    /** Clé → paramètres attendus (« %1$s »…), pour les textes et les pluriels. */
    private fun entries(file: File): Map<String, Set<String>> {
        val resources = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val nodes = resources.childNodes
        return (0 until nodes.length).map { nodes.item(it) }.filterIsInstance<Element>()
            .filter { it.getAttribute("translatable") != "false" }
            .associate { e -> e.getAttribute("name") to PARAM.findAll(e.textContent).map { it.value }.toSet() }
    }

    private fun assertSame(expected: Map<String, Set<String>>, file: File) {
        val found = entries(file)
        assertEquals(expected.keys, found.keys, "Clés manquantes ou en trop dans $file")
        expected.forEach { (key, params) -> assertEquals(params, found[key], "Paramètres de $key dans $file") }
    }

    @Test
    fun everyLanguageHasEveryText() {
        val expected = entries(File(compose, "values/strings.xml"))
        assertTrue(expected.size > 1000, "Textes anglais introuvables")
        AppLanguage.entries.forEach { assertSame(expected, File(compose, "${folder(it)}/strings.xml")) }
    }

    @Test
    fun bothIndonesianFoldersAreTheSame() {
        fun body(folder: String) = File(compose, "$folder/strings.xml").readText().substringAfter("<resources>")
        assertEquals(body("values-id"), body("values-in"), "values-id et values-in ont divergé")
    }

    @Test
    fun everyLanguageHasTheAndroidTexts() {
        val expected = entries(File(android, "values/strings.xml"))
        AppLanguage.entries.forEach {
            // Android lit encore l'indonésien sous son ancien code.
            val name = if (it == AppLanguage.Indonesian) "values-in" else folder(it)
            assertSame(expected, File(android, "$name/strings.xml"))
        }
        val offered = File(android, "xml/locales_config.xml").readText()
        AppLanguage.entries.forEach {
            val listed = Regex("android:name=\"${it.code}[\"-]").containsMatchIn(offered)
            assertTrue(listed, "$it absent de locales_config.xml")
        }
    }

    @Test
    fun everyLanguageHasTheIphoneTexts() {
        val key = Regex("^\"(\\w+)\"", RegexOption.MULTILINE)
        listOf("InfoPlist.strings", "Localizable.strings").forEach { file ->
            fun keys(folder: String): List<String> {
                val text = File(root, "iosApp/iosApp/$folder.lproj/$file").readText()
                return key.findAll(text).map { it.groupValues[1] }.toList()
            }
            AppLanguage.entries.forEach {
                val folder = if (it == AppLanguage.Portuguese) "pt-BR" else it.code
                assertEquals(keys("en"), keys(folder), "$folder.lproj/$file")
            }
        }
    }

    @Test
    fun noUserFacingStringMentionsLegacyBrand() {
        val files = listOf(compose, android).flatMap { dir ->
            dir.listFiles().orEmpty().filter { it.name.startsWith("values") }
                .map { File(it, "strings.xml") }.filter { it.isFile }
        }
        assertTrue(files.size >= 2 * AppLanguage.entries.size)
        files.forEach { file ->
            val text = file.readText().replace(COMMENT, "")
            assertTrue(!LEGACY_BRAND.containsMatchIn(text), "Ancien nom (Lézo ou Kiko) encore présent dans $file")
        }
    }

    private companion object {
        val PARAM = Regex("%\\d+\\$[sd]")
        val COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
        val LEGACY_BRAND = Regex("\\b(L[ée]zo|Kiko)\\b", RegexOption.IGNORE_CASE)
    }
}
