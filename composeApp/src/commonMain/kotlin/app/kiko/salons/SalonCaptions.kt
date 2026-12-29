package app.kiko.salons

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.SalonRoom
import app.kiko.feed.rememberTranslator
import app.kiko.i18n.text
import app.kiko.i18n.uiLanguage
import app.kiko.resources.Res
import app.kiko.resources.salon_captions_off
import app.kiko.resources.salon_captions_waiting
import app.kiko.resources.salon_translate
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.LightPalette
import org.jetbrains.compose.resources.stringResource

/** Les sous-titres en direct, traduits si on le demande. */
@Suppress("CyclomaticComplexMethod") // trois états et la traduction à la demande
@Composable
internal fun Captions(state: SalonState, room: SalonRoom) {
    val c = Kiko.colors
    val translator = rememberTranslator()
    val to = uiLanguage()
    val from = room.info.language
    val captions by rememberUpdatedState(state.captions)
    var translate by remember { mutableStateOf(false) }
    val translations = remember(translator, from, to) {
        translator?.takeIf { from != to }?.let { CaptionTranslations(it, from, to) }
    }
    LaunchedEffect(translate, state.captionsOn, translations) {
        if (!translate || !state.captionsOn || translations == null) return@LaunchedEffect
        translations.follow(snapshotFlow { captions })
        translate = false
    }
    Column(
        Modifier.fillMaxWidth().background(CaptionsBack, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("CC", style = Kiko.type.label, color = c.sun, modifier = Modifier.weight(1f))
            if (translations != null && state.captionsOn) {
                Text(
                    stringResource(Res.string.salon_translate),
                    style = Kiko.type.micro,
                    color = if (translate) c.sun else CaptionsText.copy(alpha = 0.7f),
                    modifier = Modifier.clickable { translate = !translate }.padding(4.dp),
                )
            }
        }
        when {
            !state.captionsOn -> CaptionLine(null, stringResource(Res.string.salon_captions_off), dim = true)
            state.captions.isEmpty() -> CaptionLine(null, stringResource(Res.string.salon_captions_waiting), dim = true)
            else -> state.captions.forEach { cap ->
                val who = room.members.firstOrNull { it.id == cap.speakerId }?.name
                val text = translations?.get(cap.segment)?.takeIf { translate } ?: cap.text
                CaptionLine(who, text, dim = !cap.final)
            }
        }
        translations?.error?.takeIf { state.captionsOn }?.let {
            Text(it.text(), style = Kiko.type.caption, color = c.sun)
        }
    }
}

// Les sous-titres restent clairs sur fond foncé dans les deux thèmes.
private val CaptionsBack = LightPalette.ink
private val CaptionsText = LightPalette.paper

@Composable
private fun CaptionLine(who: String?, text: String, dim: Boolean) {
    val c = Kiko.colors
    Column {
        who?.let { Text(it, style = Kiko.type.micro, color = c.sun) }
        Text(text, style = Kiko.type.body, color = CaptionsText.copy(alpha = if (dim) 0.7f else 1f))
    }
}
