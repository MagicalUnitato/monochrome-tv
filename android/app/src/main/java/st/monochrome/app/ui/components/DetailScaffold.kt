package st.monochrome.app.ui.components

import st.monochrome.app.ui.TvRailWidth
import androidx.compose.ui.geometry.Size
import st.monochrome.app.ui.theme.contrasting
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.focusGroup
import st.monochrome.app.ui.theme.headingCase
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import st.monochrome.app.R
import st.monochrome.app.ui.LocalTv
import st.monochrome.app.ui.LocalMono
import st.monochrome.app.ui.theme.Appearance
import st.monochrome.app.ui.theme.Mono
import st.monochrome.app.ui.theme.darken

@Composable
fun DetailScaffold(
    title: String,
    listState: LazyListState,
    tint: Color,
    threshold: Int = 600,
    menu: EntityTarget? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    if (LocalTv.current) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val glow = if (Appearance.colors.light) tint.copy(alpha = 0.35f) else tint.darken(0.45f)
        val base = Mono.Black
        Box(
            Modifier.fillMaxSize().drawBehind {
                // Reaches under the rail, which sits outside the page.
                val rail = TvRailWidth.toPx()
                val from = if (rtl) 0f else -rail
                drawRect(Brush.radialGradient(listOf(glow, base), Offset(if (rtl) size.width + rail else from, 0f), size.width * 0.9f), Offset(from, 0f), Size(size.width + rail, size.height))
            },
            content = content,
        )
        return
    }
    val mono = LocalMono.current
    val progress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / threshold.toFloat()).coerceIn(0f, 1f)
        }
    }
    val barAlpha by animateFloatAsState(if (progress >= 0.85f) 1f else 0f, label = "bar")
    Box(Modifier.fillMaxSize()) {
        content()
        if (menu != null) Box(
            Modifier.align(Alignment.TopEnd).zIndex(1f).statusBarsPadding().height(56.dp).padding(end = 4.dp),
            contentAlignment = Alignment.Center,
        ) { EntityMenuButton(menu, Color.White, Modifier.size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))) }
        Box(
            Modifier.fillMaxWidth().background((if (Appearance.colors.light) Mono.Raised else tint.darken(0.72f)).copy(alpha = barAlpha)).statusBarsPadding().height(56.dp),
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = mono.back) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f * (1 - barAlpha))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), tint = if (barAlpha > 0.5f) Mono.Text else Color.White)
                    }
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    headingCase(title),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = if (menu != null) 52.dp else 0.dp).alpha(barAlpha),
                )
            }
        }
    }
}


// Keep artwork, metadata and actions independent of track navigation on a wide screen.
@Composable
fun TrackListLayout(
    listState: LazyListState,
    contentPadding: PaddingValues,
    header: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    if (!LocalTv.current) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
            item(key = "header") { header() }
            item(key = "actions") { actions() }
            content()
        }
        return
    }
    val padding = PaddingValues(top = 20.dp, bottom = contentPadding.calculateBottomPadding())
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth(0.37f).verticalScroll(rememberScrollState())
                .padding(padding).focusGroup(),
        ) {
            header()
            actions()
        }
        LazyColumn(
            modifier = Modifier.weight(1f).padding(end = 28.dp).focusGroup(),
            state = listState,
            contentPadding = padding,
            content = content,
        )
    }
}

// Play, shuffle and the page's own icons: one thumb-reach row on a phone, labelled buttons on TV.
@Composable
fun DetailActions(
    onPlay: (() -> Unit)?,
    onShuffle: (() -> Unit)? = null,
    playing: Boolean = false,
    tint: Color = Mono.Text,
    modifier: Modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    menu: EntityTarget? = null,
    playText: String? = null,
    tvAlign: Alignment.Horizontal = Alignment.CenterHorizontally,
    extras: @Composable RowScope.() -> Unit = {},
) {
    val icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    val label = playText ?: stringResource(if (playing) R.string.player_pause else R.string.action_play)
    if (LocalTv.current) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp).fillMaxWidth(), horizontalAlignment = tvAlign) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (onPlay != null) PillButton(label, filled = true, icon = icon, onClick = onPlay)
                if (onShuffle != null) PillButton(stringResource(R.string.action_shuffle), icon = Icons.Rounded.Shuffle, onClick = onShuffle)
            }
            FlowRow(Modifier.padding(top = 8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                extras()
                if (menu != null) EntityMenuButton(menu, Mono.Muted)
            }
        }
        return
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        extras()
        Spacer(Modifier.weight(1f))
        if (onShuffle != null) {
            IconButton(onClick = onShuffle) {
                Icon(Icons.Rounded.Shuffle, stringResource(R.string.action_shuffle), tint = Mono.Muted, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(8.dp))
        }
        if (playText != null && onPlay != null) Text(playText, style = MaterialTheme.typography.labelLarge, color = Mono.Muted, modifier = Modifier.padding(end = 12.dp))
        if (onPlay != null) Box(
            Modifier.size(56.dp).clip(CircleShape).background(tint).clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = tint.contrasting(), modifier = Modifier.size(30.dp)) }
    }
}
