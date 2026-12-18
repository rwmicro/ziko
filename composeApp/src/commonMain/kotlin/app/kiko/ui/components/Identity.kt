package app.kiko.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import app.kiko.resources.Res
import app.kiko.resources.badge_verified
import app.kiko.ui.theme.AvatarTints
import app.kiko.ui.theme.Kiko
import kotlin.math.abs
import org.jetbrains.compose.resources.stringResource

enum class KikoAvatarShape { Circle, Rounded }

/**
 * Avatar. Sans photo, il affiche l'initiale sur une teinte stable tirée du nom.
 * [online] ajoute la pastille verte en bas à droite (`.lrow .ph em`).
 * [ring] ajoute l'anneau vert des partenaires en ligne (`.online .ph`).
 * Pour une vraie photo, passer le contenu dans [image].
 */
@Composable
fun KikoAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    shape: KikoAvatarShape = KikoAvatarShape.Circle,
    online: Boolean = false,
    ring: Boolean = false,
    image: ImageBitmap? = null,
    flagCode: String? = null,
) {
    val c = Kiko.colors
    val clip = if (shape == KikoAvatarShape.Circle) CircleShape else RoundedCornerShape(size * 0.31f)
    val tint = AvatarTints[abs(name.hashCode()) % AvatarTints.size]
    Box(modifier.size(size)) {
        Box(
            Modifier
                .size(size)
                .then(if (ring) Modifier.border(2.dp, c.ok, clip).padding(4.dp) else Modifier)
                .clip(clip)
                .background(tint),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text(
                    name.trim().take(1).uppercase(),
                    style = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.4f).sp),
                    color = Color.White,
                )
            }
        }
        if (flagCode != null && size >= 36.dp) {
            val badgeWidth = (size.value * 0.36f).coerceIn(16f, 22f).dp
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-2).dp, y = 2.dp)
                    .background(c.paper, RoundedCornerShape(5.dp))
                    .padding(1.5.dp),
            ) {
                KikoFlag(flagCode, width = badgeWidth)
            }
        }
        if (online) {
            val dot = (size.value * 0.27f).coerceIn(10f, 18f).dp
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(dot)
                    .background(c.paper, CircleShape)
                    .padding(dot * 0.18f)
                    .background(c.ok, CircleShape),
            )
        }
    }
}

/**
 * Indicateur de langues compact façon « ID ━━ ⇄ FR ••• » : langue maternelle (barre verte pleine)
 * face à la langue apprise et son niveau CECRL sur 5 points.
 */
@Composable
fun KikoLanguageBar(
    nativeCode: String,
    learningCode: String,
    level: String? = null,
    modifier: Modifier = Modifier,
) {
    val c = Kiko.colors
    val filled = cefrLevelDots(level)
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            nativeCode.uppercase(),
            style = Kiko.type.micro.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold),
            color = c.okInk,
        )
        Box(
            Modifier
                .width(16.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(c.ok),
        )
        Text("⇄", style = Kiko.type.micro.copy(fontSize = 11.sp), color = c.soft)
        Text(
            learningCode.uppercase(),
            style = Kiko.type.micro.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold),
            color = c.ink,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(5) { idx ->
                Box(
                    Modifier
                        .size(4.5.dp)
                        .clip(CircleShape)
                        .background(if (idx < filled) c.primary else c.hair),
                )
            }
        }
    }
}

/** Traduit un niveau CECRL (A1..C2) en nombre de points de 1 à 5. */
internal fun cefrLevelDots(level: String?): Int =
    when (level?.uppercase()) {
        "A1" -> 1
        "A2" -> 2
        "B1" -> 3
        "B2" -> 4
        "C1", "C2" -> 5
        else -> 2
    }

/** Deux avatars qui se chevauchent (`.pair .avs`) : un binôme, une série à deux. */
@Composable
fun KikoAvatarPair(first: String, second: String, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val c = Kiko.colors
    Row(modifier) {
        KikoAvatar(first, Modifier.border(3.dp, c.paper, CircleShape), size = size)
        KikoAvatar(second, Modifier.offset(x = -(size * 0.24f)).border(3.dp, c.paper, CircleShape), size = size)
    }
}

/** Badge « Vérifié » après un prénom (`.ver`). */
@Composable
fun KikoVerifiedBadge(modifier: Modifier = Modifier, size: Dp = 19.5.dp) {
    val c = Kiko.colors
    Box(modifier.size(size).background(c.primaryFill, CircleShape), contentAlignment = Alignment.Center) {
        Icon(
            KikoIcons.Check,
            contentDescription = stringResource(Res.string.badge_verified),
            tint = Color.White,
            modifier = Modifier.size(size * 0.62f),
        )
    }
}

/** Pastille « en ligne » dans un texte (`.dot`). */
@Composable
fun KikoOnlineDot(modifier: Modifier = Modifier) {
    Box(modifier.size(9.dp).background(Kiko.colors.ok, CircleShape))
}
