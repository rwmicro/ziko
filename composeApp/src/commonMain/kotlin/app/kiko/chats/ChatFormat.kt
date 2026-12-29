@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.runtime.Immutable
import app.kiko.data.ChatMessage
import app.kiko.data.Conversation
import app.kiko.data.ConversationStatus
import app.kiko.data.MessageKind
import app.kiko.data.callOf
import app.kiko.data.correctionOf
import app.kiko.data.voiceOf
import app.kiko.i18n.DateWords
import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.common_photo
import app.kiko.resources.common_voice_message
import app.kiko.resources.filter_all_chats
import app.kiko.resources.filter_corrections
import app.kiko.resources.filter_kept
import app.kiko.resources.filter_requests
import app.kiko.resources.filter_streaks
import app.kiko.resources.filter_unread
import app.kiko.resources.kind_call
import app.kiko.resources.kind_correction
import app.kiko.resources.msg_deleted
import app.kiko.resources.preview_call_planned
import app.kiko.resources.preview_call_proposed
import app.kiko.resources.preview_corrected_you
import app.kiko.resources.preview_mine
import app.kiko.resources.preview_new_chat
import app.kiko.resources.preview_request_sent
import app.kiko.resources.preview_voice
import app.kiko.resources.preview_wants_to_talk
import app.kiko.resources.preview_you_corrected
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource

private fun two(n: Int) = n.toString().padStart(2, '0')

/** Heure d'un message : « 22:41 ». */
fun clockTime(instant: Instant, zone: TimeZone): String {
    val t = instant.toLocalDateTime(zone)
    return "${two(t.hour)}:${two(t.minute)}"
}

/** Date à droite d'une discussion : l'heure aujourd'hui, « Hier », le jour de la semaine, puis la date. */
fun listTime(instant: Instant, now: Instant, zone: TimeZone): String {
    val day = instant.toLocalDateTime(zone).date
    val today = now.toLocalDateTime(zone).date
    return when {
        day == today -> clockTime(instant, zone)
        day == today.minus(DatePeriod(days = 1)) -> DateWords.current().yesterday
        day > today.minus(DatePeriod(days = 7)) -> DateWords.current().shortDay(day.dayOfWeek)
        else -> "${two(day.day)}/${two(day.month.ordinal + 1)}"
    }
}

/** Étiquette entre deux jours de messages : « Aujourd'hui », « Hier », « 14 novembre ». */
fun dayLabel(day: LocalDate, today: LocalDate): String {
    val w = DateWords.current()
    return when (day) {
        today -> w.today
        today.minus(DatePeriod(days = 1)) -> w.yesterday
        else -> "${day.day} ${w.month(day.month)}" + if (day.year != today.year) " ${day.year}" else ""
    }
}

/** Les messages groupés par jour, dans l'ordre. */
fun groupByDay(messages: List<ChatMessage>, zone: TimeZone): List<Pair<LocalDate, List<ChatMessage>>> =
    messages.groupBy { it.createdAt.toLocalDateTime(zone).date }.toList()

/** Ce qu'on montre d'un message qui n'est pas du texte. */
fun kindLabel(kind: MessageKind): StringResource? = when (kind) {
    MessageKind.Text -> null
    MessageKind.Photo -> Res.string.common_photo
    MessageKind.Voice -> Res.string.common_voice_message
    MessageKind.Correction -> Res.string.kind_correction
    MessageKind.CallProposal -> Res.string.kind_call
}

/** Aperçu sous le prénom dans la liste. */
fun Conversation.preview(): UiText {
    val last: Any? = kindLabel(lastMessageKind)?.ui() ?: lastMessage
    // Un texte vide : le dernier message a été supprimé.
    if (lastMessage?.isEmpty() == true && lastMessageKind == MessageKind.Text) return Res.string.msg_deleted.ui()
    return when {
        isIncomingRequest -> Res.string.preview_wants_to_talk.ui()
        last == null -> Res.string.preview_new_chat.ui()
        isOutgoingRequest -> Res.string.preview_request_sent.ui(last)
        lastMessageMine -> Res.string.preview_mine.ui(last)
        else -> last as? UiText ?: UiText.Plain(last.toString())
    }
}

/**
 * L'aperçu de la liste des discussions : ce qui s'est passé, pas seulement le type du message.
 * « T'a corrigé : … selama lima tahun », « Appel proposé : Demain · 19:00 », « Message vocal · 0:24 ».
 */
fun Conversation.listPreview(now: Instant, zone: TimeZone): UiText {
    val body = lastMessage
    val detail =
        if (isIncomingRequest || isOutgoingRequest || body == null) {
            null
        } else {
            previewDetail(lastMessageKind, body, lastMessageMine, now, zone)
        }
    return when {
        detail == null -> preview()
        lastMessageMine && lastMessageKind != MessageKind.Correction -> Res.string.preview_mine.ui(detail)
        else -> detail
    }
}

