package app.kiko.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import app.kiko.notifications.NotificationController
import app.kiko.notifications.NotificationSettings
import app.kiko.plus.PlusBadge
import app.kiko.plus.PlusCardBand
import app.kiko.plus.PlusController
import app.kiko.plus.PlusProfile
import app.kiko.plus.PlusRoute
import app.kiko.plus.goldRing
import app.kiko.plus.memberCard
import app.kiko.partners.HandleTag
import app.kiko.resources.Res
import app.kiko.resources.common_back
import app.kiko.resources.me_city_time
import app.kiko.resources.me_delete_account
import app.kiko.resources.me_edit_profile
import app.kiko.resources.me_notebook_due
import app.kiko.resources.me_notebook_empty
import app.kiko.resources.me_notebook_review
import app.kiko.resources.me_notebook_title
import app.kiko.resources.me_notebook_up_to_date
import app.kiko.resources.me_notebook_words
import app.kiko.resources.me_settings
import app.kiko.resources.me_sign_out
import app.kiko.resources.me_stat_corrections
import app.kiko.resources.me_stat_streaks
import app.kiko.resources.me_stat_words
import app.kiko.resources.me_title
import app.kiko.resources.me_view_profile
import app.kiko.resources.plus_free_days
import app.kiko.resources.plus_gift_to
import app.kiko.resources.plus_my_card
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
import app.kiko.ui.components.KikoIconButton
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMenuRow
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.avatarImage
import app.kiko.ui.components.guarded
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

/** Largeur de lecture de l'onglet Moi : sur tablette, la page reste une colonne centrée. */
private val MeMaxWidth = 640.dp

/**
 * L'onglet Moi (maquette 10) : en-tête et réglages, photo, ville et heure, compteurs,
 * la carte Plus (ou l'essai pour qui n'est pas membre), le carnet, les visites et l'abonnement.
 */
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
    onSettings: () -> Unit,
    onPlus: (PlusRoute) -> Unit,
    onTravel: () -> Unit,
    onNotebook: () -> Unit,
    profileService: ProfileService,
    learn: LearnService,
    onPath: () -> Unit,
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
    MeColumn(bottomPadding) {
        MeHeader(stringResource(Res.string.me_title)) {
            KikoIconButton(KikoIcons.Settings, stringResource(Res.string.me_settings), onSettings)
        }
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
        dailyStreak?.let { DailyStreakCard(it, onDailyStreak) }
        MeLanguages(summary.nativeLanguage, summary.learningLanguage, summary.level, path, onPath)
        NotebookCard(withWords, onNotebook)
        week?.let { WeekCard(it) }
        MeProfileRows(stats, toReview, onMyProfile, onProposals, onSettings)
        // La carte Plus n'est pas sur la maquette 31 : elle reste, après le contenu de la page.
        if (member && app.kiko.FeatureFlags.PLUS_ENABLED) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                KikoSectionLabel(stringResource(Res.string.plus_my_card))
                PlusCardBand(memberCard(profile, plus.status, today), onClick = { onPlus(PlusRoute.Card) })
            }
        }
        if (app.kiko.FeatureFlags.PLUS_ENABLED) MeLinks(plus, profile, onPlus, onTravel)
    }
}

/** Réglages, ouverts par la roue de l'onglet Moi : notifications, déconnexion, suppression du compte. */
@Composable
internal fun MeSettingsScreen(
    alerts: NotificationController,
    onBack: () -> Unit,
    onEnableAlerts: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    profileService: ProfileService? = null,
) {
    LaunchedEffect(alerts) { alerts.refreshPermission() }
    // L'écran garde ses touchers : rien ne passe à l'onglet Moi en dessous.
    Box(
        Modifier
            .fillMaxSize()
            .background(Kiko.colors.paper)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
    ) {
        MeColumn(bottomPadding = 24.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                KikoIconButton(KikoIcons.Back, stringResource(Res.string.common_back), onBack)
                Text(stringResource(Res.string.me_settings), style = Kiko.type.titleSmall, color = Kiko.colors.ink)
            }
            profileService?.let { SettingsExtras(it) }
            NotificationSettings(alerts, onEnable = onEnableAlerts)
            KikoButton(
                stringResource(Res.string.me_sign_out),
                onSignOut,
                Modifier.fillMaxWidth(),
                style = KikoButtonStyle.White,
            )
            KikoButton(
                stringResource(Res.string.me_delete_account),
                onDeleteAccount,
                Modifier.fillMaxWidth(),
                style = KikoButtonStyle.Soft,
            )
        }
    }
}

/** Colonne qui défile, centrée et bornée en largeur sur tablette. */
@Composable
private fun MeColumn(
    bottomPadding: Dp,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = MeMaxWidth)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) { content() }
    }
}

@Composable
private fun MeHeader(
    title: String,
    action: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = Kiko.type.title.copy(fontSize = 34.sp, lineHeight = 38.sp),
            color = Kiko.colors.ink,
            modifier = Modifier.weight(1f),
        )
        action()
    }
}

/** Photo (anneau doré pour les membres Plus), prénom, ville et heure, puis les trois compteurs. */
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        KikoAvatar(
            firstName,
            if (member) Modifier.goldRing(4.dp) else Modifier,
            size = if (member) 104.dp else 96.dp,
            image = avatarImage(rememberPhoto(avatarPath)),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    firstName,
                    style = Kiko.type.title,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                tag?.let { HandleTag(firstName, it) }
                if (member) PlusBadge()
            }
            // « 📍 Lyon · il est 22:41 » ; sans ville, l'heure seule n'apprend rien sur son propre profil.
            summary.city?.let {
                Text("📍 " + stringResource(Res.string.me_city_time, it, clock), style = Kiko.type.body, color = c.mid)
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                MeStat(summary.corrections, pluralStringResource(Res.plurals.me_stat_corrections, summary.corrections))
                MeStat(summary.words, pluralStringResource(Res.plurals.me_stat_words, summary.words))
                MeStat(streaks, pluralStringResource(Res.plurals.me_stat_streaks, streaks))
            }
        }
    }
}

@Composable
private fun MeStat(
    value: Int,
    label: String,
) {
    Column {
        Text(value.toString(), style = Kiko.type.name.copy(fontSize = 20.sp), color = Kiko.colors.ink)
        Text(label, style = Kiko.type.body, color = Kiko.colors.mid)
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
    val empty = summary.words == 0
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
