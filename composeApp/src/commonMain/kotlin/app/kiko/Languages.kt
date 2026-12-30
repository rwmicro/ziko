package app.kiko

import androidx.compose.runtime.Immutable
import app.kiko.i18n.AppLanguage

/** Niveaux du Cadre européen commun de référence, utilisés pour les langues apprises. */
enum class CefrLevel { A1, A2, B1, B2, C1, C2 }

/**
 * Langue ou dialecte, identifié par son code ISO 639-1 (« fr ») ou 639-3 (« jv », « ary »).
 * [flag] : le pays dont on montre le drapeau (« FR », « GB-SCT ») ; vide s'il n'y en a pas.
 */
@Immutable
data class Language(
    val code: String,
    val nameFr: String,
    val nameId: String,
    val nativeName: String,
    val flag: String = "",
) {
    /** Le nom de la langue dans la langue de l'app : « Indonésien », ou « Bahasa Prancis » en indonésien. */
    fun displayName(): String = nameIn(AppLanguage.current()).replaceFirstChar { it.uppercase() }

    /** Le nom au milieu d'une phrase : « indonésien » en français, « Indonesian » en anglais. */
    fun inSentence(): String {
        val language = AppLanguage.current()
        return nameIn(language).let { if (language == AppLanguage.French) it.lowercase() else it }
    }

    private fun nameIn(language: AppLanguage): String =
        when (language) {
            AppLanguage.French -> nameFr
            AppLanguage.Indonesian -> nameId
            AppLanguage.English -> LanguageNamesEnglish[code]
            AppLanguage.Spanish -> LanguageNamesSpanish[code]
            AppLanguage.Portuguese -> LanguageNamesPortuguese[code]
            AppLanguage.Japanese -> LanguageNamesJapanese[code]
        } ?: nativeName
}

object Languages {
    /** Toutes les langues et dialectes, du catalogue généré. */
    val all: List<Language> = LanguageCatalog
    private val byCodes = all.associateBy { it.code }

    val French: Language = byCodes.getValue("fr")
    val Indonesian: Language = byCodes.getValue("id")

    /** La paire de départ de Ziko : français ↔ indonésien (accueil, salons). */
    val beta: List<Language> = listOf(French, Indonesian)

    /** Triées une fois par langue de l'app : la liste sert à chaque frappe dans une recherche. */
    private val sortedBy = mutableMapOf<AppLanguage, List<Language>>()

    fun byCode(code: String): Language? = byCodes[code]

    /** Pour une liste à choisir : français et indonésien d'abord, puis les autres par nom (mis en cache). */
    fun sorted(): List<Language> = sortedBy.getOrPut(AppLanguage.current()) {
        beta + (all - beta.toSet()).sortedBy { it.displayName().lowercase() }
    }
}

/** Correspond-elle à la recherche (code, nom dans la langue de l'app, en français, en indonésien ou natif) ? */
fun Language.matches(query: String): Boolean {
    val q = query.trim()
    return q.isEmpty() ||
        code.equals(q, ignoreCase = true) ||
        displayName().contains(q, ignoreCase = true) ||
        nameFr.contains(q, ignoreCase = true) ||
        nameId.contains(q, ignoreCase = true) ||
        nativeName.contains(q, ignoreCase = true)
}

/**
 * Deux personnes forment un échange possible si chacune apprend une langue natale de l'autre.
 * C'est le premier filtre strict de l'algorithme de mise en relation.
 */
fun isReciprocalExchange(
    myNative: Set<String>,
    myLearning: Set<String>,
    theirNative: Set<String>,
    theirLearning: Set<String>,
): Boolean = myLearning.any { it in theirNative } && theirLearning.any { it in myNative }
