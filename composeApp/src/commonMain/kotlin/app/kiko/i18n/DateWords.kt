package app.kiko.i18n

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Month

/**
 * Mots des dates et des aperçus, utilisés par des fonctions de format appelées hors Compose
 * (et testées sans appareil). Le reste des textes est dans composeResources/values*\/strings.xml.
 */
internal class DateWords(
    val shortDays: List<String>,
    val longDays: List<String>,
    val months: List<String>,
    val shortMonths: List<String>,
    val today: String,
    val yesterday: String,
    val tomorrow: String,
    val tonight: String,
) {
    fun shortDay(d: DayOfWeek) = shortDays[d.ordinal]

    fun longDay(d: DayOfWeek) = longDays[d.ordinal]

    fun month(m: Month) = months[m.ordinal]

    fun shortMonth(m: Month) = shortMonths[m.ordinal]

    companion object {
        val French = DateWords(
            shortDays = listOf("Lun.", "Mar.", "Mer.", "Jeu.", "Ven.", "Sam.", "Dim."),
            longDays = listOf("Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche"),
            months = listOf(
                "janvier", "février", "mars", "avril", "mai", "juin",
                "juillet", "août", "septembre", "octobre", "novembre", "décembre",
            ),
            shortMonths = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc."),
            today = "Aujourd'hui",
            yesterday = "Hier",
            tomorrow = "Demain",
            tonight = "Ce soir",
        )

        val Indonesian = DateWords(
            shortDays = listOf("Sen.", "Sel.", "Rab.", "Kam.", "Jum.", "Sab.", "Min."),
            longDays = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu"),
            months = listOf(
                "Januari", "Februari", "Maret", "April", "Mei", "Juni",
                "Juli", "Agustus", "September", "Oktober", "November", "Desember",
            ),
            shortMonths = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des"),
            today = "Hari ini",
            yesterday = "Kemarin",
            tomorrow = "Besok",
            tonight = "Malam ini",
        )

        /** Les mots de la langue de l'appareil. */
        fun current(): DateWords = if (uiLanguage() == "id") Indonesian else French
    }
}
