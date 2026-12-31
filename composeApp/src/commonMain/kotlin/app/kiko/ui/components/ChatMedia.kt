package app.kiko.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.common_listen
import app.kiko.resources.common_photo
import app.kiko.resources.media_discard_voice
import app.kiko.resources.media_pause
import app.kiko.resources.media_recording
import app.kiko.resources.media_send_voice
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import org.jetbrains.compose.resources.stringResource

private fun bubbleShape(outgoing: Boolean) = if (outgoing) {
    RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 5.dp, bottomStart = 18.dp)
} else {
    RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 5.dp)
}

/**
 * Photo dans le fil (maquette 16) : l'image dans un cadre arrondi, heure + coches en bas à droite.
 * Sans [image], un emplacement indique le chargement ou l'échec ([status]). [hidden] : floutée, à toucher pour voir.
 */
@Composable
fun KikoPhotoBubble(
    image: ImageBitmap?,
    outgoing: Boolean,
    modifier: Modifier = Modifier,
    time: String? = null,
    read: Boolean = false,
    status: String? = null,
    hidden: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val c = Kiko.colors
    val shape = bubbleShape(outgoing)
    Box(Modifier.fillMaxWidth(), contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(
            Modifier
                .width(236.dp)
                .then(modifier)
                .background(c.surface, shape)
                .border(KikoDepth.border, c.hair, shape)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(4.dp),
        ) {
            val inner = RoundedCornerShape(14.dp)
            if (image != null) {
                val ratio = (image.width.toFloat() / image.height.coerceAtLeast(1)).coerceIn(0.65f, 1.75f)
                val frame = Modifier.fillMaxWidth().aspectRatio(ratio).clip(inner)
                if (hidden) {
                    VeiledPhoto(image, frame)
                } else {
                    Image(
                        image,
                        contentDescription = stringResource(Res.string.common_photo),
                        contentScale = ContentScale.Crop,
                        modifier = frame,
                    )
                }
            } else {
                Box(
                    Modifier.fillMaxWidth().height(170.dp).background(c.tint, inner),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(KikoIcons.Photo, contentDescription = null, tint = c.soft, modifier = Modifier.size(30.dp))
                        if (status != null) Text(status, style = Kiko.type.micro, color = c.mid)
                    }
                }
            }
            if (time != null) {
                PhotoTimePill(
                    time = time,
                    outgoing = outgoing,
                    read = read,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                )
            }
        }
    }
}

/** Une tuile dans une mosaïque de photos. */
data class KikoPhotoTile(
    val image: ImageBitmap?,
    val status: String? = null,
    val onClick: (() -> Unit)? = null,
    /** Ce que l'écran ajoute à la tuile : son appui long. */
    val modifier: Modifier = Modifier,
    /** Floutée, à toucher pour voir. */
    val hidden: Boolean = false,
)

/**
 * Regroupement de plusieurs photos envoyées à la suite en grille/mosaïque à coins arrondis
 * (2 côte à côte, 3 en 1 large + 2 en bas à la WhatsApp, 4+ en 2×2 avec compteur « +N »).
 */
@Composable
fun KikoPhotoGridBubble(
    tiles: List<KikoPhotoTile>,
    outgoing: Boolean,
    modifier: Modifier = Modifier,
    time: String? = null,
    read: Boolean = false,
) {
    if (tiles.isEmpty()) return
    val c = Kiko.colors
    val shape = bubbleShape(outgoing)
    val gap = 3.dp
    Box(modifier.fillMaxWidth(), contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(
            Modifier
                .width(248.dp)
                .background(c.surface, shape)
                .border(KikoDepth.border, c.hair, shape)
                .padding(4.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                when (tiles.size) {
                    1 -> PhotoTileBox(tiles[0], Modifier.fillMaxWidth().height(180.dp))
                    2 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        PhotoTileBox(tiles[0], Modifier.weight(1f).height(145.dp))
                        PhotoTileBox(tiles[1], Modifier.weight(1f).height(145.dp))
                    }
                    3 -> {
                        PhotoTileBox(tiles[0], Modifier.fillMaxWidth().height(132.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            PhotoTileBox(tiles[1], Modifier.weight(1f).height(112.dp))
                            PhotoTileBox(tiles[2], Modifier.weight(1f).height(112.dp))
                        }
                    }
                    else -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            PhotoTileBox(tiles[0], Modifier.weight(1f).height(116.dp))
                            PhotoTileBox(tiles[1], Modifier.weight(1f).height(116.dp))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            PhotoTileBox(tiles[2], Modifier.weight(1f).height(116.dp))
                            PhotoTileBox(
                                tiles[3],
                                Modifier.weight(1f).height(116.dp),
                                extraCount = (tiles.size - 4).takeIf { it > 0 },
                            )
                        }
                    }
                }
            }
            if (time != null) {
                PhotoTimePill(
                    time = time,
                    outgoing = outgoing,
                    read = read,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                )
            }
        }
    }
}

