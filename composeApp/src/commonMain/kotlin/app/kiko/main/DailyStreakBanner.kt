package app.kiko.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.data.DailyStreak
import app.kiko.device.LocalReducedMotion
import app.kiko.resources.Res
import app.kiko.resources.common_close
import app.kiko.resources.daily_streak_claim
import app.kiko.resources.daily_streak_days
import app.kiko.resources.daily_streak_gift
import app.kiko.resources.daily_streak_open
import app.kiko.resources.daily_streak_restart_body
import app.kiko.resources.daily_streak_restart_title
import app.kiko.resources.daily_streak_reward_body
import app.kiko.resources.daily_streak_reward_title
import app.kiko.resources.daily_streak_saved_title
import app.kiko.resources.daily_streak_to_gift
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.theme.Kiko
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * La bannière de la première ouverture du jour : elle descend en haut de l'écran, montre la flamme
 * et la semaine, puis remonte seule. Le 7ᵉ jour, elle attend « Récupérer ». Un toucher ouvre « Ma série »,
 * un glissement vers le haut la ferme.
 */
@Composable
internal fun BoxScope.DailyStreakBanner(
    streak: DailyStreak?,
    visible: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
) {
    // Garde la dernière série pour que la bannière reste dessinée pendant qu'elle remonte.
    var last by remember { mutableStateOf(streak) }
    if (streak != null) last = streak
    LaunchedEffect(visible, streak) {
        if (visible && streak != null && !streak.rewarded) {
            delay(BANNER_MS.milliseconds)
            onDismiss()
        }
    }
    val still = LocalReducedMotion.current
    AnimatedVisibility(
        visible = visible && last != null,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .widthIn(max = 480.dp),
        enter = if (still) fadeIn() else slideInVertically { -it } + fadeIn(),
        exit = if (still) fadeOut() else slideOutVertically { -it } + fadeOut(),
    ) {
        last?.let { BannerCard(it, onDismiss, onOpen) }
    }
}

@Composable
private fun BannerCard(streak: DailyStreak, onDismiss: () -> Unit, onOpen: () -> Unit) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(22.dp)
    val swipe = rememberDraggableState { delta -> if (delta < -SWIPE_PX) onDismiss() }
    val openLabel = stringResource(Res.string.daily_streak_open)
    Column(
        Modifier
            .fillMaxWidth()
            .background(c.surface, shape)
            .border(2.dp, if (streak.rewarded) c.sun else c.hair, shape)
            .draggable(swipe, Orientation.Vertical)
            .clickable(role = Role.Button, onClickLabel = openLabel, onClick = onOpen)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (streak.rewarded) GiftBadge() else FlameBadge(streak.days, dim = streak.restarted)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(bannerTitle(streak), style = Kiko.type.bodyStrong, color = c.ink)
                Text(bannerDetail(streak), style = Kiko.type.caption, color = c.mid)
            }
            if (streak.rewarded) {
                // La bannière du cadeau ne remonte pas seule : on doit pouvoir la fermer sans la prendre.
                Icon(
                    KikoIcons.Close,
                    contentDescription = stringResource(Res.string.common_close),
                    tint = c.soft,
                    modifier = Modifier
                        .align(Alignment.Top)
                        .size(32.dp)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .padding(8.dp),
                )
            }
        }
        if (streak.rewarded) {
            // Le titre dit déjà « 14 jours » : pas de frise ici, seulement l'action, en couleur principale.
            KikoButton(
                stringResource(Res.string.daily_streak_claim),
                onDismiss,
                Modifier.fillMaxWidth(),
                size = KikoButtonSize.Small,
                keepCase = true,
            )
        } else {
            WeekStrip(streak)
        }
    }
}

@Composable
private fun bannerTitle(s: DailyStreak): String = when {
    s.rewarded -> pluralStringResource(Res.plurals.daily_streak_reward_title, s.days, s.days)
    s.savedByFreeze -> stringResource(Res.string.daily_streak_saved_title)
    s.restarted -> stringResource(Res.string.daily_streak_restart_title)
    else -> pluralStringResource(Res.plurals.daily_streak_days, s.days, s.days)
}

