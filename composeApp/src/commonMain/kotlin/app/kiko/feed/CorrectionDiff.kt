package app.kiko.feed

/** Ce qu'un morceau de phrase est devenu dans une correction. */
internal enum class DiffKind { Same, Removed, Added }

internal data class DiffPart(val text: String, val kind: DiffKind)

/**
 * Une correction mot à mot : la phrase d'origine (morceaux gardés ou retirés) et la phrase
 * corrigée (morceaux gardés ou ajoutés). Les deux lignes partagent les mêmes morceaux gardés,
 * ce qui montre où la phrase change.
 */
internal data class CorrectionDiff(val original: List<DiffPart>, val corrected: List<DiffPart>)

// Un mot (lettres, chiffres, apostrophe, trait d'union), une suite d'espaces, ou un signe seul.
private val Tokens = Regex("[\\p{L}\\p{N}\\p{M}'’-]+|\\s+|[^\\p{L}\\p{N}\\p{M}\\s]")

// Au-delà, la table de la plus longue sous-suite commune coûterait trop pour un aperçu.
private const val MAX_CELLS = 40_000

/**
 * Compare [original] et [corrected] au niveau des mots (plus longue sous-suite commune).
 * Les espaces entre deux mots changés font partie du changement : « Je suis très » retiré
 * reste un seul passage barré, pas trois.
 */
internal fun correctionDiff(original: String, corrected: String): CorrectionDiff {
    val a = Tokens.findAll(original).map { it.value }.toList()
    val b = Tokens.findAll(corrected).map { it.value }.toList()
    if (a.size.toLong() * b.size > MAX_CELLS) {
        return CorrectionDiff(
            listOf(DiffPart(original, DiffKind.Removed)),
            listOf(DiffPart(corrected, DiffKind.Added)),
        )
    }
    val lcs = Array(a.size + 1) { IntArray(b.size + 1) }
    for (i in a.indices.reversed()) {
        for (j in b.indices.reversed()) {
            lcs[i][j] = if (a[i] == b[j]) lcs[i + 1][j + 1] + 1 else maxOf(lcs[i + 1][j], lcs[i][j + 1])
        }
    }
    val left = mutableListOf<Pair<String, Boolean>>()
    val right = mutableListOf<Pair<String, Boolean>>()
    var i = 0
    var j = 0
    while (i < a.size && j < b.size) {
        when {
            a[i] == b[j] -> {
                left += a[i++] to false
                right += b[j++] to false
            }
            lcs[i + 1][j] >= lcs[i][j + 1] -> left += a[i++] to true
            else -> right += b[j++] to true
        }
    }
    while (i < a.size) left += a[i++] to true
    while (j < b.size) right += b[j++] to true
    return CorrectionDiff(merge(left, DiffKind.Removed), merge(right, DiffKind.Added))
}

/** Colle les espaces pris entre deux changements, puis regroupe les morceaux voisins de même sorte. */
private fun merge(tokens: List<Pair<String, Boolean>>, changed: DiffKind): List<DiffPart> {
    val glued = tokens.mapIndexed { k, (text, isChanged) ->
        val between = text.isBlank() && k > 0 && k < tokens.lastIndex &&
            tokens[k - 1].second && tokens[k + 1].second
        text to (isChanged || between)
    }
    val parts = mutableListOf<DiffPart>()
    for ((text, isChanged) in glued) {
        val kind = if (isChanged) changed else DiffKind.Same
        val last = parts.lastOrNull()
        if (last != null && last.kind == kind) parts[parts.lastIndex] = last.copy(text = last.text + text)
        else parts += DiffPart(text, kind)
    }
    return parts
}
