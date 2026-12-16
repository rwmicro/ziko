@file:OptIn(ExperimentalTime::class)
@file:Suppress("MatchingDeclarationName") // les petites pièces communes des écrans de salon

package app.kiko.salons

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.SalonFace
import app.kiko.data.SalonKind
import app.kiko.i18n.DateWords
import app.kiko.resources.Res
import app.kiko.resources.salon_kind_conversation
import app.kiko.resources.salon_kind_culture
import app.kiko.resources.salon_kind_lesson
import app.kiko.resources.salon_level_all
import app.kiko.resources.salon_on_air
import app.kiko.resources.salon_today_at
import app.kiko.resources.salon_tomorrow_at
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.avatarImage
import app.kiko.ui.components.rememberPhoto
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Les couleurs d'une sorte de salon : jaune pour les cours, vert la culture, abricot la conversation. */
internal data class KindLook(
    val face: Color,
    val edge: Color,
    val ink: Color,
    val emoji: String,
    val label: StringResource,
)

@Composable
internal fun SalonKind.look(): KindLook {
    val c = Kiko.colors
    return when (this) {
        SalonKind.Lesson -> KindLook(c.sunLight, c.sun, c.sunInk, "🎓", Res.string.salon_kind_lesson)
        SalonKind.Culture -> KindLook(c.okLight, c.ok, c.okInk, "🏮", Res.string.salon_kind_culture)
        SalonKind.Conversation ->
            KindLook(c.apricotLight, c.apricot, c.apricotDark, "☕", Res.string.salon_kind_conversation)
    }
}

/** « Cours · B1 », « Culture », en capitales de la couleur de la sorte. */
@Composable
internal fun KindLabel(kind: SalonKind, level: String?, modifier: Modifier = Modifier) {
    val look = kind.look()
    val text = listOfNotNull(stringResource(look.label), level).joinToString(" · ")
    Text(text.uppercase(), style = Kiko.type.label.copy(fontSize = 11.sp), color = look.ink, modifier = modifier)
}

/** La pastille rouge « Direct », avec son point qui clignote. */
@Composable
internal fun OnAirBadge(modifier: Modifier = Modifier, suffix: String? = null) {
    val c = Kiko.colors
    val blink by rememberInfiniteTransition(label = "onair").animateFloat(
        1f, 0.25f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "dot",
    )
    Row(
        modifier.background(c.primaryFill, RoundedCornerShape(7.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(6.dp).alpha(blink).background(Color.White, CircleShape))
        val text = stringResource(Res.string.salon_on_air) + (suffix?.let { " · $it" } ?: "")
        Text(text.uppercase(), style = Kiko.type.label.copy(fontSize = 10.sp), color = Color.White)
    }
}

/** Un avatar de salon : la photo si elle existe, sinon l'initiale. */
@Composable
internal fun SalonAvatar(name: String, path: String?, size: Dp, modifier: Modifier = Modifier) {
    val photo = rememberPhoto(path)
    KikoAvatar(name, modifier, size = size, image = avatarImage(photo))
}

/** Des visages qui se chevauchent, bordés de blanc. */
@Composable
internal fun FaceStack(faces: List<SalonFace>, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    Row(modifier) {
        faces.forEachIndexed { i, f ->
            SalonAvatar(
                f.name, f.avatarPath, size,
                Modifier.offset(x = -(size * 0.28f) * i).border(2.dp, c.surface, CircleShape),
            )
        }
    }
}

/** « Aujourd'hui 14:00 », « Demain 10:00 », « Jeu. 12 déc. 14:00 » : à l'heure de la personne. */
@Composable
internal fun startsLabel(at: Instant, now: Instant = Clock.System.now()): String {
    val zone = TimeZone.currentSystemDefault()
    val day = at.toLocalDateTime(zone)
    val today = now.toLocalDateTime(zone).date
    val time = "${day.hour.toString().padStart(2, '0')}:${day.minute.toString().padStart(2, '0')}"
    val words = DateWords.current()
    return when (day.date) {
        today -> stringResource(Res.string.salon_today_at, time)
        today.plusDay() -> stringResource(Res.string.salon_tomorrow_at, time)
        else -> "${words.shortDay(day.dayOfWeek)} ${day.day} ${words.shortMonth(day.month)} $time"
    }
}

private fun kotlinx.datetime.LocalDate.plusDay() =
    kotlinx.datetime.LocalDate.fromEpochDays(toEpochDays() + 1)

/** Le niveau conseillé, ou « tous niveaux ». */
@Composable
internal fun levelLabel(level: String?): String = level ?: stringResource(Res.string.salon_level_all)
