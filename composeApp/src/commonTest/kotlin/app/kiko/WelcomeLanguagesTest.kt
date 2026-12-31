package app.kiko

import app.kiko.onboarding.greeting
import app.kiko.onboarding.languageOfTag
import app.kiko.onboarding.partnerLanguages
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WelcomeLanguagesTest {
    @Test
    fun theDeviceTagGivesTheLanguageOnTheLeft() {
        assertEquals("pt", languageOfTag("pt-BR").code)
        assertEquals("id", languageOfTag("in_ID").code)
        assertEquals("he", languageOfTag("iw").code)
        assertEquals("nb", languageOfTag("no").code)
        assertEquals("de", languageOfTag("de").code)
        assertEquals("en", languageOfTag("xx").code)
    }

    @Test
    fun ourOwnLanguageNeverComesUpOnTheRight() {
        Languages.all.forEach { mine ->
            val partners = partnerLanguages(mine)
            assertTrue(partners.size >= 8, mine.code)
            assertTrue(mine !in partners, mine.code)
        }
    }

    @Test
    fun theFirstPartnerIsTheOtherHalfOfTheStartingPair() {
        assertEquals(Languages.Indonesian, partnerLanguages(Languages.French).first())
        assertEquals(Languages.French, partnerLanguages(Languages.Indonesian).first())
    }

    @Test
    fun everyPartnerSaysHelloInTheirOwnLanguage() {
        val hellos = partnerLanguages(Languages.French).map(::greeting)
        assertEquals(hellos.size, hellos.toSet().size)
    }
}
