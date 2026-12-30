@file:OptIn(ExperimentalTime::class)

package app.kiko

import app.kiko.data.DemoPartnerService
import app.kiko.data.Partner
import app.kiko.data.partnerMessage
import app.kiko.i18n.setUiLanguage
import app.kiko.i18n.ui
import app.kiko.partners.Availability
import app.kiko.partners.PartnerFilter
import app.kiko.partners.PartnerSheetFilter
import app.kiko.partners.PartnersLoad
import app.kiko.partners.PartnersViewModel
import app.kiko.partners.clockAt
import app.kiko.partners.filtered
import app.kiko.partners.icebreakersFor
import app.kiko.partners.isAvailableNow
import app.kiko.partners.isOnline
import app.kiko.partners.localClock
import app.kiko.partners.metaLine
import app.kiko.partners.partnerPicks
import app.kiko.partners.textIn
import app.kiko.resources.Res
import app.kiko.resources.err_already_greeted
import app.kiko.resources.err_partner_migration
import app.kiko.ui.components.KikoTimeOfDay
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

class PartnersTest {
    /** Les textes attendus ici sont en français, quelle que soit la langue de la machine. */
    @BeforeTest
    fun inFrench() = setUiLanguage("fr")

    private val now = Instant.parse("2026-11-18T15:00:00Z")

    private fun partner(
        name: String,
        city: String? = "Bandung",
        common: List<String> = emptyList(),
        verified: Boolean = false,
        lastSeen: Instant? = null,
    ) = Partner(
        id = name, firstName = name, age = 25, city = city, countryCode = null, timeZone = "UTC",
        verified = verified, lastSeen = lastSeen, nativeLanguage = "id", learningLanguage = "fr",
        learningLevel = "B1", correction = "all", interests = common + "Foot", commonInterests = common,
    )

    @Test
    fun clockShowsTimeAndMomentOfDay() {
        assertEquals("06:05", clockAt(6, 5).time)
        assertEquals(KikoTimeOfDay.Dawn, clockAt(6, 5).moment)
        assertEquals(KikoTimeOfDay.Day, clockAt(12, 0).moment)
        assertEquals(KikoTimeOfDay.Dusk, clockAt(19, 30).moment)
        assertEquals(KikoTimeOfDay.Night, clockAt(23, 59).moment)
        assertEquals(KikoTimeOfDay.Night, clockAt(2, 0).moment)
        assertEquals("15:00", localClock("UTC", now)?.time)
        assertEquals(null, localClock("Pas/UnFuseau", now))
    }

    @Test
    fun metaLineHidesMissingCity() {
        assertEquals("Bandung · français B1", partner("Ayu").metaLine())
        assertEquals("français B1", partner("Rina", city = null).metaLine())
    }

    @Test
    fun onlineMeansActiveInTheLastFiveMinutes() {
        assertTrue(partner("Ayu", lastSeen = now - 2.minutes).isOnline(now))
        assertFalse(partner("Ayu", lastSeen = now - 10.minutes).isOnline(now))
        assertFalse(partner("Ayu").isOnline(now))
    }

    @Test
    fun filtersAndSearch() {
        val list = listOf(
            partner("Ayu", common = listOf("Cinéma"), lastSeen = now),
            partner("Budi", city = "Jakarta", verified = true),
            partner("Rina", city = null),
        )
        assertEquals(listOf("Ayu"), list.filtered(PartnerFilter.Common, "", now).map { it.firstName })
        assertEquals(listOf("Ayu"), list.filtered(PartnerFilter.Online, "", now).map { it.firstName })
        assertEquals(listOf("Budi"), list.filtered(PartnerFilter.Verified, "", now).map { it.firstName })
        assertEquals(listOf("Budi"), list.filtered(PartnerFilter.All, "jakar", now).map { it.firstName })
        assertEquals(listOf("Ayu"), list.filtered(PartnerFilter.All, "ciné", now).map { it.firstName })
        assertEquals(3, list.filtered(PartnerFilter.All, "  ", now).size)
        // La recherche trouve aussi la langue parlée (maquette 10).
        assertEquals(3, list.filtered(PartnerFilter.All, "indon", now).size)
    }

