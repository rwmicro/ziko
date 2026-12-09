package app.kiko

import app.kiko.data.GREETING_LIMIT_MESSAGE
import app.kiko.data.GREETING_SPAM_MESSAGE
import app.kiko.data.partnerMessage
import app.kiko.i18n.ui
import app.kiko.main.shouldWarnStreak
import app.kiko.notifications.WidgetStreak
import app.kiko.plus.GiftLength
import app.kiko.plus.PlusPlan
import app.kiko.plus.PlusProducts
import app.kiko.plus.PlusRow
import app.kiko.plus.StoreProduct
import app.kiko.plus.offersFrom
import app.kiko.plus.perksMessage
import app.kiko.plus.plusMessage
import app.kiko.plus.statusFrom
import app.kiko.resources.Res
import app.kiko.resources.err_no_freezes
import app.kiko.resources.err_plus_other_account
import app.kiko.resources.offer_per_year
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone

class PlusStoreTest {
    private val euros: (Long, String) -> String = { micros, _ ->
        val cents = (micros + 5_000) / 10_000
        "${cents / 100},${(cents % 100).toString().padStart(2, '0')} €"
    }

    private fun product(
        id: String,
        price: String,
        micros: Long,
        trial: Int = 0,
    ) = StoreProduct(id, price, micros, "EUR", trial)

    @Test
    fun offersComeFromStorePrices() {
        val offers =
            offersFrom(
                listOf(
                    product(PlusProducts.YEARLY, "35,88 €", 35_880_000, trial = 7),
                    product(PlusProducts.MONTHLY, "5,99 €", 5_990_000),
                    product(PlusProducts.DUO, "53,88 €", 53_880_000),
                    product(PlusProducts.GIFT_THREE_MONTHS, "12,99 €", 12_990_000),
                ),
                euros,
            )!!
        val yearly = offers.offer(PlusPlan.Yearly)!!
        assertEquals("2,99 €", yearly.perMonth)
        assertEquals(Res.string.offer_per_year.ui("35,88 €"), yearly.detail)
        assertEquals("−50 %", yearly.badge)
        assertEquals("2,25 €", offers.offer(PlusPlan.Duo)!!.perMonth)
        assertEquals(7, offers.trialDays)
        assertEquals(listOf(GiftLength.ThreeMonths), offers.gifts.map { it.length })
    }

    @Test
    fun noPlanOnSaleMeansNoOffers() {
        assertNull(offersFrom(listOf(product(PlusProducts.GIFT_ONE_MONTH, "4,99 €", 4_990_000)), euros))
    }

    @Test
    fun statusFromServer() {
        val trial =
            statusFrom(
                PlusRow(
                    active = true,
                    plan = "yearly",
                    status = "trial",
                    trialEndsAt = "2026-12-10T08:00:00+00:00",
                    renewsAt = "2026-12-10T08:00:00+00:00",
                    renewalPrice = "35,88 €",
                    memberSince = "2026-12-03",
                    memberNumber = 4812,
                ),
                TimeZone.UTC,
            )
        assertTrue(trial.isMember)
        assertEquals(PlusPlan.Yearly, trial.plan)
        assertEquals(LocalDate(2026, 12, 10), trial.trialEndsAt)
        assertEquals(LocalDate(2026, 12, 3), trial.memberSince)
        assertEquals(4812, trial.memberNumber)

        val giftRow =
            PlusRow(active = true, plan = "monthly", status = "active", expiresAt = "2027-03-03T10:00:00.123+00:00")
        val gift = statusFrom(giftRow, TimeZone.UTC)
        assertNull(gift.trialEndsAt)
        assertEquals(LocalDate(2027, 3, 3), gift.renewsAt)

        val none = statusFrom(PlusRow(), TimeZone.UTC)
        assertFalse(none.isMember)
    }

    @Test
    fun serverRefusalsReadClearly() {
        assertEquals(
            Res.string.err_plus_other_account.ui(),
            plusMessage(Exception("{\"error\":\"receipt belongs to another account\"}")),
        )
        assertEquals(Res.string.err_no_freezes.ui(), perksMessage(Exception("P0001: no freezes left")))
        assertEquals(GREETING_LIMIT_MESSAGE, partnerMessage(Exception("P0001: free greeting limit")))
        assertEquals(GREETING_SPAM_MESSAGE, partnerMessage(Exception("P0001: too many greetings")))
    }

    @Test
    fun streakWarningOncePerEvening() {
        val streak = WidgetStreak("c1", "Ayu", 12, waitingForMe = true)
        val evening = LocalDateTime(2026, 12, 3, 21, 5)
        assertTrue(shouldWarnStreak(streak, evening, null))
        assertFalse(shouldWarnStreak(streak, evening, "2026-12-03"))
        assertTrue(shouldWarnStreak(streak, evening, "2026-12-02"))
        assertFalse(shouldWarnStreak(streak, LocalDateTime(2026, 12, 3, 20, 59), null))
        assertFalse(shouldWarnStreak(streak.copy(waitingForMe = false), evening, null))
        assertFalse(shouldWarnStreak(streak.copy(days = 1), evening, null))
        assertFalse(shouldWarnStreak(null, evening, null))
    }
}
