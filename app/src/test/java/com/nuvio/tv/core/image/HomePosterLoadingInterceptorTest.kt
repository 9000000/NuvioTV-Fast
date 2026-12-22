package com.nuvio.tv.core.image

import com.nuvio.tv.ui.screens.home.computeProgressiveWarmupMemoryRows
import com.nuvio.tv.ui.screens.home.computeProgressiveWarmupRows
import com.nuvio.tv.ui.screens.home.computeWarmupItemIndices
import com.nuvio.tv.ui.screens.home.homeWarmupFocusWaitMs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePosterLoadingInterceptorTest {

    @Test
    fun `homePosterDiskDecodeSlots scales by RAM, lowRam flag, and CPU cores`() {
        val mb = 1024L * 1024L
        assertEquals(2, homePosterDiskDecodeSlots(1024L * mb, lowRamDevice = false, cores = 4))
        assertEquals(2, homePosterDiskDecodeSlots(2048L * mb, lowRamDevice = true, cores = 4))
        assertEquals(2, homePosterDiskDecodeSlots(2048L * mb, lowRamDevice = false, cores = 2))
        // Sony BRAVIA MT5891: 1.90 GB RAM, 4 cores, non-lowRam -> 3 dedicated disk-decode lanes
        assertEquals(3, homePosterDiskDecodeSlots(1945L * mb, lowRamDevice = false, cores = 4))
        assertEquals(4, homePosterDiskDecodeSlots(3072L * mb, lowRamDevice = false, cores = 4))
    }

    @Test
    fun `homeStartCalm holds for min duration and caps at max duration while loading`() {
        assertTrue(homeStartCalm(sinceStartMs = 0L, visibleLoading = false))
        assertTrue(homeStartCalm(sinceStartMs = HOME_START_CALM_MIN_MS - 1L, visibleLoading = false))
        assertFalse(homeStartCalm(sinceStartMs = HOME_START_CALM_MIN_MS, visibleLoading = false))
        assertTrue(homeStartCalm(sinceStartMs = HOME_START_CALM_MIN_MS, visibleLoading = true))
        assertTrue(homeStartCalm(sinceStartMs = HOME_START_CALM_MAX_MS - 1L, visibleLoading = true))
        assertFalse(homeStartCalm(sinceStartMs = HOME_START_CALM_MAX_MS, visibleLoading = true))
    }

    @Test
    fun `homePosterBackgroundLanes shrinks to 1 while scrolling`() {
        assertEquals(2, homePosterBackgroundLanes(lanes = 2, scrolling = false))
        assertEquals(1, homePosterBackgroundLanes(lanes = 2, scrolling = true))
    }

    @Test
    fun `knownDiskKeys evicts cleanly at capacity`() {
        val set = KnownDiskKeys(limit = 2)
        set.add("a")
        set.add("b")
        assertTrue("a" in set && "b" in set)
        set.add("c")
        assertFalse("a" in set)
        assertTrue("c" in set)
    }

    @Test
    fun `posterRequestLocks promotes rank to visible waiter and cleans up`() = runBlocking {
        val locks = PosterRequestLocks()
        val gate = CompletableDeferred<Unit>()
        val seenRanks = mutableListOf<Pair<Int, Boolean>>()

        val first = async {
            locks.run(
                key = "poster1",
                waiter = object : PosterWaiter {
                    override fun rank() = 5_000
                    override val background = true
                }
            ) { shared ->
                gate.await()
                seenRanks += shared.rank() to shared.background
                "ok"
            }
        }
        val second = async {
            locks.run(
                key = "poster1",
                waiter = object : PosterWaiter {
                    override fun rank() = 0
                    override val background = false
                }
            ) { shared ->
                seenRanks += shared.rank() to shared.background
                "ok"
            }
        }
        // Allow both coroutines to register as waiters before releasing gate
        kotlinx.coroutines.yield()
        gate.complete(Unit)
        assertEquals("ok", first.await())
        assertEquals("ok", second.await())
        assertTrue(seenRanks.any { it.first == 0 && !it.second })
    }

    @Test
    fun `savedImageDecision enforces 7-day floor on immutable hosts and respects interval elsewhere`() {
        val day = 24L * 60L * 60L * 1000L
        val now = 100L * day
        val tmdb = "https://image.tmdb.org/t/p/w500/abc.jpg"
        val rpdb = "https://api.ratingposterdb.com/t0-free-rpdb/imdb/poster-default/tt123456.jpg"

        // Immutable host ignores EVERY_START and stays fresh for 7 days
        assertEquals(
            SavedImageDecision.Fresh,
            savedImageDecision(tmdb, now - 2L * day, now, PosterUpdateInterval.EVERY_START, startMillis = now)
        )
        assertEquals(
            SavedImageDecision.ServerRule,
            savedImageDecision(tmdb, now - 8L * day, now, PosterUpdateInterval.EVERY_START, startMillis = now)
        )

        // Non-immutable host obeys EVERY_START / DAILY / WEEKLY / MONTHLY
        assertEquals(
            SavedImageDecision.Check,
            savedImageDecision(rpdb, now - 1000L, now, PosterUpdateInterval.EVERY_START, startMillis = now)
        )
        assertEquals(
            SavedImageDecision.Fresh,
            savedImageDecision(rpdb, now + 1000L, now + 2000L, PosterUpdateInterval.EVERY_START, startMillis = now)
        )
        assertEquals(
            SavedImageDecision.Fresh,
            savedImageDecision(rpdb, now - 12L * 3600_000L, now, PosterUpdateInterval.DAILY, startMillis = now)
        )
        assertEquals(
            SavedImageDecision.Check,
            savedImageDecision(rpdb, now - 2L * day, now, PosterUpdateInterval.DAILY, startMillis = now)
        )
        assertEquals(
            SavedImageDecision.Fresh,
            savedImageDecision(rpdb, now - 10L * day, now, PosterUpdateInterval.MONTHLY, startMillis = now)
        )
        assertEquals(
            SavedImageDecision.Check,
            savedImageDecision(rpdb, now - 31L * day, now, PosterUpdateInterval.MONTHLY, startMillis = now)
        )
    }

    @Test
    fun `posterUpdateState restarts only after 1 hour away`() {
        val state = PosterUpdateState()
        state.started(nowMillis = 1_000L, nowElapsedMs = 100L)
        state.wentAway(nowMillis = 2_000L)
        state.cameBack(nowMillis = 2_000L + POSTER_UPDATES_AWAY_RESTART_MS - 1L, nowElapsedMs = 500L)
        assertEquals(1_000L, state.startMillis)
        assertEquals(100L, state.startElapsedMs)

        state.wentAway(nowMillis = 3_000L)
        state.cameBack(nowMillis = 3_000L + POSTER_UPDATES_AWAY_RESTART_MS, nowElapsedMs = 900L)
        assertEquals(3_000L + POSTER_UPDATES_AWAY_RESTART_MS, state.startMillis)
        assertEquals(900L, state.startElapsedMs)
    }

    @Test
    fun `warmup helpers order visible rows first and bias memory rows by scroll direction`() {
        assertEquals(listOf(1, 2, 3, 0, 4), computeProgressiveWarmupRows(totalRows = 5, firstVisible = 1, lastVisible = 2))
        assertEquals(setOf(1, 2, 3), computeProgressiveWarmupMemoryRows(totalRows = 5, firstVisible = 1, lastVisible = 2, previousFirst = 0, aheadRows = 1))
        assertEquals(setOf(1, 2, 0), computeProgressiveWarmupMemoryRows(totalRows = 5, firstVisible = 1, lastVisible = 2, previousFirst = 2, aheadRows = 1))
        assertEquals(listOf(4, 1, 5, 0, 6), computeWarmupItemIndices(itemCount = 10, onScreen = true, firstVisible = 2, lastVisible = 3, focusedIndex = 2, screenColumns = 4, screensAhead = 2).take(5))
        assertEquals(300L, homeWarmupFocusWaitMs(500L))
        assertEquals(0L, homeWarmupFocusWaitMs(800L))
    }
}
