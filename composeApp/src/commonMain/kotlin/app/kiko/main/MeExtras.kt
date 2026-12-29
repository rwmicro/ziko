package app.kiko.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.data.FeedService
import app.kiko.data.LearningLanguage
import app.kiko.data.Partner
import app.kiko.data.PartnerService
import app.kiko.data.Post
import app.kiko.data.ProfileService
import app.kiko.data.ProfileStats
import app.kiko.data.WeekView
import app.kiko.feed.ProfileActivity
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.i18n.uiLanguage
import app.kiko.partners.PartnerProfile
import app.kiko.partners.countryFlag
import app.kiko.resources.Res
import app.kiko.resources.badge_native
import app.kiko.resources.invite_action
import app.kiko.resources.invite_detail
import app.kiko.resources.me_account
import app.kiko.resources.me_account_value
import app.kiko.resources.me_app_icon
import app.kiko.resources.me_app_language
import app.kiko.resources.me_help
import app.kiko.resources.me_help_value
import app.kiko.resources.me_notifications
import app.kiko.resources.me_notifications_value
import app.kiko.resources.me_posts
import app.kiko.resources.me_profile_title
import app.kiko.resources.me_proposals
import app.kiko.resources.me_reviews
import app.kiko.resources.me_reviews_value
import app.kiko.resources.me_security
import app.kiko.resources.me_security_value
import app.kiko.resources.me_week
import app.kiko.resources.me_week_detail
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLevelBadge
import app.kiko.ui.components.KikoMenuRow
import app.kiko.ui.components.KikoNativeBadge
import app.kiko.ui.components.guarded
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Mes langues, sans encadré : les natales, puis les apprises avec leur niveau. Le parcours est dans le Carnet. */
@Composable
internal fun MeLanguages(natives: List<String>, learnings: List<LearningLanguage>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        natives.forEach { code ->
            LanguageLine(code) { KikoNativeBadge(text = stringResource(Res.string.badge_native)) }
        }
        learnings.forEach { entry -> LanguageLine(entry.code) { KikoLevelBadge(entry.level) } }
    }
}

@Composable
private fun LanguageLine(code: String, badge: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        KikoFlag(code, width = 28.dp)
        Text(
            Languages.byCode(code)?.displayName() ?: code,
            style = Kiko.type.bodyStrong,
            color = Kiko.colors.ink,
            modifier = Modifier.weight(1f),
        )
        badge()
    }
}

/**
 * Cette semaine (maquette 31) : le titre et le résumé sur une ligne, puis un carré par jour,
 * sarcelle les jours où l'on a parlé, aujourd'hui entouré.
 */
@Composable
internal fun WeekCard(week: WeekView) {
    val c = Kiko.colors
    val hours = week.talkSeconds / 3600
    val minutes = (week.talkSeconds % 3600) / 60
    val talk = if (hours > 0) "$hours h ${minutes.toString().padStart(2, '0')}" else "$minutes min"
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.me_week),
                style = Kiko.type.name,
                color = c.ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(Res.string.me_week_detail, week.activeDays, talk),
                style = Kiko.type.caption,
                color = c.mid,
            )
        }
        // Sept carrés de taille fixe répartis sur la ligne : sur tablette, ils ne grossissent pas.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            WeekLetters.forEachIndexed { i, letter ->
                val done = week.days.getOrElse(i) { false }
                val shape = RoundedCornerShape(12.dp)
                Box(
                    Modifier
                        .size(42.dp)
                        .background(if (done) c.ok else c.tint, shape)
                        .then(if (i == week.today) Modifier.border(2.5.dp, c.ink, shape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(letter, style = Kiko.type.captionStrong, color = if (done) Color.White else c.mid)
                }
            }
        }
    }
}

private val WeekLetters = listOf("L", "M", "M", "J", "V", "S", "D")

/**
 * Les lignes de l'onglet Moi (maquette 31) : avis, publications, relectures, puis les entrées des
 * réglages (notifications, langue de l'app, sécurité, compte), qui ouvrent les Réglages.
 */
