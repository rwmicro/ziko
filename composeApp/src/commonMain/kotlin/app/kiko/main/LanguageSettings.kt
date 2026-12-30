package app.kiko.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.i18n.AppLanguage
import app.kiko.i18n.manualUiLanguage
import app.kiko.i18n.setUiLanguage
import app.kiko.i18n.text
import app.kiko.partners.countryFlag
import app.kiko.resources.Res
import app.kiko.resources.set_language_follow
import app.kiko.resources.set_language_follow_detail
import app.kiko.resources.set_language_phone
import app.kiko.resources.set_language_saved
import app.kiko.resources.set_language_scope
import app.kiko.resources.set_language_section
import app.kiko.ui.components.KikoRadioOption
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoTip
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Choix de la langue de l'interface (seulement celles où l'app est traduite). */
@Composable
internal fun AppLanguageSettingsContent() {
    val manual = manualUiLanguage()
    var saved by remember { mutableStateOf(false) }

    // Le serveur l'apprend dans MainEffects, qui suit la langue affichée.
    fun applyChoice(code: String?) {
        setUiLanguage(code)
        saved = true
    }

    KikoSectionLabel(stringResource(Res.string.set_language_section))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KikoRadioOption(
            text = stringResource(Res.string.set_language_follow),
            detail = stringResource(Res.string.set_language_follow_detail),
            selected = manual == null,
            onClick = { applyChoice(null) },
        )
        AppLanguage.entries.forEach { language ->
            KikoRadioOption(
                text = "${countryFlag(language.flag)} ${language.nativeName}",
                detail = Languages.byCode(language.code)?.displayName().orEmpty(),
                selected = manual == language.code,
                onClick = { applyChoice(language.code) },
            )
        }
    }
    if (saved) {
        val label = AppLanguage.of(manual)?.nativeName ?: stringResource(Res.string.set_language_phone)
        KikoTip(stringResource(Res.string.set_language_saved, label))
    }
    Text(
        stringResource(Res.string.set_language_scope),
        style = Kiko.type.caption,
        color = Kiko.colors.mid,
    )
}

/** « 🇬🇧 English » : la langue de l'app en ce moment. */
internal fun appLanguageLabel(): String = AppLanguage.current().let { "${countryFlag(it.flag)} ${it.nativeName}" }
