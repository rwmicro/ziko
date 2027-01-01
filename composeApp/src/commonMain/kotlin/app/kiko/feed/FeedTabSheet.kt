package app.kiko.feed

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import app.kiko.chats.CorrectSheet
import app.kiko.chats.SheetOverlay
import app.kiko.data.ChatMessage
import app.kiko.data.FeedService
import app.kiko.partners.LearningTabsSheet

/** La feuille ouverte par-dessus le fil : actions, signalement, corrections, langues. */
@Composable
internal fun BoxScope.FeedTabSheet(state: FeedUiState, vm: FeedViewModel, feed: FeedService, learningLanguage: String) {
    val open = state.sheet ?: return
    SheetOverlay(onDismiss = vm::closeSheet) {
        when (open) {
            is FeedSheet.More ->
                PostMoreSheet(
                    post = open.post,
                    onReport = { vm.openSheet(FeedSheet.Report(open.post)) },
                    onDelete = { vm.deletePost(open.post) },
                    onCancel = vm::closeSheet,
                )
            is FeedSheet.Report ->
                PostReportSheet(
                    name = open.post.authorName,
                    busy = state.busy,
                    onSend = { reason, details, block -> vm.reportPost(open.post, reason, details, block) },
                    onCancel = vm::closeSheet,
                )
            is FeedSheet.Correct ->
                CorrectSheet(
                    message =
                        ChatMessage(
                            id = open.post.id,
                            conversationId = "",
                            senderId = open.post.authorId,
                            body = open.post.body.orEmpty(),
                            createdAt = open.post.createdAt,
                        ),
                    name = open.post.authorName,
                    onSend = { corrected, note, _ -> vm.sendCorrection(open.post, corrected, note) },
                    onCancel = vm::closeSheet,
                )
            is FeedSheet.Corrections -> PostCorrectionsSheet(open.post, feed, vm::closeSheet)
            FeedSheet.AddLanguage -> LearningTabsSheet(learningLanguage, vm::closeSheet)
            is FeedSheet.ReportComment ->
                PostReportSheet(
                    name = open.comment.authorName,
                    busy = state.busy,
                    onSend = { reason, details, block ->
                        vm.reportComment(open.comment, reason, details, block)
                    },
                    onCancel = vm::closeSheet,
                )
        }
    }
}
