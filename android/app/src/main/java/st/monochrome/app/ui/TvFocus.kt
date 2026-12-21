package st.monochrome.app.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.Box
import kotlinx.coroutines.launch
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.RippleDefaults
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.focusable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.IndicationNodeFactory
import android.content.res.Resources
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

// Focus look for plain clickables: rows, menu entries, tiles. Material controls keep TvRipple.
object TvIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = FocusNode(interactionSource)
    override fun hashCode() = System.identityHashCode(this)
    override fun equals(other: Any?) = other === this

    private class FocusNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
        private var focused = false

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect {
                    when (it) {
                        is FocusInteraction.Focus -> focused = true
                        is FocusInteraction.Unfocus -> focused = false
                        else -> return@collect
                    }
                    invalidateDraw()
                }
            }
        }

        override fun ContentDrawScope.draw() {
            if (focused) {
                val color = currentValueOf(LocalContentColor)
                val inset = 1.dp.toPx()
                val at = Offset(inset, inset)
                val area = Size(size.width - 2 * inset, size.height - 2 * inset)
                val corner = CornerRadius(8.dp.toPx())
                drawRoundRect(color.copy(alpha = 0.16f), at, area, corner)
                drawRoundRect(color, at, area, corner, style = Stroke(2.dp.toPx()))
            }
            drawContent()
        }
    }
}

// Everything the TV layout provides below MonoTheme.
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TvTheme(tv: Boolean, content: @Composable () -> Unit) {
    if (!tv) return CompositionLocalProvider(LocalTv provides false, content = content)
    CompositionLocalProvider(
        LocalTv provides true,
        LocalIndication provides TvIndication,
        LocalRippleThemeConfiguration provides RippleDefaults.InsetFocusRingThemeConfiguration,
        LocalRippleConfiguration provides TvRipple,
        LocalBringIntoViewSpec provides TvScrollSpec,
        content = content,
    )
}

// Artwork of the focused card; screens with a backdrop provide it.
val LocalSpotlight = staticCompositionLocalOf<MutableState<String?>?> { null }

// Ring just outside the bounds, so it also shows on white buttons.
@Composable
fun Modifier.focusRing(focused: Boolean, shape: Shape): Modifier {
    val color = LocalContentColor.current
    return drawWithContent {
        drawContent()
        if (focused) {
            val gap = 4.dp.toPx()
            val outline = shape.createOutline(Size(size.width + 2 * gap, size.height + 2 * gap), layoutDirection, this)
            translate(-gap, -gap) { drawOutline(outline, color, style = Stroke(2.5.dp.toPx())) }
        }
    }
}

@Composable
fun Modifier.tvLift(focused: Boolean, initialFocus: Boolean = false, scale: Float = 1.06f, onFocus: (Boolean) -> Unit): Modifier {
    val size = animateFloatAsState(if (focused) scale else 1f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "lift")
    return tvAnchor(initialFocus).onFocusChanged { onFocus(it.isFocused) }.graphicsLayer {
        scaleX = size.value
        scaleY = size.value
    }
}

// Buttons, chips and tiles. The TV remote lifts and rings the whole element.
@Composable
fun Modifier.focusSurface(
    shape: Shape,
    background: Color = Color.Transparent,
    initialFocus: Boolean = false,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    if (!LocalTv.current) return clip(shape).background(background).combinedClickable(enabled, onLongClick = onLongClick, onClick = onClick)
    var focused by remember { mutableStateOf(false) }
    return tvLift(focused, initialFocus) { focused = it }.focusRing(focused, shape).clip(shape).background(background)
        .combinedClickable(interactionSource = null, indication = null, enabled = enabled, onLongClick = onLongClick, onClick = onClick)
}

// Long text has nothing to focus inside, so the remote scrolls the pane itself.
@Composable
fun Modifier.tvScroll(state: ScrollState): Modifier {
    if (!LocalTv.current) return this
    val scope = rememberCoroutineScope()
    return onKeyEvent { e ->
        val step = when (e.key) {
            Key.DirectionUp -> -160.dp
            Key.DirectionDown -> 160.dp
            else -> return@onKeyEvent false
        }
        if (if (step < 0.dp) !state.canScrollBackward else !state.canScrollForward) return@onKeyEvent false
        if (e.type == KeyEventType.KeyDown) scope.launch { state.animateScrollBy(step.value * Resources.getSystem().displayMetrics.density) }
        true
    }.focusable()
}

// Controls without a Material indication (seek bar, text fields, read-only rows).
@Composable
fun Modifier.tvFocusOutline(radius: Dp = 8.dp): Modifier {
    if (!LocalTv.current) return this
    var focused by remember { mutableStateOf(false) }
    return onFocusChanged { focused = it.hasFocus }.drawWithContent {
        drawContent()
        if (focused) drawFocusOutline(radius)
    }
}

