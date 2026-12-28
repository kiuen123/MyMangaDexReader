package com.example.mymangadexreader.data.secret

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NhentaiAuthHeaderScheme(val headerName: String, val prefix: String) {
    KEY("Authorization", "Key "),
    BEARER("Authorization", "Bearer "),
    X_API_KEY("X-API-Key", "")
}

enum class NhentaiLanguageFilter(val queryToken: String?, val displayName: String) {
    ALL(null, "Tất cả"),
    ENGLISH("language:english", "English"),
    JAPANESE("language:japanese", "Japanese"),
    CHINESE("language:chinese", "Chinese"),
    VIETNAMESE("language:vietnamese", "Tiếng Việt"),
    TRANSLATED("language:translated", "Đã dịch (Translated)")
}

sealed interface PasswordVerifyResult {
    data object Success : PasswordVerifyResult
    data class WrongPassword(val attemptsRemaining: Int) : PasswordVerifyResult
    data class LockedOut(val remainingSeconds: Int) : PasswordVerifyResult
    data object NotConfigured : PasswordVerifyResult
}

data class SavedSecretFilters(
    val sortOption: NhentaiSortOption = NhentaiSortOption.NEWEST,
    val languageFilter: NhentaiLanguageFilter = NhentaiLanguageFilter.ALL,
    val includedTags: Set<String> = emptySet(),
    val excludedTags: Set<String> = emptySet(),
    val includedArtists: Set<String> = emptySet(),
    val excludedArtists: Set<String> = emptySet()
)

private data class SavedSecretFiltersJson(
    val sortOption: String? = null,
    val languageFilter: String? = null,
    val includedTags: List<String> = emptyList(),
    val excludedTags: List<String> = emptyList(),
    val includedArtists: List<String> = emptyList(),
    val excludedArtists: List<String> = emptyList()
)

/**
 * Isolated EncryptedSharedPreferences storage for Secret Mode credentials, tokens,
 * Cloudflare clearance cookies, search history, and reader preferences.
 */
object SecretAuthManager {
    private const val ENCRYPTED_PREFS_NAME = "secret_vault_prefs_encrypted"

    private const val KEY_PWD_SALT = "pwd_salt"
    private const val KEY_PWD_HASH = "pwd_hash"
    private const val KEY_FAILED_ATTEMPTS = "pwd_failed_attempts"
    private const val KEY_LOCKOUT_UNTIL_MS = "pwd_lockout_until_ms"
    private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
    private const val KEY_AUTO_LOCK_BG = "auto_lock_bg"
    private const val KEY_DEFAULT_LANGUAGE = "nhentai_default_language"
    private const val KEY_SAVED_FILTERS = "secret_saved_filters"

    private const val KEY_NH_ACCESS_TOKEN = "nh_access_token"
    private const val KEY_NH_REFRESH_TOKEN = "nh_refresh_token"
    private const val KEY_NH_HEADER_SCHEME = "nh_header_scheme"
    private const val KEY_NH_USERNAME = "nh_username"
    private const val KEY_CF_CLEARANCE = "cf_clearance"
    private const val KEY_CF_USER_AGENT = "cf_user_agent"

    private const val KEY_SEARCH_HISTORY = "secret_search_history_json"

    // Isolated reader preferences for Secret Mode
    private const val KEY_READER_MODE = "secret_reader_mode"
    private const val KEY_READER_DIR = "secret_reader_dir"
    private const val KEY_READER_DOUBLE_PAGE = "secret_reader_double_page"
    private const val KEY_READER_AUTO_CROP = "secret_reader_auto_crop"
    private const val KEY_READER_BLUE_LIGHT = "secret_reader_blue_light"
    private const val KEY_READER_BRIGHTNESS = "secret_reader_brightness"
    private const val KEY_READER_KEEP_SCREEN_ON = "secret_reader_keep_screen_on"
    private const val KEY_READER_VOLUME_NAV = "secret_reader_volume_nav"
    private const val KEY_READER_AUTO_SCROLL_SPEED = "secret_reader_auto_scroll_speed"
    private const val KEY_ALLOW_SAVE_TO_GALLERY = "secret_allow_save_to_gallery"
    private const val KEY_BLUR_BLACKLISTED = "secret_blur_blacklisted"
    private const val KEY_AMOLED_THEME = "secret_amoled_theme"

