/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.utils

import coil3.disk.DiskCache
import okio.Path

class ResizableImageDiskCache(
    override val directory: Path,
    maxSizeBytes: Long,
    private val lowPriorityDirectory: Path? = null,
    private val isLowPriorityKey: (String) -> Boolean = { false },
    private val maxLowPriorityFraction: Double = 0.35,
) : DiskCache {
    private val lock = Any()
    private var requestedSize = maxSizeBytes.also { require(it >= 0) }
    private var activeHandles = 0
    private var closed = false
    private var delegate = createCache(directory, requestedSize)
    private var lowPriorityDelegate = createLowPriorityCacheIfEnabled()

    private fun createCache(
        dir: Path,
        budgetBytes: Long,
    ): DiskCache {
        val effectiveBudget = budgetBytes.coerceAtLeast(1L)
        val builder = DiskCache.Builder().directory(dir).maxSizeBytes(effectiveBudget)
        val cache = builder.build()
        if (budgetBytes == 0L) {
            cache.clear()
        } else if (cache.size > effectiveBudget) {
            // Coil trims a loaded journal on shutdown, not when it first reads the smaller budget.
            cache.shutdown()
            return builder.build()
        }
        return cache
    }

    private fun computeLowPriorityCap(totalMaxBytes: Long): Long {
        if (lowPriorityDirectory == null || totalMaxBytes <= 0L || maxLowPriorityFraction <= 0.0) return 0L
        return (totalMaxBytes.toDouble() * maxLowPriorityFraction).toLong().coerceIn(0L, totalMaxBytes)
    }

    private fun computeLowPriorityTarget(
        totalMaxBytes: Long,
        primaryUsedBytes: Long,
    ): Long {
        val cap = computeLowPriorityCap(totalMaxBytes)
        if (cap <= 0L) return 0L
        val remaining = (totalMaxBytes - primaryUsedBytes).coerceAtLeast(0L)
        return minOf(cap, remaining)
    }

    private fun createLowPriorityCacheIfEnabled(): DiskCache? {
        val dir = lowPriorityDirectory ?: return null
        val target = computeLowPriorityTarget(requestedSize, delegate.size)
        return createCache(dir, target)
    }

    override val fileSystem get() = synchronized(lock) { delegate.fileSystem }
    override val size
        get() =
            synchronized(lock) {
                delegate.size + (lowPriorityDelegate?.size ?: 0L)
            }
    override val maxSize get() = synchronized(lock) { requestedSize }

    fun resize(maxSizeBytes: Long) =
        synchronized(lock) {
            require(maxSizeBytes >= 0)
            check(!closed)
            requestedSize = maxSizeBytes
            applyPendingSize(forceRebalance = true)
        }

    private fun applyPendingSize(forceRebalance: Boolean = false) {
        // Open Coil snapshots/editors own files; never reopen their directory until they finish.
        if (closed || activeHandles != 0) return

        var primaryResized = false
        if (delegate.maxSize != requestedSize.coerceAtLeast(1L)) {
            delegate.shutdown()
            delegate = createCache(directory, requestedSize)
            primaryResized = true
        }
        if (requestedSize == 0L) {
            delegate.clear()
            lowPriorityDelegate?.clear()
            return
        }

        val lowDir = lowPriorityDirectory ?: return
        val lowDelegate = lowPriorityDelegate ?: createLowPriorityCacheIfEnabled()?.also { lowPriorityDelegate = it } ?: return
        val primarySize = delegate.size
        val lowSize = lowDelegate.size
        val targetLow = computeLowPriorityTarget(requestedSize, primarySize)
        val cap = computeLowPriorityCap(requestedSize)
        val hysteresisBytes = maxOf(cap / 8L, 1024L)

        if (targetLow == 0L) {
            if (lowSize > 0L || lowDelegate.maxSize != 1L) {
                lowDelegate.clear()
                lowDelegate.shutdown()
                lowPriorityDelegate = createCache(lowDir, 0L)
            }
            return
        }

        val overflowing = primarySize + lowSize > requestedSize
        val needsShrink = overflowing || lowSize > targetLow || (primaryResized && lowDelegate.maxSize > targetLow)
        val needsGrow = forceRebalance && lowDelegate.maxSize + hysteresisBytes <= targetLow
        if (needsShrink || needsGrow) {
            lowDelegate.shutdown()
            lowPriorityDelegate = createCache(lowDir, targetLow)
        }
    }

    private fun canOpen() = !closed && requestedSize > 0L && delegate.maxSize == requestedSize

    override fun openSnapshot(key: String): DiskCache.Snapshot? =
        synchronized(lock) {
            if (!canOpen()) return@synchronized null
            val lowDelegate = lowPriorityDelegate
            val preferLow = lowDelegate != null && isLowPriorityKey(key)
            val hit =
                if (preferLow) {
                    lowDelegate.openSnapshot(key) ?: delegate.openSnapshot(key)
                } else {
                    delegate.openSnapshot(key) ?: lowDelegate?.openSnapshot(key)
                }
            hit?.let(::Snapshot)
        }

    override fun openEditor(key: String): DiskCache.Editor? =
        synchronized(lock) {
            if (!canOpen()) return@synchronized null
            val lowDelegate = lowPriorityDelegate
            if (lowDelegate != null && isLowPriorityKey(key)) {
                val targetLow = computeLowPriorityTarget(requestedSize, delegate.size)
                if (targetLow <= 0L) return@synchronized null
                lowDelegate.openEditor(key)?.let(::Editor)
            } else {
                delegate.openEditor(key)?.let(::Editor)
            }
        }

    override fun remove(key: String): Boolean =
        synchronized(lock) {
            if (closed) return@synchronized false
            val removedPrimary = delegate.remove(key)
            val removedLow = lowPriorityDelegate?.remove(key) ?: false
            removedPrimary || removedLow
        }

    override fun clear() {
        synchronized(lock) {
            check(!closed)
            delegate.clear()
            lowPriorityDelegate?.clear()
        }
    }

    override fun shutdown() =
        synchronized(lock) {
            if (!closed) {
                closed = true
                delegate.shutdown()
                lowPriorityDelegate?.shutdown()
            }
        }

    private inner class Snapshot(
        private val snapshot: DiskCache.Snapshot,
    ) : DiskCache.Snapshot {
        private var finished = false

        init {
            activeHandles++
        }

        override val metadata get() = snapshot.metadata
        override val data get() = snapshot.data

        override fun close() =
            synchronized(lock) {
                if (!finished) {
                    finished = true
                    try {
                        snapshot.close()
                    } finally {
                        activeHandles--
                        applyPendingSize()
                    }
                }
            }

        override fun closeAndOpenEditor(): DiskCache.Editor? =
            synchronized(lock) {
                if (finished) return@synchronized null
                finished = true
                try {
                    snapshot.closeAndOpenEditor()?.let(::Editor)
                } finally {
                    activeHandles--
                    applyPendingSize()
                }
            }
    }

    private inner class Editor(
        private val editor: DiskCache.Editor,
    ) : DiskCache.Editor {
        private var finished = false

        init {
            activeHandles++
        }

        override val metadata get() = editor.metadata
        override val data get() = editor.data

        private fun <T> finish(block: () -> T): T =
            synchronized(lock) {
                check(!finished)
                finished = true
                try {
                    block()
                } finally {
                    activeHandles--
                    applyPendingSize()
                }
            }

        override fun commit() = finish { editor.commit() }

        override fun abort() = finish { editor.abort() }

        override fun commitAndOpenSnapshot(): DiskCache.Snapshot? = finish { editor.commitAndOpenSnapshot()?.let(::Snapshot) }
    }
}
