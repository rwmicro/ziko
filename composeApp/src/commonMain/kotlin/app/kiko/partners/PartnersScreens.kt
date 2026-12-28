@file:OptIn(ExperimentalTime::class)

package app.kiko.partners

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.data.AccountException
import app.kiko.data.FeedService
import app.kiko.data.GREETING_LIMIT_MESSAGE
import app.kiko.data.GreetingQuota
import app.kiko.data.Partner
import app.kiko.data.parseHandle
import app.kiko.data.PartnerService
import app.kiko.data.Post
import app.kiko.data.ProfileService
import app.kiko.feed.ProfileActivity
import app.kiko.i18n.interestLabel
import app.kiko.resources.Res
import app.kiko.resources.common_back
import app.kiko.resources.common_greet
import app.kiko.resources.common_refresh
import app.kiko.resources.common_retry
import app.kiko.resources.interest_in_common
import app.kiko.resources.invite_action
import app.kiko.resources.name_age
import app.kiko.resources.no_call_before_partners
import app.kiko.resources.no_results_message
import app.kiko.resources.no_results_title
import app.kiko.resources.online_lower
import app.kiko.resources.partners_available_now
import app.kiko.resources.partners_empty_message
import app.kiko.resources.partners_empty_title
import app.kiko.resources.partners_filter
import app.kiko.resources.partners_later
import app.kiko.resources.partners_load_failed
import app.kiko.resources.partners_loading
import app.kiko.resources.partners_pick
import app.kiko.resources.partners_pick_detail
import app.kiko.resources.partners_search
import app.kiko.resources.tab_partners
import app.kiko.resources.time_at_with_moment
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoFullScreen
import app.kiko.chats.SheetOverlay
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLevelBadge
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoPullToRefresh
import app.kiko.ui.components.KikoScrollable
import app.kiko.ui.components.KikoSearchField
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoSkeletonRows
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.KikoTimeOfDay
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.KikoTwoPane
import app.kiko.ui.components.KikoTwoPaneWidth
import app.kiko.ui.components.KikoVerifiedBadge
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.components.kikoTabInsets
import app.kiko.ui.components.rememberPhoto
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Onglet Partenaires : la liste, la fiche d'un partenaire et la feuille « Saluer ».
 * [opened] est tenu par l'appelant pour qu'il cache la barre d'onglets sur la fiche.
 */
