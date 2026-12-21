package com.nuvio.tv.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class Phase3StoragePerfTest {

    private class FakeDataStore(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
        private val flow = MutableStateFlow(initial)
        override val data: Flow<Preferences> = flow
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val next = transform(flow.value)
            flow.value = next
            return next
        }
    }

    @Test
    fun shadowCopyDataStore_schedulesInitialBackupOnceAcrossConcurrentReaders() = runTest {
        val key = stringPreferencesKey("k")
        val initial = preferencesOf(key to "v")
        val fake = FakeDataStore(initial)
        val writeCount = AtomicInteger(0)
        val factory = mockk<ProfileDataStoreFactory>()
        every { factory.writeShadowCopy("layout_settings", true) } answers {
            writeCount.incrementAndGet()
            true
        }

        val shadow = ShadowCopyDataStore(
            delegate = fake,
            fileName = "layout_settings",
            scope = this,
            factory = factory
        )

        // Simulate 20 concurrent cold-start subscriptions reading .data
        repeat(20) { shadow.data.first() }
        advanceUntilIdle()

        assertEquals(1, writeCount.get())
    }

    @Test
    fun shadowCopyDataStore_skipsRedundantShadowWritesForUnchangedEdits() = runTest {
        val key = intPreferencesKey("counter")
        val fake = FakeDataStore(preferencesOf(key to 1))
        val writeCount = AtomicInteger(0)
        val factory = mockk<ProfileDataStoreFactory>()
        every { factory.writeShadowCopy("watch_progress", any()) } answers {
            writeCount.incrementAndGet()
            true
        }

        val shadow = ShadowCopyDataStore(
            delegate = fake,
            fileName = "watch_progress",
            scope = this,
            factory = factory
        )

        // First read seeds shadow copy once (skipIfUpToDate = true).
        shadow.data.first()
        advanceUntilIdle()

        // Repeated no-op edits must not trigger extra disk writes once shadowWritten == true.
        repeat(5) {
            shadow.edit { it[key] = 1 }
        }
        advanceUntilIdle()

        assertEquals(1, writeCount.get())
    }
}
