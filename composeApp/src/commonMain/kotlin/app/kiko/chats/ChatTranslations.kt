package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kiko.feed.Translator
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.learn.sameText
import app.kiko.resources.Res
import app.kiko.resources.translate_label
import app.kiko.resources.translate_same
import app.kiko.resources.translate_show_original
import app.kiko.resources.translate_translating
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** L'état de la traduction d'un message, affichée sous la bulle. */
sealed interface MessageTranslation {
    data object Loading : MessageTranslation

    /** [same] : le message était déjà dans ma langue. */
    data class Shown(val text: String, val same: Boolean) : MessageTranslation

    data class Failed(val error: UiText) : MessageTranslation
}

/**
 * Les traductions demandées dans une discussion, message par message : jamais automatiques,
 * on voit d'abord l'original et on y revient d'un toucher.
 */
@Stable
class ChatTranslations(private val translator: Translator?, private val scope: CoroutineScope) {
    private val states = mutableStateMapOf<String, MessageTranslation>()

    val available: Boolean get() = translator != null

    operator fun get(messageId: String): MessageTranslation? = states[messageId]

    /** Traduit [text] de [from] vers [to], ou cache la traduction si elle est montrée. */
    fun toggle(messageId: String, text: String, from: String, to: String) {
        val t = translator ?: return
        when (states[messageId]) {
            is MessageTranslation.Shown, is MessageTranslation.Failed -> states.remove(messageId)
            MessageTranslation.Loading -> Unit
            null -> {
                states[messageId] = MessageTranslation.Loading
                scope.launch {
                    val out =
                        guarded({ states[messageId] = MessageTranslation.Failed(it) }) {
                            t.translate(text, from, to)
                        }
                    if (out != null) states[messageId] = MessageTranslation.Shown(out, sameText(out, text))
                }
            }
        }
    }

    fun hide(messageId: String) {
        states.remove(messageId)
    }
}

/** Sous la bulle de l'autre : la traduction, et « Voir l'original » pour la cacher. */
@Composable
internal fun TranslationLine(state: MessageTranslation, onHide: () -> Unit, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .padding(start = 6.dp, top = 2.dp)
                .clip(RoundedCornerShape(12.dp))
                // Sous la bulle, sur le fond illustré de la discussion : un fond pour rester lisible.
                .background(c.surface.copy(alpha = TRANSLATION_BACKDROP))
                .clickable(role = Role.Button, onClick = onHide)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(KikoIcons.Translate, null, tint = c.primaryDark, modifier = Modifier.size(14.dp))
                Text(
                    when (state) {
                        MessageTranslation.Loading -> stringResource(Res.string.translate_translating)
                        else -> stringResource(Res.string.translate_label)
                    },
                    style = Kiko.type.micro,
                    color = c.primaryDark,
                )
                if (state !is MessageTranslation.Loading) {
                    Text(
                        "· " + stringResource(Res.string.translate_show_original),
                        style = Kiko.type.micro,
                        color = c.soft,
                    )
                }
            }
            when (state) {
                is MessageTranslation.Shown ->
                    Text(
                        if (state.same) stringResource(Res.string.translate_same) else state.text,
                        style = if (state.same) Kiko.type.caption else Kiko.type.body,
                        color = if (state.same) c.mid else c.ink,
                    )
                is MessageTranslation.Failed -> Text(state.error.text(), style = Kiko.type.caption, color = c.error)
                MessageTranslation.Loading -> Unit
            }
        }
    }
}

private const val TRANSLATION_BACKDROP = 0.92f
