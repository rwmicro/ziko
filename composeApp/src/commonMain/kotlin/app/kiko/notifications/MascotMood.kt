package app.kiko.notifications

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
    return when {
        h == 0 -> "$min min"
        min == 0 -> "$h h"
        else -> "$h h ${min.toString().padStart(2, '0')}"
    }
}

private const val SULK_AFTER_DAYS = 3
private const val PANIC_FROM = 22 * 60 + 30
private const val WORRIED_FROM = 19 * 60
private const val NOON_FROM = 12 * 60

/** La nuit chez l'autre : de 23 h à 7 h. */
private fun asleep(hour: Int?): Boolean = hour != null && (hour >= 23 || hour < 7)

private fun sulk(partner: String?): MoodLine {
    val text = "Je ne boude pas. Enfin, un peu."
    return MoodLine(MascotMood.Sulk, if (partner != null) "$text $partner a demandé si tu allais bien." else text)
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
    return when {
        at.daysAway >= SULK_AFTER_DAYS -> sulk(streak?.partnerName)
        streak == null -> MoodLine(MascotMood.Hello, "Un petit « halo » à quelqu'un ?")
        !streak.waitingForMe -> MoodLine(MascotMood.Party, "${streak.days} jours ! $who et toi, c'est du solide.")
        clock >= PANIC_FROM -> MoodLine(MascotMood.Panic, "Plus que ${remainingLabel(minutesToMidnight(at))} !")
        clock >= WORRIED_FROM -> MoodLine(MascotMood.Worried, "Ta série de ${streak.days} jours commence à transpirer.")
        asleep(
            at.partnerHour,
        ) -> MoodLine(MascotMood.Sleep, "Il est ${at.partnerHour} h chez $who. Ton message l'attendra à son réveil.")
        clock >= NOON_FROM -> MoodLine(MascotMood.Hello, "Un petit « halo » en passant ?")
        else -> MoodLine(MascotMood.Happy, "$who t'a écrit. Tranquille, tu as la journée.")
    }
}
