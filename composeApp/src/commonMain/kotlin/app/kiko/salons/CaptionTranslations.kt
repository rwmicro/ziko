package app.kiko.salons

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kiko.feed.Translator
import app.kiko.i18n.UiText
import app.kiko.ui.components.guarded
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.takeWhile

/**
 * Les traductions des sous-titres d'un salon, phrase finie par phrase finie : sur le téléphone s'il
 * sait, sinon par le serveur, dans la limite du quota de la personne.
 */
@Stable
internal class CaptionTranslations(
    private val translator: Translator,
    private val from: String,
    private val to: String,
) {
    private val lines = mutableStateMapOf<String, String>()

    /** Pourquoi la traduction s'est arrêtée. */
    var error by mutableStateOf<UiText?>(null)
        private set

    operator fun get(segment: String): String? = lines[segment]

    /** Suit [captions] jusqu'au premier échec : insister à chaque phrase ne servirait à rien. */
    suspend fun follow(captions: Flow<List<SalonCaption>>) {
        error = null
        captions.takeWhile { catchUp(it) }.collect()
    }

    private suspend fun catchUp(captions: List<SalonCaption>): Boolean {
        lines.keys.retainAll(captions.map { it.segment }.toSet())
        captions.filter { it.final && it.text.isNotBlank() && it.segment !in lines }.forEach { cap ->
            lines[cap.segment] = guarded({ error = it }) { translator.translate(cap.text, from, to) } ?: return false
        }
        return true
    }
}
