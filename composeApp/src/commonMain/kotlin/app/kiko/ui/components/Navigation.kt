package app.kiko.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kiko.resources.Res
import app.kiko.resources.common_back
import app.kiko.resources.tab_chats
import app.kiko.resources.tab_feed
import app.kiko.resources.tab_me
import app.kiko.resources.tab_notebook
import app.kiko.resources.tab_partners
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Onglets du haut en capitales (`.tabsx`), soulignés en primaire, défilants.
 *
 * [sentenceCase] : libellés en casse normale, 15 sp, cible de 44 dp (le Fil). La rangée défile
 * plutôt que de couper un libellé quand l'écran est trop étroit.
 */
@Composable
fun KikoTopTabs(
    tabs: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    sentenceCase: Boolean = false,
) {
    val c = Kiko.colors
    val style =
        if (sentenceCase) {
            Kiko.type.tab.copy(fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.sp)
        } else {
            Kiko.type.tab
        }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(if (sentenceCase) 18.dp else 19.5.dp),
        ) {
            tabs.forEach { tab ->
                val on = tab == selected
                Column(
                    Modifier.width(
                        IntrinsicSize.Max,
                    ).selectable(selected = on, role = Role.Tab, onClick = { onSelect(tab) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (sentenceCase) tab else tab.uppercase(),
                        style = style,
                        color = if (on) c.primary else c.soft,
                        maxLines = 1,
                        softWrap = false,
                        // 10 + 20 + 10 + le soulignement de 4 = 44 dp touchables.
                        modifier = Modifier.padding(vertical = if (sentenceCase) 10.dp else 9.dp),
                    )
                    Box(Modifier.matchTextWidthUnderline(on, c.primary))
                }
            }
        }
        KikoDivider()
    }
}

private fun Modifier.matchTextWidthUnderline(on: Boolean, color: Color): Modifier =
    if (on) fillMaxWidth().height(4.dp).background(color, RoundedCornerShape(2.dp)) else height(4.dp)

/** Un onglet de la barre du bas. */
data class KikoTab(val label: StringResource, val icon: ImageVector, val badge: Int = 0)

/** Les cinq onglets de l'app, dans l'ordre des maquettes. */
val KikoMainTabs = listOf(
    KikoTab(Res.string.tab_partners, KikoIcons.Partners),
    KikoTab(Res.string.tab_chats, KikoIcons.Chat),
    KikoTab(Res.string.tab_feed, KikoIcons.Feed),
    KikoTab(Res.string.tab_notebook, KikoIcons.Notebook),
    KikoTab(Res.string.tab_me, KikoIcons.Me),
)

private val BarPillHeight = 62.dp
private val BarMargin = 14.dp

/**
 * Hauteur occupée par [KikoBottomBar] au-dessus de la barre système : la pilule et ses marges.
 * Pour poser un bouton flottant juste au-dessus.
 */
val KikoBottomBarHeight: Dp = BarPillHeight + BarMargin * 2

/**
 * Barre d'onglets flottante légère et translucide (style verre) : pilule posée au-dessus
 * du contenu, onglet actif sur fond teinté, photo de profil sur l'onglet « Moi » quand [meAvatarName] est fourni.
 */
@Composable
fun KikoBottomBar(
    tabs: List<KikoTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    meAvatarName: String? = null,
    meAvatarPath: String? = null,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(32.dp)
    val myPhoto = if (meAvatarName != null) rememberPhoto(meAvatarPath) else null
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = BarMargin)
            .shadow(10.dp, shape, ambientColor = Color(0x333C1E0A), spotColor = Color(0x333C1E0A))
            .background(c.surface.copy(alpha = 0.84f), shape)
            .border(0.75.dp, c.hair.copy(alpha = 0.72f), shape)
            .height(BarPillHeight)
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, tab ->
            val on = index == selected
            val avatarName = meAvatarName.takeIf { tab.label == Res.string.tab_me }
            Box(
                Modifier
                    .weight(1f)
                    .height(52.dp)
                    .background(
                        if (on) c.primaryLight.copy(alpha = 0.72f) else Color.Transparent,
                        RoundedCornerShape(26.dp),
                    )
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(index) }),
                contentAlignment = Alignment.Center,
            ) {
                TabFace(tab, on, avatarName, myPhoto)
            }
        }
    }
}

