package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.feed.Translator
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.learn.tappableWords
import app.kiko.resources.Res
import app.kiko.resources.chat_correct_action
import app.kiko.resources.common_cancel
import app.kiko.resources.msg_sheet_tap_word
import app.kiko.resources.msg_sheet_title
import app.kiko.resources.msg_translate_all
import app.kiko.resources.msg_word_add
import app.kiko.resources.msg_word_added
import app.kiko.resources.translate_translating
import app.kiko.resources.write_help_hint
import app.kiko.resources.write_help_mine
import app.kiko.resources.write_help_propose
import app.kiko.resources.write_help_title
import app.kiko.resources.write_help_use
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoWordChip
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal val LearnSheetModifier = Modifier.heightIn(max = 640.dp)

/**
 * Appui long sur un message de l'autre : toucher un mot pour le comprendre et le ranger dans le
 * carnet, traduire tout le message, ou le corriger.
 */
@Suppress("LongParameterList", "CyclomaticComplexMethod") // le message, ses langues, une action par bouton
@Composable
internal fun MessageSheet(
    text: String,
    from: String,
    to: String,
    translator: Translator?,
    onAddWord: suspend (term: String, meaning: String?) -> Unit,
    onTranslate: (() -> Unit)?,
    onCorrect: (() -> Unit)?,
    onCancel: () -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    val words = remember(text) { tappableWords(text) }
    var open by remember(text) { mutableStateOf<Int?>(null) }
    val meanings = remember(text) { mutableStateMapOf<String, String>() }
    val added = remember(text) { mutableStateMapOf<String, Boolean>() }
    var error by remember(text) { mutableStateOf<UiText?>(null) }

    fun lookUp(word: String) {
        val t = translator ?: return
        if (word.lowercase() in meanings) return
        scope.launch {
            guarded({ error = it }) { t.translate(word, from, to) }?.let { meanings[word.lowercase()] = it }
        }
    }

    KikoSheet(stringResource(Res.string.msg_sheet_title), LearnSheetModifier.verticalScroll(rememberScrollState())) {
        Text(stringResource(Res.string.msg_sheet_tap_word), style = Kiko.type.caption, color = c.mid)
        FlowRow(
            Modifier
                .fillMaxWidth()
                .background(c.surface, RoundedCornerShape(17.dp))
                .border(2.dp, c.hair, RoundedCornerShape(17.dp))
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            words.forEachIndexed { i, w ->
                KikoWordChip(w, onClick = {
                    open = if (open == i) null else i
                    error = null
                    if (open == i) lookUp(w)
                }, selected = open == i)
            }
        }
        val index = open
        if (index != null && index in words.indices) {
            val word = words[index]
            val key = word.lowercase()
            val meaning = meanings[key]
            Row(
                Modifier.fillMaxWidth().background(c.primaryLight, RoundedCornerShape(17.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(word, style = Kiko.type.bodyStrong, color = c.ink)
                    Text(
                        meaning ?: stringResource(Res.string.translate_translating),
                        style = Kiko.type.caption,
                        color = c.primaryDark,
                    )
                }
                KikoButton(
                    stringResource(if (added[key] == true) Res.string.msg_word_added else Res.string.msg_word_add),
                    {
                        added[key] = true
                        scope.launch {
                            if (guarded({ error = it }) { onAddWord(word, meaning) } == null) added.remove(key)
                        }
                    },
                    size = KikoButtonSize.Small,
                    style = KikoButtonStyle.White,
                    icon = if (added[key] == true) KikoIcons.Check else KikoIcons.Notebook,
                    enabled = added[key] != true,
                )
            }
        }
        error?.let { KikoErrorText(it.text()) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onTranslate != null) {
                KikoButton(
                    stringResource(Res.string.msg_translate_all),
                    onTranslate,
                    Modifier.weight(1f),
                    style = KikoButtonStyle.White,
                    icon = KikoIcons.Translate,
                )
            }
            if (onCorrect != null) {
                KikoButton(
                    stringResource(Res.string.chat_correct_action),
                    onCorrect,
                    Modifier.weight(1f),
                    icon = KikoIcons.Pencil,
                )
            }
        }
        CancelLink(onCancel)
    }
}

/**
 * L'aide à l'écriture : j'écris dans ma langue, l'app propose une version dans la langue de
 * l'autre, que je mets dans mon message pour la recopier ou l'adapter (rien ne part tout seul).
 */
@Composable
internal fun WriteHelpSheet(
    from: String,
    to: String,
    translator: Translator,
    onUse: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var mine by remember { mutableStateOf("") }
    var proposal by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    val target = Languages.byCode(to)?.inSentence() ?: to

    KikoSheet(
        stringResource(Res.string.write_help_title, target),
        LearnSheetModifier.verticalScroll(rememberScrollState()),
    ) {
        Text(stringResource(Res.string.write_help_hint, target), style = Kiko.type.caption, color = c.mid)
        KikoTextField(
            mine,
            {
                mine = it.take(MAX_HELP)
                proposal = null
            },
            placeholder = stringResource(Res.string.write_help_mine),
            singleLine = false,
        )
        KikoButton(
            stringResource(if (busy) Res.string.translate_translating else Res.string.write_help_propose),
            {
                busy = true
                error = null
                scope.launch {
                    proposal = guarded({ error = it }) { translator.translate(mine.trim(), from, to) }
                    busy = false
                }
            },
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
            icon = KikoIcons.Translate,
            enabled = mine.isNotBlank() && !busy,
        )
        error?.let { KikoErrorText(it.text()) }
        proposal?.let { p ->
            Text(
                p,
                style = Kiko.type.body,
                color = c.ink,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(c.primaryLight, RoundedCornerShape(17.dp))
                        .padding(14.dp),
            )
            KikoButton(stringResource(Res.string.write_help_use), { onUse(p) }, Modifier.fillMaxWidth())
        }
        CancelLink(onCancel)
    }
}

@Composable
private fun ColumnScope.CancelLink(onCancel: () -> Unit) {
    KikoLinkButton(
        stringResource(Res.string.common_cancel),
        onCancel,
        Modifier.align(Alignment.CenterHorizontally),
        color = Kiko.colors.mid,
    )
}

private const val MAX_HELP = 500
