package app.kiko

import app.kiko.chats.MENU_ROWS
import app.kiko.chats.MenuContext
import app.kiko.chats.MenuPages
import app.kiko.chats.MessageAction
import app.kiko.chats.MessageAction.Copy
import app.kiko.chats.MessageAction.Correct
import app.kiko.chats.MessageAction.Delete
import app.kiko.chats.MessageAction.Edit
import app.kiko.chats.MessageAction.Keep
import app.kiko.chats.MessageAction.Registers
import app.kiko.chats.MessageAction.Repeat
import app.kiko.chats.MessageAction.Reply
import app.kiko.chats.MessageAction.Report
import app.kiko.chats.MessageAction.Retry
import app.kiko.chats.MessageAction.Translate
import app.kiko.chats.MessageAction.Unkeep
import app.kiko.chats.MessageAction.Words
import app.kiko.chats.menuMessageTop
import app.kiko.chats.menuPages
import app.kiko.chats.messageActions
import app.kiko.chats.quickReactions
import app.kiko.data.ChatMessage
import app.kiko.data.MessageKind
import app.kiko.data.MessageReactions
import app.kiko.data.MoreReactions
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

    private fun checkPages(first: List<MessageAction>, more: List<MessageAction>, m: ChatMessage, ctx: MenuContext) =
        assertEquals(MenuPages(first, more), menuPages(messageActions(m, ctx)))

    @Test
    fun aMessageOffersWhatMakesSenseForItsAuthor() {
        check(listOf(Reply, Translate, Correct, Copy, Keep, Words, Registers, Report), text, theirs)
        check(listOf(Reply, Translate, Copy, Keep, Edit, Delete, Registers), text, mine)
        check(listOf(Reply, Translate, Correct, Copy, Unkeep, Words, Registers, Report), text, theirs.copy(kept = true))
    }

    @Test
    fun voicePhotoAndCallHaveNoTextActions() {
        val voice = text.copy(kind = MessageKind.Voice, mediaPath = "ayu/a.m4a")
        check(listOf(Reply, Repeat, Keep, Report), voice, theirs)
        check(listOf(Reply, Keep, Delete), voice.copy(kind = MessageKind.Photo), mine.copy(canEdit = false))
        check(listOf(Reply), text.copy(kind = MessageKind.CallProposal), mine.copy(canEdit = false))
    }

    @Test
    fun aRequestCanOnlyBeReadOrReported() {
        check(listOf(Translate, Copy, Keep, Words, Report), text, theirs.copy(accepted = false))
    }

    @Test
    fun theMenuStaysShort() {
        checkPages(listOf(Reply, Translate, Correct, Copy, Keep), listOf(Words, Registers, Report), text, theirs)
        // Modifier et Supprimer s'ajoutent sur les miens : Garder passe derrière « Plus… ».
        checkPages(listOf(Reply, Translate, Copy, Edit, Delete), listOf(Keep, Registers), text, mine)
        val kept = mine.copy(kept = true)
        checkPages(listOf(Reply, Translate, Copy, Edit, Delete), listOf(Unkeep, Registers), text, kept)
        // Une seule action derrière « Plus… » : autant la montrer.
        val late = mine.copy(canEdit = false)
        checkPages(listOf(Reply, Translate, Copy, Keep, Delete, Registers), emptyList(), text, late)
        for (ctx in listOf(theirs, mine, late, theirs.copy(accepted = false))) {
            val pages = menuPages(messageActions(text, ctx))
            assertTrue(pages.first.size + (if (pages.more.isEmpty()) 0 else 1) <= MENU_ROWS)
            assertEquals(messageActions(text, ctx).toSet(), (pages.first + pages.more).toSet())
        }
    }

    @Test
    fun myReactionIsAlwaysInTheBar() {
        assertEquals(MessageReactions, quickReactions(null))
        assertEquals(MessageReactions, quickReactions("👏"))
        assertEquals(MessageReactions.dropLast(1) + "🔥", quickReactions("🔥"))
        assertEquals(MessageReactions.size + MoreReactions.size, (MessageReactions + MoreReactions).toSet().size)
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
