package app.kiko

import app.kiko.ui.components.FlagResources
import app.kiko.ui.components.flagCountry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LanguagesTest {
    @Test
    fun frenchAndIndonesianSpeakersFormAnExchange() {
        assertTrue(
            isReciprocalExchange(
                myNative = setOf("fr"), myLearning = setOf("id"),
                theirNative = setOf("id"), theirLearning = setOf("fr"),
            )
        )
    }

    @Test
    fun twoLearnersOfTheSameLanguageDoNotMatch() {
        assertFalse(
            isReciprocalExchange(
                myNative = setOf("fr"), myLearning = setOf("id"),
                theirNative = setOf("fr"), theirLearning = setOf("id"),
            )
        )
    }

    @Test
    fun betaOffersFrenchAndIndonesian() {
        assertEquals(listOf("fr", "id"), Languages.beta.map { it.code })
    }

    @Test
    fun everyLanguageHasAValidUniqueCodeAndAKnownFlag() {
        // Le serveur n'accepte que 2 ou 3 lettres minuscules (user_languages, tone-translate).
        val codes = Languages.all.map { it.code }
        assertEquals(codes.size, codes.toSet().size)
        Languages.all.forEach { l ->
            assertTrue(Regex("^[a-z]{2,3}$").matches(l.code), l.code)
            assertTrue(l.flag.isEmpty() || l.flag in FlagResources, "${l.code} → ${l.flag}")
        }
    }

    @Test
    fun flagsGoThroughTheLanguageUnlessTheCodeIsACountry() {
        assertEquals("BY", flagCountry("be")) // biélorusse
        assertEquals("BE", flagCountry("BE")) // Belgique
        assertEquals("MA", flagCountry("ary")) // arabe marocain
        assertEquals(null, flagCountry("eo")) // espéranto : pas de drapeau
    }

    @Test
    fun searchFindsDialectsByAnyName() {
        val found = Languages.all.filter { it.matches("jawa") }.map { it.code }
        assertTrue("jv" in found)
        assertEquals("fr", Languages.sorted().first().code)
    }
}
