package app.kiko

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import app.kiko.ui.theme.AvatarTints
import app.kiko.ui.theme.DarkPalette
import app.kiko.ui.theme.KikoPalette
import app.kiko.ui.theme.LightPalette
import app.kiko.ui.theme.contrastRatio
import app.kiko.ui.theme.initialOn
import kotlin.test.Test
import kotlin.test.assertTrue

/** Le petit texte doit rester lisible dans les deux thèmes : au moins 4,5:1 (WCAG AA). */
class ContrastTest {
    private fun pairs(p: KikoPalette): Map<String, Pair<Color, Color>> =
        buildMap {
            val backs = mapOf("paper" to p.paper, "tint" to p.tint, "surface" to p.surface)
            val texts =
                mapOf(
                    "ink" to p.ink,
                    "mid" to p.mid,
                    "soft" to p.soft,
                    "primary" to p.primary,
                    "primaryDark" to p.primaryDark,
                    "apricotDark" to p.apricotDark,
                    "ok" to p.ok,
                    "okInk" to p.okInk,
                    "error" to p.error,
                )
            texts.forEach { (t, fg) -> backs.forEach { (b, bg) -> put("$t sur $b", fg to bg) } }
            put("mid sur primaryLight", p.mid to p.primaryLight)
            put("primaryDark sur primaryLight", p.primaryDark to p.primaryLight)
            put("apricotDark sur apricotLight", p.apricotDark to p.apricotLight)
            put("sunInk sur sunLight", p.sunInk to p.sunLight)
            put("ink sur sunLight", p.ink to p.sunLight)
            put("mid sur sunLight", p.mid to p.sunLight)
            put("ink sur okLight", p.ink to p.okLight)
            put("ok sur okLight", p.ok to p.okLight)
            put("okInk sur okLight", p.okInk to p.okLight)
            put("onPrimary sur primaryFill", p.onPrimary to p.primaryFill)
            val sentTime = p.onPrimary.copy(alpha = 0.92f).compositeOver(p.primaryFill)
            put("heure d'une bulle envoyée", sentTime to p.primaryFill)
            put("onSun sur sun", p.onSun to p.sun)
            put("onSun sur apricot", p.onSun to p.apricot)
            put("onOk sur ok", p.onOk to p.ok)
            put("onError sur error", p.onError to p.error)
        }

    private fun check(p: KikoPalette) {
        val weak = pairs(p).mapValues { (_, c) -> contrastRatio(c.first, c.second) }.filterValues { it < MIN }
        assertTrue(weak.isEmpty(), "Contraste insuffisant : $weak")
    }

    @Test
    fun lightTheme() = check(LightPalette)

    @Test
    fun darkTheme() = check(DarkPalette)

    @Test
    fun avatarInitials() {
        val weak = AvatarTints.filter { contrastRatio(initialOn(it), it) < MIN }
        assertTrue(weak.isEmpty(), "Initiale illisible sur : $weak")
    }

    private companion object {
        const val MIN = 4.5f
    }
}