@Suppress("CyclomaticComplexMethod") // la liste, la fiche, le salut et leurs feuilles, à plat
@Composable
fun PartnersTab(
    service: PartnerService,
    opened: Partner?,
    onOpen: (Partner?) -> Unit,
    contentPadding: PaddingValues,
    /** Le salut est parti : [partnerId] pour ouvrir la discussion. */
    onGreeted: (partnerId: String) -> Unit = {},
    /** La limite de saluts gratuits est atteinte (maquette 11). */
    onGreetingLimit: () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    /** Publications et avis montrés sur la fiche (maquette 12) ; sans eux, la fiche s'arrête aux intérêts. */
    feed: FeedService? = null,
    profile: ProfileService? = null,
    /** Ouvrir une publication de la fiche, avec ses commentaires. */
    onOpenPost: ((Post) -> Unit)? = null,
    /** La langue que j'apprends : le premier onglet. */
    learning: String = "id",
    /** Envoyer un lien vers Ziko à quelqu'un. */
    onInvite: () -> Unit = {},
    viewModel: PartnersViewModel = viewModel { PartnersViewModel(service) },
) {
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(3000)
            viewModel.dismissToast()
        }
    }

    // Le brouillon du salut vit ici : tourner l'appareil change l'écran de salut de place.
    val draft = remember(state.greetingPartner?.id) { mutableStateOf("") }

    // Saluer : une discussion encore vide.
    @Composable
    fun Greeting(partner: Partner) {
        GreetChat(
            partner = partner,
            draft = draft.value,
            onDraft = { draft.value = it },
            onBack = { viewModel.startGreeting(null) },
            onProfile = {
                viewModel.startGreeting(null)
                onOpen(partner)
            },
            onSend = send@{ text ->
                try {
                    service.greet(partner.id, text)
                } catch (e: AccountException) {
                    if (e.text != GREETING_LIMIT_MESSAGE) throw e
                    viewModel.startGreeting(null)
                    onGreetingLimit()
                    return@send
                }
                viewModel.onGreetedSuccess(partner.id)
                // La discussion s'ouvre dans Discussions dès qu'elle existe.
                onGreeted(partner.id)
            },
            scopeLaunch = { block -> scope.launch { block() } },
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wideLayout = maxWidth >= KikoTwoPaneWidth
        val greetingHere = state.greetingPartner.takeIf { wideLayout }
        // Le retour du téléphone ferme la fiche, comme la flèche.
        KikoBackHandler(enabled = opened != null) { onOpen(null) }
        KikoTwoPane(
            detailOpen = opened != null || greetingHere != null,
            list = { wide ->
                PartnerList(
                    load = state.load,
                    contentPadding = contentPadding,
                    onRetry = viewModel::loadSuggestions,
                    onOpen = {
                        viewModel.startGreeting(null)
                        onOpen(it)
                    },
                    onGreet = { viewModel.startGreeting(it) },
                    sheet = state.filter,
                    onOpenFilters = viewModel::openFilters,
                    quota = state.quota,
                    learning = learning,
                    onAddLanguage = { viewModel.setAddingLanguage(true) },
                    findByTag = service::findByTag,
                    refreshing = state.refreshing,
                    onRefresh = viewModel::refresh,
                    onInvite = onInvite,
                    selectedId = (greetingHere ?: opened)?.id.takeIf { wide },
                )
                // La barre d'onglets passe sous la feuille « Saluer », pas par-dessus.
                bottomBar()
            },
            placeholder = {
                KikoEmptyState(
                    title = stringResource(Res.string.partners_pick),
                    message = stringResource(Res.string.partners_pick_detail),
                )
            },
            detail = { wide ->
                greetingHere?.let { Greeting(it) } ?: opened?.let { partner ->
                    key(partner.id) {
                        PartnerProfile(
                            partner,
                            onBack = if (wide) null else ({ onOpen(null) }),
                            onGreet = { viewModel.startGreeting(partner) },
                        ) {
                            if (feed != null && profile != null) {
                                ProfileActivity(
                                    feed,
                                    profile,
                                    partner.id,
                                    partner.firstName,
                                    Modifier.padding(top = 8.dp),
                                    onOpenPost = onOpenPost,
                                )
                            }
                        }
                    }
                }
            },
        )

        // Le panneau couvre la liste : on ne peut pas ouvrir une fiche tant qu'il est là.
        PartnerFilterHost(
            open = state.isFilterOpen,
            // Le panneau compte parmi les personnes de l'onglet de langue choisi.
            partners =
                (state.load as? PartnersLoad.Ready)?.partners?.filter {
                    it.nativeLanguage == LearningTabs.selected(learning)
                },
            current = state.filter,
            onApply = viewModel::applyFilter,
            onDismiss = viewModel::closeFilters,
        )

        if (state.isAddingLanguage) {
            SheetOverlay(onDismiss = { viewModel.setAddingLanguage(false) }) {
                LearningTabsSheet(learning) { viewModel.setAddingLanguage(false) }
            }
        }

        state.toastMessage?.let {
            KikoToast(it, Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 12.dp))
        }

        // Téléphone : l'écran de salut passe par-dessus la liste, qui garde sa position.
        if (!wideLayout) state.greetingPartner?.let { KikoFullScreen { Greeting(it) } }
    }
}

@Composable
private fun PartnerList(
    load: PartnersLoad,
    contentPadding: PaddingValues,
    onRetry: () -> Unit,
    onOpen: (Partner) -> Unit,
    onGreet: (Partner) -> Unit,
    sheet: PartnerSheetFilter,
    onOpenFilters: () -> Unit,
    quota: GreetingQuota?,
    learning: String,
    onAddLanguage: () -> Unit,
    findByTag: suspend (String, Int) -> Partner?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onInvite: () -> Unit,
    /** La personne dont la fiche est ouverte à côté. */
    selectedId: String?,
) {
    var query by remember { mutableStateOf("") }
    val handle = parseHandle(query)
    val now = Clock.System.now()

    Column(Modifier.fillMaxSize().kikoTabInsets().padding(horizontal = 20.dp)) {
        // Maquette 10 : l'icône de filtre seule en haut à droite, au-dessus du titre.
        Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.CenterEnd) {
            Box(
                Modifier
                    .size(44.dp)
                    .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.partners_filter), onClick = onOpenFilters),
                contentAlignment = Alignment.Center,
            ) {
                Icon(KikoIcons.Filter, stringResource(Res.string.partners_filter), tint = Kiko.colors.ink)
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.tab_partners),
                style = Kiko.type.title,
                color = Kiko.colors.ink,
                modifier = Modifier.weight(1f),
            )
            quota?.let { GreetingQuotaPill(it) }
        }
        KikoSearchField(
            query,
            { query = it },
            Modifier.fillMaxWidth(),
            placeholder = stringResource(Res.string.partners_search),
        )
        PartnerChips(learning, onAddLanguage)
        // « Putri#1234 » : on cherche cette personne précise, parmi tout Ziko.
        if (handle != null) {
            HandleResult(handle, findByTag, contentPadding, now, onOpen, onGreet)
            return@Column
        }
        KikoPullToRefresh(refreshing, onRefresh, Modifier.weight(1f).fillMaxWidth()) {
            when (load) {
                PartnersLoad.Loading ->
                    KikoSkeletonRows(stringResource(Res.string.partners_loading), Modifier.padding(top = 8.dp))
                is PartnersLoad.Failed ->
                    KikoScrollable {
                        KikoEmptyState(
                            title = stringResource(Res.string.partners_load_failed),
                            message = load.message,
                            action = stringResource(Res.string.common_retry),
                            onAction = onRetry,
                        )
                    }
                is PartnersLoad.Ready -> {
                    // L'onglet choisi : ceux dont c'est la langue natale.
                    val tab = LearningTabs.selected(learning)
                    val shown =
                        load.partners.filter { it.nativeLanguage == tab }.filtered(PartnerFilter.All, query, now, sheet)
                    if (shown.isEmpty()) {
                        KikoScrollable { NobodyHere(noneAtAll = load.partners.isEmpty(), onInvite, onRetry) }
                    } else {
                        PartnerRows(shown, now, contentPadding, selectedId, onOpen, onGreet)
                    }
                }
            }
        }
    }
}

