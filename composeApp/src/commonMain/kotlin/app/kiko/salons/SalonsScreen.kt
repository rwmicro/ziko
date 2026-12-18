@file:OptIn(ExperimentalTime::class)

package app.kiko.salons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.chats.SheetOverlay
import app.kiko.data.SalonKind
import app.kiko.data.SalonService
import app.kiko.data.SalonSummary
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.salon_listen
import app.kiko.resources.salon_listeners
import app.kiko.resources.salon_mine
import app.kiko.resources.salon_open
import app.kiko.resources.salon_plus_body
import app.kiko.resources.salon_plus_cta
import app.kiko.resources.salon_plus_title
import app.kiko.resources.salon_remind
import app.kiko.resources.salon_reminded
import app.kiko.resources.salon_start
import app.kiko.resources.salon_with_host
import app.kiko.resources.salons_all
import app.kiko.resources.salons_empty_body
import app.kiko.resources.salons_empty_title
import app.kiko.resources.salons_live
import app.kiko.resources.salons_soon
import app.kiko.resources.salons_title
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoFab
import app.kiko.ui.components.KikoFilterChips
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoReadingWidth
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Le programme des salons : ceux en direct, ceux qui arrivent (avec un rappel), et « Ouvrir un salon »
 * pour les membres Plus. Tout le monde écoute et peut monter sur scène ; animer est réservé à Plus.
 */
@Suppress("CyclomaticComplexMethod") // le programme et ses deux feuilles, à plat comme dans la maquette
@Composable
internal fun SalonsScreen(
    service: SalonService,
    isPlus: Boolean,
    learning: String,
    onBack: () -> Unit,
    onListen: (String) -> Unit,
    onPaywall: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var salons by remember { mutableStateOf<List<SalonSummary>?>(null) }
    var filter by remember { mutableStateOf<SalonKind?>(null) }
    var toast by remember { mutableStateOf<UiText?>(null) }
    var creating by remember { mutableStateOf(false) }
    var explainPlus by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) { salons = guarded({ toast = it }) { service.list() } ?: salons.orEmpty() }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2500)
            toast = null
        }
    }

    fun remind(s: SalonSummary) {
        salons = salons?.map { if (it.id == s.id) it.copy(reminded = !s.reminded) else it }
        scope.launch { guarded({ toast = it }) { service.remind(s.id, !s.reminded) } }
    }

    fun start(s: SalonSummary) {
        scope.launch {
            if (guarded({ toast = it }) { service.start(s.id) } != null) onListen(s.id)
        }
    }

    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(stringResource(Res.string.salons_title), onBack)
            KikoScrollColumn(Modifier.weight(1f), bottomPadding = 110.dp) {
                SalonFilters(filter) { filter = it }
                val shown = salons?.filter { filter == null || it.kind == filter }
                val live = shown.orEmpty().filter { it.live }
                val soon = shown.orEmpty().filterNot { it.live }
                if (shown != null && shown.isEmpty()) {
                    KikoEmptyState(
                        stringResource(Res.string.salons_empty_title),
                        stringResource(Res.string.salons_empty_body),
                    )
                }
                if (live.isNotEmpty()) KikoSectionLabel(stringResource(Res.string.salons_live))
                live.forEach { s -> LiveRow(s) { onListen(s.id) } }
                if (soon.isNotEmpty()) KikoSectionLabel(stringResource(Res.string.salons_soon))
                soon.forEach { s -> SoonRow(s, onRemind = { remind(s) }, onStart = { start(s) }) }
            }
        }
        if (app.kiko.FeatureFlags.PLUS_ENABLED) {
            KikoFab(
                KikoIcons.Mic,
                stringResource(Res.string.salon_open),
                onClick = { if (isPlus) creating = true else explainPlus = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            )
        }
        if (explainPlus) {
            SheetOverlay(onDismiss = { explainPlus = false }) {
                PlusHostSheet {
                    explainPlus = false
                    onPaywall()
                }
            }
        }
        if (creating) {
            SheetOverlay(onDismiss = { creating = false }) {
                CreateSalonSheet(learning) { draft ->
                    scope.launch {
                        val id = guarded({ toast = it }) { service.open(draft) }
                        if (id != null) {
                            creating = false
                            if (draft.startsAt == null) onListen(id) else reload++
                        }
                    }
                }
            }
        }
        // Au-dessus des feuilles : un refus du serveur reste lisible pendant la création.
        toast?.let { KikoToast(it.text(), Modifier.align(Alignment.TopCenter).padding(top = 64.dp)) }
    }
}

