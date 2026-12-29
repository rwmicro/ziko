package app.kiko

/**
 * Pages légales du site (dépôt ziko-website), aussi déclarées dans les fiches Google Play et App Store.
 * Le domaine doit servir ces pages avant la première version publiée.
 */
const val PRIVACY_POLICY_URL = "https://ziko.help/confidentialite/"

private const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.nirmata.ziko"

/** À remplir quand la fiche App Store existe : https://apps.apple.com/app/id… */
private const val APP_STORE_URL = ""

/** La page de l'app dans le magasin du téléphone, ou null s'il n'y en a pas (encore). */
fun storeUrl(): String? =
    when (platformKey()) {
        "android" -> PLAY_STORE_URL
        "ios" -> APP_STORE_URL.ifEmpty { null }
        else -> null
    }
