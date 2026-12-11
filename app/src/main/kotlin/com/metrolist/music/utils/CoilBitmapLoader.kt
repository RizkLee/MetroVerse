/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import coil3.imageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.future
import timber.log.Timber
import java.io.IOException

internal const val MAX_DECODE_DIMENSION = 512

internal fun computeDecodeSampleSize(
    srcWidth: Int,
    srcHeight: Int,
    maxDim: Int = MAX_DECODE_DIMENSION,
): Int {
    if (srcWidth <= 0 || srcHeight <= 0 || maxDim <= 0) return 1
    var sampleSize = 1
    while (srcWidth / (sampleSize * 2) >= maxDim && srcHeight / (sampleSize * 2) >= maxDim) {
        sampleSize *= 2
    }
    if (maxOf(srcWidth / sampleSize, srcHeight / sampleSize) > maxDim * 2) {
        sampleSize *= 2
    }
    return sampleSize
}

class CoilBitmapLoader(
    private val context: Context,
    private val scope: CoroutineScope,
) : BitmapLoader {
    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    private fun createFallbackBitmap(): Bitmap = createBitmap(64, 64)

    private fun Bitmap.createIndependentCopy(): Bitmap {
        if (isRecycled) return createFallbackBitmap()
        return try {
            val copy = createBitmap(width, height)
            val canvas = android.graphics.Canvas(copy)
            canvas.drawBitmap(this, 0f, 0f, null)
            copy
        } catch (e: Exception) {
            Timber.tag("CoilBitmapLoader").w(e, "Failed to create independent copy")
            createFallbackBitmap()
        }
    }

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = computeDecodeSampleSize(bounds.outWidth, bounds.outHeight)
                }
                val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size, decodeOpts)
                bitmap?.createIndependentCopy() ?: createFallbackBitmap()
            } catch (e: Exception) {
                Timber.tag("CoilBitmapLoader").w(e, "Failed to decode bitmap data")
                createFallbackBitmap()
            }
        }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            val request =
                ImageRequest
                    .Builder(context)
                    .data(uri)
                    .size(MAX_DECODE_DIMENSION, MAX_DECODE_DIMENSION)
                    .allowHardware(false)
                    .build()

            when (val result = context.imageLoader.execute(request)) {
                is ErrorResult -> {
                    Timber.tag("CoilBitmapLoader").w(result.throwable, "Failed to load artwork from uri")
                    throw IOException("Failed to load artwork from uri", result.throwable)
                }

                is SuccessResult -> {
                    try {
                        val bitmap = result.image.toBitmap()
                        bitmap.createIndependentCopy()
                    } catch (e: Exception) {
                        Timber.tag("CoilBitmapLoader").w(e, "Failed to convert image to bitmap")
                        throw IOException("Failed to convert image to bitmap", e)
                    }
                }
            }
        }

    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap>? {
        metadata.artworkData?.let { return decodeBitmap(it) }
        val artworkUri = metadata.artworkUri ?: metadata.extras?.getString("artwork_uri")?.toUri() ?: return null
        return loadBitmap(artworkUri)
    }
}
