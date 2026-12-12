package app.kiko.salons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.NoteBlock
import app.kiko.data.NoteExample
import app.kiko.data.SalonRecap
import app.kiko.data.SalonService
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.i18n.uiLanguage
import app.kiko.resources.Res
import app.kiko.resources.salon_note_action
import app.kiko.resources.salon_note_examples
import app.kiko.resources.salon_note_hint
import app.kiko.resources.salon_note_name
import app.kiko.resources.salon_note_send
import app.kiko.resources.salon_note_sent
import app.kiko.resources.salon_note_summary
import app.kiko.resources.salon_note_tip
import app.kiko.resources.salon_note_title
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Sur le récap de son propre salon : en faire une note. Le résumé devient le paragraphe, les
 * mots épinglés les exemples ; deux natifs la relisent avant qu'elle soit publiée.
 */
@Composable
internal fun SalonNoteForm(service: SalonService, recap: SalonRecap) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var open by remember(recap.id) { mutableStateOf(false) }
    var title by remember(recap.id) { mutableStateOf(recap.title) }
    var summary by remember(recap.id) { mutableStateOf("") }
    var tip by remember(recap.id) { mutableStateOf("") }
    var busy by remember(recap.id) { mutableStateOf(false) }
    var sent by remember(recap.id) { mutableStateOf(false) }
    var error by remember(recap.id) { mutableStateOf<UiText?>(null) }

    if (sent) {
        KikoCard(Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.salon_note_sent), style = Kiko.type.body, color = c.ink)
        }
        return
    }
    if (!open) {
        KikoButton(
            stringResource(Res.string.salon_note_action),
            { open = true },
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
            icon = KikoIcons.Pencil,
        )
        return
    }
    KikoCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(Res.string.salon_note_title), style = Kiko.type.name, color = c.ink)
            Text(stringResource(Res.string.salon_note_hint), style = Kiko.type.caption, color = c.mid)
            KikoTextField(
                title,
                { title = it.take(MAX_TITLE) },
                placeholder = stringResource(Res.string.salon_note_name),
            )
            KikoTextField(
                summary,
                { summary = it.take(MAX_SUMMARY) },
                placeholder = stringResource(Res.string.salon_note_summary),
                singleLine = false,
            )
            if (recap.pins.isNotEmpty()) {
                Text(stringResource(Res.string.salon_note_examples), style = Kiko.type.micro, color = c.mid)
                Text(
                    recap.pins.joinToString(" · ") { p -> p.term + (p.meaning?.let { " ($it)" } ?: "") },
                    style = Kiko.type.caption,
                    color = c.ink,
                )
            }
            KikoTextField(
                tip,
                { tip = it.take(MAX_TIP) },
                placeholder = stringResource(Res.string.salon_note_tip),
                singleLine = false,
            )
            error?.let { KikoErrorText(it.text()) }
            val writtenIn = uiLanguage()
            KikoButton(
                stringResource(Res.string.salon_note_send),
                {
                    busy = true
                    error = null
                    scope.launch {
                        val blocks = noteBlocks(summary, recap, tip)
                        val ok = guarded({ error = it }) { service.proposeNote(recap.id, title, blocks, writtenIn) }
                        busy = false
                        if (ok != null) sent = true
                    }
                },
                Modifier.fillMaxWidth(),
                enabled = !busy && title.trim().length >= MIN_TITLE && summary.isNotBlank(),
            )
        }
    }
}

/** Les blocs de la note : le résumé, les mots épinglés en exemples, le conseil. */
internal fun noteBlocks(summary: String, recap: SalonRecap, tip: String): List<NoteBlock> =
    buildList {
        summary
            .split(Regex("\\n\\s*\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { add(NoteBlock.Paragraph(it)) }
        if (recap.pins.isNotEmpty()) {
            add(NoteBlock.Examples(recap.pins.map { NoteExample(it.term, it.meaning.orEmpty()) }))
        }
        tip.trim().takeIf { it.isNotEmpty() }?.let { add(NoteBlock.Tip(it)) }
    }

private const val MIN_TITLE = 3
private const val MAX_TITLE = 120
private const val MAX_SUMMARY = 3000
private const val MAX_TIP = 400
