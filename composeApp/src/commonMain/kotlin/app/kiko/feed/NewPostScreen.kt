package app.kiko.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.data.FeedService
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.common_cancel
import app.kiko.resources.post_allow_corrections
import app.kiko.resources.post_allow_corrections_detail
import app.kiko.resources.post_partners_only
import app.kiko.resources.post_publish
import app.kiko.resources.post_show_on_profile
import app.kiko.resources.post_show_on_profile_detail
import app.kiko.resources.post_title
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoCircleButton
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoSwitch
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Écran Nouvelle publication : entre-deux équilibré entre un compositeur unifié fluide
 * (grande carte d'écriture avec Photo/Vocal en un clic, sans onglets rigides) et les réglages
 * structurés et lisibles de Ziko dans une carte groupée dessous.
 */
@Composable
internal fun NewPostScreen(
    feed: FeedService,
    language: String,
    prompt: String?,
    onClose: () -> Unit,
    onPublished: () -> Unit,
    authorName: String = "",
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    val draft = rememberNewPostDraft()

    KikoBackHandler(onBack = onClose)

    KikoFullScreen {
        Column(
            Modifier
                .fillMaxSize()
                .background(c.paper)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            NewPostHeader(ready = draft.ready, onClose = onClose) {
                // Sans attendre : « Publier » se grise tout de suite, un double toucher ne publie qu'une fois.
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    if (draft.publish(feed, language, prompt)) onPublished()
                }
            }
            HorizontalDivider(color = c.hair, thickness = 0.75.dp)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                prompt?.let { AnsweredPrompt(it) }
                NewPostCard(draft, authorName, language)
                draft.error?.let { KikoErrorText(it.text()) }
                NewPostOptions(draft)
            }
        }
    }
}

/** Fermer, le titre, et Publier. */
@Composable
private fun NewPostHeader(ready: Boolean, onClose: () -> Unit, onPublish: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KikoCircleButton(
            icon = KikoIcons.Close,
            contentDescription = stringResource(Res.string.common_cancel),
            onClick = onClose,
        )
        Text(
            stringResource(Res.string.post_title),
            style = Kiko.type.name,
            color = Kiko.colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        KikoButton(
            text = stringResource(Res.string.post_publish),
            onClick = onPublish,
            enabled = ready,
            size = KikoButtonSize.Small,
            keepCase = true,
        )
    }
}

/** La question du jour, si on y répond. */
@Composable
private fun AnsweredPrompt(question: String) {
    val c = Kiko.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.primaryLight)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(26.dp).clip(CircleShape).background(c.primary))
        Text(question, style = Kiko.type.captionStrong, color = c.primaryDark)
    }
}

/** Qui voit la publication, et si on peut la corriger. */
@Composable
private fun NewPostOptions(draft: NewPostDraft) {
    val hair = Kiko.colors.hair
    KikoCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            PostOptionRow(
                title = stringResource(Res.string.post_allow_corrections),
                detail = stringResource(Res.string.post_allow_corrections_detail),
                checked = draft.allowCorrections,
                onChange = { draft.allowCorrections = it },
            )
            HorizontalDivider(color = hair, thickness = 0.75.dp)
            PostOptionRow(
                title = stringResource(Res.string.post_partners_only),
                detail = null,
                checked = draft.partnersOnly,
                onChange = { draft.partnersOnly = it },
            )
            HorizontalDivider(color = hair, thickness = 0.75.dp)
            PostOptionRow(
                title = stringResource(Res.string.post_show_on_profile),
                detail = stringResource(Res.string.post_show_on_profile_detail),
                checked = draft.showOnProfile,
                onChange = { draft.showOnProfile = it },
            )
        }
    }
}

@Composable
private fun PostOptionRow(
    title: String,
    detail: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val c = Kiko.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Kiko.type.bodyStrong, color = c.ink)
            if (detail != null) {
                Text(detail, style = Kiko.type.micro, color = c.mid)
            }
        }
        KikoSwitch(checked = checked)
    }
}
