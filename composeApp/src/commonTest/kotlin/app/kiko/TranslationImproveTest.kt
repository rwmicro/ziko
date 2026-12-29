@file:OptIn(ExperimentalCoroutinesApi::class)

package app.kiko

import app.kiko.chats.ChatTranslations
import app.kiko.chats.MessageTranslation
import app.kiko.feed.HybridTranslator
import app.kiko.feed.Translator
import app.kiko.salons.CaptionTranslations
import app.kiko.salons.SalonCaption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** Traduit en ajoutant [name] devant, sauf en panne ; retient ce qu'on lui a demandé. */
private class NamedTranslator(private val name: String, var broken: Boolean = false) : Translator {
    val asked = mutableListOf<String>()

    override suspend fun translate(text: String, from: String, to: String): String {
        asked += "$from>$to:$text"
        check(!broken) { "panne" }
        return "$name:$text"
    }
}

class TranslationImproveTest {
    private val phone = NamedTranslator("téléphone")
    private val server = NamedTranslator("serveur")

    @Test
    fun seuleLaTraductionDuTelephoneSAmeliore() = runTest {
        val both = HybridTranslator.of(phone, server)!!
        assertTrue(both.attempt("halo", "id", "fr").improvable)
        assertTrue(server.asked.isEmpty(), "rien ne part au serveur sans le demander")
        assertEquals("serveur:halo", both.improve("halo", "id", "fr"))
        assertFalse(HybridTranslator.of(phone, null)!!.attempt("halo", "id", "fr").improvable)

        phone.broken = true
        val relayed = both.attempt("halo", "id", "fr")
        assertEquals("serveur:halo", relayed.text)
        assertFalse(relayed.improvable)
    }

    @Test
    fun ameliorerUnMessage() = runTest {
        val chat = ChatTranslations(HybridTranslator.of(phone, server), backgroundScope)
        chat.toggle("improve-ok", "mager banget", "id", "fr")
        runCurrent()
        assertNotNull(assertIs<MessageTranslation.Shown>(chat["improve-ok"]).better)

        chat.improve("improve-ok", "mager banget")
        assertTrue(assertIs<MessageTranslation.Shown>(chat["improve-ok"]).improving)
        runCurrent()
        val after = assertIs<MessageTranslation.Shown>(chat["improve-ok"])
        assertEquals("serveur:mager banget", after.text)
        assertNull(after.better)
        assertEquals(listOf("id>fr:mager banget"), server.asked)
    }

    @Test
    fun enPanneLaPremiereTraductionReste() = runTest {
        val chat = ChatTranslations(HybridTranslator.of(phone, server), backgroundScope)
        chat.toggle("improve-ko", "halo", "id", "fr")
        runCurrent()
        server.broken = true
        chat.improve("improve-ko", "halo")
        runCurrent()
        val shown = assertIs<MessageTranslation.Shown>(chat["improve-ko"])
        assertEquals("téléphone:halo", shown.text)
        assertNotNull(shown.error)
        assertNotNull(shown.better, "on peut réessayer")
    }

    @Test
    fun cacheePendantLAmeliorationElleNeRevientPas() = runTest {
        val chat = ChatTranslations(HybridTranslator.of(phone, server), backgroundScope)
        chat.toggle("improve-hide", "halo", "id", "fr")
        runCurrent()
        chat.improve("improve-hide", "halo")
        chat.hide("improve-hide")
        runCurrent()
        assertNull(chat["improve-hide"])
    }

    private fun caption(id: String, final: Boolean = true) = SalonCaption(id, "ayu", "phrase $id", final)

    @Test
    fun salonTraduitParLeServeurSansLeTelephone() = runTest {
        phone.broken = true
        val captions = CaptionTranslations(HybridTranslator.of(phone, server)!!, "id", "fr")
        val speaking = listOf(caption("1", final = false))
        captions.follow(flowOf(speaking, listOf(caption("1"), caption("2")), listOf(caption("2"))))
        assertEquals("serveur:phrase 2", captions["2"])
        assertEquals(2, server.asked.size, "une fois par phrase finie")
        assertNull(captions.error)
    }

    @Test
    fun salonSArreteEtLeDit() = runTest {
        server.broken = true
        val captions = CaptionTranslations(server, "id", "fr")
        captions.follow(flowOf(listOf(caption("1")), listOf(caption("2"))))
        assertNotNull(captions.error)
        assertEquals(1, server.asked.size, "pas d'autre essai après un échec")
        server.broken = false
        captions.follow(flowOf(listOf(caption("2"))))
        assertEquals("serveur:phrase 2", captions["2"])
        assertNull(captions.error)
    }
}
