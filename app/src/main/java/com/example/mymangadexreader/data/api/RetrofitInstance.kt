package com.example.mymangadexreader.data.api

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.mymangadexreader.BuildConfig
import com.example.mymangadexreader.data.PendingReadSync
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object TokenManager {
    private const val LEGACY_PREFS_NAME = "auth_prefs"
    private const val ENCRYPTED_PREFS_NAME = "auth_prefs_encrypted"
    private const val KEY_USERNAME = "username"
    private const val KEY_PASSWORD = "password"
    private const val KEY_REMEMBER = "remember_login"
    private const val KEY_CLIENT_ID = "custom_client_id"
    private const val KEY_CLIENT_SECRET = "custom_client_secret"

    private var encryptedPrefs: SharedPreferences? = null

    var isSecureStorageAvailable: Boolean = false
        private set

    private val _isLoggedInFlow = MutableStateFlow(false)
    val isLoggedInFlow: StateFlow<Boolean> = _isLoggedInFlow.asStateFlow()

    // In-memory only (access token expires ~15 min, no need to persist)
    @Volatile
    var accessToken: String? = null
        set(value) {
            field = value
            _isLoggedInFlow.value = value != null
        }

    @Volatile
    var refreshToken: String? = null

    // Persisted across app restarts (only when EncryptedSharedPreferences is available)
    var savedUsername: String? = null
        private set
    var savedPassword: String? = null
        private set
    var rememberLogin: Boolean = false
        private set
    var customClientId: String? = null
        private set
    var customClientSecret: String? = null
        private set

    fun init(context: Context) {
        val prefs = createEncryptedPrefs(context)
        encryptedPrefs = prefs
        isSecureStorageAvailable = prefs != null
        clearOrMigrateLegacyPrefs(context, prefs)

        if (prefs != null) {
            rememberLogin = prefs.getBoolean(KEY_REMEMBER, false)
            savedUsername = prefs.getString(KEY_USERNAME, null)
            savedPassword = if (rememberLogin) prefs.getString(KEY_PASSWORD, null) else null
            customClientId = prefs.getString(KEY_CLIENT_ID, null)
            customClientSecret = prefs.getString(KEY_CLIENT_SECRET, null)
        } else {
            rememberLogin = false
            savedUsername = null
            savedPassword = null
        }
        _isLoggedInFlow.value = accessToken != null
        PendingReadSync.init(context)
    }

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
        } catch (_: Exception) {
            null
        }
    }

    private fun clearOrMigrateLegacyPrefs(context: Context, prefs: SharedPreferences?) {
        val legacy = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        if (legacy.all.isEmpty()) return
        if (prefs != null && !prefs.contains(KEY_REMEMBER) && legacy.contains(KEY_REMEMBER)) {
            val remember = legacy.getBoolean(KEY_REMEMBER, false)
            val user = legacy.getString(KEY_USERNAME, null)
            val pass = if (remember) legacy.getString(KEY_PASSWORD, null) else null
            prefs.edit()
                .putBoolean(KEY_REMEMBER, remember)
                .putString(KEY_USERNAME, user)
                .putString(KEY_PASSWORD, pass)
                .apply()
        }
        // Always wipe unencrypted legacy file so plaintext credentials never remain on disk
        legacy.edit().clear().apply()
    }

    fun saveClientCredentials(clientId: String, clientSecret: String) {
        val cleanId = clientId.trim().takeIf { it.isNotEmpty() }
        val cleanSecret = clientSecret.trim().takeIf { it.isNotEmpty() }
        customClientId = cleanId
        customClientSecret = cleanSecret
        encryptedPrefs?.edit()
            ?.putString(KEY_CLIENT_ID, cleanId)
            ?.putString(KEY_CLIENT_SECRET, cleanSecret)
            ?.apply()
    }

    fun getEffectiveClientId(): String =
        customClientId?.takeIf { it.isNotBlank() } ?: BuildConfig.MANGADEX_CLIENT_ID

    fun getEffectiveClientSecret(): String =
        customClientSecret?.takeIf { it.isNotBlank() } ?: BuildConfig.MANGADEX_CLIENT_SECRET

    fun hasClientConfig(): Boolean =
        getEffectiveClientId().isNotBlank() && getEffectiveClientSecret().isNotBlank()

    /** Persist credentials and remember-me flag after successful login (encrypted only; never plaintext). */
    fun saveCredentials(username: String, password: String, remember: Boolean) {
        savedUsername = username
        val canPersist = encryptedPrefs != null
        val effectiveRemember = remember && canPersist
        savedPassword = if (effectiveRemember) password else null
        rememberLogin = effectiveRemember
        encryptedPrefs?.edit()
            ?.putString(KEY_USERNAME, username)
            ?.putString(KEY_PASSWORD, if (effectiveRemember) password else null)
            ?.putBoolean(KEY_REMEMBER, effectiveRemember)
            ?.apply()
    }

    fun isLoggedIn() = accessToken != null

    /** True if remember-me is on and we have full credentials + client config for auto-login */
    fun hasSavedCredentials() =
        rememberLogin && savedUsername != null && savedPassword != null && hasClientConfig()

    fun clear() {
        accessToken = null
        refreshToken = null
        savedUsername = null
        savedPassword = null
        rememberLogin = false
        encryptedPrefs?.edit()
            ?.remove(KEY_USERNAME)
            ?.remove(KEY_PASSWORD)
            ?.remove(KEY_REMEMBER)
            ?.apply()
        PendingReadSync.clear()
    }
}

object RetrofitInstance {
    private const val AUTH_BASE_URL = "https://auth.mangadex.org/"
    private const val API_BASE_URL = "https://api.mangadex.org/"

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.HEADERS
        else HttpLoggingInterceptor.Level.NONE
    }

    private val authOkHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile
    var tokenRefresher: (suspend (failedToken: String?) -> String?)? = null

    private val tokenAuthenticator = Authenticator { _: Route?, response: Response ->
        if (responseCount(response) >= 2) return@Authenticator null
        val authHeader = response.request.header("Authorization") ?: return@Authenticator null
        val failedToken = authHeader.removePrefix("Bearer ").trim()
        val refresher = tokenRefresher ?: return@Authenticator null
        val newToken = runBlocking { refresher(failedToken) } ?: return@Authenticator null
        response.request.newBuilder()
            .header("Authorization", "Bearer $newToken")
            .build()
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }

    private val apiOkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val original = chain.request()
            val token = TokenManager.accessToken
            val request = if (token != null) {
                original.newBuilder()
                    .header("Authorization", "Bearer $token")
                    .build()
            } else original
            chain.proceed(request)
        }
        .authenticator(tokenAuthenticator)
        .addInterceptor(RateLimitInterceptor())
        .addInterceptor(loggingInterceptor)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val authApiService: AuthApiService by lazy {
        Retrofit.Builder()
            .baseUrl(AUTH_BASE_URL)
            .client(authOkHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AuthApiService::class.java)
    }

    val mangaDexApiService: MangaDexApiService by lazy {
        Retrofit.Builder()
            .baseUrl(API_BASE_URL)
            .client(apiOkHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(MangaDexApiService::class.java)
    }
}
