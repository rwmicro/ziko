@file:OptIn(ExperimentalCoroutinesApi::class)

package app.kiko

import app.kiko.calls.CallTranscriptChannel
import app.kiko.calls.DeviceSpeechStatus
import app.kiko.calls.DeviceTranscriber
import app.kiko.calls.DeviceTranscriptListener
import app.kiko.calls.LiveTranscription
import app.kiko.calls.PartnerAnswer
import app.kiko.calls.spokenSeconds
import app.kiko.data.TranscriptionAccess
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** Rien n'est transcrit avant que les deux aient dit oui, et l'arrêt de l'un arrête les deux. */
class SubtitlesConsentTest {
    private class FakeSpeech(var status: DeviceSpeechStatus = DeviceSpeechStatus.Ready) : DeviceTranscriber {
        var listener: DeviceTranscriptListener? = null
        val started = mutableListOf<String>()

        override fun prepare(language: String, onResult: (DeviceSpeechStatus) -> Unit) = onResult(status)

        override fun start(language: String, vocabulary: List<String>, listener: DeviceTranscriptListener) {
            check(this.listener == null) { "deux reconnaissances en même temps" }
            started += language
            this.listener = listener
        }

        override fun stop() {
            listener = null
        }
    }

    private class Phone(scope: TestScope, name: String, val speech: FakeSpeech = FakeSpeech()) : CallTranscriptChannel {
        var other: Phone? = null
        var mic: ((ByteArray, Int) -> Unit)? = null
        val sent = mutableListOf<String>()
        val accesses = mutableListOf<Boolean>()
        private var incoming: ((ByteArray) -> Unit)? = null

        override val deviceTranscriber = speech

        override fun setMicListener(listener: ((pcm: ByteArray, sampleRate: Int) -> Unit)?) {
            mic = listener
        }

        override fun sendTranscript(payload: ByteArray) {
            sent += payload.decodeToString()
            other?.incoming?.invoke(payload)
        }

        override fun setTranscriptListener(listener: ((payload: ByteArray) -> Unit)?) {
            incoming = listener
        }

        fun receive(json: String) = incoming?.invoke(json.encodeToByteArray())

        val live = LiveTranscription(
            channel = this,
            access = { local ->
                accesses += local
                TranscriptionAccess()
            },
            partnerName = "partenaire de $name",
            meName = name,
            scope = scope.backgroundScope,
            now = { scope.testScheduler.currentTime },
        ).also {
            it.setLanguage("fr")
            it.start()
        }
    }

    private fun TestScope.pair(): Pair<Phone, Phone> {
        val a = Phone(this, "Ana")
        val b = Phone(this, "Budi")
        a.other = b
        b.other = a
        return a to b
    }

    @Test
    fun nothingStartsBeforeBothAgree() = runTest {
        val (a, b) = pair()
        a.live.want()
        runCurrent()
        assertEquals(PartnerAnswer.Waiting, a.live.status.value.partner)
        assertTrue(b.live.status.value.asked)
        assertTrue(a.speech.started.isEmpty() && b.speech.started.isEmpty())

        b.live.accept()
        runCurrent()
        assertTrue(a.live.status.value.sharing && b.live.status.value.sharing)
        assertEquals(listOf("fr"), a.speech.started)
        assertEquals(listOf("fr"), b.speech.started)
        // Sur le téléphone : jamais de clé Speechmatics, et le micro ne part pas vers le réseau.
        assertEquals(listOf(true), b.accesses)
        assertNull(b.mic)
    }

    @Test
    fun refusalKeepsBothSilentAndIsNotAskedForever() = runTest {
        val (a, b) = pair()
        repeat(2) {
            a.live.want()
            runCurrent()
            assertTrue(b.live.status.value.asked)
            b.live.refuse()
            assertEquals(PartnerAnswer.Refused, a.live.status.value.partner)
        }
        a.live.want()
        runCurrent()
        assertFalse(b.live.status.value.asked)
        assertEquals(PartnerAnswer.Refused, a.live.status.value.partner)
        assertTrue(a.speech.started.isEmpty() && b.speech.started.isEmpty())
    }

