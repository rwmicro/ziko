@file:OptIn(ExperimentalTime::class)

package app.kiko.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.data.NoteSummary
import app.kiko.data.NoteTopic
import app.kiko.data.Post
import app.kiko.data.PostKind
import app.kiko.learn.BookmarkButton
import app.kiko.learn.LocalBookmarks
import app.kiko.partners.countryFlag
import app.kiko.resources.Res
import app.kiko.resources.common_more
import app.kiko.resources.feed_correct
import app.kiko.resources.feed_first_greet
import app.kiko.resources.feed_first_notebook_message
import app.kiko.resources.feed_first_notebook_title
import app.kiko.resources.feed_first_progress
import app.kiko.resources.feed_first_step_answer
import app.kiko.resources.feed_first_step_greet
import app.kiko.resources.feed_first_step_profile
import app.kiko.resources.feed_first_title
import app.kiko.resources.feed_note_minutes
import app.kiko.resources.feed_note_reviewed
import app.kiko.resources.feed_partners_online
import app.kiko.resources.feed_partners_online_detail
import app.kiko.resources.note_topic_culture
import app.kiko.resources.note_topic_expressions
import app.kiko.resources.note_topic_grammar
import app.kiko.resources.note_topic_pronunciation
import app.kiko.resources.note_topic_vocabulary
import app.kiko.resources.post_show_original
import app.kiko.resources.post_translate
import app.kiko.resources.post_translate_failed
import app.kiko.resources.post_translating
import app.kiko.resources.unlock_message
import app.kiko.resources.unlock_title
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLevelBadge
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoStep
import app.kiko.ui.components.KikoStepList
import app.kiko.ui.components.KikoStepState
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoVerifiedBadge
import app.kiko.ui.components.VoiceBars
import app.kiko.ui.components.agoLabel
import app.kiko.ui.components.clockDuration
import app.kiko.ui.components.remainingSeconds
import app.kiko.ui.components.rememberDecodedBitmap
import app.kiko.ui.components.rememberPlaybackProgress
import app.kiko.ui.components.richText
import app.kiko.ui.theme.Kiko
import kotlin.time.ExperimentalTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Squelette discret affiché pendant le chargement du fil pour un défilement vivant dès l'ouverture. */
@Composable
internal fun FeedSkeletonPost() {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(c.tint))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth(0.45f).height(14.dp).clip(CircleShape).background(c.tint))
            Box(Modifier.fillMaxWidth(0.92f).height(13.dp).clip(CircleShape).background(c.tint))
            Box(Modifier.fillMaxWidth(0.70f).height(13.dp).clip(CircleShape).background(c.tint))
        }
    }
}

/**
 * Une publication affichée en fil éditorial façon Twitter/X : avatar à gauche, en-tête sur une ligne,
 * corps, média, correction et barre d'actions équilibrée.
 */
