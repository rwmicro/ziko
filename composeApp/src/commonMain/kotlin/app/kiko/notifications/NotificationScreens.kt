package app.kiko.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kiko.data.describe
import app.kiko.resources.Res
import app.kiko.resources.common_enable
import app.kiko.resources.common_later
import app.kiko.resources.notif_denied
import app.kiko.resources.notif_messages
import app.kiko.resources.notif_messages_detail
import app.kiko.resources.notif_off
import app.kiko.resources.notif_reactions
import app.kiko.resources.notif_reactions_detail
import app.kiko.resources.notif_reminders
import app.kiko.resources.notif_reminders_detail
import app.kiko.resources.notif_reviews
import app.kiko.resources.notif_reviews_detail
import app.kiko.resources.notif_title
import app.kiko.resources.notif_web
import app.kiko.resources.open_settings
import app.kiko.resources.primer_body
import app.kiko.resources.primer_enable
import app.kiko.resources.primer_now
import app.kiko.resources.primer_sample_corrected
import app.kiko.resources.primer_sample_correction
import app.kiko.resources.primer_sample_message
import app.kiko.resources.primer_title
import app.kiko.resources.primer_two_min
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoToggleRow
import app.kiko.ui.components.kikoFormFrame
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * L'état des notifications pour l'écran principal : l'autorisation du système, les préférences
 * du serveur, et l'écran de demande (maquette 17) à montrer ou non.
 */
@OptIn(ExperimentalTime::class)
class NotificationController(private val service: NotificationService, private val scope: CoroutineScope) {
    var permission by mutableStateOf(PushPermission.Unsupported)
        private set
    var prefs by mutableStateOf(NotificationPrefs())
        private set
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var later by mutableStateOf(laterUntil())

    suspend fun load() {
        permission = PushPlatform.permission()
        runCatching { service.prefs() }.onSuccess { prefs = it }
    }

    suspend fun refreshPermission() {
        permission = PushPlatform.permission()
    }

    /** On demande après le premier vrai échange, jamais au lancement, et pas plus d'une fois tous les 3 jours. */
    fun shouldPrime(hasPartner: Boolean): Boolean =
        hasPartner && permission == PushPermission.NotAsked && Clock.System.now().toEpochMilliseconds() >= later

    fun remindLater() {
        later = Clock.System.now().toEpochMilliseconds() + LaterDelayMs
        LocalStore.set(LaterFlag, later.toString())
    }

    fun onSystemAnswer(granted: Boolean) {
        permission = if (granted) PushPermission.Granted else PushPermission.Denied
        if (!granted) remindLater()
    }

    fun update(next: NotificationPrefs) {
        val before = prefs
        prefs = next
        saving = true
        error = null
        scope.launch {
            runCatching { service.setPrefs(next) }.onFailure {
                prefs = before
                error = it.describe()
            }
            saving = false
        }
    }

    private companion object {
        const val LaterFlag = "push_primer_later_until"
        const val LaterDelayMs = 3L * 24 * 3600 * 1000
        fun laterUntil(): Long = LocalStore.get(LaterFlag)?.toLongOrNull() ?: 0L
    }
}

/**
 * Maquette 17 : avant la fenêtre du système, un exemple réel et deux promesses
 * (pas la nuit, un rappel par jour au plus).
 */
@Composable
fun NotificationPrimer(partnerName: String, onEnable: () -> Unit, onLater: () -> Unit, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    Box(modifier.fillMaxSize().background(c.paper).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.fillMaxSize().kikoFormFrame().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.6f))
            KikoMascot(size = 132.dp, mood = KikoMascotMood.Hello)
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(Res.string.primer_title, partnerName),
                style = Kiko.type.title,
                color = c.ink,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(Res.string.primer_body),
                style = Kiko.type.body,
                color = c.mid,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PreviewNotification(
                    partnerName,
                    partnerName,
                    stringResource(Res.string.primer_sample_message),
                    stringResource(Res.string.primer_now),
                )
                PreviewNotification(
                    partnerName,
                    stringResource(Res.string.primer_sample_corrected, partnerName),
                    stringResource(Res.string.primer_sample_correction),
                    stringResource(Res.string.primer_two_min),
                )
            }
            Spacer(Modifier.weight(1f))
            KikoButton(stringResource(Res.string.primer_enable), onEnable, Modifier.fillMaxWidth())
            KikoLinkButton(stringResource(Res.string.common_later), onLater)
        }
    }
}

