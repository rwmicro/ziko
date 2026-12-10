@file:OptIn(ExperimentalTime::class)

package app.kiko.partners

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.data.AccountException
import app.kiko.data.FeedService
import app.kiko.data.GREETING_LIMIT_MESSAGE
import app.kiko.data.Partner
import app.kiko.data.PartnerService
import app.kiko.data.ProfileService
import app.kiko.data.describe
import app.kiko.feed.ProfileActivity
import app.kiko.i18n.interestLabel
import app.kiko.resources.Res
import app.kiko.resources.common_back
import app.kiko.resources.common_greet
import app.kiko.resources.common_refresh
import app.kiko.resources.common_retry
import app.kiko.resources.common_send
import app.kiko.resources.common_sending
import app.kiko.resources.counter
import app.kiko.resources.err_unknown_short
import app.kiko.resources.greet_back_to_ideas
import app.kiko.resources.greet_other_idea
import app.kiko.resources.greet_own_label
import app.kiko.resources.greet_sent_toast
import app.kiko.resources.greet_their_language
import app.kiko.resources.greet_tip
import app.kiko.resources.greet_tip_common
import app.kiko.resources.greet_title
import app.kiko.resources.greet_write_own
import app.kiko.resources.interest_in_common
import app.kiko.resources.name_age
import app.kiko.resources.native_lower
import app.kiko.resources.no_call_before_partners
import app.kiko.resources.no_results_message
import app.kiko.resources.no_results_title
import app.kiko.resources.online_lower
import app.kiko.resources.partners_empty_message
import app.kiko.resources.partners_empty_title
import app.kiko.resources.partners_load_failed
import app.kiko.resources.partners_loading
import app.kiko.resources.partners_filter
import app.kiko.resources.partners_filter_active
import app.kiko.resources.partners_search
import app.kiko.resources.tab_partners
import app.kiko.resources.time_at_with_moment
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoFilterChips
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoIconButton
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLevelBadge
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoPartnerRow
import app.kiko.ui.components.KikoSearchField
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoTimeOfDay
import app.kiko.ui.components.KikoTip
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.KikoVerifiedBadge
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

private sealed interface PartnersLoad {
    data object Loading : PartnersLoad

    data class Failed(
        val message: String,
    ) : PartnersLoad

    data class Ready(
        val partners: List<Partner>,
    ) : PartnersLoad
}

/**
 * Onglet Partenaires : la liste, la fiche d'un partenaire et la feuille « Saluer ».
 * [opened] est tenu par l'appelant pour qu'il cache la barre d'onglets sur la fiche.
 */
