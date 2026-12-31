package app.kiko

import app.kiko.data.AvailabilityDay
import app.kiko.data.AvailabilityRange
import app.kiko.data.CommonCallSlot
import app.kiko.data.DemoGoldenSlotService
import app.kiko.data.GoldenSlotChoice
import app.kiko.data.GoldenSlotResult
import app.kiko.data.isValidAvailabilityRange
import app.kiko.data.sanitizeGoldenResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class GoldenSlotTest {
    @Test
    fun availabilityRangeValidationChecksFormatAndOrder() {
        assertTrue(isValidAvailabilityRange(AvailabilityRange(AvailabilityDay.Lun, "08:00", "12:00")))
        assertTrue(isValidAvailabilityRange(AvailabilityRange(AvailabilityDay.Ven, "22:00", "23:59")))
        assertFalse(isValidAvailabilityRange(AvailabilityRange(AvailabilityDay.Lun, "18:00", "18:00")))
        assertFalse(isValidAvailabilityRange(AvailabilityRange(AvailabilityDay.Lun, "22:00", "18:00")))
        assertFalse(isValidAvailabilityRange(AvailabilityRange(AvailabilityDay.Lun, "25:00", "23:00")))
        assertFalse(isValidAvailabilityRange(AvailabilityRange(AvailabilityDay.Lun, "8:00", "12:00")))
    }

    @Test
    fun sanitizeGoldenResultFiltersInvalidIdsDurationsAndCapsAtThree() {
        val slots = listOf(
            CommonCallSlot(
                "c1", "2026-12-15T12:00:00Z", "2026-12-15T13:30:00Z", 90,
                "2026-12-15", "13:00", "14:30", "2026-12-15", "19:00", "20:30",
            ),
            CommonCallSlot(
                "c2", "2026-12-17T11:30:00Z", "2026-12-17T11:50:00Z", 20,
                "2026-12-17", "12:30", "12:50", "2026-12-17", "18:30", "18:50",
            ),
            CommonCallSlot(
                "c3", "2026-12-19T09:00:00Z", "2026-12-19T10:30:00Z", 90,
                "2026-12-19", "10:00", "11:30", "2026-12-19", "16:00", "17:30",
            ),
            CommonCallSlot(
                "c4", "2026-12-20T16:00:00Z", "2026-12-20T17:00:00Z", 60,
                "2026-12-20", "17:00", "18:00", "2026-12-20", "23:00", "00:00",
            ),
        )
        val raw = GoldenSlotResult(
            slots = slots,
            choix = listOf(
                GoldenSlotChoice("unknown", 30, "Inexistant"),
                GoldenSlotChoice("c2", 30, "Trop long pour c2 (20 min)"),
                GoldenSlotChoice("c1", 30, "Votre horaire habituel."),
                GoldenSlotChoice("c1", 45, "Doublon ignoré."),
                GoldenSlotChoice("c2", 15, "Court mais confortable."),
                GoldenSlotChoice("c3", 45, "Samedi, 45 min."),
                GoldenSlotChoice("c4", 30, "Quatrième choix ignoré."),
            ),
        )
        val cleaned = sanitizeGoldenResult(raw)
        assertEquals(listOf("c1", "c2", "c3"), cleaned.choix.map { it.id })
        assertEquals(listOf(30, 15, 45), cleaned.choix.map { it.dureeMin })
    }

    @Test
    fun demoParseAvailabilityHandlesPromptAExample() = runTest {
        val svc = DemoGoldenSlotService()
        val parsed = svc.parseAvailability(
            phrase = "Le soir en semaine sauf le mercredi, et le samedi matin. Pas avant 19 h.",
            timeZone = "Europe/Paris",
            uiLanguage = "fr",
        )
        assertNull(parsed.aPreciser)
        assertEquals(
            listOf(
                AvailabilityRange(AvailabilityDay.Lun, "19:00", "22:00"),
                AvailabilityRange(AvailabilityDay.Mar, "19:00", "22:00"),
                AvailabilityRange(AvailabilityDay.Jeu, "19:00", "22:00"),
                AvailabilityRange(AvailabilityDay.Ven, "19:00", "22:00"),
                AvailabilityRange(AvailabilityDay.Sam, "08:00", "12:00"),
            ),
            parsed.plages,
        )

        val vague = svc.parseAvailability(
            phrase = "quand j'ai le temps",
            timeZone = "Europe/Paris",
            uiLanguage = "fr",
        )
        assertNotNull(vague.aPreciser)
    }
}
