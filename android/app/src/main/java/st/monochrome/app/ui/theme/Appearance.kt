package st.monochrome.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import st.monochrome.app.R
import st.monochrome.core.AccentOption
import st.monochrome.core.ThemeFontsLoader
import st.monochrome.core.ThemeOption
import st.monochrome.core.ThemeSpec
import st.monochrome.core.UserFont
import st.monochrome.core.accentOptions
import st.monochrome.core.ThemePalette
import st.monochrome.core.themeDecode
import st.monochrome.core.themeEncode
import st.monochrome.core.themeOptions
import st.monochrome.core.themePalette
import st.monochrome.core.themeSpecPalette
import st.monochrome.core.themeValidate
import st.monochrome.core.userFontAdd
import st.monochrome.core.userFontRemove
import st.monochrome.core.userFonts

class MonoColors(p: ThemePalette) {
    val light = p.light
    val black = p.background.color()
    val surface = p.surface.color()
    val raised = p.raised.color()
    val elevated = p.elevated.color()
    val line = p.line.color()
    val text = p.text.color()
    val muted = p.muted.color()
    val faint = p.faint.color()
    val accent = p.accent.color()
    val onText = p.onText.color()
    val error = p.error.color()
}

fun UInt.color() = Color(0xFF000000.toInt() or toInt())

object Appearance {
    val FONT_SCALES = 0.85f..1.3f
    const val CUSTOM = "custom"
    const val DEFAULT_FONT = "Inter"
    const val MAX_SAVED = 50
    private const val MAX_FONT_BYTES = 32 * 1024 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var fontLoader: ThemeFontsLoader? = null
    private var fontJob: Job? = null
    private val weights = listOf(400 to FontWeight.Normal, 500 to FontWeight.Medium, 600 to FontWeight.SemiBold, 700 to FontWeight.Bold, 800 to FontWeight.ExtraBold)
    @OptIn(ExperimentalTextApi::class)
    private val inter = FontFamily(weights.map { (w, weight) -> Font(R.font.inter, weight, variationSettings = FontVariation.Settings(FontVariation.weight(w))) })
    private val families = hashMapOf(DEFAULT_FONT to inter)

    private var prefs: SharedPreferences? = null
    val themes: List<ThemeOption> by lazy { themeOptions() }
    val accents: List<AccentOption> by lazy { accentOptions() }

    var theme by mutableStateOf("monochrome")
        private set
    var accent by mutableStateOf("")
        private set
    var dynamicColors by mutableStateOf(true)
        private set
    var fontScale by mutableFloatStateOf(1f)
        private set
    var squareCover by mutableStateOf(false)
        private set
    var liquidGlass by mutableStateOf(true)
        private set
    var systemDark by mutableStateOf(true)
        private set
    var colors by mutableStateOf(MonoColors(themePalette("monochrome", true, "")))
        private set
    var custom by mutableStateOf<ThemeSpec?>(null)
        private set
    var customRevision by mutableStateOf(0)
        private set
    var saved by mutableStateOf<List<ThemeSpec>>(emptyList())
        private set
    var bodyFont by mutableStateOf<FontFamily?>(inter)
        private set
    var displayFont by mutableStateOf<FontFamily?>(inter)
        private set
    var fonts by mutableStateOf<List<UserFont>>(emptyList())
        private set
    var font by mutableStateOf("")
        private set
    private var fontDir = ""
    private var ownFont: FontFamily? = null

