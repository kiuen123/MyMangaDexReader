package com.example.mymangadexreader.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    private const val KEY_DOUBLE_PAGE_SPREAD = "double_page_spread"
    private const val KEY_BLUE_LIGHT_FILTER = "blue_light_filter"
    private const val KEY_READER_BRIGHTNESS = "reader_brightness"
    private const val KEY_AUTO_SCROLL_SPEED = "auto_scroll_speed"
    private const val KEY_AUTO_DELETE_OFFLINE = "auto_delete_offline"
    private const val KEY_SYNC_READING_MARKERS = "sync_reading_markers"
    private const val KEY_AUTO_CROP_BORDERS = "auto_crop_borders"
    private const val KEY_AUTO_DOWNLOAD_NEW = "auto_download_new"
    private const val KEY_DOWNLOAD_WIFI_ONLY = "download_wifi_only"
    private const val KEY_DOWNLOAD_CHARGING_ONLY = "download_charging_only"
    private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
    private const val KEY_HIDE_IN_RECENTS = "hide_in_recents"
    private const val KEY_AUTO_CHECK_APP_UPDATE = "auto_check_app_update"
    private const val KEY_SKIPPED_UPDATE_VERSION = "skipped_update_version"
    private const val KEY_AUTO_BACKUP_ENABLED = "auto_backup_enabled"
    private const val KEY_AUTO_BACKUP_INTERVAL_HOURS = "auto_backup_interval_hours"
    private const val KEY_AUTO_BACKUP_FOLDER_URI = "auto_backup_folder_uri"
    private const val KEY_LAST_AUTO_BACKUP_AT = "last_auto_backup_at"
    private const val KEY_LAST_AUTO_BACKUP_ERROR = "last_auto_backup_error"

    private lateinit var prefs: SharedPreferences

    private val _hideInRecentsFlow = MutableStateFlow(false)
    val hideInRecentsFlow: StateFlow<Boolean> = _hideInRecentsFlow.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _hideInRecentsFlow.value = prefs.getBoolean(KEY_HIDE_IN_RECENTS, false)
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

    var doublePageSpread: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_DOUBLE_PAGE_SPREAD, false) else false
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_DOUBLE_PAGE_SPREAD, value).apply() }

    var blueLightFilter: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_BLUE_LIGHT_FILTER, false) else false
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_BLUE_LIGHT_FILTER, value).apply() }

    var readerBrightness: Float
        get() = if (::prefs.isInitialized) prefs.getFloat(KEY_READER_BRIGHTNESS, -1f) else -1f
        set(value) { if (::prefs.isInitialized) prefs.edit().putFloat(KEY_READER_BRIGHTNESS, value).apply() }

    var autoScrollSpeed: Float
        get() = if (::prefs.isInitialized) prefs.getFloat(KEY_AUTO_SCROLL_SPEED, 1.0f) else 1.0f
        set(value) { if (::prefs.isInitialized) prefs.edit().putFloat(KEY_AUTO_SCROLL_SPEED, value).apply() }

    var autoDeleteOfflineAfterRead: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_AUTO_DELETE_OFFLINE, false) else false
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_AUTO_DELETE_OFFLINE, value).apply() }

    var syncReadingMarkers: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_SYNC_READING_MARKERS, true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_SYNC_READING_MARKERS, value).apply() }

    var autoCropBorders: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_AUTO_CROP_BORDERS, false) else false
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_AUTO_CROP_BORDERS, value).apply() }

    var autoDownloadNewChapters: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_AUTO_DOWNLOAD_NEW, false) else false
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_AUTO_DOWNLOAD_NEW, value).apply() }

    var downloadWifiOnly: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_DOWNLOAD_WIFI_ONLY, true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_DOWNLOAD_WIFI_ONLY, value).apply() }

    var downloadChargingOnly: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_DOWNLOAD_CHARGING_ONLY, false) else false
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_DOWNLOAD_CHARGING_ONLY, value).apply() }

    var appLockEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_APP_LOCK_ENABLED, false) else false
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_APP_LOCK_ENABLED, value).apply() }

    var hideInRecents: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_HIDE_IN_RECENTS, false) else false
        set(value) {
            if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_HIDE_IN_RECENTS, value).apply()
            _hideInRecentsFlow.value = value
        }

    var autoCheckAppUpdate: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_AUTO_CHECK_APP_UPDATE, true) else true
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_AUTO_CHECK_APP_UPDATE, value).apply() }

    var skippedUpdateVersion: String?
        get() = if (::prefs.isInitialized) prefs.getString(KEY_SKIPPED_UPDATE_VERSION, null) else null
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit().apply {
                    if (value.isNullOrBlank()) remove(KEY_SKIPPED_UPDATE_VERSION)
                    else putString(KEY_SKIPPED_UPDATE_VERSION, value)
                }.apply()
            }
        }

    var autoBackupEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean(KEY_AUTO_BACKUP_ENABLED, false) else false
        set(value) { if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_AUTO_BACKUP_ENABLED, value).apply() }

    var autoBackupIntervalHours: Long
        get() = if (::prefs.isInitialized) prefs.getLong(KEY_AUTO_BACKUP_INTERVAL_HOURS, 24L) else 24L
        set(value) { if (::prefs.isInitialized) prefs.edit().putLong(KEY_AUTO_BACKUP_INTERVAL_HOURS, value).apply() }

    var autoBackupFolderUri: String?
        get() = if (::prefs.isInitialized) prefs.getString(KEY_AUTO_BACKUP_FOLDER_URI, null) else null
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit().apply {
                    if (value.isNullOrBlank()) remove(KEY_AUTO_BACKUP_FOLDER_URI)
                    else putString(KEY_AUTO_BACKUP_FOLDER_URI, value)
                }.apply()
            }
        }

    var lastAutoBackupAt: Long
        get() = if (::prefs.isInitialized) prefs.getLong(KEY_LAST_AUTO_BACKUP_AT, 0L) else 0L
        set(value) { if (::prefs.isInitialized) prefs.edit().putLong(KEY_LAST_AUTO_BACKUP_AT, value).apply() }

    var lastAutoBackupError: String?
        get() = if (::prefs.isInitialized) prefs.getString(KEY_LAST_AUTO_BACKUP_ERROR, null) else null
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit().apply {
                    if (value.isNullOrBlank()) remove(KEY_LAST_AUTO_BACKUP_ERROR)
                    else putString(KEY_LAST_AUTO_BACKUP_ERROR, value)
                }.apply()
            }
        }
}
