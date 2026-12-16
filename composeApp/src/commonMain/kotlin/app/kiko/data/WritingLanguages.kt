package app.kiko.data

/**
 * Les langues dans lesquelles traduire ce que j'écris (fonction « tone-translate », Claude).
 * [native] : le nom de la langue dans la langue elle-même ; [fr] : en français, pour la recherche.
 */
data class WritingLanguage(val code: String, val native: String, val fr: String) {
    fun matches(query: String): Boolean {
        val q = query.trim().lowercase()
        return q.isEmpty() || code == q || native.lowercase().contains(q) || fr.lowercase().contains(q)
    }
}

object WritingLanguages {
    val all: List<WritingLanguage> = listOf(
        WritingLanguage("fr", "Français", "Français"),
        WritingLanguage("id", "Bahasa Indonesia", "Indonésien"),
        WritingLanguage("en", "English", "Anglais"),
        WritingLanguage("es", "Español", "Espagnol"),
        WritingLanguage("pt", "Português", "Portugais"),
        WritingLanguage("de", "Deutsch", "Allemand"),
        WritingLanguage("it", "Italiano", "Italien"),
        WritingLanguage("nl", "Nederlands", "Néerlandais"),
        WritingLanguage("ms", "Bahasa Melayu", "Malais"),
        WritingLanguage("jv", "Basa Jawa", "Javanais"),
        WritingLanguage("su", "Basa Sunda", "Soundanais"),
        WritingLanguage("tl", "Tagalog", "Tagalog"),
        WritingLanguage("vi", "Tiếng Việt", "Vietnamien"),
        WritingLanguage("th", "ไทย", "Thaï"),
        WritingLanguage("zh", "中文", "Chinois"),
        WritingLanguage("ja", "日本語", "Japonais"),
        WritingLanguage("ko", "한국어", "Coréen"),
        WritingLanguage("hi", "हिन्दी", "Hindi"),
        WritingLanguage("bn", "বাংলা", "Bengali"),
        WritingLanguage("ur", "اردو", "Ourdou"),
        WritingLanguage("ta", "தமிழ்", "Tamoul"),
        WritingLanguage("te", "తెలుగు", "Télougou"),
        WritingLanguage("mr", "मराठी", "Marathi"),
        WritingLanguage("ar", "العربية", "Arabe"),
        WritingLanguage("he", "עברית", "Hébreu"),
        WritingLanguage("fa", "فارسی", "Persan"),
        WritingLanguage("tr", "Türkçe", "Turc"),
        WritingLanguage("ru", "Русский", "Russe"),
        WritingLanguage("uk", "Українська", "Ukrainien"),
        WritingLanguage("pl", "Polski", "Polonais"),
        WritingLanguage("cs", "Čeština", "Tchèque"),
        WritingLanguage("sk", "Slovenčina", "Slovaque"),
        WritingLanguage("sl", "Slovenščina", "Slovène"),
        WritingLanguage("hr", "Hrvatski", "Croate"),
        WritingLanguage("sr", "Српски", "Serbe"),
        WritingLanguage("bg", "Български", "Bulgare"),
        WritingLanguage("ro", "Română", "Roumain"),
        WritingLanguage("hu", "Magyar", "Hongrois"),
        WritingLanguage("el", "Ελληνικά", "Grec"),
        WritingLanguage("sv", "Svenska", "Suédois"),
        WritingLanguage("da", "Dansk", "Danois"),
        WritingLanguage("no", "Norsk", "Norvégien"),
        WritingLanguage("fi", "Suomi", "Finnois"),
        WritingLanguage("et", "Eesti", "Estonien"),
        WritingLanguage("lv", "Latviešu", "Letton"),
        WritingLanguage("lt", "Lietuvių", "Lituanien"),
        WritingLanguage("ca", "Català", "Catalan"),
        WritingLanguage("eu", "Euskara", "Basque"),
        WritingLanguage("gl", "Galego", "Galicien"),
        WritingLanguage("ga", "Gaeilge", "Irlandais"),
        WritingLanguage("cy", "Cymraeg", "Gallois"),
        WritingLanguage("sw", "Kiswahili", "Swahili"),
        WritingLanguage("yo", "Yorùbá", "Yoruba"),
        WritingLanguage("ha", "Hausa", "Haoussa"),
        WritingLanguage("am", "አማርኛ", "Amharique"),
    )

    fun byCode(code: String): WritingLanguage? = all.firstOrNull { it.code == code }
}