    val spec: ThemeSpec? get() = if (theme == CUSTOM) custom else null
    val dynamicActive: Boolean get() = dynamicColors && theme != CUSTOM

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        prefs = p
        theme = p.getString("theme", "monochrome") ?: "monochrome"
        accent = p.getString("accent", "") ?: ""
        dynamicColors = p.getBoolean("dynamic_colors", true)
        fontScale = p.getFloat("font_scale", 1f).coerceIn(FONT_SCALES)
        squareCover = p.getBoolean("square_cover", false)
        liquidGlass = p.getBoolean("liquid_glass", true)
        custom = p.getString("custom_theme", null)?.let { runCatching { themeDecode(it) }.getOrNull() }
        saved = p.getString("saved_themes", null).orEmpty().lines().filter { it.isNotBlank() }
            .mapNotNull { runCatching { themeDecode(it) }.getOrNull() }.take(MAX_SAVED)
        if (theme == CUSTOM && custom == null) theme = "monochrome"
        fontDir = File(context.filesDir, "user-fonts").path
        fonts = userFonts(fontDir)
        font = p.getString("user_font", "") ?: ""
        ownFont = ownFamily(font)
        resolve()
    }

    fun attachFonts(loader: ThemeFontsLoader) {
        fontLoader = loader
        loadFonts()
    }

    fun applyCustom(input: ThemeSpec) {
        val next = themeValidate(input)
        custom = next
        customRevision++
        theme = CUSTOM
        prefs?.edit()?.putString("custom_theme", themeEncode(next))?.putString("theme", CUSTOM)?.apply()
        resolve()
    }

    fun editCustom(input: ThemeSpec) {
        val next = themeValidate(input)
        if (next == custom && theme == CUSTOM) return
        custom = next
        theme = CUSTOM
        prefs?.edit()?.putString("custom_theme", themeEncode(next))?.putString("theme", CUSTOM)?.apply()
        resolve()
    }

    fun saveTheme(input: ThemeSpec) {
        val next = themeValidate(input)
        saved = (listOf(next) + saved.filter { it.name != next.name }).take(MAX_SAVED)
        persistSaved()
    }

    fun deleteTheme(input: ThemeSpec) {
        saved = saved.filter { it.name != input.name }
        persistSaved()
    }

    private fun persistSaved() {
        prefs?.edit()?.putString("saved_themes", saved.joinToString("\n") { themeEncode(it) })?.apply()
    }

    fun updateFont(name: String) {
        font = name
        ownFont = ownFamily(name)
        prefs?.edit()?.putString("user_font", name)?.apply()
        loadFonts()
    }

    suspend fun addFonts(context: Context, uris: List<Uri>): Boolean {
        val dir = fontDir
        val added = withContext(Dispatchers.IO) {
            uris.map { uri ->
                runCatching {
                    val data = context.contentResolver.openInputStream(uri)!!.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            require(out.size() <= MAX_FONT_BYTES)
                        }
                        out.toByteArray()
                    }
                    val check = File.createTempFile("font", ".ttf", context.cacheDir)
                    try {
                        check.writeBytes(data)
                        require(usable(check.path))
                    } finally {
                        check.delete()
                    }
                    userFontAdd(dir, data)
                }.getOrNull()
            }
        }
        fonts = withContext(Dispatchers.IO) { userFonts(dir) }
        added.lastOrNull { it != null }?.let(::updateFont)
        return added.all { it != null }
    }

    fun removeFont(name: String) {
        if (name == font) updateFont("")
        userFontRemove(fontDir, name)
        fonts = userFonts(fontDir)
    }

    private fun usable(path: String) = runCatching { Typeface.Builder(path).build() != null }.getOrDefault(false)

    @OptIn(ExperimentalTextApi::class)
    fun ownFamily(name: String): FontFamily? {
        val faces = fonts.firstOrNull { it.name == name }?.faces.orEmpty().filter { usable(it.path) }
        if (faces.isEmpty()) return null
        return runCatching {
            FontFamily(
                faces.flatMap { face ->
                    val file = File(face.path)
                    if (face.variable) {
                        weights.map { (w, weight) -> Font(file, weight, variationSettings = FontVariation.Settings(FontVariation.weight(w))) }
                    } else {
                        listOf(Font(file, FontWeight(face.weight.toInt().coerceIn(1, 1000))))
                    }
                },
            )
        }.getOrNull()
    }

    private fun loadFonts() {
        val s = spec
        val loader = fontLoader
        fontJob?.cancel()
        ownFont?.let {
            bodyFont = it
            displayFont = it
            return
        }
        val body = s?.fonts?.body.orEmpty().ifBlank { DEFAULT_FONT }
        val display = s?.fonts?.display.orEmpty().ifBlank { body }
        bodyFont = families[body]
        displayFont = families[display]
        if (loader == null || (bodyFont != null && displayFont != null)) return
        fontJob = scope.launch {
            val b = family(loader, body)
            bodyFont = b
            displayFont = if (display == body) b else family(loader, display)
        }
    }

    private suspend fun family(loader: ThemeFontsLoader, name: String): FontFamily? {
        if (name.isBlank()) return null
        families[name]?.let { return it }
        val fonts = weights.mapNotNull { (w, weight) ->
            val path = runCatching { loader.fontFile(name, w.toUInt()) }.getOrNull() ?: return@mapNotNull null
            withContext(Dispatchers.IO) { runCatching { Font(File(path), weight) }.getOrNull() }
        }
        if (fonts.isEmpty()) return null
        val f = runCatching { FontFamily(fonts) }.getOrNull() ?: return null
        families[name] = f
        return f
    }

    fun updateTheme(id: String) {
        theme = id
        prefs?.edit()?.putString("theme", id)?.apply()
        resolve()
    }

    fun updateAccent(value: String) {
        accent = value
        prefs?.edit()?.putString("accent", value)?.apply()
        if (value.isNotEmpty()) updateDynamicColors(false)
        resolve()
    }

    fun themeAccent() = spec?.let { themeSpecPalette(it).accent.color() } ?: themePalette(theme, systemDark, "").accent.color()

    fun updateDynamicColors(on: Boolean) {
        dynamicColors = on
        prefs?.edit()?.putBoolean("dynamic_colors", on)?.apply()
    }

    fun updateFontScale(scale: Float) {
        fontScale = scale.coerceIn(FONT_SCALES)
        prefs?.edit()?.putFloat("font_scale", fontScale)?.apply()
    }

    fun updateSquareCover(on: Boolean) {
        squareCover = on
        prefs?.edit()?.putBoolean("square_cover", on)?.apply()
    }

    fun updateLiquidGlass(on: Boolean) {
        liquidGlass = on
        prefs?.edit()?.putBoolean("liquid_glass", on)?.apply()
    }

    fun updateSystemDark(dark: Boolean) {
        if (dark == systemDark) return
        systemDark = dark
        if (theme == "system") resolve()
    }

    private fun resolve() {
        val s = spec
        colors = MonoColors(if (s != null) themeSpecPalette(s) else themePalette(theme, systemDark, accent))
        loadFonts()
    }
}
