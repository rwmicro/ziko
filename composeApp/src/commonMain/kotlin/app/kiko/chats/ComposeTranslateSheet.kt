package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kiko.data.ComposeTranslateSettings
import app.kiko.data.WritingLanguages
import app.kiko.data.WritingTone
import app.kiko.resources.Res
import app.kiko.resources.compose_tr_casual
import app.kiko.resources.compose_tr_enabled
import app.kiko.resources.compose_tr_enabled_detail
import app.kiko.resources.compose_tr_everyday
import app.kiko.resources.compose_tr_formal
import app.kiko.resources.compose_tr_language
import app.kiko.resources.compose_tr_save
import app.kiko.resources.compose_tr_title
import app.kiko.resources.compose_tr_tone
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoToggleRow
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val WritingTone.label: StringResource
    get() = when (this) {
        WritingTone.Formal -> Res.string.compose_tr_formal
        WritingTone.Everyday -> Res.string.compose_tr_everyday
        WritingTone.Casual -> Res.string.compose_tr_casual
    }

/**
 * Le réglage de traduction de mes messages pour cette discussion : activé ou non, la langue,
 * le ton, et Sauvegarder. Une fois activé, un toucher sur le logo traduit le brouillon.
 */
@Composable
internal fun ComposeTranslateSheet(
    initial: ComposeTranslateSettings,
    enabled: Boolean,
    /** null : désactivé pour cette discussion. */
    onSave: (ComposeTranslateSettings?) -> Unit,
) {
    var on by remember { mutableStateOf(enabled) }
    var language by remember { mutableStateOf(initial.language) }
    var tone by remember { mutableStateOf(initial.tone) }

    KikoSheet(stringResource(Res.string.compose_tr_title)) {
        KikoToggleRow(
            stringResource(Res.string.compose_tr_enabled),
            checked = on,
            onCheckedChange = { on = it },
            detail = stringResource(Res.string.compose_tr_enabled_detail),
        )

        val settingsAlpha = if (on) 1f else DISABLED_ALPHA
        KikoSectionLabel(stringResource(Res.string.compose_tr_language), Modifier.alpha(settingsAlpha))
        LanguageDropdown(language, enabled = on, onSelect = { language = it })

        KikoSectionLabel(stringResource(Res.string.compose_tr_tone), Modifier.alpha(settingsAlpha))
        FlowRow(
            Modifier.alpha(settingsAlpha),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WritingTone.entries.forEach { t ->
                KikoChip(stringResource(t.label), selected = tone == t, onClick = { if (on) tone = t })
            }
        }

        KikoButton(
            stringResource(Res.string.compose_tr_save),
            { onSave(if (on) ComposeTranslateSettings(language, tone) else null) },
            Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

/** La liste déroulante des langues : drapeau, nom dans la langue elle-même. */
@Composable
private fun LanguageDropdown(selected: String, enabled: Boolean, onSelect: (String) -> Unit) {
    val c = Kiko.colors
    var open by remember { mutableStateOf(false) }
    val current = WritingLanguages.byCode(selected)
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.fillMaxWidth().alpha(if (enabled) 1f else DISABLED_ALPHA)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(c.surface, shape)
                .border(2.dp, c.hair, shape)
                .clickable(enabled = enabled, role = Role.DropdownList) { open = true }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KikoFlag(selected)
            Text(current?.native ?: selected, style = Kiko.type.body, color = c.ink, modifier = Modifier.weight(1f))
            Icon(KikoIcons.Chevron, null, tint = c.mid, modifier = Modifier.size(20.dp).rotate(90f))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.heightIn(max = 360.dp).background(c.surface),
        ) {
            WritingLanguages.all.forEach { l ->
                DropdownMenuItem(
                    text = {
                        Text(
                            l.native,
                            style = if (l.code == selected) Kiko.type.bodyStrong else Kiko.type.body,
                            color = c.ink,
                        )
                    },
                    leadingIcon = { KikoFlag(l.code) },
                    onClick = {
                        onSelect(l.code)
                        open = false
                    },
                )
            }
        }
    }
}

private const val DISABLED_ALPHA = 0.4f
