package app.kiko.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * Où se dessinent les feuilles : par-dessus toute la fenêtre, rail et panneaux compris, même quand
 * elles s'ouvrent depuis un seul panneau. Sans hôte, une feuille se dessine là où on l'appelle.
 */
@Stable
class KikoSheetHost {
    private class Entry(val content: @Composable BoxScope.() -> Unit)

    private val entries = mutableStateListOf<Entry>()

    /** Montre [content] dans l'hôte tant que l'appelant est à l'écran. */
    @Composable
    fun Show(content: @Composable BoxScope.() -> Unit) {
        val latest by rememberUpdatedState(content)
        val entry = remember(this) { Entry { latest() } }
        DisposableEffect(this, entry) {
            entries += entry
            onDispose { entries -= entry }
        }
    }

    @Composable
    fun BoxScope.Sheets() {
        entries.forEach { entry -> key(entry) { entry.content(this) } }
    }
}

val LocalKikoSheetHost = compositionLocalOf<KikoSheetHost?> { null }

/** Vrai dans une feuille montrée au centre : pas de poignée à tirer. */
val LocalSheetIsDialog = compositionLocalOf { false }
