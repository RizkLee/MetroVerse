/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.utils

import android.content.SharedPreferences
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.strategy.ClientFailureKind
import com.metrolist.innertubex.extraction.strategy.ClientHealthScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClientHealthTrackerTest {
    @Test
    fun `consecutive failures trigger cooldown and success restores positive health`() {
        var clockMs = 10_000L
        val scope = ClientHealthScope.from(ContentHints(), authenticated = false)
        val tracker = ClientHealthTracker(
            nowMs = { clockMs },
            accountFingerprint = { "|false" },
            networkScopeProvider = { "wifi:validated" },
        )

        tracker.recordFailure("WEB_REMIX", ClientFailureKind.PLAYABILITY, scope)
        assertEquals(1, tracker.health("WEB_REMIX", scope).consecutiveFailures)
        assertNull(tracker.health("WEB_REMIX", scope).cooldownUntilMs)
        assertFalse("WEB_REMIX" in tracker.clientsInCooldown(scope))

        tracker.recordFailure("WEB_REMIX", ClientFailureKind.PLAYABILITY, scope)
        assertEquals(2, tracker.health("WEB_REMIX", scope).consecutiveFailures)
        assertEquals(clockMs + ClientHealthTracker.DEFAULT_COOLDOWN_MS, tracker.health("WEB_REMIX", scope).cooldownUntilMs)
        assertTrue("WEB_REMIX" in tracker.clientsInCooldown(scope))
        assertTrue(tracker.scoreAdjustment("WEB_REMIX", scope) < -ClientHealthTracker.COOLDOWN_PENALTY)

        tracker.recordSuccess("WEB_REMIX", scope)
        assertEquals(0, tracker.health("WEB_REMIX", scope).consecutiveFailures)
        assertNull(tracker.health("WEB_REMIX", scope).cooldownUntilMs)
        assertFalse("WEB_REMIX" in tracker.clientsInCooldown(scope))
        assertEquals(ClientHealthTracker.SUCCESS_BONUS, tracker.scoreAdjustment("WEB_REMIX", scope))
    }

    @Test
    fun `forbidden failure puts client on extended cooldown and persists across instances`() {
        var clockMs = 50_000L
        var account = "acct-1|true"
        val prefs = InMemorySharedPreferences()
        val scope = ClientHealthScope.from(ContentHints(isExplicit = true), authenticated = true)

        val writer = ClientHealthTracker(
            preferences = prefs,
            nowMs = { clockMs },
            accountFingerprint = { account },
            networkScopeProvider = { "wifi:validated" },
            persistenceEnabled = true,
        )
        writer.recordFailure("ANDROID_VR", ClientFailureKind.MEDIA_FORBIDDEN, scope)
        assertEquals(
            clockMs + ClientHealthTracker.FORBIDDEN_COOLDOWN_MS,
            writer.health("ANDROID_VR", scope).cooldownUntilMs,
        )

        val reloaded = ClientHealthTracker(
            preferences = prefs,
            nowMs = { clockMs },
            accountFingerprint = { account },
            networkScopeProvider = { "wifi:validated" },
            persistenceEnabled = true,
        )
        assertEquals(1, reloaded.health("ANDROID_VR", scope).failures)
        assertTrue(reloaded.scoreAdjustment("ANDROID_VR", scope) < 0)

        // Switching account isolates health state cleanly
        account = "acct-2|true"
        assertEquals(0, reloaded.health("ANDROID_VR", scope).failures)
        assertEquals(0, reloaded.scoreAdjustment("ANDROID_VR", scope))
    }

    @Test
    fun `storage write failure retains health in memory across trackers and retries later`() {
        var clockMs = 100_000L
        val prefs = InMemorySharedPreferences()
        val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val scope = ClientHealthScope.from(ContentHints(), authenticated = false)
            prefs.failCommit = true

            val writer = ClientHealthTracker(
                preferences = prefs,
                nowMs = { clockMs },
                accountFingerprint = { "acct|true" },
                networkScopeProvider = { "wifi:validated" },
                persistenceEnabled = true,
                writeScope = syncScope,
            )
            writer.recordFailure("WEB_REMIX", ClientFailureKind.PLAYABILITY, scope)
            assertEquals(1, writer.health("WEB_REMIX", scope).consecutiveFailures)

            // Failed write must still preserve the snapshot in memory for sibling trackers
            val sibling = ClientHealthTracker(
                preferences = prefs,
                nowMs = { clockMs },
                accountFingerprint = { "acct|true" },
                networkScopeProvider = { "wifi:validated" },
                persistenceEnabled = true,
                writeScope = syncScope,
            )
            assertEquals(1, sibling.health("WEB_REMIX", scope).consecutiveFailures)
            assertNull(prefs.getString("snapshot", null))

            // Once storage recovers, the next update persists and remains available on reload
            prefs.failCommit = false
            clockMs += 1_000L
            sibling.recordFailure("WEB_REMIX", ClientFailureKind.PLAYABILITY, scope)
            assertEquals(2, sibling.health("WEB_REMIX", scope).consecutiveFailures)
            assertTrue("WEB_REMIX" in sibling.clientsInCooldown(scope))
            assertTrue(prefs.getString("snapshot", null)?.isNotBlank() == true)

            val reloaded = ClientHealthTracker(
                preferences = prefs,
                nowMs = { clockMs },
                accountFingerprint = { "acct|true" },
                networkScopeProvider = { "wifi:validated" },
                persistenceEnabled = true,
                writeScope = syncScope,
            )
            assertEquals(2, reloaded.health("WEB_REMIX", scope).consecutiveFailures)
            assertTrue("WEB_REMIX" in reloaded.clientsInCooldown(scope))
        } finally {
            syncScope.cancel()
        }
    }

    @Test
    fun `throwing storage read and write safely retain in-memory health`() {
        val prefs = InMemorySharedPreferences().apply {
            throwOnWrite = IllegalStateException("disk full")
        }
        val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val scope = ClientHealthScope.from(ContentHints(), authenticated = false)
            val tracker = ClientHealthTracker(
                preferences = prefs,
                nowMs = { 5_000L },
                accountFingerprint = { "acct|false" },
                networkScopeProvider = { "wifi:validated" },
                persistenceEnabled = true,
                writeScope = syncScope,
            )
            tracker.recordSuccess("ANDROID_VR", scope)
            assertEquals(1, tracker.health("ANDROID_VR", scope).successes)

            prefs.throwOnRead = IllegalStateException("corrupt read")
            tracker.recordSuccess("ANDROID_VR", scope)
            assertEquals(2, tracker.health("ANDROID_VR", scope).successes)
        } finally {
            syncScope.cancel()
        }
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()
        var failCommit: Boolean = false
        var throwOnWrite: RuntimeException? = null
        var throwOnRead: RuntimeException? = null

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)
        override fun getString(key: String?, defValue: String?): String? {
            throwOnRead?.let { throw it }
            return (data[key] as? String) ?: defValue
        }
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = Editor()
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        private inner class Editor : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = this
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = this
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = this
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = this
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = this
            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = null
            }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
            override fun commit(): Boolean {
                throwOnWrite?.let { throw it }
                if (failCommit) return false
                if (clearAll) data.clear()
                pending.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
                return true
            }
            override fun apply() {
                commit()
            }
        }
    }
}
