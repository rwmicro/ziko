@file:OptIn(
    ExperimentalTime::class,
    ExperimentalResourceApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package app.kiko.chats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import app.kiko.data.ChatMessage
import app.kiko.data.Conversation
import app.kiko.data.MessageKind
import app.kiko.data.call
import app.kiko.data.correction
import app.kiko.data.voice
import app.kiko.resources.Res
import app.kiko.resources.call_action
import app.kiko.resources.call_noted_both
import app.kiko.resources.call_planned
import app.kiko.resources.call_slot_detail
import app.kiko.resources.call_slot_past
import app.kiko.resources.call_they_propose
import app.kiko.resources.call_they_said_yes
import app.kiko.resources.call_waiting_for
import app.kiko.resources.call_works_for_me
import app.kiko.resources.call_you_propose
import app.kiko.resources.call_you_said_yes
import app.kiko.resources.chat_corrected_you
import app.kiko.resources.chat_thanks_sent
import app.kiko.resources.chat_you_corrected
import app.kiko.resources.common_loading
import app.kiko.resources.common_sending
import app.kiko.resources.msg_edit
import app.kiko.resources.msg_edited
import app.kiko.resources.msg_failed
import app.kiko.resources.msg_queued
import app.kiko.resources.msg_sheet_title
import app.kiko.resources.msg_tap_retry
import app.kiko.resources.photo_unreadable
import app.kiko.resources.registers_action
import app.kiko.resources.repeat_action
import app.kiko.resources.you
import app.kiko.ui.components.KikoCallCard
import app.kiko.ui.components.KikoCorrectionCard
import app.kiko.ui.components.KikoMessageBubble
import app.kiko.ui.components.KikoPhotoBubble
import app.kiko.ui.components.KikoPhotoGridBubble
import app.kiko.ui.components.KikoPhotoTile
import app.kiko.ui.components.KikoVoiceBubble
import app.kiko.ui.components.rememberDecodedBitmapState
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.stringResource

@Suppress("CyclomaticComplexMethod", "LongParameterList") // une bulle par type de message
@Composable
internal fun MessageItem(
    store: ChatStore,
    conv: Conversation,
    m: ChatMessage,
    zone: TimeZone,
    partnerZone: TimeZone,
    now: Instant,
    readUpTo: Instant?,
    playing: Boolean,
    onPlay: () -> Unit,
    onLongPress: () -> Unit,
    translation: MessageTranslation?,
    /** Mon message traduit avant l'envoi : ce que j'avais écrit. */
    translatedFrom: String?,
    onToggleTranslation: (() -> Unit)?,
    onCallNow: (() -> Unit)? = null,
    onThreeRegisters: ((phrase: String, correction: String?, anchorId: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    canEdit: Boolean = false,
    voice: VoiceTools? = null,
) = Box(modifier) {
    val mine = m.senderId == store.myId
    val time = when {
        m.failed -> stringResource(Res.string.msg_failed)
        m.pending -> stringResource(if (store.offline) Res.string.msg_queued else Res.string.common_sending)
        m.edited -> stringResource(Res.string.msg_edited, clockTime(m.createdAt, zone))
        else -> clockTime(m.createdAt, zone)
    }
    val read = mine && !m.pending && readUpTo != null && m.createdAt <= readUpTo
    val retry = if (m.failed) Modifier.clickable(role = Role.Button) { store.retry(m) } else Modifier

    when (m.kind) {
        MessageKind.Photo -> {
            val path = m.mediaPath.orEmpty()
            val bytes = store.media[path]
            LaunchedEffect(path) { if (path.isNotEmpty()) store.loadMedia(path) }
            val decoded = rememberDecodedBitmapState(bytes)
            val failed = path in store.mediaErrors
            KikoPhotoBubble(
                image = decoded.image,
                outgoing = mine,
                time = time,
                read = read,
                status = when {
                    failed -> stringResource(Res.string.msg_tap_retry)
                    decoded.failed -> stringResource(Res.string.photo_unreadable)
                    else -> stringResource(Res.string.common_loading)
                },
                onClick = when {
                    m.failed -> ({ store.retry(m) })
                    failed -> ({ store.loadMedia(path) })
                    else -> null
                },
            )
        }
        MessageKind.Voice -> Column {
            KikoVoiceBubble(
                durationMs = m.voice().durationMs,
                outgoing = mine,
                playing = playing,
                onToggle = onPlay,
                time = time,
                read = read,
                speed = if (voice?.slow == true) SLOW_SPEED else 1f,
                // Appui long sur un vocal de l'autre : écouter et répéter.
                modifier = if (!mine && !m.failed && m.mediaPath != null) {
                    Modifier.combinedClickable(
                        onLongClickLabel = stringResource(Res.string.repeat_action),
                        onLongClick = onLongPress,
                        onClick = {},
                    )
                } else {
                    retry
                },
            )
            if (!mine && m.mediaPath != null && voice != null) VoiceToolsRow(voice)
        }
        MessageKind.Correction -> {
            val fix = m.correction()
            if (fix == null) {
                TextBubble(m, mine, time, read, null, retry)
            } else {
                val thanked = m.id in store.thanked
                KikoCorrectionCard(
                    author = if (mine) stringResource(Res.string.you) else conv.partnerName,
                    title = stringResource(
                        if (mine) Res.string.chat_you_corrected else Res.string.chat_corrected_you,
                        conv.partnerName,
                    ),
                    original = fix.original,
                    corrected = fix.corrected,
                    changes = changedRanges(fix.original, fix.corrected),
                    explanation = fix.note,
                    important = fix.important,
                    alignEnd = !mine,
                    footer = when {
                        m.failed || m.pending -> time
                        thanked -> stringResource(Res.string.chat_thanks_sent)
                        else -> null
                    },
                    onThanks = if (!mine && !thanked) ({ store.thank(m) }) else null,
                    onThreeRegisters = if (!mine && onThreeRegisters != null) {
                        { onThreeRegisters(fix.original, fix.corrected, m.id) }
                    } else {
                        null
                    },
                    modifier = retry,
                )
            }
        }
        MessageKind.CallProposal -> {
            val call = m.call()
            val at = call?.time
            if (call == null || at == null) {
                TextBubble(m, mine, time, read, null, retry)
            } else {
                val acceptance = store.acceptance(m)
                val slotText = stringResource(
                    Res.string.call_slot_detail,
                    slotTitle(at, now, zone),
                    clockTime(at, partnerZone),
                    conv.partnerName,
                )
                when {
                    call.acceptedAt != null -> {
                        // C'est l'heure (15 minutes avant, jusqu'à la fin prévue) : on peut appeler d'ici.
                        val due = now >= at - 15.minutes && now <= at + call.minutes.minutes
                        KikoCallCard(
                            title = stringResource(Res.string.call_planned),
                            detail = slotText,
                            outgoing = mine,
                            status = if (mine) stringResource(
                                Res.string.call_you_said_yes,
                            ) else stringResource(Res.string.call_they_said_yes, conv.partnerName),
                            action = if (due && onCallNow != null && !m.pending) stringResource(
                                Res.string.call_action,
                            ) else null,
                            onAction = { onCallNow?.invoke() },
                            confirmed = true,
                            modifier = retry,
                        )
                    }
                    else -> KikoCallCard(
                        title = if (mine) {
                            stringResource(Res.string.call_you_propose, call.minutes)
                        } else {
                            stringResource(Res.string.call_they_propose, conv.partnerName, call.minutes)
                        },
                        detail = slotText,
                        outgoing = mine,
                        status = when {
                            m.failed || m.pending -> time
                            acceptance != null -> stringResource(Res.string.call_noted_both)
                            at < now -> stringResource(Res.string.call_slot_past)
                            mine -> stringResource(Res.string.call_waiting_for, conv.partnerName)
                            else -> null
                        },
                        action = if (!mine && acceptance == null && at >= now && !m.pending) stringResource(
                            Res.string.call_works_for_me,
                        ) else null,
                        onAction = { store.acceptCall(m) },
                        confirmed = acceptance != null,
                        modifier = retry,
                    )
                }
            }
        }
        MessageKind.Text -> Column {
            TextBubble(
                m, mine, time, read, translation,
                if (m.failed) {
                    retry
                } else if (!mine) {
                    // Appui long : comprendre un mot, traduire, corriger.
                    Modifier.combinedClickable(
                        onLongClickLabel = stringResource(Res.string.msg_sheet_title),
                        onLongClick = onLongPress,
                        onDoubleClick = onToggleTranslation,
                        onClick = {},
                    )
                } else if (canEdit || onThreeRegisters != null) {
                    // Appui long sur mon message : le modifier, voir les trois registres.
                    Modifier.combinedClickable(
                        onLongClickLabel = stringResource(
                            if (canEdit) Res.string.msg_edit else Res.string.registers_action,
                        ),
                        onLongClick = onLongPress,
                        onDoubleClick = onToggleTranslation,
                        onClick = {},
                    )
                } else if (onToggleTranslation != null) {
                    Modifier.combinedClickable(onDoubleClick = onToggleTranslation, onClick = {})
                } else {
                    Modifier
                },
                translated = translatedFrom != null,
            )
        }
    }
}

@Composable
internal fun TextBubble(
    m: ChatMessage,
    mine: Boolean,
    time: String,
    read: Boolean,
    translation: MessageTranslation?,
    modifier: Modifier,
    translated: Boolean = false,
) {
    KikoMessageBubble(
        text = m.body,
        outgoing = mine,
        time = time,
        read = read,
        modifier = modifier,
        below = if (translation == null && !translated) {
            null
        } else {
            {
                if (translated) TranslatedTag(outgoing = mine)
                translation?.let { BubbleTranslation(it, outgoing = mine) }
            }
        },
    )
}

/** Affiche un lot de photos consécutives du même expéditeur sous forme de mosaïque arrondie. */
@Composable
internal fun PhotoGroupItem(
    store: ChatStore,
    messages: List<ChatMessage>,
    zone: TimeZone,
    readUpTo: Instant?,
) {
    val last = messages.lastOrNull() ?: return
    val mine = last.senderId == store.myId
    val time = when {
        messages.any { it.failed } -> stringResource(Res.string.msg_failed)
        messages.any { it.pending } ->
            stringResource(if (store.offline) Res.string.msg_queued else Res.string.common_sending)
        else -> clockTime(last.createdAt, zone)
    }
    val read = mine && !last.pending && readUpTo != null && last.createdAt <= readUpTo
    val tiles = messages.map { m ->
        val path = m.mediaPath.orEmpty()
        val bytes = store.media[path]
        LaunchedEffect(path) { if (path.isNotEmpty()) store.loadMedia(path) }
        val decoded = rememberDecodedBitmapState(bytes)
        val failed = path in store.mediaErrors
        val status = when {
            failed -> stringResource(Res.string.msg_tap_retry)
            decoded.failed -> stringResource(Res.string.photo_unreadable)
            else -> stringResource(Res.string.common_loading)
        }
        val onClick: (() -> Unit)? = when {
            m.failed -> ({ store.retry(m) })
            failed -> ({ store.loadMedia(path) })
            else -> null
        }
        KikoPhotoTile(image = decoded.image, status = status, onClick = onClick)
    }
    KikoPhotoGridBubble(
        tiles = tiles,
        outgoing = mine,
        time = time,
        read = read,
    )
}

private const val SLOW_SPEED = 0.75f