@Composable
private fun PhotoTileBox(
    tile: KikoPhotoTile,
    modifier: Modifier,
    extraCount: Int? = null,
) {
    val c = Kiko.colors
    Box(
        modifier
            .then(tile.modifier)
            .background(c.tint)
            .then(
                if (tile.onClick != null) Modifier.clickable(role = Role.Button, onClick = tile.onClick) else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (tile.image != null && tile.hidden) {
            VeiledPhoto(tile.image, Modifier.matchParentSize(), compact = true)
        } else if (tile.image != null) {
            Image(
                tile.image,
                contentDescription = stringResource(Res.string.common_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(KikoIcons.Photo, contentDescription = null, tint = c.soft, modifier = Modifier.size(24.dp))
                tile.status?.let { Text(it, style = Kiko.type.micro, color = c.mid) }
            }
        }
        if (extraCount != null) {
            Box(
                Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.48f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "+$extraCount",
                    style = Kiko.type.titleSmall,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun PhotoTimePill(
    time: String,
    outgoing: Boolean,
    read: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .background(Color.Black.copy(alpha = 0.52f), CircleShape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(time, style = Kiko.type.micro, color = Color.White)
        if (outgoing && read) {
            Icon(KikoIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
        }
    }
}

/**
 * Message vocal : lecture, barres de son, durée et heure. Pendant la lecture, les barres se
 * remplissent au rythme de [durationMs] et la durée devient le temps restant.
 */
@Composable
fun KikoVoiceBubble(
    durationMs: Long,
    outgoing: Boolean,
    playing: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    time: String? = null,
    read: Boolean = false,
    enabled: Boolean = true,
    /** La vitesse d'écoute : les barres avancent au même rythme. */
    speed: Float = 1f,
) {
    val c = Kiko.colors
    val shape = bubbleShape(outgoing)
    val ink = if (outgoing) c.onPrimary else c.ink
    Box(modifier.fillMaxWidth(), contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart) {
        val face = if (outgoing) {
            Modifier.relief(shape, c.primaryFill, c.primaryEdge, KikoDepth.small)
        } else {
            Modifier.background(c.surface, shape).border(KikoDepth.border, c.hair, shape)
        }
        Row(
            Modifier.width(230.dp).then(face).padding(start = 8.dp, end = 11.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .background(if (outgoing) Color.White.copy(alpha = 0.22f) else c.primaryLight, CircleShape)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (playing) KikoIcons.Pause else KikoIcons.Play,
                    contentDescription = stringResource(
                        if (playing) Res.string.media_pause else Res.string.common_listen,
                    ),
                    tint = if (outgoing) c.onPrimary else c.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            val seconds = (durationMs / MILLIS_PER_SECOND).toInt().coerceAtLeast(0)
            val progress by rememberPlaybackProgress(playing, seconds, speed)
            // Une forme d'onde reconnaissable, sans analyser le son ; elle se remplit à l'écoute.
            VoiceBars(
                BubbleWave,
                progress,
                playing,
                played = ink,
                rest = ink.copy(alpha = 0.45f),
                modifier = Modifier.weight(1f),
                fillWidth = true,
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    clockDuration(if (playing) remainingSeconds(seconds, progress) else seconds),
                    style = Kiko.type.micro.copy(fontWeight = FontWeight.Bold),
                    color = ink,
                )
                if (time != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            time,
                            style = Kiko.type.micro,
                            color = if (outgoing) c.onPrimary.copy(alpha = 0.92f) else c.soft,
                        )
                        if (outgoing && read) DoubleCheck(c.onPrimary.copy(alpha = 0.9f))
                    }
                }
            }
        }
    }
}

private val BubbleWave = listOf(6, 12, 18, 10, 14, 22, 16, 8, 12, 20, 14, 9, 16, 11, 7, 13, 18, 10)
private const val MILLIS_PER_SECOND = 1000L

/**
 * Proposition d'appel dans le fil (maquette 19, côté chat) : l'heure chez moi et chez l'autre,
 * puis l'action ou l'état (« Accepter », « Appel prévu »).
 */
@Composable
fun KikoCallCard(
    title: String,
    detail: String,
    outgoing: Boolean,
    modifier: Modifier = Modifier,
    status: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    confirmed: Boolean = false,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(17.dp)
    Box(modifier.fillMaxWidth(), contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier
                .widthIn(max = CardMax)
                .fillMaxWidth(0.8f)
                .relief(
                    shape,
                    if (confirmed) c.okLight else c.sunLight,
                    c.hair,
                    KikoDepth.large,
                    borderColor = if (confirmed) c.ok else c.sunEdge,
                )
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    KikoIcons.Phone,
                    contentDescription = null,
                    tint = if (confirmed) c.ok else c.sunInk,
                    modifier = Modifier.size(18.dp),
                )
                Text(title, style = Kiko.type.captionStrong, color = c.ink, modifier = Modifier.weight(1f))
            }
            Text(detail, style = Kiko.type.micro, color = c.mid)
            if (action != null) {
                KikoButton(action, onAction, Modifier.padding(top = 4.dp).fillMaxWidth(), size = KikoButtonSize.Small)
            } else if (status != null) {
                Text(
                    status,
                    style = Kiko.type.micro.copy(fontWeight = FontWeight.Bold),
                    color = if (confirmed) c.ok else c.mid,
                )
            }
        }
    }
}

/** Barre d'enregistrement d'un vocal : point rouge, durée, jeter ou envoyer. */
@Composable
fun KikoRecordingBar(elapsed: String, onCancel: () -> Unit, onSend: () -> Unit, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    Row(
        modifier.fillMaxWidth().background(c.paper).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(40.dp).clickable(role = Role.Button, onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                KikoIcons.Trash,
                contentDescription = stringResource(Res.string.media_discard_voice),
                tint = c.error,
                modifier = Modifier.size(22.dp),
            )
        }
        Row(
            Modifier.weight(
                1f,
            ).heightIn(
                min = 46.dp,
            ).background(c.surface, CircleShape).border(2.dp, c.hair, CircleShape).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RecordingDot(c.error)
            Text(stringResource(Res.string.media_recording, elapsed), style = Kiko.type.bodyStrong, color = c.ink)
        }
        Box(
            Modifier.size(46.dp).background(c.primaryFill, CircleShape).clickable(role = Role.Button, onClick = onSend),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                KikoIcons.Send,
                contentDescription = stringResource(Res.string.media_send_voice),
                tint = c.onPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Mot touchable de « Corriger au toucher » (maquette 18). Un mot changé montre l'ancien barré
 * et le nouveau en vert ; le mot ouvert est bordé de la couleur primaire.
 */
@Composable
fun KikoWordChip(
    word: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    replacement: String? = null,
    selected: Boolean = false,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(11.dp)
    val changed = replacement != null && replacement != word
    Row(
        modifier
            .heightIn(min = 36.dp)
            .background(if (selected) c.primaryLight else if (changed) c.okLight else c.surface, shape)
            .border(if (selected) 2.dp else KikoDepth.border, if (selected) c.primary else c.hair, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            word,
            style = Kiko.type.captionStrong.copy(textDecoration = if (changed) TextDecoration.LineThrough else null),
            color = if (changed) c.ok.copy(alpha = 0.7f) else if (selected) c.primaryDark else c.ink,
        )
        if (changed) Text(replacement.ifEmpty { "∅" }, style = Kiko.type.captionStrong, color = c.ok)
    }
}