@Composable
fun PartnersTab(
    service: PartnerService,
    opened: Partner?,
    onOpen: (Partner?) -> Unit,
    contentPadding: PaddingValues,
    onGreeted: () -> Unit = {},
    /** La limite de saluts gratuits est atteinte (maquette 11). */
    onGreetingLimit: () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    /** Publications et avis montrés sur la fiche (maquette 12) ; sans eux, la fiche s'arrête aux intérêts. */
    feed: FeedService? = null,
    profile: ProfileService? = null,
) {
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var load by remember { mutableStateOf<PartnersLoad>(PartnersLoad.Loading) }
    var greeting by remember { mutableStateOf<Partner?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    var sheetFilter by remember { mutableStateOf(PartnerSheetFilter()) }
    var filtersOpen by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        load = PartnersLoad.Loading
        load =
            try {
                PartnersLoad.Ready(service.suggestions())
            } catch (e: AccountException) {
                PartnersLoad.Failed(e.describe() ?: getString(Res.string.err_unknown_short))
            }
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(3000)
            toast = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (opened != null) {
            PartnerProfile(opened, onBack = { onOpen(null) }, onGreet = { greeting = opened }) {
                if (feed != null && profile != null) {
                    ProfileActivity(feed, profile, opened.id, opened.firstName, Modifier.padding(top = 8.dp))
                }
            }
        } else {
            PartnerList(
                load = load,
                contentPadding = contentPadding,
                onRetry = { reload++ },
                onOpen = { onOpen(it) },
                onGreet = { greeting = it },
                sheet = sheetFilter,
                onOpenFilters = { filtersOpen = true },
            )
        }

        // La barre d'onglets passe sous la feuille « Saluer », pas par-dessus.
        if (opened == null) bottomBar()

        // Le panneau couvre la liste : on ne peut pas ouvrir une fiche tant qu'il est là.
        PartnerFilterHost(
            open = filtersOpen,
            partners = (load as? PartnersLoad.Ready)?.partners,
            current = sheetFilter,
            onApply = {
                sheetFilter = it
                filtersOpen = false
            },
            onDismiss = { filtersOpen = false },
        )

        toast?.let {
            KikoToast(it, Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 12.dp))
        }

        greeting?.let { partner ->
            GreetSheet(
                partner = partner,
                onDismiss = { greeting = null },
                onSend = send@{ text ->
                    try {
                        service.greet(partner.id, text)
                    } catch (e: AccountException) {
                        if ((e as? AccountException)?.text != GREETING_LIMIT_MESSAGE) throw e
                        greeting = null
                        onGreetingLimit()
                        return@send
                    }
                    onGreeted()
                    greeting = null
                    onOpen(null)
                    toast = getString(Res.string.greet_sent_toast, partner.firstName)
                    val current = load
                    if (current is PartnersLoad.Ready) {
                        load =
                            PartnersLoad.Ready(
                                current.partners.filterNot { it.id == partner.id },
                            )
                    }
                },
                scopeLaunch = { block -> scope.launch { block() } },
            )
        }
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
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PartnerFilter.All) }
    val now = Clock.System.now()

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
        Text(
            stringResource(Res.string.tab_partners),
            style = Kiko.type.title,
            color = Kiko.colors.ink,
            modifier = Modifier.padding(top = 28.dp, bottom = 12.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KikoSearchField(
                query,
                { query = it },
                Modifier.weight(1f),
                placeholder = stringResource(Res.string.partners_search),
            )
            KikoIconButton(KikoIcons.Filter, stringResource(Res.string.partners_filter), onOpenFilters)
        }
        // Le premier filtre porte le nom de la langue des partenaires, comme la pastille « Espagnol » des maquettes.
        val languageLabel =
            (load as? PartnersLoad.Ready)
                ?.partners
                ?.firstOrNull()
                ?.let { Languages.byCode(it.nativeLanguage)?.displayName() } ?: stringResource(PartnerFilter.All.label)
        val labels = PartnerFilter.entries.associateWith { stringResource(it.label) }

        fun labelOf(f: PartnerFilter) = if (f == PartnerFilter.All) languageLabel else labels.getValue(f)
        // Dernière pastille : ouvre le panneau Filtrer, et compte les filtres actifs.
        val sheetLabel =
            if (sheet.count > 0) {
                stringResource(Res.string.partners_filter_active, sheet.count)
            } else {
                stringResource(Res.string.partners_filter)
            }
        KikoFilterChips(
            options = PartnerFilter.entries.map(::labelOf) + sheetLabel,
            selected = labelOf(filter),
            onSelect = { label ->
                if (label == sheetLabel) {
                    onOpenFilters()
                } else {
                    filter = PartnerFilter.entries.first { labelOf(it) == label }
                }
            },
            dropdowns = setOf(sheetLabel),
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
        )
        when (load) {
            PartnersLoad.Loading ->
                Box(
                    Modifier.fillMaxWidth().padding(top = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(Res.string.partners_loading), style = Kiko.type.body, color = Kiko.colors.mid)
                }
            is PartnersLoad.Failed ->
                KikoEmptyState(
                    title = stringResource(Res.string.partners_load_failed),
                    message = load.message,
                    action = stringResource(Res.string.common_retry),
                    onAction = onRetry,
                )
            is PartnersLoad.Ready -> {
                val shown = load.partners.filtered(filter, query, now, sheet)
                if (shown.isEmpty()) {
                    if (load.partners.isEmpty()) {
                        KikoEmptyState(
                            title = stringResource(Res.string.partners_empty_title),
                            message = stringResource(Res.string.partners_empty_message),
                            action = stringResource(Res.string.common_refresh),
                            onAction = onRetry,
                        )
                    } else {
                        KikoEmptyState(
                            title = stringResource(Res.string.no_results_title),
                            message = stringResource(Res.string.no_results_message),
                        )
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), contentPadding = contentPadding) {
                        items(shown, key = { it.id }) { partner ->
                            val clock = localClock(partner.timeZone, now)
                            KikoPartnerRow(
                                name = partner.firstName,
                                age = partner.age,
                                meta = partner.metaLine(),
                                verified = partner.verified,
                                online = partner.isOnline(now),
                                flag = partner.nativeLanguage,
                                localTime = clock?.time,
                                timeOfDay = clock?.moment ?: KikoTimeOfDay.Day,
                                onClick = { onOpen(partner) },
                                onWave = { onGreet(partner) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Fiche d'un partenaire (écran 12) : le ciel de chez lui en bandeau, la photo qui déborde,
 * Saluer à droite, puis langues, préférence de correction et intérêts.
 */
@Composable
private fun PartnerProfile(
    partner: Partner,
    onBack: () -> Unit,
    onGreet: () -> Unit,
    activity: @Composable () -> Unit = {},
) {
    val c = Kiko.colors
    val now = Clock.System.now()
    val clock = localClock(partner.timeZone, now)
    val sky =
        when (clock?.moment) {
            KikoTimeOfDay.Dawn -> Color(0xFFF6A27A)
            KikoTimeOfDay.Day -> Color(0xFF8CC8EE)
            KikoTimeOfDay.Dusk -> Color(0xFFE9825F)
            KikoTimeOfDay.Night, null -> Color(0xFF2E3170)
        }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(sky)
                    .safeDrawingPadding()
                    .height(110.dp)
                    .padding(12.dp),
            ) {
                KikoIconButton(KikoIcons.Back, stringResource(Res.string.common_back), onBack)
            }
        }
        Column(
            Modifier.padding(horizontal = 20.dp).offset(y = (-46).dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                KikoAvatar(partner.firstName, size = 92.dp, online = partner.isOnline(now), ring = true)
                Spacer(Modifier.weight(1f))
                KikoButton(
                    stringResource(Res.string.common_greet),
                    onGreet,
                    style = KikoButtonStyle.Sun,
                    size = KikoButtonSize.Small,
                    icon = KikoIcons.Wave,
                )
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
                    KikoFlag(partner.nativeLanguage)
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
                LanguagePill(
                    partner.nativeLanguage,
                ) { Text(stringResource(Res.string.native_lower), style = Kiko.type.captionStrong, color = c.ink) }
                LanguagePill(partner.learningLanguage) { partner.learningLevel?.let { KikoLevelBadge(it) } }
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
            KikoMascotNote(
                stringResource(Res.string.no_call_before_partners, partner.firstName),
                Modifier.padding(top = 8.dp),
            )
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

/** Feuille « Saluer » : Lézo propose une idée dans la langue du partenaire, ou on écrit soi-même. */
@Composable
private fun GreetSheet(
    partner: Partner,
    onDismiss: () -> Unit,
    onSend: suspend (String) -> Unit,
    scopeLaunch: (suspend () -> Unit) -> Unit,
) {
    val ideas = remember(partner.id) { icebreakersFor(partner.commonInterests) }
    var index by remember(partner.id) { mutableIntStateOf(0) }
    var custom by remember(partner.id) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val idea = ideas[index % ideas.size]
    val message = custom ?: idea.textIn(partner.nativeLanguage)

    fun send() {
        if (busy || message.isBlank()) return
        busy = true
        error = null
        scopeLaunch {
            try {
                onSend(message)
            } catch (e: AccountException) {
                error = e.describe()
            } finally {
                busy = false
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { if (!busy) onDismiss() },
        )
        KikoSheet(
            stringResource(Res.string.greet_title, partner.firstName),
            counter =
                if (custom == null) {
                    stringResource(
                        Res.string.counter,
                        index % ideas.size + 1,
                        ideas.size,
                    )
                } else {
                    null
                },
            modifier =
                Modifier
                    .align(
                        Alignment.BottomCenter,
                    ).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
            if (custom == null) {
                val topic = idea.topic
                KikoTip(
                    if (topic != null) {
                        stringResource(Res.string.greet_tip_common, interestLabel(topic).lowercase())
                    } else {
                        stringResource(Res.string.greet_tip)
                    },
                )
                KikoCard(Modifier.fillMaxWidth()) {
                    if (topic != null) {
                        KikoTag(
                            stringResource(Res.string.interest_in_common, interestLabel(topic)),
                            style = KikoTagStyle.Ok,
                        )
                    }
                    Text(
                        idea.textIn(partner.nativeLanguage),
                        style = Kiko.type.name.copy(fontWeight = FontWeight.ExtraBold),
                        color = Kiko.colors.ink,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    if (partner.learningLanguage != partner.nativeLanguage) {
                        Text(
                            idea.textIn(partner.learningLanguage),
                            style = Kiko.type.caption,
                            color = Kiko.colors.mid,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KikoButton(
                        stringResource(Res.string.greet_other_idea),
                        { index++ },
                        Modifier.weight(1f),
                        style = KikoButtonStyle.White,
                        enabled = !busy,
                    )
                    KikoButton(
                        stringResource(if (busy) Res.string.common_sending else Res.string.common_send),
                        ::send,
                        Modifier.weight(1f),
                        enabled = !busy,
                    )
                }
                KikoLinkButton(
                    stringResource(Res.string.greet_write_own),
                    { custom = idea.textIn(partner.nativeLanguage) },
                    Modifier.align(Alignment.CenterHorizontally),
                )
            } else {
                val language =
                    Languages
                        .byCode(
                            partner.nativeLanguage,
                        )?.inSentence() ?: stringResource(Res.string.greet_their_language)
                KikoTextField(
                    value = custom.orEmpty(),
                    onValueChange = { custom = it.take(500) },
                    label = stringResource(Res.string.greet_own_label, language),
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth(),
                )
                KikoButton(
                    stringResource(if (busy) Res.string.common_sending else Res.string.common_send),
                    ::send,
                    Modifier.fillMaxWidth(),
                    enabled = !busy && message.isNotBlank(),
                )
                KikoLinkButton(
                    stringResource(Res.string.greet_back_to_ideas),
                    { custom = null },
                    Modifier.align(Alignment.CenterHorizontally),
                )
            }
            error?.let { Text(it, style = Kiko.type.captionStrong, color = Kiko.colors.error) }
        }
    }
}
