package st.monochrome.app.ui.components

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import st.monochrome.app.ui.LocalTv
import st.monochrome.app.ui.theme.Mono
import st.monochrome.app.ui.theme.MonoStyle

// Cover of whatever the remote is on, dissolving into the page from the top corner.
@Composable
fun SpotlightBackdrop(artwork: String?) {
    var settled by remember { mutableStateOf(artwork) }
    LaunchedEffect(artwork) {
        delay(280)
        settled = artwork
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val base = Mono.Black
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(0.62f).fillMaxHeight(0.86f)) {
            Crossfade(settled, animationSpec = tween(700), label = "spotlight") { url ->
                if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.5f)
            }
            val across = listOf(base, base.copy(alpha = 0.55f), base.copy(alpha = 0.25f))
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(if (rtl) across.reversed() else across)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to base.copy(alpha = 0.45f), 1f to base)))
        }
    }
}

// Blurred cover behind a phone header. TV pages tint the whole screen in DetailScaffold instead.
@Composable
fun BoxScope.HeaderBackdrop(artwork: String?, accent: Color, shade: Color = Mono.Black) {
    if (LocalTv.current) return
    if (MonoStyle.blur && Build.VERSION.SDK_INT >= 31) AsyncImage(
        model = artwork,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize().blur(60.dp),
    )
    Box(
        Modifier.matchParentSize().background(
            Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), shade.copy(alpha = 0.7f), shade)),
        ),
    )
}
