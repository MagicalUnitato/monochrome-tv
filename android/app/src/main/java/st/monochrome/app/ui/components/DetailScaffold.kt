package st.monochrome.app.ui.components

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
    val tv = LocalTv.current
    val mono = LocalMono.current
    val progress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / threshold.toFloat()).coerceIn(0f, 1f)
        }
    }
    val barAlpha by animateFloatAsState(if (tv || progress >= 0.85f) 1f else 0f, label = "bar")
    Box(Modifier.fillMaxSize()) {
        // Keep the toolbar outside the TV scroll viewport so focus cannot slide under it.
        if (tv) Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp), content = content)
        else content()
        if (menu != null) EntityMenuButton(menu)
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


// Keep artwork and metadata independent of track navigation on a wide screen.
@Composable
fun TrackListLayout(
    listState: LazyListState,
    contentPadding: PaddingValues,
    header: @Composable () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    if (!LocalTv.current) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
            item(key = "header") { header() }
            content()
        }
        return
    }
    Row(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth(0.37f).verticalScroll(rememberScrollState())
                .padding(contentPadding).focusGroup(),
        ) { header() }
        LazyColumn(
            modifier = Modifier.weight(1f).focusGroup(),
            state = listState,
            contentPadding = contentPadding,
            content = content,
        )
    }
}
