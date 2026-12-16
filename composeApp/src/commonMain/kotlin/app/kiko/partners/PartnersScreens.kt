@file:OptIn(ExperimentalTime::class)

package app.kiko.partners

import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.data.AccountException
import app.kiko.data.FeedService
import app.kiko.data.GREETING_LIMIT_MESSAGE
import app.kiko.data.GreetingQuota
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
import app.kiko.resources.partners_all_countries
import app.kiko.resources.partners_available_chip
import app.kiko.resources.partners_available_now
import app.kiko.resources.partners_countries_count
import app.kiko.resources.partners_empty_message
import app.kiko.resources.partners_empty_title
import app.kiko.resources.partners_filter
import app.kiko.resources.partners_filter_active
import app.kiko.resources.partners_later
import app.kiko.resources.partners_load_failed
import app.kiko.resources.partners_loading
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
import app.kiko.ui.components.KikoSearchField
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoTimeOfDay
import app.kiko.ui.components.KikoTip
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.KikoVerifiedBadge
import app.kiko.ui.components.avatarImage
import app.kiko.ui.components.rememberPhoto
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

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
    var quota by remember { mutableStateOf<GreetingQuota?>(null) }
    var greetedCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload, greetedCount) { quota = service.greetingQuota() }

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
                onSheetChange = { sheetFilter = it },
                onOpenFilters = { filtersOpen = true },
                quota = quota,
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
                    greetedCount++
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
    onSheetChange: (PartnerSheetFilter) -> Unit,
    onOpenFilters: () -> Unit,
    quota: GreetingQuota?,
) {
    var query by remember { mutableStateOf("") }
    val now = Clock.System.now()

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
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
        PartnerChips(load, sheet, onSheetChange, onOpenFilters)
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
                val shown = load.partners.filtered(PartnerFilter.All, query, now, sheet)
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
                    // Les personnes en ligne et réveillées d'abord : ce sont elles qui répondront tout de suite.
                    val (availableNow, later) = shown.partition { it.isAvailableNow(now) }
                    val grouped = availableNow.isNotEmpty() && later.isNotEmpty()
                    LazyColumn(Modifier.weight(1f), contentPadding = contentPadding) {
                        if (availableNow.isNotEmpty()) {
                            item(key = "now-label") {
                                AvailableLabel(stringResource(Res.string.partners_available_now, availableNow.size))
                            }
                        }
                        items(availableNow, key = { it.id }) { partner -> PartnerItem(partner, now, onOpen, onGreet) }
                        if (grouped) {
                            item(key = "later-label") {
                                KikoSectionLabel(
                                    stringResource(Res.string.partners_later),
                                    Modifier.padding(top = 18.dp, bottom = 2.dp),
                                )
                            }
                        }
                        items(later, key = { it.id }) { partner -> PartnerItem(partner, now, onOpen, onGreet) }
                    }
                }
            }
        }
    }
}

/**
 * Les trois pastilles de la maquette 10 : la langue et les pays ouvrent le panneau Filtrer,
 * « Dispo à mes heures » garde ceux qui sont réveillés pendant mes soirées.
 */
@Composable
private fun PartnerChips(
    load: PartnersLoad,
    sheet: PartnerSheetFilter,
    onSheetChange: (PartnerSheetFilter) -> Unit,
    onOpenFilters: () -> Unit,
) {
    // Plusieurs langues choisies : « Filtres · 2 », sans drapeau.
    val languageCode =
        if (sheet.languages.size > 1) {
            null
        } else {
            sheet.languages.singleOrNull() ?: (load as? PartnersLoad.Ready)?.partners?.firstOrNull()?.nativeLanguage
        }
    val languageLabel = languageChipLabel(languageCode, sheet.languages.size)
    val countryLabel = countryChipLabel(sheet.countries)
    val availableLabel = stringResource(Res.string.partners_available_chip)
    val evenings = Availability.Evenings in sheet.availability
    KikoFilterChips(
        options = listOf(languageLabel, countryLabel, availableLabel),
        selected = languageLabel,
        onSelect = { label ->
            if (label == availableLabel) {
                onSheetChange(sheet.copy(availability = sheet.availability.toggle(Availability.Evenings)))
            } else {
                onOpenFilters()
            }
        },
        dropdowns = setOf(languageLabel, countryLabel),
        alsoSelected = buildSet {
            if (sheet.countries.isNotEmpty()) add(countryLabel)
            if (evenings) add(availableLabel)
        },
        flags = listOfNotNull(languageCode?.let { languageLabel to it }).toMap(),
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun languageChipLabel(code: String?, chosen: Int): String =
    when {
        chosen > 1 -> stringResource(Res.string.partners_filter_active, chosen)
        code != null -> Languages.byCode(code)?.displayName() ?: code.uppercase()
        else -> stringResource(PartnerFilter.All.label)
    }

@Composable
private fun countryChipLabel(countries: Set<String>): String =
    when (countries.size) {
        0 -> stringResource(Res.string.partners_all_countries)
        1 -> countryName(countries.single())
        else -> stringResource(Res.string.partners_countries_count, countries.size)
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
    onBack: () -> Unit,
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
                KikoIconButton(KikoIcons.Back, stringResource(Res.string.common_back), onBack)
            }
        }
        Column(
            Modifier.padding(horizontal = 20.dp).offset(y = (-46).dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                KikoAvatar(
                    partner.firstName,
                    size = 92.dp,
                    online = partner.isOnline(now),
                    ring = true,
                    image = avatarImage(rememberPhoto(partner.avatarPath)),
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