    private const val MAX_FAILED_ATTEMPTS = 5
    private const val LOCKOUT_DURATION_MS = 30_000L
    private const val MAX_SEARCH_HISTORY = 20

    private val PASSWORD_LOCK_KEYS =
        setOf(KEY_PWD_SALT, KEY_PWD_HASH, KEY_FAILED_ATTEMPTS, KEY_LOCKOUT_UNTIL_MS)

    private val gson = Gson()
    private var prefs: SharedPreferences? = null

    /** False when the device cannot open the encrypted store: Secret Mode data then lives in RAM only. */
    var isSecureStorageAvailable: Boolean = false
        private set

    private val _isNhentaiLoggedInFlow = MutableStateFlow(false)
    val isNhentaiLoggedInFlow: StateFlow<Boolean> = _isNhentaiLoggedInFlow.asStateFlow()

    private val _searchHistoryFlow = MutableStateFlow<List<String>>(emptyList())
    val searchHistoryFlow: StateFlow<List<String>> = _searchHistoryFlow.asStateFlow()

    private val _defaultLanguageFlow = MutableStateFlow(NhentaiLanguageFilter.ALL)
    val defaultLanguageFlow: StateFlow<NhentaiLanguageFilter> = _defaultLanguageFlow.asStateFlow()

    private val _blurBlacklistedFlow = MutableStateFlow(true)
    val blurBlacklistedFlow: StateFlow<Boolean> = _blurBlacklistedFlow.asStateFlow()

