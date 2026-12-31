@file:OptIn(ExperimentalTime::class)

package app.kiko.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.AccountSanction
import app.kiko.data.HelpService
import app.kiko.data.MAX_SUPPORT_MESSAGE
import app.kiko.data.MAX_SUPPORT_SUBJECT
import app.kiko.data.SanctionKind
import app.kiko.data.SupportTicket
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.i18n.uiLanguage
import app.kiko.resources.Res
import app.kiko.resources.help_appeal
import app.kiko.resources.help_appeal_hint
import app.kiko.resources.help_appeal_send
import app.kiko.resources.help_appeal_sent
import app.kiko.resources.help_appeal_subject
import app.kiko.resources.help_appeal_waiting
import app.kiko.resources.help_bug
import app.kiko.resources.help_bug_hint
import app.kiko.resources.help_bug_note
import app.kiko.resources.help_bug_sent
import app.kiko.resources.help_decisions
import app.kiko.resources.help_email
import app.kiko.resources.help_message
import app.kiko.resources.help_my_messages
import app.kiko.resources.help_question
import app.kiko.resources.help_question_hint
import app.kiko.resources.help_question_sent
import app.kiko.resources.help_reply
import app.kiko.resources.help_sanction_ban
import app.kiko.resources.help_sanction_hide
import app.kiko.resources.help_sanction_lifted
import app.kiko.resources.help_sanction_limit
import app.kiko.resources.help_sanction_suspension
import app.kiko.resources.help_sanction_until
import app.kiko.resources.help_sanction_warning
import app.kiko.resources.help_send
import app.kiko.resources.help_subject
import app.kiko.resources.help_waiting
import app.kiko.resources.help_write
import app.kiko.resources.set_sending
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

/** L'adresse de l'équipe, la même que dans ses e-mails : elle sert aussi quand on ne peut plus se connecter. */
internal const val SUPPORT_EMAIL = "contact@ziko.help"

/**
 * Réglages › Aide et contact : les décisions sur mon compte (et comment les contester), écrire à
 * l'équipe ou signaler un problème, et les réponses reçues.
 */
@Composable
internal fun HelpContent(service: HelpService) {
    var sanctions by remember { mutableStateOf<List<AccountSanction>>(emptyList()) }
    var tickets by remember { mutableStateOf<List<SupportTicket>>(emptyList()) }
    var error by remember { mutableStateOf<UiText?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(service, reload) {
        error = null
        guarded({ error = it }) {
            sanctions = service.sanctions()
            tickets = service.tickets()
        }
    }

    KikoErrorText(error?.text())
    if (sanctions.isNotEmpty()) {
        KikoSectionLabel(stringResource(Res.string.help_decisions))
        sanctions.forEach { s ->
            SanctionCard(s, tickets.firstOrNull { it.sanctionId == s.id }, service) { reload++ }
        }
    }
    KikoSectionLabel(stringResource(Res.string.help_write))
    ContactForm(service, onSent = { reload++ })
    if (tickets.isNotEmpty()) {
        KikoSectionLabel(stringResource(Res.string.help_my_messages))
        tickets.forEach { TicketCard(it) }
    }
    SelectionContainer {
        Text(
            stringResource(Res.string.help_email, SUPPORT_EMAIL),
            style = Kiko.type.caption,
            color = Kiko.colors.mid,
        )
    }
}

@Composable
private fun ContactForm(service: HelpService, onSent: () -> Unit) {
    val scope = rememberCoroutineScope()
    val language = uiLanguage()
    var bug by rememberSaveable { mutableStateOf(false) }
    var subject by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KikoChip(stringResource(Res.string.help_question), !bug, { bug = false; sent = false })
            KikoChip(stringResource(Res.string.help_bug), bug, { bug = true; sent = false })
        }
        KikoTextField(
            subject,
            { subject = it.take(MAX_SUPPORT_SUBJECT); sent = false },
            label = stringResource(Res.string.help_subject),
        )
        KikoTextField(
            message,
            { message = it.take(MAX_SUPPORT_MESSAGE); sent = false },
            label = stringResource(Res.string.help_message),
            placeholder = stringResource(if (bug) Res.string.help_bug_hint else Res.string.help_question_hint),
            helper = if (bug) stringResource(Res.string.help_bug_note) else null,
            singleLine = false,
        )
        KikoErrorText(error?.text())
        if (sent) {
            KikoMascotNote(
                stringResource(if (bug) Res.string.help_bug_sent else Res.string.help_question_sent),
                mood = KikoMascotMood.Love,
            )
        }
        KikoButton(
            stringResource(if (sending) Res.string.set_sending else Res.string.help_send),
            {
                sending = true
                error = null
                scope.launch {
                    val done = guarded({ error = it }) {
                        if (bug) service.reportBug(subject, message) else service.contact(subject, message, language)
                    }
                    sending = false
                    if (done != null) {
                        subject = ""
                        message = ""
                        sent = true
                        onSent()
                    }
                }
            },
            Modifier.fillMaxWidth(),
            enabled = !sending && subject.isNotBlank() && message.isNotBlank(),
        )
    }
}

