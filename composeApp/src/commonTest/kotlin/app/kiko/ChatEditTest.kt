package app.kiko

import app.kiko.chats.canStillEdit
import app.kiko.chats.feedIndexOf
import app.kiko.chats.groupChatItems
import app.kiko.data.ChatMessage
import app.kiko.data.MessageKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class ChatEditTest {
    private val now = Instant.parse("2026-12-01T10:00:00Z")
    private val mine = ChatMessage("a", "ayu", "moi", "Halo", now - 59.minutes)

    @Test
    fun onlyMyRecentTextsCanBeEdited() {
        assertTrue(mine.canStillEdit("moi", now))
        assertFalse(mine.canStillEdit("moi", now + 1.minutes))
        assertFalse(mine.copy(senderId = "ayu").canStillEdit("moi", now))
        assertFalse(mine.copy(senderId = null).canStillEdit(null, now))
        assertFalse(mine.copy(kind = MessageKind.Voice).canStillEdit("moi", now))
        assertFalse(mine.copy(pending = true).canStillEdit("moi", now))
    }

    @Test
    fun theFoundMessageIsAfterTheIntroAndTheDayLabels() {
        val days = listOf(listOf("a", "b"), listOf("c")).map { ids -> groupChatItems(ids.map { mine.copy(id = it) }) }
        // 0 introduction, 1 jour, 2 a, 3 b, 4 jour, 5 c
        assertEquals(2, feedIndexOf(days, "a"))
        assertEquals(5, feedIndexOf(days, "c"))
        assertNull(feedIndexOf(days, "z"))
    }
}
