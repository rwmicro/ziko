package app.kiko.learn

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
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
import app.kiko.partners.LearningTabs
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
    /** La langue apprise du profil : le premier onglet. */
    private val profileLanguage: () -> String,
    /** Ma langue : un mot noté dedans ne lui ouvre pas un onglet. */
    private val native: () -> String?,
) {
    /** null tant que rien n'est arrivé ; ensuite, une erreur laisse ce qui était affiché. */
    private var allWords by mutableStateOf<List<NotebookEntry>?>(null)
    private var allKept by mutableStateOf<List<KeptReview>?>(null)
    private var allCorrections by mutableStateOf<List<ReceivedCorrection>?>(null)

    val learning: String get() = profileLanguage()

    /** Les langues de mes mots, en plus de celles des onglets. */
    val wordLanguages: List<String> by derivedStateOf {
        allWords.orEmpty().map { it.language }.distinct().filter { it != native() }
    }
    val languages: List<String> by derivedStateOf { LearningTabs.all(learning, wordLanguages) }

    /** La langue montrée. Tout le Carnet la suit : mots, révision, exercices, corrections et parcours. */
    val language: String by derivedStateOf { LearningTabs.selected(learning, wordLanguages) }

    val words: List<NotebookEntry>? by derivedStateOf { allWords?.filter { tab(it.language) == language } }
    val kept: List<KeptReview>? by derivedStateOf { allKept?.filter { tab(it.language) == language } }
    val corrections: List<ReceivedCorrection>? by derivedStateOf {
        allCorrections?.filter { tab(it.language) == language }
    }

    /** Les cartes à revoir de chaque langue : on voit celles qui attendent dans un autre onglet. */
    val dueByLanguage: Map<String, Int> by derivedStateOf {
        val due =
            allWords.orEmpty().filter { it.due }.map { it.language } +
                allKept.orEmpty().filter { it.due }.map { it.language }
        due.groupingBy(::tab).eachCount()
    }

    /** Toutes les cartes à revoir, pour la pastille de l'onglet. */
    val dueTotal: Int by derivedStateOf { dueByLanguage.values.sum() }

    /** Vrai si [term] est déjà dans le Carnet. */
    fun has(term: String, language: String): Boolean =
        allWords.orEmpty().any { it.language == language && it.term.equals(term.trim(), ignoreCase = true) }

    /** L'onglet où ranger une langue ; inconnue ou sans onglet, c'est le premier : rien ne se perd. */
    private fun tab(code: String): String = code.takeIf { it in languages } ?: learning

    var duo by mutableStateOf<DuoView?>(null)
        private set
    var error by mutableStateOf<UiText?>(null)
        private set

    /** Vrai une fois que tout a répondu : avant, la journée serait incomplète et changerait sous les doigts. */
    var ready by mutableStateOf(false)
        private set

    private val paths = mutableStateMapOf<String, PathView>()

    /** Le parcours de la langue montrée ; null s'il n'y en a pas encore. */
    val path: PathView? get() = paths[language]?.takeIf { it.total > 0 }

    suspend fun load(unlocked: Boolean) {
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
            launch { allWords = ask { learn.notebook() } ?: allWords }
            launch { allKept = ask { learn.keptReviews() } ?: allKept }
        }
    }

    suspend fun loadCorrections() {
        allCorrections = ask { learn.myCorrections() } ?: allCorrections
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
        if (saved) allWords = ask { learn.notebook() } ?: allWords
        return saved
    }

    /** Le mot disparaît tout de suite ; il revient si le serveur refuse. */
    suspend fun delete(word: NotebookEntry) {
        allWords = allWords?.filterNot { it.id == word.id }
        send { learn.deleteWord(word.id) }
    }

    /** Ma réponse compte tout de suite, selon la même règle que le serveur : la page est à jour au retour. */
    suspend fun answer(word: NotebookEntry, known: Boolean) {
        val after = word.answered(known, Clock.System.now())
        allWords = allWords?.map { if (it.id == word.id) after else it }
        send { learn.reviewWord(word.id, known) }
    }

    suspend fun answer(message: KeptReview, known: Boolean) {
        allKept = allKept?.map { if (it.id == message.id) it.copy(due = false) else it }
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
