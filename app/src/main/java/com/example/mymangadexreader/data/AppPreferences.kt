package com.example.mymangadexreader.data

import android.content.Context
import android.content.SharedPreferences

enum class AppThemeMode { SYSTEM, LIGHT, DARK, AMOLED }

object AppPreferences {
    private const val PREFS_NAME = "app_prefs"
    private const val KEY_READING_MODE = "reading_mode"
    private const val KEY_DATA_SAVER = "data_saver"
    private const val KEY_READING_DIRECTION = "reading_direction"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_VOLUME_KEY_NAV = "volume_key_nav"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_LANGUAGE_CODE = "language_code"
    private const val KEY_CONTENT_RATINGS = "content_ratings"
    private const val KEY_BG_UPDATES_ENABLED = "bg_updates_enabled"
    private const val KEY_BG_UPDATE_INTERVAL_HOURS = "bg_update_interval_hours"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    var readingMode: String
        get() = if (::prefs.isInitialized) prefs.getString(KEY_READING_MODE, "SCROLL") ?: "SCROLL" else "SCROLL"
        set(value) { if (::prefs.isInitialized) prefs.edit().putString(KEY_READING_MODE, value).apply() }

    var dataSaver: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_DATA_SAVER, false) else false
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_DATA_SAVER, value).apply() }

    var readingDirection: String
        get() = if (::prefs.isInitialized) prefs.getString(KEY_READING_DIRECTION, "LTR") ?: "LTR" else "LTR"
        set(value) { if (::prefs.isInitialized) prefs.edit().putString(KEY_READING_DIRECTION, value).apply() }

    var keepScreenOn: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_KEEP_SCREEN_ON, false) else false
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply() }

    var volumeKeyNavigation: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_VOLUME_KEY_NAV, true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_VOLUME_KEY_NAV, value).apply() }

    var themeMode: String
        get() = if (::prefs.isInitialized) prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name else AppThemeMode.SYSTEM.name
        set(value) { if (::prefs.isInitialized) prefs.edit().putString(KEY_THEME_MODE, value).apply() }

    var languageCode: String
        get() = if (::prefs.isInitialized) prefs.getString(KEY_LANGUAGE_CODE, "vi") ?: "vi" else "vi"
        set(value) { if (::prefs.isInitialized) prefs.edit().putString(KEY_LANGUAGE_CODE, value).apply() }

    var contentRatings: Set<String>
        get() = if (::prefs.isInitialized) {
            prefs.getStringSet(KEY_CONTENT_RATINGS, setOf("safe", "suggestive", "erotica"))
                ?: setOf("safe", "suggestive", "erotica")
        } else {
            setOf("safe", "suggestive", "erotica")
        }
        set(value) {
            if (::prefs.isInitialized) {
                val safeSet = if (value.isEmpty()) setOf("safe") else value
                prefs.edit().putStringSet(KEY_CONTENT_RATINGS, safeSet).apply()
            }
        }

    var backgroundUpdatesEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_BG_UPDATES_ENABLED, true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_BG_UPDATES_ENABLED, value).apply() }

    var backgroundUpdateIntervalHours: Long
        get() = if (::prefs.isInitialized) prefs.getLong(KEY_BG_UPDATE_INTERVAL_HOURS, 6L) else 6L
        set(value) { if (::prefs.isInitialized) prefs.edit().putLong(KEY_BG_UPDATE_INTERVAL_HOURS, value).apply() }
}
