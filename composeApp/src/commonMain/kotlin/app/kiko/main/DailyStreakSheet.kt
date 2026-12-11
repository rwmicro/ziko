package app.kiko.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kiko.data.DailyStreak
import app.kiko.resources.Res
import app.kiko.resources.daily_streak_best
import app.kiko.resources.daily_streak_day_count
import app.kiko.resources.daily_streak_days
import app.kiko.resources.daily_streak_freezes
import app.kiko.resources.daily_streak_how
import app.kiko.resources.daily_streak_next
import app.kiko.resources.daily_streak_open
import app.kiko.resources.daily_streak_rewards
import app.kiko.resources.daily_streak_title
import app.kiko.resources.daily_streak_to_gift
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** « Ma série » : le compteur, la semaine, le record, les cadeaux et les gels en stock. */
@Composable
internal fun DailyStreakSheet(streak: DailyStreak) {
    val c = Kiko.colors
    KikoSheet(stringResource(Res.string.daily_streak_title)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            FlameBadge(streak.days, size = 56.dp, showCount = false)
            Column {
                Text(
                    pluralStringResource(Res.plurals.daily_streak_day_count, streak.days, streak.days),
                    style = Kiko.type.title,
                    color = c.ink,
                )
                Text(
                    stringResource(Res.string.daily_streak_next, streak.days + 1),
                    style = Kiko.type.caption,
                    color = c.mid,
                )
            }
        }
        WeekStrip(streak)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatBox(
                pluralStringResource(Res.plurals.daily_streak_day_count, streak.best, streak.best),
                stringResource(Res.string.daily_streak_best),
                Modifier.weight(1f),
            )
            StatBox(streak.rewards.toString(), stringResource(Res.string.daily_streak_rewards), Modifier.weight(1f))
        }
        if (streak.freezes > 0) {
            Row(
                Modifier.fillMaxWidth().background(FreezeLight, RoundedCornerShape(14.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Snowflake(FreezeInk, 18.dp)
                Text(
                    pluralStringResource(Res.plurals.daily_streak_freezes, streak.freezes, streak.freezes),
                    style = Kiko.type.captionStrong,
                    color = FreezeInk,
                )
            }
        }
        Text(stringResource(Res.string.daily_streak_how), style = Kiko.type.caption, color = c.mid)
    }
}

/** La ligne de l'onglet Moi : la flamme, les jours d'affilée et ce qui reste avant le cadeau. */
@Composable
internal fun DailyStreakCard(streak: DailyStreak, onClick: () -> Unit) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(20.dp)
    val toGift = DailyStreak.WEEK - streak.weekDay
    val openLabel = stringResource(Res.string.daily_streak_open)
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.surface, shape)
            .border(2.dp, c.hair, shape)
            .clickable(role = Role.Button, onClickLabel = openLabel, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FlameBadge(streak.days, size = 42.dp, showCount = false)
        Column(Modifier.weight(1f)) {
            Text(
                pluralStringResource(Res.plurals.daily_streak_days, streak.days, streak.days),
                style = Kiko.type.bodyStrong,
                color = c.ink,
            )
            Text(
                if (toGift > 0) {
                    pluralStringResource(Res.plurals.daily_streak_to_gift, toGift, toGift)
                } else {
                    stringResource(Res.string.daily_streak_next, streak.days + 1)
                },
                style = Kiko.type.caption,
                color = c.mid,
            )
        }
        Icon(KikoIcons.Chevron, contentDescription = null, tint = c.soft, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun StatBox(value: String, label: String, modifier: Modifier) {
    val c = Kiko.colors
    Column(modifier.background(c.tint, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(value, style = Kiko.type.bodyStrong, color = c.ink)
        Text(label, style = Kiko.type.micro, color = c.mid)
    }
}
