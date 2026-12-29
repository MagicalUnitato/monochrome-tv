package st.monochrome.app.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One position shared by the mini and full player: 0 is the pill, 1 is full screen. */
@Stable
class PlayerMorph(private val scope: CoroutineScope, internal val pillLayer: GraphicsLayer, open: Boolean) {
    private val at = Animatable(if (open) 1f else 0f, visibilityThreshold = 0.0005f)
    private var goal = open
    private var held = 0f
    private var job: Job? = null

    /** The pill, in root coordinates. */
    var pill by mutableStateOf(Rect.Zero)

    /** The pill's cover, relative to the pill. */
    var pillArt by mutableStateOf(Rect.Zero)
    var pillRadius by mutableStateOf(0f)
    var pillArtRadius by mutableStateOf(6.dp)

    /** The full player's cover, relative to the full player. */
    var art by mutableStateOf(Rect.Zero)
    internal var content: LayoutCoordinates? = null

    /** A finger is on the pill, so the full player is prepared before it has to move. */
    var warm by mutableStateOf(false)

    val value get() = at.value.coerceIn(0f, 1f)
    val shown by derivedStateOf { at.value > 0f }
    val moving by derivedStateOf { at.value > 0f && at.value < 1f }

    fun grab() {
        job?.cancel()
        held = value
        job = scope.launch { at.snapTo(held) }
    }

    fun drag(dy: Float) {
        held = (held - dy / travel).coerceIn(0f, 1f)
        val to = held
        job = scope.launch { at.snapTo(to) }
    }

    /** How far the top edge is from full screen, in pixels. */
    val pulled get() = (1f - held) * travel
    val lifted get() = held * travel

    fun settle(open: Boolean, velocity: Float = 0f) {
        goal = open
        job?.cancel()
        job = scope.launch { at.animateTo(if (open) 1f else 0f, spring(dampingRatio = 1f, stiffness = 260f), -velocity / travel) }
    }

    fun sync(open: Boolean) {
        if (goal != open) settle(open)
    }

    private val travel get() = pill.top.coerceAtLeast(400f)

    fun top(height: Float) = lerp(start(height), 0f, value)

    private fun start(height: Float) = if (pill.isEmpty) height else pill.top

    internal fun window(size: Size): Rect {
        val from = if (pill.isEmpty) Rect(0f, size.height, size.width, size.height) else pill
        val p = value
        val wide = 1f - (1f - p) * (1f - p)
        return Rect(lerp(from.left, 0f, wide), top(size.height), lerp(from.right, size.width, wide), lerp(from.bottom, size.height, p))
    }
}

@Composable
fun rememberPlayerMorph(open: Boolean): PlayerMorph {
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    return remember { PlayerMorph(scope, layer, open) }
}

internal fun ramp(v: Float, from: Float, to: Float) = ((v - from) / (to - from)).coerceIn(0f, 1f)

private data class WindowShape(val rect: Rect, val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        if (radius <= 0f) Outline.Rectangle(rect) else Outline.Rounded(RoundRect(rect, CornerRadius(radius)))
}

/** Clips the full player to a window that grows out of the pill. Touches outside it go to the page behind. */
internal fun Modifier.morphWindow(m: PlayerMorph): Modifier = graphicsLayer {
    val p = m.value
    if (p >= 1f) return@graphicsLayer
    val radius = lerp(m.pillRadius, 28.dp.toPx(), ramp(p, 0f, 0.3f)) * (1f - ramp(p, 0.92f, 1f))
    clip = true
    shape = WindowShape(m.window(size), radius)
    alpha = if (p > 0f) 1f else 0f
}

internal fun Modifier.morphContent(m: PlayerMorph): Modifier =
    graphicsLayer { translationY = m.top(size.height) }.onPlaced { m.content = it }

/** Fades the full player's backdrop in over the pill as it leaves its place. */
internal fun Modifier.morphBackdrop(m: PlayerMorph): Modifier = graphicsLayer { alpha = ramp(m.value, 0f, 0.05f) }

/** Keeps a copy of the pill's contents, so the growing window can draw and fade them instead of the pill. */
internal fun Modifier.morphPill(m: PlayerMorph): Modifier = drawWithContent {
    m.pillLayer.record { this@drawWithContent.drawContent() }
    if (!m.moving) drawLayer(m.pillLayer)
}

internal fun Modifier.morphPillCopy(m: PlayerMorph): Modifier =
    graphicsLayer { alpha = if (m.moving) 1f - ramp(m.value, 0.03f, 0.15f) else 0f }
        .drawBehind { translate(m.pill.left, 0f) { drawLayer(m.pillLayer) } }

/** Reports where the full player's cover sits, and hides it while the travelling one stands in for it. */
internal fun Modifier.morphArt(m: PlayerMorph): Modifier = onGloballyPositioned { c ->
    m.content?.takeIf { it.isAttached && c.isAttached }?.let { m.art = it.localBoundingBoxOf(c, clipBounds = false) }
}.graphicsLayer { alpha = if (m.moving) 0f else 1f }

/** The cover on its way between the pill and the full player. Lives inside [morphContent]. */
internal fun Modifier.morphTraveller(m: PlayerMorph): Modifier = layout { measurable, _ ->
    val side = m.art.width.roundToInt().coerceAtLeast(0)
    val p = measurable.measure(Constraints.fixed(side, side))
    layout(side, side) { p.place(0, 0) }
}.graphicsLayer {
    if (!m.moving || m.art.isEmpty) {
        alpha = 0f
        return@graphicsLayer
    }
    val from = if (m.pillArt.isEmpty) m.art else m.pillArt.translate(m.pill.left, 0f)
    val r = lerp(from, m.art, m.value)
    transformOrigin = TransformOrigin(0f, 0f)
    translationX = r.left
    translationY = r.top
    scaleX = r.width / m.art.width
    scaleY = scaleX
}

/** A corner that looks [from] on the pill and [to] on the full player, whatever the cover is scaled to. */
internal class TravellerShape(private val m: PlayerMorph, private val from: Dp, private val to: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val scale = if (m.art.isEmpty || m.pillArt.isEmpty) 1f else lerp(m.pillArt.width, m.art.width, m.value) / m.art.width
        val most = size.minDimension / 2f
        val radius = lerp((from.toPx() / scale.coerceAtLeast(0.01f)).coerceAtMost(most), to.toPx().coerceAtMost(most), m.value)
        Outline.Rounded(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(radius)))
    }
}
