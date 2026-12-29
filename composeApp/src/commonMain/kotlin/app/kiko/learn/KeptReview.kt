package app.kiko.learn

import androidx.compose.foundation.background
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.KeptReview
import app.kiko.data.LearnService
import app.kiko.feed.rememberTranslator
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.i18n.uiLanguage
import app.kiko.resources.Res
import app.kiko.resources.kept_review_all
import app.kiko.resources.kept_review_ask
import app.kiko.resources.kept_review_by
import app.kiko.resources.kept_review_count
import app.kiko.resources.kept_review_done
import app.kiko.resources.kept_review_empty
import app.kiko.resources.kept_review_mine
import app.kiko.resources.kept_review_no_translation
import app.kiko.resources.kept_review_show
import app.kiko.resources.notebook_known
import app.kiko.resources.notebook_unknown
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Réviser ses messages gardés : la phrase, je cherche ce qu'elle veut dire, puis sa traduction.
 * Comprise, elle revient de plus en plus tard ; sinon, elle revient vite.
 */
@Suppress("ReturnCount") // un écran par état : chargement, vide, fini, message à revoir
@Composable
internal fun KeptMessagesReview(learn: LearnService) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf<List<KeptReview>?>(null) }
    var queue by remember { mutableStateOf<List<KeptReview>>(emptyList()) }
    var revealed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(Unit) {
        val list = guarded({ error = it }) { learn.keptReviews() }
        all = list
        queue = list.orEmpty().filter { it.due }
    }

    KikoErrorText(error?.text())
    val list = all ?: return
    if (list.isEmpty()) {
        MascotLine(KikoMascotMood.Sleep, stringResource(Res.string.kept_review_empty))
        return
    }
    val item = queue.firstOrNull()
    if (item == null) {
        MascotLine(KikoMascotMood.Yay, stringResource(Res.string.kept_review_done))
        KikoButton(
            stringResource(Res.string.kept_review_all),
            { queue = list },
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
        )
        return
    }
    Text(stringResource(Res.string.kept_review_count, queue.size), style = Kiko.type.label, color = c.soft)
    Column(
        Modifier.fillMaxWidth().background(c.sunLight, RoundedCornerShape(26.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            if (item.mine) {
                stringResource(Res.string.kept_review_mine)
            } else {
                stringResource(Res.string.kept_review_by, item.author)
            },
            style = Kiko.type.micro,
            color = c.mid,
        )
        Text("« ${item.text} »", style = Kiko.type.bodyStrong, color = c.ink)
        if (revealed) {
            Meaning(item)
        } else {
            Text(stringResource(Res.string.kept_review_ask), style = Kiko.type.caption, color = c.mid)
        }
    }
    if (!revealed) {
        KikoButton(stringResource(Res.string.kept_review_show), { revealed = true }, Modifier.fillMaxWidth())
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false, true).forEach { known ->
            KikoButton(
                stringResource(if (known) Res.string.notebook_known else Res.string.notebook_unknown),
                {
                    revealed = false
                    queue = queue.drop(1)
                    scope.launch { guarded({ error = it }) { learn.reviewKept(item.id, known) } }
                },
                Modifier.weight(1f),
                style = if (known) KikoButtonStyle.Primary else KikoButtonStyle.White,
            )
        }
    }
}

/** La traduction dans la langue de l'app ; sans traducteur, ou déjà dans cette langue, on le dit. */
@Composable
private fun Meaning(item: KeptReview) {
    val translator = rememberTranslator()
    val to = uiLanguage()
    var translated by remember(item.id) { mutableStateOf<String?>(null) }
    var failed by remember(item.id) { mutableStateOf(translator == null || item.language == to) }
    LaunchedEffect(item.id, translator) {
        if (translator == null || item.language == to) return@LaunchedEffect
        translated = guarded({ failed = true }) { translator.translate(item.text, item.language, to) }
    }
    val c = Kiko.colors
    when {
        failed -> Text(stringResource(Res.string.kept_review_no_translation), style = Kiko.type.caption, color = c.mid)
        else -> Text(translated ?: "…", style = Kiko.type.body, color = c.mid)
    }
}
