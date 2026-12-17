package app.kiko.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.painterResource

/**
 * Le drapeau d'une langue ou d'un pays, en image (les émojis drapeaux ne s'affichent pas partout).
 * [code] en minuscules : une langue (« fr », « jv »), montrée avec le drapeau de son pays ;
 * en majuscules : un pays (« FR », « GB-SCT »). Sans drapeau (espéranto…), le code en capitales.
 */
@Composable
fun KikoFlag(code: String, modifier: Modifier = Modifier, width: Dp = 22.dp) {
    val height = width * 0.7f
    val shape = RoundedCornerShape(3.dp)
    val flag = flagCountry(code)?.let(FlagResources::get)
    if (flag == null) {
        Box(modifier.size(width, height).background(Kiko.colors.tint, shape), contentAlignment = Alignment.Center) {
            Text(
                code.uppercase().take(2),
                style = Kiko.type.micro.copy(fontSize = Kiko.type.micro.fontSize * 0.7f),
                color = Kiko.colors.mid,
            )
        }
        return
    }
    Image(
        painterResource(flag),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.size(width, height).clip(shape).border(1.dp, Color.Black.copy(alpha = 0.08f), shape),
    )
}

/** Le pays dont on montre le drapeau : celui d'une langue connue, sinon le code tel quel (« jp », « US »). */
internal fun flagCountry(code: String): String? {
    val language = Languages.byCode(code).takeIf { code.none { it.isUpperCase() } }
    return if (language == null) code.uppercase() else language.flag.ifEmpty { null }
}
