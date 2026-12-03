package app.kiko.plus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.theme.Kiko
import kotlinx.datetime.LocalDateTime

/**
 * Les pop-ups crème des maquettes 11 à 13 : elles arrivent au moment où la limite se fait sentir,
 * jamais au lancement. Une mascotte, une phrase, un bouton soleil, et toujours une sortie.
 */
@Composable
private fun PlusSheet(
    mood: KikoMascotMood,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Kiko.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(c.paper, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .border(1.dp, c.hair, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KikoMascot(size = 96.dp, mood = mood)
        content()
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text,
        style = Kiko.type.title,
        color = Kiko.colors.ink,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SheetBody(text: String) {
    Text(
        text,
        style = Kiko.type.body,
        color = Kiko.colors.mid,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Petite pastille « PLUS » dorée, dans un titre ou devant une phrase. */
@Composable
internal fun PlusBadge(modifier: Modifier = Modifier) {
    Box(modifier.background(PlusColors.gold, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(
            "PLUS",
            style = Kiko.type.label.copy(fontWeight = FontWeight.Black, fontSize = 12.sp),
            color = PlusColors.ink,
        )
    }
}

/** « dans 9 h 19 » jusqu'à la prochaine fois qu'il sera [hour] heures. */
fun untilHour(
    now: LocalDateTime,
    hour: Int,
): String {
    val minutesNow = now.hour * 60 + now.minute
    var left = hour * 60 - minutesNow
    if (left <= 0) left += 24 * 60
    val h = left / 60
    val m = left % 60
    return if (h == 0) "$m min" else "$h h ${m.toString().padStart(2, '0')}"
}

/** Maquette 11 · Limite de saluts : la mascotte dort, les saluts reviennent demain à 8:00. */
@Composable
internal fun GreetingLimitSheet(
    nextIn: String,
    pendingRequests: Int,
    trialDays: Int,
    onTry: () -> Unit,
    onWait: () -> Unit,
) {
    PlusSheet(KikoMascotMood.Sleep) {
        SheetTitle("${PlusLimits.FreeGreetingsPerDay} saluts aujourd'hui, bravo !")
        SheetBody(
            "Tes saluts reviennent demain à ${PlusLimits.GreetingsResetHour}:00. " +
                "Avec Plus, salue autant de monde que tu veux.",
        )
        Box(
            Modifier.background(Kiko.colors.tint, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text("Prochain salut dans $nextIn", style = Kiko.type.captionStrong, color = Kiko.colors.mid)
        }
        KikoButton(
            "Essayer Plus $trialDays jours",
            onTry,
            Modifier.fillMaxWidth().padding(top = 6.dp),
            style = KikoButtonStyle.Sun,
        )
        KikoLinkButton("Attendre demain", onWait)
        if (pendingRequests > 0) {
            val s = if (pendingRequests > 1) "tes $pendingRequests demandes" else "ta demande"
            Text(
                "Répondre à $s ne compte pas dans la limite.",
                style = Kiko.type.micro,
                color = Kiko.colors.soft,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Maquette 12 · Série en danger, le soir : écrire, ou utiliser un gel. */
@Composable
internal fun StreakDangerSheet(
    partner: String,
    days: Int,
    clock: String,
    freezesLeft: Int,
    plus: Boolean,
    onWrite: () -> Unit,
    onFreeze: () -> Unit,
    busy: Boolean = false,
    error: String? = null,
) {
    PlusSheet(KikoMascotMood.Worried) {
        SheetTitle("Ta série avec $partner est en danger")
        SheetBody("Il est $clock. Écris-lui avant minuit pour garder vos $days jours.")
        KikoButton("Écrire à $partner", onWrite, Modifier.fillMaxWidth().padding(top = 6.dp))
        KikoButton(
            if (busy) "Un instant…" else "❄️ Utiliser un gel · $freezesLeft restant${if (freezesLeft > 1) "s" else ""}",
            onFreeze,
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
            enabled = freezesLeft > 0 && !busy,
        )
        if (error != null) SheetError(error)
        if (!plus) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Avec", style = Kiko.type.micro, color = Kiko.colors.soft)
                PlusBadge()
                Text(
                    ": ${PlusLimits.PlusStreakFreezesPerMonth} gels par mois",
                    style = Kiko.type.micro,
                    color = Kiko.colors.soft,
                )
            }
        }
    }
}

@Composable
private fun SheetError(text: String) {
    Text(text, style = Kiko.type.caption, color = Kiko.colors.error, textAlign = TextAlign.Center)
}

/** Quand on arrive : dans une, deux ou trois semaines, un mois, ou déjà sur place. */
internal enum class TravelWhen(
    val label: String,
    val days: Int,
) {
    OneWeek("dans 1 semaine", 7),
    TwoWeeks("dans 2 semaines", 14),
    ThreeWeeks("dans 3 semaines", 21),
    OneMonth("dans 1 mois", 30),
    Now("déjà sur place", 0),
}

/** Maquette 13 · Mode voyage : ton profil s'affiche dans la ville où tu pars. */
@Composable
internal fun TravelModeSheet(
    destination: String,
    onDestination: (String) -> Unit,
    arrival: TravelWhen,
    onArrival: (TravelWhen) -> Unit,
    partners: Int?,
    plus: Boolean,
    active: Boolean,
    busy: Boolean,
    error: String?,
    onUnlock: () -> Unit,
    onStop: () -> Unit,
    onLater: () -> Unit,
) {
    val city = destination.trim()
    PlusSheet(KikoMascotMood.Hello) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tu pars bientôt ?", style = Kiko.type.title, color = Kiko.colors.ink)
            PlusBadge()
        }
        KikoTextField(
            destination,
            { onDestination(it.take(TRAVEL_CITY_MAX)) },
            Modifier.fillMaxWidth(),
            label = "Destination",
            placeholder = "Jakarta, Bali, Yogyakarta…",
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Arrivée", style = Kiko.type.captionStrong, color = Kiko.colors.mid)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TravelWhen.entries.forEach { w ->
                    KikoChip(w.label, selected = w == arrival, onClick = { onArrival(w) })
                }
            }
        }
        if (city.isNotEmpty() && partners != null) {
            val s = if (partners > 1) "s" else ""
            Text("$partners partenaire$s à $city", style = Kiko.type.bodyStrong, color = Kiko.colors.ok)
        }
        KikoButton(
            when {
                busy -> "Un instant…"
                !plus -> "Débloquer le mode voyage"
                active -> "Mettre à jour"
                else -> "Activer le mode voyage"
            },
            onUnlock,
            Modifier.fillMaxWidth().padding(top = 6.dp),
            style = KikoButtonStyle.Sun,
            enabled = city.isNotEmpty() && !busy,
        )
        if (error != null) SheetError(error)
        if (active) KikoLinkButton("Couper le mode voyage", onStop) else KikoLinkButton("Plus tard", onLater)
        Text(
            "Ton profil s'affiche à ${city.ifEmpty { "destination" }} 7 jours avant ton arrivée.",
            style = Kiko.type.micro,
            color = Kiko.colors.soft,
            textAlign = TextAlign.Center,
        )
    }
}

private const val TRAVEL_CITY_MAX = 80
