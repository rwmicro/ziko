package app.kiko.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.FeedService
import app.kiko.data.Post
import app.kiko.data.PostComment
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.feed_comment_delete
import app.kiko.resources.feed_comment_placeholder
import app.kiko.resources.feed_comment_report
import app.kiko.resources.feed_comments_empty
import app.kiko.resources.feed_post_title
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoChatInput
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.NameLine
import app.kiko.ui.components.agoLabel
import app.kiko.ui.components.avatarImage
import app.kiko.ui.components.guarded
import app.kiko.ui.components.rememberPhoto
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Une publication ouverte, comme un fil de réponses : la publication en haut, les commentaires
 * dessous (du plus ancien au plus récent), et le champ pour répondre en bas de l'écran.
 * On supprime les siens (et tous ceux sous sa propre publication) ; on signale ceux des autres.
 * [card] dessine la publication ; [onCountChange] garde le compteur du Fil à jour ;
 * [reloadKey] recharge la discussion (après un signalement, par exemple).
 */
@Composable
internal fun PostThread(
    post: Post,
    feed: FeedService,
    reloadKey: Int,
    onBack: () -> Unit,
    onCountChange: (Int) -> Unit,
    onReport: (PostComment) -> Unit,
    card: @Composable () -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var list by remember(post.id) { mutableStateOf<List<PostComment>?>(null) }
    var error by remember(post.id) { mutableStateOf<UiText?>(null) }
    var draft by remember(post.id) { mutableStateOf("") }
    var sending by remember(post.id) { mutableStateOf(false) }

    fun update(next: List<PostComment>) {
        list = next
        onCountChange(next.size)
    }

    LaunchedEffect(post.id, reloadKey) {
        val fresh = guarded({ error = it }) { feed.comments(post.id) }
        if (fresh != null) update(fresh) else if (list == null) list = emptyList()
    }

    fun send() {
        val text = draft.trim()
        if (text.isEmpty() || sending) return
        sending = true
        error = null
        scope.launch {
            guarded({ error = it }) { feed.comment(post.id, text) }?.let { added ->
                update(list.orEmpty() + added)
                draft = ""
            }
            sending = false
        }
    }

    // Le retour du téléphone ferme la publication, comme la flèche.
    KikoBackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().imePadding()) {
        KikoBackHeader(stringResource(Res.string.feed_post_title), onBack)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp),
        ) {
            item { card() }
            item { HorizontalDivider(color = c.hair) }
            error?.let { e -> item { KikoErrorText(e.text(), Modifier.padding(top = 12.dp)) } }
            if (list?.isEmpty() == true) {
                item {
                    Text(
                        stringResource(Res.string.feed_comments_empty),
                        style = Kiko.type.caption,
                        color = c.soft,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                }
            }
            items(list.orEmpty(), key = { it.id }) { comment ->
                Column {
                    CommentRow(
                        comment,
                        onDelete =
                            if (comment.canDelete) {
                                {
                                    scope.launch {
                                        error = null
                                        guarded({ error = it }) { feed.deleteComment(comment.id) }?.let {
                                            update(list.orEmpty().filterNot { it.id == comment.id })
                                        }
                                    }
                                }
                            } else {
                                null
                            },
                        onReport = if (!comment.mine) ({ onReport(comment) }) else null,
                    )
                    HorizontalDivider(color = c.hair)
                }
            }
        }
        HorizontalDivider(color = c.hair)
        KikoChatInput(
            value = draft,
            onValueChange = { draft = it.take(MAX_COMMENT) },
            onSend = ::send,
            placeholder = stringResource(Res.string.feed_comment_placeholder),
            grow = true,
        )
    }
}

/** Un commentaire, à la façon d'une réponse : avatar, nom, moment, texte, puis les actions. */
@Composable
private fun CommentRow(
    comment: PostComment,
    onDelete: (() -> Unit)?,
    onReport: (() -> Unit)?,
) {
    val c = Kiko.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KikoAvatar(comment.authorName, size = 40.dp, image = avatarImage(rememberPhoto(comment.authorAvatarPath)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NameLine(comment.authorName, comment.authorVerified)
                Text(agoLabel(comment.createdAt), style = Kiko.type.micro, color = c.soft)
            }
            Text(comment.body, style = Kiko.type.body, color = c.ink)
            if (onDelete != null || onReport != null) {
                Row {
                    onDelete?.let {
                        KikoLinkButton(stringResource(Res.string.feed_comment_delete), it, color = c.mid)
                    }
                    onReport?.let {
                        KikoLinkButton(stringResource(Res.string.feed_comment_report), it, color = c.mid)
                    }
                }
            }
        }
    }
}

private const val MAX_COMMENT = 1000
