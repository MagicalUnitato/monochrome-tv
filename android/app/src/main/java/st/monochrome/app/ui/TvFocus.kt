package st.monochrome.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import kotlin.random.Random

// Leave part of the next row or card visible. Keep already-visible items still.
@OptIn(ExperimentalFoundationApi::class)
object TvScrollSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val room = containerSize - size
        if (room < 0f) return offset - offset.coerceIn(room, 0f)
        val margin = minOf(containerSize * 0.15f, room / 2f)
        return offset - offset.coerceIn(margin, room - margin)
    }
}

// Use the Material focus ring for clickables, buttons, tabs and dialogs.
val TvRipple = RippleConfiguration(
    focus = RippleConfiguration.Focus.InsetRing(outerStrokeColor = Color.Black, innerStrokeColor = Color.White),
)

// Controls without a Material indication (seek bar, text fields, read-only rows).
@Composable
fun Modifier.tvFocusOutline(): Modifier {
    if (!LocalTv.current) return this
    var focused by remember { mutableStateOf(false) }
    return onFocusChanged { focused = it.isFocused }.drawWithContent {
        drawContent()
        if (focused) drawFocusOutline()
    }
}

private fun DrawScope.drawFocusOutline() {
    val inset = 2.dp.toPx()
    if (size.minDimension <= 2 * inset) return
    val start = Offset(inset, inset)
    val frame = Size(size.width - 2 * inset, size.height - 2 * inset)
    val corner = CornerRadius(8.dp.toPx())
    drawRoundRect(Color.Black, start, frame, corner, style = Stroke(4.dp.toPx()))
    drawRoundRect(Color.White, start, frame, corner, style = Stroke(2.dp.toPx()))
}

// Each NavBackStackEntry has its own saveable state. Lazy items retain their tokens
// with their item keys, so two appearances of the same album remain distinct.
private class PageFocus(val last: MutableState<Long?>) {
    var pending = last.value
}

private val LocalPageFocus = compositionLocalOf<PageFocus?> { null }

@Composable
fun TvPage(content: @Composable () -> Unit) {
    if (!LocalTv.current) return content()
    val last = rememberSaveable { mutableStateOf<Long?>(null) }
    CompositionLocalProvider(LocalPageFocus provides remember { PageFocus(last) }, content = content)
}

@Composable
fun Modifier.tvAnchor(initial: Boolean = false): Modifier {
    val page = LocalPageFocus.current ?: return this
    val token = rememberSaveable { Random.nextLong() }
    val requester = remember { FocusRequester() }
    // Wait for the outgoing destination to release focus before restoring it.
    if (page.pending == token || (initial && page.last.value == null)) {
        val owner = LocalLifecycleOwner.current
        LaunchedEffect(owner, token) {
            owner.lifecycle.withResumed {}
            repeat(4) {
                withFrameNanos { }
                if (page.pending != token && (!initial || page.last.value != null)) return@LaunchedEffect
                if (requester.requestFocus()) return@LaunchedEffect
            }
        }
    }
    return focusRequester(requester).onFocusChanged {
        if (it.isFocused) {
            page.pending = null
            page.last.value = token
        }
    }
}

@Composable
fun Modifier.tvShelf(): Modifier =
    // LazyRow already owns a focus group. Adding another would remember the group
    // instead of the particular child that the viewer left.
    if (LocalTv.current) focusRestorer() else this

@Composable
fun Modifier.tvFocusGroup(): Modifier =
    if (LocalTv.current) focusRestorer().focusGroup() else this

// The debounced search can still show the previous query when the IME submits.
@Composable
fun rememberSearchSubmit(query: String, completed: String?, results: FocusRequester): () -> Unit {
    val tv = LocalTv.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var pending by remember(query) { mutableStateOf(false) }
    LaunchedEffect(pending, completed) {
        if (pending && completed == query.trim()) {
            withFrameNanos { }
            // An empty result has no focus target. Leave the field active for corrections.
            results.requestFocus()
            pending = false
        }
    }
    return {
        if (tv) {
            keyboard?.hide()
            pending = query.isNotBlank()
        } else focus.clearFocus()
    }
}
