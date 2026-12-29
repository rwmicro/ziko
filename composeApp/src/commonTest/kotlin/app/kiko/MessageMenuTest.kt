package app.kiko

import app.kiko.chats.MenuContext
import app.kiko.chats.MessageAction
import app.kiko.chats.MessageAction.Copy
import app.kiko.chats.MessageAction.Correct
import app.kiko.chats.MessageAction.Delete
import app.kiko.chats.MessageAction.Edit
import app.kiko.chats.MessageAction.Keep
import app.kiko.chats.MessageAction.Registers
import app.kiko.chats.MessageAction.Repeat
import app.kiko.chats.MessageAction.Reply
import app.kiko.chats.MessageAction.Retry
import app.kiko.chats.MessageAction.Translate
import app.kiko.chats.MessageAction.Unkeep
import app.kiko.chats.MessageAction.Words
import app.kiko.chats.menuMessageTop
import app.kiko.chats.messageActions
import app.kiko.data.ChatMessage
import app.kiko.data.MessageKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class MessageMenuTest {
    private val text = ChatMessage("a", "ayu", "ayu", "Halo", Instant.parse("2026-12-01T10:00:00Z"))
    private val theirs = MenuContext(mine = false, accepted = true, canTranslate = true, canRegisters = true)
    private val mine = theirs.copy(mine = true, canEdit = true)

    private fun check(expected: List<MessageAction>, m: ChatMessage, ctx: MenuContext) =
        assertEquals(expected, messageActions(m, ctx))

    @Test
    fun aMessageOffersWhatMakesSenseForItsAuthor() {
        check(listOf(Reply, Copy, Keep, Translate, Correct, Words, Registers), text, theirs)
        check(listOf(Reply, Copy, Keep, Edit, Delete, Translate, Registers), text, mine)
        check(listOf(Reply, Copy, Unkeep, Translate, Correct, Words, Registers), text, theirs.copy(kept = true))
    }

    @Test
    fun voicePhotoAndCallHaveNoTextActions() {
        val voice = text.copy(kind = MessageKind.Voice, mediaPath = "ayu/a.m4a")
        check(listOf(Reply, Keep, Repeat), voice, theirs)
        check(listOf(Reply, Keep, Delete), voice.copy(kind = MessageKind.Photo), mine.copy(canEdit = false))
        check(listOf(Reply), text.copy(kind = MessageKind.CallProposal), mine.copy(canEdit = false))
    }

    @Test
    fun aRequestCanOnlyBeRead() {
        check(listOf(Copy, Keep, Translate, Words), text, theirs.copy(accepted = false))
    }

    @Test
    fun whatNeverLeftCanBeSentAgainOrForgotten() {
        check(listOf(Retry, Copy, Delete), text.copy(failed = true), mine.copy(canEdit = false))
        check(listOf(Copy), text.copy(pending = true), mine.copy(canEdit = false))
    }

    @Test
    fun aDeletedMessageHasNoMenu() {
        val deleted = text.copy(kind = MessageKind.Photo, mediaPath = "ayu/a.jpg").asDeleted()
        assertTrue(deleted.deleted)
        assertFalse(text.deleted)
        check(emptyList(), deleted, mine)
    }

    @Test
    fun theMenuStaysOnScreen() {
        // Au milieu : le message ne bouge pas.
        assertEquals(400, menuMessageTop(wanted = 400, message = 60, above = 60, below = 300, height = 800))
        // En bas : il remonte pour laisser la place aux actions. En haut : il descend sous les réactions.
        assertEquals(440, menuMessageTop(wanted = 700, message = 60, above = 60, below = 300, height = 800))
        assertEquals(60, menuMessageTop(wanted = -20, message = 60, above = 60, below = 300, height = 800))
        // Trop petit pour tout : les réactions restent visibles.
        assertEquals(60, menuMessageTop(wanted = 200, message = 60, above = 60, below = 300, height = 350))
    }
}
