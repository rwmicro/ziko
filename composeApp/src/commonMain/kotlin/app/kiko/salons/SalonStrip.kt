package app.kiko.salons

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.data.SalonService
import app.kiko.data.SalonSummary
import app.kiko.resources.Res
import app.kiko.resources.salon_listen
import app.kiko.resources.salon_listeners
import app.kiko.resources.salon_strip_empty
import app.kiko.resources.salons_live
import app.kiko.resources.salons_see_all
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.theme.Kiko
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** En haut du Fil : les salons en direct dans la langue choisie, à écouter d'un toucher, et l'accès au programme. */
@Composable
internal fun SalonStrip(
    service: SalonService,
    onListen: (SalonSummary) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
    /** La langue choisie dans les onglets du Fil : seuls ses salons s'affichent. */
    language: String? = null,
    /** Les uns sous les autres, dans le panneau de la tablette ; sinon une rangée qui défile. */
    stacked: Boolean = false,
) {
    var all by remember(service) { mutableStateOf<List<SalonSummary>>(emptyList()) }
    val live = if (language == null) all else all.filter { it.language == language }
    LaunchedEffect(service) {
        while (true) {
            all = runCatching { service.list() }.getOrNull()?.filter { it.live } ?: all
            delay(RefreshEvery)
        }
    }
    val c = Kiko.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.salons_live).uppercase(),
                style = Kiko.type.label,
                color = c.mid,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier.heightIn(min = 44.dp).clickable(onClick = onSeeAll).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(Res.string.salons_see_all), style = Kiko.type.captionStrong, color = c.primaryDark)
            }
        }
        if (live.isEmpty()) {
            KikoCard(onClick = onSeeAll, contentPadding = PaddingValues(14.dp)) {
                Text(stringResource(Res.string.salon_strip_empty), style = Kiko.type.caption, color = c.mid)
            }
        } else if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                live.take(MAX_STACKED).forEach { s ->
                    key(s.id) { LiveCard(s, { onListen(s) }, titleLines = 2) }
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(live, key = { it.id }) { s ->
                    val share = if (live.size == 1) 1f else MANY_CARDS_SHARE
                    LiveCard(s, { onListen(s) }, Modifier.fillParentMaxWidth(share))
                }
            }
        }
    }
}

/** Une carte de salon en direct : drapeau, badge Direct, titre, pile d'avatars superposés et bouton lecture. */
@Composable
private fun LiveCard(s: SalonSummary, onListen: () -> Unit, modifier: Modifier = Modifier, titleLines: Int = 1) {
    val c = Kiko.colors
    val look = s.kind.look()
    val listen = stringResource(Res.string.salon_listen)
    KikoCard(
        // Sur deux lignes, le titre donne sa hauteur à la carte.
        if (titleLines == 1) modifier.height(LiveCardHeight) else modifier,
        onClick = onListen,
        color = look.face,
        contentPadding = PaddingValues(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Row(
            if (titleLines == 1) Modifier.fillMaxHeight() else Modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OnAirBadge()
                    KikoFlag(s.language, width = 18.dp)
                    Text(
                        listOfNotNull(
                            s.level,
                            pluralStringResource(Res.plurals.salon_listeners, s.listeners, s.listeners),
                        ).joinToString(" · "),
                        style = Kiko.type.micro,
                        color = look.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    s.title,
                    style = Kiko.type.bodyStrong,
                    color = c.ink,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                if (s.faces.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FaceStack(s.faces.take(3), size = 22.dp)
                        Text(
                            s.host.name,
                            style = Kiko.type.micro,
                            color = c.mid,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(PlaySize)
                    .clip(CircleShape)
                    .background(c.primaryFill)
                    .clickable(onClickLabel = listen, onClick = onListen),
                contentAlignment = Alignment.Center,
            ) {
                Icon(KikoIcons.Play, contentDescription = listen, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Au-delà, « Tout voir ». */
private const val MAX_STACKED = 4
private val LiveCardHeight = 96.dp
private val PlaySize = 44.dp

/** Avec plusieurs salons, la carte suivante dépasse au bord : on devine qu'on peut faire défiler. */
private const val MANY_CARDS_SHARE = 0.86f
private val RefreshEvery = 30.seconds
