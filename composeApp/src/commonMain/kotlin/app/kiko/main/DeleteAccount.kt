@file:Suppress("MatchingDeclarationName") // la feuille et ses raisons vont ensemble

package app.kiko.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.common_cancel
import app.kiko.resources.delete_busy
import app.kiko.resources.delete_button
import app.kiko.resources.delete_reason_prompt
import app.kiko.resources.delete_understood
import app.kiko.resources.delete_warning
import app.kiko.resources.exit_bad
import app.kiko.resources.exit_calls
import app.kiko.resources.exit_no_reply
import app.kiko.resources.exit_partners
import app.kiko.resources.exit_time
import app.kiko.resources.me_delete_account
import app.kiko.resources.report_other
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCheckRow
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Pourquoi on part : les valeurs de record_exit_reason (supabase/migrations/…_admin.sql),
 * comptées sans lien avec le compte dans les statistiques du tableau de bord.
 */
internal enum class ExitReason(val key: String, val label: StringResource) {
    Partners("partners", Res.string.exit_partners),
    NoReply("no_reply", Res.string.exit_no_reply),
    Time("time", Res.string.exit_time),
    Calls("calls", Res.string.exit_calls),
    BadExperience("bad_experience", Res.string.exit_bad),
    Other("other", Res.string.report_other),
}

/**
 * Supprimer son compte : tout part, tout de suite, sans retour possible.
 * La raison est facultative ; [onConfirm] reçoit sa clé, ou null.
 */
@Composable
internal fun DeleteAccountSheet(busy: Boolean, error: String?, onConfirm: (String?) -> Unit, onCancel: () -> Unit) {
    var understood by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf<ExitReason?>(null) }
    KikoSheet(stringResource(Res.string.me_delete_account)) {
        Text(stringResource(Res.string.delete_reason_prompt), style = Kiko.type.bodyStrong, color = Kiko.colors.ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExitReason.entries.forEach { r ->
                KikoChip(
                    stringResource(r.label),
                    selected = reason == r,
                    onClick = { reason = if (reason == r) null else r },
                )
            }
        }
        Text(
            stringResource(Res.string.delete_warning),
            style = Kiko.type.body,
            color = Kiko.colors.ink,
        )
        KikoCheckRow(understood, { understood = it }, stringResource(Res.string.delete_understood))
        if (error != null) Text(error, style = Kiko.type.caption, color = Kiko.colors.mid)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoButton(
                stringResource(Res.string.common_cancel),
                onCancel,
                Modifier.weight(1f),
                style = KikoButtonStyle.White,
                enabled = !busy,
            )
            KikoButton(
                stringResource(if (busy) Res.string.delete_busy else Res.string.delete_button),
                { onConfirm(reason?.key) },
                Modifier.weight(1f),
                style = KikoButtonStyle.Ink,
                enabled = understood && !busy,
            )
        }
    }
}
