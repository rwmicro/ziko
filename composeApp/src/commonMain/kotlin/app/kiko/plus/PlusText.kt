package app.kiko.plus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.theme.Kiko

/** Le mot « ZIKO PLUS » : ZIKO petit et espacé, PLUS en or. */
@Composable
internal fun PlusWordmark(
    modifier: Modifier = Modifier,
    big: TextUnit = 40.sp,
    small: TextUnit = 18.sp,
    plusColor: Color = PlusColors.gold,
) {
    Text(
        buildAnnotatedString {
            withStyle(
                SpanStyle(fontSize = small, letterSpacing = 0.18.em, color = PlusColors.textMuted),
            ) { append("ZIKO ") }
            withStyle(SpanStyle(fontSize = big, letterSpacing = 0.04.em, color = plusColor)) { append("PLUS") }
        },
        style = Kiko.type.title.copy(fontWeight = FontWeight.Black),
        modifier = modifier,
    )
}

/** Pastille sombre à droite de la barre : « PLUS », « DUO ». */
@Composable
internal fun PlusTag(text: String) {
    Box(
        Modifier.background(Color(0x66000000), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text.uppercase(),
            style = Kiko.type.label.copy(fontSize = 15.sp, letterSpacing = 0.1.em),
            color = PlusColors.gold,
        )
    }
}

/** Lien en capitales clair, à droite de la barre : « RESTAURER ». */
@Composable
internal fun PlusTopLink(
    text: String,
    onClick: () -> Unit,
) {
    Box(Modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp)) {
        Text(text.uppercase(), style = Kiko.type.buttonSmall.copy(fontSize = 15.sp), color = PlusColors.textMuted)
    }
}

/** Grand titre centré sur la nuit. */
@Composable
internal fun PlusHeadline(
    text: String,
    modifier: Modifier = Modifier,
    center: Boolean = true,
) {
    Text(
        text,
        style =
            Kiko.type.display.copy(
                fontSize = 30.sp,
                lineHeight = 34.sp,
                textAlign = if (center) TextAlign.Center else TextAlign.Start,
            ),
        color = PlusColors.text,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
internal fun PlusLead(
    text: String,
    modifier: Modifier = Modifier,
    center: Boolean = true,
) {
    Text(
        text,
        style =
            Kiko.type.body.copy(
                fontSize = 17.sp,
                lineHeight = 24.sp,
                textAlign = if (center) TextAlign.Center else TextAlign.Start,
            ),
        color = PlusColors.textMuted,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Panneau translucide à coins arrondis, sur la nuit (tableaux, listes). */
@Composable
internal fun PlusPanel(
    modifier: Modifier = Modifier,
    gold: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier
            .fillMaxWidth()
            .background(if (gold) Color(0x33F6B93B) else PlusColors.panel, shape)
            .then(if (gold) Modifier.border(2.dp, PlusColors.gold, shape) else Modifier),
        content = content,
    )
}

/** Ligne cochée en or (« Chacun garde son compte et ses conversations. »). */
@Composable
internal fun PlusCheckLine(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
        Icon(
            KikoIcons.Check,
            contentDescription = null,
            tint = PlusColors.gold,
            modifier = Modifier.padding(top = 2.dp).size(24.dp),
        )
        Text(
            text,
            style = Kiko.type.body.copy(fontSize = 17.sp, lineHeight = 23.sp),
            color = PlusColors.text,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Texte fin sous un bouton du pied crème. */
@Composable
internal fun PlusFine(text: String) {
    Text(text, style = Kiko.type.caption, color = Color(0xFF7D7166))
}

/** Un message d'erreur sous les boutons, sans fenêtre système. */
@Composable
internal fun PlusError(text: String?) {
    if (text != null) Text(text, style = Kiko.type.captionStrong, color = Kiko.colors.error)
}

@Composable
internal fun PlusSpacer(height: Dp) = Spacer(Modifier.height(height))
