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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.DailyStreak
import app.kiko.device.LocalReducedMotion
import app.kiko.resources.Res
import app.kiko.resources.common_close
import app.kiko.resources.daily_streak_days
import app.kiko.resources.daily_streak_full
import app.kiko.resources.daily_streak_gift
import app.kiko.resources.daily_streak_next
import app.kiko.resources.daily_streak_open
import app.kiko.resources.daily_streak_restart_body
import app.kiko.resources.daily_streak_restart_title
import app.kiko.resources.daily_streak_reward_body
import app.kiko.resources.daily_streak_reward_freeze
import app.kiko.resources.daily_streak_reward_title
import app.kiko.resources.daily_streak_saved_title
import app.kiko.resources.daily_streak_to_gift
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.relief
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
 * et la semaine, puis remonte seule. Le 7ᵉ jour, Lézo fête le gel gagné, un peu plus longtemps.
 * Un toucher ouvre « Ma série », un glissement vers le haut (ou la croix, le 7ᵉ jour) la ferme.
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
        if (visible && streak != null) {
            delay((if (streak.rewarded) REWARD_MS else BANNER_MS).milliseconds)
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
    val edge = if (streak.rewarded) c.sun else c.hair
    val swipe = rememberDraggableState { delta -> if (delta < -SWIPE_PX) onDismiss() }
    val openLabel = stringResource(Res.string.daily_streak_open)
    Box(
        Modifier
            .fillMaxWidth()
            // La même tranche que les boutons : la carte se détache de la page qu'elle recouvre. Le contour et la
            // tranche sont d'un seul tenant, la face est posée dessus : pas de filet clair dans les coins.
            .relief(RoundedCornerShape(22.dp), edge, edge, 4.dp)
            .padding(2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(c.surface)
            .draggable(swipe, Orientation.Vertical),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = openLabel, onClick = onOpen)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (streak.rewarded) Reward(streak) else Today(streak)
        }
        if (streak.rewarded) {
            Icon(
                KikoIcons.Close,
                contentDescription = stringResource(Res.string.common_close),
                tint = c.mid,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(44.dp)
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .padding(14.dp),
            )
        }
    }
}

/** Un jour ordinaire : la flamme, ce qui reste avant le cadeau, et la semaine. */
@Composable
private fun Today(streak: DailyStreak) {
    val c = Kiko.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FlameBadge(streak.days, dim = streak.restarted)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(bannerTitle(streak), style = Kiko.type.bodyStrong, color = c.ink)
            Text(bannerDetail(streak), style = Kiko.type.caption, color = c.mid)
        }
    }
    WeekStrip(streak)
}

/** Le gel est déjà dans la réserve : on le fête, il n'y a rien à récupérer. */
@Composable
private fun Reward(streak: DailyStreak) {
    val c = Kiko.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KikoMascot(size = 84.dp, mood = KikoMascotMood.Jump)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.padding(end = 26.dp), // la place de la croix
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(KikoIcons.FlameFilled, contentDescription = null, Modifier.size(30.dp), tint = c.apricot)
                // Sur un écran étroit, le titre rétrécit au lieu de passer sous la croix.
                BasicText(
                    bannerTitle(streak),
                    style = Kiko.type.title.copy(color = c.ink),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = Kiko.type.title.fontSize),
                )
            }
            Row(
                Modifier
                    .background(FreezeLight, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Snowflake(FreezeInk, 18.dp)
                Text(
                    stringResource(Res.string.daily_streak_reward_freeze, streak.freezes),
                    style = Kiko.type.captionStrong,
                    color = FreezeInk,
                )
            }
            Text(stringResource(Res.string.daily_streak_reward_body), style = Kiko.type.caption, color = c.mid)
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
        s.savedByFreeze -> pluralStringResource(Res.plurals.daily_streak_days, s.days, s.days)
        s.restarted -> pluralStringResource(Res.plurals.daily_streak_restart_body, s.best, s.best)
        toGift > 0 -> pluralStringResource(Res.plurals.daily_streak_to_gift, toGift, toGift)
        s.freezes >= DailyStreak.MAX_FREEZES -> stringResource(Res.string.daily_streak_full, DailyStreak.MAX_FREEZES)
        else -> stringResource(Res.string.daily_streak_next, s.days + 1)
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

/** Un flocon dessiné (les émojis ne s'affichent pas partout) : six branches, chacune avec sa fourche. */
@Composable
internal fun Snowflake(color: Color, size: Dp, description: String? = null) {
    Canvas(
        Modifier.size(size).then(
            if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
        ),
    ) {
        val reach = this.size.minDimension / 2 * SNOW_REACH
        fun toward(angle: Double, length: Float) =
            Offset((cos(angle) * length).toFloat(), (sin(angle) * length).toFloat())
        repeat(SNOW_ARMS) { i ->
            val angle = PI / 2 + i * 2 * PI / SNOW_ARMS
            val fork = center + toward(angle, reach * SNOW_FORK_AT)
            val stroke = reach * SNOW_STROKE
            drawLine(color, center, center + toward(angle, reach), stroke, StrokeCap.Round)
            drawLine(color, fork, fork + toward(angle - PI / 4, reach * SNOW_FORK), stroke, StrokeCap.Round)
            drawLine(color, fork, fork + toward(angle + PI / 4, reach * SNOW_FORK), stroke, StrokeCap.Round)
        }
    }
}

internal val FreezeLight = Color(0xFFE6F3FB)
internal val FreezeInk = Color(0xFF1F5A7A)
private const val BANNER_MS = 3500
private const val REWARD_MS = 7000
private const val SWIPE_PX = 8f
private const val SNOW_ARMS = 6
private const val SNOW_REACH = 0.92f
private const val SNOW_STROKE = 0.15f
private const val SNOW_FORK_AT = 0.55f
private const val SNOW_FORK = 0.36f
