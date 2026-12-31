package app.kiko.learn

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kiko.data.DuoView
import app.kiko.data.KeptReview
import app.kiko.data.LearnService
import app.kiko.data.NotebookEntry
import app.kiko.data.PathView
import app.kiko.data.ProfileService
import app.kiko.data.ReceivedCorrection
import app.kiko.data.WordSource
import app.kiko.i18n.UiText
import app.kiko.ui.components.guarded
import kotlin.time.Clock
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Ce que montre le Carnet, partagé par l'onglet, ses pages et la révision. Gardé tant que la personne reste
 * connectée : en revenant, la page est déjà là et se met à jour sans clignoter.
 */
@Stable
@Suppress("TooManyFunctions") // une fonction par liste à charger et par geste
internal class NotebookState(
    private val learn: LearnService,
    private val profile: ProfileService,
) {
    /** null tant que rien n'est arrivé ; ensuite, une erreur laisse ce qui était affiché. */
    var words by mutableStateOf<List<NotebookEntry>?>(null)
        private set
    var kept by mutableStateOf<List<KeptReview>?>(null)
        private set
    var corrections by mutableStateOf<List<ReceivedCorrection>?>(null)
        private set
    var duo by mutableStateOf<DuoView?>(null)
        private set
    var error by mutableStateOf<UiText?>(null)
        private set

    /** Vrai une fois que tout a répondu : avant, la journée serait incomplète et changerait sous les doigts. */
    var ready by mutableStateOf(false)
        private set

    private val paths = mutableStateMapOf<String, PathView>()

    /** Les parcours qui existent pour [languages], dans leur ordre. */
    fun paths(languages: List<String>): List<PathView> = languages.mapNotNull { paths[it] }.filter { it.total > 0 }

    suspend fun load(languages: List<String>, unlocked: Boolean) {
        coroutineScope {
            launch { loadCards() }
            launch { loadCorrections() }
            if (unlocked) {
                launch { duo = ask { profile.duo() } ?: duo }
                languages.forEach { code ->
                    launch { ask { learn.path(code) }?.takeIf { it.language == code }?.let { paths[code] = it } }
                }
            }
        }
        ready = true
    }

    /** Ce qui se révise : les mots et les messages gardés. */
    suspend fun loadCards() {
        error = null
        coroutineScope {
            launch { words = ask { learn.notebook() } ?: words }
            launch { kept = ask { learn.keptReviews() } ?: kept }
        }
    }

    suspend fun loadCorrections() {
        corrections = ask { learn.myCorrections() } ?: corrections
    }

    /** Note un mot, ou complète un mot déjà noté. Faux si le serveur a refusé : [error] dit pourquoi. */
    @Suppress("LongParameterList") // les mêmes que LearnService.addWord
    suspend fun addWord(
        term: String,
        language: String,
        meaning: String?,
        example: String? = null,
        source: WordSource = WordSource.Manual,
        sourceName: String? = null,
    ): Boolean {
        error = null
        val saved = ask { learn.addWord(term, language, meaning, example, source, sourceName) } != null
        if (saved) words = ask { learn.notebook() } ?: words
        return saved
    }

    /** Le mot disparaît tout de suite ; il revient si le serveur refuse. */
    suspend fun delete(word: NotebookEntry) {
        words = words?.filterNot { it.id == word.id }
        send { learn.deleteWord(word.id) }
    }

    /** Ma réponse compte tout de suite, selon la même règle que le serveur : la page est à jour au retour. */
    suspend fun answer(word: NotebookEntry, known: Boolean) {
        val after = word.answered(known, Clock.System.now())
        words = words?.map { if (it.id == word.id) after else it }
        send { learn.reviewWord(word.id, known) }
    }

    suspend fun answer(message: KeptReview, known: Boolean) {
        kept = kept?.map { if (it.id == message.id) it.copy(due = false) else it }
        send { learn.reviewKept(message.id, known) }
    }

    /** Un changement déjà montré : si le serveur refuse, on remet ce qu'il a, sans perdre la raison. */
    private suspend fun send(call: suspend () -> Unit) {
        error = null
        if (ask { call() } != null) return
        val refused = error
        loadCards()
        error = refused
    }

    private inline fun <T> ask(call: () -> T): T? = guarded({ error = it }, call)
}
