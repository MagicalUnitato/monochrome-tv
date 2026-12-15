package st.monochrome.app.ui.settings

import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.delay
import st.monochrome.app.R
import st.monochrome.app.ui.LocalMono
import st.monochrome.app.ui.components.MonoTextField
import st.monochrome.app.ui.components.PillButton
import st.monochrome.app.ui.components.copyLink
import st.monochrome.app.ui.components.monoSwitchColors
import st.monochrome.app.ui.components.shareLink
import st.monochrome.app.ui.theme.Appearance
import st.monochrome.app.ui.theme.Mono
import st.monochrome.core.ThemeColors
import st.monochrome.core.ThemeSpec
import st.monochrome.core.themeDecode
import st.monochrome.core.themeDefault
import st.monochrome.core.themeEncode
import st.monochrome.core.themeLink
import st.monochrome.core.themePresets
import st.monochrome.core.themeToJson
import kotlin.math.roundToInt

private val presets: List<ThemeSpec> by lazy { themePresets() }

private val HEX = Regex("^#?[0-9a-fA-F]{6}$")

private fun hexColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)

private fun Color.hex() = "#%06x".format(toArgb() and 0xFFFFFF)

private fun edit(f: (ThemeSpec) -> ThemeSpec) {
    Appearance.custom?.let { Appearance.editCustom(f(it)) }
}

private fun step(v: Float, by: Float) = (v / by).roundToInt() * by

@Composable
fun CustomThemeGallery() {
    val active = Appearance.spec
    val tiles = presets + listOf(Appearance.custom?.takeIf { c -> presets.none { it == c } } ?: themeDefault())
    Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.theme_gallery_title), style = MaterialTheme.typography.titleMedium)
        tiles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { t ->
                    SpecTile(t, active != null && active == t, Modifier.weight(1f)) { Appearance.applyCustom(t) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SpecTile(spec: ThemeSpec, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg = hexColor(spec.colors.background)
    val fg = hexColor(spec.colors.text)
    val accent = hexColor(spec.colors.accent)
    val surface = hexColor(spec.colors.surface2)
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.clip(shape).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.3f).clip(shape)
                .border(if (selected) 2.dp else 1.dp, if (selected) Mono.Text else Mono.Line, shape),
        ) {
            Column(Modifier.fillMaxSize().background(bg).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(accent))
                    Box(Modifier.size(14.dp).clip(CircleShape).background(surface))
                }
                Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(CircleShape).background(fg))
                Box(Modifier.fillMaxWidth(0.5f).height(5.dp).clip(CircleShape).background(fg.copy(alpha = 0.5f)))
            }
        }
        Text(
            spec.name,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Mono.Text else Mono.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 6.dp),
        )
    }
}

