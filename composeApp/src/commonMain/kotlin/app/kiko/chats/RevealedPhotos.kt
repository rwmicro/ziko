package app.kiko.chats

import androidx.compose.runtime.mutableStateListOf
import app.kiko.data.ChatMessage
import app.kiko.notifications.LocalStore

/**
 * Les photos reçues que j'ai déjà voulu voir : elles restent nettes, même après avoir fermé l'app. Rien ne part au
 * serveur : l'autre ne sait pas si j'ai regardé sa photo.
 */
class RevealedPhotos(
    private val read: () -> String? = { LocalStore.get(KEY) },
    private val write: (String?) -> Unit = { LocalStore.set(KEY, it) },
) {
    // Lu au premier besoin ; sans stockage prêt, tout est flouté.
    private val ids by lazy {
        val saved = runCatching { read() }.getOrNull().orEmpty().split(',').filter { it.isNotEmpty() }
        mutableStateListOf<String>().apply { addAll(saved) }
    }

    operator fun contains(messageId: String): Boolean = messageId in ids

    /** Une photo reçue est floutée jusqu'à ce qu'on la touche. Les miennes, jamais. */
    fun hides(m: ChatMessage, myId: String?): Boolean = m.senderId != myId && m.id !in this

    fun reveal(messageId: String) {
        if (messageId in ids) return
        ids += messageId
        if (ids.size > MAX_REVEALED) ids.removeRange(0, ids.size - MAX_REVEALED)
        runCatching { write(ids.joinToString(",")) }
    }

    fun clear() {
        ids.clear()
        runCatching { write(null) }
    }
}

private const val KEY = "photos-revealed"

/** Au-delà, les plus anciennes redeviennent floues : un toucher les remontre. */
internal const val MAX_REVEALED = 1000
