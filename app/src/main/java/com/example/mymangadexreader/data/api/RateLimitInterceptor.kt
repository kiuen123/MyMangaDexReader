package com.example.mymangadexreader.data.api

import okhttp3.Interceptor
import okhttp3.Response
import java.io.InterruptedIOException

internal class RateLimitInterceptor(
    private val now: () -> Long = System::currentTimeMillis,
    private val sleep: (Long) -> Unit = Thread::sleep
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        if (response.code != HTTP_TOO_MANY_REQUESTS || request.method != "GET") {
            return response
        }

        val waitMs = computeWaitMs(response)
        if (waitMs > MAX_WAIT_MS) {
            return response
        }

        response.close()
        try {
            sleep(waitMs)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("Rate limit wait interrupted").apply { initCause(e) }
        }
        return chain.proceed(request)
    }

    private fun computeWaitMs(response: Response): Long {
        val retryAfterEpochSeconds = response.header("X-RateLimit-Retry-After")?.trim()?.toLongOrNull()
        if (retryAfterEpochSeconds != null) {
            val deltaMs = retryAfterEpochSeconds * 1_000L - now()
            return deltaMs.coerceAtLeast(MIN_WAIT_MS)
        }
        val retryAfterSeconds = response.header("Retry-After")?.trim()?.toLongOrNull()
        if (retryAfterSeconds != null) {
            return (retryAfterSeconds * 1_000L).coerceAtLeast(MIN_WAIT_MS)
        }
        return MIN_WAIT_MS
    }

    companion object {
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val MIN_WAIT_MS = 1_000L
        private const val MAX_WAIT_MS = 5_000L
    }
}