/** Une décision : ce qui a été décidé, pourquoi, et le bouton pour la contester une fois. */
@Composable
private fun SanctionCard(sanction: AccountSanction, appeal: SupportTicket?, service: HelpService, onSent: () -> Unit) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    val language = uiLanguage()
    val subject = stringResource(Res.string.help_appeal_subject)
    var writing by rememberSaveable(sanction.id) { mutableStateOf(false) }
    var why by rememberSaveable(sanction.id) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }

    KikoCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(sanctionLabel(sanction.kind)), style = Kiko.type.bodyStrong, color = c.ink)
            val until = sanction.endsAt?.takeUnless { sanction.lifted }?.let(::shortDate)
            Text(
                listOfNotNull(
                    sanction.at?.let(::shortDate),
                    until?.let { stringResource(Res.string.help_sanction_until, it) },
                ).joinToString(" · "),
                style = Kiko.type.micro,
                color = c.soft,
            )
            if (sanction.explanation.isNotBlank()) {
                Text(sanction.explanation, style = Kiko.type.body, color = c.mid)
            }
            KikoErrorText(error?.text())
            when {
                sanction.lifted -> KikoTag(stringResource(Res.string.help_sanction_lifted), style = KikoTagStyle.Ok)
                appeal != null && appeal.reply == null ->
                    Text(
                        stringResource(Res.string.help_appeal_waiting),
                        style = Kiko.type.captionStrong,
                        color = c.primary,
                    )
                appeal != null -> Unit // La réponse se lit plus bas, dans « Mes messages ».
                !writing ->
                    KikoButton(
                        stringResource(Res.string.help_appeal),
                        { writing = true },
                        size = KikoButtonSize.Small,
                        style = KikoButtonStyle.White,
                    )
                else -> {
                    KikoTextField(
                        why,
                        { why = it.take(MAX_SUPPORT_MESSAGE) },
                        placeholder = stringResource(Res.string.help_appeal_hint),
                        helper = stringResource(Res.string.help_appeal_sent),
                        singleLine = false,
                    )
                    KikoButton(
                        stringResource(Res.string.help_appeal_send),
                        {
                            sending = true
                            error = null
                            scope.launch {
                                val done = guarded({ error = it }) {
                                    service.contact(subject, why, language, sanction.id)
                                }
                                sending = false
                                if (done != null) onSent()
                            }
                        },
                        size = KikoButtonSize.Small,
                        enabled = !sending && why.isNotBlank(),
                    )
                }
            }
        }
    }
}

@Composable
private fun TicketCard(ticket: SupportTicket) {
    val c = Kiko.colors
    KikoCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(ticket.subject, style = Kiko.type.bodyStrong, color = c.ink)
            Text(ticket.message, style = Kiko.type.caption, color = c.mid)
            ticket.at?.let { Text(shortDate(it), style = Kiko.type.micro, color = c.soft) }
            if (ticket.reply == null) {
                Text(stringResource(Res.string.help_waiting), style = Kiko.type.captionStrong, color = c.primary)
            } else {
                Text(stringResource(Res.string.help_reply), style = Kiko.type.captionStrong, color = c.ok)
                Text(ticket.reply, style = Kiko.type.body, color = c.ink)
            }
        }
    }
}

private fun sanctionLabel(kind: SanctionKind) = when (kind) {
    SanctionKind.Warning -> Res.string.help_sanction_warning
    SanctionKind.Hide -> Res.string.help_sanction_hide
    SanctionKind.Suspension -> Res.string.help_sanction_suspension
    SanctionKind.Ban -> Res.string.help_sanction_ban
    SanctionKind.Limit -> Res.string.help_sanction_limit
}

/** « 29/12/2026 » : le même ordre en français et en indonésien. */
private fun shortDate(at: Instant): String {
    val d = at.toLocalDateTime(TimeZone.currentSystemDefault()).date
    return "${d.day.toString().padStart(2, '0')}/${d.month.number.toString().padStart(2, '0')}/${d.year}"
}
