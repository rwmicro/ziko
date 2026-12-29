package app.kiko

import app.kiko.data.MessageReactions
import app.kiko.data.MoreReactions
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** La base refuse une réaction qu'elle ne connaît pas : sa liste et celle de l'app doivent rester les mêmes. */
class ReactionListTest {
    @Test
    fun theDatabaseAcceptsExactlyTheReactionsOfTheApp() {
        val folder = listOf(File("supabase/migrations"), File("../supabase/migrations")).first { it.isDirectory }
        // La dernière migration qui définit la fonction fait foi.
        val sql = folder.listFiles().orEmpty().sorted().map { it.readText() }.last { DEFINITION in it }
        val list = sql.substringAfter(DEFINITION).substringAfter("array[").substringBefore("]")
        val accepted = Regex("'([^']+)'").findAll(list).map { it.groupValues[1] }.toList()
        assertEquals(MessageReactions + MoreReactions, accepted)
    }

    private companion object {
        const val DEFINITION = "function public.is_message_reaction"
    }
}
