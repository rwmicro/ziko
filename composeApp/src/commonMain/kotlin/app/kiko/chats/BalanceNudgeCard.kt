package app.kiko.chats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.BalanceNudge
import app.kiko.data.LocalBalance
import app.kiko.data.NudgeAction
import app.kiko.resources.Res
import app.kiko.resources.balance_correct
import app.kiko.resources.balance_dismiss
import app.kiko.resources.balance_leave_half
import app.kiko.resources.balance_leave_half_done
import app.kiko.resources.balance_propose_call
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Le petit mot de la semaine quand l'échange penche d'un côté, en haut de la discussion.
 * Son bouton : corriger un message, commencer le prochain appel par la langue de l'autre,
 * ou proposer un appel.
 */
@Composable
internal fun BalanceNudgeCard(
    conversationId: String,
    onProposeCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val service = LocalBalance.current ?: return
    val scope = rememberCoroutineScope()
    var nudge by remember(conversationId) { mutableStateOf<BalanceNudge?>(null) }
    var done by remember(conversationId) { mutableStateOf(false) }
    LaunchedEffect(conversationId, service) {
        nudge = runCatching { service.nudge(conversationId) }.getOrNull()
    }
    val current = nudge ?: return
    val c = Kiko.colors

    fun close() {
        nudge = null
        scope.launch { runCatching { service.dismissNudge(current.id) } }
    }

    KikoCard(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(current.title, style = Kiko.type.bodyStrong, color = c.ink)
        Text(current.body, style = Kiko.type.body, color = c.ink)
        if (done) {
            Text(stringResource(Res.string.balance_leave_half_done), style = Kiko.type.caption, color = c.ink)
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (current.action) {
                NudgeAction.Correct -> KikoButton(
                    stringResource(Res.string.balance_correct),
                    { close() },
                    size = KikoButtonSize.Small,
                    keepCase = true,
                )
                NudgeAction.LeaveHalf -> if (!done) {
                    KikoButton(
                        stringResource(Res.string.balance_leave_half),
                        {
                            val language = current.firstLanguage
                            scope.launch {
                                if (language != null) {
                                    runCatching { service.setNextCallFirst(conversationId, language) }
                                        .onSuccess { done = true }
                                }
                                runCatching { service.dismissNudge(current.id) }
                            }
                        },
                        size = KikoButtonSize.Small,
                        keepCase = true,
                    )
                }
                NudgeAction.ProposeCall -> KikoButton(
                    stringResource(Res.string.balance_propose_call),
                    {
                        close()
                        onProposeCall()
                    },
                    size = KikoButtonSize.Small,
                    keepCase = true,
                )
                null -> Unit
            }
            KikoButton(
                stringResource(Res.string.balance_dismiss),
                { close() },
                size = KikoButtonSize.Small,
                style = KikoButtonStyle.Plain,
                keepCase = true,
            )
        }
    }
}
