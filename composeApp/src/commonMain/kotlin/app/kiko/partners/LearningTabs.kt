package app.kiko.partners

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.matches
import app.kiko.notifications.LocalStore
import app.kiko.resources.Res
import app.kiko.resources.common_close
import app.kiko.resources.learning_tabs_add
import app.kiko.resources.learning_tabs_hint
import app.kiko.resources.learning_tabs_title
import app.kiko.resources.onb_language_search
import app.kiko.resources.words_filter_due
import app.kiko.ui.components.CheckItem
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCheckList
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoSearchField
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/**
 * Les langues que j'apprends, en onglets en haut de Partenaires et du Fil : celle de mon profil,
 * puis celles ajoutées avec « + » (gardées sur le téléphone). L'onglet choisi est le même partout.
 */
object LearningTabs {
    private const val KEY = "learning-tabs"

    private val extra =
        mutableStateListOf<String>().apply {
            runCatching { LocalStore.get(KEY) }.getOrNull()?.split(',')?.filter { Languages.byCode(it) != null }
                ?.let(::addAll)
        }

    /** null : la langue de mon profil. */
    private var chosen by mutableStateOf<String?>(null)

    /**
     * Les onglets : la langue de mon profil d'abord, puis les ajoutées. [also] : les langues de ce qu'on montre,
     * pour que rien ne reste sans onglet.
     */
    fun all(learning: String, also: Collection<String> = emptyList()): List<String> =
        (listOf(learning) + extra + also).distinct()

    fun selected(learning: String, also: Collection<String> = emptyList()): String =
        chosen?.takeIf { it in all(learning, also) } ?: learning

    fun select(code: String) {
        chosen = code
    }

    fun toggle(code: String) {
        if (code in extra) extra.remove(code) else extra.add(code)
        runCatching { LocalStore.set(KEY, extra.joinToString(",").ifEmpty { null }) }
    }

    /** Réinitialise les onglets mémorisés (déconnexion ou changement de compte). */
    fun reset() {
        extra.clear()
        chosen = null
        runCatching { LocalStore.set(KEY, null) }
    }
}

/**
 * La rangée des onglets de langue : drapeau et nom, puis « + » pour en ajouter.
 * [also] : voir [LearningTabs.all]. [due] : combien de cartes à revoir par langue, dans le Carnet.
 * [trailing] : d'autres pastilles au bout de la rangée (« Disponible » sur Partenaires).
 */
@Composable
internal fun LearningLanguageTabs(
    learning: String,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    also: Collection<String> = emptyList(),
    due: Map<String, Int> = emptyMap(),
    trailing: @Composable () -> Unit = {},
) {
    val c = Kiko.colors
    val selected = LearningTabs.selected(learning, also)
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LearningTabs.all(learning, also).forEach { code ->
            val name = Languages.byCode(code)?.displayName() ?: code.uppercase()
            LanguageTab(name, code, code == selected, due[code] ?: 0) {
                LearningTabs.select(code)
            }
        }
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .border(1.dp, c.hair, CircleShape)
                .clickable(role = Role.Button, onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                KikoIcons.Plus,
                stringResource(Res.string.learning_tabs_add),
                tint = c.ink,
                modifier = Modifier.size(16.dp),
            )
        }
        trailing()
    }
}

/** Un onglet de langue, plus fin qu'une pastille : drapeau et nom, bord d'un trait. */
@Composable
private fun LanguageTab(label: String, flag: String, selected: Boolean, due: Int, onClick: () -> Unit) {
    val c = Kiko.colors
    val toReview = stringResource(Res.string.words_filter_due)
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .height(32.dp)
            .clip(shape)
            .background(if (selected) c.primaryLight else c.surface, shape)
            .border(1.dp, if (selected) c.primary else c.hair, shape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        KikoFlag(flag, width = 16.dp)
        Text(label, style = Kiko.type.caption, color = if (selected) c.primaryDark else c.ink)
        if (due > 0) {
            Text(
                "$due",
                style = Kiko.type.micro,
                color = c.onSun,
                modifier =
                    Modifier
                        .background(c.sun, CircleShape)
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                        .semantics { contentDescription = "$toReview : $due" },
            )
        }
    }
}

/** Choisir les langues en onglets : une liste à cocher de toutes les langues, avec une recherche. */
@Composable
internal fun LearningTabsSheet(learning: String, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val tabs = LearningTabs.all(learning).toSet()
    KikoSheet(stringResource(Res.string.learning_tabs_title)) {
        Text(stringResource(Res.string.learning_tabs_hint), style = Kiko.type.caption, color = Kiko.colors.mid)
        KikoSearchField(
            query,
            { query = it },
            Modifier.fillMaxWidth(),
            placeholder = stringResource(Res.string.onb_language_search),
        )
        Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            KikoCheckList(
                items =
                    Languages.sorted().filter { it.matches(query) }.map {
                        val native = it.nativeName.takeIf { n -> n != it.displayName() }
                        CheckItem(it.code, it.displayName(), native, it.code)
                    },
                selected = tabs,
                // La langue du profil reste : elle se change dans « Modifier le profil ».
                onToggle = { if (it != learning) LearningTabs.toggle(it) },
            )
        }
        KikoButton(
            stringResource(Res.string.common_close),
            onClose,
            Modifier.fillMaxWidth().padding(top = 4.dp),
            style = KikoButtonStyle.White,
        )
    }
}
