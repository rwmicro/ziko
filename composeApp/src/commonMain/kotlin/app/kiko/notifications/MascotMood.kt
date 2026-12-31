package app.kiko.notifications

import app.kiko.i18n.AppLanguage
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

/** « 1 h 30 », « 45 min », « 1時間30分 ». */
fun remainingLabel(minutes: Int): String {
    val h = minutes / 60
    val min = minutes % 60
    val language = AppLanguage.current()
    if (language == AppLanguage.French && h > 0 && min > 0) return "$h h ${min.toString().padStart(2, '0')}"
    val (hours, mins) = when (language) {
        AppLanguage.Indonesian -> "$h jam" to "$min menit"
        AppLanguage.Japanese -> "${h}時間" to "${min}分"
        else -> "$h h" to "$min min"
    }
    return when {
        h == 0 -> mins
        min == 0 -> hours
        language == AppLanguage.Japanese -> hours + mins
        else -> "$hours $mins"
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
 * elles restent en Kotlin, dans chaque langue de l'app, au lieu de strings.xml.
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

// Premières versions, comme l'indonésien : à faire relire par des personnes dont c'est la langue maternelle.
private val EnglishMood = MoodWords(
    sulk = "I'm not sulking. Well, a little.",
    sulkAsked = { partner -> "$partner asked if you were OK." },
    hello = "A little “halo” to someone?",
    party = { days, who -> "$days days! You and $who are rock solid." },
    panic = { left -> "Only $left left!" },
    worried = { days -> "Your $days-day streak is starting to sweat." },
    asleep = { hour, who -> "It's $hour:00 for $who. Your message will be there in the morning." },
    helloNoon = "A quick “halo” while you're here?",
    happy = { who -> "$who wrote to you. No rush, you have all day." },
)

private val SpanishMood = MoodWords(
    sulk = "No estoy de mal humor. Bueno, un poquito.",
    sulkAsked = { partner -> "$partner preguntó si estabas bien." },
    hello = "¿Un pequeño «halo» para alguien?",
    party = { days, who -> "¡$days días! Lo tuyo con $who va en serio." },
    panic = { left -> "¡Solo queda $left!" },
    worried = { days -> "Tu racha de $days días empieza a sudar." },
    asleep = { hour, who -> "Para $who son las $hour:00. Tu mensaje le esperará al despertar." },
    helloNoon = "¿Un «halo» rápido, ya que estás?",
    happy = { who -> "$who te escribió. Tranquilidad, tienes todo el día." },
)

private val PortugueseMood = MoodWords(
    sulk = "Não estou de mal. Bom, só um pouquinho.",
    sulkAsked = { partner -> "$partner perguntou se estava tudo bem com você." },
    hello = "Que tal um “halo” para alguém?",
    party = { days, who -> "$days dias! Você e $who são firmes e fortes." },
    panic = { left -> "Só falta $left!" },
    worried = { days -> "Sua sequência de $days dias está começando a suar." },
    asleep = { hour, who -> "São $hour:00 para $who. Sua mensagem vai estar lá de manhã." },
    helloNoon = "Um “halo” rapidinho, já que está aqui?",
    happy = { who -> "$who escreveu para você. Sem pressa, você tem o dia todo." },
)

private val JapaneseMood = MoodWords(
    sulk = "すねてないよ。まあ、ちょっとだけ。",
    sulkAsked = { partner -> "${partner}さんが「元気かな」って聞いてたよ。" },
    hello = "誰かに「halo」って送ってみる?",
    party = { days, who -> "${days}日! ${who}さんとは最高のコンビだね。" },
    panic = { left -> "あと$left!" },
    worried = { days -> "${days}日の連続記録が冷や汗をかいてるよ。" },
    asleep = { hour, who -> "${who}さんのところは今${hour}時。メッセージは朝に読んでもらえるよ。" },
    helloNoon = "ついでに「halo」って送ってみる?",
    happy = { who -> "${who}さんからメッセージだよ。今日中で大丈夫。" },
)

private fun moodWords(): MoodWords = when (AppLanguage.current()) {
    AppLanguage.French -> FrenchMood
    AppLanguage.Indonesian -> IndonesianMood
    AppLanguage.English -> EnglishMood
    AppLanguage.Spanish -> SpanishMood
    AppLanguage.Portuguese -> PortugueseMood
    AppLanguage.Japanese -> JapaneseMood
}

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