private fun previewDetail(
    kind: MessageKind,
    body: String,
    mine: Boolean,
    now: Instant,
    zone: TimeZone,
): UiText? =
    when (kind) {
        MessageKind.Correction -> correctionOf(body)?.corrected?.let {
            (if (mine) Res.string.preview_you_corrected else Res.string.preview_corrected_you).ui(it)
        }
        MessageKind.CallProposal -> callOf(body)?.let { call ->
            val title = slotTitle(call.time ?: return@let null, now, zone)
            val text =
                if (call.acceptedAt != null) Res.string.preview_call_planned else Res.string.preview_call_proposed
            text.ui(title)
        }
        MessageKind.Voice -> voiceOf(body)?.takeIf { it.durationMs > 0 }?.let {
            Res.string.preview_voice.ui(voiceDuration(it.durationMs))
        }
        else -> null
    }

/** Un message en une ligne : dans une citation, ou parmi les messages gardés. */
internal fun ChatMessage.snippet(now: Instant, zone: TimeZone): UiText = when (kind) {
    MessageKind.Text -> if (deleted) Res.string.msg_deleted.ui() else UiText.Plain(body)
    MessageKind.Correction -> correctionOf(body)?.let { UiText.Plain(it.corrected) }
    else -> previewDetail(kind, body, mine = false, now, zone)
} ?: kindLabel(kind)?.ui() ?: UiText.Plain(body)

/** Durée d'un vocal : « 0:07 ». */
fun voiceDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 60}:${two((s % 60).toInt())}"
}

/** Les mots d'une phrase, avec leur place dans le texte. */
fun words(text: String): List<Pair<String, IntRange>> =
    Regex("\\S+").findAll(text).map { it.value to it.range }.toList()

/**
 * Les passages de [corrected] qui changent par rapport à [original], mot à mot
 * (plus longue sous-suite commune). Des mots changés côte à côte forment un seul passage.
 */
fun changedRanges(original: String, corrected: String): List<IntRange> {
    // La ponctuation collée au mot ne compte pas : « itu » et « itu. » sont le même mot.
    fun bare(w: String) = w.trim { !it.isLetterOrDigit() }.ifEmpty { w }
    val a = words(original).map { bare(it.first) }
    val b = words(corrected).map { bare(it.first) to it.second }
    val n = a.size
    val m = b.size
    val lcs = Array(n + 1) { IntArray(m + 1) }
    for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
        lcs[i][j] = if (a[i] == b[j].first) lcs[i + 1][j + 1] + 1 else maxOf(lcs[i + 1][j], lcs[i][j + 1])
    }
    val kept = BooleanArray(m)
    var i = 0
    var j = 0
    while (i < n && j < m) {
        when {
            a[i] == b[j].first -> { kept[j] = true; i++; j++ }
            lcs[i + 1][j] >= lcs[i][j + 1] -> i++
            else -> j++
        }
    }
    val ranges = mutableListOf<IntRange>()
    for (k in 0 until m) {
        if (kept[k]) continue
        val r = b[k].second
        val prev = ranges.lastOrNull()
        if (prev != null && k > 0 && !kept[k - 1]) ranges[ranges.lastIndex] = prev.first..r.last else ranges += r
    }
    return ranges
}

/** Remplace le mot n° [index] de [text] par [replacement], sans toucher au reste. */
fun replaceWord(text: String, index: Int, replacement: String): String {
    val w = words(text).getOrNull(index) ?: return text
    return text.substring(0, w.second.first) + replacement + text.substring(w.second.last + 1)
}

/**
 * Créneaux d'appel proposés (maquette 19) : un par jour, à une heure de veille pour les deux
 * (8 h à 22 h de chaque côté), en commençant par les soirées.
 */
fun callSlots(now: Instant, mine: TimeZone, theirs: TimeZone, count: Int = 3): List<Instant> {
    val preferred = listOf(20, 21, 19, 18, 12, 13, 11, 10, 9, 8, 14, 15, 16, 17)
    val today = now.toLocalDateTime(mine).date
    val slots = mutableListOf<Instant>()
    for (d in 0 until 14) {
        val day = today.plus(DatePeriod(days = d))
        val pick = preferred.asSequence()
            .map { LocalDateTime(day, LocalTime(it, 0)).toInstant(mine) }
            .firstOrNull { at -> at > now + 30.minutes && at.toLocalDateTime(theirs).hour in 8..21 }
        if (pick != null) slots += pick
        if (slots.size == count) break
    }
    return slots
}

