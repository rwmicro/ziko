package app.kiko.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.device.LocalReducedMotion
import app.kiko.resources.Res
import app.kiko.resources.chat_add_to_notebook
import app.kiko.resources.chat_corrected_you
import app.kiko.resources.chat_important
import app.kiko.resources.chat_input_placeholder
import app.kiko.resources.chat_propose_call
import app.kiko.resources.chat_read
import app.kiko.resources.chat_send_photo
import app.kiko.resources.chat_thanks
import app.kiko.resources.chat_typing
import app.kiko.resources.chat_wants_to_talk
import app.kiko.resources.common_accept
import app.kiko.resources.common_back
import app.kiko.resources.common_more
import app.kiko.resources.common_refuse
import app.kiko.resources.common_send
import app.kiko.resources.common_voice_message
import app.kiko.resources.registers_action
import app.kiko.resources.write_help_action
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import org.jetbrains.compose.resources.stringResource

/** En-tête de discussion (`.chead`) : retour, avatar, prénom, statut, bouton d'appel. */
@Composable
fun KikoChatHeader(
    name: String,
    status: String,
    modifier: Modifier = Modifier,
    verified: Boolean = false,
    online: Boolean = false,
    /** null : la liste est à côté, il n'y a pas où revenir. */
    onBack: (() -> Unit)? = {},
    onCall: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    sky: Brush? = null,
    onDark: Boolean = false,
    /** Toucher l'avatar ou le prénom : la fiche de la personne. */
    onProfile: (() -> Unit)? = null,
    avatarPath: String? = null,
) {
    val c = Kiko.colors
    val ink = if (onDark) Color.White else c.ink
    val mid = if (onDark) Color.White.copy(alpha = 0.82f) else c.mid
    // Le fond passe sous la barre d'état : le [modifier] de l'appelant (marges système) s'applique dedans.
    Column(Modifier.fillMaxWidth().then(if (sky != null) Modifier.background(sky) else Modifier).then(modifier)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (onBack != null) {
                KikoCircleButton(
                    icon = KikoIcons.Back,
                    contentDescription = stringResource(Res.string.common_back),
                    onClick = onBack,
                    onDark = onDark,
                    size = 38.dp,
                )
            }
            Row(
                Modifier.weight(1f).then(
                    if (onProfile != null) Modifier.clickable(role = Role.Button, onClick = onProfile) else Modifier,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                KikoAvatar(name, size = 40.dp, image = rememberPhoto(avatarPath))
                Column(Modifier.weight(1f)) {
                    NameLine(name, verified, color = ink)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (online) KikoOnlineDot()
                        Text(
                            status,
                            style = Kiko.type.micro,
                            color = mid,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (onCall != null) {
                KikoCircleButton(
                    icon = KikoIcons.Phone,
                    contentDescription = stringResource(Res.string.chat_propose_call),
                    onClick = onCall,
                    onDark = onDark,
                    size = 38.dp,
                )
            }
            if (onMore != null) {
                KikoCircleButton(
                    icon = KikoIcons.More,
                    contentDescription = stringResource(Res.string.common_more),
                    onClick = onMore,
                    onDark = onDark,
                    size = 38.dp,
                )
            }
        }
        if (sky == null) KikoDivider()
    }
}

/**
 * Bulle de message. Reçue (`.mi`) : blanche bordée, coin bas gauche pincé.
 * Envoyée (`.mo`) : primaire avec tranche, coin bas droit pincé, double coche si lue.
 */
@Composable
fun KikoMessageBubble(
    text: String,
    outgoing: Boolean,
    modifier: Modifier = Modifier,
    time: String? = null,
    read: Boolean = false,
    /** Sous le texte, dans la bulle : la traduction du message. */
    below: (@Composable () -> Unit)? = null,
) {
    val c = Kiko.colors
    val shape = if (outgoing) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 5.dp, bottomStart = 18.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 5.dp)
    }
    Box(modifier.fillMaxWidth(), contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart) {
        val face = if (outgoing) {
            Modifier.relief(shape, c.primaryFill, c.primaryEdge, KikoDepth.small)
        } else {
            Modifier.background(c.surface, shape).border(1.dp, c.hair, shape)
        }
        Column(
            Modifier
                .widthIn(max = LocalKikoWindow.current.bubbleMax)
                .then(face)
                .padding(start = 13.dp, end = 11.dp, top = 9.dp, bottom = 9.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val textStyle =
                    if (outgoing) Kiko.type.bodyStrong.copy(fontWeight = FontWeight.SemiBold) else Kiko.type.body
                Text(
                    text,
                    style = textStyle,
                    color = if (outgoing) c.onPrimary else c.ink,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (time != null && below == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(bottom = 1.dp),
                    ) {
                        Text(
                            time,
                            style = Kiko.type.micro.copy(fontSize = 11.sp),
                            color = if (outgoing) c.onPrimary.copy(alpha = 0.78f) else c.soft,
                        )
                        if (outgoing && read) DoubleCheck(c.onPrimary.copy(alpha = 0.9f))
                    }
                }
            }
            if (below != null) {
                below()
                if (time != null) {
                    Row(
                        modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            time,
                            style = Kiko.type.micro.copy(fontSize = 11.sp),
                            color = if (outgoing) c.onPrimary.copy(alpha = 0.78f) else c.soft,
                        )
                        if (outgoing && read) DoubleCheck(c.onPrimary.copy(alpha = 0.9f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun DoubleCheck(color: Color) {
    Box(Modifier.size(width = 19.dp, height = 14.dp)) {
        Icon(KikoIcons.Check, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Icon(
            KikoIcons.Check,
            contentDescription = stringResource(Res.string.chat_read),
            tint = color,
            modifier = Modifier.size(14.dp).offset(x = 5.dp),
        )
    }
}

/** Pilule de date flottante dans le fil (ex. « mer. 9 déc. »). */
@Composable
fun KikoDayLabel(text: String, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = Kiko.type.micro.copy(fontWeight = FontWeight.SemiBold),
            color = c.ink.copy(alpha = 0.78f),
            modifier = Modifier
                .background(c.surface.copy(alpha = 0.94f), CircleShape)
                .border(0.75.dp, c.hair.copy(alpha = 0.8f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

private const val STILL_PHASE = 0.1f

/** Bulle entrante « en train d'écrire » façon WhatsApp : 3 points animés en vague douce. */
@Composable
fun KikoTypingIndicator(name: String, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    val label = stringResource(Res.string.chat_typing, name)
    val still = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "typing")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "typingPhase",
    )
    val shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 5.dp)
    Row(
        modifier
            .semantics { contentDescription = label }
            .clip(shape)
            .background(c.surface.copy(alpha = 0.96f), shape)
            .border(1.dp, c.hair.copy(alpha = 0.85f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        repeat(3) { index ->
            // Sans animation, les trois points restent visibles et immobiles.
            val shifted = if (still) STILL_PHASE else (phase - index * 0.18f + 1f) % 1f
            val wave = if (shifted < 0.55f) sin((shifted / 0.55f) * PI).toFloat() else 0f
            Box(
                Modifier
                    .offset(y = (-4.5f * wave).dp)
                    .size(7.dp)
                    .alpha(0.38f + 0.62f * wave)
                    .background(c.mid, CircleShape),
            )
        }
    }
}

/**
 * Carte de correction (`.fix`) : qui corrige, mention « Important », phrase fautive barrée,
 * phrase corrigée avec les passages changés surlignés en vert, explication et actions.
 * [changes] donne les passages de [corrected] à surligner ; à défaut, [highlight] en donne un.
 * Une correction reçue s'aligne à droite, sous mon message ; une correction envoyée, à gauche.
 */
@Composable
fun KikoCorrectionCard(
    author: String,
    original: String,
    corrected: String,
    modifier: Modifier = Modifier,
    highlight: String? = null,
    changes: List<IntRange> = emptyList(),
    explanation: String? = null,
    important: Boolean = false,
    title: String = stringResource(Res.string.chat_corrected_you, author),
    alignEnd: Boolean = true,
    footer: String? = null,
    onThanks: (() -> Unit)? = null,
    onSave: (() -> Unit)? = null,
    onThreeRegisters: (() -> Unit)? = null,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(17.dp)
    val ranges = changes.ifEmpty {
        val start = highlight?.let { corrected.indexOf(it) } ?: -1
        if (highlight == null || start < 0) emptyList() else listOf(start until start + highlight.length)
    }
    Box(modifier.fillMaxWidth(), contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier
                .widthIn(max = CardMax)
                .fillMaxWidth(0.8f)
                .relief(shape, c.surface, c.hair, KikoDepth.large, borderColor = c.hair)
                .padding(horizontal = 12.5.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                KikoAvatar(author, size = 18.dp)
                Text(title, style = Kiko.type.micro.copy(fontWeight = FontWeight.Bold), color = c.mid)
            }
            if (important) {
                Text(
                    stringResource(Res.string.chat_important),
                    style = Kiko.type.micro.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White,
                    modifier = Modifier.background(
                        c.error,
                        RoundedCornerShape(6.dp),
                    ).padding(horizontal = 7.dp, vertical = 1.dp),
                )
            }
            Text(
                original,
                style = Kiko.type.caption.copy(fontSize = 15.sp, textDecoration = TextDecoration.LineThrough),
                color = c.error,
            )
            Text(
                buildAnnotatedString {
                    var at = 0
                    ranges.sortedBy { it.first }.forEach { r ->
                        if (r.first < at || r.last >= corrected.length) return@forEach
                        append(corrected.substring(at, r.first))
                        withStyle(
                            SpanStyle(background = c.okLight, color = c.ok),
                        ) { append(corrected.substring(r.first, r.last + 1)) }
                        at = r.last + 1
                    }
                    append(corrected.substring(at))
                },
                style = Kiko.type.captionStrong.copy(fontSize = 15.sp),
                color = c.ink,
            )
            if (explanation != null) Text(
                explanation,
                style = Kiko.type.micro.copy(fontWeight = FontWeight.Medium),
                color = c.mid,
            )
            if (onThanks != null || onSave != null || onThreeRegisters != null || footer != null) {
                Row(
                    Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onThanks != null) ActionText(stringResource(Res.string.chat_thanks), onThanks)
                    if (onSave != null) ActionText(stringResource(Res.string.chat_add_to_notebook), onSave)
                    if (onThreeRegisters != null) ActionText(stringResource(Res.string.registers_action), onThreeRegisters)
                    if (footer != null) Text(
                        footer,
                        style = Kiko.type.micro,
                        color = c.soft,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionText(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = Kiko.type.captionStrong,
        color = Kiko.colors.primaryDark,
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
    )
}

/**
 * Demande de discussion (`.req`) : qui veut écrire, son premier message,
 * et les choix Accepter / Refuser. Bloquer et signaler restent dans le menu de l'appelant.
 */
@Composable
fun KikoChatRequestCard(
    name: String,
    message: String,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
    verified: Boolean = false,
) {
    KikoCard(modifier, color = Kiko.colors.paper) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoAvatar(name, size = 40.dp)
            Column(Modifier.weight(1f)) {
                NameLine(name, verified)
                Text(stringResource(Res.string.chat_wants_to_talk), style = Kiko.type.micro, color = Kiko.colors.mid)
            }
        }
        Text(message, style = Kiko.type.caption, color = Kiko.colors.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoButton(
                stringResource(Res.string.common_refuse),
                onDecline,
                Modifier.weight(1f),
                style = KikoButtonStyle.White,
                size = KikoButtonSize.Small,
            )
            KikoButton(
                stringResource(Res.string.common_accept),
                onAccept,
                Modifier.weight(1f),
                size = KikoButtonSize.Small,
            )
        }
    }
}

/**
 * Barre de saisie du chat, à la WhatsApp : un champ en pilule qui grandit avec le texte, avec la
 * traduction ([onHelp]) et la photo ([onAttach]) au bout ; à droite un seul bouton rond, le micro
 * quand le champ est vide ([onVoice]), l'envoi dès qu'il y a du texte.
 */
@Composable
fun KikoChatInput(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(Res.string.chat_input_placeholder),
    onVoice: (() -> Unit)? = null,
    onAttach: (() -> Unit)? = null,
    onHelp: (() -> Unit)? = null,
    /** Appui long sur le logo de traduction : changer la langue et le ton. */
    onHelpLongPress: (() -> Unit)? = null,
    /** La traduction du brouillon est en cours. */
    helpBusy: Boolean = false,
    /** Le champ grandit avec le texte, jusqu'à [GROW_MAX_LINES] lignes ; sinon une seule ligne. */
    grow: Boolean = false,
) {
    val c = Kiko.colors
    val fieldShape = RoundedCornerShape(24.dp)
    Row(
        modifier.fillMaxWidth().background(c.paper).padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (onAttach != null) {
            val photo = stringResource(Res.string.chat_send_photo)
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(c.surface)
                    .border(1.dp, c.hair, CircleShape)
                    .clickable(role = Role.Button, onClickLabel = photo, onClick = onAttach),
                contentAlignment = Alignment.Center,
            ) {
                Icon(KikoIcons.Plus, contentDescription = photo, tint = c.primaryDark, modifier = Modifier.size(22.dp))
            }
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = Kiko.type.body.copy(color = c.ink),
            cursorBrush = SolidColor(c.primary),
            maxLines = if (grow) GROW_MAX_LINES else 1,
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .background(c.surface, fieldShape)
                        .border(1.dp, c.hair, fieldShape)
                        .padding(start = 18.dp, end = 4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).padding(vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (value.isEmpty()) {
                            Text(placeholder, style = Kiko.type.body, color = c.soft, maxLines = 1)
                        }
                        inner()
                    }
                    if (onHelp != null) {
                        FieldIcon(
                            KikoIcons.Translate,
                            stringResource(Res.string.write_help_action),
                            tint = if (helpBusy) c.soft else c.primaryDark,
                            enabled = !helpBusy,
                            onLongClick = onHelpLongPress,
                            onClick = onHelp,
                        )
                    }
                }
            },
        )
        val canSend = value.isNotBlank()
        val voice = onVoice.takeIf { !canSend }
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (canSend || voice != null) c.primaryFill else c.primaryFill.copy(alpha = 0.45f))
                .clickable(enabled = canSend || voice != null, role = Role.Button, onClick = voice ?: onSend),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (voice != null) KikoIcons.Mic else KikoIcons.Send,
                contentDescription =
                    stringResource(if (voice != null) Res.string.common_voice_message else Res.string.common_send),
                tint = c.onPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** Une icône dans le champ de saisie, à droite du texte. */
@Composable
private fun FieldIcon(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(44.dp)
            .padding(2.dp)
            .clip(CircleShape)
            .combinedClickable(enabled = enabled, role = Role.Button, onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** Hauteur maximale du champ qui grandit, en lignes ; au-delà, le texte défile. */
private const val GROW_MAX_LINES = 6

/** Corrections et propositions d'appel : la largeur qu'elles ont sur un grand téléphone. */
internal val CardMax = 400.dp
