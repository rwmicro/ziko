package app.kiko.onboarding

import androidx.compose.ui.text.intl.Locale
import app.kiko.Language
import app.kiko.Languages
import app.kiko.i18n.AppLanguage
import app.kiko.i18n.manualUiLanguage

/** Combien de temps une langue reste à droite, sur l'accueil. */
internal const val PARTNER_TURN_MS = 3000L

/** « Salut, ça va ? », comme on l'écrit à quelqu'un de son âge. */
private val greetings = mapOf(
    "id" to "Halo! Apa kabar?",
    "fr" to "Salut ! Ça va ?",
    "en" to "Hi! How are you?",
    "es" to "¡Hola! ¿Qué tal?",
    "ja" to "やあ！元気？",
    "pt" to "Oi! Tudo bem?",
    "ko" to "안녕! 잘 지내?",
    "de" to "Hallo! Wie geht's?",
    "it" to "Ciao! Come va?",
)

/** Des langues qu'on peut avoir sur son téléphone sans que l'accueil les fasse défiler. */
private val moreGreetings = mapOf(
    "nl" to "Hoi! Hoe gaat het?",
    "tr" to "Selam! Nasılsın?",
    "pl" to "Cześć! Co słychać?",
    "ru" to "Привет! Как дела?",
    "vi" to "Chào bạn! Khỏe không?",
    "zh" to "嗨！你好吗？",
    "ar" to "مرحبا! كيف حالك؟",
    "ms" to "Hai! Apa khabar?",
)

/** Le bonjour dans [language], en anglais si on ne l'a pas. */
internal fun greeting(language: Language): String =
    greetings[language.code] ?: moreGreetings[language.code] ?: greetings.getValue("en")

/** Les langues qui défilent à droite : toutes celles qu'on salue, sauf la sienne ([mine]). */
internal fun partnerLanguages(mine: Language): List<Language> =
    greetings.keys.filter { it != mine.code }.mapNotNull(Languages::byCode)

/** La langue de la personne : celle choisie pour l'app, sinon celle de l'appareil. */
internal fun deviceLanguage(): Language = languageOfTag(manualUiLanguage() ?: Locale.current.language)

/** « pt-BR » → portugais, « iw » (ancien code Android) → hébreu ; la langue par défaut si on ne la connaît pas. */
internal fun languageOfTag(tag: String): Language {
    val code = tag.substringBefore('-').substringBefore('_').lowercase()
    return Languages.byCode(oldCodes[code] ?: code) ?: Languages.byCode(AppLanguage.Default.code) ?: Languages.French
}

private val oldCodes = mapOf("in" to "id", "iw" to "he", "ji" to "yi", "no" to "nb")
