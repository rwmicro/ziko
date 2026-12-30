@file:OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)

package app.kiko

import app.kiko.calls.CallAccess
import app.kiko.calls.CallController
import app.kiko.calls.CallMedia
import app.kiko.calls.CallMediaListener
import app.kiko.calls.CallPhase
import app.kiko.calls.CallService
import app.kiko.calls.CallStatus
import app.kiko.calls.CallVideo
import app.kiko.calls.StartedCall
import app.kiko.calls.VideoState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private class VideoService(private val video: Boolean) : CallService {
    override suspend fun start(conversationId: String, partnerName: String) = StartedCall("call-1", CallStatus.Ringing)
    override suspend fun answer(callId: String) = CallStatus.Active
    override suspend fun end(callId: String) = CallStatus.Ended
    override suspend fun status(callId: String) = CallStatus.Active
    override suspend fun access(callId: String) = CallAccess("wss://ziko.test", "jeton", video)
}

private class VideoMedia(private val headset: Boolean = false) : CallMedia, CallVideo {
    lateinit var listener: CallMediaListener
    val events = mutableListOf<String>()
    override fun connect(url: String, token: String, listener: CallMediaListener) {
        this.listener = listener
    }
    override fun setMuted(muted: Boolean) = Unit
    override fun setSpeaker(on: Boolean) = Unit
    override fun disconnect() = Unit
    override fun setCamera(on: Boolean) {
        events += "camera:$on"
    }
    override fun switchCamera() {
        events += "switch"
    }
    override fun showPartner(show: Boolean) {
        events += "show:$show"
    }
    override fun speakerForVideo() = !headset
}

class CallVideoTest {
    private fun TestScope.activeCall(media: VideoMedia, open: Boolean = true): CallController {
        val calls = CallController({ VideoService(open) }, backgroundScope)
        calls.media = media
        calls.onIncoming("call-1", "conv-ayu", "Ayu")
        calls.answer("call-1")
        runCurrent()
        media.listener.onConnected(partnerHere = true)
        assertEquals(CallPhase.Active, calls.state.value.phase)
        return calls
    }

    @Test
    fun unAppelCommenceSansCamera() = runTest {
        val media = VideoMedia()
        val video = activeCall(media).state.value.video
        assertTrue(video.available)
        assertFalse(video.camera || video.onScreen)
        assertTrue(media.events.isEmpty())
    }

    @Test
    fun interrupteurCoupePasDeCamera() = runTest {
        val media = VideoMedia()
        val calls = activeCall(media, open = false)
        calls.setCamera(true)
        assertFalse(calls.state.value.video.available)
        assertFalse(calls.state.value.video.camera)
        assertTrue(media.events.isEmpty())
    }

    @Test
    fun imageDeLAutreSeulementApresAccord() = runTest {
        val media = VideoMedia()
        val calls = activeCall(media)
        media.listener.onPartnerCamera(true)
        assertTrue(calls.state.value.video.asksToShow)
        assertFalse(calls.state.value.video.onScreen)

        calls.showPartner(true)
        assertTrue(calls.state.value.video.showsPartner)
        // Il coupe puis rallume : l'accord tient jusqu'à la fin de l'appel.
        media.listener.onPartnerCamera(false)
        assertFalse(calls.state.value.video.onScreen)
        media.listener.onPartnerCamera(true)
        assertTrue(calls.state.value.video.showsPartner)

        calls.showPartner(false)
        assertTrue(calls.state.value.video.asksToShow)
        assertEquals(listOf("show:true", "show:false"), media.events)
    }

    @Test
    fun laCameraSeCoupeHorsDeLEcranEtRevient() = runTest {
        val media = VideoMedia()
        val calls = activeCall(media)
        calls.onScreenVisible(false)
        assertTrue(media.events.isEmpty())
        calls.setCamera(true)
        calls.switchCamera()
        calls.onScreenVisible(false)
        assertTrue(calls.state.value.video.camera, "elle reste choisie")
        calls.onScreenVisible(true)
        assertEquals(listOf("camera:true", "switch", "camera:false", "camera:true"), media.events)
    }

    @Test
    fun hautParleurSaufAvecUnCasque() = runTest {
        val calls = activeCall(VideoMedia())
        calls.setCamera(true)
        assertTrue(calls.state.value.speaker)
        val withHeadset = activeCall(VideoMedia(headset = true))
        withHeadset.setCamera(true)
        assertFalse(withHeadset.state.value.speaker)
    }

    @Test
    fun cameraEnPanneLAppelContinue() = runTest {
        val media = VideoMedia()
        val calls = activeCall(media)
        calls.setCamera(true)
        media.listener.onCameraFailed()
        assertEquals(CallPhase.Active, calls.state.value.phase)
        assertFalse(calls.state.value.video.camera)
        assertTrue(calls.state.value.video.failed)
        calls.setCamera(true)
        assertFalse(calls.state.value.video.failed)
    }

    @Test
    fun rienNeResteApresLAppel() = runTest {
        val media = VideoMedia()
        val calls = activeCall(media)
        calls.setCamera(true)
        media.listener.onPartnerCamera(true)
        calls.showPartner(true)
        calls.hangUp()
        assertEquals(VideoState(), calls.state.value.video)
        media.listener.onPartnerCamera(true)
        assertEquals(VideoState(), calls.state.value.video)
    }

    private fun TestScope.outgoingVideo(media: VideoMedia, open: Boolean = true): CallController {
        val calls = CallController({ VideoService(open) }, backgroundScope)
        calls.media = media
        calls.call("conv-ayu", "Ayu", camera = true)
        runCurrent()
        return calls
    }

    @Test
    fun appelVideoLaCameraAttendQueLAutreDecroche() = runTest {
        val media = VideoMedia()
        val calls = outgoingVideo(media)
        calls.onScreenVisible(true)
        media.listener.onConnected(partnerHere = false)
        assertEquals(CallPhase.Calling, calls.state.value.phase)
        assertTrue(media.events.isEmpty(), "rien ne filme pendant la sonnerie")

        media.listener.onPartnerJoined()
        assertTrue(calls.state.value.video.camera)
        // Coupée à la main, elle ne se rallume pas toute seule.
        calls.setCamera(false)
        calls.onScreenVisible(false)
        calls.onScreenVisible(true)
        assertEquals(listOf("camera:true", "camera:false"), media.events)
    }

    @Test
    fun appelVideoEcranCacheLaCameraAttend() = runTest {
        val media = VideoMedia()
        val calls = outgoingVideo(media)
        calls.onScreenVisible(false)
        media.listener.onConnected(partnerHere = true)
        assertEquals(CallPhase.Active, calls.state.value.phase)
        assertTrue(media.events.isEmpty())
        calls.onScreenVisible(true)
        assertEquals(listOf("camera:true"), media.events)
    }

    @Test
    fun appelVideoCoupeParLeServeurResteEnAudio() = runTest {
        val media = VideoMedia()
        val calls = outgoingVideo(media, open = false)
        calls.onScreenVisible(true)
        media.listener.onConnected(partnerHere = true)
        assertEquals(CallPhase.Active, calls.state.value.phase)
        assertTrue(calls.state.value.video.refused)
        assertFalse(calls.state.value.video.camera)
        assertTrue(media.events.isEmpty())
    }
}
