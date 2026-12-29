package app.kiko.partners

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.LocalAppConfig
import app.kiko.chats.ChatBackdrop
import app.kiko.chats.SkyPeriod
import app.kiko.data.AccountException
import app.kiko.data.ChatBackground
import app.kiko.data.Partner
import app.kiko.data.describe
import app.kiko.i18n.interestLabel
import app.kiko.resources.Res
import app.kiko.resources.greet_chat_hint
import app.kiko.resources.greet_sent_status
import app.kiko.resources.greet_title
import app.kiko.resources.greet_wave
import app.kiko.resources.tab_chats
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoChatHeader
import app.kiko.ui.components.KikoChatInput
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoMessageBubble
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.KikoVerifiedBadge
import app.kiko.ui.components.rememberPhoto
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/**
 * Premier salut dans une discussion encore vide : fond Papier Ziko identique au chat réel,
 * en-tête cliquable vers le profil, fiche synthétique de la personne, bouton tactile « Envoyer un coucou »
 * et suggestions bilingues au-dessus du champ.
 */
@Composable
internal fun GreetChat(
    partner: Partner,
    draft: String,
    onDraft: (String) -> Unit,
    onBack: () -> Unit,
    onSend: suspend (String) -> Unit,
    scopeLaunch: (suspend () -> Unit) -> Unit,
    onProfile: (() -> Unit)? = null,
) {
    val c = Kiko.colors
    val topics = LocalAppConfig.current.topics
    val ideas = remember(partner.id, topics) { icebreakersFor(partner.commonInterests, topics) }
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
    Column(Modifier.fillMaxSize().background(c.paper).imePadding()) {
        KikoChatHeader(
            name = partner.firstName,
            status = if (sent != null) stringResource(Res.string.greet_sent_status) else partner.metaLine(),
            verified = partner.verified,
            avatarPath = partner.avatarPath,
            onBack = onBack,
            onProfile = onProfile,
            modifier = Modifier.statusBarsPadding(),
        )
        HorizontalDivider(color = c.hair, thickness = 0.75.dp)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            ChatBackdrop(ChatBackground.DoodleSand, SkyPeriod.Day, Modifier.matchParentSize())
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ProfileIntro(partner, onProfile = onProfile)
                val message = sent
                if (message != null) {
                    Spacer(Modifier.weight(1f, fill = false))
                    SentBubble(message, onDone = onBack)
                } else {
                    WaveActionCard(
                        partnerName = partner.firstName,
                        enabled = !busy,
                        onClick = { send(WAVE) },
                    )
                }
                error?.let {
                    Text(
                        it,
                        style = Kiko.type.captionStrong,
                        color = c.error,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        if (sent == null) {
            Column(Modifier.fillMaxWidth().background(c.paper).navigationBarsPadding()) {
                HorizontalDivider(color = c.hair, thickness = 0.75.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ideas.forEach { idea ->
                        IdeaChip(idea, partner) { onDraft(idea.textIn(partner.nativeLanguage)) }
                    }
                }
                KikoChatInput(
                    value = draft,
                    onValueChange = { onDraft(it.take(MAX_GREETING)) },
                    onSend = { send(draft) },
                    grow = true,
                )
            }
        }
    }
}

/** Carte de présentation épurée (cliquable pour ouvrir le profil complet). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileIntro(
    partner: Partner,
    onProfile: (() -> Unit)?,
) {
    val c = Kiko.colors
    val nativeLang = Languages.byCode(partner.nativeLanguage)
    val learnLang = Languages.byCode(partner.learningLanguage)
    val nativeFlag = countryFlag(if (partner.nativeLanguage == "id") "ID" else partner.nativeLanguage.uppercase())
    val learnFlag = countryFlag(if (partner.learningLanguage == "id") "ID" else partner.learningLanguage.uppercase())
    val pairLabel =
        "$nativeFlag ${nativeLang?.displayName() ?: partner.nativeLanguage}  ↔  " +
            "$learnFlag ${learnLang?.displayName() ?: partner.learningLanguage}"
    val shape = RoundedCornerShape(22.dp)

    Column(
        Modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface.copy(alpha = 0.94f), shape)
            .border(1.dp, c.hair, shape)
            .then(if (onProfile != null) Modifier.clickable(role = Role.Button, onClick = onProfile) else Modifier)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(68.dp)
                .background(c.primaryLight, CircleShape)
                .padding(3.dp),
            contentAlignment = Alignment.Center,
        ) {
            KikoAvatar(
                partner.firstName,
                size = 62.dp,
                image = rememberPhoto(partner.avatarPath),
                flagCode = partner.countryCode?.uppercase() ?: partner.nativeLanguage,
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(partner.firstName, style = Kiko.type.name.copy(fontSize = 18.sp), color = c.ink)
                if (partner.verified) KikoVerifiedBadge(size = 15.dp)
            }
            Text(
                pairLabel,
                style = Kiko.type.micro.copy(fontWeight = FontWeight.SemiBold),
                color = c.mid,
                modifier =
                    Modifier
                        .padding(top = 2.dp)
                        .clip(CircleShape)
                        .background(c.tint)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        if (partner.commonInterests.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                partner.commonInterests.take(3).forEach { interest ->
                    KikoTag(interestLabel(interest), style = KikoTagStyle.Ok)
                }
            }
        }

        Text(
            stringResource(Res.string.greet_chat_hint, partner.firstName),
            style = Kiko.type.caption,
            color = c.soft,
            textAlign = TextAlign.Center,
        )
    }
}

/** Bouton-carte chaleureux « Envoyer un coucou » en un seul geste. */
@Composable
private fun WaveActionCard(
    partnerName: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(c.primaryLight.copy(alpha = 0.96f))
            .border(1.dp, c.primaryLightEdge, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(c.surface),
            contentAlignment = Alignment.Center,
        ) {
            Text(WAVE, fontSize = 22.sp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.greet_wave), style = Kiko.type.bodyStrong, color = c.primaryDark)
            Text(stringResource(Res.string.greet_title, partnerName), style = Kiko.type.micro, color = c.mid)
        }
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(c.primaryFill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(KikoIcons.Send, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(16.dp))
        }
    }
}

/** Message envoyé avec bulle cohérente et bouton pour retourner aux discussions. */
@Composable
private fun SentBubble(
    message: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Kiko.colors
    Column(
        modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (message == WAVE) {
            Text(WAVE, fontSize = 54.sp)
        } else {
            KikoMessageBubble(text = message, outgoing = true)
        }
        Text(stringResource(Res.string.greet_sent_status), style = Kiko.type.micro, color = c.mid)
        KikoButton(
            text = stringResource(Res.string.tab_chats),
            onClick = onDone,
            size = KikoButtonSize.Small,
            keepCase = true,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
        )
    }
}

/** Une idée bilingue en carte compacte : lisible sur 2 lignes sans coupure brutale. */
@Composable
private fun IdeaChip(idea: Icebreaker, partner: Partner, onPick: () -> Unit) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .widthIn(min = 180.dp, max = 250.dp)
            .clip(shape)
            .background(c.surface, shape)
            .border(1.dp, c.hair, shape)
            .clickable(role = Role.Button, onClick = onPick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            idea.textIn(partner.nativeLanguage),
            style = Kiko.type.captionStrong.copy(fontSize = 13.5.sp, lineHeight = 18.sp),
            color = c.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (partner.learningLanguage != partner.nativeLanguage) {
            Text(
                idea.textIn(partner.learningLanguage),
                style = Kiko.type.micro.copy(lineHeight = 16.sp),
                color = c.mid,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val WAVE = "👋"
private const val MAX_GREETING = 500