    @Test
    fun availabilityIsSeenFromMyTimeZone() {
        val paris = TimeZone.of("Europe/Paris")
        val list = listOf(
            partner("Ayu").copy(timeZone = "Asia/Jakarta"),
            partner("Tom").copy(timeZone = "Europe/London"),
            partner("Ken").copy(timeZone = "Asia/Tokyo"),
        )
        fun names(vararg slots: Availability): List<String> {
            val filter = PartnerSheetFilter(availability = slots.toSet())
            return list.filter { filter.matches(it, now, paris) }.map { it.firstName }
        }
        assertEquals(listOf("Tom"), names(Availability.Evenings))
        assertEquals(listOf("Tom"), names(Availability.NearZone))
        assertEquals(listOf("Ayu", "Tom"), names(Availability.Weekend))
        assertEquals(listOf("Ayu", "Tom", "Ken"), names())
    }

    @Test
    fun icebreakersStartWithCommonInterests() {
        val ideas = icebreakersFor(listOf("Cuisine", "Inconnu"))
        assertEquals("Cuisine", ideas.first().topic)
        assertTrue(ideas.drop(1).all { it.topic == null })
        assertTrue(ideas.all { it.text.keys == setOf("fr", "id") })
        assertEquals(ideas.first().textIn("fr"), ideas.first().textIn("es"))
    }

    @Test
    fun icebreakersOfTheTeamComeBeforeTheGeneralOnes() {
        val ideas = icebreakersFor(listOf("Cuisine"), listOf(mapOf("fr" to "Ta chanson ?", "id" to "Lagumu?")))
        assertEquals("Cuisine", ideas[0].topic)
        assertEquals("Lagumu?", ideas[1].textIn("id"))
        assertTrue(ideas.size > 2)
    }

    @Test
    fun greetingErrorsBecomeReadableSentences() {
        assertEquals(
            Res.string.err_already_greeted.ui(),
            partnerMessage(Exception("P0001: already greeted")),
        )
        assertEquals(
            Res.string.err_partner_migration.ui(),
            partnerMessage(Exception("Could not find the function public.partner_suggestions")),
        )
    }

    @Test
    fun availableNowMeansOnlineAndAwake() {
        assertTrue(partner("Ayu", lastSeen = now).isAvailableNow(now))
        assertFalse(partner("Ayu", lastSeen = now - 90.minutes).isAvailableNow(now))
        val night = Instant.parse("2026-11-18T03:00:00Z")
        assertFalse(partner("Ayu", lastSeen = night).isAvailableNow(night))
    }

    @Test
    fun picksPutAvailablePeopleFirstThenCommonInterests() {
        val people =
            listOf(
                partner("Loin", common = listOf("Art", "Musique", "Cuisine")),
                partner("Ayu", common = listOf("Art"), lastSeen = now),
                partner("Budi", common = listOf("Art", "Musique"), lastSeen = now),
                partner("Sari"),
            )
        assertEquals(listOf("Budi", "Ayu", "Loin"), partnerPicks(people, now).map { it.firstName })
        assertEquals(emptyList(), partnerPicks(emptyList(), now))
    }

    @Test
    fun partnersViewModelManagesStateAndRemovesGreetedPartner() = runTest {
        val vm = PartnersViewModel(DemoPartnerService(), this)
        testScheduler.advanceUntilIdle()
        val loadState = vm.uiState.value.load
        assertTrue(loadState is PartnersLoad.Ready)
        val initialCount = loadState.partners.size
        assertTrue(initialCount > 0)

        // Filters management
        assertFalse(vm.uiState.value.isFilterOpen)
        vm.openFilters()
        assertTrue(vm.uiState.value.isFilterOpen)
        vm.closeFilters()
        assertFalse(vm.uiState.value.isFilterOpen)

        // Greeting lifecycle and removal
        val firstPartner = loadState.partners.first()
        vm.startGreeting(firstPartner)
        assertEquals(firstPartner, vm.uiState.value.greetingPartner)

        vm.onGreetedSuccess(firstPartner.id)
        assertEquals(null, vm.uiState.value.greetingPartner)
        val afterGreetState = vm.uiState.value.load as PartnersLoad.Ready
        assertEquals(initialCount - 1, afterGreetState.partners.size)
        assertFalse(afterGreetState.partners.any { it.id == firstPartner.id })

        // Toast management
        vm.showToast("Test toast")
        assertEquals("Test toast", vm.uiState.value.toastMessage)
        vm.dismissToast()
        assertEquals(null, vm.uiState.value.toastMessage)
    }
}
