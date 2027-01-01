package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kiko.data.RegisterKind
import app.kiko.data.RegisterVersion
import app.kiko.data.ThreeRegistersRequest
import app.kiko.data.ThreeRegistersResult
import app.kiko.data.ThreeRegistersService
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.common_close
import app.kiko.resources.common_retry
import app.kiko.resources.registers_already_good
import app.kiko.resources.registers_loading
import app.kiko.resources.registers_oral
import app.kiko.resources.registers_potes
import app.kiko.resources.registers_potes_unavailable
import app.kiko.resources.registers_recommended
import app.kiko.resources.registers_soigne
import app.kiko.resources.registers_title
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/**
 * Feuille « Trois façons de le dire » : affiche la phrase dans trois registres
 * (soigné, oral, potes), indique celui qui convient au contexte et explique les changements.
 */
@Composable
internal fun ThreeRegistersSheet(
    request: ThreeRegistersRequest,
    service: ThreeRegistersService,
    cached: ThreeRegistersResult?,
    onCached: (ThreeRegistersResult) -> Unit,
    onClose: () -> Unit,
) {
    val c = Kiko.colors
    var result by remember(request.phrase, request.nativeCorrection) { mutableStateOf(cached) }
    var error by remember(request.phrase, request.nativeCorrection) { mutableStateOf<UiText?>(null) }
    var attempt by remember(request.phrase, request.nativeCorrection) { mutableIntStateOf(0) }

    LaunchedEffect(request.phrase, request.nativeCorrection, attempt) {
        if (result != null) return@LaunchedEffect
        error = null
        val loaded = guarded({ error = it }) { service.explain(request) }
        if (loaded != null) {
            result = loaded
            onCached(loaded)
        }
    }

    KikoSheet(
        stringResource(Res.string.registers_title),
        Modifier.heightIn(max = 640.dp).verticalScroll(rememberScrollState()),
    ) {
        Text(
            request.phrase,
            style = Kiko.type.captionStrong,
            color = c.mid,
            modifier = Modifier
                .fillMaxWidth()
                .background(c.surface, RoundedCornerShape(14.dp))
                .border(1.5.dp, c.hair, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
        )

        val current = result
        val err = error
        when {
            err != null -> {
                KikoErrorText(err.text())
                KikoButton(
                    stringResource(Res.string.common_retry),
                    { attempt++ },
                    size = KikoButtonSize.Small,
                    style = KikoButtonStyle.White,
                )
            }
            current == null -> {
                Text(
                    stringResource(Res.string.registers_loading),
                    style = Kiko.type.caption,
                    color = c.mid,
                )
            }
            else -> {
                current.dejaJuste?.let { exact ->
                    Text(
                        stringResource(Res.string.registers_already_good, registerLabel(exact)),
                        style = Kiko.type.micro.copy(fontWeight = FontWeight.SemiBold),
                        color = c.ok,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.okLight, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }

                Text(
                    "${stringResource(Res.string.registers_recommended)} · " +
                        "${registerLabel(current.recommande)} — ${current.raisonRecommandation}",
                    style = Kiko.type.caption,
                    color = c.primaryDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.primaryLight, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )

                RegisterCard(
                    label = stringResource(Res.string.registers_soigne),
                    version = current.versions.soigne,
                    recommended = current.recommande == RegisterKind.Soigne,
                )
                RegisterCard(
                    label = stringResource(Res.string.registers_oral),
                    version = current.versions.oral,
                    recommended = current.recommande == RegisterKind.Oral,
                )
                val potes = current.versions.potes
                if (potes != null) {
                    RegisterCard(
                        label = stringResource(Res.string.registers_potes),
                        version = potes,
                        recommended = current.recommande == RegisterKind.Potes,
                    )
                } else {
                    Text(
                        stringResource(Res.string.registers_potes_unavailable),
                        style = Kiko.type.micro,
                        color = c.mid,
                    )
                }

                current.note?.takeIf { it.isNotBlank() }?.let { note ->
                    Text(
                        note,
                        style = Kiko.type.micro,
                        color = c.mid,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }

        KikoLinkButton(
            stringResource(Res.string.common_close),
            onClose,
            Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun registerLabel(kind: RegisterKind): String =
    when (kind) {
        RegisterKind.Soigne -> stringResource(Res.string.registers_soigne)
        RegisterKind.Oral -> stringResource(Res.string.registers_oral)
        RegisterKind.Potes -> stringResource(Res.string.registers_potes)
    }

@Composable
private fun RegisterCard(
    label: String,
    version: RegisterVersion,
    recommended: Boolean,
) {
    val c = Kiko.colors
    val border = if (recommended) c.primary else c.hair
    val bg = if (recommended) c.primaryLight.copy(alpha = 0.35f) else c.surface
    Column(
        Modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(16.dp))
            .border(1.5.dp, border, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = Kiko.type.micro.copy(fontWeight = FontWeight.Bold),
                color = if (recommended) c.primaryDark else c.mid,
            )
            if (recommended) {
                Text(
                    stringResource(Res.string.registers_recommended),
                    style = Kiko.type.micro.copy(fontWeight = FontWeight.Bold),
                    color = c.primaryDark,
                )
            }
        }
        Text(version.texte, style = Kiko.type.bodyStrong, color = c.ink)
        Text(version.quandUtiliser, style = Kiko.type.micro, color = c.mid)
        version.changements.forEach { change ->
            Text(
                "${change.avant} → ${change.apres} : ${change.pourquoi}",
                style = Kiko.type.micro,
                color = c.ink,
            )
        }
    }
}