private fun DrawScope.drawFocusOutline(radius: Dp) {
    val inset = 2.dp.toPx()
    if (size.minDimension <= 2 * inset) return
    val start = Offset(inset, inset)
    val frame = Size(size.width - 2 * inset, size.height - 2 * inset)
    val corner = CornerRadius(radius.toPx())
    drawRoundRect(Color.Black, start, frame, corner, style = Stroke(4.dp.toPx()))
    drawRoundRect(Color.White, start, frame, corner, style = Stroke(2.dp.toPx()))
}

// Each NavBackStackEntry has its own saveable state. Lazy items retain their tokens
// with their item keys, so two appearances of the same album remain distinct.
private class PageFocus(val last: MutableState<Long?>) {
    var pending = last.value
    // Anchor that takes focus on the first visit: an explicit initial one, else the first on the page.
    var entry: Long? = null

    // While content loads the page itself holds focus, so it does not fall into the rail.
    var holding by mutableStateOf(false)
    var held = false
    var arrived = false

    // What had focus last, to step back into from the rail.
    var current: FocusRequester? = null

    // False once the viewer has moved to the rail while waiting: do not pull them back.
    val claimable get() = !held || holding
}

// Changes when an overlay closes and focus belongs back on the page underneath.
val LocalTvReturn = compositionLocalOf { 0 }

private val LocalPageFocus = compositionLocalOf<PageFocus?> { null }

private val Directions = setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)

@Composable
fun TvPage(content: @Composable () -> Unit) {
    if (!LocalTv.current) return content()
    val last = rememberSaveable { mutableStateOf<Long?>(null) }
    val page = remember { PageFocus(last) }
    val hold = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val inward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) FocusDirection.Left else FocusDirection.Right
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, LocalTvReturn.current) {
        owner.lifecycle.withResumed {}
        repeat(3) { withFrameNanos { } }
        if (page.arrived) return@LaunchedEffect
        page.holding = true
        page.held = hold.requestFocus()
    }
    Box(
        Modifier.focusRequester(hold)
            .onFocusChanged {
                if (it.hasFocus && !it.isFocused) page.arrived = true
                if (!it.isFocused && page.held) page.holding = false
            }
            .onKeyEvent {
                // Focus on the page itself: step into whatever is there by now.
                page.holding && it.type == KeyEventType.KeyDown && it.key in Directions && focus.moveFocus(FocusDirection.Enter)
            }
            .focusProperties {
                canFocus = page.holding
                onEnter = { if (requestedFocusDirection == inward) page.current?.requestFocus() }
            }.focusTarget(),
        propagateMinConstraints = true,
    ) { CompositionLocalProvider(LocalPageFocus provides page, content = content) }
}

@Composable
fun Modifier.tvAnchor(initial: Boolean = false): Modifier {
    val page = LocalPageFocus.current ?: return this
    val token = rememberSaveable { Random.nextLong() }
    val requester = remember { FocusRequester() }
    if (page.last.value == null && (initial || page.entry == null)) page.entry = token
    // Wait for the outgoing destination to release focus before restoring it.
    if (page.pending == token || page.entry == token) {
        val owner = LocalLifecycleOwner.current
        LaunchedEffect(owner, token) {
            owner.lifecycle.withResumed {}
            repeat(4) {
                withFrameNanos { }
                if (page.pending != token && (page.entry != token || page.last.value != null) || !page.claimable) return@LaunchedEffect
                if (requester.requestFocus()) return@LaunchedEffect
            }
        }
    }
    val returns = LocalTvReturn.current
    val seen = remember { intArrayOf(returns) }
    LaunchedEffect(returns) {
        if (seen[0] == returns) return@LaunchedEffect
        seen[0] = returns
        if (page.last.value == token) requester.requestFocus()
    }
    DisposableEffect(requester) { onDispose { if (page.current == requester) page.current = null } }
    val focus = LocalFocusManager.current
    val (outward, inward) = if (LocalLayoutDirection.current == LayoutDirection.Rtl) Key.DirectionRight to Key.DirectionLeft else Key.DirectionLeft to Key.DirectionRight
    val at = remember { arrayOfNulls<FocusState>(1) }
    return focusRequester(requester).onFocusChanged {
        at[0] = it
        if (it.isFocused) {
            page.pending = null
            page.last.value = token
            page.current = requester
        }
    }.onKeyEvent {
        // Focus search skips buttons nested in a clickable row, such as the menu button of a track.
        val state = at[0]
        if (it.type != KeyEventType.KeyDown || state == null) false
        else if (it.key == inward && state.isFocused) focus.moveFocus(FocusDirection.Enter)
        else if (it.key == outward && state.hasFocus && !state.isFocused) focus.moveFocus(FocusDirection.Exit)
        else false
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