@Suppress("CyclomaticComplexMethod")
@Composable
internal fun FeedPost(
    post: Post,
    image: ByteArray?,
    playing: Boolean,
    onLike: () -> Unit,
    onCorrect: () -> Unit,
    onCorrections: () -> Unit,
    /** null : le compteur s'affiche sans ouvrir les commentaires. */
    onComments: (() -> Unit)?,
    onMore: (() -> Unit)?,
    onListen: () -> Unit,
    /** Toucher la publication l'ouvre avec ses commentaires (null : déjà ouverte). */
    onOpen: (() -> Unit)? = null,
    horizontalPadding: Dp = 0.dp,
    showLanguage: Boolean = true,
) {
    val c = Kiko.colors
    val translation = rememberPostTranslation(post)
    val langInfo = Languages.byCode(post.language)
    val langFlag = countryFlag(if (post.language == "id") "ID" else post.language.uppercase())
    val langLabel = "$langFlag ${langInfo?.displayName() ?: post.language.uppercase()}"
    val relativeMeta = listOfNotNull(agoLabel(post.createdAt), post.authorCity).joinToString(" · ")

    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(horizontal = horizontalPadding, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KikoAvatar(post.authorName, size = 42.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    post.authorName,
                    style = Kiko.type.bodyStrong.copy(fontSize = 15.sp),
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (post.authorVerified) KikoVerifiedBadge(size = 15.dp)
                Text(
                    "· $relativeMeta",
                    style = Kiko.type.micro.copy(fontSize = 13.sp),
                    color = c.mid,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (onMore != null) {
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onMore),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            KikoIcons.More,
                            stringResource(Res.string.common_more),
                            tint = c.soft,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (showLanguage) {
                Text(
                    langLabel,
                    style = Kiko.type.micro.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = c.mid,
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(c.tint)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }

            post.prompt?.let { q ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.primaryLight.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(3.dp).height(18.dp).clip(CircleShape).background(c.primary))
                    Text(q, style = Kiko.type.captionStrong, color = c.primaryDark)
                }
            }

            translation.text?.let { text ->
                Text(
                    text,
                    style = Kiko.type.body.copy(fontSize = 15.5.sp, lineHeight = 22.sp),
                    color = c.ink,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            if (translation.available) {
                Text(
                    stringResource(
                        when {
                            translation.busy -> Res.string.post_translating
                            translation.showing -> Res.string.post_show_original
                            else -> Res.string.post_translate
                        },
                    ),
                    style = Kiko.type.micro.copy(fontWeight = FontWeight.SemiBold),
                    color = if (translation.showing) c.primary else c.mid,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Button, onClick = translation::toggle)
                            .padding(vertical = 2.dp),
                )
            }
            if (translation.failed) {
                Text(stringResource(Res.string.post_translate_failed), style = Kiko.type.micro, color = c.error)
            }

            if (post.kind == PostKind.Photo) {
                val bitmap = rememberDecodedBitmap(image)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.tint)
                        .border(0.75.dp, c.hair, RoundedCornerShape(16.dp)),
                ) {
                    bitmap?.let {
                        Image(
                            it,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
            if (post.kind == PostKind.Voice) {
                Box(Modifier.padding(top = 4.dp)) {
                    VoiceRow(seconds = post.voiceSeconds ?: 0, playing = playing, onToggle = onListen)
                }
            }

            post.lastCorrection?.let { fix ->
                Box(Modifier.padding(top = 4.dp)) {
                    CorrectionBlock(fix, onCorrections)
                }
            }

            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { PostCounters(post, onLike, onCorrect, onCorrections, onComments) }
                // Les miennes sont déjà dans mon profil.
                LocalBookmarks.current?.takeIf { !post.mine }?.let { bookmarks ->
                    BookmarkButton(bookmarks.hasPost(post.id), { bookmarks.toggle(post) })
                }
            }
        }
    }
}

/** Commentaires, corrections, j'aime : groupés à gauche, à la même place d'une publication à l'autre. */
@Composable
private fun PostCounters(
    post: Post,
    onLike: () -> Unit,
    onCorrect: () -> Unit,
    onCorrections: () -> Unit,
    onComments: (() -> Unit)?,
) {
    val c = Kiko.colors
    val correctable = post.kind != PostKind.Voice && !post.body.isNullOrBlank()
    val canCorrect = post.allowCorrections && !post.mine && correctable
    // Les 8 dp de la zone tactile débordent : le premier dessin s'aligne sur le texte.
    Row(
        Modifier.offset(x = (-8).dp).widthIn(max = 340.dp).fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            FeedCounter(
                icon = KikoIcons.Chat,
                count = post.comments,
                tint = c.mid,
                onClick = onComments,
            )
        }
        Box(Modifier.weight(1.4f)) {
            FeedCounter(
                icon = KikoIcons.Pencil,
                count = post.corrections,
                tint = if (post.corrections > 0) c.okInk else c.mid,
                onClick =
                    when {
                        canCorrect -> onCorrect
                        post.corrections > 0 -> onCorrections
                        else -> null
                    },
                label = if (canCorrect && post.corrections == 0) stringResource(Res.string.feed_correct) else null,
            )
        }
        Box(Modifier.weight(1f)) {
            FeedCounter(
                icon = if (post.liked) KikoIcons.HeartFilled else KikoIcons.Heart,
                count = post.likes,
                tint = if (post.liked) c.primary else c.mid,
                onClick = onLike,
            )
        }
    }
}

/** Le vocal d'une publication : lecture et durée. */
@Composable
internal fun VoiceRow(
    seconds: Int,
    playing: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Kiko.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.primaryLight)
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).background(c.primaryFill, CircleShape), contentAlignment = Alignment.Center) {
            Icon(
                if (playing) KikoIcons.Pause else KikoIcons.Play,
                null,
                tint = c.onPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
        val progress by rememberPlaybackProgress(playing, seconds)
        VoiceBars(
            WaveHeights,
            progress,
            playing,
            played = c.primary,
            rest = c.primary.copy(alpha = 0.45f),
            modifier = Modifier.weight(1f),
            gap = 3.dp,
        )
        Text(
            clockDuration(if (playing) remainingSeconds(seconds, progress) else seconds),
            style = Kiko.type.captionStrong,
            color = c.primaryDark,
        )
    }
}

