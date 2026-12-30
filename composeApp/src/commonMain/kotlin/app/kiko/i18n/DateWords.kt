package app.kiko.i18n

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month

private const val MONTHS = 12

/** L'ordre des morceaux d'une date. */
internal enum class DateOrder {
    /** « 14 novembre 2026 » */
    DayMonth,

    /** « 14 de noviembre de 2026 » */
    DayOfMonth,

    /** « 2026年11月14日 » */
    YearFirst,
}

/**
 * Mots des dates et des aperçus, utilisés par des fonctions de format appelées hors Compose
 * (et testées sans appareil). Le reste des textes est dans composeResources/values*\/strings.xml.
 */
@Suppress("LongParameterList", "TooManyFunctions")
internal class DateWords(
    val shortDays: List<String>,
    val longDays: List<String>,
    val months: List<String>,
    val shortMonths: List<String>,
    val today: String,
    val yesterday: String,
    val tomorrow: String,
    val tonight: String,
    /** Les jours en minuscules au milieu d'une phrase (« lundi ») ; l'anglais garde la majuscule (« Monday »). */
    val lowerInSentence: Boolean,
    val daysAgo: (Int) -> String,
    private val order: DateOrder = DateOrder.DayMonth,
) {
    fun inSentence(word: String) = if (lowerInSentence) word.lowercase() else word

    fun shortDay(d: DayOfWeek) = shortDays[d.ordinal]

    fun longDay(d: DayOfWeek) = longDays[d.ordinal]

    /** « 14 novembre », « 14 de noviembre », « 11月14日 ». */
    fun longDate(d: LocalDate, withYear: Boolean = false): String {
        val month = months[d.month.ordinal]
        return when (order) {
            DateOrder.DayMonth -> "${d.day} $month" + if (withYear) " ${d.year}" else ""
            DateOrder.DayOfMonth -> "${d.day} de $month" + if (withYear) " de ${d.year}" else ""
            DateOrder.YearFirst -> (if (withYear) "${d.year}年" else "") + "$month${d.day}日"
        }
    }

    /** « 28 nov. », « 11月28日 ». */
    fun shortDate(d: LocalDate, withYear: Boolean = false): String =
        if (order == DateOrder.YearFirst) {
            longDate(d, withYear)
        } else {
            "${d.day} ${shortMonth(d.month)}" + if (withYear) " ${d.year}" else ""
        }

    /** « nov. 2026 », « 2026年11月 ». */
    fun monthYear(d: LocalDate): String =
        if (order == DateOrder.YearFirst) "${d.year}年${shortMonth(d.month)}" else "${shortMonth(d.month)} ${d.year}"

    /** « 04/11 », « 11/04 » quand le mois passe devant. */
    fun numericDate(d: LocalDate): String {
        val day = d.day.toString().padStart(2, '0')
        val month = (d.month.ordinal + 1).toString().padStart(2, '0')
        return if (order == DateOrder.YearFirst) "$month/$day" else "$day/$month"
    }

    /** « Lun. 12 », « 12日(月) ». */
    fun shortDayDate(d: LocalDate): String = dayDate(shortDay(d.dayOfWeek), d.day)

    /** « Lundi 12 », « 12日(月曜日) ». */
    fun longDayDate(d: LocalDate): String = dayDate(longDay(d.dayOfWeek), d.day)

    /** « Jeu. 12 déc. », « 12月12日(木) ». */
    fun fullShortDate(d: LocalDate): String {
        val name = shortDay(d.dayOfWeek)
        return if (order == DateOrder.YearFirst) "${shortDate(d)}($name)" else "$name ${shortDate(d)}"
    }

    private fun dayDate(name: String, day: Int) =
        if (order == DateOrder.YearFirst) "${day}日($name)" else "$name $day"

    private fun shortMonth(m: Month) = shortMonths[m.ordinal]

    companion object {
        val French = DateWords(
            shortDays = listOf("Lun.", "Mar.", "Mer.", "Jeu.", "Ven.", "Sam.", "Dim."),
            longDays = listOf("Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche"),
            months = listOf(
                "janvier", "février", "mars", "avril", "mai", "juin",
                "juillet", "août", "septembre", "octobre", "novembre", "décembre",
            ),
            shortMonths = listOf(
                "janv.",
                "févr.",
                "mars",
                "avr.",
                "mai",
                "juin",
                "juil.",
                "août",
                "sept.",
                "oct.",
                "nov.",
                "déc.",
            ),
            today = "Aujourd'hui",
            yesterday = "Hier",
            tomorrow = "Demain",
            tonight = "Ce soir",
            lowerInSentence = true,
            daysAgo = { "il y a $it jours" },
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
            lowerInSentence = false,
            daysAgo = { "$it hari lalu" },
        )

        val English = DateWords(
            shortDays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"),
            longDays = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"),
            months = listOf(
                "January", "February", "March", "April", "May", "June",
                "July", "August", "September", "October", "November", "December",
            ),
            shortMonths = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"),
            today = "Today",
            yesterday = "Yesterday",
            tomorrow = "Tomorrow",
            tonight = "Tonight",
            lowerInSentence = false,
            daysAgo = { "$it days ago" },
        )

        val Spanish = DateWords(
            shortDays = listOf("Lun.", "Mar.", "Mié.", "Jue.", "Vie.", "Sáb.", "Dom."),
            longDays = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"),
            months = listOf(
                "enero", "febrero", "marzo", "abril", "mayo", "junio",
                "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
            ),
            shortMonths = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic"),
            today = "Hoy",
            yesterday = "Ayer",
            tomorrow = "Mañana",
            tonight = "Esta noche",
            lowerInSentence = true,
            daysAgo = { "hace $it días" },
            order = DateOrder.DayOfMonth,
        )

        val Portuguese = DateWords(
            shortDays = listOf("Seg.", "Ter.", "Qua.", "Qui.", "Sex.", "Sáb.", "Dom."),
            longDays = listOf("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo"),
            months = listOf(
                "janeiro", "fevereiro", "março", "abril", "maio", "junho",
                "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
            ),
            shortMonths = listOf(
                "jan.", "fev.", "mar.", "abr.", "mai.", "jun.",
                "jul.", "ago.", "set.", "out.", "nov.", "dez.",
            ),
            today = "Hoje",
            yesterday = "Ontem",
            tomorrow = "Amanhã",
            tonight = "Hoje à noite",
            lowerInSentence = true,
            daysAgo = { "há $it dias" },
            order = DateOrder.DayOfMonth,
        )

        val Japanese = DateWords(
            shortDays = listOf("月", "火", "水", "木", "金", "土", "日"),
            longDays = listOf("月曜日", "火曜日", "水曜日", "木曜日", "金曜日", "土曜日", "日曜日"),
            months = List(MONTHS) { "${it + 1}月" },
            shortMonths = List(MONTHS) { "${it + 1}月" },
            today = "今日",
            yesterday = "昨日",
            tomorrow = "明日",
            tonight = "今夜",
            lowerInSentence = false,
            daysAgo = { "${it}日前" },
            order = DateOrder.YearFirst,
        )

        /** Les mots de la langue de l'app. */
        fun current(): DateWords = when (AppLanguage.current()) {
            AppLanguage.French -> French
            AppLanguage.Indonesian -> Indonesian
            AppLanguage.English -> English
            AppLanguage.Spanish -> Spanish
            AppLanguage.Portuguese -> Portuguese
            AppLanguage.Japanese -> Japanese
        }
    }
}
