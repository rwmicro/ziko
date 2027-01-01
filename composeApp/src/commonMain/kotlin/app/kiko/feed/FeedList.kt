package app.kiko.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.i18n.text
import app.kiko.partners.LearningLanguageTabs
import app.kiko.partners.LearningTabs
import app.kiko.resources.Res
import app.kiko.resources.common_retry
import app.kiko.resources.feed_empty_message
import app.kiko.resources.feed_empty_title
import app.kiko.resources.feed_new_post
import app.kiko.resources.feed_title
import app.kiko.resources.feed_welcome
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoTopTabs
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Le titre, les onglets du fil et les langues apprises. */
internal fun LazyListScope.feedHeader(page: FeedPage, noteLanguages: List<String>) {
    item(key = "header") {
        val state = page.state
        val vm = page.vm
        Column(
            Modifier.widthIn(max = FeedWidth).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                if (page.firstDay) {
                    stringResource(Res.string.feed_welcome, page.firstName.trim())
                } else {
                    stringResource(Res.string.feed_title)
                },
                style = Kiko.type.title.copy(fontSize = 32.sp, lineHeight = 36.sp),
                color = Kiko.colors.ink,
            )
            val labels = FilTab.entries.map { stringResource(it.label) }
            KikoTopTabs(
                tabs = labels,
                selected = labels[state.tab.ordinal],
                onSelect = { label -> vm.selectTab(FilTab.entries[labels.indexOf(label).coerceAtLeast(0)]) },
                sentenceCase = true,
            )
            if (state.tab != FilTab.ToCorrect) {
                LearningLanguageTabs(
                    page.learningLanguage,
                    onAdd = { vm.openSheet(FeedSheet.AddLanguage) },
                    also = if (state.tab == FilTab.Notes) noteLanguages else emptyList(),
                )
            }
        }
    }
}

internal fun LazyListScope.feedError(page: FeedPage) {
    val error = page.state.error ?: return
    item(key = "error") {
        Column(
            Modifier
                .widthIn(max = FeedWidth)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KikoErrorText(error.text())
            KikoButton(
                stringResource(Res.string.common_retry),
                page.vm::reload,
                size = KikoButtonSize.Small,
                style = KikoButtonStyle.White,
            )
        }
    }
}

internal fun LazyListScope.feedNotes(page: FeedPage, noteLanguages: List<String>, filter: NotesFilter) {
    val state = page.state
    val notes = state.notes
    if (notes != null) {
        val language = LearningTabs.selected(page.learningLanguage, noteLanguages)
        notesPage(notes, state.paths[language], language, filter) { id ->
            page.vm.noteOpened(id)
            page.onOpenNote(id)
        }
    } else if (state.error == null) {
        items(3, key = { "notes-skeleton-$it" }) {
            Box(Modifier.widthIn(max = FeedWidth)) { FeedSkeletonPost() }
        }
    }
}

/** Les publications ; sur grand écran ([wide]), les salons en direct sont dans le panneau d'à côté. */
internal fun LazyListScope.feedPosts(page: FeedPage, wide: Boolean) {
    val state = page.state
    val language = LearningTabs.selected(page.learningLanguage)
    if (state.tab == FilTab.ForYou) {
        // Dans la langue de mon profil : c'est celle de la publication qui y répond.
        val question = DailyQuestions.of(page.learningLanguage).takeIf { language == page.learningLanguage }
        forYouTop(page, question, page.salonStrip.takeIf { !wide })
    }
    val byLanguage = state.tab == FilTab.ForYou || state.tab == FilTab.Partners
    val list = if (byLanguage) state.posts?.filter { it.language == language } else state.posts
    if (state.error == null) {
        if (list == null) feedSkeleton() else if (list.isEmpty() && !page.firstDay) feedEmpty(page)
    }
    items(list.orEmpty(), key = { it.id }) { post ->
        FeedRow { FeedPageCard(page, post, inThread = false, showLanguage = !byLanguage) }
    }
}

/** En haut de « Pour toi » : la question du jour et les salons, ou les premiers pas. */
private fun LazyListScope.forYouTop(
    page: FeedPage,
    question: String?,
    salonStrip: (@Composable (stacked: Boolean) -> Unit)?,
) {
    if (question != null && !page.firstDay) {
        item(key = "daily-question") {
            CompactQuestionOfDay(
                question,
                onAnswer = { page.onNewPost(question) },
                Modifier.widthIn(max = FeedWidth).padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
    if (salonStrip != null) {
        item(key = "salon-strip") {
            Box(
                Modifier
                    .widthIn(max = FeedWidth)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) { salonStrip(false) }
        }
    }
    if (page.firstDay) {
        item(key = "first-steps") {
            Box(Modifier.widthIn(max = FeedWidth).fillMaxWidth().padding(16.dp)) {
                FirstSteps(
                    hasPartner = page.hasPartner,
                    posted = page.posted,
                    onGreet = page.onFindPartners,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    question?.let { CompactQuestionOfDay(it, onAnswer = { page.onNewPost(it) }) }
                }
            }
        }
    }
}

private fun LazyListScope.feedSkeleton() {
    items(3, key = { "skeleton-$it" }) { FeedRow { FeedSkeletonPost() } }
}

private fun LazyListScope.feedEmpty(page: FeedPage) {
    item(key = "feed-empty") {
        Box(Modifier.padding(24.dp)) {
            KikoEmptyState(
                stringResource(Res.string.feed_empty_title),
                stringResource(Res.string.feed_empty_message),
                action = stringResource(Res.string.feed_new_post),
                onAction = { page.onNewPost(null) },
            )
        }
    }
}

/** Une ligne du fil, et le trait qui la sépare de la suivante. */
@Composable
private fun FeedRow(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.widthIn(max = FeedWidth).fillMaxWidth()) {
        content()
        HorizontalDivider(color = Kiko.colors.hair, thickness = 0.75.dp)
    }
}