@Composable
private fun SalonFilters(selected: SalonKind?, onSelect: (SalonKind?) -> Unit) {
    val all = stringResource(Res.string.salons_all)
    val kinds = SalonKind.entries.associateBy { stringResource(it.look().label) }
    KikoFilterChips(
        options = listOf(all) + kinds.keys,
        selected = kinds.entries.firstOrNull { it.value == selected }?.key ?: all,
        onSelect = { onSelect(kinds[it]) },
    )
}

@Composable
private fun LiveRow(s: SalonSummary, onListen: () -> Unit) {
    val c = Kiko.colors
    KikoCard(Modifier.fillMaxWidth().widthIn(max = KikoReadingWidth), onClick = onListen, color = s.kind.look().face) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OnAirBadge()
            KikoFlag(s.language, width = 18.dp)
            KindLabel(s.kind, s.level)
        }
        Text(
            s.title,
            style = Kiko.type.name,
            color = c.ink,
            modifier = Modifier.padding(top = 8.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier.padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SalonAvatar(s.host.name, s.host.avatarPath, size = 20.dp)
            Text(stringResource(Res.string.salon_with_host, s.host.name), style = Kiko.type.caption, color = c.mid)
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            FaceStack(s.faces.take(4), 28.dp)
            Text(
                pluralStringResource(Res.plurals.salon_listeners, s.listeners, s.listeners),
                style = Kiko.type.micro,
                color = c.mid,
                modifier = Modifier.weight(1f).padding(start = 6.dp),
            )
            KikoButton(
                stringResource(Res.string.salon_listen),
                onListen,
                size = KikoButtonSize.Small,
                style = KikoButtonStyle.Ink,
                keepCase = true,
            )
        }
    }
}

@Composable
private fun SoonRow(s: SalonSummary, onRemind: () -> Unit, onStart: () -> Unit) {
    val c = Kiko.colors
    KikoCard(Modifier.fillMaxWidth().widthIn(max = KikoReadingWidth)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(startsLabel(s.startsAt), style = Kiko.type.captionStrong, color = s.kind.look().ink)
                    Text(s.title, style = Kiko.type.name, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (s.mine) {
                            stringResource(Res.string.salon_mine)
                        } else {
                            stringResource(Res.string.salon_with_host, s.host.name)
                        } + " · " + stringResource(s.kind.look().label),
                        style = Kiko.type.caption,
                        color = c.mid,
                    )
                }
            }
            when {
                s.mine -> KikoButton(
                    stringResource(Res.string.salon_start),
                    onStart,
                    size = KikoButtonSize.Small,
                    style = KikoButtonStyle.Primary,
                )
                else -> KikoButton(
                    stringResource(if (s.reminded) Res.string.salon_reminded else Res.string.salon_remind),
                    onRemind,
                    size = KikoButtonSize.Small,
                    style = if (s.reminded) KikoButtonStyle.Soft else KikoButtonStyle.White,
                    icon = if (s.reminded) KikoIcons.Check else KikoIcons.Bell,
                )
            }
        }
    }
}

/** Animer un salon fait partie de Plus : on l'explique avant d'ouvrir l'abonnement. */
@Composable
private fun PlusHostSheet(onPlus: () -> Unit) {
    val c = Kiko.colors
    KikoSheet(stringResource(Res.string.salon_plus_title)) {
        Text("🎙️", style = Kiko.type.title)
        Text(stringResource(Res.string.salon_plus_body), style = Kiko.type.body, color = c.mid)
        KikoButton(
            stringResource(Res.string.salon_plus_cta),
            onPlus,
            Modifier.fillMaxWidth().padding(top = 8.dp),
            style = KikoButtonStyle.Sun,
        )
    }
}
