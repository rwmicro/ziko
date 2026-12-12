@file:OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)

package app.kiko

import app.kiko.data.DemoSalonService
import app.kiko.data.NewSalon
import app.kiko.data.SalonKind
import app.kiko.data.SalonPin
import app.kiko.data.SalonRole
import app.kiko.data.explainSalon
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.salon_err_generic
import app.kiko.resources.salon_err_not_configured
import app.kiko.resources.salon_err_plus
import app.kiko.resources.salon_err_stage_full
import app.kiko.salons.SalonController
import app.kiko.salons.SalonMedia
import app.kiko.salons.SalonMediaListener
import app.kiko.salons.SalonPhase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private class SalonClock(private val scope: TestScope) : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(1_795_000_000_000 + scope.testScheduler.currentTime)
}

private class FakeSalonMedia : SalonMedia {
    var url: String? = null
    var mic = false
    var connected = false
    val sent = mutableListOf<String>()

    override fun connect(url: String, token: String, listener: SalonMediaListener) {
        this.url = url
        connected = true
        listener.onConnected()
    }

    override fun setMicOn(on: Boolean) {
        mic = on
    }

    override fun sendReaction(emoji: String) {
        sent += emoji
    }

    override fun disconnect() {
        connected = false
    }
}

class SalonsTest {
    private val saved = mutableListOf<Triple<String, String, String>>()

    private fun TestScope.controller(service: DemoSalonService, media: FakeSalonMedia) =
        SalonController(service, backgroundScope, media) { pin: SalonPin, language, title ->
            saved += Triple(pin.term, language, title)
        }

    @Test
    fun lesRefusDuServeurEnMotsSimples() {
        assertEquals(Res.string.salon_err_plus.ui(), explainSalon("P0001: plus_required"))
        assertEquals(Res.string.salon_err_stage_full.ui(), explainSalon("stage_full"))
        assertEquals(Res.string.salon_err_not_configured.ui(), explainSalon("LiveKit n'est pas configuré"))
        assertEquals(Res.string.salon_err_generic.ui(), explainSalon("quelque chose d'autre"))
    }

    @Test
    fun ecouterLeverLaMainEtMonterSurScene() = runTest {
        val service = DemoSalonService(SalonClock(this))
        val media = FakeSalonMedia()
        val c = controller(service, media)

        c.join("demo-gaul")
        advanceTimeBy(1.seconds)
        val joined = c.state.value
        assertEquals(SalonPhase.Live, joined.phase)
        assertEquals(SalonRole.Listener, joined.myRole)
        assertEquals("demo://id", media.url)
        assertEquals(5, joined.room?.stage?.size)
        assertEquals("gue / lo", joined.room?.pins?.first()?.term)

        // Dans la salle, le micro ne s'ouvre pas.
        c.setMic(true)
        assertFalse(media.mic)

        c.toggleHand()
        advanceTimeBy(8.seconds)
        assertTrue(c.state.value.room?.invited == true)

        c.answerInvite(true)
        advanceTimeBy(1.seconds)
        assertEquals(SalonRole.Speaker, c.state.value.myRole)
        c.setMic(true)
        assertTrue(media.mic)

        c.stepDown()
        advanceTimeBy(1.seconds)
        assertEquals(SalonRole.Listener, c.state.value.myRole)
        assertFalse(media.mic)
    }

    @Test
    fun leMotEpingleVaUneFoisAuCarnet() = runTest {
        val service = DemoSalonService(SalonClock(this))
        val c = controller(service, FakeSalonMedia())
        c.join("demo-gaul")
        advanceTimeBy(1.seconds)
        val pin = assertNotNull(c.state.value.room?.pins?.first())
        c.savePin(pin)
        c.savePin(pin)
        runCurrent()
        assertEquals(listOf(Triple("gue / lo", "id", "Bahasa gaul : parler comme à Jakarta")), saved)
        assertTrue(pin.id in c.state.value.savedPins)
    }

    @Test
    fun animerSonSalonPuisLeTerminer() = runTest {
        val service = DemoSalonService(SalonClock(this))
        val media = FakeSalonMedia()
        val c = controller(service, media)
        val id = service.open(NewSalon(SalonKind.Culture, "Les fromages", "fr", null, null, captions = true))

        c.join(id)
        advanceTimeBy(1.seconds)
        assertTrue(c.state.value.isHost)

        // La salle se remplit ; Kevin lève la main et l'animateur l'invite.
        advanceTimeBy(12.seconds)
        val kevin = assertNotNull(c.state.value.room?.hands?.firstOrNull { it.name == "Kevin" })
        c.invite(kevin.id)
        advanceTimeBy(1.seconds)
        assertTrue(c.state.value.room?.stage.orEmpty().any { it.id == kevin.id })
        assertTrue(c.state.value.room?.audience.orEmpty().none { it.id == kevin.id })
        assertTrue(c.state.value.room?.hands.orEmpty().isEmpty())
        // La salle continue de se remplir sans le faire redescendre.
        advanceTimeBy(15.seconds)
        assertTrue(c.state.value.room?.audience.orEmpty().none { it.id == kevin.id })

        c.react("👏")
        assertEquals(listOf("👏"), media.sent)
        assertEquals(1, c.state.value.reactions.size)

        c.endForAll()
        runCurrent()
        assertEquals(SalonPhase.Ended, c.state.value.phase)
        // Le bilan reste celui de l'animateur : pas de « Suivre », la note à proposer.
        assertTrue(c.state.value.isHost)
        assertFalse(media.connected)
        assertTrue(service.list().none { it.id == id })

        c.close()
        assertEquals(SalonPhase.Idle, c.state.value.phase)
    }

    @Test
    fun leProgrammeMontreLeDirectDAbord() = runTest {
        val list = DemoSalonService(SalonClock(this)).list()
        assertTrue(list.first().live)
        assertEquals(list.sortedByDescending { it.live }.map { it.live }, list.map { it.live })
        assertTrue(list.any { !it.live && it.reminded })
    }
}
