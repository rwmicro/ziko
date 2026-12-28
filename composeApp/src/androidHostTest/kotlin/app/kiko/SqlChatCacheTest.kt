package app.kiko

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.kiko.chats.ChatCache
import app.kiko.chats.SqlChatCache
import app.kiko.db.KikoDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Les mêmes garanties, sur les vraies requêtes SQLite du cache (Chat.sq). */
class SqlChatCacheTest : ChatCacheContract() {
    override fun newCache(): ChatCache {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        KikoDatabase.Schema.create(driver)
        return SqlChatCache(driver)
    }

    /** Un téléphone déjà en bêta : la table d'avant les messages modifiés garde ses messages. */
    @Test
    fun theOldTableKeepsItsMessages() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        KikoDatabase.Schema.create(driver)
        driver.execute(null, "DROP TABLE message", 0)
        driver.execute(
            null,
            """
            CREATE TABLE message (
                id TEXT NOT NULL PRIMARY KEY, conversation_id TEXT NOT NULL, sender_id TEXT, kind TEXT NOT NULL,
                body TEXT NOT NULL, media_path TEXT, reply_to_id TEXT, created_at INTEGER NOT NULL, state INTEGER NOT NULL
            )
            """.trimIndent(),
            0,
        )
        driver.execute(null, "INSERT INTO message VALUES ('a','ayu','moi','text','Halo',NULL,NULL,1000,1)", 0)

        assertEquals(2, KikoDatabase.Schema.version)
        KikoDatabase.Schema.migrate(driver, 1, KikoDatabase.Schema.version)

        val cache = SqlChatCache(driver)
        val saved = cache.messages("ayu").single()
        assertEquals("Halo", saved.body)
        assertFalse(saved.edited)
        assertTrue(saved.pending)
        cache.saveSent(saved.copy(edited = true))
        assertTrue(cache.messages("ayu").single().edited)
    }
}
