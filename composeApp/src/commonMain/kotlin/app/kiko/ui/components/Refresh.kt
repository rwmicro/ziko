package app.kiko.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.kiko.ui.theme.Kiko

/** Tirer la liste vers le bas la recharge ; [content] doit pouvoir défiler, même vide ([KikoScrollable]). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KikoPullToRefresh(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = Kiko.colors.surface,
                color = Kiko.colors.primary,
            )
        },
        content = content,
    )
}

/** Un état vide ou une erreur, qu'on peut quand même tirer pour actualiser. */
@Composable
fun KikoScrollable(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) { content() }
}

/** Des lignes grises le temps du chargement ; [description] est lue à leur place. */
@Composable
fun KikoSkeletonRows(description: String, modifier: Modifier = Modifier, count: Int = 5) {
    val c = Kiko.colors
    Column(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        repeat(count) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(c.tint))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth(NAME_WIDTH).height(14.dp).clip(CircleShape).background(c.tint))
                    Box(Modifier.fillMaxWidth(LINE_WIDTH).height(12.dp).clip(CircleShape).background(c.tint))
                }
            }
        }
    }
}

private const val NAME_WIDTH = 0.4f
private const val LINE_WIDTH = 0.85f
