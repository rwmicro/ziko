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
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCheckRow
import app.kiko.ui.components.KikoChip
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.theme.Kiko

/**
 * Pourquoi on part : les valeurs de record_exit_reason (supabase/migrations/…_admin.sql),
 * comptées sans lien avec le compte dans les statistiques du tableau de bord.
 */
internal enum class ExitReason(val key: String, val label: String) {
    Partners("partners", "Je ne trouve pas de partenaire"),
    NoReply("no_reply", "On ne me répond pas"),
    Time("time", "Je n'ai plus le temps"),
    Calls("calls", "Les appels, ce n'est pas pour moi"),
    BadExperience("bad_experience", "J'ai eu une mauvaise expérience"),
    Other("other", "Autre chose"),
}

/**
 * Supprimer son compte : tout part, tout de suite, sans retour possible.
 * La raison est facultative ; [onConfirm] reçoit sa clé, ou null.
 */
@Composable
internal fun DeleteAccountSheet(busy: Boolean, error: String?, onConfirm: (String?) -> Unit, onCancel: () -> Unit) {
    var understood by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf<ExitReason?>(null) }
    KikoSheet("Supprimer mon compte") {
        Text("Avant de partir, dis-nous pourquoi (facultatif) :", style = Kiko.type.bodyStrong, color = Kiko.colors.ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExitReason.entries.forEach { r ->
                KikoChip(r.label, selected = reason == r, onClick = { reason = if (reason == r) null else r })
            }
        }
        Text(
            "Ton profil, tes discussions, tes photos et tes vocaux sont effacés tout de suite. " +
                "Tes partenaires ne verront plus vos échanges. On ne pourra rien récupérer.",
            style = Kiko.type.body,
            color = Kiko.colors.ink,
        )
        KikoCheckRow(understood, { understood = it }, "J'ai compris, c'est définitif.")
        if (error != null) Text(error, style = Kiko.type.caption, color = Kiko.colors.mid)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoButton("Annuler", onCancel, Modifier.weight(1f), style = KikoButtonStyle.White, enabled = !busy)
            KikoButton(
                if (busy) "Suppression…" else "Supprimer",
                { onConfirm(reason?.key) },
                Modifier.weight(1f),
                style = KikoButtonStyle.Ink,
                enabled = understood && !busy,
            )
        }
    }
}