/** L'icône (ou ma photo), le libellé et la pastille d'un onglet : les mêmes dans la barre et dans le rail. */
@Composable
private fun BoxScope.TabFace(tab: KikoTab, on: Boolean, avatarName: String?, photo: ImageBitmap?) {
    val c = Kiko.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (avatarName != null) {
            Box(
                Modifier
                    .size(26.dp)
                    .then(
                        if (on) {
                            Modifier.border(1.75.dp, c.primary, CircleShape).padding(1.5.dp)
                        } else {
                            Modifier.border(1.dp, c.hair, CircleShape)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                KikoAvatar(
                    name = avatarName,
                    size = if (on) 23.dp else 25.dp,
                    image = photo,
                )
            }
        } else {
            Icon(
                tab.icon,
                contentDescription = null,
                tint = if (on) c.primaryDark else c.soft,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            stringResource(tab.label),
            style = Kiko.type.micro.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = (-0.01).em,
            ),
            color = if (on) c.primaryDark else c.soft,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (tab.badge > 0) {
        KikoCountBadge(tab.badge, Modifier.align(Alignment.TopCenter).offset(x = 13.dp, y = 2.dp))
    }
}

/** Largeur de [KikoNavRail], hors marges du système. */
val KikoNavRailWidth: Dp = 92.dp

/**
 * Les onglets sur grand écran : une colonne à gauche, sous le pouce quand on tient une tablette à deux mains.
 * Mêmes icônes et mêmes couleurs que [KikoBottomBar] ; la mascotte s'efface si la fenêtre est basse.
 */
@Composable
fun KikoNavRail(
    tabs: List<KikoTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    meAvatarName: String? = null,
    meAvatarPath: String? = null,
) {
    val c = Kiko.colors
    val myPhoto = if (meAvatarName != null) rememberPhoto(meAvatarPath) else null
    val tall = LocalKikoWindow.current.isTablet
    Row(modifier.fillMaxHeight().background(c.paper)) {
        Column(
            Modifier
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical),
                )
                .width(KikoNavRailWidth)
                .fillMaxHeight()
                .padding(vertical = if (tall) 20.dp else 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (tall) KikoMascot(size = 52.dp, mood = KikoMascotMood.Climb)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(if (tall) 12.dp else 4.dp, Alignment.CenterVertically),
            ) {
                tabs.forEachIndexed { index, tab ->
                    val on = index == selected
                    Box(
                        Modifier
                            .size(width = 84.dp, height = 60.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (on) c.primaryLight else Color.Transparent)
                            .selectable(selected = on, role = Role.Tab, onClick = { onSelect(index) }),
                        contentAlignment = Alignment.Center,
                    ) {
                        TabFace(tab, on, meAvatarName.takeIf { tab.label == Res.string.tab_me }, myPhoto)
                    }
                }
            }
            // Le pendant de la mascotte : les onglets restent au milieu de la hauteur.
            if (tall) Spacer(Modifier.height(52.dp))
        }
        KikoPaneDivider()
    }
}

/** Progression d'un parcours en segments (`.prog`) : un segment par étape. */
@Composable
fun KikoStepProgress(current: Int, total: Int, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.5.dp)) {
        repeat(total) { i ->
            Box(Modifier.weight(1f).height(12.5.dp).background(if (i < current) c.primary else c.hair, CircleShape))
        }
    }
}

/**
 * En-tête d'étape : retour, progression en segments et compteur « 2 / 6 ».
 * Pour une étape hors compte (le selfie), [current] vaut null et [label] s'affiche à droite.
 */
@Composable
fun KikoStepHeader(
    current: Int?,
    total: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val c = Kiko.colors
    Row(
        modifier.fillMaxWidth().height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KikoCircleButton(
            icon = KikoIcons.Back,
            contentDescription = stringResource(Res.string.common_back),
            onClick = onBack,
        )
        if (current != null) {
            KikoStepProgress(current, total, Modifier.weight(1f))
            Text("$current / $total", style = Kiko.type.label.copy(letterSpacing = 0.02.em), color = c.soft)
        } else {
            Box(Modifier.weight(1f))
            if (label != null) Text(label.uppercase(), style = Kiko.type.label, color = c.soft)
        }
    }
}

/** Barre de titre d'onglet : titre à gauche, actions à droite. */
@Composable
fun KikoTopBar(title: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = Kiko.type.title, color = Kiko.colors.ink, modifier = Modifier.weight(1f))
        actions()
    }
}

/** Semaine de série (`.week`) : jours faits en soleil, aujourd'hui en primaire cerclé. */
@Composable
fun KikoWeekStreak(
    doneDays: Int,
    modifier: Modifier = Modifier,
    today: Int = doneDays,
    labels: List<String> = listOf("L", "M", "M", "J", "V", "S", "D"),
) {
    val c = Kiko.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label ->
            val (bg, fg) = when {
                i == today -> c.primaryFill to c.onPrimary
                i < doneDays -> c.sun to Color(0xFF2A1F1A)
                else -> c.hair to c.mid
            }
            Box(
                Modifier
                    .then(if (i == today) Modifier.border(
                        4.dp,
                        c.primaryLight,
                        CircleShape,
                    ).padding(4.dp) else Modifier.padding(4.dp))
                    .size(34.dp)
                    .background(bg, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Kiko.type.micro.copy(fontWeight = FontWeight.Bold), color = fg)
            }
        }
    }
}
