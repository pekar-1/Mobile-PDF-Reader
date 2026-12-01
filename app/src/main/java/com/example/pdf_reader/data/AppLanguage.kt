package com.example.pdf_reader.data

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import java.util.Locale

// Every activity must call wrap() in attachBaseContext.
// shortcut: SharedPreferences instead of DataStore, move when more settings arrive.
object AppLanguage {
    // "" = system language
    const val SYSTEM = ""
    val supported = listOf("pl", "en")

    private const val KEY = "language"

    fun get(context: Context): String =
        context.getSharedPreferences(AppSettings.PREFS, Context.MODE_PRIVATE).getString(KEY, SYSTEM) ?: SYSTEM

    fun set(activity: Activity, tag: String) {
        if (tag == get(activity)) return
        activity.getSharedPreferences(AppSettings.PREFS, Context.MODE_PRIVATE).edit { putString(KEY, tag) }
        activity.recreate()
    }

    fun wrap(base: Context): Context {
        val tag = get(base)
        if (tag == SYSTEM) return base
        val config = Configuration(base.resources.configuration)
        config.setLocale(Locale.forLanguageTag(tag))
        return base.createConfigurationContext(config)
    }
}
