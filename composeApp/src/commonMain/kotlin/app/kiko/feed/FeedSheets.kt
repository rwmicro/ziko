@file:OptIn(ExperimentalTime::class)

package app.kiko.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.kiko.data.FeedService
import app.kiko.data.Post
import app.kiko.data.PostComment
import app.kiko.data.PostCorrection
import app.kiko.data.PostReportReason
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.common_cancel
import app.kiko.resources.feed_corrections_empty
import app.kiko.resources.feed_corrections_title
import app.kiko.resources.feed_delete
import app.kiko.resources.feed_report
import app.kiko.resources.feed_report_block
import app.kiko.resources.feed_report_block_detail
import app.kiko.resources.feed_report_details
import app.kiko.resources.feed_report_footer
import app.kiko.resources.feed_report_hateful
import app.kiko.resources.feed_report_mockery
import app.kiko.resources.feed_report_other
import app.kiko.resources.feed_report_rules
import app.kiko.resources.feed_report_rules_title
import app.kiko.resources.feed_report_scam
import app.kiko.resources.feed_report_send
import app.kiko.resources.feed_report_sexual
import app.kiko.resources.feed_report_title
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoRadioOption
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoToggleRow
import app.kiko.ui.components.agoLabel
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlin.time.ExperimentalTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Les feuilles modales ouvertes depuis le Fil Communauté. */
internal sealed interface FeedSheet {
    data class More(val post: Post) : FeedSheet

    data class Report(val post: Post) : FeedSheet

    data class Correct(val post: Post) : FeedSheet

    data class Corrections(val post: Post) : FeedSheet

    data class ReportComment(val post: Post, val comment: PostComment) : FeedSheet

    data object AddLanguage : FeedSheet
}

@Composable
internal fun PostMoreSheet(
    post: Post,
    onReport: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    KikoSheet(post.authorName) {
        if (post.mine) {
            KikoButton(
                stringResource(Res.string.feed_delete),
                onDelete,
                Modifier.fillMaxWidth(),
                style = KikoButtonStyle.Soft,
            )
        } else {
            KikoButton(
                stringResource(Res.string.feed_report),
                onReport,
                Modifier.fillMaxWidth(),
                style = KikoButtonStyle.Soft,
                icon = KikoIcons.Flag,
            )
        }
        KikoButton(
            stringResource(Res.string.common_cancel),
            onCancel,
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
        )
    }
}

/** Signaler une publication ou un commentaire : une raison, bloquer en option, les règles du Fil. */
@Composable
internal fun PostReportSheet(
    name: String,
    busy: Boolean,
    onSend: (PostReportReason, String?, Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    val c = Kiko.colors
    var reason by remember { mutableStateOf<PostReportReason?>(null) }
    var details by remember { mutableStateOf("") }
    var block by remember { mutableStateOf(false) }
    KikoSheet(stringResource(Res.string.feed_report_title)) {
        Text(name, style = Kiko.type.bodyStrong, color = c.mid)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PostReportReason.entries.forEach { r ->
                KikoRadioOption(stringResource(reasonLabel(r)), reason == r, { reason = r })
            }
        }
        if (reason == PostReportReason.Other) {
            KikoTextField(
                details,
                { details = it },
                placeholder = stringResource(Res.string.feed_report_details),
                singleLine = false,
            )
        }
        KikoToggleRow(
            stringResource(Res.string.feed_report_block, name),
            block,
            { block = it },
            detail = stringResource(Res.string.feed_report_block_detail),
        )
        Column(
            Modifier.fillMaxWidth().background(c.tint, RoundedCornerShape(16.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(Res.string.feed_report_rules_title), style = Kiko.type.captionStrong, color = c.ink)
            Text(stringResource(Res.string.feed_report_rules), style = Kiko.type.caption, color = c.mid)
        }
        KikoButton(
            stringResource(Res.string.feed_report_send),
            { reason?.let { onSend(it, details.trim().ifEmpty { null }, block) } },
            Modifier.fillMaxWidth(),
            enabled = reason != null && !busy,
        )
        Text(stringResource(Res.string.feed_report_footer, name), style = Kiko.type.micro, color = c.soft)
        KikoButton(
            stringResource(Res.string.common_cancel),
            onCancel,
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
        )
    }
}

private fun reasonLabel(r: PostReportReason): StringResource =
    when (r) {
        PostReportReason.Mockery -> Res.string.feed_report_mockery
        PostReportReason.Hateful -> Res.string.feed_report_hateful
        PostReportReason.Sexual -> Res.string.feed_report_sexual
        PostReportReason.Scam -> Res.string.feed_report_scam
        PostReportReason.Other -> Res.string.feed_report_other
    }

/** Les corrections reçues par une publication. */
@Composable
internal fun PostCorrectionsSheet(
    post: Post,
    feed: FeedService,
    onClose: () -> Unit,
) {
    val c = Kiko.colors
    var list by remember(post.id) { mutableStateOf<List<PostCorrection>?>(null) }
    var error by remember(post.id) { mutableStateOf<UiText?>(null) }
    LaunchedEffect(post.id) { list = guarded({ error = it }) { feed.corrections(post.id) } ?: emptyList() }
    KikoSheet(stringResource(Res.string.feed_corrections_title), counter = list?.size?.toString()) {
        error?.let { KikoErrorText(it.text()) }
        list?.forEach { fix ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    listOfNotNull(fix.authorName, fix.authorCity, agoLabel(fix.createdAt)).joinToString(" · "),
                    style = Kiko.type.micro,
                    color = c.mid,
                )
                Text(
                    buildAnnotatedString {
                        withStyle(
                            SpanStyle(textDecoration = TextDecoration.LineThrough, color = c.mid),
                        ) { append(fix.original) }
                        append('\n')
                        withStyle(SpanStyle(color = c.okInk)) { append(fix.corrected) }
                    },
                    style = Kiko.type.body,
                )
                fix.note?.let { Text(it, style = Kiko.type.caption, color = c.ink) }
            }
            HorizontalDivider(color = c.hair)
        }
        if (list?.isEmpty() == true) {
            Text(stringResource(Res.string.feed_corrections_empty), style = Kiko.type.caption, color = c.soft)
        }
        KikoButton(
            stringResource(Res.string.common_cancel),
            onClose,
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
        )
    }
}
