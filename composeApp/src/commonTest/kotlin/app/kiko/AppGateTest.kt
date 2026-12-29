package app.kiko

import app.kiko.data.AppBanner
import app.kiko.data.AppConfig
import app.kiko.data.AppGate
import app.kiko.data.AppSwitches
import app.kiko.data.AppVersionRange
import app.kiko.data.appGate
import app.kiko.data.isOlderThan
import app.kiko.onboarding.InterestChoices
import app.kiko.onboarding.interestChoices
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.test.runTest

class AppGateTest {
    private val server =
        """{"switches":{"signups":true,"signups_id":false,"video":true,"photos":false,"maintenance":false},
            "maintenance_message":"Petite pause","limits":{"calls":10},"banner":null,
            "versions":{"android":{"min":"0.3.0","latest":"0.4.0"},"ios":{"min":"0.2.0","latest":"0.2.0"}}}"""

    @Test
    fun versionsCompareAsNumbers() {
        assertTrue(isOlderThan("0.9.0", "0.10.0"))
        assertTrue(isOlderThan("0.2", "0.2.1"))
        assertFalse(isOlderThan("0.2.0", "0.2"))
        assertFalse(isOlderThan("1.0.0", "0.9.9"))
        assertFalse(isOlderThan("0.2.0-beta", "0.2.0"))
    }

    @Test
    fun anUnreadableVersionNeverBlocks() {
        for (version in listOf("web", "?", "")) assertFalse(isOlderThan(version, "9.0.0"), version)
        assertFalse(isOlderThan("0.2.0", "v9"))
    }

    @Test
    fun eachPlatformHasItsMinimum() {
        val config = AppConfig.parse(server)
        assertEquals(AppGate.UpdateRequired, appGate(config, "android", "0.2.0"))
        assertEquals(AppGate.Open, appGate(config, "android", "0.3.0"))
        assertEquals(AppGate.Open, appGate(config, "ios", "0.2.0"))
        assertEquals(AppGate.Open, appGate(config, "web", "web"))
    }

    @Test
    fun missingSettingsLeaveTheAppOpen() {
        val config = AppConfig.parse("""{"switches":null,"maintenance_message":{"fr":"x"},"versions":{}}""")
        assertEquals(AppGate.Open, appGate(config, "android", "0.0.1"))
        assertNull(config.maintenanceMessage)
        assertTrue(config.signupsOpen(setOf("id")))
    }

    @Test
    fun signupsCloseForEveryoneOrForIndonesianOnly() {
        val config = AppConfig.parse(server)
        assertTrue(config.signupsOpen(setOf("fr")))
        assertFalse(config.signupsOpen(setOf("fr", "id")))
        assertFalse(AppConfig(AppSwitches(signups = false)).signupsOpen(setOf("fr")))
    }

    @Test
    fun theBannerReachesOnlyItsAudience() {
        val all = AppBanner("b1", "Bonjour", "Halo")
        assertTrue(all.isFor("fr") && all.isFor("id"))
        assertEquals("Halo", all.textIn("id"))
        assertEquals("Bonjour", all.copy(id = " ").textIn("id"))
        assertFalse(all.copy(audience = "id").isFor("fr"))
        assertFalse(all.copy(key = "").isFor("fr"))
    }

    @Test
    fun interestsAndTopicsSurviveAStrangeAnswer() {
        val config = AppConfig.parse(
            """{"interests":["Cuisine","Cuisine"," ",3,"K-pop"],"banner":{"key":"b","fr":"x","id":"y","audience":"all"},
                "topics":[{"fr":"Ta chanson ?","id":"Lagumu?"},{"fr":"Sans traduction"},"rien"]}""",
        )
        assertEquals(listOf("Cuisine", "3", "K-pop"), config.interests)
        assertEquals(listOf(mapOf("fr" to "Ta chanson ?", "id" to "Lagumu?")), config.topics)
        assertEquals("b", config.banner?.key)
        assertTrue(config.switches.photos)
        assertFalse(AppConfig.parse(server).switches.photos)
        assertEquals(InterestChoices, interestChoices(AppConfig.parse("""{"interests":"?"}""").interests))
        assertEquals(config.interests, interestChoices(config.interests))
    }

    @Test
    fun aServerFailureNeverClosesNorReopensTheApp() = runTest {
        var answer: () -> AppConfig = { error("hors ligne") }
        val keeper = AppGatekeeper({ answer() }, "android", "0.2.0", TestTimeSource())
        keeper.refresh()
        assertEquals(AppGate.Open, keeper.gate)
        answer = { AppConfig.parse(server.replace("\"maintenance\":false", "\"maintenance\":true")) }
        keeper.refresh()
        assertEquals(AppGate.Maintenance("Petite pause"), keeper.gate)
        answer = { error("hors ligne") }
        keeper.refresh()
        assertEquals(AppGate.Maintenance("Petite pause"), keeper.gate)
    }

    @Test
    fun theSettingsAreReadAgainAfterAWhileOrWhenTheAppIsClosed() = runTest {
        val time = TestTimeSource()
        var reads = 0
        var config = AppConfig()
        val keeper = AppGatekeeper({ config.also { reads++ } }, "android", "0.2.0", time)
        keeper.refreshIfStale()
        keeper.refreshIfStale()
        assertEquals(1, reads)
        time += AppGatekeeper.MAX_AGE + 1.seconds
        config = AppConfig(versions = mapOf("android" to AppVersionRange("1.0.0")))
        keeper.refreshIfStale()
        assertEquals(2, reads)
        assertEquals(AppGate.UpdateRequired, keeper.gate)
        config = AppConfig()
        keeper.refreshIfStale()
        assertEquals(AppGate.Open, keeper.gate)
    }
}
