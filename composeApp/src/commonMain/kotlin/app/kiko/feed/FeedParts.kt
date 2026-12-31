package app.kiko.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.kiko.data.PostCorrectionPreview
import app.kiko.resources.Res
import app.kiko.resources.daily_question_answer
import app.kiko.resources.daily_question_kicker
import app.kiko.resources.feed_corrected_by
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.relief
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import org.jetbrains.compose.resources.stringResource

/**
 * La question du jour en haut de « Pour toi » : la mascotte, la question sur deux lignes au plus,
 * puis « Répondre ». La version haute (KikoQuestionOfDay) reste celle de l'accueil.
 */
@Composable
internal fun CompactQuestionOfDay(question: String, onAnswer: () -> Unit, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    Row(
        modifier
            .fillMaxWidth()
            .relief(
                RoundedCornerShape(18.dp),
                c.primaryLight,
                c.primaryLightEdge,
                KikoDepth.small,
                borderColor = c.primaryLightEdge,
            ).heightIn(min = 60.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KikoMascot(size = 46.dp, mood = KikoMascotMood.Think)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.daily_question_kicker),
                style = Kiko.type.micro,
                color = c.primaryDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                question,
                style = Kiko.type.captionStrong,
                color = c.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        KikoButton(stringResource(Res.string.daily_question_answer), onAnswer, size = KikoButtonSize.Small)
    }
}

/**
 * La dernière correction d'un post, en deux lignes alignées : l'original avec le passage retiré barré,
 * puis la version corrigée avec le passage ajouté en gras. Le reste de la phrase ne change pas d'une
 * ligne à l'autre : on voit d'un coup d'œil où ça bouge. La note du correcteur suit, s'il en a laissé une.
 * [onOpen] null : le bloc ne mène nulle part.
 */
@Composable
internal fun CorrectionBlock(fix: PostCorrectionPreview, onOpen: (() -> Unit)?) {
    val c = Kiko.colors
    val diff = remember(fix.original, fix.corrected) { correctionDiff(fix.original, fix.corrected) }
    val removed =
        SpanStyle(textDecoration = TextDecoration.LineThrough, color = c.primaryDark, background = c.primaryLight)
    val added = SpanStyle(fontWeight = FontWeight.ExtraBold, color = c.okInk, background = c.okLight)
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.hair, shape)
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(Res.string.feed_corrected_by, listOfNotNull(fix.author, fix.city).joinToString(" · ")),
            style = Kiko.type.micro,
            color = c.okInk,
        )
        DiffLine("−", diff.original, c.primaryDark, c.mid, removed)
        DiffLine("+", diff.corrected, c.okInk, c.ink, added)
        fix.note?.takeIf { it.isNotBlank() }?.let { note ->
            Text(note, style = Kiko.type.caption, color = c.mid, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun DiffLine(sign: String, parts: List<DiffPart>, signColor: Color, same: Color, changed: SpanStyle) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(sign, style = Kiko.type.captionStrong, color = signColor, modifier = Modifier.width(10.dp))
        Text(
            buildAnnotatedString {
                parts.forEach { part ->
                    withStyle(if (part.kind == DiffKind.Same) SpanStyle(color = same) else changed) {
                        append(part.text)
                    }
                }
            },
            style = Kiko.type.caption,
            modifier = Modifier.weight(1f),
        )
    }
}