@Composable
internal fun MeProfileRows(
    stats: ProfileStats?,
    canReview: Boolean,
    onProfile: () -> Unit,
    onProposals: () -> Unit,
    onSettings: (SettingsSection) -> Unit,
    onInvite: () -> Unit,
) {
    Column {
        KikoMenuRow(
            stringResource(Res.string.invite_action),
            icon = KikoIcons.Partners,
            value = stringResource(Res.string.invite_detail),
            onClick = onInvite,
        )
        KikoMenuRow(
            stringResource(Res.string.me_reviews),
            icon = KikoIcons.Chat,
            value =
                stats?.let { s ->
                    if (s.reviews ==
                        0
                    ) {
                        null
                    } else {
                        stringResource(Res.string.me_reviews_value, s.reviews, ratingLabel(s.rating))
                    }
                },
            onClick = onProfile,
        )
        KikoMenuRow(
            stringResource(Res.string.me_posts),
            icon = KikoIcons.Grid,
            value = stats?.posts?.takeIf { it > 0 }?.toString(),
            onClick = onProfile,
        )
        if (canReview) {
            KikoMenuRow(
                stringResource(Res.string.me_proposals),
                icon = KikoIcons.Pencil,
                onClick = onProposals,
            )
        }
        KikoMenuRow(
            stringResource(Res.string.me_notifications),
            icon = KikoIcons.Bell,
            value = stringResource(Res.string.me_notifications_value),
            onClick = { onSettings(SettingsSection.Notifications) },
        )
        val ui = uiLanguage()
        KikoMenuRow(
            stringResource(Res.string.me_app_language),
            icon = KikoIcons.Flag,
            value = countryFlag(if (ui == "id") "ID" else "FR") + " " + (Languages.byCode(ui)?.displayName() ?: ui),
            onClick = { onSettings(SettingsSection.AppLanguage) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_app_icon),
            icon = KikoIcons.Palette,
            value = remember { AppIconManager.current() }.displayName(),
            onClick = { onSettings(SettingsSection.AppIcon) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_security),
            icon = KikoIcons.Block,
            value = stringResource(Res.string.me_security_value),
            onClick = { onSettings(SettingsSection.Security) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_account),
            icon = KikoIcons.Me,
            value = stringResource(Res.string.me_account_value),
            onClick = { onSettings(SettingsSection.Account) },
        )
        KikoMenuRow(
            stringResource(Res.string.me_help),
            icon = KikoIcons.Lightbulb,
            value = stringResource(Res.string.me_help_value),
            onClick = { onSettings(SettingsSection.Help) },
        )
    }
}

private fun ratingLabel(rating: Double?): String {
    val r = rating ?: return "–"
    val tenth = (r * 10).toInt()
    return "${tenth / 10},${tenth % 10}"
}

/**
 * Mon profil tel que les autres le voient : la même fiche que celle d'un partenaire
 * (ciel de chez moi, langues, correction, intérêts), sans le bouton Saluer,
 * puis mes publications et les avis reçus.
 */
@Composable
internal fun MyProfileScreen(
    partners: PartnerService,
    feed: FeedService,
    profile: ProfileService,
    firstName: String,
    onBack: () -> Unit,
    onOpenPost: (Post) -> Unit,
) {
    var card by remember { mutableStateOf<Partner?>(null) }
    var error by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(Unit) { card = guarded({ error = it }) { partners.myCard() } }
    // Le bandeau de la fiche va d'un bord à l'autre ; la fiche se centre elle-même.
    KikoFullScreen(maxWidth = Dp.Infinity) {
        val mine = card
        if (mine != null) {
            PartnerProfile(mine, onBack, onGreet = null) {
                ProfileActivity(
                    feed,
                    profile,
                    userId = null,
                    firstName = mine.firstName,
                    Modifier.padding(top = 8.dp),
                    onOpenPost = onOpenPost,
                )
            }
        } else {
            Column(Modifier.fillMaxSize().kikoCentered()) {
                KikoBackHeader(stringResource(Res.string.me_profile_title, firstName.trim()), onBack)
                error?.let { KikoErrorText(it.text(), Modifier.padding(horizontal = 20.dp)) }
            }
        }
    }
}
