package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import app.kiko.feed.Translator
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.learn.sameText
import app.kiko.resources.Res
import app.kiko.resources.translate_label
import app.kiko.resources.translate_original
import app.kiko.resources.translate_tag
import app.kiko.resources.translate_same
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

    /** Mon message avait été traduit avant l'envoi : voici ce que j'avais écrit. */
    data class Original(val text: String) : MessageTranslation
}

/**
 * Le texte d'origine de mes messages traduits avant l'envoi, gardé sur ce téléphone seulement
 * (rangé par identifiant de message, que l'app génère elle-même).
 */
object TranslatedOriginals {
    private fun key(messageId: String) = "msg-original:$messageId"

    // Sans stockage prêt (tests, démarrage), on fait sans : le serveur garde aussi l'original.
    fun save(messageId: String, original: String) {
        runCatching { app.kiko.notifications.LocalStore.set(key(messageId), original.take(MAX_ORIGINAL)) }
    }

    /** Le message a été modifié : son texte d'origine ne lui correspond plus. */
    fun forget(messageId: String) {
        runCatching { app.kiko.notifications.LocalStore.set(key(messageId), null) }
    }

    fun get(messageId: String): String? =
        runCatching { app.kiko.notifications.LocalStore.get(key(messageId)) }.getOrNull()

    private const val MAX_ORIGINAL = 4000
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

    /**
     * Traduit [text] de [from] vers [to], ou cache la traduction si elle est montrée.
     * [orReverse] (mes messages) : si le message était déjà dans [to], on le traduit vers [from],
     * pour voir comment l'autre le lit.
     */
    fun toggle(messageId: String, text: String, from: String, to: String, orReverse: Boolean = false) {
        val t = translator ?: return
        when (states[messageId]) {
            is MessageTranslation.Shown, is MessageTranslation.Failed, is MessageTranslation.Original ->
                states.remove(messageId)
            MessageTranslation.Loading -> Unit
            null -> {
                states[messageId] = MessageTranslation.Loading
                scope.launch {
                    val fail: (UiText) -> Unit = { states[messageId] = MessageTranslation.Failed(it) }

                    val cacheKey = "msg-translation:$messageId:$from:$to:$orReverse"
                    val cached = runCatching { app.kiko.notifications.LocalStore.get(cacheKey) }.getOrNull()

                    if (cached != null) {
                        states[messageId] = MessageTranslation.Shown(cached, sameText(cached, text))
                        return@launch
                    }

                    var out = guarded(fail) { t.translate(text, from, to) } ?: return@launch
                    if (orReverse && sameText(out, text)) {
                        out = guarded(fail) { t.translate(text, to, from) } ?: return@launch
                    }

                    runCatching { app.kiko.notifications.LocalStore.set(cacheKey, out) }
                    states[messageId] = MessageTranslation.Shown(out, sameText(out, text))
                }
            }
        }
    }

    /** Double toucher sur mon message traduit : son texte d'origine, puis de nouveau rien. */
    fun toggleOriginal(messageId: String, original: String) {
        if (states[messageId] != null) {
            states.remove(messageId)
        } else {
            states[messageId] = MessageTranslation.Original(original)
        }
    }

    fun hide(messageId: String) {
        states.remove(messageId)
    }
}

/**
 * Dans la bulle, sous le texte : un filet, « Traduction », puis le texte traduit.
 * Toucher la bulle à nouveau revient à l'original.
 */
@Composable
internal fun BubbleTranslation(state: MessageTranslation, outgoing: Boolean) {
    val c = Kiko.colors
    val ink = if (outgoing) c.onPrimary else c.ink
    val accent = if (outgoing) c.onPrimary.copy(alpha = 0.92f) else c.primaryDark
    Column(
        // Aussi large que son contenu : le trait ne doit pas étirer la bulle jusqu'au bord.
        Modifier.width(IntrinsicSize.Max).widthIn(min = 120.dp).padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(ink.copy(alpha = 0.18f)))
        Row(
            Modifier.padding(top = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(KikoIcons.Translate, null, tint = accent, modifier = Modifier.size(12.dp))
            Text(
                stringResource(
                    when (state) {
                        MessageTranslation.Loading -> Res.string.translate_translating
                        is MessageTranslation.Original -> Res.string.translate_original
                        else -> Res.string.translate_label
                    },
                ),
                style = Kiko.type.micro,
                color = accent,
            )
        }
        when (state) {
            is MessageTranslation.Shown -> Text(
                if (state.same) stringResource(Res.string.translate_same) else state.text,
                style = Kiko.type.body,
                color = ink.copy(alpha = if (state.same) 0.7f else 0.92f),
                fontStyle = FontStyle.Italic,
            )
            is MessageTranslation.Failed -> Text(
                state.error.text(),
                style = Kiko.type.caption,
                color = if (outgoing) c.onPrimary else c.error,
            )
            is MessageTranslation.Original -> Text(
                state.text,
                style = Kiko.type.body,
                color = ink.copy(alpha = 0.92f),
                fontStyle = FontStyle.Italic,
            )
            MessageTranslation.Loading -> Unit
        }
    }
}

/** Dans ma bulle : « Traduit », pour un message que j'ai fait traduire avant de l'envoyer. */
@Composable
internal fun TranslatedTag(outgoing: Boolean) {
    val c = Kiko.colors
    val tint = if (outgoing) c.onPrimary.copy(alpha = 0.92f) else c.soft
    Row(
        Modifier.padding(top = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(KikoIcons.Translate, null, tint = tint, modifier = Modifier.size(11.dp))
        Text(stringResource(Res.string.translate_tag), style = Kiko.type.micro, color = tint)
    }
}
