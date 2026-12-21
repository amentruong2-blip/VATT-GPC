package com.vatt.gpc.core.i18n

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Lưu ngôn ngữ đã chọn và tạo Context theo locale tương ứng. */
class LanguagePreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun getLanguage(): SupportedLanguage =
        SupportedLanguage.fromLocaleTag(preferences.getString(KEY_LOCALE_TAG, null))

    fun setLanguage(language: SupportedLanguage) {
        preferences.edit()
            .putString(KEY_LOCALE_TAG, language.localeTag)
            .apply()
    }

    fun applyLocale(context: Context): Context = applyLocale(context, getLanguage())

    companion object {
        private const val PREFERENCES_NAME = "vatt_language_preferences"
        private const val KEY_LOCALE_TAG = "locale_tag"

        fun applyLocale(context: Context, language: SupportedLanguage): Context {
            val locale = localeFor(language)
            val configuration = Configuration(context.resources.configuration).apply {
                setLocale(locale)
                setLayoutDirection(locale)
            }
            return context.createConfigurationContext(configuration)
        }

        fun localeFor(language: SupportedLanguage): Locale = when (language) {
            SupportedLanguage.CHINESE_SIMPLIFIED -> Locale.Builder()
                .setLanguage("zh")
                .setScript("Hans")
                .build()
            SupportedLanguage.ARABIC -> Locale.Builder()
                .setLanguage("ar")
                .build()
            else -> Locale.forLanguageTag(language.localeTag)
        }
    }
}
