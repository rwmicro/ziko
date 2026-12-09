package app.kiko.plus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.resources.Res
import app.kiko.resources.plus_member_since
import app.kiko.resources.plus_open_card
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.pressableRelief
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

/** Ce qu'affiche la carte de membre (maquette 7). */
data class PlusMemberCard(
    val firstName: String,
    val memberSince: LocalDate,
    val number: Int,
    val nativeCode: String,
    val targetCode: String,
    /** Niveau dans la langue apprise, « A2 ». */
    val level: String? = null,
)

private val CardShape = RoundedCornerShape(22.dp)

/**
 * La carte de membre, format carte bancaire : brun du mode sombre, liseré or,
 * la ville en pixel art et la mascotte qui dépasse en haut à droite.
 */
@Composable
internal fun PlusMembershipCard(
    card: PlusMemberCard,
    modifier: Modifier = Modifier,
    tilted: Boolean = false,
) {
    Box(modifier.fillMaxWidth().then(if (tilted) Modifier.rotate(-4f) else Modifier).padding(top = 34.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.586f)
                .clip(CardShape)
                .background(Brush.linearGradient(listOf(Color(0xFF3A2418), PlusColors.night, Color(0xFF1C1511))))
                .border(2.dp, PlusColors.gold, CardShape),
        ) {
            PixelCity(Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.Top) {
                    PlusWordmark(big = 22.sp, small = 11.sp, modifier = Modifier.weight(1f))
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(card.firstName, style = Kiko.type.title.copy(fontSize = 22.sp), color = PlusColors.text)
                    Text(
                        stringResource(Res.string.plus_member_since, card.memberSince.monthYearFr()),
                        style = Kiko.type.caption,
                        color = PlusColors.textMuted,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LanguageTag(card.nativeCode)
                    Text("→", style = Kiko.type.captionStrong, color = PlusColors.textMuted)
                    LanguageTag(card.targetCode)
                    Box(Modifier.weight(1f))
                    card.level?.let {
                        Box(
                            Modifier
                                .background(
                                    PlusColors.gold,
                                    RoundedCornerShape(8.dp),
                                ).padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                it,
                                style = Kiko.type.label.copy(fontWeight = FontWeight.Black),
                                color = PlusColors.ink,
                            )
                        }
                    }
                }
            }
            Text(
                memberNumberLabel(card.number),
                style = Kiko.type.captionStrong.copy(fontSize = 12.sp),
                color = PlusColors.goldLight,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 20.dp, end = 96.dp),
            )
        }
        // La mascotte dépasse du bord de la carte.
        KikoMascot(size = 92.dp, modifier = Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = (-34).dp))
    }
}

@Composable
private fun LanguageTag(code: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            Modifier.size(18.dp).clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) { KikoFlag(code, width = 27.dp) }
        Text(
            Languages.byCode(code)?.displayName() ?: code.uppercase(),
            style = Kiko.type.captionStrong,
            color = PlusColors.text,
        )
    }
}

/** La ville de Ziko en pixels, au pied de la carte : toits et fenêtres allumées. */
@Composable
private fun PixelCity(modifier: Modifier) {
    Canvas(modifier) {
        val px = size.width / 64f
        val heights = intArrayOf(6, 9, 7, 12, 8, 5, 10, 14, 9, 6, 11, 8, 13, 7, 9, 5)
        val base = size.height
        heights.forEachIndexed { i, h ->
            val left = i * 4 * px
            val top = base - h * px
            drawRect(Color(0x22F6B93B), Offset(left, top), Size(4 * px, h * px))
            // Une fenêtre allumée sur deux immeubles.
            if (i % 2 == 0 && h > 6) drawRect(Color(0x55FFD66B), Offset(left + px, top + 2 * px), Size(px, px))
            if (i % 3 == 1 && h > 8) drawRect(Color(0x44FFD66B), Offset(left + 2 * px, top + 5 * px), Size(px, px))
        }
    }
}

/**
 * La carte rangée en bandeau dans l'onglet Moi (maquette 10) : « ZIKO PLUS » à gauche,
 * l'ancienneté, le numéro et les deux langues, la mascotte, et un toucher l'ouvre en grand.
 */
@Composable
internal fun PlusCardBand(
    card: PlusMemberCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier
            .fillMaxWidth()
            .pressableRelief(
                shape,
                PlusColors.night,
                Color(0xFF120D0A),
                KikoDepth.large,
                enabled = true,
                onClick = onClick,
                borderColor = PlusColors.goldEdge,
            ).padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text(
                "ZIKO",
                style = Kiko.type.label.copy(fontSize = 11.sp, letterSpacing = 0.22.em),
                color = PlusColors.textMuted,
            )
            Text(
                "PLUS",
                style = Kiko.type.title.copy(fontSize = 19.sp, lineHeight = 21.sp, letterSpacing = 0.06.em),
                color = PlusColors.gold,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                stringResource(Res.string.plus_member_since, card.memberSince.monthYearFr()),
                style = Kiko.type.name,
                color = PlusColors.text,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    "${memberNumberLabel(card.number)} ·",
                    style = Kiko.type.micro,
                    color = PlusColors.textMuted,
                    maxLines = 1,
                )
                KikoFlag(card.nativeCode, width = 17.dp)
                Text("→", style = Kiko.type.micro, color = PlusColors.textMuted)
                KikoFlag(card.targetCode, width = 17.dp)
            }
        }
        KikoMascot(size = 64.dp)
        Icon(
            KikoIcons.Chevron,
            contentDescription = stringResource(Res.string.plus_open_card),
            tint = PlusColors.gold,
            modifier = Modifier.size(20.dp),
        )
    }
}
