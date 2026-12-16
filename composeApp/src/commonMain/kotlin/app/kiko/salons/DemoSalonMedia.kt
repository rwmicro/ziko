package app.kiko.salons

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Le son de la démo, sans LiveKit : les personnes sur scène parlent chacune leur tour,
 * leurs phrases s'écrivent mot à mot en sous-titres, et la salle applaudit de temps en temps.
 * [DemoSalonService.access][app.kiko.data.DemoSalonService.access] passe la langue dans l'adresse
 * (demo://id) et les personnes sur scène dans le jeton.
 */
class DemoSalonMedia : SalonMedia {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    override fun connect(url: String, token: String, listener: SalonMediaListener) {
        job?.cancel()
        val language = url.substringAfter("demo://")
        val stage = token.split(',').filter { it.isNotBlank() && it != "demo-me" }
        job = scope.launch {
            delay(300.milliseconds)
            listener.onConnected()
            launch { applause(listener) }
            var turn = 0
            while (true) {
                val lines = if (language == "id") IndonesianLines else FrenchLines
                val speaker = stage.getOrNull(turn % stage.size.coerceAtLeast(1)) ?: return@launch
                speak(listener, "demo-${turn}", speaker, lines[turn % lines.size])
                listener.onSpeaking(emptySet())
                delay(1200.milliseconds)
                turn++
            }
        }
    }

    private suspend fun speak(listener: SalonMediaListener, segment: String, speaker: String, line: String) {
        listener.onSpeaking(setOf(speaker))
        val words = line.split(' ')
        for (n in 1..words.size) {
            delay(WordEvery)
            listener.onCaption(SalonCaption(segment, speaker, words.take(n).joinToString(" "), final = n == words.size))
        }
        delay(600.milliseconds)
    }

    private suspend fun applause(listener: SalonMediaListener) {
        var n = 0
        while (true) {
            delay(7.seconds)
            listener.onReaction(if (n++ % 3 == 2) "😂" else "👏")
        }
    }

    override fun setMicOn(on: Boolean) = Unit

    override fun sendReaction(emoji: String) = Unit

    override fun disconnect() {
        job?.cancel()
        job = null
    }

    private companion object {
        val WordEvery = 260.milliseconds
        val IndonesianLines = listOf(
            "Kalau di Jakarta, orang bilang gue, bukan aku.",
            "Coba ulangi: gue lagi belajar bahasa Indonesia.",
            "Santai aja, nggak usah takut salah!",
            "Lo udah pernah ke Jakarta belum?",
            "Hari Minggu gue mager banget, cuma rebahan.",
        )
        val FrenchLines = listOf(
            "Chez nous, la fête dure quinze jours.",
            "On offre des enveloppes rouges aux enfants.",
            "Le soir, toute la famille mange ensemble.",
            "Vous avez déjà vu une danse du lion ?",
        )
    }
}
