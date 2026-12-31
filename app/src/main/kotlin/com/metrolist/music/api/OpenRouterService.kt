/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object OpenRouterService {
    private val client =
        OkHttpClient
            .Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    private val JSON = "application/json; charset=utf-8".toMediaType()

    suspend fun translate(
        text: String,
        targetLanguage: String,
        apiKey: String,
        baseUrl: String,
        model: String,
        mode: String,
        maxRetries: Int = 3,
        sourceLanguage: String? = null,
        customSystemPrompt: String = "",
        strictLineCount: Boolean = false,
        isPodcast: Boolean = false,
    ): Result<List<String>> =
        withContext(Dispatchers.IO) {
            var currentAttempt = 0
            var lastFailure: TranslationRequestException? = null

            // Validate input
            if (text.isBlank()) {
                return@withContext Result.failure(Exception("Input text is empty"))
            }

            val lines = text.lines()
            val lineCount = lines.size

            while (currentAttempt < maxRetries) {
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
                        if (isPodcast && mode != "Romanized" && mode != "Transcribed") {
                            """Translate the following continuous podcast conversation to $targetLanguage.
Use neighboring lines to resolve context and incomplete spoken sentences. Use natural conversational phrasing.
Return ONLY a JSON array of exactly $lineCount strings, one translation per input line, without merging or summarizing.

Input ($lineCount lines):
$text"""
                        } else when (mode) {
                            "Romanized" -> {
                                """Romanize/transliterate the following $lineCount lines into simple Latin script using ONLY basic English letters (a-z, A-Z).

CRITICAL REQUIREMENTS:
- Use ONLY simple ASCII characters (a-z, A-Z, 0-9, basic punctuation)
- NO special characters like ā, ī, ū, ñ, ç, etc.
- NO diacritics or accent marks
- If text is already in Latin script, return it UNCHANGED
- For non-Latin scripts (Hindi, Chinese, Japanese, Korean, Cyrillic, etc.), provide simple romanization
- DO NOT translate meaning, only convert script to simple English letters
- Keep all punctuation and formatting
- Preserve line-by-line structure exactly

Examples of correct simple romanization:
- Sanskrit/Hindi "आ" → "aa" (not "ā")
- Japanese "東京" → "toukyou" or "tokyo" (not "tōkyō")
- Korean "서울" → "seoul" (not "sŏul")

Input ($lineCount lines):
$text

Output MUST be a JSON array with EXACTLY $lineCount strings using ONLY simple ASCII characters."""
                            }

                            "Transcribed" -> {
                                """Transcribe/transliterate the following $lineCount lines phonetically into $targetLanguage script.

CRITICAL REQUIREMENTS:
- Convert the SOUND/PRONUNCIATION of the original text into $targetLanguage script
- DO NOT translate the meaning - only represent how the original words SOUND
- Use the native script of $targetLanguage (e.g., Devanagari for Hindi, Hangul for Korean, etc.)
- Preserve the original pronunciation as closely as possible in the target script
- Keep punctuation and formatting
- Preserve line-by-line structure exactly
- If text is already in $targetLanguage script, return it UNCHANGED

Examples:
- Japanese "こんにちは" to Hindi → "कोन्निचिवा" (phonetic, not translation)
- English "Hello" to Hindi → "हेलो" (phonetic)
- Korean "안녕하세요" to Hindi → "अन्न्योंग हासेयो" (phonetic)

Input ($lineCount lines):
$text

Output MUST be a JSON array with EXACTLY $lineCount strings in $targetLanguage script."""
                            }

                            else -> {
                                """Translate the following $lineCount lines to $targetLanguage.

IMPORTANT:
- Provide natural, accurate translation
- Maintain poetic flow and meaning
- Keep punctuation appropriate for target language
- Preserve line-by-line structure exactly
- For song lyrics, prioritize singability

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
                    var strippedReasoningEffort = false
                    var responseBody: String? = null
                    while (responseBody == null) {
                        val jsonBody =
                            JSONObject().apply {
                                if (model.isNotBlank()) {
                                    put("model", model)
                                }
                                put("messages", messages)
                                put("temperature", 0.3) // Lower temperature for more consistent output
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

                        try {
                            responseBody = client.newCall(request).awaitTranslationBody()
                                ?: throw TranslationRequestException(null, null, "Translation response is empty")
                        } catch (e: TranslationRequestException) {
                            if (injectedGeminiReasoning && e.httpStatusCode == 400) {
                                strippedReasoningEffort = true
                                continue
                            }
                            throw e
                        }
                    }

                    val jsonResponse = JSONObject(responseBody)
                    val choices = jsonResponse.optJSONArray("choices")
                    if (choices != null && choices.length() > 0) {
                        val message = choices.getJSONObject(0).optJSONObject("message")
                        var content = message?.optString("content")?.trim()

                        if (!content.isNullOrBlank()) {
                            // Enhanced JSON extraction with multiple fallback strategies
                            var translatedLines: List<String>? = null

                            // Strategy 1: Try direct JSON parsing
                            try {
                                val jsonArray = JSONArray(content)
                                translatedLines = (0 until jsonArray.length()).map { jsonArray.optString(it) }
                            } catch (e: Exception) {
                                // Strategy 2: Extract JSON from markdown code blocks
                                content = content.replace("```json", "").replace("```", "").trim()

                                try {
                                    val jsonArray = JSONArray(content)
                                    translatedLines = (0 until jsonArray.length()).map { jsonArray.optString(it) }
                                } catch (e2: Exception) {
                                    // Strategy 3: Find first [ and last ]
                                    val startIdx = content.indexOf('[')
                                    val endIdx = content.lastIndexOf(']')

                                    if (startIdx != -1 && endIdx != -1 && endIdx > startIdx) {
                                        val jsonString = content.substring(startIdx, endIdx + 1)
                                        try {
                                            val jsonArray = JSONArray(jsonString)
                                            translatedLines = (0 until jsonArray.length()).map { jsonArray.optString(it) }
                                        } catch (e3: Exception) {
                                            // Strategy 4: Manual line-by-line parsing as last resort
                                            translatedLines =
                                                content
                                                    .lines()
                                                    .filter { it.trim().isNotEmpty() }
                                                    .map { it.trim().removeSurrounding("\"").removeSurrounding("'") }
                                        }
                                    }
                                }
                            }

                            if (translatedLines != null) {
                                return@withContext Result.success(
                                    alignProviderTranslationLines(translatedLines, lineCount, strictLineCount),
                                )
                            }
                        }
                    }
                    throw TranslationRequestException(null, null, "Translation response is invalid")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val failure = e.asTranslationRequestException()
                    if (failure.httpStatusCode != null && !isRetryableOpenRouterStatus(failure.httpStatusCode)) {
                        return@withContext Result.failure(failure)
                    }
                    lastFailure = failure
                }
                currentAttempt++
                if (currentAttempt < maxRetries) delay(1000L * currentAttempt)
            }
            return@withContext Result.failure(
                lastFailure ?: TranslationRequestException(null, null, "Max retries exceeded"),
            )
        }
}
