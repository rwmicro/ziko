package app.kiko

import app.kiko.i18n.setUiLanguage
import app.kiko.notifications.MascotMood
import app.kiko.notifications.MoodMoment
import app.kiko.notifications.WidgetStreak
import app.kiko.notifications.mascotMood
import app.kiko.notifications.remainingLabel
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class MascotMoodTest {
    /** Les textes attendus ici sont en français, quelle que soit la langue de la machine. */
    @BeforeTest
    fun inFrench() = setUiLanguage("fr")

    private val waiting = WidgetStreak("c1", "Ayu", days = 6, waitingForMe = true)

    @Test
    fun suitLaJournee() {
        assertEquals(MascotMood.Happy, mascotMood(waiting, MoodMoment(8, 0)).mood)
        assertEquals(MascotMood.Hello, mascotMood(waiting, MoodMoment(13, 0)).mood)
        assertEquals(MascotMood.Worried, mascotMood(waiting, MoodMoment(19, 0)).mood)
        assertEquals(MascotMood.Panic, mascotMood(waiting, MoodMoment(22, 30)).mood)
        assertEquals("Plus que 1 h 30 !", mascotMood(waiting, MoodMoment(22, 30)).text)
    }

    @Test
    fun feteQuandOnAEcrit() {
        assertEquals(MascotMood.Party, mascotMood(waiting.copy(waitingForMe = false), MoodMoment(22, 41)).mood)
    }

    @Test
    fun dortQuandIlFaitNuitChezLAutre() {
        assertEquals(MascotMood.Sleep, mascotMood(waiting, MoodMoment(14, 0, partnerHour = 2)).mood)
        // Le soir, la série passe avant le sommeil de l'autre.
        assertEquals(MascotMood.Worried, mascotMood(waiting, MoodMoment(19, 30, partnerHour = 2)).mood)
    }

    @Test
    fun boudeApresTroisJours() {
        assertEquals(MascotMood.Sulk, mascotMood(null, MoodMoment(19, 0, daysAway = 3)).mood)
        assertEquals(MascotMood.Hello, mascotMood(null, MoodMoment(19, 0)).mood)
    }

    @Test
    fun tempsRestant() {
        assertEquals("45 min", remainingLabel(45))
        assertEquals("2 h", remainingLabel(120))
        assertEquals("1 h 05", remainingLabel(65))
    }

    @Test
    fun clesPartageesAvecLeServeur() {
        assertEquals(MascotMood.Panic, MascotMood.of("panic"))
        assertEquals(null, MascotMood.of("inconnu"))
    }
}
