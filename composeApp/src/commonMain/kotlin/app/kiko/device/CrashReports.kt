package app.kiko.device

import app.kiko.notifications.LocalStore

/** Ce que la personne a décidé pour les rapports de plantage. */
enum class CrashConsent { Ask, Always, Never }

/**
 * Le dernier plantage, gardé sur le téléphone jusqu'à la prochaine ouverture. Rien ne part sans
 * accord. Le rapport contient les types d'erreur et les lignes de code, jamais le message de
 * l'erreur : il peut citer un texte privé.
 */
object CrashReports {
    const val PENDING_KEY = "crash_pending"
    private const val CONSENT_KEY = "crash_consent"

    var consent: CrashConsent
        get() = when (LocalStore.get(CONSENT_KEY)) {
            "always" -> CrashConsent.Always
            "never" -> CrashConsent.Never
            else -> CrashConsent.Ask
        }
        set(value) = LocalStore.set(
            CONSENT_KEY,
            when (value) {
                CrashConsent.Always -> "always"
                CrashConsent.Never -> "never"
                CrashConsent.Ask -> null
            },
        )

    fun pending(): CrashReport? = LocalStore.get(PENDING_KEY)?.let(CrashReport::parse)

    fun forget() = LocalStore.set(PENDING_KEY, null)
}

/** [version] : celle qui a planté ; l'app a pu être mise à jour depuis. */
data class CrashReport(val version: String, val stack: String) {
    /** Une ligne pour la version, puis le reste : ce que garde le téléphone. */
    fun format(): String = "$version\n$stack"

    companion object {
        fun parse(saved: String): CrashReport? =
            CrashReport(saved.substringBefore('\n'), saved.substringAfter('\n', "")).takeIf { it.stack.isNotBlank() }
    }
}

/**
 * Une erreur et ses causes, sans aucun message ; [frames] donne les lignes de code d'une erreur et
 * [name] son type (complet sur Android : l'outil « retrace » en a besoin pour défaire R8).
 */
fun crashText(
    error: Throwable,
    name: (Throwable) -> String? = { it::class.simpleName },
    frames: (Throwable) -> List<String>,
): String = buildString {
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth < MAX_CAUSES) {
        if (depth > 0) append("Caused by: ")
        appendLine(name(current) ?: "Erreur")
        frames(current).take(MAX_FRAMES).forEach { appendLine("  " + it.replace(Address, "").trim()) }
        current = current.cause?.takeIf { it !== current }
        depth++
    }
}.trim().take(MAX_LENGTH)

/** Une adresse mémoire change à chaque lancement : deux plantages identiques auraient l'air différents. */
private val Address = Regex("0x[0-9a-fA-F]+")

private const val MAX_CAUSES = 4
private const val MAX_FRAMES = 40
private const val MAX_LENGTH = 6000
