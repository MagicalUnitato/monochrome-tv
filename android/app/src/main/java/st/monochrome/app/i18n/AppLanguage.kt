package st.monochrome.app.i18n

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

object AppLanguage {
    val tags = listOf(
        "en", "es", "pt", "fr", "de", "it", "nl", "pl", "ro", "lv", "tr", "ru", "uk",
        "ar", "he", "hi", "id", "vi", "ja", "ko", "zh-Hans", "zh-Hant",
    )

    val nativeNames = mapOf(
        "en" to "English",
        "es" to "Español",
        "pt" to "Português",
        "fr" to "Français",
        "de" to "Deutsch",
        "it" to "Italiano",
        "nl" to "Nederlands",
        "pl" to "Polski",
        "ro" to "Română",
        "lv" to "Latviešu",
        "tr" to "Türkçe",
        "ru" to "Русский",
        "uk" to "Українська",
        "ar" to "العربية",
        "he" to "עברית",
        "hi" to "हिन्दी",
        "id" to "Bahasa Indonesia",
        "vi" to "Tiếng Việt",
        "ja" to "日本語",
        "ko" to "한국어",
        "zh-Hans" to "简体中文",
        "zh-Hant" to "繁體中文",
    )

    fun current(): String? {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return null
        val l = locales[0] ?: return null
        val lang = when (l.language) {
            "iw" -> "he"
            "in" -> "id"
            else -> l.language
        }
        if (lang == "zh") {
            val traditional = l.script == "Hant" || (l.script.isEmpty() && l.country in setOf("TW", "HK", "MO"))
            return if (traditional) "zh-Hant" else "zh-Hans"
        }
        return lang.takeIf { it in nativeNames }
    }

    fun set(tag: String?) {
        AppCompatDelegate.setApplicationLocales(
            if (tag == null) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
        )
    }
}
