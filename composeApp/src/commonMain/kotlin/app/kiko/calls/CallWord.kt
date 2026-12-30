package app.kiko.calls

/** Un mot gardé pendant l'appel ; [language] null : la langue apprise du profil. */
data class CallWord(
    val term: String,
    val partnerName: String,
    val language: String? = null,
    val meaning: String? = null,
)
