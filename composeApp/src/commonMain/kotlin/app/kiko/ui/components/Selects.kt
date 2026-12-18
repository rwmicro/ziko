package app.kiko.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kiko.Languages
import app.kiko.matches
import app.kiko.partners.countryName
import app.kiko.partners.CountryNames
import app.kiko.resources.Res
import app.kiko.resources.common_search
import app.kiko.resources.onb_language_search
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/**
 * Champ de sélection standardisé de Kiko (`.fld`).
 * Ressemble à un champ texte avec étiquette, boîte blanche bordée, drapeau optionnel,
 * texte sélectionné ou placeholder, et chevron invitant à l'ouverture de la feuille de choix.
 */
@Composable
fun KikoSelectField(
    text: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    flag: String? = null,
    helper: String? = null,
    error: String? = null,
    enabled: Boolean = true,
) {
    val c = Kiko.colors
    val borderColor = when {
        error != null -> c.error
        else -> c.hair
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (label != null) Text(label, style = Kiko.type.captionStrong, color = c.mid)
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .background(c.surface, RoundedCornerShape(14.dp))
                .border(if (error != null) 2.5.dp else 2.dp, borderColor, RoundedCornerShape(14.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (flag != null) {
                    KikoFlag(flag, width = 24.dp)
                }
                Box(Modifier.weight(1f)) {
                    if (!text.isNullOrBlank()) {
                        Text(text, style = Kiko.type.bodyStrong, color = c.ink)
                    } else {
                        Text(placeholder, style = Kiko.type.body, color = c.soft)
                    }
                }
                Icon(
                    KikoIcons.Chevron,
                    contentDescription = null,
                    tint = c.mid,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        val note = error ?: helper
        if (note != null) Text(note, style = Kiko.type.micro, color = if (error != null) c.error else c.mid)
    }
}

/**
 * Feuille de sélection d'une langue avec champ de recherche instantané,
 * langues recommandées ([pinnedCodes]) épinglées en tête puis tri alphabétique.
 */
@Composable
fun KikoLanguagePickerSheet(
    selected: String?,
    onSelect: (String) -> Unit,
    title: String = "Choisir une langue",
    disabled: Set<String> = emptySet(),
    pinnedCodes: List<String> = emptyList(),
    searchPlaceholder: String? = null,
) {
    var query by remember { mutableStateOf("") }
    val placeholder = searchPlaceholder ?: stringResource(Res.string.onb_language_search)
    val ordered = remember(pinnedCodes, selected) {
        val base = Languages.sorted()
        val topCodes = (listOfNotNull(selected) + pinnedCodes).distinct()
        if (topCodes.isEmpty()) {
            base
        } else {
            val top = topCodes.mapNotNull { code -> base.firstOrNull { it.code == code } }
            val topSet = top.map { it.code }.toSet()
            top + base.filterNot { it.code in topSet }
        }
    }
    val shown = remember(query, ordered) {
        if (query.isBlank()) ordered else ordered.filter { it.matches(query) }
    }

    KikoSheet(title, Modifier.height(560.dp)) {
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            KikoSearchField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = placeholder,
            )
            LazyColumn(Modifier.weight(1f)) {
                items(shown, key = { it.code }, contentType = { "lang" }) { language ->
                    val isDisabled = language.code in disabled
                    KikoSelectRow(
                        text = language.displayName(),
                        detail = language.nativeName,
                        flag = language.code,
                        selected = language.code == selected,
                        enabled = !isDisabled,
                        onClick = { onSelect(language.code) },
                    )
                }
            }
        }
    }
}

private val DefaultSortedCountryCodes: List<String> by lazy {
    CountryNames.keys.sortedBy(::countryName)
}

/**
 * Feuille de sélection d'un pays avec recherche instantanée et drapeaux nationaux.
 */
@Composable
fun KikoCountryPickerSheet(
    selected: String?,
    onSelect: (String) -> Unit,
    title: String = "Choisir un pays",
    countryCodes: List<String>? = null,
    searchPlaceholder: String? = null,
) {
    var query by remember { mutableStateOf("") }
    val placeholder = searchPlaceholder ?: stringResource(Res.string.common_search)
    val allCodes = remember(countryCodes) {
        countryCodes ?: DefaultSortedCountryCodes
    }
    val shown = remember(query, allCodes) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) allCodes
        else allCodes.filter { code ->
            code.lowercase().contains(q) || countryName(code).lowercase().contains(q)
        }
    }

    KikoSheet(title, Modifier.height(560.dp)) {
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            KikoSearchField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = placeholder,
            )
            LazyColumn(Modifier.weight(1f)) {
                items(shown, key = { it }, contentType = { "country" }) { code ->
                    KikoSelectRow(
                        text = countryName(code),
                        detail = code.uppercase(),
                        flag = code.uppercase(),
                        selected = code.equals(selected, ignoreCase = true),
                        onClick = { onSelect(code) },
                    )
                }
            }
        }
    }
}

/**
 * Sélecteur complet de langue : champ cliquable + feuille modale intégrée.
 */
@Composable
fun KikoLanguageSelectField(
    selectedCode: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "Choisir une langue",
    sheetTitle: String = "Choisir une langue",
    disabled: Set<String> = emptySet(),
    pinnedCodes: List<String> = emptyList(),
    helper: String? = null,
    error: String? = null,
    enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    val language = remember(selectedCode) { selectedCode?.let { Languages.byCode(it) } }

    KikoSelectField(
        text = language?.displayName(),
        onClick = { open = true },
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        flag = language?.code,
        helper = helper,
        error = error,
        enabled = enabled,
    )

    if (open) {
        SelectSheetDialog(onDismiss = { open = false }) {
            KikoLanguagePickerSheet(
                selected = selectedCode,
                onSelect = {
                    onSelect(it)
                    open = false
                },
                title = sheetTitle,
                disabled = disabled,
                pinnedCodes = pinnedCodes,
            )
        }
    }
}

/**
 * Sélecteur complet de pays : champ cliquable + feuille modale intégrée.
 */
@Composable
fun KikoCountrySelectField(
    selectedCode: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "Choisir un pays",
    sheetTitle: String = "Choisir un pays",
    helper: String? = null,
    error: String? = null,
    enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    val name = remember(selectedCode) { selectedCode?.let(::countryName) }

    KikoSelectField(
        text = name,
        onClick = { open = true },
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        flag = selectedCode?.uppercase(),
        helper = helper,
        error = error,
        enabled = enabled,
    )

    if (open) {
        SelectSheetDialog(onDismiss = { open = false }) {
            KikoCountryPickerSheet(
                selected = selectedCode,
                onSelect = {
                    onSelect(it)
                    open = false
                },
                title = sheetTitle,
            )
        }
    }
}

@Composable
private fun SelectSheetDialog(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // Le Dialog système assombrit déjà l'arrière-plan : ne pas empiler un second voile noir.
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                content()
            }
        }
    }
}