    @Test
    fun oneStopsBothStop() = runTest {
        val (a, b) = pair()
        a.live.want()
        runCurrent()
        b.live.accept()
        runCurrent()
        b.live.leave()
        runCurrent()
        assertEquals(PartnerAnswer.Stopped, a.live.status.value.partner)
        assertNull(a.speech.listener)
        assertNull(b.speech.listener)
        // Une ligne en retard ne s'affiche plus.
        a.receive("""{"t":"line","id":"9","text":"trop tard","final":true}""")
        assertTrue(a.live.lines.value.isEmpty())
    }

    @Test
    fun askingAtTheSameTimeIsAnAgreement() = runTest {
        val (a, b) = pair()
        a.other = null
        a.live.want()
        runCurrent()
        a.other = b
        b.live.want()
        runCurrent()
        assertTrue(a.live.status.value.sharing && b.live.status.value.sharing)
    }

    @Test
    fun asksAgainWhileThePartnerIsAwayThenGivesUp() = runTest {
        val (a, _) = pair()
        a.other = null
        a.live.want()
        advanceTimeBy(5 * 60_000L)
        assertEquals(6, a.sent.count { "want" in it })
        assertEquals(PartnerAnswer.Waiting, a.live.status.value.partner)
    }

    @Test
    fun linesReachBothSidesAndLanguageFollowsTheHalf() = runTest {
        val (a, b) = pair()
        a.live.want()
        runCurrent()
        b.live.accept()
        runCurrent()
        a.speech.listener!!.onPartial("bonjour")
        runCurrent()
        advanceTimeBy(1_000)
        a.speech.listener!!.onFinal("bonjour Budi. ça va")
        runCurrent()
        assertEquals(listOf("bonjour Budi.", "ça va"), b.live.lines.value.map { it.text })
        assertTrue(b.live.lines.value.all { it.isFinal && !it.isMe })
        assertTrue(a.live.lines.value.all { it.isMe })

        a.live.setLanguage("id")
        runCurrent()
        assertEquals(listOf("fr", "id"), a.speech.started)
    }

    @Test
    fun fallsBackToSpeechmaticsOnlyWhenThePhoneCannot() = runTest {
        val (a, b) = pair()
        b.speech.status = DeviceSpeechStatus.Unavailable
        a.live.want()
        runCurrent()
        b.live.accept()
        runCurrent()
        assertTrue(b.speech.started.isEmpty())
        // Pas de clé demandée tant que le micro n'a rien donné.
        assertTrue(b.accesses.isEmpty())
        b.mic!!.invoke(ByteArray(320), 16_000)
        runCurrent()
        assertEquals(listOf(false), b.accesses)
    }

    @Test
    fun recognitionFailureContinuesOnline() = runTest {
        val (a, b) = pair()
        a.live.want()
        runCurrent()
        b.live.accept()
        runCurrent()
        b.speech.listener!!.onFailed("coupé")
        runCurrent()
        assertNull(b.speech.listener)
        assertTrue(b.mic != null)
    }

    @Test
    fun refusedSystemPermissionStopsInsteadOfGoingOnline() = runTest {
        val (a, b) = pair()
        b.speech.status = DeviceSpeechStatus.Refused
        a.live.want()
        runCurrent()
        b.live.accept()
        runCurrent()
        assertFalse(b.live.status.value.sharing)
        assertNull(b.mic)
        assertEquals(PartnerAnswer.Stopped, a.live.status.value.partner)
    }

    @Test
    fun spokenTimeIsBoundedByTheWords() {
        assertEquals(2.0, spokenSeconds("bonjour tout le monde", 2_000))
        assertEquals(4.0, spokenSeconds("bonjour tout le monde", 60_000))
        assertEquals(1.0, spokenSeconds("bonjour tout le monde", null))
        assertEquals(0.0, spokenSeconds("", 3_000))
    }
}
