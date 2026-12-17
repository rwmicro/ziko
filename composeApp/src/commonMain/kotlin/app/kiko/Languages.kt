package app.kiko

import app.kiko.i18n.uiLanguage

/** Niveaux du Cadre européen commun de référence, utilisés pour les langues apprises. */
enum class CefrLevel { A1, A2, B1, B2, C1, C2 }

/**
 * Langue ou dialecte, identifié par son code ISO 639-1 (« fr ») ou 639-3 (« jv », « ary »).
 * [flag] : le pays dont on montre le drapeau (« FR », « GB-SCT ») ; vide s'il n'y en a pas.
 */
data class Language(
    val code: String,
    val nameFr: String,
    val nameId: String,
    val nativeName: String,
    val flag: String = "",
) {
    /** Le nom de la langue dans la langue de l'appareil : « Indonésien », ou « Bahasa Prancis » en indonésien. */
    fun displayName(): String = if (uiLanguage() == "id") nameId else nameFr

    /** Le nom au milieu d'une phrase : « indonésien » en français, inchangé en indonésien. */
    fun inSentence(): String = if (uiLanguage() == "id") nameId else nameFr.lowercase()
}

object Languages {
    /** Toutes les langues et dialectes, du catalogue généré. */
    val all: List<Language> = LanguageCatalog
    private val byCodes = all.associateBy { it.code }

    val French: Language = byCodes.getValue("fr")
    val Indonesian: Language = byCodes.getValue("id")

    /** La paire de départ de Ziko : français ↔ indonésien (accueil, salons). */
    val beta: List<Language> = listOf(French, Indonesian)

    fun byCode(code: String): Language? = byCodes[code]

    /** Pour une liste à choisir : français et indonésien d'abord, puis les autres par nom. */
    fun sorted(): List<Language> = beta + (all - beta.toSet()).sortedBy { it.displayName().lowercase() }
}

/** La langue correspond-elle à la recherche (code, nom en français, en indonésien ou natif) ? */
fun Language.matches(query: String): Boolean {
    val q = query.trim()
    return q.isEmpty() || code.equals(q, ignoreCase = true) ||
        listOf(nameFr, nameId, nativeName).any { it.contains(q, ignoreCase = true) }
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
