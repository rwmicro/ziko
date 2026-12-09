package app.kiko.notifications

import app.kiko.i18n.uiLanguage
import app.kiko.ui.components.KikoMascotMood

/**
 * L'humeur de la mascotte (maquette « Une mascotte qui a des humeurs ») : détendue le matin,
 * coucou à midi, inquiète le soir, en panique à 22 h 30, en fête quand tu as écrit,
 * en train de dormir quand il fait nuit chez l'autre, boudeuse quand tu disparais.
 *
 * [key] est le nom envoyé par le serveur dans `mood` (supabase/functions/_shared/copy.ts)
 * et lu par les widgets iOS (KikoShared.swift, `KikoMood`). Les trois doivent rester d'accord.
 */
enum class MascotMood(
    val key: String,
    val face: KikoMascotMood,
) {
    Hello("hello", KikoMascotMood.Hello),
    Happy("happy", KikoMascotMood.Smile),
    Worried("worried", KikoMascotMood.Worried),
    Panic("panic", KikoMascotMood.Panic),
    Party("party", KikoMascotMood.Yay),
    Sad("sad", KikoMascotMood.Sad),
    Sulk("sulk", KikoMascotMood.Sulk),
    Sleep("sleep", KikoMascotMood.Sleep),
    ;

    companion object {
        fun of(key: String?): MascotMood? = entries.firstOrNull { it.key == key }
    }
}

/** Ce qu'il faut savoir pour choisir une humeur, à un instant donné. */
data class MoodMoment(
    /** Heure et minute chez la personne. */
    val hour: Int,
    val minute: Int,
    /** Heure chez le partenaire de la série, s'il est connu. */
    val partnerHour: Int? = null,
    /** Jours sans ouvrir l'app (0 aujourd'hui). */
    val daysAway: Int = 0,
)

/** Une humeur et sa phrase, dans la voix de la mascotte : courte, taquine, jamais méchante. */
data class MoodLine(
    val mood: MascotMood,
    val text: String,
)

/** Minutes avant minuit chez la personne. */
fun minutesToMidnight(m: MoodMoment): Int = (24 * 60) - (m.hour * 60 + m.minute)

/** « 1 h 30 », « 45 min ». */
fun remainingLabel(minutes: Int): String {
    val h = minutes / 60
    val min = minutes % 60
    val id = uiLanguage() == "id"
    return when {
        h == 0 -> if (id) "$min menit" else "$min min"
        min == 0 -> if (id) "$h jam" else "$h h"
        else -> if (id) "$h jam $min menit" else "$h h ${min.toString().padStart(2, '0')}"
    }
}

private const val SULK_AFTER_DAYS = 3
private const val PANIC_FROM = 22 * 60 + 30
private const val WORRIED_FROM = 19 * 60
private const val NOON_FROM = 12 * 60

/** La nuit chez l'autre : de 23 h à 7 h. */
private fun asleep(hour: Int?): Boolean = hour != null && (hour >= 23 || hour < 7)

/**
 * Les phrases de la mascotte. Elles sont aussi lues par les widgets Android (hors Compose) :
 * elles restent en Kotlin, en français et en indonésien, au lieu de strings.xml.
 * Les mêmes phrases existent côté iPhone dans iosApp/Shared/KikoShared.swift.
 */
@Suppress("LongParameterList")
private class MoodWords(
    val sulk: String,
    val sulkAsked: (String) -> String,
    val hello: String,
    val party: (Int, String) -> String,
    val panic: (String) -> String,
    val worried: (Int) -> String,
    val asleep: (Int?, String) -> String,
    val helloNoon: String,
    val happy: (String) -> String,
)

private val FrenchMood = MoodWords(
    sulk = "Je ne boude pas. Enfin, un peu.",
    sulkAsked = { partner -> "$partner a demandé si tu allais bien." },
    hello = "Un petit « halo » à quelqu'un ?",
    party = { days, who -> "$days jours ! $who et toi, c'est du solide." },
    panic = { left -> "Plus que $left !" },
    worried = { days -> "Ta série de $days jours commence à transpirer." },
    asleep = { hour, who -> "Il est $hour h chez $who. Ton message l'attendra à son réveil." },
    helloNoon = "Un petit « halo » en passant ?",
    happy = { who -> "$who t'a écrit. Tranquille, tu as la journée." },
)

// Brouillon de traduction : à faire relire par une personne de langue maternelle indonésienne.
private val IndonesianMood = MoodWords(
    sulk = "Aku nggak ngambek. Yah, sedikit sih.",
    sulkAsked = { partner -> "$partner menanyakan kabarmu." },
    hello = "Kirim « bonjour » ke seseorang, yuk?",
    party = { days, who -> "$days hari! Kamu dan $who memang kompak." },
    panic = { left -> "Tinggal $left lagi!" },
    worried = { days -> "Runtunan $days harimu mulai berkeringat." },
    asleep = { hour, who -> "Di tempat $who sekarang pukul $hour. Pesanmu akan menunggunya bangun." },
    helloNoon = "Sempatkan kirim « bonjour », yuk?",
    happy = { who -> "$who menulis untukmu. Santai, masih ada seharian." },
)

private fun moodWords(): MoodWords = if (uiLanguage() == "id") IndonesianMood else FrenchMood

private fun sulk(partner: String?): MoodLine {
    val w = moodWords()
    return MoodLine(MascotMood.Sulk, if (partner != null) "${w.sulk} ${w.sulkAsked(partner)}" else w.sulk)
}

/**
 * L'humeur du petit widget et de la tête des notifications, pour la série la plus longue.
 * Sans série : la mascotte fait coucou, ou boude après trois jours d'absence.
 * Quand tu as écrit en dernier, la série tient pour aujourd'hui : la mascotte fait la fête.
 */
fun mascotMood(
    streak: WidgetStreak?,
    at: MoodMoment,
): MoodLine {
    val clock = at.hour * 60 + at.minute
    val who = streak?.partnerName.orEmpty()
    val w = moodWords()
    return when {
        at.daysAway >= SULK_AFTER_DAYS -> sulk(streak?.partnerName)
        streak == null -> MoodLine(MascotMood.Hello, w.hello)
        !streak.waitingForMe -> MoodLine(MascotMood.Party, w.party(streak.days, who))
        clock >= PANIC_FROM -> MoodLine(MascotMood.Panic, w.panic(remainingLabel(minutesToMidnight(at))))
        clock >= WORRIED_FROM -> MoodLine(MascotMood.Worried, w.worried(streak.days))
        asleep(at.partnerHour) -> MoodLine(MascotMood.Sleep, w.asleep(at.partnerHour, who))
        clock >= NOON_FROM -> MoodLine(MascotMood.Hello, w.helloNoon)
        else -> MoodLine(MascotMood.Happy, w.happy(who))
    }
}