/** « Ce soir · 20:00 », « Demain · 11:00 », « Jeudi · 21:00 », « 2 décembre · 9:00 ». */
fun slotTitle(at: Instant, now: Instant, zone: TimeZone): String {
    val t = at.toLocalDateTime(zone)
    val today = now.toLocalDateTime(zone).date
    val w = DateWords.current()
    val day = when {
        t.date == today && t.hour >= 18 -> w.tonight
        t.date == today -> w.today
        t.date == today.plus(DatePeriod(days = 1)) -> w.tomorrow
        t.date < today.plus(DatePeriod(days = 7)) -> w.longDay(t.date.dayOfWeek)
        else -> "${t.date.day} ${w.month(t.date.month)}"
    }
    return "$day · ${clockTime(at, zone)}"
}

/** Un élément affiché dans un jour de discussion : un message isolé ou une mosaïque de photos consécutives. */
@Immutable
sealed interface ChatFeedItem {
    val key: String

    @Immutable
    data class Single(val message: ChatMessage) : ChatFeedItem {
        override val key: String get() = message.id
    }

    @Immutable
    data class PhotoGroup(val messages: List<ChatMessage>) : ChatFeedItem {
        override val key: String get() = "photos-${messages.first().id}"
    }
}

/**
 * Regroupe les photos consécutives envoyées par la même personne à moins de 2 minutes d'écart
 * pour les afficher dans une grille/mosaïque arrondie.
 */
fun groupChatItems(messages: List<ChatMessage>): List<ChatFeedItem> {
    val out = mutableListOf<ChatFeedItem>()
    var i = 0
    while (i < messages.size) {
        val batch = collectPhotoBatch(messages, i)
        out += if (batch.size > 1) ChatFeedItem.PhotoGroup(batch) else ChatFeedItem.Single(messages[i])
        i += batch.size.coerceAtLeast(1)
    }
    return out
}

/**
 * La place d'un message dans la liste affichée : l'introduction, puis pour chaque jour son étiquette
 * et ses éléments. Null s'il n'y est pas.
 */
internal fun feedIndexOf(days: List<List<ChatFeedItem>>, messageId: String): Int? {
    var index = 1
    days.forEach { items ->
        index++
        items.forEach { item ->
            val here = when (item) {
                is ChatFeedItem.Single -> item.message.id == messageId
                is ChatFeedItem.PhotoGroup -> item.messages.any { it.id == messageId }
            }
            if (here) return index
            index++
        }
    }
    return null
}

/** Mon texte, parti, il y a moins d'une heure. Le serveur a le dernier mot. */
internal fun ChatMessage.canStillEdit(myId: String?, now: Instant): Boolean =
    senderId != null && senderId == myId && kind == MessageKind.Text &&
        !deleted && !pending && !failed && now - createdAt < EDIT_WINDOW

private val EDIT_WINDOW = 60.minutes

private fun collectPhotoBatch(messages: List<ChatMessage>, start: Int): List<ChatMessage> {
    val first = messages[start]
    if (first.kind != MessageKind.Photo) return emptyList()
    val batch = mutableListOf(first)
    var j = start + 1
    while (j < messages.size) {
        val next = messages[j]
        val prev = batch.last()
        val sameSender = next.senderId == prev.senderId
        val closeInTime = (next.createdAt - prev.createdAt).absoluteValue <= 2.minutes
        if (next.kind != MessageKind.Photo || !sameSender || !closeInTime) break
        batch += next
        j++
    }
    return batch
}

/**
 * Filtres en haut de la liste (maquette 14). Les demandes reçues n'y sont pas : elles passent
 * par la ligne « Demandes », qui ouvre [Requests].
 */
enum class ChatFilter(val label: StringResource) {
    All(Res.string.filter_all_chats),
    Unread(Res.string.filter_unread),
    Corrections(Res.string.filter_corrections),
    Streaks(Res.string.filter_streaks),

    /** Les messages que je garde, pas des discussions. */
    Kept(Res.string.filter_kept),
    Requests(Res.string.filter_requests),
    ;

    companion object {
        /** Les pastilles affichées. */
        val chips = listOf(All, Unread, Corrections, Streaks, Kept)
    }
}

fun List<Conversation>.filtered(filter: ChatFilter, query: String): List<Conversation> {
    val q = query.trim()
    return filter { c ->
        val byFilter = when (filter) {
            ChatFilter.All -> !c.isIncomingRequest
            ChatFilter.Unread -> c.unread > 0
            ChatFilter.Corrections -> c.lastMessageKind == MessageKind.Correction
            ChatFilter.Streaks -> c.status == ConversationStatus.Accepted && c.streak > 0
            ChatFilter.Kept -> false
            ChatFilter.Requests -> c.isIncomingRequest
        }
        byFilter && (q.isEmpty() || c.partnerName.contains(q, ignoreCase = true) || (c.lastMessage?.contains(q, ignoreCase = true) ?: false))
    }
}
