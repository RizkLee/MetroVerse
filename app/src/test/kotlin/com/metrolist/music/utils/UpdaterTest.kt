/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.utils

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test
    fun `release asset parser accepts current foss and gms names`() {
        assertEquals(
            ParsedReleaseAssetName("v0.5.3", "foss"),
            parseReleaseAssetName("MetroVerse-v0.5.3-foss.apk"),
        )
        assertEquals(
            ParsedReleaseAssetName("v0.5.3", "gms"),
            parseReleaseAssetName("MetroVerse-v0.5.3-gms.apk"),
        )
    }

    @Test
    fun `release asset parser rejects removed or unrelated variants`() {
        assertNull(parseReleaseAssetName("MetroVerse-v0.5.3-izzy.apk"))
        assertNull(parseReleaseAssetName("another-app-v0.5.3-foss.apk"))
        assertNull(parseReleaseAssetName("MetroVerse-v0.5.3-SHA256SUMS.txt"))
    }

    @Test
    fun `updater accepts only published stable releases`() {
        assertTrue(isPublishedStableRelease(draft = false, prerelease = false))
        assertFalse(isPublishedStableRelease(draft = true, prerelease = false))
        assertFalse(isPublishedStableRelease(draft = false, prerelease = true))
    }

    @Test
    fun `checksum parser selects the exact apk`() {
        val expected = "a".repeat(64)
        val checksums =
            """
            ${"b".repeat(64)}  MetroVerse-v0.5.3-gms.apk
            $expected *MetroVerse-v0.5.3-foss.apk
            """.trimIndent()

        assertEquals(
            expected,
            parseSha256Checksum(checksums, "MetroVerse-v0.5.3-foss.apk"),
        )
        assertNull(parseSha256Checksum(checksums, "MetroVerse-v0.5.3-izzy.apk"))
    }

    @Test
    fun `semantic versions compare stable and prerelease tags`() {
        assertTrue(Updater.compareVersions("v0.5.3", "0.4.0") > 0)
        assertTrue(Updater.compareVersions("v1.0.0", "v0.99.99") > 0)
        assertTrue(Updater.compareVersions("v0.5.3", "v0.5.3-rc.1") > 0)
        assertTrue(Updater.compareVersions("v0.5.3-rc.2", "v0.5.3-rc.1") > 0)
        assertEquals(0, Updater.compareVersions("v0.5.3", "0.5.3"))
    }

    @Test
    fun `update availability only accepts newer versions`() {
        assertTrue(Updater.isUpdateAvailable("0.4.0", "v0.5.3"))
        assertFalse(Updater.isUpdateAvailable("0.5.3", "v0.5.3"))
        assertFalse(Updater.isUpdateAvailable("0.6.0", "v0.5.3"))
    }

    @Test
    fun `download progress fraction and file size formatting handle edge cases`() {
        assertNull(computeUpdateDownloadFraction(bytesDownloaded = 100L, totalBytes = 0L))
        assertNull(computeUpdateDownloadFraction(bytesDownloaded = 100L, totalBytes = -5L))
        assertEquals(0f, computeUpdateDownloadFraction(bytesDownloaded = -10L, totalBytes = 100L)!!, 0.0001f)
        assertEquals(0.5f, computeUpdateDownloadFraction(bytesDownloaded = 50L, totalBytes = 100L)!!, 0.0001f)
        assertEquals(1f, computeUpdateDownloadFraction(bytesDownloaded = 150L, totalBytes = 100L)!!, 0.0001f)

        assertEquals("512 B", formatUpdateFileSize(512L))
        assertEquals("2 KB", formatUpdateFileSize(2048L))
        assertEquals("1.5 MB", formatUpdateFileSize(1572864L))
        assertEquals("1.0 MB / 2.0 MB", formatUpdateByteProgress(1048576L, 2097152L))
        assertEquals("2.0 MB / 2.0 MB", formatUpdateByteProgress(3145728L, 2097152L))
        assertEquals("512 KB", formatUpdateByteProgress(512L * 1024L, 0L))
    }

    @Test
    fun `copyAndDigestStream emits initial throttled and final progress with exact checksum`() =
        runBlocking {
            val payload = ByteArray(150_000) { index -> (index % 251).toByte() }
            val expectedDigest =
                MessageDigest
                    .getInstance("SHA-256")
                    .digest(payload)
                    .joinToString("") { "%02x".format(it) }
            val output = ByteArrayOutputStream()
            val progressEvents = mutableListOf<Pair<Long, Long>>()
            var fakeNowMs = 0L

            val actualDigest =
                copyAndDigestStream(
                    input = ByteArrayInputStream(payload),
                    output = output,
                    expectedSize = payload.size.toLong(),
                    minBytesInterval = 64L * 1024L,
                    minTimeIntervalMs = 10_000L,
                    clockMs = { fakeNowMs },
                    onProgress = { downloaded, total ->
                        progressEvents += downloaded to total
                    },
                )

            assertEquals(expectedDigest, actualDigest)
            assertArrayEquals(payload, output.toByteArray())
            assertEquals(0L to payload.size.toLong(), progressEvents.first())
            assertEquals(payload.size.toLong() to payload.size.toLong(), progressEvents.last())
            assertTrue(progressEvents.size >= 3)
            assertTrue(progressEvents.zipWithNext().all { (a, b) -> a.first <= b.first && a.second == b.second })
        }

    @Test
    fun `copyAndDigestStream aborts cleanly when cancelled`() =
        runBlocking {
            val firstRead = CompletableDeferred<Unit>()
            val cancelledInput =
                object : InputStream() {
                    private var reads = 0

                    override fun read(): Int = 1

                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        reads++
                        if (reads == 1) {
                            firstRead.complete(Unit)
                        } else {
                            Thread.sleep(20L)
                        }
                        return len
                    }
                }
            var caughtCancellation = false
            val job =
                launch(Dispatchers.IO) {
                    try {
                        copyAndDigestStream(
                            input = cancelledInput,
                            output = ByteArrayOutputStream(),
                            expectedSize = 50_000_000L,
                        )
                    } catch (_: CancellationException) {
                        caughtCancellation = true
                    }
                }
            firstRead.await()
            job.cancel()
            job.join()
            assertTrue(caughtCancellation)
        }
}
