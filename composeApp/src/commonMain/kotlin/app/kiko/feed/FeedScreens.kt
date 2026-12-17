@file:OptIn(ExperimentalTime::class)

package app.kiko.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.chats.CorrectSheet
import app.kiko.chats.SheetOverlay
import app.kiko.data.ChatMessage
import app.kiko.data.FeedService
import app.kiko.data.FeedTab
import app.kiko.data.LearnService
import app.kiko.data.NoteSummary
import app.kiko.data.NoteTopic
import app.kiko.data.Post
import app.kiko.data.PostComment
import app.kiko.partners.LearningLanguageTabs
import app.kiko.partners.LearningTabs
import app.kiko.partners.LearningTabsSheet
import app.kiko.data.PostCorrection
import app.kiko.data.PostKind
import app.kiko.data.PostReportReason
import app.kiko.data.ProfileService
import app.kiko.data.ProfileStats
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.media.audioType
import app.kiko.media.rememberVoicePlayer
import app.kiko.resources.Res
import app.kiko.resources.common_cancel
import app.kiko.resources.common_more
import app.kiko.resources.common_retry
import app.kiko.resources.feed_correct
import app.kiko.resources.feed_corrections_empty
import app.kiko.resources.feed_corrections_title
import app.kiko.resources.feed_delete
import app.kiko.resources.feed_empty_message
import app.kiko.resources.feed_empty_title
import app.kiko.resources.feed_first_greet
import app.kiko.resources.feed_first_notebook_message
import app.kiko.resources.feed_first_notebook_title
import app.kiko.resources.feed_first_progress
import app.kiko.resources.feed_first_step_answer
import app.kiko.resources.feed_first_step_greet
import app.kiko.resources.feed_first_step_profile
import app.kiko.resources.feed_first_title
import app.kiko.resources.feed_meta
import app.kiko.resources.feed_new_post
import app.kiko.resources.feed_note_minutes
import app.kiko.resources.feed_note_reviewed
import app.kiko.resources.feed_notes_empty
import app.kiko.resources.feed_partners_online
import app.kiko.resources.feed_partners_online_detail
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
import app.kiko.resources.feed_report_sent
import app.kiko.resources.feed_report_sexual
import app.kiko.resources.feed_report_title
import app.kiko.resources.feed_tab_for_you
import app.kiko.resources.feed_tab_notes
import app.kiko.resources.feed_tab_partners
import app.kiko.resources.feed_tab_to_correct
import app.kiko.resources.feed_thanks_correction
import app.kiko.resources.feed_title
import app.kiko.resources.feed_welcome
import app.kiko.resources.note_topic_culture
import app.kiko.resources.note_topic_expressions
import app.kiko.resources.note_topic_grammar
import app.kiko.resources.note_topic_pronunciation
import app.kiko.resources.note_topic_vocabulary
import app.kiko.resources.post_show_original
import app.kiko.resources.post_translate
import app.kiko.resources.post_translate_failed
import app.kiko.resources.post_translating
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoBottomBarHeight
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFab
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLevelBadge
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoRadioOption
import app.kiko.ui.components.KikoReadingWidth
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoStep
import app.kiko.ui.components.KikoStepList
import app.kiko.ui.components.KikoStepState
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.KikoToggleRow
import app.kiko.ui.components.KikoTopTabs
import app.kiko.ui.components.KikoVerifiedBadge
import app.kiko.ui.components.VoiceBars
import app.kiko.ui.components.agoLabel
import app.kiko.ui.components.clockDuration
import app.kiko.ui.components.guarded
import app.kiko.ui.components.remainingSeconds
import app.kiko.ui.components.rememberPlaybackProgress
import app.kiko.ui.components.richText
import app.kiko.ui.theme.Kiko
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Les quatre onglets du haut du Fil (maquette 24) ; « Notes » mène au blog. */
private enum class FilTab(
    val label: StringResource,
) {
    ForYou(Res.string.feed_tab_for_you),
    Notes(Res.string.feed_tab_notes),
    ToCorrect(Res.string.feed_tab_to_correct),
    Partners(Res.string.feed_tab_partners),
}