    private val _secretAmoledThemeFlow = MutableStateFlow(false)
    val secretAmoledThemeFlow: StateFlow<Boolean> = _secretAmoledThemeFlow.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val encrypted = createEncryptedPrefs(context)
        isSecureStorageAvailable = encrypted != null
        prefs = openVault(
            encrypted = encrypted,
            legacyPlaintext = context.getSharedPreferences(
                "${ENCRYPTED_PREFS_NAME}_fallback",
                Context.MODE_PRIVATE
            )
        )
        _isNhentaiLoggedInFlow.value = !getNhentaiToken().isNullOrBlank()
        _searchHistoryFlow.value = loadSearchHistory()
        _defaultLanguageFlow.value = defaultLanguage
        _blurBlacklistedFlow.value = blurBlacklistedInsteadOfHide
        _secretAmoledThemeFlow.value = secretAmoledTheme
    }

    /**
     * Never returns [legacyPlaintext], which older versions wrote to when encryption was unavailable.
     * Its data moves into [encrypted]. Without encryption it is read into RAM: login tokens are removed from
     * disk, the rest stays so it can still be moved once encryption works again, and only the salted password
     * hash and lockout state keep being saved, so that restarting the app does not remove the lock.
     */
    internal fun openVault(
        encrypted: SharedPreferences?,
        legacyPlaintext: SharedPreferences
    ): SharedPreferences {
        val vault = encrypted ?: InMemorySharedPreferences(legacyPlaintext, PASSWORD_LOCK_KEYS)
        val legacy = legacyPlaintext.all
        if (legacy.isEmpty()) return vault

        val editor = vault.edit()
        legacy.filterKeys { !vault.contains(it) }.forEach { (key, value) -> editor.putAny(key, value) }
        val copied = editor.commit()
        if (encrypted == null) {
            legacyPlaintext.edit()
                .remove(KEY_NH_ACCESS_TOKEN)
                .remove(KEY_NH_REFRESH_TOKEN)
                .remove(KEY_CF_CLEARANCE)
                .commit()
        } else if (copied) {
            legacyPlaintext.edit().clear().commit()
        }
        return vault
    }

    internal fun getSharedPrefs(): SharedPreferences? = prefs

    internal val isVaultPersistent: Boolean
        get() = prefs != null && prefs !is InMemorySharedPreferences

    private fun createEncryptedPrefs(context: Context): SharedPreferences? {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                ENCRYPTED_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun isPasswordConfigured(): Boolean {
        val p = prefs ?: return false
        return !p.getString(KEY_PWD_SALT, null).isNullOrBlank() &&
            !p.getString(KEY_PWD_HASH, null).isNullOrBlank()
    }

    fun setPassword(password: String) {
        val (salt, hash) = SecretPasswordHasher.hashPassword(password)
        prefs?.edit()
            ?.putString(KEY_PWD_SALT, salt)
            ?.putString(KEY_PWD_HASH, hash)
            ?.putInt(KEY_FAILED_ATTEMPTS, 0)
            ?.putLong(KEY_LOCKOUT_UNTIL_MS, 0L)
            ?.apply()
    }

    fun verifyPassword(password: String, nowMs: Long = System.currentTimeMillis()): PasswordVerifyResult {
        val p = prefs ?: return PasswordVerifyResult.NotConfigured
        val salt = p.getString(KEY_PWD_SALT, null)
        val hash = p.getString(KEY_PWD_HASH, null)
        if (salt.isNullOrBlank() || hash.isNullOrBlank()) {
            return PasswordVerifyResult.NotConfigured
        }

        val lockoutUntil = p.getLong(KEY_LOCKOUT_UNTIL_MS, 0L)
        if (nowMs < lockoutUntil) {
            val secs = (((lockoutUntil - nowMs) + 999L) / 1000L).toInt().coerceAtLeast(1)
            return PasswordVerifyResult.LockedOut(secs)
        }

        return if (SecretPasswordHasher.verifyPassword(password, salt, hash)) {
            p.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL_MS, 0L)
                .apply()
            PasswordVerifyResult.Success
        } else {
            val nextAttempts = p.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            if (nextAttempts >= MAX_FAILED_ATTEMPTS) {
                p.edit()
                    .putInt(KEY_FAILED_ATTEMPTS, 0)
                    .putLong(KEY_LOCKOUT_UNTIL_MS, nowMs + LOCKOUT_DURATION_MS)
                    .apply()
                PasswordVerifyResult.LockedOut((LOCKOUT_DURATION_MS / 1000L).toInt())
            } else {
                p.edit().putInt(KEY_FAILED_ATTEMPTS, nextAttempts).apply()
                PasswordVerifyResult.WrongPassword(MAX_FAILED_ATTEMPTS - nextAttempts)
            }
        }
    }

    var biometricEnabled: Boolean
        get() = prefs?.getBoolean(KEY_BIOMETRIC_ENABLED, true) ?: true
        set(value) { prefs?.edit()?.putBoolean(KEY_BIOMETRIC_ENABLED, value)?.apply() }

    var autoLockOnBackground: Boolean
        get() = prefs?.getBoolean(KEY_AUTO_LOCK_BG, false) ?: false
        set(value) { prefs?.edit()?.putBoolean(KEY_AUTO_LOCK_BG, value)?.apply() }

    var defaultLanguage: NhentaiLanguageFilter
        get() {
            val name = prefs?.getString(KEY_DEFAULT_LANGUAGE, NhentaiLanguageFilter.ALL.name)
                ?: NhentaiLanguageFilter.ALL.name
            return NhentaiLanguageFilter.entries.firstOrNull { it.name == name }
                ?: NhentaiLanguageFilter.ALL
        }
        set(value) {
            prefs?.edit()?.putString(KEY_DEFAULT_LANGUAGE, value.name)?.apply()
            _defaultLanguageFlow.value = value
        }

    // ───── nHentai Auth Token & Cloudflare ─────

    fun sanitizeTokenInput(raw: String): String {
        val trimmed = raw.trim()
        val withoutPrefix = when {
            trimmed.startsWith("Bearer ", ignoreCase = true) -> trimmed.substring(7)
            trimmed.startsWith("Key ", ignoreCase = true) -> trimmed.substring(4)
            else -> trimmed
        }
        return withoutPrefix.replace(Regex("[\\s\\p{Cntrl}]"), "")
    }

    fun getNhentaiToken(): String? = prefs?.getString(KEY_NH_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun getNhentaiRefreshToken(): String? = prefs?.getString(KEY_NH_REFRESH_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun getAuthHeaderScheme(): NhentaiAuthHeaderScheme {
        val raw = prefs?.getString(KEY_NH_HEADER_SCHEME, null)
        return NhentaiAuthHeaderScheme.entries.firstOrNull { it.name == raw }
            ?: NhentaiAuthHeaderScheme.KEY
    }

    fun setAuthHeaderScheme(scheme: NhentaiAuthHeaderScheme) {
        prefs?.edit()?.putString(KEY_NH_HEADER_SCHEME, scheme.name)?.apply()
    }

    fun isStaticApiKey(token: String? = getNhentaiToken()): Boolean =
        token?.startsWith("nhk_") == true

    fun saveNhentaiAuth(
        accessToken: String,
        refreshToken: String? = null,
        scheme: NhentaiAuthHeaderScheme? = null,
        username: String? = null
    ) {
        val cleanToken = sanitizeTokenInput(accessToken)
        val cleanRefresh = refreshToken?.trim()?.takeIf { it.isNotBlank() }
        prefs?.edit()?.apply {
            putString(KEY_NH_ACCESS_TOKEN, cleanToken)
            if (cleanRefresh != null) putString(KEY_NH_REFRESH_TOKEN, cleanRefresh) else remove(KEY_NH_REFRESH_TOKEN)
            if (scheme != null) putString(KEY_NH_HEADER_SCHEME, scheme.name)
            if (!username.isNullOrBlank()) putString(KEY_NH_USERNAME, username)
        }?.apply()
        _isNhentaiLoggedInFlow.value = cleanToken.isNotBlank()
    }

    fun updateCachedUsername(username: String?) {
        prefs?.edit()?.apply {
            if (username.isNullOrBlank()) remove(KEY_NH_USERNAME) else putString(KEY_NH_USERNAME, username)
        }?.apply()
    }

    fun getCachedUsername(): String? = prefs?.getString(KEY_NH_USERNAME, null)?.takeIf { it.isNotBlank() }

    fun clearNhentaiAuth() {
        prefs?.edit()
            ?.remove(KEY_NH_ACCESS_TOKEN)
            ?.remove(KEY_NH_REFRESH_TOKEN)
            ?.remove(KEY_NH_HEADER_SCHEME)
            ?.remove(KEY_NH_USERNAME)
            ?.apply()
        _isNhentaiLoggedInFlow.value = false
    }

    fun saveCloudflareSession(cfClearance: String?, userAgent: String?) {
        prefs?.edit()?.apply {
            if (!cfClearance.isNullOrBlank()) putString(KEY_CF_CLEARANCE, cfClearance.trim())
            if (!userAgent.isNullOrBlank()) putString(KEY_CF_USER_AGENT, userAgent.trim())
        }?.apply()
    }

    fun getCfClearance(): String? = prefs?.getString(KEY_CF_CLEARANCE, null)?.takeIf { it.isNotBlank() }

    fun getUserAgent(): String =
        prefs?.getString(KEY_CF_USER_AGENT, null)?.takeIf { it.isNotBlank() }
            ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    fun clearCloudflareSession() {
        prefs?.edit()?.remove(KEY_CF_CLEARANCE)?.remove(KEY_CF_USER_AGENT)?.apply()
    }

    // ───── Secret Search History ─────

    private fun loadSearchHistory(): List<String> {
        val raw = prefs?.getString(KEY_SEARCH_HISTORY, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson<List<String>>(raw, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        val next = (listOf(clean) + _searchHistoryFlow.value.filterNot { it.equals(clean, ignoreCase = true) })
            .take(MAX_SEARCH_HISTORY)
        _searchHistoryFlow.value = next
        prefs?.edit()?.putString(KEY_SEARCH_HISTORY, gson.toJson(next))?.apply()
    }

    fun removeSearchHistory(query: String) {
        val next = _searchHistoryFlow.value.filterNot { it == query }
        _searchHistoryFlow.value = next
        prefs?.edit()?.putString(KEY_SEARCH_HISTORY, gson.toJson(next))?.apply()
    }

    fun clearSearchHistory() {
        _searchHistoryFlow.value = emptyList()
        prefs?.edit()?.remove(KEY_SEARCH_HISTORY)?.apply()
    }

    // ───── Saved Secret Filters ─────

    fun saveFilters(filters: SavedSecretFilters) {
        val payload = SavedSecretFiltersJson(
            sortOption = filters.sortOption.name,
            languageFilter = filters.languageFilter.name,
            includedTags = filters.includedTags.toList(),
            excludedTags = filters.excludedTags.toList(),
            includedArtists = filters.includedArtists.toList(),
            excludedArtists = filters.excludedArtists.toList()
        )
        prefs?.edit()?.putString(KEY_SAVED_FILTERS, gson.toJson(payload))?.apply()
    }

    fun loadSavedFilters(): SavedSecretFilters {
        val raw = prefs?.getString(KEY_SAVED_FILTERS, null)
            ?: return SavedSecretFilters(languageFilter = defaultLanguage)
        return try {
            val parsed = gson.fromJson(raw, SavedSecretFiltersJson::class.java)
                ?: return SavedSecretFilters(languageFilter = defaultLanguage)
            val sort = NhentaiSortOption.entries.firstOrNull { it.name == parsed.sortOption }
                ?: NhentaiSortOption.NEWEST
            val lang = NhentaiLanguageFilter.entries.firstOrNull { it.name == parsed.languageFilter }
                ?: defaultLanguage
            SavedSecretFilters(
                sortOption = sort,
                languageFilter = lang,
                includedTags = parsed.includedTags.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet(),
                excludedTags = parsed.excludedTags.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet(),
                includedArtists = parsed.includedArtists.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet(),
                excludedArtists = parsed.excludedArtists.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
            )
        } catch (_: Exception) {
            SavedSecretFilters(languageFilter = defaultLanguage)
        }
    }

    fun clearSavedFilters() {
        prefs?.edit()?.remove(KEY_SAVED_FILTERS)?.apply()
    }

    // ───── Secret Reader Preferences (completely isolated from AppPreferences) ─────

    var secretReadingMode: String
        get() = prefs?.getString(KEY_READER_MODE, "SCROLL") ?: "SCROLL"
        set(value) { prefs?.edit()?.putString(KEY_READER_MODE, value)?.apply() }

    var secretReadingDirection: String
        get() = prefs?.getString(KEY_READER_DIR, "LTR") ?: "LTR"
        set(value) { prefs?.edit()?.putString(KEY_READER_DIR, value)?.apply() }

    var secretDoublePageSpread: Boolean
        get() = prefs?.getBoolean(KEY_READER_DOUBLE_PAGE, false) ?: false
        set(value) { prefs?.edit()?.putBoolean(KEY_READER_DOUBLE_PAGE, value)?.apply() }

    var secretAutoCropBorders: Boolean
        get() = prefs?.getBoolean(KEY_READER_AUTO_CROP, false) ?: false
        set(value) { prefs?.edit()?.putBoolean(KEY_READER_AUTO_CROP, value)?.apply() }

    var secretBlueLightFilter: Boolean
        get() = prefs?.getBoolean(KEY_READER_BLUE_LIGHT, false) ?: false
        set(value) { prefs?.edit()?.putBoolean(KEY_READER_BLUE_LIGHT, value)?.apply() }

    var secretReaderBrightness: Float
        get() = prefs?.getFloat(KEY_READER_BRIGHTNESS, -1f) ?: -1f
        set(value) { prefs?.edit()?.putFloat(KEY_READER_BRIGHTNESS, value)?.apply() }

    var secretKeepScreenOn: Boolean
        get() = prefs?.getBoolean(KEY_READER_KEEP_SCREEN_ON, false) ?: false
        set(value) { prefs?.edit()?.putBoolean(KEY_READER_KEEP_SCREEN_ON, value)?.apply() }

    var secretVolumeKeyNavigation: Boolean
        get() = prefs?.getBoolean(KEY_READER_VOLUME_NAV, true) ?: true
        set(value) { prefs?.edit()?.putBoolean(KEY_READER_VOLUME_NAV, value)?.apply() }

    var secretAutoScrollSpeed: Float
        get() = prefs?.getFloat(KEY_READER_AUTO_SCROLL_SPEED, 1.0f) ?: 1.0f
        set(value) { prefs?.edit()?.putFloat(KEY_READER_AUTO_SCROLL_SPEED, value)?.apply() }

    var allowSaveToGallery: Boolean
        get() = prefs?.getBoolean(KEY_ALLOW_SAVE_TO_GALLERY, false) ?: false
        set(value) { prefs?.edit()?.putBoolean(KEY_ALLOW_SAVE_TO_GALLERY, value)?.apply() }

    var blurBlacklistedInsteadOfHide: Boolean
        get() = prefs?.getBoolean(KEY_BLUR_BLACKLISTED, true) ?: true
        set(value) {
            prefs?.edit()?.putBoolean(KEY_BLUR_BLACKLISTED, value)?.apply()
            _blurBlacklistedFlow.value = value
        }

    var secretAmoledTheme: Boolean
        get() = prefs?.getBoolean(KEY_AMOLED_THEME, false) ?: false
        set(value) {
            prefs?.edit()?.putBoolean(KEY_AMOLED_THEME, value)?.apply()
            _secretAmoledThemeFlow.value = value
        }
}
