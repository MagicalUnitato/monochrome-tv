package st.monochrome.app.ui.components

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import st.monochrome.app.ui.focusSurface
import st.monochrome.app.ui.LocalTv
import st.monochrome.app.ui.LocalMono
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import st.monochrome.app.ui.theme.monoGlow
import st.monochrome.app.ui.theme.headingCase
import st.monochrome.app.ui.theme.MonoStyle
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import st.monochrome.app.R
import st.monochrome.app.data.Album
import st.monochrome.app.i18n.UiText
import st.monochrome.app.i18n.asString
import st.monochrome.app.data.typeLabelRes
import st.monochrome.app.ui.theme.Mono

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Failed(val text: UiText) : Loadable<Nothing> {
        constructor(message: String) : this(UiText.Raw(message))

        val message: String @Composable get() = text.asString()
    }
    data class Ready<T>(val value: T) : Loadable<T>
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
fun formatLongDuration(ms: Long): String {
    val mins = (ms / 60000).toInt()
    val minutes = pluralStringResource(R.plurals.common_duration_minutes, mins % 60, mins % 60)
    if (mins < 60) return pluralStringResource(R.plurals.common_duration_minutes, mins, mins)
    val hours = pluralStringResource(R.plurals.common_duration_hours, mins / 60, mins / 60)
    return stringResource(R.string.common_duration_hours_minutes, hours, minutes)
}

@Composable
fun Album.typeName(): String = stringResource(typeLabelRes)

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = MonoStyle.space(28.dp), bottom = MonoStyle.space(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(headingCase(title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(action, style = MaterialTheme.typography.labelLarge, color = Mono.Muted)
            }
        }
    }
}

@Composable
fun ExplicitBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.padding(end = 6.dp).size(15.dp).clip(RoundedCornerShape(3.dp)).background(Mono.Muted.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.common_explicit_badge), color = Mono.Black, fontSize = 9.sp, style = MaterialTheme.typography.labelSmall, letterSpacing = 0.sp)
    }
}

@Composable
fun EqualizerBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "eq")
    val specs = listOf(420, 300, 520)
    val heights = specs.mapIndexed { i, d ->
        t.animateFloat(
            initialValue = 0.25f + i * 0.15f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(d), RepeatMode.Reverse),
            label = "bar$i",
        )
    }
    Row(modifier.size(16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        heights.forEachIndexed { i, h ->
            val v by h
            Box(
                Modifier.width(4.dp).fillMaxHeight(if (playing) v else 0.3f + i * 0.1f)
                    .clip(RoundedCornerShape(topStart = 1.dp, topEnd = 1.dp)).background(color),
            )
        }
    }
}

// The remote has its own Back key, so TV titles stand alone.
@Composable
fun BackButton(onBack: () -> Unit = LocalMono.current.back) {
    if (LocalTv.current) Spacer(Modifier.width(16.dp))
    else IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), tint = Mono.Text) }
}

@Composable
fun TitleBar(title: String, onBack: () -> Unit = LocalMono.current.back, actions: @Composable () -> Unit = {}) {
    val tv = LocalTv.current
    Row(
        Modifier.statusBarsPadding().fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = if (tv) 28.dp else 4.dp, bottom = if (tv) 12.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onBack)
        Text(
            if (tv) headingCase(title) else title,
            style = if (tv) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Mono.Muted, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
    }
}

@Composable
fun MessageState(
    title: String,
    body: String? = null,
    icon: ImageVector = Icons.Rounded.CloudOff,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = Mono.Faint, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Mono.Muted, textAlign = TextAlign.Center)
        }
        if (action != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            PillButton(action, onClick = onAction)
        }
    }
}

@Composable
fun FilterChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Box(
        modifier.focusSurface(CircleShape, if (selected) Mono.Text else Mono.Elevated, onLongClick = onLongClick, onClick = onClick)
            .then(if (selected || !LocalTv.current) Modifier else Modifier.glass(CircleShape))
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) Mono.Black else Mono.Text, maxLines = 1)
    }
}

@Composable
fun PillButton(
    text: String,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val bg = if (filled) Mono.Text else Color.Transparent
    val fg = if (filled) Mono.Black else Mono.Text
    Row(
        modifier.then(if (filled) Modifier.monoGlow(MonoStyle.pill, bg) else Modifier)
            .focusSurface(MonoStyle.pill, if (filled) bg else Mono.Elevated, onClick = onClick)
            .then(if (filled || !LocalTv.current) Modifier else Modifier.glass(MonoStyle.pill))
            .padding(horizontal = 18.dp, vertical = MonoStyle.space(9.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
