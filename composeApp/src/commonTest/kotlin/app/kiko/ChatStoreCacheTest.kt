@file:OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)

package app.kiko

import app.kiko.chats.ChatStore
import app.kiko.chats.MemoryChatCache
import app.kiko.data.ChatService
import app.kiko.data.DemoChatService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class ChatStoreCacheTest {
    @Test
    fun `le cache media est borne en nombre d entrees et vide sur forgetDevice`() = runTest {
        val delegate = DemoChatService()
        val service =
            object : ChatService by delegate {
                override suspend fun media(path: String): ByteArray = ByteArray(1024) { path.hashCode().toByte() }
            }
        val store = ChatStore(service, backgroundScope, cache = MemoryChatCache())

        for (i in 1..60) {
            store.loadMedia("chat/photo_$i.jpg")
        }
        runCurrent()

        // Plafond LRU de 48 entrées respecté : les plus anciens sont évincés, les plus récents conservés.
        assertEquals(48, store.media.size)
        assertFalse(store.media.containsKey("chat/photo_1.jpg"))
        assertTrue(store.media.containsKey("chat/photo_60.jpg"))

        store.forgetDevice()
        assertTrue(store.media.isEmpty())
        assertTrue(store.conversations.isEmpty())
        assertTrue(store.messages.isEmpty())
    }
}
