package com.example.mymangadexreader.data.secret

import com.example.mymangadexreader.BuildConfig
import okhttp3.Authenticator
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.dnsoverhttps.DnsOverHttps
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Isolated OkHttp & Retrofit client for nHentai API v2 with Cloudflare DoH (1.1.1.1),
 * cf_clearance cookie support, and nhk_... / Bearer auth header handling.
 */
object NhentaiNetworkClient {
    private const val BASE_URL = "https://nhentai.net/"
    private const val DOH_URL = "https://cloudflare-dns.com/dns-query"

    private val sessionCookies = ConcurrentHashMap<String, MutableList<Cookie>>()

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val host = url.host
            val list = sessionCookies.getOrPut(host) { mutableListOf() }
            synchronized(list) {
                cookies.forEach { incoming ->
                    list.removeAll { it.name == incoming.name }
                    list.add(incoming)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val host = url.host
            val list = sessionCookies[host]?.let { synchronized(it) { it.toList() } } ?: emptyList()
            val cfClearance = SecretAuthManager.getCfClearance()
            if (cfClearance.isNullOrBlank() || !host.endsWith("nhentai.net")) {
                return list
            }
            val withoutCf = list.filterNot { it.name == "cf_clearance" }
            val cfCookie = Cookie.Builder()
                .name("cf_clearance")
                .value(cfClearance)
                .domain("nhentai.net")
                .path("/")
                .secure()
                .build()
            return withoutCf + cfCookie
        }
    }

    private val bootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val dohDns: DnsOverHttps by lazy {
        DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(DOH_URL.toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("1.1.1.1"),
                InetAddress.getByName("1.0.0.1"),
                InetAddress.getByName("8.8.8.8")
            )
            .build()
    }

    val safeDohDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return try {
                dohDns.lookup(hostname)
            } catch (_: Exception) {
                Dns.SYSTEM.lookup(hostname)
            }
        }
    }

    @Volatile
    var tokenRefresher: ((failedToken: String) -> String?)? = null

    private val tokenAuthenticator = refreshingAuthenticator(
        refreshableToken = {
            SecretAuthManager.getNhentaiToken()?.takeIf {
                !SecretAuthManager.isStaticApiKey(it) && !SecretAuthManager.getNhentaiRefreshToken().isNullOrBlank()
            }
        },
        refresh = { failedToken -> tokenRefresher?.invoke(failedToken) }
    )

    /**
     * Requests that got a 401 block their connection slots until the refresh is done, so the refresh needs its own
     * dispatcher. It has no authenticator: a rejected refresh must not try to refresh again.
     */
    internal fun refreshClientFor(client: OkHttpClient): OkHttpClient = client.newBuilder()
        .dispatcher(Dispatcher())
        .authenticator(Authenticator.NONE)
        .build()

    internal fun refreshingAuthenticator(
        refreshableToken: () -> String?,
        refresh: (failedToken: String) -> String?
    ) = Authenticator { _: Route?, response: Response ->
        if (responseCount(response) >= 2) return@Authenticator null
        val token = refreshableToken() ?: return@Authenticator null
        val newToken = refresh(token) ?: return@Authenticator null
        val scheme = SecretAuthManager.getAuthHeaderScheme()
        response.request.newBuilder()
            .header(scheme.headerName, "${scheme.prefix}$newToken")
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

    private val apiLoggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
        else HttpLoggingInterceptor.Level.NONE
    }

    private val imageLoggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.HEADERS
        else HttpLoggingInterceptor.Level.NONE
    }

    private fun baseClientBuilder(): OkHttpClient.Builder = OkHttpClient.Builder()
        .dns(safeDohDns)
        .cookieJar(cookieJar)
        .addInterceptor { chain ->
            val original: Request = chain.request()
            val builder = original.newBuilder()
                .header("User-Agent", SecretAuthManager.getUserAgent())
                .header("Accept", "application/json, text/plain, */*")

            val host = original.url.host
            val hasExplicitAuth = original.header("Authorization") != null ||
                original.header("X-API-Key") != null
            if (!hasExplicitAuth && host.endsWith("nhentai.net") && !host.startsWith("i") && !host.startsWith("t")) {
                val token = SecretAuthManager.getNhentaiToken()
                if (!token.isNullOrBlank()) {
                    val scheme = SecretAuthManager.getAuthHeaderScheme()
                    builder.header(scheme.headerName, "${scheme.prefix}$token")
                }
            }
            chain.proceed(builder.build())
        }
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)

    val imageOkHttpClient: OkHttpClient by lazy {
        baseClientBuilder()
            .addInterceptor(imageLoggingInterceptor)
            .build()
    }

    val okHttpClient: OkHttpClient by lazy {
        baseClientBuilder()
            .addInterceptor(apiLoggingInterceptor)
            .authenticator(tokenAuthenticator)
            .build()
    }

    val apiService: NhentaiApiService by lazy { createApiService(okHttpClient) }

    /** Only for the token refresh call. */
    val refreshApiService: NhentaiApiService by lazy { createApiService(refreshClientFor(okHttpClient)) }

    private fun createApiService(client: OkHttpClient): NhentaiApiService = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(NhentaiApiService::class.java)

    fun clearSessionCookies() {
        sessionCookies.clear()
    }
}
