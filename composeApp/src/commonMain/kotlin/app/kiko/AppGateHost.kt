package app.kiko

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.kiko.data.AppConfig
import app.kiko.data.AppConfigService
import app.kiko.data.AppGate
import app.kiko.data.SupabaseAppConfigService
import app.kiko.data.appGate
import app.kiko.device.appVersion
import app.kiko.i18n.AppLanguage
import app.kiko.resources.Res
import app.kiko.resources.common_retry
import app.kiko.resources.gate_maintenance_text
import app.kiko.resources.gate_maintenance_title
import app.kiko.resources.gate_signups_text
import app.kiko.resources.gate_signups_title
import app.kiko.resources.gate_update_button
import app.kiko.resources.gate_update_store
import app.kiko.resources.gate_update_text
import app.kiko.resources.gate_update_title
import app.kiko.resources.onb_have_account
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.kikoFormFrame
import app.kiko.ui.theme.Kiko
import io.github.jan.supabase.SupabaseClient
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource

/** Les réglages à distance, pour les écrans qui en dépendent (inscription). */
val LocalAppConfig = staticCompositionLocalOf { AppConfig() }

/** Lit les réglages à distance et décide si l'app s'ouvre. Sans réponse du serveur, rien ne change. */
@Stable
class AppGatekeeper(
    private val service: AppConfigService,
    private val platform: String,
    private val version: String,
    private val time: TimeSource = TimeSource.Monotonic,
) {
    var config by mutableStateOf(AppConfig())
        private set
    val gate: AppGate get() = appGate(config, platform, version)
    private var readAt: TimeMark? = null

    /** Au retour dans l'app : relit de temps en temps, et toujours quand l'app est fermée. */
    suspend fun refreshIfStale() {
        val fresh = readAt?.let { it.elapsedNow() < MAX_AGE } ?: false
        if (!fresh || gate != AppGate.Open) refresh()
    }

    /** Hors ligne, serveur en panne, réponse illisible : l'app reste comme elle est. */
    @Suppress("TooGenericExceptionCaught") // supabase-kt lève des types variés selon la panne
    suspend fun refresh() {
        try {
            withTimeoutOrNull(TIMEOUT) { service.load() }?.let {
                config = it
                readAt = time.markNow()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
    }

    companion object {
        val MAX_AGE = 10.minutes
        private val TIMEOUT = 10.seconds
    }
}

/**
 * Affiche [content], ou l'écran de mise à jour ou de maintenance.
 * [exempt] : la démo et le design system, qui se passent du serveur.
 */
@Composable
internal fun AppGateHost(client: SupabaseClient?, exempt: Boolean, content: @Composable () -> Unit) {
    val keeper = remember(client) {
        AppGatekeeper(
            service = { client?.let { SupabaseAppConfigService(it).load() } ?: AppConfig() },
            platform = platformKey(),
            version = appVersion(),
        )
    }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(keeper) {
        val job = scope.launch { keeper.refreshIfStale() }
        onPauseOrDispose { job.cancel() }
    }
    val gate = if (exempt) AppGate.Open else keeper.gate
    CompositionLocalProvider(LocalAppConfig provides keeper.config) {
        when (gate) {
            AppGate.Open -> content()
            AppGate.UpdateRequired -> UpdateRequiredScreen()
            is AppGate.Maintenance -> MaintenanceScreen(gate.message, onRetry = keeper::refresh)
        }
    }
}

@Composable
internal fun UpdateRequiredScreen() {
    val links = LocalUriHandler.current
    val store = storeUrl()
    GateScreen(
        title = stringResource(Res.string.gate_update_title),
        text = stringResource(Res.string.gate_update_text),
        mood = KikoMascotMood.Smile,
    ) {
        if (store != null) {
            KikoButton(stringResource(Res.string.gate_update_button), { links.openUri(store) }, Modifier.fillMaxWidth())
        } else {
            GateText(stringResource(Res.string.gate_update_store))
        }
    }
}

@Composable
internal fun MaintenanceScreen(message: String?, onRetry: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    // Le message du tableau de bord est en français : les autres langues gardent le texte de l'app.
    val custom = message.takeIf { AppLanguage.current() == AppLanguage.French }
    GateScreen(
        title = stringResource(Res.string.gate_maintenance_title),
        text = custom ?: stringResource(Res.string.gate_maintenance_text),
        mood = KikoMascotMood.Sleep,
    ) {
        KikoButton(
            stringResource(Res.string.common_retry),
            onClick = {
                busy = true
                scope.launch {
                    onRetry()
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
        )
    }
}

/** À la place du formulaire de compte quand les inscriptions sont fermées. */
@Composable
internal fun SignupsClosedScreen(onSignIn: () -> Unit) {
    GateScreen(
        title = stringResource(Res.string.gate_signups_title),
        text = stringResource(Res.string.gate_signups_text),
        mood = KikoMascotMood.Sleep,
    ) {
        KikoButton(stringResource(Res.string.onb_have_account), onSignIn, Modifier.fillMaxWidth())
    }
}

@Composable
private fun GateScreen(title: String, text: String, mood: KikoMascotMood, action: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().kikoFormFrame().padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            KikoMascot(size = 150.dp, mood = mood)
            Text(
                title,
                style = Kiko.type.display,
                color = Kiko.colors.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            GateText(text)
        }
        action()
    }
}

@Composable
private fun GateText(text: String) {
    Text(text, style = Kiko.type.body, color = Kiko.colors.mid, textAlign = TextAlign.Center)
}
