package app.kiko.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.data.NotebookEntry
import app.kiko.resources.Res
import app.kiko.resources.corrections_by
import app.kiko.resources.word_hidden
import app.kiko.resources.word_no_meaning
import app.kiko.resources.words_new
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Les couleurs d'une marche, les mêmes partout : gris, soleil, puis vert. */
private class StageLook(val face: Color, val tread: Color, val text: Color, val mark: Color)

@Composable
private fun WordStage.look(): StageLook {
    val c = Kiko.colors
    return when (this) {
        WordStage.New -> StageLook(c.tint, c.hair, c.mid, c.soft)
        WordStage.Learning -> StageLook(c.sunLight, c.sun, c.sunInk, c.sun)
        WordStage.Known -> StageLook(c.okLight, c.ok, c.okInk, c.ok)
    }
}

@Composable
internal fun StageTag(stage: WordStage) {
    val style =
        when (stage) {
            WordStage.New -> KikoTagStyle.Neutral
            WordStage.Learning -> KikoTagStyle.Sun
            WordStage.Known -> KikoTagStyle.Ok
        }
    KikoTag(stage.label(), style = style)
}

/**
 * Les trois marches : un mot retrouvé monte, oublié il repart d'en bas. Toucher une marche montre ses mots.
 * La mascotte se tient sur la plus haute marche atteinte. [words] null : les nombres arrivent.
 */
@Composable
internal fun WordStairs(words: List<NotebookEntry>?, onStage: (WordStage) -> Unit) {
    val reached = words.orEmpty().maxOfOrNull { it.stage } ?: WordStage.New
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        WordStage.entries.forEach { stage ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (stage == reached) {
                    KikoMascot(
                        Modifier.offset(y = 4.dp),
                        size = 52.dp,
                        mood = if (stage == WordStage.Known) KikoMascotMood.Yay else KikoMascotMood.Smile,
                    )
                }
                Stair(stage, words?.count { it.stage == stage }) { onStage(stage) }
            }
        }
    }
}

@Composable
private fun Stair(stage: WordStage, count: Int?, onClick: () -> Unit) {
    val look = stage.look()
    val end = if (stage == WordStage.entries.last()) 14.dp else 4.dp
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 14.dp, topEnd = end, bottomStart = 4.dp, bottomEnd = 4.dp))
            .background(look.face)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().height(6.dp).background(look.tread))
        Column(
            Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 12.dp + StairRise * stage.ordinal),
        ) {
            Text(count?.toString() ?: " ", style = Kiko.type.titleSmall, color = Kiko.colors.ink)
            Text(
                // « Nouveaux » : la marche en porte plusieurs ; « En cours » et « Acquis » ne changent pas.
                if (stage == WordStage.New) stringResource(Res.string.words_new) else stage.label(),
                style = Kiko.type.captionStrong,
                color = look.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val StairRise = 26.dp

/** Les trois marches en tout petit, montées jusqu'à [stage]. */
@Composable
internal fun StageMark(stage: WordStage) {
    val mark = stage.look().mark
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        WordStage.entries.forEach { step ->
            Box(
                Modifier
                    .width(12.dp)
                    .height(10.dp + 8.dp * step.ordinal)
                    .background(if (step <= stage) mark else Kiko.colors.hair, RoundedCornerShape(3.dp)),
            )
        }
    }
}

/** Un mot dans une liste. À revoir, son sens reste caché : le lire ici donnerait la réponse. */
@Composable
internal fun WordRow(word: NotebookEntry, onOpen: () -> Unit) {
    val c = Kiko.colors
    val source = word.sourceName
    val detail =
        when {
            word.mistake != null && source != null -> stringResource(Res.string.corrections_by, source)
            word.due -> stringResource(Res.string.word_hidden)
            else -> word.meaning ?: stringResource(Res.string.word_no_meaning)
        }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 56.dp)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(word.term, style = Kiko.type.name, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = Kiko.type.caption, color = c.mid, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        StageTag(word.stage)
    }
}
