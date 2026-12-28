@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.kiko.data.ChatBackground
import app.kiko.data.ChatMessage
import app.kiko.data.CorrectionPayload
import app.kiko.data.GoldenSlotResult
import app.kiko.data.GoldenSlotService
import app.kiko.data.ReportReason
import app.kiko.resources.Res
import app.kiko.resources.bg_auto
import app.kiko.resources.bg_same_for_both
import app.kiko.resources.call_no_slot
import app.kiko.resources.call_now
import app.kiko.resources.call_other_time
import app.kiko.resources.call_pick_later
import app.kiko.resources.call_sheet_minutes
import app.kiko.resources.call_slots_note
import app.kiko.resources.golden_duration_badge
import app.kiko.resources.golden_edit_availability
import app.kiko.resources.golden_loading
import app.kiko.resources.chat_background
import app.kiko.resources.chat_block_name
import app.kiko.resources.chat_confirm_block_name
import app.kiko.resources.chat_propose_call
import app.kiko.resources.chat_report_name
import app.kiko.resources.common_apply
import app.kiko.resources.common_cancel
import app.kiko.resources.common_report
import app.kiko.resources.common_send
import app.kiko.resources.correct_back_to_words
import app.kiko.resources.correct_name_wrote
import app.kiko.resources.correct_note
import app.kiko.resources.correct_nothing
import app.kiko.resources.correct_rewrite_all
import app.kiko.resources.correct_rewrite_hint
import app.kiko.resources.correct_send_count
import app.kiko.resources.correct_tap_word
import app.kiko.resources.correct_title
import app.kiko.resources.msg_edit
import app.kiko.resources.msg_edit_detail
import app.kiko.resources.msg_edit_save
import app.kiko.resources.msg_mine_title
import app.kiko.resources.registers_action
import app.kiko.resources.report_also_block
import app.kiko.resources.report_anonymous
import app.kiko.resources.report_details
import app.kiko.resources.tag_grammar
import app.kiko.resources.tag_natural
import app.kiko.resources.tag_spelling
import app.kiko.resources.time_at
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCheckRow
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoMenuRow
import app.kiko.ui.components.KikoRadioOption
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoSlotOption
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoWordChip
import app.kiko.ui.components.LocalKikoSheetHost
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.components.LocalSheetIsDialog
import app.kiko.ui.theme.Kiko
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Les feuilles du chat, une à la fois. */
internal sealed interface ChatSheet {
    data object More : ChatSheet
    data object Background : ChatSheet
    data object Report : ChatSheet
    data object Call : ChatSheet
    data object Availability : ChatSheet
    data class Correct(val message: ChatMessage) : ChatSheet
    /** Appui long sur un message de l'autre : mots, traduction, correction. */
    data class Message(val message: ChatMessage) : ChatSheet
    /** Appui long sur mon message : le modifier, ou trois façons de le dire. */
    data class Mine(val message: ChatMessage) : ChatSheet
    data class Edit(val message: ChatMessage) : ChatSheet
    /** Écouter et répéter un vocal de l'autre. */
    data class Repeat(val message: ChatMessage) : ChatSheet
    /** L'aide à l'écriture. */
    data object WriteHelp : ChatSheet
    /** Trois façons de le dire (soigné, oral, potes). */
    data class ThreeRegisters(
        val phrase: String,
        val nativeCorrection: String?,
        val anchorId: String,
    ) : ChatSheet
}

/** Voile et feuille du bas (au centre sur tablette) ; toucher le voile ferme. */
@Composable
internal fun BoxScope.SheetOverlay(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val host = LocalKikoSheetHost.current
    if (host != null) host.Show { SheetInPlace(onDismiss, content) } else SheetInPlace(onDismiss, content)
}

