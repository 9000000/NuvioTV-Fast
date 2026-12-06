package com.nuvio.tv.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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

        val shadow = ShadowCopyDataStore(
            delegate = fake,
            fileName = "layout_settings",
            scope = this,
            shadowWriter = { _, _ -> writeCount.incrementAndGet() },
            debounceMs = 100L,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )

        // Simulate 20 concurrent cold-start subscriptions reading .data
        repeat(20) { shadow.data.first() }
        advanceUntilIdle()

        assertEquals(1, writeCount.get())
    }

    @Test
    fun shadowCopyDataStore_coalescesRapidEditsIntoSingleShadowWrite() = runTest {
        val key = intPreferencesKey("counter")
        val fake = FakeDataStore()
        val writeCount = AtomicInteger(0)
        var lastWrittenValue: Int? = null

        val shadow = ShadowCopyDataStore(
            delegate = fake,
            fileName = "watch_progress",
            scope = backgroundScope,
            shadowWriter = { _, prefs ->
                writeCount.incrementAndGet()
                lastWrittenValue = prefs[key]
            },
            debounceMs = 200L,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )

        repeat(5) { idx ->
            shadow.edit { it[key] = idx + 1 }
            advanceTimeBy(50L)
        }
        advanceTimeBy(250L)
        advanceUntilIdle()

        assertEquals(1, writeCount.get())
        assertEquals(5, lastWrittenValue)
    }
}
