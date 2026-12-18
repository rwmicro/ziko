package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.data.ComposeTranslateSettings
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
import app.kiko.resources.onb_language_search
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoLanguageSelectField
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
 * Le réglage de traduction de mes messages pour cette discussion : activé ou non,
 * sélecteur de langue (avec les langues de la discussion épinglées en tête de liste),
 * barre segmentée des 3 registres, et Sauvegarder.
 */
@Composable
internal fun ComposeTranslateSheet(
    initial: ComposeTranslateSettings,
    enabled: Boolean,
    suggestedLanguages: List<String> = emptyList(),
    /** null : désactivé pour cette discussion. */
    onSave: (ComposeTranslateSettings?) -> Unit,
) {
    var on by remember { mutableStateOf(enabled) }
    var language by remember { mutableStateOf(initial.language) }
    var tone by remember { mutableStateOf(initial.tone) }
    val pinned = remember(suggestedLanguages, initial.language) {
        (listOf(initial.language) + suggestedLanguages).distinct()
    }

    KikoSheet(stringResource(Res.string.compose_tr_title)) {
        KikoToggleRow(
            stringResource(Res.string.compose_tr_enabled),
            checked = on,
            onCheckedChange = { on = it },
            detail = stringResource(Res.string.compose_tr_enabled_detail),
        )

        val settingsAlpha = if (on) 1f else DISABLED_ALPHA
        KikoSectionLabel(stringResource(Res.string.compose_tr_language), Modifier.alpha(settingsAlpha))
        KikoLanguageSelectField(
            selectedCode = language,
            onSelect = { language = it },
            placeholder = stringResource(Res.string.onb_language_search),
            sheetTitle = stringResource(Res.string.compose_tr_language),
            pinnedCodes = pinned,
            enabled = on,
            modifier = Modifier.alpha(settingsAlpha),
        )

        KikoSectionLabel(stringResource(Res.string.compose_tr_tone), Modifier.alpha(settingsAlpha))
        ToneSegmentedControl(
            selected = tone,
            enabled = on,
            onSelect = { tone = it },
            modifier = Modifier.alpha(settingsAlpha),
        )

        KikoButton(
            stringResource(Res.string.compose_tr_save),
            { onSave(if (on) ComposeTranslateSettings(language, tone) else null) },
            Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

/** Barre segmentée pleine largeur pour choisir le registre (Familier · Courant · Soutenu). */
@Composable
private fun ToneSegmentedControl(
    selected: WritingTone,
    enabled: Boolean,
    onSelect: (WritingTone) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Kiko.colors
    val outerShape = RoundedCornerShape(14.dp)
    val itemShape = RoundedCornerShape(10.dp)
    val order = listOf(WritingTone.Casual, WritingTone.Everyday, WritingTone.Formal)
    Row(
        modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(c.tint, outerShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        order.forEach { item ->
            val active = item == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(itemShape)
                    .then(
                        if (active) {
                            Modifier
                                .background(c.surface, itemShape)
                                .border(1.dp, c.hair, itemShape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(enabled = enabled, role = Role.RadioButton) { onSelect(item) }
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(item.label),
                    style = Kiko.type.captionStrong.copy(
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                    ),
                    color = if (active) c.primary else c.mid,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val DISABLED_ALPHA = 0.45f
