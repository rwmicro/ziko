package app.kiko.data

/** « Prénom#1234 » : le prénom et le numéro à quatre chiffres qui désignent une seule personne. */
data class PartnerHandle(val name: String, val tag: Int) {
    override fun toString(): String = formatHandle(name, tag)
}

/** Le numéro s'écrit toujours sur quatre chiffres : Putri#0042. */
fun formatHandle(name: String, tag: Int): String = "${name.trim()}#${tag.toString().padStart(4, '0')}"

private val HandlePattern = Regex("""^\s*@?([^#@]{1,40}?)\s*#\s*(\d{1,4})\s*$""")

/** Une recherche qui ressemble à « Putri#1234 » (ou « @Putri#1234 ») ; null sinon. */
fun parseHandle(query: String): PartnerHandle? {
    val m = HandlePattern.matchEntire(query) ?: return null
    val name = m.groupValues[1].trim()
    val tag = m.groupValues[2].toInt()
    return if (name.isEmpty() || tag !in 1..9999) null else PartnerHandle(name, tag)
}