@Composable
fun MyThemes() {
    val mono = LocalMono.current
    val context = LocalContext.current
    var importing by remember { mutableStateOf(false) }
    val active = Appearance.spec
    Column(Modifier.fillMaxWidth()) {
        if (Appearance.saved.isEmpty()) Text(
            stringResource(R.string.theme_my_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = Mono.Muted,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
        Appearance.saved.forEach { t ->
            Row(
                Modifier.fillMaxWidth().clickable { Appearance.applyCustom(t) }.padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(
                        Brush.linearGradient(listOf(hexColor(t.colors.background), hexColor(t.colors.background), hexColor(t.colors.accent), hexColor(t.colors.accent))),
                    ).border(1.dp, Mono.Line, CircleShape),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (t.author.isNotBlank()) Text(
                        stringResource(R.string.theme_by_author, t.author),
                        style = MaterialTheme.typography.bodySmall,
                        color = Mono.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (active == t) Icon(Icons.Rounded.Check, null, tint = Mono.Text, modifier = Modifier.size(20.dp))
                IconButton(onClick = { Appearance.deleteTheme(t) }) {
                    Icon(Icons.Rounded.Delete, stringResource(R.string.action_delete), tint = Mono.Muted)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PillButton(stringResource(R.string.theme_import)) { importing = true }
            if (active != null) {
                PillButton(stringResource(R.string.theme_share_link)) { shareLink(context, themeLink(active)) }
                PillButton(stringResource(R.string.theme_copy_code)) {
                    copyLink(context, themeEncode(active))
                    mono.toast(mono.str(R.string.theme_copied))
                }
                PillButton(stringResource(R.string.theme_copy_json)) {
                    copyLink(context, themeToJson(active))
                    mono.toast(mono.str(R.string.theme_copied))
                }
            }
        }
    }
    if (importing) ImportDialog { importing = false }
}

@Composable
private fun ImportDialog(onDismiss: () -> Unit) {
    val mono = LocalMono.current
    val context = LocalContext.current
    var text by remember {
        val clip = runCatching {
            context.getSystemService(ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        }.getOrNull()
        mutableStateOf(clip?.takeIf { it.contains("MT1.") }?.trim().orEmpty())
    }
    var invalid by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Mono.Raised,
        titleContentColor = Mono.Text,
        textContentColor = Mono.Muted,
        title = { Text(stringResource(R.string.theme_import_title)) },
        text = {
            MonoTextField(
                value = text,
                onValueChange = { text = it; invalid = false },
                label = stringResource(R.string.theme_import_hint),
                singleLine = false,
                isError = invalid,
                supportingText = if (invalid) stringResource(R.string.theme_import_invalid) else null,
                modifier = Modifier.fillMaxWidth().height(160.dp),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val spec = runCatching { themeDecode(text) }.getOrNull()
                if (spec == null) {
                    invalid = true
                } else {
                    Appearance.saveTheme(spec)
                    Appearance.applyCustom(spec)
                    mono.toast(mono.str(R.string.theme_applied, spec.name))
                    onDismiss()
                }
            }) { Text(stringResource(R.string.theme_apply), color = Mono.Text) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = Mono.Muted) } },
    )
}

@Composable
fun ThemeEditor() {
    key(Appearance.customRevision) { EditorBody() }
}

@Composable
private fun EditorBody() {
    val mono = LocalMono.current
    val spec = Appearance.custom ?: return
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CommitField(spec.name, stringResource(R.string.theme_name)) { v -> if (v.isNotBlank()) edit { it.copy(name = v) } }
            CommitField(spec.author, stringResource(R.string.theme_author)) { v -> edit { it.copy(author = v) } }
        }
        ChoiceRow(
            stringResource(R.string.theme_scheme),
            listOf("dark" to stringResource(R.string.theme_scheme_dark), "light" to stringResource(R.string.theme_scheme_light)),
            spec.scheme,
        ) { v -> edit { it.copy(scheme = v) } }

        SubHeading(stringResource(R.string.theme_colors))
        val c = spec.colors
        ColorRow(stringResource(R.string.theme_color_background), c.background) { v -> editColors { it.copy(background = v) } }
        ColorRow(stringResource(R.string.theme_color_surface), c.surface) { v -> editColors { it.copy(surface = v) } }
        ColorRow(stringResource(R.string.theme_color_surface2), c.surface2) { v -> editColors { it.copy(surface2 = v) } }
        ColorRow(stringResource(R.string.theme_color_surface3), c.surface3) { v -> editColors { it.copy(surface3 = v) } }
        ColorRow(stringResource(R.string.theme_color_border), c.border) { v -> editColors { it.copy(border = v) } }
        ColorRow(stringResource(R.string.theme_color_text), c.text) { v -> editColors { it.copy(text = v) } }
        ColorRow(stringResource(R.string.theme_color_muted), c.muted) { v -> editColors { it.copy(muted = v) } }
        ColorRow(stringResource(R.string.theme_color_accent), c.accent) { v -> editColors { it.copy(accent = v) } }
        ColorRow(stringResource(R.string.theme_color_on_accent), c.onAccent) { v -> editColors { it.copy(onAccent = v) } }
        ColorRow(stringResource(R.string.theme_color_danger), c.danger) { v -> editColors { it.copy(danger = v) } }

        SubHeading(stringResource(R.string.theme_fonts))
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FontField(spec.fonts.body, stringResource(R.string.theme_font_body)) { v -> edit { it.copy(fonts = it.fonts.copy(body = v)) } }
            FontField(spec.fonts.display, stringResource(R.string.theme_font_display)) { v -> edit { it.copy(fonts = it.fonts.copy(display = v)) } }
            Text(stringResource(R.string.theme_font_hint), style = MaterialTheme.typography.bodySmall, color = Mono.Muted)
        }

        SubHeading(stringResource(R.string.theme_scale))
        ScaleSlider(stringResource(R.string.theme_scale_text), spec.scale.text, 0.8f..1.4f, 0.05f) { v -> edit { it.copy(scale = it.scale.copy(text = v)) } }
        ScaleSlider(stringResource(R.string.theme_scale_radius), spec.scale.radius, 0f..2.5f, 0.1f) { v -> edit { it.copy(scale = it.scale.copy(radius = v)) } }
        ScaleSlider(stringResource(R.string.theme_scale_density), spec.scale.density, 0.7f..1.4f, 0.05f) { v -> edit { it.copy(scale = it.scale.copy(density = v)) } }
        ScaleSlider(stringResource(R.string.theme_scale_weight), spec.scale.weight, 0.8f..1.3f, 0.05f) { v -> edit { it.copy(scale = it.scale.copy(weight = v)) } }
        ScaleSlider(stringResource(R.string.theme_glow), spec.effects.glow, 0f..1f, 0.05f) { v -> edit { it.copy(effects = it.effects.copy(glow = v)) } }

        SubHeading(stringResource(R.string.theme_layout))
        ChoiceRow(
            stringResource(R.string.theme_covers),
            listOf(
                "rounded" to stringResource(R.string.theme_covers_rounded),
                "square" to stringResource(R.string.theme_covers_square),
                "circle" to stringResource(R.string.theme_covers_circle),
            ),
            spec.layout.covers,
        ) { v -> edit { it.copy(layout = it.layout.copy(covers = v)) } }
        ChoiceRow(
            stringResource(R.string.theme_cards),
            listOf(
                "small" to stringResource(R.string.theme_cards_small),
                "medium" to stringResource(R.string.theme_cards_medium),
                "large" to stringResource(R.string.theme_cards_large),
            ),
            spec.layout.cards,
        ) { v -> edit { it.copy(layout = it.layout.copy(cards = v)) } }
        ChoiceRow(
            stringResource(R.string.theme_player),
            listOf(
                "floating" to stringResource(R.string.theme_player_floating),
                "docked" to stringResource(R.string.theme_player_docked),
                "minimal" to stringResource(R.string.theme_player_minimal),
            ),
            spec.layout.player,
        ) { v -> edit { it.copy(layout = it.layout.copy(player = v)) } }
        ChoiceRow(
            stringResource(R.string.theme_headings),
            listOf(
                "normal" to stringResource(R.string.theme_headings_normal),
                "upper" to stringResource(R.string.theme_headings_upper),
                "lower" to stringResource(R.string.theme_headings_lower),
            ),
            spec.layout.headings,
        ) { v -> edit { it.copy(layout = it.layout.copy(headings = v)) } }

        SubHeading(stringResource(R.string.theme_effects))
        SwitchRow(stringResource(R.string.theme_blur), spec.effects.blur) { v -> edit { it.copy(effects = it.effects.copy(blur = v)) } }
        SwitchRow(stringResource(R.string.theme_shadows), spec.effects.shadows) { v -> edit { it.copy(effects = it.effects.copy(shadows = v)) } }
        SwitchRow(stringResource(R.string.theme_borders), spec.effects.borders) { v -> edit { it.copy(effects = it.effects.copy(borders = v)) } }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PillButton(stringResource(R.string.theme_save), filled = true) {
                Appearance.custom?.let {
                    Appearance.saveTheme(it)
                    mono.toast(mono.str(R.string.theme_saved, it.name))
                }
            }
            PillButton(stringResource(R.string.action_reset)) { Appearance.applyCustom(themeDefault()) }
        }
    }
}

