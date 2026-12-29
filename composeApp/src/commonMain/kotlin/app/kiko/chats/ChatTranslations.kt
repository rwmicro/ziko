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
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.kiko.feed.Translator
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.learn.sameText
import app.kiko.resources.Res
import app.kiko.resources.translate_improve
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

/** Le sens d'une traduction, et où elle est gardée sur ce téléphone. */
data class Direction(val from: String, val to: String, val cacheKey: String) {
    /** Rempli quand la traduction gardée vient du téléphone, donc améliorable : son vrai sens, « id>fr ». */
    val deviceKey: String get() = "$cacheKey:device"
}

/** L'état de la traduction d'un message, affichée sous la bulle. */
sealed interface MessageTranslation {
    data object Loading : MessageTranslation

    /**
     * [same] : le message était déjà dans ma langue. [better] : le téléphone a traduit seul, et voici
     * dans quel sens redemander au serveur. [error] : ça n'a pas marché, la première traduction reste.
     */
    data class Shown(
        val text: String,
        val same: Boolean,
        val better: Direction? = null,
        val improving: Boolean = false,
        val error: UiText? = null,
    ) : MessageTranslation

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
            is MessageTranslation.Shown, is MessageTranslation.Failed, is MessageTranslation.Original -> states.remove(messageId)
            MessageTranslation.Loading -> Unit
            null -> {
                states[messageId] = MessageTranslation.Loading
                val direction = Direction(from, to, "msg-translation:$messageId:$from:$to:$orReverse")
                scope.launch { states[messageId] = saved(text, direction) ?: ask(t, text, direction, orReverse) }
            }
        }
    }

    /** Déjà traduit sur ce téléphone. */
    private fun saved(text: String, direction: Direction): MessageTranslation? =
        stored(direction.cacheKey)?.let { out ->
            val better = stored(direction.deviceKey)?.split('>')?.takeIf { it.size == 2 }
                ?.let { (from, to) -> direction.copy(from = from, to = to) }
            shown(out, text, better)
        }

    private suspend fun ask(t: Translator, text: String, asked: Direction, orReverse: Boolean): MessageTranslation {
        var failure: MessageTranslation = MessageTranslation.Loading
        val fail: (UiText) -> Unit = { failure = MessageTranslation.Failed(it) }
        var direction = asked
        var out = guarded(fail) { t.attempt(text, direction.from, direction.to) }
        if (out != null && orReverse && sameText(out.text, text)) {
            direction = asked.copy(from = asked.to, to = asked.from)
            out = guarded(fail) { t.attempt(text, direction.from, direction.to) }
        }
        if (out == null) return failure
        store(direction.cacheKey, out.text)
        store(direction.deviceKey, if (out.improvable) "${direction.from}>${direction.to}" else null)
        return shown(out.text, text, direction.takeIf { out.improvable })
    }

    /** « Améliorer » : le serveur retraduit [text]. Jamais tout seul, car le texte quitte le téléphone. */
    fun improve(messageId: String, text: String) {
        val before = (states[messageId] as? MessageTranslation.Shown)?.takeUnless { it.improving }
        val direction = before?.better
        if (translator == null || direction == null) return
        val busy = before.copy(improving = true, error = null)
        states[messageId] = busy
        scope.launch {
            var after = busy.copy(improving = false)
            val fail: (UiText) -> Unit = { after = after.copy(error = it) }
            guarded(fail) { translator.improve(text, direction.from, direction.to) }?.let {
                store(direction.cacheKey, it)
                store(direction.deviceKey, null)
                after = shown(it, text, better = null)
            }
            // Cachée entre-temps : elle ne revient pas toute seule.
            if (states[messageId] == busy) states[messageId] = after
        }
    }

    private fun shown(out: String, text: String, better: Direction?): MessageTranslation.Shown {
        val same = sameText(out, text)
        return MessageTranslation.Shown(out, same, better.takeUnless { same })
    }

    // Sans stockage prêt (tests, démarrage), on retraduit.
    private fun stored(key: String): String? =
        runCatching { app.kiko.notifications.LocalStore.get(key) }.getOrNull()

    private fun store(key: String, value: String?) {
        runCatching { app.kiko.notifications.LocalStore.set(key, value) }
    }

    /** Double toucher sur mon message traduit : son texte d'origine, puis de nouveau rien. */
    fun toggleOriginal(messageId: String, original: String) {
        if (states[messageId] != null) states.remove(messageId) else states[messageId] = MessageTranslation.Original(original)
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
internal fun BubbleTranslation(state: MessageTranslation, outgoing: Boolean, onImprove: () -> Unit) {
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
            is MessageTranslation.Shown -> {
                Text(
                    if (state.same) stringResource(Res.string.translate_same) else state.text,
                    style = Kiko.type.body,
                    color = ink.copy(alpha = if (state.same) 0.7f else 0.92f),
                    fontStyle = FontStyle.Italic,
                )
                if (state.better != null) ImproveTranslation(state, accent, onImprove)
            }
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

/** Sous une traduction faite par le téléphone : en demander une meilleure au serveur. */
@Composable
private fun ImproveTranslation(state: MessageTranslation.Shown, color: Color, onImprove: () -> Unit) {
    state.error?.let { Text(it.text(), style = Kiko.type.caption, color = color) }
    Text(
        stringResource(if (state.improving) Res.string.translate_translating else Res.string.translate_improve),
        style = Kiko.type.micro,
        color = color,
        textDecoration = TextDecoration.Underline.takeUnless { state.improving },
        modifier = Modifier
            .clickable(enabled = !state.improving, role = Role.Button, onClick = onImprove)
            .padding(top = 8.dp, bottom = 8.dp, end = 12.dp),
    )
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
