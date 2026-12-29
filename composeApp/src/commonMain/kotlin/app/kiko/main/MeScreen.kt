package app.kiko.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.DailyStreak
import app.kiko.data.LearnService
import app.kiko.data.MeSummary
import app.kiko.data.PathView
import app.kiko.data.ProfilePhotoChanges
import app.kiko.data.ProfileService
import app.kiko.data.ProfileStats
import app.kiko.data.WeekView
import app.kiko.plus.PlusBadge
import app.kiko.plus.PlusCardBand
import app.kiko.plus.PlusController
import app.kiko.plus.PlusProfile
import app.kiko.plus.PlusRoute
import app.kiko.plus.goldRing
import app.kiko.plus.memberCard
import app.kiko.partners.HandleTag
import app.kiko.resources.Res
import app.kiko.resources.me_city_time
import app.kiko.resources.me_edit_profile
import app.kiko.resources.me_notebook_due
import app.kiko.resources.me_notebook_empty
import app.kiko.resources.me_notebook_review
import app.kiko.resources.me_notebook_title
import app.kiko.resources.me_notebook_up_to_date
import app.kiko.resources.me_notebook_words
import app.kiko.resources.me_settings
import app.kiko.resources.me_stat_corrections
import app.kiko.resources.me_stat_streaks
import app.kiko.resources.me_stat_words
import app.kiko.resources.me_tile_days
import app.kiko.resources.me_tile_visits
import app.kiko.resources.me_title
import app.kiko.resources.me_view_profile
import app.kiko.resources.plus_free_days
import app.kiko.resources.plus_gift_to
import app.kiko.resources.plus_my_subscription
import app.kiko.resources.plus_plan_value
import app.kiko.resources.plus_profile_visits
import app.kiko.resources.plus_travel_mode
import app.kiko.resources.plus_try
import app.kiko.resources.plus_visits_week
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoColumns
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMenuRow
import app.kiko.ui.components.KikoReadingWidth
import app.kiko.ui.components.KikoTwoColumnsMax
import app.kiko.ui.components.KikoTwoColumnsWidth
import app.kiko.ui.components.guarded
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.components.kikoTabInsets
import app.kiko.ui.components.relief
import app.kiko.ui.components.rememberPhoto
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * L'onglet Moi (maquette 10) : en-tête et réglages, photo, ville et heure, compteurs,
 * la carte Plus (ou l'essai pour qui n'est pas membre), le carnet, les visites et l'abonnement.
 */
