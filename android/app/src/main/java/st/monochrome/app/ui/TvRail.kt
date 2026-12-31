package st.monochrome.app.ui

import st.monochrome.app.data.cover
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import st.monochrome.app.data.artistLine
import st.monochrome.app.ui.components.Artwork
import st.monochrome.app.ui.components.EqualizerBars
import st.monochrome.app.ui.components.glassPane
import st.monochrome.app.ui.components.glassSupported
import st.monochrome.app.ui.components.stage
import androidx.compose.ui.graphics.graphicsLayer
import st.monochrome.app.ui.theme.Mono
import st.monochrome.app.ui.theme.MonoStyle

internal val TvRailWidth = 76.dp

internal class RailItem(val label: String, val icon: ImageVector, val selected: Boolean, val onClick: () -> Unit)

// Icons only while browsing; opens over the page when the remote moves into it.
@Composable
internal fun TvRail(items: List<RailItem>, settings: RailItem, onPlayer: () -> Unit) {
    val player by LocalMono.current.player.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val width by animateDpAsState(if (open) 252.dp else TvRailWidth, tween(220), label = "rail")
    val scrim = animateFloatAsState(if (open) 1f else 0f, tween(220), label = "scrim")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shade = Mono.Black
    val selected = remember { FocusRequester() }
    val anySelected = settings.selected || items.any { it.selected }

    // The rail sits beside the NavHost, not in it, so it can blur the page it opens over.
    val glass = if (open || scrim.value > 0f) stage() else null

    Box(
        Modifier.fillMaxSize().drawBehind {
            if (scrim.value == 0f) return@drawBehind
            if (glass != null) return@drawBehind drawRect(shade, alpha = 0.4f * scrim.value)
            val colors = listOf(shade.copy(alpha = 0.97f * scrim.value), shade.copy(alpha = 0.9f * scrim.value), shade.copy(alpha = 0.35f * scrim.value))
            drawRect(Brush.horizontalGradient(if (rtl) colors.reversed() else colors))
        },
    )
    if (glass != null) Box(Modifier.width(width).fillMaxHeight().graphicsLayer { alpha = scrim.value }.glassPane(glass, 0.dp, Mono.Raised, deep = false))
    Column(
        Modifier.width(width).fillMaxHeight().onFocusChanged { open = it.hasFocus }
            .focusProperties { onEnter = { if (anySelected) selected.requestFocus() } }.focusGroup()
            .padding(horizontal = 14.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Spacer(Modifier.weight(1f))
        items.forEach { Entry(it, open, if (it.selected) Modifier.focusRequester(selected) else Modifier) }
        Spacer(Modifier.weight(1f))
        player.current?.let { t ->
            RailRow(open, false, t.title, onPlayer, Modifier.height(56.dp), {
                Box(contentAlignment = Alignment.Center) {
                    Artwork(t.cover, Modifier.size(40.dp), radius = 6.dp)
                    Box(Modifier.size(40.dp).clip(MonoStyle.artShape(6.dp)).background(Color.Black.copy(alpha = 0.45f)))
                    EqualizerBars(player.isPlaying, Color.White)
                }
            }) { color ->
                Text(t.title, style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t.artistLine, style = MaterialTheme.typography.bodySmall, color = color.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Entry(settings, open, if (settings.selected) Modifier.focusRequester(selected) else Modifier)
    }
}

@Composable
private fun Entry(item: RailItem, open: Boolean, modifier: Modifier) {
    RailRow(open, item.selected, item.label, item.onClick, modifier.height(48.dp), { color ->
        Icon(item.icon, null, tint = color, modifier = Modifier.size(24.dp))
    }) { color ->
        Text(item.label, style = MaterialTheme.typography.titleMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RailRow(
    open: Boolean,
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier,
    leading: @Composable (Color) -> Unit,
    label: @Composable (Color) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val color = if (focused) Mono.Black else if (selected) Mono.Text else Mono.Muted
    Row(
        modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.clip(MonoStyle.shape(12.dp))
            .background(if (focused) Mono.Text else if (!selected) Color.Transparent else if (glassSupported) Mono.Text.copy(alpha = 0.14f) else Mono.Elevated)
            .clickable(null, null, onClick = onClick)
            .semantics { contentDescription = description; this.selected = selected },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { leading(color) }
        AnimatedVisibility(open, enter = fadeIn(tween(160, delayMillis = 80)), exit = fadeOut(tween(80))) {
            Column(Modifier.padding(start = 8.dp, end = 12.dp)) { label(color) }
        }
    }
}
