package app.kiko.android.push

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import app.kiko.main.AppIconManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.kiko.android.MainActivity
import app.kiko.android.R
import app.kiko.notifications.MascotMood
import app.kiko.notifications.WidgetBridge
import app.kiko.ui.components.KikoMascotMood
import java.time.Instant
import kotlin.math.abs

/**
 * Construit les notifications Android à partir des données FCM (voir supabase/functions/_shared/payloads.ts).
 *
 * - Messages : MessagingStyle, avec la réponse rapide et « Marquer comme lu » (maquette 26),
 *   regroupés sous Ziko, et rangés dans la section Conversations d'Android 11+.
 * - Corrections : l'ancien texte barré, le nouveau en gras, « Merci » et « Répondre » (maquette 23).
 * - Appel qui approche et série en danger : mises à jour en direct d'Android 16 (maquette 36),
 *   avec la pastille de la barre d'état ; une notification permanente avant Android 16.
 * - Rappels : la vignette est la tête de la mascotte qui va avec le ton (`mood`), paniquée pour
 *   la série en danger.
 */
object KikoNotifier {
    const val ChannelMessages = "messages"
    const val ChannelCorrections = "corrections"
    const val ChannelCalls = "calls"
    const val ChannelReminders = "reminders"
    const val ChannelLive = "live"
    const val ChannelReactions = "reactions"
    const val ChannelTeam = "team"
    private const val Group = "app.kiko.chats"
    private const val SummaryId = 1
    private const val ReminderId = 2

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        listOf(
            NotificationChannel(
                ChannelMessages,
                context.getString(R.string.channel_messages),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.channel_messages_desc)
            },
            NotificationChannel(
                ChannelCorrections,
                context.getString(R.string.channel_corrections),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_corrections_desc)
            },
            NotificationChannel(
                ChannelCalls,
                context.getString(R.string.channel_calls),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.channel_calls_desc)
            },
            NotificationChannel(
                ChannelLive,
                context.getString(R.string.channel_live),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_live_desc)
                setSound(null, null)
            },
            NotificationChannel(
                ChannelReactions,
                context.getString(R.string.channel_reactions),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_reactions_desc)
            },
            NotificationChannel(
                ChannelTeam,
                context.getString(R.string.channel_team),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_team_desc)
            },
            NotificationChannel(
                ChannelReminders,
                context.getString(R.string.channel_reminders),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_reminders_desc)
            },
        ).forEach(manager::createNotificationChannel)
    }

    fun show(context: Context, data: Map<String, String>) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        when (data["type"]) {
            "message" -> message(context, data)
            "correction" -> correction(context, data)
            "request", "call", "call_accepted" -> simple(
                context,
                data,
                if (data["type"] == "request") ChannelMessages else ChannelCalls,
                chatId(data),
            )
            "call_soon" -> liveCall(context, data)
            "streak_risk" -> liveStreak(context, data)
            "milestone" -> milestone(context, data)
            "reengage", "anniversary", "review" -> simple(context, data, ChannelReminders, ReminderId)
            "reaction" -> simple(context, data, ChannelReactions, chatId(data) + 4)
            // Une décision, une réponse du support, une annonce, un salon, et tout type ajouté plus tard côté
            // serveur : mieux vaut une notification simple que le silence.
            else -> if (!data["title"].isNullOrBlank()) simple(context, data, ChannelTeam, data["outbox_id"].hashCode())
        }
        updateWidgets(context, data)
    }

    // ------------------------------------------------------------------ messages

    private fun message(context: Context, data: Map<String, String>) {
        val conv = data["conversation_id"] ?: return
        val name = data["sender_name"] ?: "Ziko"
        val id = chatId(data)
        val sender = person(name, data["sender_id"] ?: name)
        val style = activeStyle(context, id) ?: NotificationCompat.MessagingStyle(me(context))
        style.addMessage(
            NotificationCompat.MessagingStyle.Message(
                data["preview"] ?: data["body"].orEmpty(),
                System.currentTimeMillis(),
                sender,
            ),
        )
        pushShortcut(context, conv, name, sender)
        val builder = base(context, ChannelMessages, data)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setShortcutId(conv)
            .setGroup(Group)
            .addAction(replyAction(context, conv, name, id))
            .addAction(action(context, ActionReceiver.MarkRead, context.getString(R.string.notif_mark_read), conv, id))
        post(context, id, builder.build())
        summary(context)
    }

    /** Après une réponse depuis la notification, on l'ajoute au fil (Android l'exige pour arrêter l'attente). */
    fun replied(context: Context, conversationId: String, text: String, notificationId: Int) {
        val style = activeStyle(context, notificationId) ?: return
        style.addMessage(NotificationCompat.MessagingStyle.Message(text, System.currentTimeMillis(), null as Person?))
        val builder = NotificationCompat.Builder(context, ChannelMessages)
            .setSmallIcon(R.drawable.ic_stat_kiko)
            .setStyle(style)
            .setShortcutId(conversationId)
            .setGroup(Group)
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(openChat(context, conversationId, null, "message", notificationId))
        post(context, notificationId, builder.build())
    }

    fun replyFailed(context: Context, conversationId: String, notificationId: Int) {
        val builder = NotificationCompat.Builder(context, ChannelMessages)
            .setSmallIcon(R.drawable.ic_stat_kiko)
            .setContentTitle(context.getString(R.string.notif_reply_failed))
            .setContentText(context.getString(R.string.notif_reply_failed_body))
            .setAutoCancel(true)
            .setContentIntent(openChat(context, conversationId, null, "message", notificationId))
        post(context, notificationId, builder.build())
    }

    fun cancel(context: Context, id: Int) {
        NotificationManagerCompat.from(context).cancel(id)
    }

    private fun correction(context: Context, data: Map<String, String>) {
        val conv = data["conversation_id"] ?: return
        val name = data["sender_name"] ?: "Ziko"
        val id = chatId(data) + 1
        val text = SpannableStringBuilder().apply {
            data["original"]?.let {
                append(it, StrikethroughSpan(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                append("\n")
            }
            append(data["corrected"].orEmpty(), StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            data["note"]?.takeIf { it.isNotBlank() }?.let { append("\n").append(it) }
        }
        val builder = base(context, ChannelCorrections, data)
            .setContentText(data["corrected"])
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setLargeIcon(initials(name))
            .setGroup(Group)
            .addAction(action(context, ActionReceiver.Thank, context.getString(R.string.notif_thanks), conv, id))
            .addAction(replyAction(context, conv, name, id))
        post(context, id, builder.build())
        summary(context)
    }

    private fun simple(context: Context, data: Map<String, String>, channel: String, id: Int) {
        val builder = base(context, channel, data)
            .setStyle(NotificationCompat.BigTextStyle().bigText(data["body"]))
        // Les rappels portent la tête de la mascotte qui va avec leur ton ; le reste, l'initiale de la personne.
        val mood = MascotMood.of(data["mood"])
        if (mood != null) {
            builder.setLargeIcon(MascotBitmaps.of(mood.face))
        } else {
            (data["sender_name"] ?: data["partner_name"])?.let { builder.setLargeIcon(initials(it)) }
        }
        if (channel == ChannelReminders) builder.setCategory(NotificationCompat.CATEGORY_REMINDER)
        post(context, id, builder.build())
    }

    private fun milestone(context: Context, data: Map<String, String>) {
        val conv = data["conversation_id"] ?: return
        val days = data["streak"] ?: ""
        val id = chatId(data) + 2
        val builder = base(context, ChannelReminders, data)
            .setStyle(NotificationCompat.BigTextStyle().bigText(data["body"]))
            .setLargeIcon(flame(days))
            .addAction(
                NotificationCompat.Action.Builder(
                    0,
                    context.getString(R.string.notif_send_bravo),
                    ActionReceiver.pending(context, ActionReceiver.Bravo, conv, id, extra = days),
                ).build(),
            )
        post(context, id, builder.build())
    }

    // ------------------------------------------------------------------ en direct

    private fun liveCall(context: Context, data: Map<String, String>) {
        val conv = data["conversation_id"] ?: return
        val at = data["at"]?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: return
        val end = at + (data["minutes"]?.toIntOrNull() ?: 15) * 60_000L
        val id = (data["call_id"] ?: conv).hashCode()
        val open = openChat(context, conv, data["outbox_id"], "call_soon", id)
        val title = context.getString(
            R.string.call_with,
            data["partner_name"] ?: context.getString(R.string.your_partner),
        )
        val text = data["body"].orEmpty()
        val timeout = (end - System.currentTimeMillis()).coerceAtLeast(60_000L)
        val notification = if (Build.VERSION.SDK_INT >= 36) {
            Notification.Builder(context, ChannelLive)
                .setSmallIcon(Icon.createWithResource(context, R.drawable.ic_stat_kiko))
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .setWhen(at)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setShortCriticalText(context.getString(R.string.notif_call_short))
                .setRequestPromotedOngoing(true)
                .setCategory(Notification.CATEGORY_EVENT)
                .setTimeoutAfter(timeout)
                .addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_stat_kiko),
                        context.getString(R.string.notif_join),
                        open,
                    ).build(),
                )
                .build()
        } else {
            NotificationCompat.Builder(context, ChannelLive)
                .setSmallIcon(R.drawable.ic_stat_kiko)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .setWhen(at)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setTimeoutAfter(timeout)
                .addAction(0, context.getString(R.string.notif_join), open)
                .build()
        }
        post(context, id, notification)
    }

    private fun liveStreak(context: Context, data: Map<String, String>) {
        val conv = data["conversation_id"] ?: return
        val deadline = data["deadline"]?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
        if (deadline == null || deadline <= System.currentTimeMillis()) {
            simple(context, data, ChannelReminders, ReminderId)
            return
        }
        val id = chatId(data) + 3
        val partner = data["partner_name"] ?: context.getString(R.string.your_partner)
        val open = openChat(context, conv, data["outbox_id"], "streak_risk", id)
        val timeout = deadline - System.currentTimeMillis()
        val elapsed = (100 - timeout * 100 / (24 * 3600 * 1000L)).toInt().coerceIn(0, 100)
        val notification = if (Build.VERSION.SDK_INT >= 36) {
            Notification.Builder(context, ChannelLive)
                .setSmallIcon(Icon.createWithResource(context, R.drawable.ic_stat_kiko))
                .setContentTitle(data["title"] ?: context.getString(R.string.notif_save_streak))
                .setContentText(data["body"])
                .setLargeIcon(Icon.createWithBitmap(MascotBitmaps.of(KikoMascotMood.Panic)))
                .setContentIntent(open)
                .setOngoing(true)
                .setWhen(deadline)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setShortCriticalText(context.getString(R.string.notif_days_short, data["streak"].orEmpty()))
                .setRequestPromotedOngoing(true)
                .setStyle(
                    Notification.ProgressStyle()
                        .addProgressSegment(Notification.ProgressStyle.Segment(100).setColor(0xFFF6B93B.toInt()))
                        .setProgress(elapsed)
                        .setProgressTrackerIcon(Icon.createWithResource(context, R.drawable.ic_stat_flame)),
                )
                .setTimeoutAfter(timeout)
                .addAction(platformReplyAction(context, conv, partner, id))
                .build()
        } else {
            NotificationCompat.Builder(context, ChannelLive)
                .setSmallIcon(R.drawable.ic_stat_kiko)
                .setContentTitle(data["title"] ?: context.getString(R.string.notif_save_streak))
                .setContentText(data["body"])
                .setLargeIcon(MascotBitmaps.of(KikoMascotMood.Panic))
                .setContentIntent(open)
                .setOngoing(true)
                .setWhen(deadline)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setProgress(100, elapsed, false)
                .setTimeoutAfter(timeout)
                .addAction(replyAction(context, conv, partner, id))
                .build()
        }
        post(context, id, notification)
    }

    /** Bouton « Répondre » des notifications natives (Android 16), qui ne prennent pas NotificationCompat. */
    private fun platformReplyAction(context: Context, conv: String, partner: String, id: Int): Notification.Action {
        val input = android.app.RemoteInput.Builder(ActionReceiver.KeyReply)
            .setLabel(context.getString(R.string.notif_reply_to_hint, partner))
            .build()
        return Notification.Action.Builder(
            Icon.createWithResource(context, R.drawable.ic_stat_kiko),
            context.getString(R.string.notif_reply_to, partner),
            ActionReceiver.pending(context, ActionReceiver.Reply, conv, id, mutable = true),
        ).addRemoteInput(input).build()
    }

    // ------------------------------------------------------------------ outils

    private fun base(context: Context, channel: String, data: Map<String, String>): NotificationCompat.Builder {
        val conv = data["conversation_id"]
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_kiko)
            .setColor(0xFFC8381A.toInt())
            .setContentTitle(data["title"])
            .setContentText(data["body"])
            .setAutoCancel(true)
            .setSilent(data["quiet"] == "true")
            .setPriority(
                if (data["quiet"] == "true") NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH,
            )
        if (conv == null) builder.setContentIntent(openApp(context, data))
        if (conv != null) builder.setContentIntent(openChat(
            context,
            conv,
            data["outbox_id"],
            data["type"],
            chatId(data) + (data["type"]?.hashCode() ?: 0),
        ))
        return builder
    }

    private fun post(context: Context, id: Int, notification: Notification) {
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    private fun summary(context: Context) {
        val builder = NotificationCompat.Builder(context, ChannelMessages)
            .setSmallIcon(R.drawable.ic_stat_kiko)
            .setColor(0xFFC8381A.toInt())
            .setStyle(NotificationCompat.InboxStyle().setSummaryText("Ziko"))
            .setGroup(Group)
            .setGroupSummary(true)
            .setSilent(true)
            .setAutoCancel(true)
        post(context, SummaryId, builder.build())
    }

    fun chatId(data: Map<String, String>): Int = chatId(data["conversation_id"] ?: data["type"].orEmpty())

    fun chatId(conversationId: String): Int = (conversationId.hashCode() and 0x0FFFFFF0) + 16

    /** Sans discussion à ouvrir : l'app, et « Aide et contact » pour ce qui vient de l'équipe. */
    private fun openApp(context: Context, data: Map<String, String>): PendingIntent =
        PendingIntent.getActivity(
            context,
            data["outbox_id"].hashCode(),
            Intent(context, MainActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP,
                )
                .putExtra(MainActivity.ExtraOutbox, data["outbox_id"])
                .putExtra(MainActivity.ExtraType, data["type"]),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun openChat(context: Context, conv: String, outbox: String?, type: String?, request: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            request,
            Intent(context, MainActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP,
                )
                .putExtra(MainActivity.ExtraConversation, conv)
                .putExtra(MainActivity.ExtraOutbox, outbox)
                .putExtra(MainActivity.ExtraType, type),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun replyAction(context: Context, conv: String, name: String, id: Int): NotificationCompat.Action =
        NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.notif_reply),
            ActionReceiver.pending(context, ActionReceiver.Reply, conv, id, mutable = true),
        )
            .addRemoteInput(
                RemoteInput.Builder(ActionReceiver.KeyReply)
                    .setLabel(context.getString(R.string.notif_reply_to_hint, name)).build(),
            )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .setAllowGeneratedReplies(true)
            .build()

    private fun action(
        context: Context,
        kind: String,
        label: String,
        conv: String,
        id: Int,
    ): NotificationCompat.Action =
        NotificationCompat.Action.Builder(0, label, ActionReceiver.pending(context, kind, conv, id))
            .setSemanticAction(if (kind == ActionReceiver.MarkRead) {
                NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ
            } else {
                NotificationCompat.Action.SEMANTIC_ACTION_NONE
            })
            .setShowsUserInterface(false)
            .build()

    private fun activeStyle(context: Context, id: Int): NotificationCompat.MessagingStyle? {
        val manager = context.getSystemService(NotificationManager::class.java)
        val current = manager.activeNotifications.firstOrNull { it.id == id }?.notification ?: return null
        return NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(current)
    }

    private fun me(
        context: Context,
    ): Person = Person.Builder().setName(context.getString(R.string.me)).setKey("me").build()

    private fun person(name: String, key: String): Person =
        Person.Builder().setName(name).setKey(key).setIcon(IconCompat.createWithBitmap(initials(name))).build()

    /** Une discussion devient un raccourci : Android 11+ la range dans « Conversations ». */
    private fun pushShortcut(context: Context, conv: String, name: String, person: Person) {
        runCatching {
            val launcher = ComponentName(context.packageName, AppIconManager.current().androidAliasClass)
            ShortcutManagerCompat.pushDynamicShortcut(
                context,
                ShortcutInfoCompat.Builder(context, conv)
                    .setActivity(launcher)
                    .setShortLabel(name)
                    .setLongLived(true)
                    .setPerson(person)
                    .setIcon(IconCompat.createWithBitmap(initials(name)))
                    .setIntent(
                        Intent(context, MainActivity::class.java)
                            .setAction(Intent.ACTION_VIEW)
                            .putExtra(MainActivity.ExtraConversation, conv),
                    )
                    .build(),
            )
        }
    }

    private val tints = intArrayOf(
        0xFFF59B4B.toInt(),
        0xFF0E9594.toInt(),
        0xFFDD3F1A.toInt(),
        0xFFC98A12.toInt(),
        0xFF8C5A9E.toInt(),
        0xFF3F7CAC.toInt(),
    )

    /** L'avatar sans photo de l'app : l'initiale sur une teinte tirée du nom. */
    fun initials(name: String, size: Int = 128): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tints[abs(name.hashCode()) % tints.size] }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        paint.textSize = size * 0.45f
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText(
            name.trim().take(1).uppercase(),
            size / 2f,
            size / 2f - (paint.descent() + paint.ascent()) / 2,
            paint,
        )
        return bitmap
    }

    /** L'image des étapes de série : le chiffre sur un rond soleil. */
    private fun flame(days: String, size: Int = 160): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF6B93B.toInt() }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.color = 0xFF2A1F1A.toInt()
        paint.textSize = size * (if (days.length > 2) 0.34f else 0.44f)
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText(days, size / 2f, size / 2f - (paint.descent() + paint.ascent()) / 2, paint)
        return bitmap
    }

    /** Le widget de la discussion montre le message reçu même si l'app n'est pas ouverte. */
    private fun updateWidgets(context: Context, data: Map<String, String>) {
        val conv = data["conversation_id"] ?: return
        if (data["type"] !in setOf("message", "correction", "call", "call_accepted")) return
        val snapshot = WidgetBridge.read(context) ?: return
        val partners = snapshot.partners.map {
            if (it.conversationId == conv) {
                val preview = data["preview"] ?: it.lastMessage
                it.copy(unread = it.unread + 1, lastMessage = preview, lastMessageMine = false)
            } else {
                it
            }
        }
        val streak = snapshot.streak?.let { if (it.conversationId == conv) it.copy(waitingForMe = true) else it }
        WidgetBridge.write(
            context,
            snapshot.copy(partners = partners.sortedByDescending { it.conversationId == conv }, streak = streak),
        )
    }
}
