package app.kiko.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.kiko.LocalAppConfig
import app.kiko.data.AppBanner
import app.kiko.i18n.uiLanguage
import app.kiko.notifications.LocalStore
import app.kiko.resources.Res
import app.kiko.resources.banner_close
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Le bandeau écrit par l'équipe, tant qu'il me concerne et que je ne l'ai pas fermé. */
@Composable
internal fun rememberAnnouncement(native: String): Announcement? {
    val banner = LocalAppConfig.current.banner
    var closed by remember { mutableStateOf(LocalStore.get(CLOSED_KEY)) }
    if (banner == null || banner.key == closed || !banner.isFor(native)) return null
    return Announcement(banner) {
        closed = banner.key
        LocalStore.set(CLOSED_KEY, banner.key)
    }
}

internal class Announcement(val banner: AppBanner, val close: () -> Unit)

/** En haut des onglets : il pousse le contenu au lieu de le couvrir. */
@Composable
internal fun AnnouncementBanner(announcement: Announcement) {
    val c = Kiko.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.sunLight)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KikoMascot(size = 36.dp)
        Text(
            announcement.banner.textIn(uiLanguage()),
            style = Kiko.type.captionStrong,
            color = c.ink,
            modifier = Modifier.weight(1f),
        )
        IconButton(announcement.close) {
            Icon(KikoIcons.Close, stringResource(Res.string.banner_close), tint = c.mid)
        }
    }
}

private const val CLOSED_KEY = "banner_closed"