private val WaveHeights = listOf(8, 14, 20, 12, 24, 16, 10, 22, 18, 8, 14, 20, 12, 6, 16, 22, 10, 14)

/** Les premiers pas du jour 1, puis le carnet vide expliqué. */
@Composable
internal fun FirstSteps(
    hasPartner: Boolean,
    posted: Boolean,
    onGreet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Kiko.colors
    val done = 1 + (if (hasPartner) 1 else 0) + (if (posted) 1 else 0)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        KikoCard {
            Text(stringResource(Res.string.feed_first_title), style = Kiko.type.name, color = c.ink)
            Text(stringResource(Res.string.feed_first_progress, done), style = Kiko.type.caption, color = c.mid)
            Spacer(Modifier.height(12.dp))
            KikoStepList(
                listOf(
                    KikoStep(stringResource(Res.string.feed_first_step_profile), KikoStepState.Done),
                    KikoStep(
                        stringResource(Res.string.feed_first_step_greet),
                        if (hasPartner) KikoStepState.Done else KikoStepState.Current,
                    ),
                    KikoStep(
                        stringResource(Res.string.feed_first_step_answer),
                        when {
                            posted -> KikoStepState.Done
                            hasPartner -> KikoStepState.Current
                            else -> KikoStepState.Todo
                        },
                    ),
                ),
            ) { i ->
                if (i == 1 && !hasPartner) {
                    KikoButton(
                        stringResource(Res.string.feed_first_greet),
                        onGreet,
                        size = KikoButtonSize.Small,
                        keepCase = true,
                    )
                }
            }
        }
        KikoCard(onClick = onGreet) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.feed_partners_online), style = Kiko.type.bodyStrong, color = c.ink)
                    Text(
                        stringResource(Res.string.feed_partners_online_detail),
                        style = Kiko.type.caption,
                        color = c.mid,
                    )
                }
                Icon(KikoIcons.Chevron, null, tint = c.mid)
            }
        }
        Row(
            Modifier.fillMaxWidth().background(c.sunLight, RoundedCornerShape(22.dp)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            KikoMascot(size = 52.dp, mood = KikoMascotMood.Sleep)
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.feed_first_notebook_title), style = Kiko.type.bodyStrong, color = c.ink)
                Text(stringResource(Res.string.feed_first_notebook_message), style = Kiko.type.caption, color = c.mid)
            }
        }
        if (!hasPartner) {
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(Res.string.unlock_title), style = Kiko.type.bodyStrong, color = c.ink)
                Text(stringResource(Res.string.unlock_message), style = Kiko.type.caption, color = c.mid)
            }
        }
    }
}

/** Une note du blog dans la liste. */
@Composable
internal fun NoteCard(
    note: NoteSummary,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    val c = Kiko.colors
    KikoCard(modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KikoTag(stringResource(topicLabel(note.topic)))
            KikoLevelBadge(note.level)
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(Res.string.feed_note_minutes, note.readMinutes),
                style = Kiko.type.micro,
                color = c.soft,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(note.title, style = Kiko.type.name, color = if (note.read) c.mid else c.ink)
            note.summary?.let {
                Text(richText(it), style = Kiko.type.caption, color = c.mid, maxLines = 2)
            }
            note.author?.let { author ->
                Text(
                    if (note.reviewers > 0) {
                        pluralStringResource(Res.plurals.feed_note_reviewed, note.reviewers, author, note.reviewers)
                    } else {
                        author
                    },
                    style = Kiko.type.micro,
                    color = c.soft,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

internal fun topicLabel(topic: NoteTopic): StringResource =
    when (topic) {
        NoteTopic.Grammar -> Res.string.note_topic_grammar
        NoteTopic.Culture -> Res.string.note_topic_culture
        NoteTopic.Expressions -> Res.string.note_topic_expressions
        NoteTopic.Vocabulary -> Res.string.note_topic_vocabulary
        NoteTopic.Pronunciation -> Res.string.note_topic_pronunciation
    }