@Composable
private fun BoxScope.SheetInPlace(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val dialog = LocalKikoWindow.current.isTablet
    // Le retour du téléphone ferme la feuille avant l'écran qui est dessous.
    KikoBackHandler(onBack = onDismiss)
    Box(
        Modifier
            .matchParentSize()
            .background(Color.Black.copy(alpha = 0.38f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    )
    // La feuille garde ses touchers : un toucher dans un blanc ne doit pas fermer par le voile.
    val place =
        if (dialog) {
            Modifier
                .align(Alignment.Center)
                .safeDrawingPadding()
                .padding(24.dp)
                .widthIn(max = DialogWidth)
                .fillMaxWidth()
                .clip(DialogShape)
                .background(Kiko.colors.paper)
        } else {
            // Téléphone couché : la feuille reste en bas, sans s'étirer d'un bord à l'autre.
            Modifier.align(Alignment.BottomCenter).widthIn(max = BottomSheetWidth).fillMaxWidth()
        }
    Column(
        place.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
    ) {
        CompositionLocalProvider(LocalSheetIsDialog provides dialog, content = content)
        if (!dialog) {
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .background(Kiko.colors.paper)
                    .windowInsetsBottomHeight(WindowInsets.safeDrawing),
            )
        }
    }
}

private val DialogWidth = 520.dp
private val BottomSheetWidth = 640.dp
private val DialogShape = RoundedCornerShape(32.dp)

private val SheetModifier = Modifier.heightIn(max = 640.dp)

/** Menu « … » de l'en-tête : fond, signaler, bloquer. */
@Composable
internal fun MoreSheet(
    name: String,
    background: ChatBackground?,
    onBackground: () -> Unit,
    onReport: () -> Unit,
    onBlock: () -> Unit,
) {
    var confirmBlock by remember { mutableStateOf(false) }
    KikoSheet(name) {
        Column {
            if (background != null) {
                KikoMenuRow(
                    stringResource(Res.string.chat_background),
                    icon = KikoIcons.Palette,
                    value = stringResource(background.label),
                    onClick = onBackground,
                )
            }
            KikoMenuRow(
                stringResource(Res.string.chat_report_name, name),
                icon = KikoIcons.Flag,
                destructive = true,
                onClick = onReport,
            )
            KikoMenuRow(
                stringResource(
                    if (confirmBlock) Res.string.chat_confirm_block_name else Res.string.chat_block_name,
                    name,
                ),
                icon = KikoIcons.Block,
                destructive = true,
                onClick = { if (confirmBlock) onBlock() else confirmBlock = true },
            )
        }
    }
}

/** Ce que je peux faire d'un message que je viens d'envoyer. */
@Composable
internal fun MyMessageSheet(onEdit: () -> Unit, onThreeRegisters: (() -> Unit)?) {
    KikoSheet(stringResource(Res.string.msg_mine_title)) {
        Column {
            KikoMenuRow(
                stringResource(Res.string.msg_edit),
                icon = KikoIcons.Pencil,
                value = stringResource(Res.string.msg_edit_detail),
                onClick = onEdit,
            )
            if (onThreeRegisters != null) {
                KikoMenuRow(
                    stringResource(Res.string.registers_action),
                    icon = KikoIcons.Lightbulb,
                    onClick = onThreeRegisters,
                )
            }
        }
    }
}

@Composable
internal fun EditMessageSheet(text: String, maxLength: Int, onSave: (String) -> Unit) {
    var draft by remember { mutableStateOf(text) }
    KikoSheet(stringResource(Res.string.msg_edit), SheetModifier.verticalScroll(rememberScrollState())) {
        KikoTextField(draft, { draft = it.take(maxLength) }, Modifier.fillMaxWidth(), singleLine = false)
        KikoButton(
            stringResource(Res.string.msg_edit_save),
            { onSave(draft) },
            Modifier.fillMaxWidth(),
            enabled = draft.isNotBlank() && draft.trim() != text.trim(),
        )
    }
}

/** Changer le fond (maquette 17) : choisi ici, vu des deux côtés. */
@Composable
internal fun BackgroundSheet(
    name: String,
    current: ChatBackground,
    period: SkyPeriod,
    busy: Boolean,
    onApply: (ChatBackground) -> Unit,
    onCancel: () -> Unit,
) {
    var choice by remember(current) { mutableStateOf(current) }
    val c = Kiko.colors
    KikoSheet(stringResource(Res.string.chat_background), SheetModifier.verticalScroll(rememberScrollState())) {
        ChatBackground.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { bg ->
                    val selected = bg == choice
                    Column(
                        Modifier.weight(1f).clickable(role = Role.RadioButton) { choice = bg },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val shape = RoundedCornerShape(14.dp)
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(shape)
                                .background(c.paper)
                                .border(if (selected) 3.dp else 2.dp, if (selected) c.primary else c.hair, shape),
                        ) {
                            ChatBackdrop(
                                background = bg,
                                period = period,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(if (selected) 3.dp else 2.dp)
                                    .clip(RoundedCornerShape(11.dp)),
                            )
                            if (bg == ChatBackground.Sky) {
                                Text(
                                    stringResource(Res.string.bg_auto),
                                    style = Kiko.type.micro,
                                    color = c.ink,
                                    modifier = Modifier.padding(
                                        6.dp,
                                    ).background(c.surface, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp),
                                )
                            }
                        }
                        Text(
                            stringResource(bg.label),
                            style = Kiko.type.micro,
                            color = if (selected) c.primaryDark else c.mid,
                        )
                    }
                }
            }
        }
        KikoMascotNote(stringResource(Res.string.bg_same_for_both, name))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoButton(
                stringResource(Res.string.common_cancel),
                onCancel,
                Modifier.weight(1f),
                style = KikoButtonStyle.White,
            )
            KikoButton(
                stringResource(Res.string.common_apply),
                { onApply(choice) },
                Modifier.weight(1f),
                enabled = !busy,
            )
        }
    }
}

