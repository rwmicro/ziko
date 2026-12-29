package app.kiko

/** Nom et version du système, implémenté par chaque plateforme. */
expect fun platformName(): String

/** Le nom de la plateforme pour le serveur : « android », « ios » (iPad compris) ou « web ». */
fun platformKey(): String {
    val name = platformName()
    return when {
        name.startsWith("Android") -> "android"
        name.startsWith("iOS") || name.startsWith("iPadOS") -> "ios"
        else -> "web"
    }
}
