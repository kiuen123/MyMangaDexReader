package com.example.mymangadexreader.data.api

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object TokenManager {
    private const val PREFS_NAME = "auth_prefs"
    private const val ENCRYPTED_PREFS_NAME = "auth_prefs_encrypted"
    private const val KEY_USERNAME = "username"
    private const val KEY_PASSWORD = "password"
    private const val KEY_REMEMBER = "remember_login"

    private lateinit var prefs: SharedPreferences

    // In-memory only (access token expires ~15 min, no need to persist)
    @Volatile
    var accessToken: String? = null
    @Volatile
    var refreshToken: String? = null

    // Persisted across app restarts
    var savedUsername: String? = null
        private set
    var savedPassword: String? = null
        private set
    var rememberLogin: Boolean = false
        private set

    fun init(context: Context) {
        prefs = createEncryptedPrefs(context) ?: context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        migrateLegacyPrefsIfNeeded(context)
        rememberLogin = prefs.getBoolean(KEY_REMEMBER, false)
        savedUsername = prefs.getString(KEY_USERNAME, null)
        savedPassword = if (rememberLogin) prefs.getString(KEY_PASSWORD, null) else null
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

    private fun migrateLegacyPrefsIfNeeded(context: Context) {
        if (prefs.contains(KEY_REMEMBER)) return
        val legacy = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!legacy.contains(KEY_REMEMBER)) return
        val remember = legacy.getBoolean(KEY_REMEMBER, false)
        val user = legacy.getString(KEY_USERNAME, null)
        val pass = if (remember) legacy.getString(KEY_PASSWORD, null) else null
        prefs.edit()
            .putBoolean(KEY_REMEMBER, remember)
            .putString(KEY_USERNAME, user)
            .putString(KEY_PASSWORD, pass)
            .apply()
        legacy.edit().clear().apply()
    }

    /** Persist credentials and remember-me flag after successful login */
    fun saveCredentials(username: String, password: String, remember: Boolean) {
        savedUsername = username
        savedPassword = if (remember) password else null
        rememberLogin = remember
        if (::prefs.isInitialized) {
            prefs.edit()
                .putString(KEY_USERNAME, username)
                .putString(KEY_PASSWORD, if (remember) password else null)
                .putBoolean(KEY_REMEMBER, remember)
                .apply()
        }
    }

    fun isLoggedIn() = accessToken != null

    /** True if remember-me is on and we have full credentials for auto-login */
    fun hasSavedCredentials() = rememberLogin && savedUsername != null && savedPassword != null

    fun clear() {
        accessToken = null
        refreshToken = null
        savedUsername = null
        savedPassword = null
        rememberLogin = false
        if (::prefs.isInitialized) {
            prefs.edit().clear().apply()
        }
    }
}

object RetrofitInstance {
    private const val AUTH_BASE_URL = "https://auth.mangadex.org/"
    private const val API_BASE_URL = "https://api.mangadex.org/"

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.HEADERS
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