/** Signaler (maquette 15) : un motif, un mot facultatif, et bloquer dans la foulée. */
@Composable
internal fun ReportSheet(
    name: String,
    busy: Boolean,
    onSend: (ReportReason, String, Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    var reason by remember { mutableStateOf<ReportReason?>(null) }
    var details by remember { mutableStateOf("") }
    var alsoBlock by remember { mutableStateOf(true) }
    KikoSheet(stringResource(Res.string.chat_report_name, name), SheetModifier.verticalScroll(rememberScrollState())) {
        Text(
            stringResource(Res.string.report_anonymous),
            style = Kiko.type.caption,
            color = Kiko.colors.mid,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportReason.entries.forEach { r ->
                KikoRadioOption(stringResource(r.label), selected = reason == r, onClick = { reason = r })
            }
        }
        KikoTextField(
            details,
            { details = it.take(1000) },
            placeholder = stringResource(Res.string.report_details),
            singleLine = false,
        )
        KikoCheckRow(alsoBlock, { alsoBlock = it }, stringResource(Res.string.report_also_block, name))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoButton(
                stringResource(Res.string.common_cancel),
                onCancel,
                Modifier.weight(1f),
                style = KikoButtonStyle.White,
            )
            KikoButton(
                stringResource(Res.string.common_report),
                { reason?.let { onSend(it, details, alsoBlock) } },
                Modifier.weight(1f),
                enabled = reason != null && !busy,
            )
        }
    }
}

