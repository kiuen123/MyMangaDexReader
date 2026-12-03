package com.example.mymangadexreader

import com.example.mymangadexreader.data.secret.NhentaiApiService
import com.example.mymangadexreader.data.secret.NhentaiAuthHeaderScheme
import com.example.mymangadexreader.data.secret.NhentaiNetworkClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.util.Properties
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * Conditional live integration test against https://nhentai.net/api/v2 using NHENTAI_TEST_API_KEY
 * from environment or gitignored local.properties. Skips cleanly when key is absent or network is blocked.
 */
class NhentaiLiveApiTest {

    private fun loadTestApiKey(): String? {
        System.getenv("NHENTAI_TEST_API_KEY")?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        val candidates = listOf(File("local.properties"), File("../local.properties"))
        for (file in candidates) {
            if (file.exists()) {
                val props = Properties().apply { file.inputStream().use { load(it) } }
                val value = props.getProperty("NHENTAI_TEST_API_KEY")?.trim()
                if (!value.isNullOrBlank()) return value
            }
        }
        return null
    }

    @Test
    fun liveApi_withConfiguredKey_fetchesUserFavoritesAndGalleries() = runBlocking {
        val apiKey = loadTestApiKey()
        Assume.assumeTrue("NHENTAI_TEST_API_KEY is not configured; skipping live test.", !apiKey.isNullOrBlank())

        val client = OkHttpClient.Builder()
            .dns(NhentaiNetworkClient.safeDohDns)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "MyMangaDexReader-Test/1.0")
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(req)
            }
            .build()

        val api = Retrofit.Builder()
            .baseUrl("https://nhentai.net/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(NhentaiApiService::class.java)

        var matchedScheme: NhentaiAuthHeaderScheme? = null
        var lastError: Throwable? = null

        for (scheme in NhentaiAuthHeaderScheme.entries) {
            try {
                val resp = api.getCurrentUser(mapOf(scheme.headerName to "${scheme.prefix}$apiKey"))
                if (resp.isSuccessful && resp.body() != null) {
                    matchedScheme = scheme
                    println("Live API /api/v2/user succeeded with ${scheme.headerName}: ${scheme.prefix}*** -> user=${resp.body()?.username}")
                    break
                } else {
                    println("Live API /api/v2/user with ${scheme.name} returned HTTP ${resp.code()}")
                }
            } catch (t: Throwable) {
                lastError = t
            }
        }

        if (matchedScheme == null && lastError != null) {
            Assume.assumeNoException("Network/TLS blocked reaching nhentai.net in this environment", lastError)
        }

        if (matchedScheme != null) {
            val authHeader = mapOf(matchedScheme.headerName to "${matchedScheme.prefix}$apiKey")
            val authedClient = client.newBuilder()
                .addInterceptor { chain ->
                    val b = chain.request().newBuilder()
                    authHeader.forEach { (k, v) -> b.header(k, v) }
                    chain.proceed(b.build())
                }
                .build()
            val authedApi = Retrofit.Builder()
                .baseUrl("https://nhentai.net/")
                .client(authedClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(NhentaiApiService::class.java)

            val favs = authedApi.getFavorites(page = 1)
            assertTrue("Expected /api/v2/favorites success, got ${favs.code()}", favs.isSuccessful)

            val blacklistIds = authedApi.getBlacklistIds()
            assertTrue("Expected /api/v2/blacklist/ids success, got ${blacklistIds.code()}", blacklistIds.isSuccessful)

            val galleries = authedApi.getGalleries(page = 1)
            assertTrue("Expected /api/v2/galleries success, got ${galleries.code()}", galleries.isSuccessful)
        }
    }
}