/** Une fausse notification de l'écran verrouillé, pour montrer à quoi s'attendre. */
@Composable
private fun PreviewNotification(name: String, title: String, text: String, time: String) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().background(c.surface, shape).border(2.dp, c.hair, shape).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box {
            KikoAvatar(name, size = 40.dp)
            Box(
                Modifier.align(
                    Alignment.BottomEnd,
                ).size(16.dp).background(c.surface, RoundedCornerShape(5.dp)).padding(2.dp)
                    .background(c.primary, RoundedCornerShape(4.dp)),
            )
        }
        Column(Modifier.weight(1f)) {
            Row {
                Text(title, style = Kiko.type.captionStrong, color = c.ink, modifier = Modifier.weight(1f))
                Text(time, style = Kiko.type.micro, color = c.soft)
            }
            Text(text, style = Kiko.type.caption, color = c.ink)
        }
    }
}

/** Les réglages de l'onglet Moi : l'autorisation du système, puis ce qu'on veut recevoir. */
@Composable
fun NotificationSettings(controller: NotificationController, onEnable: () -> Unit, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KikoSectionLabel(stringResource(Res.string.notif_title))
        KikoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (controller.permission) {
                    PushPermission.NotAsked -> {
                        Text(stringResource(Res.string.notif_off), style = Kiko.type.caption, color = c.mid)
                        KikoButton(
                            stringResource(Res.string.common_enable),
                            onEnable,
                            Modifier.padding(vertical = 6.dp).fillMaxWidth(),
                            size = KikoButtonSize.Small,
                        )
                    }
                    PushPermission.Denied -> {
                        Text(stringResource(Res.string.notif_denied), style = Kiko.type.caption, color = c.mid)
                        KikoButton(
                            stringResource(Res.string.open_settings),
                            PushPlatform::openSystemSettings,
                            Modifier.padding(vertical = 6.dp).fillMaxWidth(),
                            size = KikoButtonSize.Small,
                            style = KikoButtonStyle.White,
                        )
                    }
                    PushPermission.Unsupported ->
                        Text(stringResource(Res.string.notif_web), style = Kiko.type.caption, color = c.mid)
                    PushPermission.Granted -> Unit
                }
                val prefs = controller.prefs
                KikoToggleRow(
                    stringResource(Res.string.notif_messages),
                    prefs.messages,
                    { controller.update(prefs.copy(messages = it)) },
                    detail = stringResource(Res.string.notif_messages_detail),
                )
                KikoToggleRow(
                    stringResource(Res.string.notif_reactions),
                    prefs.reactions,
                    { controller.update(prefs.copy(reactions = it)) },
                    detail = stringResource(Res.string.notif_reactions_detail),
                )
                KikoToggleRow(
                    stringResource(Res.string.notif_reminders),
                    prefs.reminders,
                    { controller.update(prefs.copy(reminders = it)) },
                    detail = stringResource(Res.string.notif_reminders_detail),
                )
                KikoToggleRow(
                    stringResource(Res.string.notif_reviews),
                    prefs.reviews,
                    { controller.update(prefs.copy(reviews = it)) },
                    detail = stringResource(Res.string.notif_reviews_detail),
                )
                controller.error?.let { Text(it, style = Kiko.type.micro, color = c.error) }
            }
        }
    }
}
