package com.example.data

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

enum class AppLanguage(val tag: String) {
    SPANISH("es"),
    ENGLISH("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            return entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: SPANISH
        }
    }
}

object AppPreferences {

    private const val PREFS_NAME = "blueclean_app_prefs"
    private const val KEY_BLACK_THEME = "black_theme_enabled"
    private const val KEY_LANGUAGE_TAG = "app_language_tag"

    fun isBlackThemeEnabled(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_BLACK_THEME, false)
    }

    fun setBlackThemeEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BLACK_THEME, enabled)
            .apply()
    }

    fun getAppLanguage(context: Context): AppLanguage {
        val tag = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE_TAG, AppLanguage.SPANISH.tag)
        return AppLanguage.fromTag(tag)
    }

    fun setAppLanguage(context: Context, language: AppLanguage) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE_TAG, language.tag)
            .commit()
    }

    fun wrapContextWithLocale(base: Context): Context {
        val prefs = base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lang = AppLanguage.fromTag(prefs.getString(KEY_LANGUAGE_TAG, AppLanguage.SPANISH.tag))
        val locale = Locale.forLanguageTag(lang.tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }
}
