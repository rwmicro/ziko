@file:OptIn(ExperimentalTime::class)

package app.kiko

import app.kiko.chats.ChatFilter
import app.kiko.chats.SkyPeriod
import app.kiko.chats.callSlots
import app.kiko.chats.changedRanges
import app.kiko.chats.dayLabel
import app.kiko.chats.filtered
import app.kiko.chats.listPreview
import app.kiko.chats.listTime
import app.kiko.chats.preview
import app.kiko.chats.replaceWord
import app.kiko.chats.slotTitle
import app.kiko.chats.voiceDuration
import app.kiko.data.CallPayload
import app.kiko.data.ChatMessage
import app.kiko.data.Conversation
import app.kiko.data.ConversationStatus
import app.kiko.data.CorrectionPayload
import app.kiko.data.MessageKind
import app.kiko.data.VoicePayload
import app.kiko.data.call
import app.kiko.data.chatMessage
import app.kiko.data.correction
import app.kiko.data.encode
import app.kiko.data.mediaPath
import app.kiko.data.parseTimestamp
import app.kiko.i18n.UiText
import app.kiko.i18n.setUiLanguage
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.common_photo
import app.kiko.resources.common_voice_message
import app.kiko.resources.err_request_already_answered
import app.kiko.resources.preview_call_proposed
import app.kiko.resources.preview_corrected_you
import app.kiko.resources.preview_mine
import app.kiko.resources.preview_request_sent
import app.kiko.resources.preview_voice
import app.kiko.resources.preview_wants_to_talk
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class ChatsTest {
    /** Les textes attendus ici sont en français, quelle que soit la langue de la machine. */
    @BeforeTest
    fun inFrench() = setUiLanguage("fr")

    private val now = Instant.parse("2026-11-18T15:00:00Z") // un mercredi

    private fun conv(
        name: String,
        status: ConversationStatus = ConversationStatus.Accepted,
        byMe: Boolean = true,
        last: String? = "Halo",
        mine: Boolean = false,
        unread: Int = 0,
        kind: MessageKind = MessageKind.Text,
    ) = Conversation(
        id = name, status = status, requestedByMe = byMe, partnerId = name, partnerName = name,
        partnerVerified = false, partnerLastSeen = null, partnerTimeZone = "UTC", partnerNativeLanguage = "id",
        lastMessage = last, lastMessageMine = mine, lastActivity = now, unread = unread, lastMessageKind = kind,
    )

    @Test
    fun listTimeShowsHourThenYesterdayThenWeekdayThenDate() {
        val utc = TimeZone.UTC
        assertEquals("13:05", listTime(Instant.parse("2026-11-18T13:05:00Z"), now, utc))
        assertEquals("Hier", listTime(now - 1.days, now, utc))
        assertEquals("Lun.", listTime(now - 2.days, now, utc))
        assertEquals("04/11", listTime(now - 14.days, now, utc))
    }

    @Test
    fun dayLabels() {
        val today = LocalDate(2026, 11, 18)
        assertEquals("Aujourd'hui", dayLabel(today, today))
        assertEquals("Hier", dayLabel(LocalDate(2026, 11, 17), today))
        assertEquals("14 novembre", dayLabel(LocalDate(2026, 11, 14), today))
        assertEquals("2 janvier 2025", dayLabel(LocalDate(2025, 1, 2), today))
    }

    @Test
    fun previewsDependOnWhoWroteAndTheRequest() {
        assertEquals(
            Res.string.preview_wants_to_talk.ui(),
            conv("Sari", ConversationStatus.Requested, byMe = false).preview(),
        )
        assertEquals(
            Res.string.preview_request_sent.ui("Halo"),
            conv("Budi", ConversationStatus.Requested, byMe = true, mine = true).preview(),
        )
        assertEquals(Res.string.preview_mine.ui("Halo"), conv("Ayu", mine = true).preview())
        assertEquals(UiText.Plain("Halo"), conv("Ayu").preview())
    }

    @Test
    fun filters() {
        val list = listOf(
            conv("Ayu", unread = 2),
            conv("Sari", ConversationStatus.Requested, byMe = false, unread = 1),
            conv("Budi", ConversationStatus.Requested, byMe = true),
        )
        assertEquals(listOf("Ayu", "Sari"), list.filtered(ChatFilter.Unread, "").map { it.partnerName })
        assertEquals(listOf("Sari"), list.filtered(ChatFilter.Requests, "").map { it.partnerName })
        assertEquals(listOf("Budi"), list.filtered(ChatFilter.All, "bud").map { it.partnerName })
        // Les demandes reçues restent dans la ligne « Demandes », pas dans « Toutes ».
        assertEquals(listOf("Ayu", "Budi"), list.filtered(ChatFilter.All, "").map { it.partnerName })
        val more = listOf(
            conv("Ayu").copy(streak = 4),
            conv("Putri").copy(lastMessageKind = MessageKind.Correction),
            conv("Budi", ConversationStatus.Requested, byMe = true).copy(streak = 2),
        )
        assertEquals(listOf("Ayu"), more.filtered(ChatFilter.Streaks, "").map { it.partnerName })
        assertEquals(listOf("Putri"), more.filtered(ChatFilter.Corrections, "").map { it.partnerName })
    }

    @Test
    fun postgresTimestampsAreParsed() {
        val expected = Instant.parse("2026-11-18T15:00:00Z")
        assertEquals(expected, parseTimestamp("2026-11-18T15:00:00+00:00"))
        assertEquals(expected, parseTimestamp("2026-11-18 15:00:00+00"))
        assertEquals(expected + 0.hours, parseTimestamp("2026-11-18T15:00:00"))
        assertEquals(Instant.parse("2026-11-18T15:00:00.123456Z"), parseTimestamp("2026-11-18T15:00:00.123456+00:00"))
        assertNull(parseTimestamp("pas une date"))
    }

    @Test
    fun chatErrorsBecomeReadableSentences() {
        assertEquals(Res.string.err_request_already_answered.ui(), chatMessage(Exception("P0001: no pending request")))
    }

    @Test
    fun mediaAndCorrectionsHaveAReadablePreview() {
        assertEquals(
            Res.string.preview_mine.ui(Res.string.common_photo.ui()),
            conv("Ayu", last = null, mine = true, kind = MessageKind.Photo).preview(),
        )
        assertEquals(Res.string.common_voice_message.ui(), conv("Ayu", last = null, kind = MessageKind.Voice).preview())
        assertEquals("0:07", voiceDuration(7_400))
        assertEquals("2:00", voiceDuration(120_000))
    }

    @Test
    fun correctionsHighlightOnlyTheChangedWords() {
        val original = "Hier je suis allé au cinéma et j'ai regardé un film génial"
        val corrected = "Hier je suis allée au cinéma et j'ai vu un film génial"
        val changed = changedRanges(original, corrected).map { corrected.substring(it) }
        assertEquals(listOf("allée", "vu"), changed)
        val moved = "Saya sangat suka film itu."
        assertEquals(listOf("sangat"), changedRanges("Saya suka film itu sangat.", moved).map { moved.substring(it) })
        // Deux mots changés côte à côte forment un seul passage.
        val pair = "il est très bien"
        assertEquals(listOf("est très"), changedRanges("il a trop bien", pair).map { pair.substring(it) })
        assertEquals("Pero estoy cansado hoy.", replaceWord("Pero soy cansado hoy.", 1, "estoy"))
        assertEquals("Pero soy cansado hoy.", replaceWord("Pero soy cansado hoy.", 9, "x"))
    }

    @Test
    fun payloadsRoundTripAndBadOnesFallBackToText() {
        val fix = CorrectionPayload(
            "soy cansado",
            "estoy cansado",
            "État passager",
            listOf(CorrectionPayload.TagGrammar),
        )
        val m = ChatMessage("1", "c", "a", fix.encode(), now, MessageKind.Correction, replyToId = "0")
        assertEquals(fix, m.correction())
        assertTrue(fix.important)
        assertEquals(false, CorrectionPayload("a", "b", tags = listOf(CorrectionPayload.TagNatural)).important)
        assertNull(m.copy(body = "pas du json").correction())
        assertNull(m.copy(kind = MessageKind.Text).correction())
        val call = ChatMessage("2", "c", "a", CallPayload(at = now.toString()).encode(), now, MessageKind.CallProposal)
        assertEquals(now, call.call()?.time)
        assertNull(call.copy(body = "{}").call())
        assertEquals("conv/msg.m4a", mediaPath("conv", "msg", "m4a"))
    }

    @Test
    fun callSlotsFallWhenBothAreAwake() {
        val paris = TimeZone.of("Europe/Paris")
        val jakarta = TimeZone.of("Asia/Jakarta")
        val slots = callSlots(now, paris, jakarta)
        assertEquals(3, slots.size)
        slots.forEach {
            assertTrue(it.toLocalDateTime(paris).hour in 8..21, "réveillé à Paris")
            assertTrue(it.toLocalDateTime(jakarta).hour in 8..21, "réveillé à Jakarta")
            assertTrue(it > now)
        }
        // Mercredi 15 h UTC = 16 h à Paris = 22 h à Jakarta : rien ce soir, demain midi chez moi (18 h chez elle).
        assertEquals("Demain · 12:00", slotTitle(slots.first(), now, paris))
    }

    @Test
    fun skyFollowsTheHour() {
        assertEquals(SkyPeriod.Night, SkyPeriod.at(23))
        assertEquals(SkyPeriod.Night, SkyPeriod.at(4))
        assertEquals(SkyPeriod.Dawn, SkyPeriod.at(6))
        assertEquals(SkyPeriod.Day, SkyPeriod.at(12))
        assertEquals(SkyPeriod.Dusk, SkyPeriod.at(19))
    }

    @Test
    fun listPreviewSaysWhatHappened() {
        val now = Instant.parse("2026-12-11T10:00:00Z")
        val fixed = "Saya sudah tinggal di Lyon selama lima tahun."
        val correction = CorrectionPayload("Saya sudah tinggal di Lyon sejak lima tahun.", fixed).encode()
        assertEquals(
            Res.string.preview_corrected_you.ui(fixed),
            conv("Nadia", last = correction, kind = MessageKind.Correction).listPreview(now, TimeZone.UTC),
        )
        assertEquals(
            Res.string.preview_mine.ui(Res.string.preview_voice.ui("0:24")),
            conv("Maya", last = VoicePayload(24_000).encode(), mine = true, kind = MessageKind.Voice)
                .listPreview(now, TimeZone.UTC),
        )
        val call = CallPayload(at = "2026-12-12T19:00:00Z").encode()
        assertEquals(
            Res.string.preview_call_proposed.ui(slotTitle(Instant.parse("2026-12-12T19:00:00Z"), now, TimeZone.UTC)),
            conv("Ayu", last = call, kind = MessageKind.CallProposal).listPreview(now, TimeZone.UTC),
        )
        assertEquals(UiText.Plain("Halo"), conv("Ayu").listPreview(now, TimeZone.UTC))
    }

    @Test
    fun aStreakIsInDangerUntilBothHaveWrittenToday() {
        assertTrue(conv("Putri").copy(streak = 2, streakSafeToday = false).streakInDanger)
        assertFalse(conv("Putri").copy(streak = 2).streakInDanger)
        assertFalse(conv("Budi", ConversationStatus.Requested).copy(streak = 2, streakSafeToday = false).streakInDanger)
    }
}