/** Personne à montrer : inviter quelqu'un si Ziko est vide, changer la recherche sinon. */
@Composable
private fun NobodyHere(noneAtAll: Boolean, onInvite: () -> Unit, onRetry: () -> Unit) {
    if (!noneAtAll) {
        KikoEmptyState(
            title = stringResource(Res.string.no_results_title),
            message = stringResource(Res.string.no_results_message),
        )
        return
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        KikoEmptyState(
            title = stringResource(Res.string.partners_empty_title),
            message = stringResource(Res.string.partners_empty_message),
            action = stringResource(Res.string.invite_action),
            onAction = onInvite,
        )
        KikoLinkButton(stringResource(Res.string.common_refresh), onRetry)
    }
}

/** Les personnes en ligne et réveillées d'abord : ce sont elles qui répondront tout de suite. */
@Composable
private fun PartnerRows(
    shown: List<Partner>,
    now: Instant,
    contentPadding: PaddingValues,
    selectedId: String?,
    onOpen: (Partner) -> Unit,
    onGreet: (Partner) -> Unit,
) {
    val (availableNow, later) = shown.partition { it.isAvailableNow(now) }
    val grouped = availableNow.isNotEmpty() && later.isNotEmpty()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        if (availableNow.isNotEmpty()) {
            item(key = "now-label") {
                AvailableLabel(stringResource(Res.string.partners_available_now, availableNow.size))
            }
        }
        items(availableNow, key = { it.id }) { PartnerItem(it, now, onOpen, onGreet, selected = it.id == selectedId) }
        if (grouped) {
            item(key = "later-label") {
                KikoSectionLabel(
                    stringResource(Res.string.partners_later),
                    Modifier.padding(top = 18.dp, bottom = 2.dp),
                )
            }
        }
        items(later, key = { it.id }) { PartnerItem(it, now, onOpen, onGreet, selected = it.id == selectedId) }
    }
}

/**
 * En haut de la liste : un onglet par langue que j'apprends (« + » en ajoute).
 * Les pays, les langues parlées et « Dispo à mes heures » sont dans le panneau Filtrer.
 */
@Composable
private fun PartnerChips(learning: String, onAddLanguage: () -> Unit) {
    LearningLanguageTabs(learning, onAddLanguage, Modifier.padding(top = 12.dp, bottom = 4.dp))
}

/** La nuit (ou un fuseau inconnu, peint en nuit) : étoiles et lune par-dessus le fond. */
private fun skyDecor(moment: KikoTimeOfDay?, sky: Color): Modifier =
    if (moment == null || moment == KikoTimeOfDay.Night) Modifier.drawBehind { nightSky(sky) } else Modifier

/** Le ciel de nuit du bandeau (maquette 12) : quelques étoiles et un croissant de lune. */
private fun DrawScope.nightSky(sky: Color) {
    val star = Color.White.copy(alpha = 0.85f)
    NightStars.forEach { (x, y, r) ->
        drawCircle(star, radius = r.dp.toPx(), center = Offset(size.width * x, size.height * y))
    }
    val moon = Offset(size.width * MOON_X, size.height * MOON_Y)
    val radius = 13.dp.toPx()
    drawCircle(Color(0xFFFFF1C2), radius = radius, center = moon)
    drawCircle(sky, radius = radius, center = moon + Offset(radius * 0.55f, -radius * 0.35f))
}

private val NightStars =
    listOf(
        Triple(0.38f, 0.30f, 1.6f),
        Triple(0.52f, 0.62f, 1.2f),
        Triple(0.62f, 0.22f, 1.8f),
        Triple(0.86f, 0.55f, 1.4f),
        Triple(0.93f, 0.20f, 1.1f),
        Triple(0.27f, 0.72f, 1.1f),
    )