private sealed interface FeedSheet {
    data class More(
        val post: Post,
    ) : FeedSheet

    data class Report(
        val post: Post,
    ) : FeedSheet

    data class Correct(
        val post: Post,
    ) : FeedSheet

    data class Corrections(
        val post: Post,
    ) : FeedSheet

    /** Choisir les langues en onglets (« + »). */
    data object AddLanguage : FeedSheet

    data class ReportComment(
        val post: Post,
        val comment: PostComment,
    ) : FeedSheet
}

/**
 * L'onglet Fil (maquettes 9, 24 et 25) : les publications de ceux qui
 * apprennent, les notes du blog. Au premier jour, sans partenaire ni mot au carnet, il devient
 * une liste de premiers pas.
 */
@Suppress("CyclomaticComplexMethod") // les quatre onglets et leurs feuilles, à plat comme dans la maquette
@Composable
internal fun FeedTabScreen(
    feed: FeedService,
    learn: LearnService,
    profile: ProfileService,
    firstName: String,
    learningLanguage: String,
    hasPartner: Boolean,
    /** Change quand une publication vient d'être faite : la liste se recharge. */
    refreshKey: Int,
    bottomPadding: Dp,
    onNewPost: (prompt: String?) -> Unit,
    onOpenNote: (String) -> Unit,
    onFindPartners: () -> Unit,
    /** La barre d'onglets, dessinée ici pour que les feuilles du fil passent par-dessus. */
    bottomBar: @Composable () -> Unit = {},
    /** Les salons en direct, en haut de « Pour toi » (rien s'il n'y en a pas). */
    salonStrip: @Composable () -> Unit = {},
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(FilTab.ForYou) }
    var posts by remember { mutableStateOf<List<Post>?>(null) }
    var notes by remember { mutableStateOf<List<NoteSummary>?>(null) }
    var stats by remember { mutableStateOf<ProfileStats?>(null) }
    var error by remember { mutableStateOf<UiText?>(null) }
    var sheet by remember { mutableStateOf<FeedSheet?>(null) }
    // La publication ouverte avec ses commentaires, par-dessus le Fil.
    var opened by remember { mutableStateOf<Post?>(null) }
    var threadReload by remember { mutableStateOf(0) }
    var toast by remember { mutableStateOf<UiText?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    val media = remember { mutableStateMapOf<String, ByteArray>() }
    val player = rememberVoicePlayer()
    var playing by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(tab, refreshKey, reload) {
        error = null
        when (tab) {
            FilTab.Notes -> notes = guarded({ error = it }) { learn.notes() } ?: notes
            else -> {
                val wire =
                    when (tab) {
                        FilTab.ToCorrect -> FeedTab.ToCorrect
                        FilTab.Partners -> FeedTab.Partners
                        else -> FeedTab.ForYou
                    }
                posts = null
                posts = guarded({ error = it }) { feed.feed(wire) } ?: emptyList()
            }
        }
    }
    LaunchedEffect(refreshKey) { stats = guarded({}) { profile.stats() } }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2500)
            toast = null
        }
    }

    // Premier jour : pas de partenaire, rien au carnet, rien publié.
    val firstDay = stats?.let { !hasPartner && it.words == 0 && it.posts == 0 } ?: false

    fun like(post: Post) {
        val liked = !post.liked
        posts =
            posts?.map { if (it.id == post.id) it.copy(liked = liked, likes = it.likes + if (liked) 1 else -1) else it }
        scope.launch {
            val count = guarded({ toast = it }) { feed.like(post.id, liked) }
            if (count != null) posts = posts?.map { if (it.id == post.id) it.copy(likes = count) else it }
        }
    }

    fun listen(post: Post) {
        val path = post.mediaPath ?: return
        if (playing == post.id) {
            player.stop()
            playing = null
            return
        }
        scope.launch {
            val bytes = media[path] ?: guarded({ toast = it }) { feed.media(path) }?.also { media[path] = it }
            if (bytes != null) {
                playing = post.id
                player.play(bytes, audioType(path)) { if (playing == post.id) playing = null }
            }
        }
    }

    // Une publication du Fil ; touchée, elle s'ouvre avec ses commentaires dessous.
    @Composable
    fun PostCard(
        post: Post,
        inThread: Boolean,
    ) {
        FeedPost(
            post = post,
            image =
                post.mediaPath?.takeIf { post.kind == PostKind.Photo }?.let { path ->
                    LaunchedEffect(path) {
                        if (media[path] == null) guarded({}) { feed.media(path) }?.let { media[path] = it }
                    }
                    media[path]
                },
            playing = playing == post.id,
            onLike = { like(post) },
            onCorrect = { sheet = FeedSheet.Correct(post) },
            onCorrections = { sheet = FeedSheet.Corrections(post) },
            onComments = if (inThread) null else ({ opened = post }),
            onMore = { sheet = FeedSheet.More(post) },
            onListen = { listen(post) },
            onOpen = if (inThread) null else ({ opened = post }),
        )
    }

    // Le crayon flotte 16 dp au-dessus de la barre d'onglets ; la liste garde assez de marge en bas
    // pour que le bouton « Corriger » du dernier post passe toujours au-dessus du crayon.
    val fabBottom = (if (bottomPadding > 0.dp) KikoBottomBarHeight else 0.dp) + FabGap
    Box(Modifier.fillMaxSize().background(c.paper)) {
        LazyColumn(
            Modifier.fillMaxSize().safeDrawingPadding(),
            contentPadding =
                PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = fabBottom + FabSize + FabGap),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(Modifier.widthIn(max = KikoReadingWidth), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (firstDay) {
                            stringResource(Res.string.feed_welcome, firstName.trim())
                        } else {
                            stringResource(Res.string.feed_title)
                        },
                        style = Kiko.type.title.copy(fontSize = 34.sp, lineHeight = 38.sp),
                        color = c.ink,
                    )
                    val labels = FilTab.entries.map { stringResource(it.label) }
                    KikoTopTabs(
                        tabs = labels,
                        selected = labels[tab.ordinal],
                        onSelect = { label -> tab = FilTab.entries[labels.indexOf(label).coerceAtLeast(0)] },
                        sentenceCase = true,
                    )
                    // Les langues que j'apprends, comme sur Partenaires : les publications écrites dans celle choisie.
                    if (tab == FilTab.ForYou || tab == FilTab.Partners) {
                        LearningLanguageTabs(learningLanguage, onAdd = { sheet = FeedSheet.AddLanguage })
                    }
                }
            }
            error?.let { e ->
                item {
                    Column(Modifier.widthIn(max = KikoReadingWidth), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        KikoErrorText(e.text())
                        KikoButton(
                            stringResource(Res.string.common_retry),
                            { reload++ },
                            size = KikoButtonSize.Small,
                            style = KikoButtonStyle.White,
                        )
                    }
                }
            }
            if (tab == FilTab.Notes) {
                val list = notes
                if (list != null && list.isEmpty()) {
                    item {
                        KikoEmptyState(
                            stringResource(Res.string.feed_tab_notes),
                            stringResource(Res.string.feed_notes_empty),
                        )
                    }
                }
                items(list.orEmpty(), key = { it.id }) { note ->
                    NoteCard(note, Modifier.widthIn(max = KikoReadingWidth)) { onOpenNote(note.id) }
                }
            } else {
                if (tab == FilTab.ForYou) {
                    item { Box(Modifier.widthIn(max = KikoReadingWidth)) { salonStrip() } }
                }
                if (tab == FilTab.ForYou && firstDay) {
                    item {
                        FirstSteps(
                            hasPartner = hasPartner,
                            posted = (stats?.posts ?: 0) > 0,
                            onGreet = onFindPartners,
                            modifier = Modifier.widthIn(max = KikoReadingWidth),
                        )
                    }
                }
                val language = LearningTabs.selected(learningLanguage)
                val list =
                    if (tab == FilTab.ForYou || tab == FilTab.Partners) {
                        posts?.filter { it.language == language }
                    } else {
                        posts
                    }
                val nothing = list?.isEmpty() == true && error == null
                if (nothing && !firstDay) {
                    item {
                        KikoEmptyState(
                            stringResource(Res.string.feed_empty_title),
                            stringResource(Res.string.feed_empty_message),
                            action = stringResource(Res.string.feed_new_post),
                            onAction = { onNewPost(null) },
                        )
                    }
                }
                items(list.orEmpty(), key = { it.id }) { post ->
                    Column(Modifier.widthIn(max = KikoReadingWidth)) {
                        PostCard(post, inThread = false)
                        HorizontalDivider(color = c.hair)
                    }
                }
            }
        }

        // Écrire une publication : le crayon moutarde flotte au-dessus de la barre d'onglets,
        // au bord de la colonne de lecture (sur tablette, pas au bord de l'écran).
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = KikoReadingWidth)
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(end = 20.dp, bottom = fabBottom),
        ) {
            KikoFab(
                KikoIcons.Pencil,
                stringResource(Res.string.feed_new_post),
                { onNewPost(null) },
                Modifier.align(Alignment.BottomEnd),
                size = DpSize(FabSize, FabSize),
            )
        }

        bottomBar()

        opened?.let { start ->
            // La version à jour (j'aime, compteur) si elle est encore dans la liste.
            val post = posts?.firstOrNull { it.id == start.id } ?: start
            KikoFullScreen {
                PostThread(
                    post = post,
                    feed = feed,
                    reloadKey = threadReload,
                    onBack = { opened = null },
                    onCountChange = { n ->
                        posts = posts?.map { if (it.id == post.id) it.copy(comments = n) else it }
                        opened = opened?.copy(comments = n)
                    },
                    onReport = { sheet = FeedSheet.ReportComment(post, it) },
                ) { PostCard(post, inThread = true) }
            }
        }

        toast?.let {
            KikoToast(it.text(), Modifier.align(Alignment.BottomCenter).padding(bottom = fabBottom + FabSize + 8.dp))
        }

        sheet?.let { open ->
            SheetOverlay(onDismiss = { if (!busy) sheet = null }) {
                when (open) {
                    is FeedSheet.More ->
                        PostMoreSheet(
                            post = open.post,
                            onReport = { sheet = FeedSheet.Report(open.post) },
                            onDelete = {
                                sheet = null
                                scope.launch {
                                    guarded({ toast = it }) { feed.delete(open.post.id) }?.let {
                                        posts = posts?.filterNot { it.id == open.post.id }
                                        if (opened?.id == open.post.id) opened = null
                                    }
                                }
                            },
                            onCancel = { sheet = null },
                        )
                    is FeedSheet.Report ->
                        PostReportSheet(
                            name = open.post.authorName,
                            busy = busy,
                            onSend = { reason, details, block ->
                                scope.launch {
                                    busy = true
                                    val done =
                                        guarded({ toast = it }) { feed.report(open.post.id, reason, details, block) }
                                    busy = false
                                    if (done != null) {
                                        sheet = null
                                        toast = UiText.Res(Res.string.feed_report_sent, emptyList())
                                        if (opened?.id == open.post.id) opened = null
                                        posts =
                                            posts?.filterNot {
                                                it.id == open.post.id || (block && it.authorId == open.post.authorId)
                                            }
                                    }
                                }
                            },
                            onCancel = { sheet = null },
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
                            onSend = { corrected, note, _ ->
                                sheet = null
                                scope.launch {
                                    guarded({ toast = it }) {
                                        feed.correct(
                                            open.post.id,
                                            open.post.body.orEmpty(),
                                            corrected,
                                            note.ifBlank { null },
                                        )
                                    }?.let {
                                        toast =
                                            UiText.Res(Res.string.feed_thanks_correction, listOf(open.post.authorName))
                                        reload++
                                    }
                                }
                            },
                            onCancel = { sheet = null },
                        )
                    is FeedSheet.Corrections -> PostCorrectionsSheet(open.post, feed) { sheet = null }
                    FeedSheet.AddLanguage -> LearningTabsSheet(learningLanguage) { sheet = null }
                    is FeedSheet.ReportComment ->
                        PostReportSheet(
                            name = open.comment.authorName,
                            busy = busy,
                            onSend = { reason, details, block ->
                                scope.launch {
                                    busy = true
                                    val done =
                                        guarded({ toast = it }) {
                                            feed.reportComment(open.comment.id, reason, details, block)
                                        }
                                    busy = false
                                    if (done != null) {
                                        toast = UiText.Res(Res.string.feed_report_sent, emptyList())
                                        // Retour aux commentaires, rechargés sans celui signalé si l'auteur est bloqué.
                                        sheet = null
                                        threadReload++
                                    }
                                }
                            },
                            onCancel = { sheet = null },
                        )
                }
            }
        }
    }
}