@Composable
private fun bannerDetail(s: DailyStreak): String {
    val toGift = DailyStreak.WEEK - s.weekDay
    return when {
        s.rewarded -> stringResource(Res.string.daily_streak_reward_body)
        s.savedByFreeze -> pluralStringResource(Res.plurals.daily_streak_days, s.days, s.days)
        s.restarted -> pluralStringResource(Res.plurals.daily_streak_restart_body, s.best, s.best)
        else -> pluralStringResource(Res.plurals.daily_streak_to_gift, toGift, toGift)
    }
}

/**
 * Les sept cases de la semaine en cours, numérotées comme la série (8, 9, 10…) : cochées, celle
 * d'aujourd'hui en rouge, les suivantes en attente, et le cadeau au bout.
 */
@Composable
internal fun WeekStrip(streak: DailyStreak) {
    val c = Kiko.colors
    val start = streak.days - streak.weekDay + 1
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (i in 0 until DailyStreak.WEEK) {
            val day = i + 1
            val gift = day == DailyStreak.WEEK
            val (bg, fg) = when {
                day < streak.weekDay -> c.apricot to c.onSun
                day == streak.weekDay -> c.primaryFill to c.onPrimary
                gift -> c.sunLight to c.sunInk
                else -> c.tint to c.soft
            }
            Box(
                Modifier.weight(1f).height(26.dp).background(bg, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    day < streak.weekDay ->
                        Icon(KikoIcons.Check, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
                    gift && day > streak.weekDay -> Snowflake(fg, 13.dp, stringResource(Res.string.daily_streak_gift))
                    else -> Text((start + i).toString(), style = Kiko.type.micro, color = fg)
                }
            }
        }
    }
}

@Composable
internal fun FlameBadge(days: Int, size: Dp = 46.dp, dim: Boolean = false, showCount: Boolean = true) {
    val c = Kiko.colors
    Box(Modifier.size(size)) {
        Box(
            Modifier.size(size).background(if (dim) c.tint else c.apricotLight, RoundedCornerShape(size * 0.3f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(KikoIcons.Flame, contentDescription = null, tint = c.apricot, modifier = Modifier.size(size * 0.55f))
        }
        if (showCount) {
            Text(
                days.toString(),
                style = Kiko.type.micro,
                color = c.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(c.primaryFill, RoundedCornerShape(8.dp))
                    .border(2.dp, c.surface, RoundedCornerShape(8.dp))
                    .padding(horizontal = 5.dp),
            )
        }
    }
}

@Composable
private fun GiftBadge() {
    val c = Kiko.colors
    Box(
        // Couleurs de glace : le cadeau est un gel, pas une étoile.
        Modifier.size(50.dp).background(FreezeLight, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Snowflake(FreezeInk, 26.dp)
    }
}

/** Un flocon dessiné (les émojis ne s'affichent pas partout) : trois traits croisés. */
@Composable
internal fun Snowflake(color: Color, size: Dp, description: String? = null) {
    Canvas(
        Modifier.size(size).then(
            if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
        ),
    ) {
        val r = this.size.minDimension / 2 * SNOW_REACH
        repeat(SNOW_SPOKES) { i ->
            val a = i * PI / SNOW_SPOKES
            val d = Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat())
            drawLine(color, center + d, center - d, strokeWidth = r * SNOW_STROKE, cap = StrokeCap.Round)
        }
    }
}

internal val FreezeLight = Color(0xFFE6F3FB)
internal val FreezeInk = Color(0xFF1F5A7A)
private const val BANNER_MS = 3500
private const val SWIPE_PX = 8f
private const val SNOW_SPOKES = 3
private const val SNOW_REACH = 0.9f
private const val SNOW_STROKE = 0.2f
