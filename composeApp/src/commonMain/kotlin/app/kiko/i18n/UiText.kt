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
 * Les textes de l'app vivent dans composeResources/values/strings.xml (français, langue par défaut)
 * et values-id/strings.xml (indonésien). La langue suit celle de l'appareil.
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
    runCatching { app.kiko.notifications.LocalStore.get("ui_language") }.getOrNull(),
)

/** Langue d'interface forcée manuellement (« fr » ou « id »), ou null si on suit l'appareil. */
fun manualUiLanguage(): String? = manualUiLanguage

fun setUiLanguage(lang: String?) {
    manualUiLanguage = lang
    app.kiko.notifications.LocalStore.set("ui_language", lang)
}

/**
 * Langue de l'interface : réglée manuellement, sinon « id » si l'appareil est réglé en indonésien, sinon « fr ».
 * Sert aux formats écrits en Kotlin (dates) et à dire au serveur dans quelle langue envoyer les notifications.
 */
fun uiLanguage(): String = manualUiLanguage ?: when (Locale.current.language) {
    "id", "in" -> "id"
    else -> "fr"
}