@Suppress("CyclomaticComplexMethod") // l'onglet à plat, dans l'ordre de la maquette
@OptIn(ExperimentalTime::class)
@Composable
internal fun MeTab(
    firstName: String,
    summary: MeSummary,
    /** Discussions où une série est en cours. */
    streaks: Int,
    plus: PlusController,
    profile: PlusProfile,
    bottomPadding: Dp,
    onSettings: (SettingsSection) -> Unit,
    onPlus: (PlusRoute) -> Unit,
    onTravel: () -> Unit,
    onNotebook: () -> Unit,
    profileService: ProfileService,
    learn: LearnService,
    /** null : le parcours n'est pas encore ouvert (première discussion). */
    onPath: (() -> Unit)?,
    onInvite: () -> Unit,
    onMyProfile: () -> Unit,
    onProposals: () -> Unit,
    onEditProfile: () -> Unit,
    /** La série du jour ; null tant que le serveur n'a pas répondu. */
    dailyStreak: DailyStreak? = null,
    onDailyStreak: () -> Unit = {},
    /** Mon numéro, pour « Prénom#1234 » ; null tant que le serveur n'a pas répondu. */
    myTag: Int? = null,
) {
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    val member = plus.isMember
    var stats by remember { mutableStateOf<ProfileStats?>(null) }
    var week by remember { mutableStateOf<WeekView?>(null) }
    var path by remember { mutableStateOf<PathView?>(null) }
    var toReview by remember { mutableStateOf(false) }
    // Une photo changée dans « Modifier le profil » : on relit le résumé (qui donne la photo).
    val photoChanges by ProfilePhotoChanges.count.collectAsState()
    LaunchedEffect(profileService, learn, summary, photoChanges) {
        stats = guarded({}) { profileService.stats() } ?: stats
        week = guarded({}) { profileService.week() } ?: week
        path = guarded({}) { learn.path(summary.learningLanguage) } ?: path
        toReview = guarded({}) { learn.proposalsToReview().isNotEmpty() } ?: false
    }
    // Le carnet vit maintenant côté serveur : ses compteurs passent avant ceux du résumé.
    val withWords = stats?.let { summary.copy(words = it.words, wordsDueToday = it.wordsDue) } ?: summary
    MeColumn(bottomPadding) { wide ->
        MeHeader(stringResource(Res.string.me_title)) {
            app.kiko.ui.components.KikoCircleButton(
                KikoIcons.Settings,
                stringResource(Res.string.me_settings),
                { onSettings(SettingsSection.Hub) },
            )
        }
        KikoColumns(
            wide,
            MeSpacing,
            start = {
                // Ordre de la maquette 31 : identité, deux boutons, langues, carnet, semaine, lignes.
                MeIdentity(firstName.trim(), withWords, streaks, member, stats?.avatarPath, myTag)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KikoButton(
                        stringResource(Res.string.me_edit_profile),
                        onEditProfile,
                        Modifier.weight(1f),
                        style = KikoButtonStyle.Plain,
                        size = KikoButtonSize.Small,
                        keepCase = true,
                    )
                    KikoButton(
                        stringResource(Res.string.me_view_profile),
                        onMyProfile,
                        Modifier.weight(1f),
                        style = KikoButtonStyle.Plain,
                        size = KikoButtonSize.Small,
                        keepCase = true,
                    )
                }
                MeHighlightsRow(
                    streakDays = dailyStreak?.days ?: streaks,
                    visits = plus.visits,
                    showVisits = app.kiko.FeatureFlags.PLUS_ENABLED,
                    onStreak = onDailyStreak,
                    onVisits = { onPlus(PlusRoute.Visits) },
                )
                if (member && app.kiko.FeatureFlags.PLUS_ENABLED) {
                    PlusCardBand(memberCard(profile, plus.status, today), onClick = { onPlus(PlusRoute.Card) })
                }
                if (wide) week?.let { WeekCard(it) }
            },
            end = {
                MeLanguages(
                    summary.nativeLanguages.ifEmpty { listOfNotNull(summary.nativeLanguage) },
                    summary.allLearningLanguages,
                    path.takeIf { onPath != null },
                    onPath,
                )
                NotebookCard(withWords, onNotebook)
                if (!wide) week?.let { WeekCard(it) }
                MeProfileRows(stats, toReview, onMyProfile, onProposals, onSettings, onInvite)
                if (app.kiko.FeatureFlags.PLUS_ENABLED) MeLinks(plus, profile, onPlus, onTravel)
            },
        )
    }
}

/** Colonne qui défile, centrée et bornée en largeur ; sur deux colonnes quand la tablette est couchée. */
@Composable
private fun MeColumn(
    bottomPadding: Dp,
    content: @Composable (wide: Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().kikoTabInsets()) {
        val wide = maxWidth >= KikoTwoColumnsWidth
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .kikoCentered(if (wide) KikoTwoColumnsMax else KikoReadingWidth)
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(MeSpacing),
        ) { content(wide) }
    }
}

private val MeSpacing = 22.dp

@Composable
private fun MeHeader(
    title: String,
    action: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = Kiko.type.title.copy(fontSize = 30.sp, lineHeight = 34.sp),
            color = Kiko.colors.ink,
            modifier = Modifier.weight(1f),
        )
        action()
    }
}

