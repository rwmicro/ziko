package app.kiko

import app.kiko.chats.ChatFeedItem
import app.kiko.chats.groupChatItems
import app.kiko.data.AccountException
import app.kiko.data.ChatMessage
import app.kiko.data.DemoMeService
import app.kiko.data.DemoPartnerService
import app.kiko.data.DemoProfileService
import app.kiko.data.LearningLanguage
import app.kiko.data.MessageKind
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalTime::class)
class AccountSettingsTest {

    @Test
    fun addingNativeAndLearningLanguagesUpdatesMeSummaryAndPublicProfileCard() = runTest {
        val profileService = DemoProfileService()
        val meService = DemoMeService()
        val partnerService = DemoPartnerService()

        val original = profileService.editableProfile()
        try {
            val learnings = listOf(
                LearningLanguage("id", "B1"),
                LearningLanguage("ja", "A1"),
                LearningLanguage("es", "C1"),
            )
            profileService.saveEditableProfile(
                original.copy(
                    nativeLanguages = setOf("fr", "en", "ar"),
                    learning = "id",
                    level = "B1",
                    learningLanguages = learnings,
                ),
            )

            val summary = meService.summary()
            assertEquals(listOf("fr", "en", "ar"), summary.nativeLanguages)
            assertEquals(learnings, summary.allLearningLanguages)

            val card = partnerService.myCard()
            assertEquals(listOf("fr", "en", "ar"), card.allNativeLanguages)
            assertEquals(learnings, card.allLearningLanguages)
        } finally {
            profileService.saveEditableProfile(original)
        }
    }

    @Test
    fun groupChatItemsBundlesConsecutivePhotosFromSameSender() {
        val t0 = Instant.parse("2026-12-17T10:00:00Z")
        fun msg(id: String, sender: String, kind: MessageKind, at: Instant): ChatMessage {
            val mediaPath = if (kind == MessageKind.Photo) "$id.jpg" else null
            return ChatMessage(id, "c1", sender, "", at, kind = kind, mediaPath = mediaPath)
        }

        val items = groupChatItems(
            listOf(
                msg("1", "me", MessageKind.Text, t0),
                msg("2", "me", MessageKind.Photo, t0 + 10.seconds),
                msg("3", "me", MessageKind.Photo, t0 + 25.seconds),
                msg("4", "me", MessageKind.Photo, t0 + 40.seconds),
                msg("5", "ayu", MessageKind.Photo, t0 + 50.seconds),
                msg("6", "ayu", MessageKind.Photo, t0 + 5.minutes),
            ),
        )
        assertEquals(4, items.size)
        assertTrue(items[0] is ChatFeedItem.Single)
        val group = items[1] as ChatFeedItem.PhotoGroup
        assertEquals(listOf("2", "3", "4"), group.messages.map { it.id })
        assertTrue(items[2] is ChatFeedItem.Single)
        assertTrue(items[3] is ChatFeedItem.Single)
    }

    @Test
    fun updateEmailValidatesFormatAndRejectsDuplicate() = runTest {
        val service = DemoProfileService()
        val initial = service.accountSecurityInfo()
        assertEquals("martin@exemple.fr", initial.email)
        assertTrue(initial.hasEmailPassword)

        assertFailsWith<AccountException> { service.updateEmail("pas-un-email") }
        assertFailsWith<AccountException> { service.updateEmail("MARTIN@EXEMPLE.FR") }

        service.updateEmail("  nouveau@kiko.app  ")
        assertEquals("nouveau@kiko.app", service.accountSecurityInfo().email)
    }

    @Test
    fun updatePasswordValidatesRulesAndDifferentFromCurrent() = runTest {
        val service = DemoProfileService()

        // Trop court ou sans minuscule, majuscule et chiffre
        assertFailsWith<AccountException> { service.updatePassword("ancien123", "court1") }
        assertFailsWith<AccountException> { service.updatePassword("ancien123", "SansChiffres") }
        assertFailsWith<AccountException> { service.updatePassword("ancien123", "1234567890") }

        // Identique au mot de passe actuel
        assertFailsWith<AccountException> { service.updatePassword("Secret12345", "Secret12345") }

        // Valide
        service.updatePassword("ancien123", "Nouveau4567")
        service.sendPasswordResetEmail()
    }
}
