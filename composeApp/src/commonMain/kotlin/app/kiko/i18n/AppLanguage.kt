package app.kiko.i18n

/**
 * Une langue dans laquelle l'app est traduite. Pour en ajouter une : un dossier `values-xx` (composeApp et androidApp),
 * un `xx.lproj` (iosApp), ses mots dans DateWords.kt et MascotMood.kt, ses noms (tools/i18n/names.mjs),
 * et les textes des notifications (supabase/functions/_shared).
 */
enum class AppLanguage(
    /** Le code enregistré dans `profiles.ui_language`. */
    val code: String,
    /** Le pays dont on montre le drapeau. */
    val flag: String,
    /** Son nom dans cette langue : on doit pouvoir la retrouver même si l'app est dans une langue qu'on ne lit pas. */
    val nativeName: String,
) {
    French("fr", "FR", "Français"),
    Indonesian("id", "ID", "Bahasa Indonesia"),
    English("en", "GB", "English"),
    Spanish("es", "ES", "Español"),
    Portuguese("pt", "BR", "Português (Brasil)"),
    Japanese("ja", "JP", "日本語"),
    ;

    companion object {
        /** Celle des appareils réglés dans une langue que l'app n'a pas (strings.xml de `values`). */
        val Default = English

        /** « pt-BR » → [Portuguese], « in » (ancien code Android) → [Indonesian] ; null si l'app ne l'a pas. */
        fun of(tag: String?): AppLanguage? {
            val code = tag?.substringBefore('-')?.substringBefore('_')?.lowercase()
            return if (code == "in") Indonesian else entries.firstOrNull { it.code == code }
        }

        /** La langue affichée en ce moment. */
        fun current(): AppLanguage = of(uiLanguage()) ?: Default
    }
}

private const val TENTHS = 10

/** Une note avec une décimale : « 4,8 », ou « 4.8 » en anglais et en japonais. */
fun decimalLabel(value: Double): String {
    val tenths = (value * TENTHS).toInt()
    val point = AppLanguage.current() in setOf(AppLanguage.English, AppLanguage.Japanese)
    return "${tenths / TENTHS}${if (point) '.' else ','}${tenths % TENTHS}"
}
