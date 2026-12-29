package app.kiko.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.CefrLevel
import app.kiko.Languages
import app.kiko.LocalAppConfig
import app.kiko.chats.SheetOverlay
import app.kiko.data.EditableProfile
import app.kiko.data.LearningLanguage
import app.kiko.data.ProfileService
import app.kiko.feed.MyVoiceRecorder
import app.kiko.i18n.UiText
import app.kiko.i18n.interestLabel
import app.kiko.i18n.text
import app.kiko.onboarding.interestChoices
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
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoLanguagePickerSheet
import app.kiko.ui.components.KikoLevelBadge
import app.kiko.ui.components.KikoLevelPicker
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoToggleRow
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private enum class LanguagePickTarget { Native, Learning }

/**
 * « Modifier le profil » (maquette 31) : photo et couverture, prénom, ville, langues natales,
 * langues apprises avec leur niveau CECR individuel, centres d'intérêt et voix de profil.
 * [onSaved] reçoit le prénom enregistré.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditProfileScreen(
    profile: ProfileService,
    onBack: () -> Unit,
    onSaved: (firstName: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf<EditableProfile?>(null) }
    var error by remember { mutableStateOf<UiText?>(null) }
    var saving by remember { mutableStateOf(false) }
    var pickTarget by remember { mutableStateOf<LanguagePickTarget?>(null) }

    LaunchedEffect(profile) { draft = guarded({ error = it }) { profile.editableProfile() } }

    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(stringResource(Res.string.me_edit_profile), onBack)
            KikoScrollColumn(Modifier.weight(1f)) {
                error?.let { KikoErrorText(it.text()) }
                val p = draft ?: return@KikoScrollColumn
                val learnings = p.allLearningLanguages

                KikoSectionLabel(stringResource(Res.string.edit_section_photos))
                ProfilePhotosEditor(profile, p.firstName, onError = { error = it })
                IdentityFields(p) { draft = it }

                // Langues natales avec drapeaux.
                KikoSectionLabel("Langues natales")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    p.nativeLanguages.forEach { code ->
                        val name = Languages.byCode(code)?.displayName() ?: code.uppercase()
                        KikoChip(
                            text = if (p.nativeLanguages.size > 1) "$name ✕" else name,
                            flag = code,
                            selected = true,
                            onClick = {
                                if (p.nativeLanguages.size > 1) {
                                    draft = p.copy(nativeLanguages = p.nativeLanguages - code)
                                }
                            },
                        )
                    }
                    KikoChip(
                        text = "+ Ajouter",
                        selected = false,
                        onClick = { pickTarget = LanguagePickTarget.Native },
                    )
                }

                // Multiples langues apprises, chacune avec son propre niveau CECR.
                KikoSectionLabel("Langues que j'apprends")
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    learnings.forEach { entry ->
                        val name = Languages.byCode(entry.code)?.displayName() ?: entry.code.uppercase()
                        KikoCard(Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                KikoFlag(entry.code, width = 26.dp)
                                Text(name, style = Kiko.type.bodyStrong, color = Kiko.colors.ink)
                                KikoLevelBadge(entry.level)
                                Spacer(Modifier.weight(1f))
                                if (learnings.size > 1) {
                                    KikoLinkButton(
                                        text = "Retirer",
                                        onClick = {
                                            val updated = learnings.filterNot { it.code == entry.code }
                                            draft = p.copy(
                                                learning = updated.firstOrNull()?.code,
                                                level = updated.firstOrNull()?.level,
                                                learningLanguages = updated,
                                            )
                                        },
                                        color = Kiko.colors.mid,
                                    )
                                }
                            }
                            KikoLevelPicker(
                                levels = CefrLevel.entries.map { it.name },
                                selected = entry.level,
                                onSelect = { newLevel ->
                                    val updated = learnings.map {
                                        if (it.code == entry.code) it.copy(level = newLevel) else it
                                    }
                                    draft = p.copy(
                                        learning = updated.firstOrNull()?.code,
                                        level = updated.firstOrNull()?.level,
                                        learningLanguages = updated,
                                    )
                                },
                            )
                        }
                    }
                    KikoChip(
                        text = "+ Ajouter une langue",
                        selected = false,
                        onClick = { pickTarget = LanguagePickTarget.Learning },
                    )
                }

                KikoSectionLabel(stringResource(Res.string.edit_section_interests))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Les intérêts déjà enregistrés hors de la liste restent proposés.
                    (interestChoices(LocalAppConfig.current.interests) + p.interests).distinct().forEach { interest ->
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
                val valid = p.firstName.isNotBlank() &&
                    p.interests.size >= MinInterests &&
                    p.nativeLanguages.isNotEmpty() &&
                    learnings.isNotEmpty()
                KikoButton(
                    stringResource(Res.string.edit_save),
                    onClick = {
                        saving = true
                        scope.launch {
                            val normalized = p.copy(
                                learning = learnings.firstOrNull()?.code,
                                level = learnings.firstOrNull()?.level,
                                learningLanguages = learnings,
                            )
                            val saved = guarded({ error = it }) { profile.saveEditableProfile(normalized) }
                            if (saved != null) onSaved(p.firstName.trim())
                            saving = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    enabled = valid && !saving,
                )
            }
        }

        val current = draft
        val target = pickTarget
        if (target != null && current != null) {
            val learningCodes = current.allLearningLanguages.map { it.code }.toSet()
            val excluded = current.nativeLanguages + learningCodes
            SheetOverlay(onDismiss = { pickTarget = null }) {
                KikoLanguagePickerSheet(
                    selected = null,
                    disabled = excluded,
                    onSelect = { code ->
                        draft = when (target) {
                            LanguagePickTarget.Native -> current.copy(nativeLanguages = current.nativeLanguages + code)
                            LanguagePickTarget.Learning -> {
                                val updated = current.allLearningLanguages + LearningLanguage(code, CefrLevel.A1.name)
                                current.copy(
                                    learning = updated.firstOrNull()?.code,
                                    level = updated.firstOrNull()?.level,
                                    learningLanguages = updated,
                                )
                            }
                        }
                        pickTarget = null
                    },
                    title = if (target == LanguagePickTarget.Native) {
                        "Ajouter une langue natale"
                    } else {
                        "Ajouter une langue à apprendre"
                    },
                )
            }
        }
    }
}

@Composable
private fun IdentityFields(
    profile: EditableProfile,
    onChange: (EditableProfile) -> Unit,
) {
    KikoSectionLabel(stringResource(Res.string.edit_section_identity))
    KikoTextField(
        profile.firstName,
        { onChange(profile.copy(firstName = it.take(MAX_NAME))) },
        label = stringResource(Res.string.onb_first_name),
        placeholder = stringResource(Res.string.onb_first_name_placeholder),
        error = if (profile.firstName.isBlank()) stringResource(Res.string.edit_name_required) else null,
    )
    KikoTextField(
        profile.city,
        { onChange(profile.copy(city = it.take(MAX_CITY))) },
        label = stringResource(Res.string.onb_city),
        placeholder = stringResource(Res.string.onb_city_placeholder),
    )
    KikoToggleRow(
        stringResource(Res.string.edit_show_city),
        profile.showCity,
        { onChange(profile.copy(showCity = it)) },
        detail = stringResource(Res.string.edit_show_city_detail),
    )
}

private const val MAX_NAME = 40
private const val MAX_CITY = 80