/** Photo (anneau doré pour Plus), prénom calibré, ville/heure, puis les 3 compteurs centrés. */
@OptIn(ExperimentalTime::class)
@Composable
private fun MeIdentity(
    firstName: String,
    summary: MeSummary,
    streaks: Int,
    member: Boolean,
    avatarPath: String?,
    /** Mon numéro : « #0420 » à côté du prénom, un toucher copie « Martin#0420 ». */
    tag: Int? = null,
) {
    val c = Kiko.colors
    val zone =
        remember(summary.timeZone) {
            summary.timeZone?.let { runCatching { TimeZone.of(it) }.getOrNull() } ?: TimeZone.currentSystemDefault()
        }
    var clock by remember(zone) { mutableStateOf(clockLabel(zone)) }
    LaunchedEffect(zone) {
        while (true) {
            clock = clockLabel(zone)
            delay(CLOCK_REFRESH_MS)
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            KikoAvatar(
                firstName,
                if (member) Modifier.goldRing(3.dp) else Modifier,
                size = if (member) 76.dp else 72.dp,
                image = rememberPhoto(avatarPath),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        firstName,
                        style = Kiko.type.title.copy(fontSize = 23.sp, lineHeight = 27.sp),
                        color = c.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    tag?.let { HandleTag(firstName, it) }
                    if (member) PlusBadge()
                }
                summary.city?.let {
                    Text(
                        stringResource(Res.string.me_city_time, it, clock),
                        style = Kiko.type.caption.copy(fontSize = 13.5.sp),
                        color = c.mid,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        app.kiko.ui.components.KikoCard(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MeStat(
                    summary.corrections,
                    pluralStringResource(Res.plurals.me_stat_corrections, summary.corrections),
                    Modifier.weight(1f),
                )
                Box(Modifier.width(1.dp).height(26.dp).background(c.hair))
                MeStat(
                    summary.words,
                    pluralStringResource(Res.plurals.me_stat_words, summary.words),
                    Modifier.weight(1f),
                )
                Box(Modifier.width(1.dp).height(26.dp).background(c.hair))
                MeStat(
                    streaks,
                    pluralStringResource(Res.plurals.me_stat_streaks, streaks),
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MeStat(
    value: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            value.toString(),
            style = Kiko.type.name.copy(fontSize = 19.sp, fontWeight = FontWeight.ExtraBold),
            color = Kiko.colors.ink,
        )
        Text(
            label,
            style = Kiko.type.micro.copy(fontSize = 12.sp),
            color = Kiko.colors.mid,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Duo de tuiles compactes en haut de l'onglet Moi : série du jour à gauche, visites de profil à droite
 * (avec aperçu flouté du dernier visiteur quand il y en a).
 */
@Composable
private fun MeHighlightsRow(
    streakDays: Int,
    visits: List<app.kiko.plus.ProfileVisit>,
    showVisits: Boolean,
    onStreak: () -> Unit,
    onVisits: () -> Unit,
) {
    val c = Kiko.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        app.kiko.ui.components.KikoCard(
            modifier = Modifier.weight(1f),
            onClick = onStreak,
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(c.sunLight),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(KikoIcons.Flame, null, tint = c.sunInk, modifier = Modifier.size(18.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        streakDays.toString(),
                        style = Kiko.type.name.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold),
                        color = c.ink,
                    )
                    Text(
                        pluralStringResource(Res.plurals.me_tile_days, streakDays),
                        style = Kiko.type.micro,
                        color = c.mid,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (showVisits) {
            app.kiko.ui.components.KikoCard(
                modifier = Modifier.weight(1f),
                onClick = onVisits,
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(c.primaryLight),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(KikoIcons.Eye, null, tint = c.primaryDark, modifier = Modifier.size(18.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            visits.size.toString(),
                            style = Kiko.type.name.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold),
                            color = c.ink,
                        )
                        Text(
                            stringResource(Res.string.me_tile_visits),
                            style = Kiko.type.micro,
                            color = c.mid,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    visits.firstOrNull()?.let { latest ->
                        Box(Modifier.size(28.dp).clip(CircleShape)) {
                            KikoAvatar(latest.name, Modifier.blur(4.dp), size = 28.dp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * « Mon carnet » : la mascotte, les révisions du jour et le bouton Réviser.
 * Tant que le carnet est vide, la carte explique d'où viendront les mots et mène aux discussions.
 */
@Composable
private fun NotebookCard(
    summary: MeSummary,
    onOpen: () -> Unit,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(24.dp)
    val edge = c.sunEdge.copy(alpha = 0.45f)
    // Un carnet sans mot peut avoir des messages gardés à revoir.
    val empty = summary.words == 0 && summary.wordsDueToday == 0
    // Maquette 31 : « 47 mots · 8 à revoir aujourd'hui ».
    val words = pluralStringResource(Res.plurals.me_notebook_words, summary.words, summary.words)
    val detail =
        when {
            empty -> stringResource(Res.string.me_notebook_empty)
            summary.wordsDueToday > 0 ->
                "$words · " +
                    pluralStringResource(Res.plurals.me_notebook_due, summary.wordsDueToday, summary.wordsDueToday)
            else -> "$words · " + stringResource(Res.string.me_notebook_up_to_date)
        }
    Row(
        Modifier
            .fillMaxWidth()
            .relief(shape, c.sunLight, edge, KikoDepth.large, borderColor = edge)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        KikoMascot(size = 64.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(Res.string.me_notebook_title),
                style = Kiko.type.name.copy(fontSize = 20.sp),
                color = c.ink,
            )
            Text(detail, style = Kiko.type.caption, color = c.mid)
        }
        KikoButton(
            stringResource(Res.string.me_notebook_review),
            onOpen,
            size = KikoButtonSize.Small,
            keepCase = true,
        )
    }
}

/**
 * Les lignes sous le carnet. Membre : visites de la semaine et abonnement, comme sur la maquette.
 * Sinon : l'essai gratuit d'abord, puis les visites. Le mode voyage et le cadeau suivent.
 */
@Composable
private fun MeLinks(
    plus: PlusController,
    profile: PlusProfile,
    onPlus: (PlusRoute) -> Unit,
    onTravel: () -> Unit,
) {
    val visits = plus.visits.size
    val visitsLabel = if (visits == 0) null else stringResource(Res.string.plus_visits_week, visits)
    val giftTo = profile.partnerId?.let { id -> profile.partnerName?.let { PlusRoute.Gift(id, it) } }
    Column {
        if (!plus.isMember) {
            KikoMenuRow(
                stringResource(Res.string.plus_try),
                icon = KikoIcons.Trophy,
                value = stringResource(Res.string.plus_free_days, plus.offers.trialDays),
                onClick = { onPlus(PlusRoute.Paywall) },
            )
        }
        KikoMenuRow(
            stringResource(Res.string.plus_profile_visits),
            icon = KikoIcons.Eye,
            value = visitsLabel,
            onClick = { onPlus(PlusRoute.Visits) },
        )
        if (plus.isMember) {
            val plan =
                plus.status.plan?.let {
                    stringResource(Res.string.plus_plan_value, stringResource(it.title))
                } ?: "Plus"
            KikoMenuRow(
                stringResource(Res.string.plus_my_subscription),
                icon = KikoIcons.Me,
                value = plan,
                onClick = { onPlus(PlusRoute.Manage) },
            )
        }
        KikoMenuRow(stringResource(Res.string.plus_travel_mode), icon = KikoIcons.Flag, onClick = onTravel)
        giftTo?.let {
            KikoMenuRow(
                stringResource(Res.string.plus_gift_to, it.partnerName),
                icon = KikoIcons.Plus,
                onClick = { onPlus(it) },
            )
        }
    }
}

@OptIn(ExperimentalTime::class)
private fun clockLabel(zone: TimeZone): String {
    val now = Clock.System.now().toLocalDateTime(zone)
    return "${now.hour.toString().padStart(2, '0')}:${now.minute.toString().padStart(2, '0')}"
}

private const val CLOCK_REFRESH_MS = 20_000L