private fun editColors(f: (ThemeColors) -> ThemeColors) = edit { it.copy(colors = f(it.colors)) }

@Composable
private fun SubHeading(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = Mono.Muted,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp),
    )
}

@Composable
private fun CommitField(initial: String, label: String, onCommit: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    MonoTextField(
        value = text,
        onValueChange = {
            text = it.take(40)
            onCommit(text)
        },
        label = label,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun FontField(initial: String, label: String, onCommit: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    var dirty by remember { mutableStateOf(false) }
    LaunchedEffect(text) {
        if (!dirty) return@LaunchedEffect
        delay(900)
        onCommit(text.trim())
    }
    MonoTextField(
        value = text,
        onValueChange = {
            text = it.take(48)
            dirty = true
        },
        label = label,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ColorRow(label: String, value: String, onChange: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    var picking by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(hexColor(value)).border(1.dp, Mono.Line, CircleShape)
                .clickable { picking = true }
                .semantics { contentDescription = label },
        )
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        MonoTextField(
            value = text,
            onValueChange = {
                text = it.take(7)
                if (HEX.matches(text)) onChange("#" + text.removePrefix("#").lowercase())
            },
            label = stringResource(R.string.theme_hex),
            isError = text.isNotEmpty() && !HEX.matches(text),
            modifier = Modifier.width(132.dp),
        )
    }
    if (picking) ColorPicker(label, hexColor(value), onDismiss = { picking = false }) {
        picking = false
        onChange(it.hex())
    }
}

@Composable
private fun ColorPicker(title: String, initial: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    val start = remember { FloatArray(3).also { ColorUtils.colorToHSL(initial.toArgb(), it) } }
    var h by remember { mutableFloatStateOf(start[0]) }
    var s by remember { mutableFloatStateOf(start[1]) }
    var l by remember { mutableFloatStateOf(start[2]) }
    val color = Color(ColorUtils.HSLToColor(floatArrayOf(h, s, l)))
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Mono.Raised,
        titleContentColor = Mono.Text,
        textContentColor = Mono.Muted,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(color).border(1.dp, Mono.Line, RoundedCornerShape(10.dp)))
                Text(color.hex(), style = MaterialTheme.typography.labelLarge, color = Mono.Text, modifier = Modifier.padding(top = 4.dp))
                PickerSlider(stringResource(R.string.theme_hue), h, 0f..360f) { h = it }
                PickerSlider(stringResource(R.string.theme_saturation), s, 0f..1f) { s = it }
                PickerSlider(stringResource(R.string.theme_lightness), l, 0f..1f) { l = it }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(color) }) { Text(stringResource(R.string.action_save), color = Mono.Text) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = Mono.Muted) } },
    )
}

@Composable
private fun PickerSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Mono.Muted)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = sliderColors(),
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = Mono.Text,
    activeTrackColor = Mono.Text,
    inactiveTrackColor = Mono.Line,
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
)

@Composable
private fun ScaleSlider(label: String, value: Double, range: ClosedFloatingPointRange<Float>, by: Float, onChange: (Double) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("%.2f".format(value), style = MaterialTheme.typography.bodyMedium, color = Mono.Muted)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { v ->
                val next = (step(v, by) * 100).roundToInt() / 100.0
                if (next != value) onChange(next)
            },
            valueRange = range,
            colors = sliderColors(),
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
private fun ChoiceRow(title: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (id, label) ->
                val on = id == selected
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) Mono.Black else Mono.Text,
                    modifier = Modifier.clip(CircleShape).background(if (on) Mono.Text else Mono.Elevated)
                        .clickable { onSelect(id) }.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, colors = monoSwitchColors())
    }
}