private const val MOON_X = 0.74f
private const val MOON_Y = 0.42f

/**
 * Fiche d'un partenaire (écran 12) : le ciel de chez lui en bandeau, la photo qui déborde,
 * Saluer à droite, puis langues, préférence de correction et intérêts.
 * Sans [onGreet], c'est ma propre fiche (« Voir mon profil ») : pas de bouton Saluer.
 */
@Composable
internal fun PartnerProfile(
    partner: Partner,
    /** null : la liste est à côté, il n'y a pas où revenir. */
    onBack: (() -> Unit)?,
    onGreet: (() -> Unit)?,
    activity: @Composable () -> Unit = {},
) {
    val c = Kiko.colors
    val now = Clock.System.now()
    val clock = localClock(partner.timeZone, now)
    val sky = skyColor(clock?.moment)
    val cover = rememberPhoto(partner.coverPath)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Le bandeau : la couverture choisie par la personne, sinon le ciel de chez elle.
        Box(Modifier.fillMaxWidth().background(sky).then(skyDecor(clock?.moment, sky))) {
            cover?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
            Box(Modifier.fillMaxWidth().safeDrawingPadding().height(110.dp).padding(12.dp)) {
                if (onBack != null) {
                    app.kiko.ui.components.KikoCircleButton(
                        icon = KikoIcons.Back,
                        contentDescription = stringResource(Res.string.common_back),
                        onClick = onBack,
                        onDark = cover != null || clock?.moment == KikoTimeOfDay.Night,
                    )
                }
            }
        }
        Column(
            Modifier.kikoCentered().padding(horizontal = 20.dp).offset(y = (-46).dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                KikoAvatar(
                    partner.firstName,
                    size = 92.dp,
                    online = partner.isOnline(now),
                    ring = true,
                    image = rememberPhoto(partner.avatarPath),
                )
                Spacer(Modifier.weight(1f))
                if (onGreet != null) {
                    KikoButton(
                        stringResource(Res.string.common_greet),
                        onGreet,
                        style = KikoButtonStyle.Sun,
                        size = KikoButtonSize.Small,
                        icon = KikoIcons.Wave,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        stringResource(Res.string.name_age, partner.firstName, partner.age),
                        style = Kiko.type.titleSmall,
                        color = c.ink,
                    )
                    if (partner.verified) KikoVerifiedBadge()
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    partner.allNativeLanguages.forEach { code -> KikoFlag(code) }
                    val place =
                        listOfNotNull(
                            partner.city,
                            clock?.let {
                                stringResource(
                                    Res.string.time_at_with_moment,
                                    it.time,
                                    partner.firstName,
                                    stringResource(it.momentLabel),
                                )
                            },
                            if (partner.isOnline(now)) stringResource(Res.string.online_lower) else null,
                        ).joinToString(" · ")
                    Text(place, style = Kiko.type.caption, color = c.mid)
                }
            }

            // Les centres d'intérêt tiennent lieu de bio, sous le nom, comme sur la maquette.
            if (partner.interests.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    partner.interests.forEach { interest ->
                        KikoTag(
                            if (interest in partner.commonInterests) {
                                stringResource(
                                    Res.string.interest_in_common,
                                    interestLabel(interest),
                                )
                            } else {
                                interestLabel(interest)
                            },
                            style = if (interest in partner.commonInterests) KikoTagStyle.Ok else KikoTagStyle.Neutral,
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                partner.allNativeLanguages.forEach { code ->
                    LanguagePill(code) {
                        app.kiko.ui.components.KikoNativeBadge(compact = true)
                    }
                }
                partner.allLearningLanguages.forEach { entry ->
                    LanguagePill(entry.code) { KikoLevelBadge(entry.level) }
                }
            }
            partner.correctionLine()?.let { line ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        KikoIcons.Notebook,
                        contentDescription = null,
                        tint = c.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(stringResource(line), style = Kiko.type.captionStrong, color = c.ink)
                }
            }

            activity()
            // La note dépend de qui regarde : elle n'a pas de sens sur ma propre fiche.
            if (onGreet != null) {
                KikoMascotNote(
                    stringResource(Res.string.no_call_before_partners, partner.firstName),
                    Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun LanguagePill(
    code: String,
    badge: @Composable () -> Unit,
) {
    val c = Kiko.colors
    Row(
        Modifier
            .background(c.surface, RoundedCornerShape(14.dp))
            .border(2.dp, c.hair, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        KikoFlag(code)
        Text(Languages.byCode(code)?.displayName() ?: code.uppercase(), style = Kiko.type.captionStrong, color = c.ink)
        badge()
    }
}

