@file:OptIn(ExperimentalTime::class)

package app.kiko

import app.kiko.i18n.setUiLanguage
import app.kiko.i18n.ui
import app.kiko.plus.HIDDEN_VISITOR_NAME
import app.kiko.plus.ProfileVisitRow
import app.kiko.plus.hiddenVisitsLabel
import app.kiko.plus.visitLabel
import app.kiko.plus.visitsFrom
import app.kiko.resources.Res
import app.kiko.resources.visits_hidden_many
import app.kiko.resources.visits_hidden_one
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class ProfileVisitsTest {
    /** Les textes attendus ici sont en français, quelle que soit la langue de la machine. */
    @BeforeTest
    fun inFrench() = setUiLanguage("fr")

    private val paris = TimeZone.of("Europe/Paris")

    // Vendredi 4 décembre 2026, 21 h 30 à Paris.
    private val now = Instant.parse("2026-12-04T20:30:00Z")

    @Test
    fun labelsSayTheDay() {
        assertEquals("aujourd'hui", visitLabel(Instant.parse("2026-12-04T07:00:00Z"), now, paris))
        assertEquals("hier", visitLabel(Instant.parse("2026-12-03T22:00:00Z"), now, paris))
        assertEquals("lundi", visitLabel(Instant.parse("2026-11-30T12:00:00Z"), now, paris))
        assertEquals("samedi", visitLabel(Instant.parse("2026-11-28T12:00:00Z"), now, paris))
        // Vendredi dernier : « vendredi » se confondrait avec aujourd'hui.
        assertEquals("il y a 7 jours", visitLabel(Instant.parse("2026-11-27T22:00:00Z"), now, paris))
    }

    @Test
    fun labelsFollowTheLocalDay() {
        // Visite à 23 h 30 le 3 à Paris, déjà le 4 au matin à Jakarta ; lue le 4 à midi (Paris), 17 h (Jakarta).
        val lateEvening = Instant.parse("2026-12-03T22:30:00Z")
        val noon = Instant.parse("2026-12-04T11:00:00Z")
        assertEquals("hier", visitLabel(lateEvening, noon, paris))
        assertEquals("aujourd'hui", visitLabel(lateEvening, noon, TimeZone.of("Asia/Jakarta")))
    }

    @Test
    fun hiddenRowsStayAnonymous() {
        val visits =
            visitsFrom(
                listOf(
                    ProfileVisitRow("ayu-id", "Ayu", 25, "Jakarta", "2026-12-04T18:00:00Z"),
                    ProfileVisitRow(null, null, null, null, "2026-12-03T10:00:00Z", hidden = true),
                    ProfileVisitRow("budi-id", "Budi", 27, " ", "2026-11-30T10:00:00Z"),
                    ProfileVisitRow("x", "Rina", 30, null, "pas une date"),
                ),
                now,
                paris,
            )
        assertEquals(3, visits.size)
        val ayu = visits[0]
        assertEquals("Ayu", ayu.name)
        assertEquals("ayu-id", ayu.partnerId)
        assertEquals("aujourd'hui", ayu.whenLabel)
        assertFalse(ayu.hidden)
        val hidden = visits[1]
        assertTrue(hidden.hidden)
        assertEquals(HIDDEN_VISITOR_NAME, hidden.name)
        assertNull(hidden.partnerId)
        assertNull(hidden.age)
        assertEquals("hier", hidden.whenLabel)
        assertNull(visits[2].city)
    }

    @Test
    fun callToActionCountsHiddenVisits() {
        assertEquals(Res.string.visits_hidden_many.ui(3), hiddenVisitsLabel(3))
        assertEquals(Res.string.visits_hidden_one.ui(), hiddenVisitsLabel(1))
    }
}