/** Une publication (maquette 24) : auteur, langue, texte, photo ou vocal, dernière correction, actions. */
@Suppress("CyclomaticComplexMethod") // texte, photo ou vocal, avec ou sans correction : une branche par cas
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
) {
    val c = Kiko.colors
    val translation = rememberPostTranslation(post)
    val language = Languages.byCode(post.language)?.inSentence() ?: post.language
    val meta =
        listOfNotNull(
            stringResource(Res.string.feed_meta, language),
            agoLabel(post.createdAt),
            post.authorCity,
        ).joinToString(" · ")
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KikoAvatar(post.authorName, size = 44.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(post.authorName, style = Kiko.type.bodyStrong, color = c.ink)
                        if (post.authorVerified) KikoVerifiedBadge(size = 16.dp)
                    }
                    Text(meta, style = Kiko.type.micro, color = c.mid)
                }
                if (onMore != null) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onMore),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            KikoIcons.More,
                            stringResource(Res.string.common_more),
                            tint = c.mid,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            post.prompt?.let { Text(it, style = Kiko.type.caption, color = c.primaryDark) }
            translation.text?.let { Text(it, style = Kiko.type.body, color = c.ink) }
            if (translation.failed) {
                Text(stringResource(Res.string.post_translate_failed), style = Kiko.type.micro, color = c.error)
            }
            if (post.kind == PostKind.Photo) {
                val bitmap = remember(image) { image?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() } }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(c.tint),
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
                VoiceRow(seconds = post.voiceSeconds ?: 0, playing = playing, onToggle = onListen)
            }
            post.lastCorrection?.let { fix -> CorrectionBlock(fix, onCorrections) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                FeedCounter(
                    if (post.liked) KikoIcons.HeartFilled else KikoIcons.Heart,
                    post.likes,
                    if (post.liked) c.primary else c.mid,
                    onLike,
                )
                FeedCounter(KikoIcons.Chat, post.comments, c.mid, onComments)
                if (translation.available) {
                    Text(
                        stringResource(
                            when {
                                translation.busy -> Res.string.post_translating
                                translation.showing -> Res.string.post_show_original
                                else -> Res.string.post_translate
                            },
                        ),
                        style = Kiko.type.captionStrong,
                        color = c.mid,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button, onClick = translation::toggle)
                                .padding(4.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                val correctable = post.kind != PostKind.Voice && !post.body.isNullOrBlank()
                if (post.allowCorrections && !post.mine && correctable) {
                    KikoButton(
                        stringResource(Res.string.feed_correct),
                        onCorrect,
                        size = KikoButtonSize.Small,
                        style = KikoButtonStyle.Soft,
                        icon = KikoIcons.Pencil,
                        keepCase = true,
                    )
                }
            }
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

/** Les premiers pas du jour 1 (maquette 9), puis le carnet vide expliqué. */
@Composable
private fun FirstSteps(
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
        // Titre, extrait et auteur groupés : la carte espace déjà ses blocs.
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

/** Signaler une publication (maquette 25) : une raison, bloquer en option, les règles du Fil. */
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
            KikoTextField(details, {
                details = it
            }, placeholder = stringResource(Res.string.feed_report_details), singleLine = false)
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
                        append("\n")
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

private val FabSize = 56.dp
private val FabGap = 16.dp

