package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.Conversation
import app.kiko.data.LearnService
import app.kiko.data.Post
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.chats_pick
import app.kiko.resources.chats_pick_detail
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.KikoTwoPane
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import app.kiko.i18n.UiText
import app.kiko.feed.ProfileActivity
import app.kiko.partners.PartnerProfile
import app.kiko.data.ProfileService
import app.kiko.data.FeedService
import app.kiko.data.PartnerService
import app.kiko.data.Partner
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.stringResource

/** Onglet Discussions : la liste, ou la conversation ouverte. */
@Composable
fun ChatsTab(
    store: ChatStore,
    learn: LearnService,
    contentPadding: PaddingValues,
    onFindPartners: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    /** Pour ouvrir la fiche de la personne depuis l'en-tête ; null : l'en-tête ne s'ouvre pas. */
    partners: PartnerService? = null,
    feed: FeedService? = null,
    profile: ProfileService? = null,
    /** Ouvrir une publication de la fiche, avec ses commentaires. */
    onOpenPost: ((Post) -> Unit)? = null,
) {
    val open = store.open
    KikoTwoPane(
        detailOpen = open != null,
        list = { wide ->
            ChatList(store, contentPadding, onFindPartners, selectedId = store.openId.takeIf { wide })
            store.notice?.let {
                KikoToast(
                    it,
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 20.dp, end = 20.dp, bottom = 110.dp)
                        .safeDrawingPadding(),
                )
            }
            bottomBar()
        },
        placeholder = {
            KikoEmptyState(
                title = stringResource(Res.string.chats_pick),
                message = stringResource(Res.string.chats_pick_detail),
            )
        },
        detail = { wide ->
            open?.let { key(it.id) { OpenChat(store, learn, it, wide, partners, feed, profile, onOpenPost) } }
        },
        roomyList = true,
    )
}

/** La discussion ouverte, ou la fiche de la personne par-dessus. */
@Composable
private fun BoxScope.OpenChat(
    store: ChatStore,
    learn: LearnService,
    open: Conversation,
    /** La liste est à côté : pas de flèche de retour. */
    wide: Boolean,
    partners: PartnerService?,
    feed: FeedService?,
    profile: ProfileService?,
    onOpenPost: ((Post) -> Unit)?,
) {
    var shown by remember { mutableStateOf<Partner?>(null) }
    var profileError by remember { mutableStateOf<UiText?>(null) }
    val scope = rememberCoroutineScope()
    // Le retour du téléphone : la fiche d'abord, puis la discussion vers la liste.
    KikoBackHandler { if (shown != null) shown = null else store.close() }
    val card = shown
    if (card != null) {
        // La fiche par-dessus la discussion ; retour : on revient au chat.
        Box(Modifier.fillMaxSize().background(Kiko.colors.paper)) {
            PartnerProfile(card, onBack = { shown = null }, onGreet = null) {
                if (feed != null && profile != null) {
                    ProfileActivity(
                        feed,
                        profile,
                        card.id,
                        card.firstName,
                        Modifier.padding(top = 8.dp),
                        onOpenPost = onOpenPost,
                    )
                }
            }
        }
        return
    }
    ChatScreen(
        store,
        learn,
        open,
        onBack = if (wide) null else store::close,
        onProfile = partners?.let { svc ->
            {
                scope.launch {
                    profileError = null
                    shown = guarded({ profileError = it }) {
                        svc.conversationPartner(open.id, open.partnerId, open.partnerName)
                    }
                }
            }
        },
    )
    profileError?.let {
        LaunchedEffect(it) {
            delay(3000)
            profileError = null
        }
        KikoToast(
            it.text(),
            Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 90.dp)
                .safeDrawingPadding(),
        )
    }
}
