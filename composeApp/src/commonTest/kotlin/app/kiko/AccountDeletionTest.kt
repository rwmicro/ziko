package app.kiko

import app.kiko.auth.AccountDeletion
import app.kiko.auth.AppleRevocation
import app.kiko.data.AccountException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AccountDeletionTest {
    private val deleted = mutableListOf<Pair<String?, String?>>()
    private var asked = 0

    private fun deletion(usesApple: Boolean, answer: AppleRevocation) = AccountDeletion(
        usesApple = { usesApple },
        askApple = { answer.also { asked++ } },
        deleteAccount = { reason, code -> deleted += reason to code },
    )

    @Test
    fun appleCodeIsSentWithTheDeletion() = runTest {
        deletion(usesApple = true, AppleRevocation.Code("c1")).delete("autre")
        assertEquals(listOf<Pair<String?, String?>>("autre" to "c1"), deleted)
    }

    @Test
    fun emailAccountNeverOpensApple() = runTest {
        deletion(usesApple = false, AppleRevocation.Code("c1")).delete(null)
        assertEquals(0, asked)
        assertEquals(listOf<Pair<String?, String?>>(null to null), deleted)
    }

    @Test
    fun appleFailureDoesNotBlockTheDeletion() = runTest {
        deletion(usesApple = true, AppleRevocation.Unavailable).delete(null)
        assertEquals(1, deleted.size)
    }

    @Test
    fun closingTheAppleWindowStopsOnceThenDeletes() = runTest {
        val deletion = deletion(usesApple = true, AppleRevocation.Cancelled)
        assertFailsWith<AccountException> { deletion.delete(null) }
        assertEquals(0, deleted.size)
        deletion.delete(null)
        assertEquals(1, asked)
        assertEquals(1, deleted.size)
    }
}
