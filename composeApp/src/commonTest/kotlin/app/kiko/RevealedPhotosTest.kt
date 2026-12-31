package app.kiko

import app.kiko.chats.MAX_REVEALED
import app.kiko.chats.RevealedPhotos
import app.kiko.data.ChatMessage
import app.kiko.data.MessageKind
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class RevealedPhotosTest {
    private var saved: String? = null
    private val received =
        ChatMessage("p1", "ayu", "ayu", "", Instant.parse("2026-12-31T10:00:00Z"), MessageKind.Photo)

    private fun photos() = RevealedPhotos({ saved }, { saved = it })

    @Test
    fun aReceivedPhotoIsHiddenUntilRevealedAndMineNever() {
        val photos = photos()
        assertTrue(photos.hides(received, "moi"))
        assertFalse(photos.hides(received.copy(senderId = "moi"), "moi"))
        photos.reveal("p1")
        assertFalse(photos.hides(received, "moi"))
        assertTrue(photos.hides(received.copy(id = "p2"), "moi"))
    }

    @Test
    fun theChoiceSurvivesARestartAndSignOutForgetsIt() {
        photos().reveal("p1")
        val restarted = photos()
        assertFalse(restarted.hides(received, "moi"))
        restarted.clear()
        assertNull(saved)
        assertTrue(photos().hides(received, "moi"))
    }

    @Test
    fun onlyTheLatestOnesAreKept() {
        val photos = photos()
        repeat(MAX_REVEALED + 1) { photos.reveal("n$it") }
        assertFalse("n0" in photos)
        assertTrue("n1" in photos())
        assertTrue("n$MAX_REVEALED" in photos())
    }

    @Test
    fun withoutStorageAPhotoCanStillBeRevealed() {
        val photos = RevealedPhotos({ error("pas prêt") }, { error("pas prêt") })
        assertTrue(photos.hides(received, "moi"))
        photos.reveal("p1")
        assertFalse(photos.hides(received, "moi"))
    }
}
