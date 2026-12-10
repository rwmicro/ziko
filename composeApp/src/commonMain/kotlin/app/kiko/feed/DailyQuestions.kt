@file:OptIn(ExperimentalTime::class)

package app.kiko.feed

import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * La question du jour, posée dans la langue qu'on apprend (maquette 24) : on y répond par une
 * publication. Une liste courte par langue, qui tourne avec le jour de l'année.
 */
internal object DailyQuestions {
    private val byLanguage =
        mapOf(
            "id" to
                listOf(
                    "Makanan apa yang mengingatkanmu pada masa kecil?",
                    "Apa rencanamu akhir pekan ini?",
                    "Lagu apa yang sedang sering kamu dengar?",
                    "Tempat mana yang paling ingin kamu kunjungi?",
                    "Apa yang membuatmu tersenyum hari ini?",
                    "Film apa yang terakhir kamu tonton?",
                    "Bagaimana cuaca di kotamu hari ini?",
                ),
            "fr" to
                listOf(
                    "Quel plat te rappelle ton enfance ?",
                    "Qu'est-ce que tu fais ce week-end ?",
                    "Quelle chanson écoutes-tu en boucle en ce moment ?",
                    "Quel endroit rêves-tu de visiter ?",
                    "Qu'est-ce qui t'a fait sourire aujourd'hui ?",
                    "Quel est le dernier film que tu as vu ?",
                    "Quel temps fait-il chez toi aujourd'hui ?",
                ),
            "es" to
                listOf(
                    "¿Qué plato te recuerda a tu infancia?",
                    "¿Qué vas a hacer este fin de semana?",
                    "¿Qué canción escuchas sin parar estos días?",
                    "¿Qué lugar sueñas con visitar?",
                    "¿Qué te hizo sonreír hoy?",
                    "¿Cuál es la última película que viste?",
                    "¿Qué tiempo hace hoy en tu ciudad?",
                ),
            "en" to
                listOf(
                    "What dish reminds you of your childhood?",
                    "What are you doing this weekend?",
                    "Which song do you keep listening to lately?",
                    "Which place do you dream of visiting?",
                    "What made you smile today?",
                    "What's the last film you watched?",
                    "What's the weather like where you live today?",
                ),
        )

    fun of(language: String): String? {
        val list = byLanguage[language] ?: return null
        val day = Clock.System.todayIn(TimeZone.currentSystemDefault()).dayOfYear
        return list[day % list.size]
    }
}
