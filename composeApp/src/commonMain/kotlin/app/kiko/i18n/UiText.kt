package app.kiko.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.intl.Locale
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * Un texte à montrer, préparé hors de l'interface (état, service, erreur).
 *
 * Les textes de l'app vivent dans composeResources/values-xx/strings.xml, un dossier par langue ([AppLanguage]) ;
 * `values` est l'anglais, la langue par défaut. La langue suit celle de l'appareil, sauf choix dans les réglages.
 * Le code hors Compose renvoie un [UiText] : l'écran le traduit au moment de l'afficher.
 */
sealed interface UiText {
    data class Res(val id: StringResource, val args: List<Any> = emptyList()) : UiText

    /** Texte déjà prêt (venu du serveur, ou saisi par quelqu'un). */
    data class Plain(val text: String) : UiText
}

fun StringResource.ui(vararg args: Any): UiText = UiText.Res(this, args.toList())

@Suppress("SpreadOperator")
@Composable
fun UiText.text(): String = when (this) {
    is UiText.Res -> stringResource(id, *args.map { if (it is UiText) it.text() else it }.toTypedArray())
    is UiText.Plain -> text
}

@Suppress("SpreadOperator")
suspend fun UiText.load(): String = when (this) {
    is UiText.Res -> getString(id, *args.map { if (it is UiText) it.load() else it }.toTypedArray())
    is UiText.Plain -> text
}

private var manualUiLanguage by mutableStateOf(
    systemAppLanguage() ?: runCatching { app.kiko.notifications.LocalStore.get("ui_language") }.getOrNull(),
)

/** Langue d'interface choisie dans les réglages (le code d'une [AppLanguage]), ou null si on suit l'appareil. */
fun manualUiLanguage(): String? = manualUiLanguage

fun setUiLanguage(lang: String?) {
    manualUiLanguage = lang
    runCatching { app.kiko.notifications.LocalStore.set("ui_language", lang) }
    rememberAppLocale(lang)
}

/**
 * Langue de l'interface : réglée manuellement, sinon celle de l'appareil si l'app l'a, sinon l'anglais.
 * Sert aux formats écrits en Kotlin (dates) et à dire au serveur dans quelle langue envoyer les notifications.
 */
fun uiLanguage(): String =
    manualUiLanguage ?: (AppLanguage.of(Locale.current.language) ?: AppLanguage.Default).code
