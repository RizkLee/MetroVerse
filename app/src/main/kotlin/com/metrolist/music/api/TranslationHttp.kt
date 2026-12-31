/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.api

import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal suspend fun Call.awaitTranslationBody(): String? = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            try {
                val body = response.use {
                    if (!continuation.isActive) return
                    if (!it.isSuccessful) {
                        throw TranslationRequestException(
                            httpStatusCode = it.code,
                            retryAfterMs = parseTranslationRetryAfter(it.header("Retry-After")),
                            message = "Translation request failed (HTTP ${it.code})",
                        )
                    }
                    // Keep cancellation attached until the body is consumed, not just until
                    // headers arrive. Some providers take much longer to send the body.
                    it.body.string()
                }
                continuation.resume(body)
            } catch (e: Exception) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }
        }
    })
}

internal fun parseTranslationRetryAfter(
    value: String?,
    nowMs: Long = System.currentTimeMillis(),
): Long? {
    val header = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (header.all { it in '0'..'9' }) {
        val seconds = header.toLongOrNull() ?: return Long.MAX_VALUE
        return if (seconds > Long.MAX_VALUE / 1_000L) Long.MAX_VALUE else seconds * 1_000L
    }

    val retryAtMs = try {
        ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
    } catch (_: Exception) {
        return null
    }
    if (retryAtMs <= nowMs) return 0L
    return try {
        Math.subtractExact(retryAtMs, nowMs)
    } catch (_: ArithmeticException) {
        Long.MAX_VALUE
    }
}

internal fun alignProviderTranslationLines(
    translatedLines: List<String>,
    expectedLineCount: Int,
    strictLineCount: Boolean,
): List<String> {
    if (strictLineCount && translatedLines.size != expectedLineCount) {
        throw TranslationRequestException(
            httpStatusCode = null,
            retryAfterMs = null,
            message = "Translation response line count mismatch",
        )
    }
    return when {
        translatedLines.size == expectedLineCount -> translatedLines
        translatedLines.size > expectedLineCount -> translatedLines.take(expectedLineCount)
        else -> translatedLines + List(expectedLineCount - translatedLines.size) { "" }
    }
}

internal fun Exception.asTranslationRequestException(): TranslationRequestException =
    this as? TranslationRequestException ?: TranslationRequestException(
        httpStatusCode = null,
        retryAfterMs = null,
        message = "Translation request failed",
        cause = this,
    )

internal fun isRetryableOpenRouterStatus(statusCode: Int?): Boolean =
    statusCode == 408 || (statusCode != null && statusCode in 500..599)

internal fun isRetryableStreamingStatus(statusCode: Int?): Boolean =
    statusCode == 408 || statusCode == 429 || (statusCode != null && statusCode in 500..599)

internal fun computeStreamingRetryDelayMs(
    attempt: Int,
    statusCode: Int?,
    retryAfterMs: Long?,
): Long =
    if (statusCode == 429) {
        retryAfterMs?.coerceIn(500L, 8_000L) ?: (2_000L * attempt).coerceAtMost(6_000L)
    } else {
        (1_000L * attempt).coerceAtMost(4_000L)
    }

internal fun extractStreamingErrorMessage(
    rawBody: String?,
    statusCode: Int,
    statusMessage: String? = null,
): String {
    val fallback = buildString {
        append("HTTP ")
        append(statusCode)
        if (!statusMessage.isNullOrBlank()) {
            append(": ")
            append(statusMessage)
        }
    }
    val trimmed = rawBody?.trim().orEmpty()
    if (trimmed.isEmpty()) return fallback
    val structured = runCatching {
        when {
            trimmed.startsWith("{") ->
                JSONObject(trimmed).optJSONObject("error")?.optString("message")
            trimmed.startsWith("[") -> {
                val arr = JSONArray(trimmed)
                (0 until arr.length())
                    .asSequence()
                    .mapNotNull { arr.optJSONObject(it)?.optJSONObject("error")?.optString("message") }
                    .firstOrNull { it.isNotBlank() }
            }
            else -> null
        }
    }.getOrNull()
    return structured?.takeIf { it.isNotBlank() } ?: fallback
}
