package app.kiko.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.CefrLevel
import app.kiko.Languages
import app.kiko.data.EditableProfile
import app.kiko.data.ProfileService
import app.kiko.feed.MyVoiceRecorder
import app.kiko.i18n.UiText
import app.kiko.i18n.interestLabel
import app.kiko.i18n.text
import app.kiko.onboarding.InterestChoices
import app.kiko.onboarding.MinInterests
import app.kiko.resources.Res
import app.kiko.resources.edit_interests_min
import app.kiko.resources.edit_name_required
import app.kiko.resources.edit_save
import app.kiko.resources.edit_section_identity
import app.kiko.resources.edit_section_interests
import app.kiko.resources.edit_section_photos
import app.kiko.resources.edit_section_voice
import app.kiko.resources.edit_show_city
import app.kiko.resources.edit_show_city_detail
import app.kiko.resources.me_edit_profile
import app.kiko.resources.onb_city
import app.kiko.resources.onb_city_placeholder
import app.kiko.resources.onb_first_name
import app.kiko.resources.onb_first_name_placeholder
import app.kiko.resources.onb_level_title
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoLevelPicker
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoToggleRow
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * « Modifier le profil » (maquette 31) : photo et couverture, prénom, ville, niveau dans la langue apprise,
 * centres d'intérêt et voix de profil. [onSaved] reçoit le prénom enregistré.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditProfileScreen(
    profile: ProfileService,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf<EditableProfile?>(null) }
    var error by remember { mutableStateOf<UiText?>(null) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(profile) { draft = guarded({ error = it }) { profile.editableProfile() } }
    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(stringResource(Res.string.me_edit_profile), onBack)
            KikoScrollColumn(Modifier.weight(1f)) {
                error?.let { KikoErrorText(it.text()) }
                val p = draft ?: return@KikoScrollColumn
                KikoSectionLabel(stringResource(Res.string.edit_section_photos))
                ProfilePhotosEditor(profile, p.firstName, onError = { error = it })
                IdentityFields(p) { draft = it }
                p.learning?.let { code ->
                    KikoSectionLabel(
                        stringResource(Res.string.onb_level_title, Languages.byCode(code)?.displayName() ?: code),
                    )
                    KikoLevelPicker(
                        levels = CefrLevel.entries.map { it.name },
                        selected = p.level ?: CefrLevel.A1.name,
                        onSelect = { draft = p.copy(level = it) },
                    )
                }
                KikoSectionLabel(stringResource(Res.string.edit_section_interests))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Les intérêts déjà enregistrés hors de la liste restent proposés.
                    (InterestChoices + p.interests).distinct().forEach { interest ->
                        val on = interest in p.interests
                        KikoChip(
                            text = interestLabel(interest),
                            selected = on,
                            onClick = {
                                draft = p.copy(interests = if (on) p.interests - interest else p.interests + interest)
                            },
                        )
                    }
                }
                if (p.interests.size < MinInterests) {
                    Text(
                        stringResource(Res.string.edit_interests_min, MinInterests),
                        style = Kiko.type.caption,
                        color = Kiko.colors.mid,
                    )
                }
                KikoSectionLabel(stringResource(Res.string.edit_section_voice))
                MyVoiceRecorder(profile, onSaved = {}, onError = { error = it })
                val valid = p.firstName.isNotBlank() && p.interests.size >= MinInterests
                KikoButton(
                    stringResource(Res.string.edit_save),
                    onClick = {
                        saving = true
                        scope.launch {
                            val saved = guarded({ error = it }) { profile.saveEditableProfile(p) }
                            if (saved != null) onSaved(p.firstName.trim())
                            saving = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    enabled = valid && !saving,
                )
            }
        }
    }
}

@Composable
private fun IdentityFields(
    p: EditableProfile,
    onChange: (EditableProfile) -> Unit,
) {
    KikoSectionLabel(stringResource(Res.string.edit_section_identity))
    KikoTextField(
        value = p.firstName,
        onValueChange = { onChange(p.copy(firstName = it.take(MAX_FIRST_NAME))) },
        label = stringResource(Res.string.onb_first_name),
        placeholder = stringResource(Res.string.onb_first_name_placeholder),
        error = if (p.firstName.isBlank()) stringResource(Res.string.edit_name_required) else null,
    )
    KikoTextField(
        value = p.city,
        onValueChange = { onChange(p.copy(city = it)) },
        label = stringResource(Res.string.onb_city),
        placeholder = stringResource(Res.string.onb_city_placeholder),
    )
    KikoToggleRow(
        stringResource(Res.string.edit_show_city),
        checked = p.showCity,
        onCheckedChange = { onChange(p.copy(showCity = it)) },
        detail = stringResource(Res.string.edit_show_city_detail),
    )
}

/** La base refuse un prénom de plus de 40 caractères. */
private const val MAX_FIRST_NAME = 40
