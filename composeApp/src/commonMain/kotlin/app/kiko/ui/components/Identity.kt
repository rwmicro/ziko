package app.kiko.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import app.kiko.resources.native_lower
import app.kiko.ui.theme.AvatarTints
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.initialOn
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
                    color = initialOn(tint),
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
 * Les deux langues de quelqu'un, en clair : « ID natif ⇄ FR B1 ». Sa langue natale en vert,
 * face à celle qu'il apprend et son niveau CECRL (rien si le niveau est inconnu).
 */
@Composable
fun KikoLanguageBar(
    nativeCode: String,
    learningCode: String,
    level: String? = null,
    modifier: Modifier = Modifier,
) {
    val c = Kiko.colors
    val small = Kiko.type.micro.copy(fontSize = 11.sp)
    val code = small.copy(fontWeight = FontWeight.ExtraBold)
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(nativeCode.uppercase(), style = code, color = c.okInk, maxLines = 1)
        Text(stringResource(Res.string.native_lower), style = small, color = c.okInk, maxLines = 1)
        Text("⇄", style = small, color = c.soft)
        Text(learningCode.uppercase(), style = code, color = c.ink, maxLines = 1)
        if (level != null) Text(level.uppercase(), style = code, color = c.primaryDark, maxLines = 1)
    }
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
