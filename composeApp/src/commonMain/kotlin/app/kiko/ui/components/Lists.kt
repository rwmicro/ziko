package app.kiko.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.chat_corrected_you
import app.kiko.resources.corrections_count_see
import app.kiko.resources.lesson_done
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Ligne de choix dans une liste (liste des langues) : drapeau, nom, précision à droite,
 * pastille radio. Le nom passe en primaire quand la ligne est choisie.
 */
@Composable
fun KikoSelectRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    flag: String? = null,
    detail: String? = null,
    enabled: Boolean = true,
) {
    val c = Kiko.colors
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .disabledAlpha(enabled),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (flag != null) KikoFlag(flag, width = 26.dp)
            Text(
                text,
                style = Kiko.type.bodyStrong.copy(fontSize = Kiko.type.name.fontSize * 0.93f),
                color = if (selected) c.primary else c.ink,
                modifier = Modifier.weight(1f),
            )
            if (detail != null) Text(detail, style = Kiko.type.caption, color = c.soft)
            Box(
                Modifier.size(22.dp).then(
                    if (selected) Modifier.background(
                        c.primary,
                        CircleShape,
                    ).padding(6.dp).background(c.surface, CircleShape)
                    else Modifier.background(c.soft, CircleShape).padding(2.dp).background(c.paper, CircleShape),
                ),
            )
        }
        KikoDivider()
    }
}

enum class KikoStepState { Done, Current, Todo }

/**
 * La pastille d'une étape, la même partout : son numéro, gris avant, soleil quand c'est son tour, puis une
 * coche verte. [outline] : sur une carte de couleur, où le gris se perdrait, elle est blanche et cerclée.
 * [doneLabel] : ce que lit le lecteur d'écran sur la coche, quand le texte à côté ne le dit pas.
 */
@Composable
fun KikoStepDisc(
    number: Int,
    state: KikoStepState,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    outline: Color? = null,
    doneLabel: String? = null,
) {
    val c = Kiko.colors
    val (bg, fg) = when (state) {
        KikoStepState.Done -> c.ok to c.onOk
        KikoStepState.Current -> c.sun to c.onSun
        KikoStepState.Todo -> (if (outline == null) c.hair else c.surface) to c.mid
    }
    val ringed = outline != null && state == KikoStepState.Todo
    val ring = if (ringed) Modifier.border(2.dp, outline, CircleShape) else Modifier
    Box(modifier.size(size).background(bg, CircleShape).then(ring), contentAlignment = Alignment.Center) {
        if (state == KikoStepState.Done) {
            Icon(KikoIcons.Check, contentDescription = doneLabel, tint = fg, modifier = Modifier.size(size * 0.5f))
        } else {
            val style = if (size < 32.dp) Kiko.type.micro else Kiko.type.body
            Text("$number", style = style.copy(fontWeight = FontWeight.ExtraBold), color = fg)
        }
    }
}

/** Une étape d'une liste de progression. */
data class KikoStep(val title: String, val state: KikoStepState, val detail: String? = null)

/**
 * Liste d'étapes numérotées (`.vst`, « Tes premiers pas ») : faite en vert avec une coche,
 * en cours en soleil, à venir en gris. [trailing] place un bouton au bout d'une étape.
 */
@Composable
fun KikoStepList(
    steps: List<KikoStep>,
    modifier: Modifier = Modifier,
    trailing: @Composable (index: Int) -> Unit = {},
) {
    val c = Kiko.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        steps.forEachIndexed { i, step ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KikoStepDisc(i + 1, step.state, size = 28.dp, doneLabel = stringResource(Res.string.lesson_done))
                Column(Modifier.weight(1f)) {
                    Text(
                        step.title,
                        style = Kiko.type.body.copy(fontWeight = FontWeight.SemiBold),
                        color = if (step.state == KikoStepState.Todo) c.soft else c.ink,
                    )
                    if (step.detail != null) Text(step.detail, style = Kiko.type.micro, color = c.mid)
                }
                trailing(i)
            }
        }
    }
}

/** Remarque de la mascotte sans bulle (`.icount`, aides sous un formulaire). */
@Composable
fun KikoMascotNote(text: String, modifier: Modifier = Modifier, mood: KikoMascotMood = KikoMascotMood.Smile) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        KikoMascot(size = 48.dp, mood = mood)
        Text(text, style = Kiko.type.caption, color = Kiko.colors.mid, modifier = Modifier.weight(1f))
    }
}

/** Mention compacte d'une correction dans le fil (`.fixc`) : « Lucía t'a corrigé · 1 correction · Voir ». */
@Composable
fun KikoCorrectionChip(author: String, count: Int, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Row(
            Modifier
                .relief(
                    RoundedCornerShape(17.dp),
                    c.surface,
                    c.hair,
                    KikoDepth4,
                    borderColor = c.hair,
                    borderWidth = 2.dp,
                )
                .selectable(selected = false, role = Role.Button, onClick = onOpen)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            KikoAvatar(author, size = 20.dp)
            Text(
                stringResource(Res.string.chat_corrected_you, author),
                style = Kiko.type.caption.copy(fontWeight = FontWeight.Bold),
                color = c.ink,
            )
            Text(
                pluralStringResource(Res.plurals.corrections_count_see, count, count),
                style = Kiko.type.caption.copy(fontWeight = FontWeight.ExtraBold),
                color = c.primaryDark,
            )
        }
    }
}

private val KikoDepth4 = 4.dp

/**
 * Les têtes de la mascotte, une par ton (maquette « Une tête par ton »).
 * [Smile] est « Content », [Yay] est « Fête ».
 */
enum class KikoMascotMood { Smile, Yay, Hello, Worried, Panic, Sad, Sulk, Sleep }

/** L'axolotl des maquettes. */
@Composable
fun KikoMascot(modifier: Modifier = Modifier, size: Dp = 46.dp, mood: KikoMascotMood = KikoMascotMood.Smile) {
    Image(rememberVectorPainter(mascotVector(mood)), contentDescription = null, modifier = modifier.size(size))
}

/** Le dessin d'une humeur : sert aussi aux vignettes des notifications et aux widgets Android. */
fun mascotVector(mood: KikoMascotMood): ImageVector =
    when (mood) {
        KikoMascotMood.Smile -> MascotVectors.Smile
        KikoMascotMood.Yay -> MascotVectors.Yay
        KikoMascotMood.Hello -> MascotFaces.Hello
        KikoMascotMood.Worried -> MascotFaces.Worried
        KikoMascotMood.Panic -> MascotFaces.Panic
        KikoMascotMood.Sad -> MascotFaces.Sad
        KikoMascotMood.Sulk -> MascotFaces.Sulk
        KikoMascotMood.Sleep -> MascotFaces.Sleep
    }
