package app.kiko.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.CallTranscriptLine
import app.kiko.data.PrompterResult
import app.kiko.data.SubtitleWord
import app.kiko.resources.Res
import app.kiko.resources.call_add_to_notebook
import app.kiko.resources.call_added_to_notebook
import app.kiko.resources.call_prompter_loading
import app.kiko.resources.call_prompter_private
import app.kiko.resources.call_prompter_title
import app.kiko.resources.call_prompter_try
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

internal val CallNavyTop = Color(0xFF121629)
internal val CallNavyBottom = Color(0xFF1A203A)
internal val CallPrompterAmber = Color(0xFFF59E2D)
private val HighlightGold = Color(0xFFF3B749)
private val HighlightText = Color(0xFF1A1612)
private val PartnerBadgeAmber = Color(0xFF9A6410)
private val MeBadgeTerracotta = Color(0xFFC94A29)
internal val PrompterCardPaper = Color(0xFFFFFBF2)
private val PrompterBorderGold = Color(0xFFE0B84C)

/**
 * Flux des sous-titres en direct (section 2) :
 * - résultats intermédiaires en gris, finaux en blanc ;
 * - mots clés repérés surlignés en or avec bouton « + mot · sens · au carnet ».
 */
@Composable
internal fun SubtitlesTranscriptList(
    lines: List<CallTranscriptLine>,
    partnerName: String,
    onNoteWord: ((CallWord) -> Unit)?,
    modifier: Modifier = Modifier,
    /** Où en est l'accord de l'autre. */
    answer: PartnerAnswer = PartnerAnswer.None,
) {
    val savedWords = remember { mutableStateSetOf<String>() }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            subtitlesNotice(answer, partnerName),
            style = Kiko.type.caption.copy(fontSize = 12.sp),
            color = Color.White.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(lines, key = { it.id }) { line ->
                TranscriptLineRow(
                    line = line,
                    partnerInitial = partnerName.firstOrNull()?.uppercaseChar()?.toString() ?: "P",
                    savedWords = savedWords,
                    onSaveWord = { word ->
                        savedWords.add(word.base.lowercase())
                        onNoteWord?.invoke(CallWord(word.base, partnerName, line.language, word.sens))
                    },
                )
            }
        }
    }
}

@Composable
private fun TranscriptLineRow(
    line: CallTranscriptLine,
    partnerInitial: String,
    savedWords: Set<String>,
    onSaveWord: (SubtitleWord) -> Unit,
) {
    val textColor = if (line.isFinal) Color.White else Color.White.copy(alpha = 0.58f)
    val annotated = remember(line.text, line.words, line.isFinal) {
        buildAnnotatedString {
            val raw = line.text
            val matchWord = line.words.firstOrNull { w ->
                raw.contains(w.forme, ignoreCase = true)
            }
            if (matchWord == null) {
                append(raw)
            } else {
                val idx = raw.indexOf(matchWord.forme, ignoreCase = true)
                if (idx < 0) {
                    append(raw)
                } else {
                    append(raw.substring(0, idx))
                    withStyle(
                        SpanStyle(
                            background = HighlightGold,
                            color = HighlightText,
                            fontWeight = FontWeight.Bold,
                        ),
                    ) {
                        append(raw.substring(idx, idx + matchWord.forme.length))
                    }
                    append(raw.substring(idx + matchWord.forme.length))
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (line.isMe) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (line.isMe) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Top,
        ) {
            if (!line.isMe) {
                SpeakerBadge(partnerInitial, PartnerBadgeAmber)
                Box(Modifier.size(10.dp))
            }
            Column(
                modifier = Modifier.weight(1f, fill = false),
                horizontalAlignment = if (line.isMe) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    annotated,
                    style = if (line.isFinal) Kiko.type.bodyStrong else Kiko.type.body,
                    color = textColor,
                    textAlign = if (line.isMe) TextAlign.End else TextAlign.Start,
                )
                line.translation?.let { tr ->
                    Text(
                        tr,
                        style = Kiko.type.caption,
                        color = Color.White.copy(alpha = 0.78f),
                        textAlign = if (line.isMe) TextAlign.End else TextAlign.Start,
                    )
                }
            }
            if (line.isMe) {
                Box(Modifier.size(10.dp))
                SpeakerBadge("M", MeBadgeTerracotta)
            }
        }

        if (line.words.isNotEmpty()) {
            line.words.forEach { word ->
                val saved = word.base.lowercase() in savedWords
                Text(
                    text = if (saved) {
                        stringResource(Res.string.call_added_to_notebook, word.forme)
                    } else {
                        stringResource(Res.string.call_add_to_notebook, word.forme, word.sens)
                    },
                    style = Kiko.type.captionStrong.copy(fontSize = 12.sp),
                    color = HighlightText,
                    modifier = Modifier
                        .padding(start = if (line.isMe) 0.dp else 36.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .clickable(enabled = !saved) { onSaveWord(word) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun SpeakerBadge(initial: String, color: Color) {
    Box(
        modifier = Modifier.size(26.dp).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initial,
            style = Kiko.type.captionStrong.copy(fontSize = 12.sp),
            color = Color.White,
        )
    }
}

/**
 * Carte « Le souffleur » (section 3) : affichée uniquement sur l'écran de l'apprenant.
 */
@Composable
internal fun SouffleurCard(
    loading: Boolean,
    result: PrompterResult?,
    spokenIndex: Int?,
    onSpeak: (Int, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PrompterCardPaper)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(CallPrompterAmber.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        KikoIcons.Lightbulb,
                        contentDescription = null,
                        tint = CallPrompterAmber,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    stringResource(Res.string.call_prompter_title),
                    style = Kiko.type.bodyStrong,
                    color = c.ink,
                )
            }
            Text(
                "🔒 ${stringResource(Res.string.call_prompter_private)}",
                style = Kiko.type.caption,
                color = c.mid,
            )
        }

        if (loading) {
            Text(
                stringResource(Res.string.call_prompter_loading),
                style = Kiko.type.caption,
                color = c.mid,
            )
        } else if (result != null) {
            result.intention?.let { intent ->
                Text(
                    "$intent ${stringResource(Res.string.call_prompter_try)}",
                    style = Kiko.type.caption,
                    color = c.mid,
                )
            }

            result.propositions.forEachIndexed { idx, prop ->
                val cardShape = RoundedCornerShape(14.dp)
                val borderColor = if (idx == 0) PrompterBorderGold else c.hair
                val speaking = spokenIndex == idx
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(Color.White)
                        .border(1.2.dp, borderColor, cardShape)
                        .clickable { onSpeak(idx, prop.texte) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            prop.texte,
                            style = Kiko.type.bodyStrong,
                            color = c.ink,
                        )
                        val detail = listOfNotNull(prop.etiquette, prop.sens).joinToString(" · ")
                        Text(
                            detail,
                            style = Kiko.type.caption,
                            color = c.mid,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (speaking) CallPrompterAmber.copy(alpha = 0.25f) else c.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            KikoIcons.Speaker,
                            contentDescription = prop.texte,
                            tint = if (speaking) CallPrompterAmber else c.mid,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
