/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.api

import android.app.Application
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28], manifest = Config.NONE)
class OpenRouterStreamingServiceTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().also { it.start() }
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `streaming retries HTTP 429 before content is emitted and completes`() = runBlocking {
        server.enqueue(
            MockResponse.Builder()
                .code(429)
                .addHeader("Retry-After", "0")
                .body("""[{"error":{"message":"Rate limit hit"}}]""")
                .build(),
        )
        server.enqueue(sseResponse("""["hola","mundo"]"""))

        val chunks = withTimeout(10_000) {
            OpenRouterStreamingService.streamTranslation(
                text = "hello\nworld",
                targetLanguage = "Spanish",
                apiKey = "",
                baseUrl = server.url("/v1/chat/completions").toString(),
                model = "test-model",
                mode = "Translated",
            ).toList()
        }

        assertEquals(2, server.requestCount)
        val complete = chunks.filterIsInstance<OpenRouterStreamingService.StreamChunk.Complete>().single()
        assertEquals(listOf("hola", "mundo"), complete.translatedLines)
    }

    @Test
    fun `streaming surfaces Gemini array error messages on non-retryable failure`() = runBlocking {
        server.enqueue(
            MockResponse.Builder()
                .code(403)
                .body("""[{"error":{"message":"API key invalid"}}]""")
                .build(),
        )

        val chunks = withTimeout(10_000) {
            OpenRouterStreamingService.streamTranslation(
                text = "hello",
                targetLanguage = "Spanish",
                apiKey = "",
                baseUrl = server.url("/v1/chat/completions").toString(),
                model = "test-model",
                mode = "Translated",
            ).toList()
        }

        assertEquals(1, server.requestCount)
        val error = chunks.filterIsInstance<OpenRouterStreamingService.StreamChunk.Error>().single()
        assertTrue(error.message.contains("API key invalid"))
    }

    @Test
    fun `streaming retries empty stream before returning explicit error`() = runBlocking {
        server.enqueue(MockResponse.Builder().code(200).body("").build())
        server.enqueue(sseResponse("""["hola"]"""))

        val chunks = withTimeout(10_000) {
            OpenRouterStreamingService.streamTranslation(
                text = "hello",
                targetLanguage = "Spanish",
                apiKey = "",
                baseUrl = server.url("/v1/chat/completions").toString(),
                model = "test-model",
                mode = "Translated",
            ).toList()
        }

        assertEquals(2, server.requestCount)
        val complete = chunks.filterIsInstance<OpenRouterStreamingService.StreamChunk.Complete>().single()
        assertEquals(listOf("hola"), complete.translatedLines)
    }

    private fun sseResponse(content: String): MockResponse {
        val escaped = content.replace("\\", "\\\\").replace("\"", "\\\"")
        val sse = "data: {\"choices\":[{\"delta\":{\"content\":\"$escaped\"}}]}\n\ndata: [DONE]\n\n"
        return MockResponse.Builder()
            .code(200)
            .addHeader("Content-Type", "text/event-stream")
            .body(sse)
            .build()
    }
}
