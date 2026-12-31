/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

object OpenRouterStreamingService {
    private val client =
        OkHttpClient
            .Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Stream translation from OpenRouter with real-time updates
     */
    fun streamTranslation(
        text: String,
        targetLanguage: String,
        apiKey: String,
        baseUrl: String,
        model: String,
        mode: String,
        customSystemPrompt: String = "",
    ): Flow<StreamChunk> =
        flow {
            if (text.isBlank()) {
                emit(StreamChunk.Error("Input text is empty"))
                return@flow
            }

            val lines = text.lines()
            val lineCount = lines.size

            Timber.d("Starting streaming translation for $lineCount lines")

            try {
                // Use custom system prompt if provided, otherwise use the default
                val systemPrompt =
                    if (customSystemPrompt.isNotBlank()) {
                        customSystemPrompt.replace("{lineCount}", lineCount.toString())
                    } else {
                        """You are a precise lyrics translation assistant. Your output must ALWAYS be a valid JSON array of strings.

CRITICAL RULES:
1. Output ONLY a JSON array: ["line1", "line2", "line3"]
2. NO explanations, NO questions, NO additional text
3. Each input line maps to exactly one output line
4. Preserve empty lines as empty strings ""
5. Return EXACTLY $lineCount items in the array
6. If uncertain, provide best approximation but maintain line count"""
                    }

                val userPrompt =
                    when (mode) {
                        "Transcribed" -> {
                            """Transcribe/transliterate the following $lineCount lines phonetically into $targetLanguage script.

CRITICAL REQUIREMENTS:
- Convert the SOUND/PRONUNCIATION of the original text into $targetLanguage script
- DO NOT translate the meaning - only represent how the original words SOUND
- Use the native script of $targetLanguage
- Preserve the original pronunciation as closely as possible
- Keep punctuation and formatting

Input ($lineCount lines):
$text

Output MUST be a JSON array with EXACTLY $lineCount strings."""
                        }

                        else -> {
                            """Translate the following $lineCount lines to $targetLanguage.

IMPORTANT:
- Provide natural, accurate translation
- Maintain poetic flow and meaning
- Keep punctuation appropriate for target language
- Preserve line-by-line structure exactly

Input ($lineCount lines):
$text

Output MUST be a JSON array with EXACTLY $lineCount strings."""
                        }
                    }

                val messages =
                    JSONArray().apply {
                        put(
                            JSONObject().apply {
                                put("role", "system")
                                put("content", systemPrompt)
                            },
                        )
                        put(
                            JSONObject().apply {
                                put("role", "user")
                                put("content", userPrompt)
                            },
                        )
                    }

                val endpoint = completeTranslationUrl(baseUrl.ifBlank { "https://openrouter.ai/api/v1/chat/completions" })
                val maxAttempts = 3
                var attempt = 0
                var strippedReasoningEffort = false
                var emittedAnyContent = false

                while (attempt < maxAttempts) {
                    val jsonBody =
                        JSONObject().apply {
                            if (model.isNotBlank()) {
                                put("model", model)
                            }
                            put("messages", messages)
                            put("stream", true)
                            put("temperature", 0.3)
                            put("max_tokens", maxOf(lineCount * 100, text.length * 2).coerceAtMost(16_000))
                            configureTranslationModel(endpoint, model)
                            if (strippedReasoningEffort) {
                                remove("reasoning_effort")
                            }
                        }
                    val injectedGeminiReasoning =
                        !strippedReasoningEffort &&
                            endpoint.contains("generativelanguage.googleapis.com", ignoreCase = true) &&
                            jsonBody.has("reasoning_effort")

                    val request =
                        Request
                            .Builder()
                            .url(endpoint)
                            .apply {
                                if (apiKey.isNotBlank()) {
                                    addHeader("Authorization", "Bearer ${apiKey.trim()}")
                                }
                            }.addHeader("Content-Type", "application/json")
                            .addHeader("HTTP-Referer", "https://github.com/Rizklee/MetroVerse")
                            .addHeader("X-Title", "MetroVerse")
                            .post(jsonBody.toString().toRequestBody(JSON))
                            .build()

                    var retryDelayMs: Long? = null
                    var terminalError: String? = null
                    var completed = false

                    try {
                        client.newCall(request).execute().use { response ->
                            Timber.d("Got streaming response: ${response.code}")

                            if (!response.isSuccessful) {
                                if (injectedGeminiReasoning && response.code == 400) {
                                    strippedReasoningEffort = true
                                    retryDelayMs = 0L
                                    return@use
                                }
                                val errorBody = response.body?.string()
                                val errorMsg = extractStreamingErrorMessage(errorBody, response.code, response.message)
                                val retryAfterMs = parseTranslationRetryAfter(response.header("Retry-After"))
                                if (!emittedAnyContent && isRetryableStreamingStatus(response.code) && attempt + 1 < maxAttempts) {
                                    retryDelayMs = computeStreamingRetryDelayMs(attempt + 1, response.code, retryAfterMs)
                                } else {
                                    terminalError = "Translation failed: $errorMsg"
                                }
                                return@use
                            }

                            val bodyStream = response.body?.byteStream()
                            if (bodyStream == null) {
                                if (!emittedAnyContent && attempt + 1 < maxAttempts) {
                                    retryDelayMs = computeStreamingRetryDelayMs(attempt + 1, null, null)
                                } else {
                                    terminalError = "Empty translation response"
                                }
                                return@use
                            }

                            val reader = BufferedReader(InputStreamReader(bodyStream))
                            var line: String?
                            val contentBuilder = StringBuilder()
                            var chunkCount = 0

                            while (reader.readLine().also { line = it } != null) {
                                line?.let { currentLine ->
                                    if (currentLine.startsWith("data: ")) {
                                        val data = currentLine.substring(6)
                                        if (data == "[DONE]") {
                                            Timber.d("Streaming complete, received $chunkCount chunks")
                                            val fullContent = contentBuilder.toString()
                                            Timber.d("Full content length: ${fullContent.length}")
                                            if (fullContent.isBlank()) {
                                                if (!emittedAnyContent && attempt + 1 < maxAttempts) {
                                                    retryDelayMs = computeStreamingRetryDelayMs(attempt + 1, null, null)
                                                } else {
                                                    terminalError = "Empty translation response"
                                                }
                                            } else {
                                                val result = parseTranslationContent(fullContent, lineCount)
                                                result
                                                    .onSuccess { translatedLines ->
                                                        Timber.d("Successfully parsed ${translatedLines.size} lines")
                                                        emit(StreamChunk.Complete(translatedLines))
                                                        completed = true
                                                    }.onFailure { error ->
                                                        Timber.e(error, "Failed to parse translation")
                                                        if (!emittedAnyContent && attempt + 1 < maxAttempts) {
                                                            retryDelayMs = computeStreamingRetryDelayMs(attempt + 1, null, null)
                                                        } else {
                                                            terminalError = error.message ?: "Parsing failed"
                                                        }
                                                    }
                                            }
                                            return@use
                                        }

                                        try {
                                            val jsonObject = json.parseToJsonElement(data).jsonObject
                                            val choices = jsonObject["choices"]?.jsonArray
                                            val delta =
                                                choices
                                                    ?.getOrNull(0)
                                                    ?.jsonObject
                                                    ?.get("delta")
                                                    ?.jsonObject
                                            val content = delta?.get("content")?.jsonPrimitive?.contentOrNull

                                            content?.takeIf { it.isNotEmpty() }?.let { chunk ->
                                                contentBuilder.append(chunk)
                                                chunkCount++
                                                emittedAnyContent = true
                                                emit(StreamChunk.Content(chunk))
                                            }
                                        } catch (e: Exception) {
                                            // Ignore malformed JSON chunks
                                            Timber.v("Ignored malformed chunk: ${e.message}")
                                        }
                                    }
                                }
                            }

                            // Stream ended without [DONE] marker
                            if (contentBuilder.isNotEmpty()) {
                                Timber.w("Stream ended without [DONE] marker, attempting to parse content")
                                val fullContent = contentBuilder.toString()
                                val result = parseTranslationContent(fullContent, lineCount)
                                result
                                    .onSuccess { translatedLines ->
                                        emit(StreamChunk.Complete(translatedLines))
                                        completed = true
                                    }.onFailure { error ->
                                        terminalError = error.message ?: "Parsing failed"
                                    }
                            } else if (!emittedAnyContent && attempt + 1 < maxAttempts) {
                                retryDelayMs = computeStreamingRetryDelayMs(attempt + 1, null, null)
                            } else {
                                terminalError = "Empty translation response"
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.e(e, "Streaming error")
                        if (!emittedAnyContent && attempt + 1 < maxAttempts) {
                            retryDelayMs = computeStreamingRetryDelayMs(attempt + 1, null, null)
                        } else {
                            terminalError = e.message ?: "Unknown error"
                        }
                    }

                    if (completed) return@flow
                    val errorMessage = terminalError
                    if (errorMessage != null) {
                        emit(StreamChunk.Error(errorMessage))
                        return@flow
                    }
                    val waitMs = retryDelayMs
                    if (waitMs != null) {
                        if (strippedReasoningEffort && waitMs == 0L) {
                            continue
                        }
                        delay(waitMs)
                        attempt++
                        continue
                    }
                    return@flow
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Streaming error")
                emit(StreamChunk.Error(e.message ?: "Unknown error"))
            }
        }.flowOn(Dispatchers.IO)

    private fun parseTranslationContent(
        content: String,
        expectedLineCount: Int,
    ): Result<List<String>> {
        var translatedLines: List<String>? = null

        // Strategy 1: Try direct JSON parsing
        try {
            val jsonArray = JSONArray(content.trim())
            translatedLines = (0 until jsonArray.length()).map { jsonArray.optString(it) }
        } catch (e: Exception) {
            // Strategy 2: Extract JSON from markdown code blocks
            var cleanedContent = content.replace("```json", "").replace("```", "").trim()

            try {
                val jsonArray = JSONArray(cleanedContent)
                translatedLines = (0 until jsonArray.length()).map { jsonArray.optString(it) }
            } catch (e2: Exception) {
                // Strategy 3: Find first [ and last ]
                val startIdx = cleanedContent.indexOf('[')
                val endIdx = cleanedContent.lastIndexOf(']')

                if (startIdx != -1 && endIdx != -1 && endIdx > startIdx) {
                    val jsonString = cleanedContent.substring(startIdx, endIdx + 1)
                    try {
                        val jsonArray = JSONArray(jsonString)
                        translatedLines = (0 until jsonArray.length()).map { jsonArray.optString(it) }
                    } catch (e3: Exception) {
                        // Strategy 4: Manual line-by-line parsing as last resort
                        translatedLines =
                            cleanedContent
                                .lines()
                                .filter { it.trim().isNotEmpty() }
                                .map { it.trim().removeSurrounding("\"").removeSurrounding("'") }
                    }
                }
            }
        }

        if (translatedLines == null) {
            return Result.failure(Exception("Failed to parse translation"))
        }

        // Adjust line count
        return when {
            translatedLines.size == expectedLineCount -> {
                Result.success(translatedLines)
            }

            translatedLines.size > expectedLineCount -> {
                Result.success(translatedLines.take(expectedLineCount))
            }

            else -> {
                val paddedLines = translatedLines.toMutableList()
                while (paddedLines.size < expectedLineCount) {
                    paddedLines.add("")
                }
                Result.success(paddedLines)
            }
        }
    }

    sealed class StreamChunk {
        data class Content(
            val text: String,
        ) : StreamChunk()

        data class Complete(
            val translatedLines: List<String>,
        ) : StreamChunk()

        data class Error(
            val message: String,
        ) : StreamChunk()
    }
}
