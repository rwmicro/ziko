package app.kiko.partners

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.AccountException
import app.kiko.data.Partner
import app.kiko.data.describe
import app.kiko.resources.Res
import app.kiko.resources.greet_chat_hint
import app.kiko.resources.greet_chat_status
import app.kiko.resources.greet_sent_status
import app.kiko.resources.greet_title
import app.kiko.resources.greet_wave
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoChatHeader
import app.kiko.ui.components.KikoChatInput
import app.kiko.ui.components.avatarImage
import app.kiko.ui.components.rememberPhoto
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/**
 * Saluer quelqu'un, dans un écran de discussion encore vide : un coucou d'un toucher, des idées
 * de Lézo pour commencer (toucher une idée la met dans le champ), ou son propre message.
 * Une fois envoyé, le message reste affiché en attendant la réponse.
 */
@Composable
internal fun GreetChat(
    partner: Partner,
    onBack: () -> Unit,
    onSend: suspend (String) -> Unit,
    scopeLaunch: (suspend () -> Unit) -> Unit,
) {
    val c = Kiko.colors
    val ideas = remember(partner.id) { icebreakersFor(partner.commonInterests) }
    var draft by remember(partner.id) { mutableStateOf("") }
    var sent by remember(partner.id) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun send(text: String) {
        val message = text.trim()
        if (busy || message.isEmpty() || sent != null) return
        busy = true
        error = null
        scopeLaunch {
            try {
                onSend(message)
                sent = message
            } catch (e: AccountException) {
                error = e.describe()
            } finally {
                busy = false
            }
        }
    }

    KikoBackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().imePadding()) {
        KikoChatHeader(
            name = partner.firstName,
            status = stringResource(if (sent != null) Res.string.greet_sent_status else Res.string.greet_chat_status),
            verified = partner.verified,
            onBack = onBack,
        )
        HorizontalDivider(color = c.hair)
        // Discussion vide : la carte de la personne en haut, le coucou au milieu, comme les messageries.
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                ProfileIntro(partner)
                val message = sent
                if (message != null) {
                    SentBubble(message, Modifier.padding(top = 24.dp))
                } else {
                    WaveSticker(partner.firstName, enabled = !busy, modifier = Modifier.padding(top = 40.dp)) {
                        send(WAVE)
                    }
                }
                error?.let {
                    Text(it, style = Kiko.type.captionStrong, color = c.error, modifier = Modifier.padding(top = 12.dp))
                }
            }
        }
        if (sent == null) {
            // Suggestions au-dessus du champ, à faire défiler, comme les réponses rapides.
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ideas.forEach { idea ->
                    IdeaChip(idea, partner) { draft = idea.textIn(partner.nativeLanguage) }
                }
            }
            KikoChatInput(
                value = draft,
                onValueChange = { draft = it.take(MAX_GREETING) },
                onSend = { send(draft) },
                grow = true,
            )
        }
    }
}

/** La carte de la personne en tête de discussion vide : photo, nom, puis l'indice. */
@Composable
private fun ProfileIntro(partner: Partner) {
    val c = Kiko.colors
    Column(
        Modifier.widthIn(max = 320.dp).background(c.surface, RoundedCornerShape(20.dp)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        KikoAvatar(partner.firstName, size = 56.dp, image = avatarImage(rememberPhoto(partner.avatarPath)))
        Text(stringResource(Res.string.greet_title, partner.firstName), style = Kiko.type.bodyStrong, color = c.ink)
        Text(
            stringResource(Res.string.greet_chat_hint, partner.firstName),
            style = Kiko.type.caption,
            color = c.mid,
            textAlign = TextAlign.Center,
        )
    }
}

/** Le grand 👋 à toucher, sans cadre, comme un autocollant. */
@Composable
private fun WaveSticker(name: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Kiko.colors
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(WAVE, fontSize = 72.sp)
        Text(stringResource(Res.string.greet_wave), style = Kiko.type.captionStrong, color = c.primaryDark)
        Text(name, style = Kiko.type.caption, color = c.mid)
    }
}

/** Mon message envoyé, à droite ; un 👋 seul s'affiche en grand, sans bulle. */
@Composable
private fun SentBubble(message: String, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        if (message == WAVE) {
            Text(WAVE, fontSize = 64.sp)
        } else {
            Text(
                message,
                style = Kiko.type.body,
                color = c.onPrimary,
                modifier =
                    Modifier
                        .widthIn(max = 280.dp)
                        .background(c.primaryFill, RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

/** Une idée de Lézo en pastille : dans la langue de la personne, et dessous dans celle qu'elle apprend. */
@Composable
private fun IdeaChip(idea: Icebreaker, partner: Partner, onPick: () -> Unit) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .widthIn(max = 240.dp)
            .clip(shape)
            .background(c.surface, shape)
            .border(1.dp, c.hair, shape)
            .clickable(role = Role.Button, onClick = onPick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(idea.textIn(partner.nativeLanguage), style = Kiko.type.captionStrong, color = c.ink, maxLines = 2)
        if (partner.learningLanguage != partner.nativeLanguage) {
            Text(idea.textIn(partner.learningLanguage), style = Kiko.type.caption, color = c.mid, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

private const val WAVE = "👋"
private const val MAX_GREETING = 500
