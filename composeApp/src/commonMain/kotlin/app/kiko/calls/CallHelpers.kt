@file:OptIn(ExperimentalTime::class)

package app.kiko.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.data.CallTopic
import app.kiko.data.LocalBalance
import app.kiko.resources.Res
import app.kiko.resources.call_half
import app.kiko.resources.call_half_left
import app.kiko.resources.call_half_over
import app.kiko.resources.call_half_plus_two
import app.kiko.resources.call_half_skip
import app.kiko.resources.call_note_added
import app.kiko.resources.call_note_placeholder
import app.kiko.resources.call_note_word
import app.kiko.resources.call_topics_failed
import app.kiko.resources.call_topics_loading
import app.kiko.resources.call_topics_more
import app.kiko.resources.call_topics_open
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Pendant l'appel (maquette 20) : la langue du moment et le temps qui reste, « +2 min » et
 * « Passer maintenant », les idées de sujets « si ça coince », et les mots notés.
 */
@Composable
internal fun CallHelpers(
    state: CallState,
    plan: HalfPlan?,
    onPlusTwo: () -> Unit,
    onSkip: () -> Unit,
    onNoteWord: ((CallWord) -> Unit)?,
) {
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Clock.System.now()
            delay(1000)
        }
    }
    var word by remember { mutableStateOf("") }
    val noted = remember { mutableStateListOf<String>() }
    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (plan != null) {
            val t = now.toEpochMilliseconds()
            val code = plan.languageAt(t)
            HalfPill(plan, t)
            if (!plan.isOver(t)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KikoButton(
                        stringResource(Res.string.call_half_plus_two),
                        onPlusTwo,
                        size = KikoButtonSize.Small,
                        style = KikoButtonStyle.White,
                        keepCase = true,
                    )
                    KikoButton(
                        stringResource(Res.string.call_half_skip),
                        onSkip,
                        size = KikoButtonSize.Small,
                        style = KikoButtonStyle.White,
                        keepCase = true,
                    )
                }
            }
            state.callId?.let { TopicIdeas(it, code, plan.halfIndex(t)) }
        }
        if (onNoteWord != null) {
            noted.forEach {
                Text(
                    "$it · " + stringResource(Res.string.call_note_added) + " ✓",
                    style = Kiko.type.caption,
                    color = Color.White,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KikoTextField(
                    word,
                    { word = it.take(80) },
                    Modifier.weight(1f),
                    placeholder = stringResource(Res.string.call_note_placeholder),
                )
                KikoButton(
                    stringResource(Res.string.call_note_word),
                    {
                        val w = word.trim()
                        if (w.isNotEmpty()) {
                            onNoteWord(CallWord(w, state.partnerName))
                            noted.add(w)
                            word = ""
                        }
                    },
                    size = KikoButtonSize.Small,
                    style = KikoButtonStyle.White,
                    keepCase = true,
                )
            }
        }
    }
}

/** « Moitié en indonésien · 4:12 » : la langue du moment et ce qu'il en reste. */
@Composable
internal fun HalfPill(
    plan: HalfPlan,
    atMillis: Long,
    modifier: Modifier = Modifier,
    face: Color = Color.White.copy(alpha = 0.2f),
) {
    val code = plan.languageAt(atMillis)
    val label = if (plan.isOver(atMillis)) {
        stringResource(Res.string.call_half_over)
    } else {
        stringResource(Res.string.call_half, Languages.byCode(code)?.inSentence() ?: code) + " · " +
            stringResource(Res.string.call_half_left, elapsed(plan.leftMillis(atMillis) / 1000))
    }
    Text(
        label,
        style = Kiko.type.captionStrong,
        color = Color.White,
        modifier = modifier.background(face, CircleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/**
 * « Si ça coince » : 3 idées de sujets pour la moitié en cours, demandées au début de chaque moitié
 * et gardées jusqu'à la suivante ; « Autres idées » en redemande sans répéter les précédentes.
 */
@Composable
private fun TopicIdeas(callId: String, halfLanguage: String, halfIndex: Int) {
    val balance = LocalBalance.current ?: return
    val scope = rememberCoroutineScope()
    val cache = remember(callId) { mutableStateMapOf<Int, List<CallTopic>>() }
    val proposed = remember(callId) { mutableStateListOf<String>() }
    var open by remember(callId) { mutableStateOf(false) }
    var loading by remember(callId) { mutableStateOf(false) }
    var failed by remember(callId) { mutableStateOf(false) }

    fun load(force: Boolean) {
        if (loading || (!force && cache.containsKey(halfIndex))) return
        val half = halfIndex
        scope.launch {
            loading = true
            failed = false
            val topics = runCatching { balance.topics(callId, halfLanguage, proposed.toList()) }.getOrNull()
            loading = false
            if (topics.isNullOrEmpty()) {
                failed = true
            } else {
                cache[half] = topics
                proposed.addAll(topics.map { it.label })
            }
        }
    }
    LaunchedEffect(callId, halfIndex) { load(force = false) }

    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(Res.string.call_topics_open),
            style = Kiko.type.captionStrong,
            color = Color.White,
            modifier = Modifier.fillMaxWidth().clickable { open = !open },
        )
        if (open) {
            val topics = cache[halfIndex].orEmpty()
            when {
                loading && topics.isEmpty() -> Text(
                    stringResource(Res.string.call_topics_loading),
                    style = Kiko.type.caption,
                    color = Color.White.copy(alpha = 0.8f),
                )
                failed && topics.isEmpty() -> Text(
                    stringResource(Res.string.call_topics_failed),
                    style = Kiko.type.caption,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
            topics.forEach { topic ->
                Column {
                    Text(topic.label, style = Kiko.type.bodyStrong, color = Color.White)
                    Text(topic.question, style = Kiko.type.body, color = Color.White.copy(alpha = 0.85f))
                }
            }
            KikoButton(
                stringResource(Res.string.call_topics_more),
                { load(force = true) },
                size = KikoButtonSize.Small,
                style = KikoButtonStyle.White,
                keepCase = true,
            )
        }
    }
}
