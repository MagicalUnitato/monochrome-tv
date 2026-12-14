package st.monochrome.app.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources

sealed interface UiText {
    data class Raw(val text: String) : UiText
    class Res(@StringRes val id: Int, vararg val args: Any) : UiText
    class Plural(@PluralsRes val id: Int, val count: Int, vararg val args: Any) : UiText

    fun resolve(res: Resources): String = when (this) {
        is Raw -> text
        is Res -> res.getString(id, *args.map { if (it is UiText) it.resolve(res) else it }.toTypedArray())
        is Plural -> res.getQuantityString(id, count, *args.map { if (it is UiText) it.resolve(res) else it }.toTypedArray())
    }

    fun resolve(context: Context): String = resolve(context.resources)
}

@Composable
fun UiText.asString(): String = resolve(LocalResources.current)

fun Context.localized(): Context {
    if (Build.VERSION.SDK_INT >= 33) return this
    val locales = AppCompatDelegate.getApplicationLocales()
    if (locales.isEmpty) return this
    val config = Configuration(resources.configuration)
    config.setLocales(LocaleList.forLanguageTags(locales.toLanguageTags()))
    return createConfigurationContext(config)
}