/** Proposer un appel (maquette 19) : créneaux dorés calculés + choisis par l'IA, sinon repli local. */
@Composable
internal fun CallSheet(
    name: String,
    now: Instant,
    mine: TimeZone,
    theirs: TimeZone,
    onSend: (Instant, Int) -> Unit,
    onCancel: () -> Unit,
    onCallNow: (() -> Unit)? = null,
    partnerId: String? = null,
    uiLanguage: String = "fr",
    goldenService: GoldenSlotService? = null,
    onEditAvailability: (() -> Unit)? = null,
) {
    var page by remember { mutableIntStateOf(0) }
    var goldenLoading by remember(partnerId) {
        mutableStateOf(goldenService != null && partnerId != null)
    }
    var goldenResult by remember(partnerId) { mutableStateOf<GoldenSlotResult?>(null) }

    LaunchedEffect(partnerId, goldenService, uiLanguage) {
        if (goldenService == null || partnerId == null) return@LaunchedEffect
        goldenLoading = true
        goldenResult = runCatching {
            goldenService.suggestGoldenSlots(partnerId, uiLanguage)
        }.getOrNull()
        goldenLoading = false
    }

    val goldenChoices = remember(goldenResult) {
        val res = goldenResult ?: return@remember emptyList()
        val byId = res.slots.associateBy { it.slotId }
        res.choix.mapNotNull { choice ->
            val slot = byId[choice.id] ?: return@mapNotNull null
            val instant = runCatching { Instant.parse(slot.startsAt) }.getOrNull() ?: return@mapNotNull null
            Triple(instant, choice.dureeMin, choice.raison)
        }
    }

    val fallbackAll = remember(now.epochSeconds / 60) { callSlots(now, mine, theirs, count = 9) }
    val fallbackSlots = fallbackAll.drop(page * 3).take(3).ifEmpty { fallbackAll.take(3) }
    val useGolden = goldenChoices.isNotEmpty()
    val emptyConseil = goldenResult?.takeIf { it.choix.isEmpty() }?.conseil

    var choice by remember(page, goldenChoices) {
        mutableStateOf(
            if (useGolden) goldenChoices.firstOrNull()?.let { it.first to it.second }
            else fallbackSlots.firstOrNull()?.let { it to 15 },
        )
    }

    KikoSheet(
        stringResource(Res.string.chat_propose_call),
        SheetModifier.verticalScroll(rememberScrollState()),
        counter = stringResource(Res.string.call_sheet_minutes),
    ) {
        if (onCallNow != null) {
            KikoButton(
                stringResource(Res.string.call_now),
                onCallNow,
                Modifier.fillMaxWidth(),
                style = KikoButtonStyle.Sun,
                icon = KikoIcons.Phone,
            )
            Text(stringResource(Res.string.call_pick_later), style = Kiko.type.caption, color = Kiko.colors.mid)
        }
        when {
            goldenLoading -> KikoMascotNote(stringResource(Res.string.golden_loading))
            emptyConseil != null -> KikoMascotNote(emptyConseil)
            else -> KikoMascotNote(stringResource(Res.string.call_slots_note, name))
        }
        if (!goldenLoading && emptyConseil == null) {
            if (useGolden) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    goldenChoices.forEach { (at, minutes, raison) ->
                        val title = "${slotTitle(at, now, mine)} · ${stringResource(Res.string.golden_duration_badge, minutes)}"
                        val detail = "${stringResource(Res.string.time_at, clockTime(at, theirs), name)} — $raison"
                        KikoSlotOption(
                            title = title,
                            detail = detail,
                            selected = choice?.first == at && choice?.second == minutes,
                            onClick = { choice = at to minutes },
                        )
                    }
                }
            } else {
                if (fallbackSlots.isEmpty()) {
                    Text(stringResource(Res.string.call_no_slot), style = Kiko.type.caption, color = Kiko.colors.mid)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    fallbackSlots.forEach { at ->
                        KikoSlotOption(
                            title = slotTitle(at, now, mine),
                            detail = stringResource(Res.string.time_at, clockTime(at, theirs), name),
                            selected = choice?.first == at,
                            onClick = { choice = at to 15 },
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!useGolden) {
                KikoButton(
                    stringResource(Res.string.call_other_time),
                    { page = if ((page + 1) * 3 < fallbackAll.size) page + 1 else 0 },
                    Modifier.weight(1f),
                    style = KikoButtonStyle.White,
                    enabled = fallbackAll.size > 3,
                )
            }
            KikoButton(
                stringResource(Res.string.common_send),
                { choice?.let { (at, mins) -> onSend(at, mins) } },
                Modifier.weight(1f),
                enabled = choice != null && !goldenLoading,
            )
        }
        if (onEditAvailability != null) {
            KikoLinkButton(
                stringResource(Res.string.golden_edit_availability),
                onEditAvailability,
                Modifier.align(Alignment.CenterHorizontally),
                color = Kiko.colors.ink,
            )
        }
        KikoLinkButton(
            stringResource(Res.string.common_cancel),
            onCancel,
            Modifier.align(Alignment.CenterHorizontally),
            color = Kiko.colors.mid,
        )
    }
}

private val CorrectionTags = listOf(
    CorrectionPayload.TagGrammar to Res.string.tag_grammar,
    CorrectionPayload.TagSpelling to Res.string.tag_spelling,
    CorrectionPayload.TagNatural to Res.string.tag_natural,
)

/**
 * Corriger au toucher (maquette 18) : on touche un mot pour le remplacer, ou on réécrit la phrase.
 * Pas de points à gagner : juste aider l'autre.
 */
@Composable
internal fun CorrectSheet(
    message: ChatMessage,
    name: String,
    onSend: (String, String, List<String>) -> Unit,
    onCancel: () -> Unit,
) {
    val c = Kiko.colors
    val original = message.body
    val tokens = remember(original) { words(original) }
    val replacements = remember(message.id) { mutableStateMapOf<Int, String>() }
    var open by remember(message.id) { mutableStateOf<Int?>(null) }
    var rewrite by remember(message.id) { mutableStateOf<String?>(null) }
    var note by remember(message.id) { mutableStateOf("") }
    val tags = remember(message.id) { mutableStateMapOf<String, Boolean>() }

    val corrected = rewrite ?: tokens.indices.reversed().fold(original) { text, i ->
        val r = replacements[i]
        if (r == null || r == tokens[i].first) text else replaceWord(text, i, r)
    }.replace(Regex(" {2,}"), " ").trim()
    val count = if (rewrite != null) changedRanges(
        original,
        corrected,
    ).size else replacements.count { (i, r) -> r != tokens.getOrNull(i)?.first }

    KikoSheet(stringResource(Res.string.correct_title), SheetModifier.verticalScroll(rememberScrollState())) {
        Text(
            stringResource(if (rewrite == null) Res.string.correct_tap_word else Res.string.correct_rewrite_hint),
            style = Kiko.type.caption,
            color = c.mid,
        )
        Column(
            Modifier.fillMaxWidth().background(
                c.surface,
                RoundedCornerShape(17.dp),
            ).border(2.dp, c.hair, RoundedCornerShape(17.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                KikoAvatar(name, size = 20.dp)
                Text(stringResource(Res.string.correct_name_wrote, name), style = Kiko.type.micro, color = c.mid)
            }
            if (rewrite == null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tokens.forEachIndexed { i, (word, _) ->
                        KikoWordChip(
                            word,
                            onClick = { open = if (open == i) null else i },
                            replacement = replacements[i],
                            selected = open == i,
                        )
                    }
                }
            } else {
                Text(
                    original,
                    style = Kiko.type.caption.copy(textDecoration = TextDecoration.LineThrough),
                    color = c.error,
                )
            }
        }

        val index = open
        if (rewrite == null && index != null && index in tokens.indices) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tokens[index].first,
                    style = Kiko.type.bodyStrong.copy(textDecoration = TextDecoration.LineThrough),
                    color = c.error,
                )
                KikoTextField(
                    replacements[index] ?: tokens[index].first,
                    { replacements[index] = it.take(80) },
                    Modifier.weight(1f),
                    placeholder = stringResource(Res.string.correct_nothing),
                )
            }
        }
        if (rewrite != null) {
            KikoTextField(rewrite.orEmpty(), { rewrite = it.take(4000) }, singleLine = false)
        }
        KikoLinkButton(
            stringResource(if (rewrite == null) Res.string.correct_rewrite_all else Res.string.correct_back_to_words),
            {
                rewrite = if (rewrite == null) corrected else null
                open = null
            },
            color = c.primaryDark,
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CorrectionTags.forEach { (tag, label) ->
                KikoChip(
                    stringResource(label),
                    selected = tags[tag] == true,
                    onClick = { tags[tag] = tags[tag] != true },
                )
            }
        }
        KikoTextField(
            note,
            { note = it.take(280) },
            placeholder = stringResource(Res.string.correct_note),
            singleLine = false,
        )

        KikoButton(
            if (count == 0) stringResource(
                Res.string.common_send,
            ) else pluralStringResource(Res.plurals.correct_send_count, count, count),
            { onSend(corrected, note, tags.filterValues { it }.keys.toList()) },
            Modifier.fillMaxWidth(),
            enabled = count > 0 && corrected.isNotBlank() && corrected != original,
        )
        KikoLinkButton(
            stringResource(Res.string.common_cancel),
            onCancel,
            Modifier.align(Alignment.CenterHorizontally),
            color = c.mid,
        )
    }
}
