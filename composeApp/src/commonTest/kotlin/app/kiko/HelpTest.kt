package app.kiko

import app.kiko.data.DemoHelpService
import app.kiko.data.DemoLearnService
import app.kiko.notifications.NotificationTap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class HelpTest {
    @Test
    fun aDecisionOrAReplyOpensHelpButNotAMessage() {
        listOf("sanction", "sanction_lifted", "support_reply").forEach {
            assertTrue(NotificationTap(null, 1, it).opensHelp)
        }
        assertFalse(NotificationTap("ayu", 1, "message").opensHelp)
        assertFalse(NotificationTap(null, 1, null).opensHelp)
    }

    @Test
    fun aKeptMessageThatIsKnownIsNoLongerDue() = runTest {
        val learn = DemoLearnService()
        val first = learn.keptReviews().first { it.due }
        learn.reviewKept(first.id, known = false)
        assertTrue(learn.keptReviews().first { it.id == first.id }.due)
        learn.reviewKept(first.id, known = true)
        assertFalse(learn.keptReviews().first { it.id == first.id }.due)
    }

    @Test
    fun anAppealIsAttachedToItsDecision() = runTest {
        val help = DemoHelpService()
        val sanction = help.sanctions().first()
        val before = help.tickets().size
        help.contact("Recours", "Je ne suis pas d'accord.", "fr", sanction.id)
        assertEquals(before + 1, help.tickets().size)
        assertTrue(help.tickets().any { it.sanctionId == sanction.id })
    }
}
