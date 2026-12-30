package app.kiko.learn

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.kiko.feed.rememberTranslator
import app.kiko.i18n.uiLanguage
import app.kiko.ui.components.guarded

/** Ce que le traducteur propose pour un message, ou pour un mot noté sans son sens. */
internal sealed interface Suggestion {
    data object Searching : Suggestion

    /** Pas de traducteur, une langue qu'il ne connaît pas, ou déjà celle de l'app. */
    data object None : Suggestion

    data class Found(val text: String) : Suggestion
}

@Composable
internal fun rememberSuggestion(text: String, language: String): Suggestion {
    val translator = rememberTranslator()
    val to = uiLanguage()
    val possible = translator != null && language != to
    var found by remember(text, language, possible) {
        mutableStateOf(if (possible) Suggestion.Searching else Suggestion.None)
    }
    LaunchedEffect(text, language, translator) {
        if (translator == null || language == to) return@LaunchedEffect
        val translated = guarded({}) { translator.translate(text, language, to) }
        // Un mot inconnu revient souvent tel quel : ce n'est pas un sens.
        found =
            translated?.takeUnless { it.isBlank() || sameText(it, text) }?.let(Suggestion::Found) ?: Suggestion.None
    }
    return found
}
