package com.example.mymangadexreader

import com.example.mymangadexreader.data.api.RateLimitInterceptor
import com.example.mymangadexreader.data.worker.shouldRetryUpdateCheck
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReliabilityRegressionTest {

    @Test
    fun `failed update check is retried only when a login is possible`() {
        assertTrue(shouldRetryUpdateCheck(failed = true, canLogIn = true, attempt = 0))
        assertTrue(shouldRetryUpdateCheck(failed = true, canLogIn = true, attempt = 1))
        assertFalse(shouldRetryUpdateCheck(failed = true, canLogIn = true, attempt = 2))
        assertFalse(shouldRetryUpdateCheck(failed = true, canLogIn = false, attempt = 0))
        assertFalse(shouldRetryUpdateCheck(failed = false, canLogIn = true, attempt = 0))
    }

    @Test
    fun `GET is sent again after the wait the server asks for`() {
        val sleeps = mutableListOf<Long>()
        withServer(sleeps) { server, client ->
            server.enqueue(
                MockResponse().setResponseCode(429).addHeader("X-RateLimit-Retry-After", "1003")
            )
            server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

            client.newCall(Request.Builder().url(server.url("/manga")).build()).execute().use { res ->
                assertEquals(200, res.code)
            }
            assertEquals(2, server.requestCount)
            assertEquals(listOf(3_000L), sleeps)
        }
    }

    @Test
    fun `Retry-After is used when the MangaDex header is missing`() {
        val sleeps = mutableListOf<Long>()
        withServer(sleeps) { server, client ->
            server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "2"))
            server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

            client.newCall(Request.Builder().url(server.url("/manga")).build()).execute().use { res ->
                assertEquals(200, res.code)
            }
            assertEquals(2, server.requestCount)
            assertEquals(listOf(2_000L), sleeps)
        }
    }

    @Test
    fun `a missing or past time waits one second`() {
        val missingSleeps = mutableListOf<Long>()
        withServer(missingSleeps) { server, client ->
            server.enqueue(MockResponse().setResponseCode(429))
            server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

            client.newCall(Request.Builder().url(server.url("/manga")).build()).execute().use { res ->
                assertEquals(200, res.code)
            }
            assertEquals(listOf(1_000L), missingSleeps)
        }

        val pastSleeps = mutableListOf<Long>()
        withServer(pastSleeps) { server, client ->
            server.enqueue(
                MockResponse().setResponseCode(429).addHeader("X-RateLimit-Retry-After", "999")
            )
            server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

            client.newCall(Request.Builder().url(server.url("/manga")).build()).execute().use { res ->
                assertEquals(200, res.code)
            }
            assertEquals(listOf(1_000L), pastSleeps)
        }
    }

    @Test
    fun `POST is not sent again`() {
        val sleeps = mutableListOf<Long>()
        withServer(sleeps) { server, client ->
            server.enqueue(
                MockResponse().setResponseCode(429).addHeader("X-RateLimit-Retry-After", "1002")
            )

            val request = Request.Builder()
                .url(server.url("/manga"))
                .post("{}".toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { res ->
                assertEquals(429, res.code)
            }
            assertEquals(1, server.requestCount)
            assertTrue(sleeps.isEmpty())
        }
    }

    @Test
    fun `a long wait is reported at once`() {
        val sleeps = mutableListOf<Long>()
        withServer(sleeps) { server, client ->
            server.enqueue(
                MockResponse().setResponseCode(429).addHeader("X-RateLimit-Retry-After", "1060")
            )

            client.newCall(Request.Builder().url(server.url("/manga")).build()).execute().use { res ->
                assertEquals(429, res.code)
            }
            assertEquals(1, server.requestCount)
            assertTrue(sleeps.isEmpty())
        }
    }

    @Test
    fun `second 429 is returned`() {
        val sleeps = mutableListOf<Long>()
        withServer(sleeps) { server, client ->
            server.enqueue(
                MockResponse().setResponseCode(429).addHeader("X-RateLimit-Retry-After", "1001")
            )
            server.enqueue(
                MockResponse().setResponseCode(429).addHeader("X-RateLimit-Retry-After", "1002")
            )

            client.newCall(Request.Builder().url(server.url("/manga")).build()).execute().use { res ->
                assertEquals(429, res.code)
            }
            assertEquals(2, server.requestCount)
            assertEquals(listOf(1_000L), sleeps)
        }
    }

    private fun withServer(
        sleeps: MutableList<Long>,
        block: (MockWebServer, OkHttpClient) -> Unit
    ) {
        val server = MockWebServer()
        server.start()
        try {
            val client = OkHttpClient.Builder()
                .addInterceptor(
                    RateLimitInterceptor(
                        now = { 1_000_000L },
                        sleep = { sleeps.add(it) }
                    )
                )
                .build()
            block(server, client)
        } finally {
            server.shutdown()
        }
    }
}
