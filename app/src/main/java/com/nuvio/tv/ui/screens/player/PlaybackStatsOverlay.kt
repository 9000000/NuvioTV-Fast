package com.nuvio.tv.ui.screens.player

import android.content.Context
import android.media.AudioManager
import android.net.TrafficStats
import android.os.Build
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import android.view.Display
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.util.Locale
import kotlin.math.abs

/** Quality judgement for a stats row. NONE = informational, no opinion. */
enum class StatsDot { NONE, GOOD, WARN, BAD }

data class StatsRow(
    val label: String,
    val value: String,
    val dot: StatsDot = StatsDot.NONE,
    val marquee: Boolean = false
)

/** Section a stats row belongs to; declaration order is display order in the HUD. */
enum class StatsGroup(val header: String) {
    PLAYBACK("Playback"),
    SOURCE("Source"),
    VIDEO("Video"),
    AUDIO("Audio"),
    NETWORK("Network"),
    SYSTEM("System")
}

/** A titled group of stats rows, rendered under an eyebrow header + hairline rule. */
data class StatsSection(
    val group: StatsGroup,
    val rows: List<StatsRow>
)

data class PlaybackStatsSample(
    val isExoPlayer: Boolean,
    val engineLabel: String,
    val sections: List<StatsSection>
)

private val STATS_GROUP_BY_LABEL: Map<String, StatsGroup> = buildMap {
    put("Position", StatsGroup.PLAYBACK)
    listOf("Add-on", "Provider", "Server", "File", "Size", "File bitrate")
        .forEach { put(it, StatsGroup.SOURCE) }
    listOf("Video", "HDR", "V bitrate", "Format", "Decoder", "Dropped", "Frame lead", "Display")
        .forEach { put(it, StatsGroup.VIDEO) }
    listOf("Audio", "Underruns", "Route", "A jitter")
        .forEach { put(it, StatsGroup.AUDIO) }
    listOf("Buffer", "Back buffer", "Speed", "Connections", "Requests", "Server latency", "Rate limit", "Hedge", "Load errors", "Loaded", "Rebuffers")
        .forEach { put(it, StatsGroup.NETWORK) }
    listOf("App CPU", "Memory", "CPU clock")
        .forEach { put(it, StatsGroup.SYSTEM) }
}

internal fun buildStatsSections(rows: List<StatsRow>): List<StatsSection> {
    val byGroup = rows.groupBy { STATS_GROUP_BY_LABEL[it.label] ?: StatsGroup.SYSTEM }
    return StatsGroup.entries.mapNotNull { g -> byGroup[g]?.let { StatsSection(g, it) } }
}

internal object PlaybackStatsThresholds {
    const val RECENT_EVENT_WINDOW_MS = 30_000L
    const val BUFFER_GOOD_SECONDS = 10.0
    const val BUFFER_WARN_SECONDS = 3.0
    const val CPU_GOOD_PERCENT = 30
    const val CPU_BAD_PERCENT = 60
    const val HEAP_GOOD_FRACTION = 0.60
    const val HEAP_BAD_FRACTION = 0.85
    const val AUDIO_DRIFT_GOOD_MS = 40L
    const val AUDIO_DRIFT_BAD_MS = 100L
}

private val DotGood = Color(0xFF4CAF50)
private val DotWarn = Color(0xFFFFC107)
private val DotBad = Color(0xFFF44336)

/** Fixed HUD width; toggling stats never changes the player control layout. */
internal val StatsPanelWidth = 380.dp

internal fun memoryRowText(heapUsedMb: Long, heapMaxMb: Long, nativeMb: Long): String =
    "Java $heapUsedMb/$heapMaxMb MB · native $nativeMb MB"

internal fun backBufferKeptText(backBufferMs: Int): String {
    val ms = backBufferMs.coerceAtLeast(0)
    return if (ms % 1000 == 0) "${ms / 1000} s kept" else String.format(Locale.ROOT, "%.1f s kept", ms / 1000.0)
}

@OptIn(UnstableApi::class)
@Composable
fun PlaybackStatsOverlay(
    visible: Boolean,
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var sample by remember { mutableStateOf<PlaybackStatsSample?>(null) }

    LaunchedEffect(visible) {
        if (!visible) {
            sample = null
            return@LaunchedEffect
        }
        val cpuSampler = ProcessCpuSampler()
        val uid = Process.myUid()
        var lastTransferBytes: Long? = null
        var lastUidRxBytes = TrafficStats.getUidRxBytes(uid).takeIf { it >= 0L }
        var lastTickMs = SystemClock.elapsedRealtime()
        var lastDroppedFrames = 0
        var lastDropIncreaseAtMs = 0L
        var lastUnderrunTotal = 0
        var lastUnderrunIncreaseAtMs = 0L

        while (true) {
            val nowMs = SystemClock.elapsedRealtime()
            val player = viewModel.exoPlayer
            val uiState = viewModel.uiState.value
            val runtime = viewModel.getPlaybackStatsRuntimeSnapshot()
            val info = runtime.streamInfo
            val hud = runtime.hudSample
            val streamUrl = viewModel.getCurrentStreamUrl()
            val isExo = uiState.internalPlayerEngine != InternalPlayerEngine.MVP_PLAYER && player != null

            val positionMs = player?.currentPosition?.coerceAtLeast(0L)
                ?: viewModel.playbackTimeline.value.currentPosition
            val durationMs = player?.duration?.takeIf { it > 0L && it != C.TIME_UNSET }
                ?: viewModel.playbackTimeline.value.duration.takeIf { it > 0L }
                ?: 0L
            val bufferedAheadMs = player?.let { (it.bufferedPosition - it.currentPosition).coerceAtLeast(0L) } ?: 0L

            val videoFormat = player?.videoFormat
            val audioFormat = player?.audioFormat
            val counters = runCatching { player?.videoDecoderCounters }.getOrNull()
            val droppedFrames = counters?.droppedBufferCount ?: hud.droppedFrames
            val skippedFrames = counters?.skippedOutputBufferCount ?: 0
            if (droppedFrames > lastDroppedFrames) {
                lastDropIncreaseAtMs = nowMs
            }
            lastDroppedFrames = droppedFrames

            val underrunTotal = hud.audioUnderrunCount + (runtime.nativeAudioUnderruns ?: 0)
            if (underrunTotal > lastUnderrunTotal) {
                lastUnderrunIncreaseAtMs = nowMs
            }
            lastUnderrunTotal = underrunTotal

            val displayInfo = readDisplayInfo(context)
            val nativeMemBytes = viewModel.getPlayerNativeMemoryBytes()
            val transferBytes = hud.transfer.networkBytes.takeIf { hud.transfer.coverage.available }

            val systemMetrics = withContext(Dispatchers.IO) {
                val cpuPct = cpuSampler.samplePercent()
                val elapsedMs = (nowMs - lastTickMs).coerceAtLeast(1L)
                val speedBps = if (transferBytes != null) {
                    val prev = lastTransferBytes
                    lastTransferBytes = transferBytes
                    if (prev != null && transferBytes >= prev) {
                        ((transferBytes - prev) * 8_000.0 / elapsedMs).toLong()
                    } else null
                } else {
                    val curRx = TrafficStats.getUidRxBytes(uid).takeIf { it >= 0L }
                    val prev = lastUidRxBytes
                    lastUidRxBytes = curRx
                    if (curRx != null && prev != null && curRx >= prev) {
                        ((curRx - prev) * 8_000.0 / elapsedMs).toLong()
                    } else null
                }
                lastTickMs = nowMs

                val rt = Runtime.getRuntime()
                val heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
                val heapMaxMb = (rt.maxMemory() / (1024L * 1024L)).coerceAtLeast(1L)
                val nativeMb = (nativeMemBytes ?: Debug.getNativeHeapAllocatedSize()) / (1024L * 1024L)
                val cpuClock = readCpuClockInfo()
                SystemSample(cpuPct, speedBps, heapUsedMb, heapMaxMb, nativeMb, cpuClock)
            }

            val rows = buildList {
                // ── PLAYBACK ──
                val posText = if (durationMs > 0L) {
                    "${formatDurationHms(positionMs)} / ${formatDurationHms(durationMs)}"
                } else {
                    formatDurationHms(positionMs)
                }
                add(StatsRow("Position", posText))

                // ── SOURCE ──
                info.addonName?.takeIf { it.isNotBlank() }?.let {
                    add(StatsRow("Add-on", it))
                }
                val providerHost = extractHost(streamUrl)
                val serverHost = PlaybackConnectionEvents.resolvedHost()
                    ?: hud.transfer.endpoint?.host
                    ?: hud.lastCompletedMediaLoadHost
                    ?: hud.lastLoadHost
                providerHost?.let { add(StatsRow("Provider", it, marquee = it.length > 36)) }
                if (!serverHost.isNullOrBlank() && !serverHost.equals(providerHost, ignoreCase = true)) {
                    add(StatsRow("Server", serverHost, marquee = serverHost.length > 36))
                }
                (info.filename ?: info.streamName)?.takeIf { it.isNotBlank() }?.let {
                    add(StatsRow("File", it, marquee = it.length > 36))
                }
                val sizeBytes = info.fileSize ?: hud.transfer.contentLength ?: viewModel.getCurrentFileSizeBytes()
                sizeBytes?.takeIf { it > 0L }?.let { bytes ->
                    add(StatsRow("Size", formatBytesHuman(bytes)))
                }

                // ── VIDEO ──
                val vWidth = videoFormat?.width?.takeIf { it > 0 } ?: info.videoWidth?.takeIf { it > 0 }
                val vHeight = videoFormat?.height?.takeIf { it > 0 } ?: info.videoHeight?.takeIf { it > 0 }
                val vFps = videoFormat?.frameRate?.takeIf { it > 0f } ?: info.videoFrameRate?.takeIf { it > 0f }
                val vCodecShort = shortVideoCodecName(videoFormat, info.videoCodec)
                val videoParts = listOfNotNull(
                    if (vWidth != null && vHeight != null) "${vWidth}×${vHeight}" else null,
                    vFps?.let { formatFps(it) },
                    vCodecShort
                )
                if (videoParts.isNotEmpty()) {
                    add(StatsRow("Video", videoParts.joinToString(" · ")))
                }
                add(StatsRow("HDR", resolveHdrLabel(videoFormat, uiState.isHdrVideo)))
                val vBitrateBps = videoFormat?.bitrate?.takeIf { it > 0 }?.toLong()
                    ?: info.videoBitrate?.takeIf { it > 0 }?.toLong()
                    ?: info.fileBitrate?.takeIf { it > 0 }?.toLong()
                vBitrateBps?.let { bps ->
                    add(StatsRow("V bitrate", formatStatsBitrate(bps)))
                }
                resolvePixelFormatLabel(videoFormat)?.let { fmt ->
                    add(StatsRow("Format", fmt))
                }
                hud.videoDecoderName?.takeIf { it.isNotBlank() }?.let { dec ->
                    add(StatsRow("Decoder", dec, marquee = dec.length > 36))
                }
                if (isExo) {
                    val dropDot = when {
                        droppedFrames == 0 -> StatsDot.GOOD
                        nowMs - lastDropIncreaseAtMs <= PlaybackStatsThresholds.RECENT_EVENT_WINDOW_MS -> StatsDot.BAD
                        else -> StatsDot.WARN
                    }
                    add(StatsRow("Dropped", "$droppedFrames · skipped $skippedFrames", dot = dropDot))
                    hud.frameProcessingOffsetAvgUs?.let { offsetUs ->
                        val offsetMs = offsetUs / 1000.0
                        val leadDot = when {
                            offsetMs < -10.0 -> StatsDot.BAD
                            offsetMs < 0.0 -> StatsDot.WARN
                            else -> StatsDot.GOOD
                        }
                        add(StatsRow("Frame lead", String.format(Locale.getDefault(), "%.1f ms", offsetMs), dot = leadDot))
                    }
                }
                displayInfo?.let { d ->
                    val modeWord = if (d.modeCount == 1) "mode" else "modes"
                    add(
                        StatsRow(
                            "Display",
                            String.format(Locale.ROOT, "%d×%d · %.3f Hz · %d %s", d.width, d.height, d.refreshHz, d.modeCount, modeWord)
                        )
                    )
                }

                // ── AUDIO ──
                val audioCodecShort = shortAudioCodecName(audioFormat, info.audioCodec)
                val audioCh = audioFormat?.channelCount?.takeIf { it > 0 }
                val audioRateKhz = (audioFormat?.sampleRate?.takeIf { it > 0 } ?: info.audioSampleRate?.takeIf { it > 0 })
                    ?.let { "${it / 1000} kHz" }
                val audioOutputMode = resolveAudioOutputLabel(audioFormat, audioCh)
                val audioParts = listOfNotNull(
                    audioCodecShort,
                    audioCh?.let { "${it}ch" } ?: info.audioChannels,
                    audioRateKhz,
                    audioOutputMode
                )
                if (audioParts.isNotEmpty()) {
                    add(StatsRow("Audio", audioParts.joinToString(" · ")))
                }
                if (isExo) {
                    val nativeU = runtime.nativeAudioUnderruns
                    val underrunText = if (nativeU != null) {
                        "${hud.audioUnderrunCount} · native $nativeU"
                    } else {
                        "${hud.audioUnderrunCount}"
                    }
                    val underrunDot = when {
                        underrunTotal == 0 -> StatsDot.GOOD
                        nowMs - lastUnderrunIncreaseAtMs <= PlaybackStatsThresholds.RECENT_EVENT_WINDOW_MS -> StatsDot.BAD
                        else -> StatsDot.WARN
                    }
                    add(StatsRow("Underruns", underrunText, dot = underrunDot))
                }
                val routeSnap = runtime.audioRoute
                if (routeSnap != null) {
                    val changeWord = if (routeSnap.changeCount == 1) "change" else "changes"
                    add(StatsRow("Route", "${routeSnap.deviceLabel} · ${routeSnap.changeCount} $changeWord"))
                } else {
                    fallbackAudioRouteLabel(context)?.let { label ->
                        add(StatsRow("Route", label))
                    }
                }
                runtime.audioJitter?.let { j ->
                    val jitterDot = when {
                        j.driftMeanAbsMs <= PlaybackStatsThresholds.AUDIO_DRIFT_GOOD_MS -> StatsDot.GOOD
                        j.driftMeanAbsMs <= PlaybackStatsThresholds.AUDIO_DRIFT_BAD_MS -> StatsDot.WARN
                        else -> StatsDot.BAD
                    }
                    add(
                        StatsRow(
                            "A jitter",
                            "drift avg ${j.driftMeanAbsMs} ms/s · max ${j.driftMaxAbsMs} · ${j.events} ev",
                            dot = jitterDot
                        )
                    )
                }

                // ── NETWORK ──
                if (isExo) {
                    val aheadSec = bufferedAheadMs / 1000.0
                    val bufDot = when {
                        aheadSec >= PlaybackStatsThresholds.BUFFER_GOOD_SECONDS -> StatsDot.GOOD
                        aheadSec >= PlaybackStatsThresholds.BUFFER_WARN_SECONDS -> StatsDot.WARN
                        else -> StatsDot.BAD
                    }
                    add(StatsRow("Buffer", String.format(Locale.getDefault(), "%.1f s ahead", aheadSec), dot = bufDot))
                    if (runtime.backBufferMs > 0) {
                        add(StatsRow("Back buffer", backBufferKeptText(runtime.backBufferMs)))
                    }
                }
                val speedText = when {
                    systemMetrics.speedBps == null || systemMetrics.speedBps < 8_000L -> "Idle"
                    else -> formatStatsBitrate(systemMetrics.speedBps)
                }
                add(StatsRow("Speed", speedText))
                if (runtime.useParallelConnections) {
                    val chunkMb = (runtime.parallelChunkSizeKb / 1024).coerceAtLeast(1)
                    add(StatsRow("Connections", "${runtime.parallelConnectionCount} × $chunkMb MB · auto"))
                }
                val inflight = PlaybackConnectionEvents.currentInflight()
                val firstByteMs = PlaybackConnectionEvents.lastFirstByteMs()
                val reqParts = buildList {
                    val maxReq = ParallelRangeDataSource.hudDepthConfigured.takeIf { it > 0 }
                        ?: if (runtime.useParallelConnections) runtime.parallelConnectionCount * 2 else 0
                    if (maxReq > 0) add("$inflight of $maxReq")
                    hud.bandwidthEstimateBps?.takeIf { it > 0L }?.let { add("${formatStatsBitrate(it)} each") }
                    firstByteMs?.let { add("first byte $it ms") }
                }
                if (reqParts.isNotEmpty()) {
                    add(StatsRow("Requests", reqParts.joinToString(" · ")))
                }
                PlaybackConnectionEvents.lastServerLatencyMs()?.let { latMs ->
                    add(StatsRow("Server latency", "$latMs ms"))
                }
                if (ParallelRangeDataSource.hudClampTrips > 0 || ParallelRangeDataSource.hudClampLatched) {
                    val rlDot = if (ParallelRangeDataSource.hudClampLatched) StatsDot.BAD else StatsDot.WARN
                    val depthText = if (ParallelRangeDataSource.hudDepthConfigured > 0) {
                        "depth ${ParallelRangeDataSource.hudDepthCap}/${ParallelRangeDataSource.hudDepthConfigured} · "
                    } else ""
                    add(StatsRow("Rate limit", "${depthText}${ParallelRangeDataSource.hudClampTrips} hits", dot = rlDot))
                }
                val hedgeRestarts = ParallelRangeDataSource.hudHedgeRestarts
                if (hedgeRestarts > 0) {
                    val hedgeDot = if (ParallelRangeDataSource.hudHedgeExhausted) StatsDot.BAD else StatsDot.WARN
                    val word = if (hedgeRestarts == 1) "restart" else "restarts"
                    add(StatsRow("Hedge", "$hedgeRestarts $word", dot = hedgeDot))
                }
                if (hud.loadErrorCount > 0) {
                    add(StatsRow("Load errors", "${hud.loadErrorCount}", dot = StatsDot.BAD))
                }
                if (runtime.rebufferCount > 0) {
                    val totalSec = runtime.rebufferTotalMs / 1000.0
                    val rebDot = if (runtime.rebufferCount >= 3) StatsDot.BAD else StatsDot.WARN
                    add(
                        StatsRow(
                            "Rebuffers",
                            String.format(Locale.getDefault(), "%d (%.1f s total)", runtime.rebufferCount, totalSec),
                            dot = rebDot
                        )
                    )
                }

                // ── SYSTEM ──
                systemMetrics.cpuPercent?.let { cpu ->
                    val cpuDot = when {
                        cpu <= PlaybackStatsThresholds.CPU_GOOD_PERCENT -> StatsDot.GOOD
                        cpu <= PlaybackStatsThresholds.CPU_BAD_PERCENT -> StatsDot.WARN
                        else -> StatsDot.BAD
                    }
                    add(StatsRow("App CPU", "$cpu %", dot = cpuDot))
                }
                val heapFraction = systemMetrics.heapUsedMb.toDouble() / systemMetrics.heapMaxMb.toDouble()
                val memDot = when {
                    heapFraction <= PlaybackStatsThresholds.HEAP_GOOD_FRACTION -> StatsDot.NONE
                    heapFraction <= PlaybackStatsThresholds.HEAP_BAD_FRACTION -> StatsDot.WARN
                    else -> StatsDot.BAD
                }
                add(
                    StatsRow(
                        label = "Memory",
                        value = memoryRowText(systemMetrics.heapUsedMb, systemMetrics.heapMaxMb, systemMetrics.nativeMb),
                        dot = memDot
                    )
                )
                systemMetrics.cpuClock?.let { clk ->
                    val throttled = clk.capGhz != null && clk.maxGhz != null && clk.capGhz < clk.maxGhz * 0.85
                    val clkDot = if (throttled) StatsDot.BAD else StatsDot.GOOD
                    val clkText = if (clk.capGhz != null) {
                        String.format(Locale.getDefault(), "%.2f GHz · cap %.2f GHz", clk.curGhz, clk.capGhz)
                    } else {
                        String.format(Locale.getDefault(), "%.2f GHz", clk.curGhz)
                    }
                    add(StatsRow("CPU clock", clkText, dot = clkDot))
                }
            }

            sample = PlaybackStatsSample(
                isExoPlayer = isExo,
                engineLabel = info.playerEngine ?: if (isExo) "ExoPlayer" else "MPV",
                sections = buildStatsSections(rows)
            )
            delay(1_000L)
        }
    }

    AnimatedVisibility(
        visible = visible && sample != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        StatsPanelLadder(
            sections = sample?.sections.orEmpty(),
            footer = if (sample?.isExoPlayer == false) stringResource(R.string.player_stats_unavailable_mpv) else null
        )
    }
}

private data class CpuClockInfo(
    val curGhz: Double,
    val capGhz: Double?,
    val maxGhz: Double?
)

private data class DisplayInfoSample(
    val width: Int,
    val height: Int,
    val refreshHz: Float,
    val modeCount: Int
)

private data class SystemSample(
    val cpuPercent: Int?,
    val speedBps: Long?,
    val heapUsedMb: Long,
    val heapMaxMb: Long,
    val nativeMb: Long,
    val cpuClock: CpuClockInfo?
)

private class StatsLadderMemory {
    var available = -1
    var level: StatsPanelLevel? = null
    var columnOf: Map<String, Int> = emptyMap()
}

private const val FOOTER_KEY = "footer"

@Composable
private fun StatsPanelLadder(sections: List<StatsSection>, footer: String?) {
    val memory = remember { StatsLadderMemory() }
    val dense = remember(sections) { denseStatsSections(sections) }
    val spacing = NuvioTheme.spacing
    val panelShape = RoundedCornerShape(NuvioTheme.radii.sm)
    SubcomposeLayout { constraints ->
        val gap = spacing.xxs.roundToPx()
        val padV = spacing.sm.roundToPx()
        val padH = spacing.md.roundToPx()
        val columnGap = spacing.sm.roundToPx()
        val panelWidth = StatsPanelWidth.roundToPx()
        val item = Constraints(maxWidth = (panelWidth - 2 * padH).coerceAtLeast(0))
        val available = if (constraints.hasBoundedHeight) {
            constraints.maxHeight - spacing.sm.roundToPx()
        } else {
            Int.MAX_VALUE
        }
        val maxColumns = if (constraints.hasBoundedWidth) {
            ((constraints.maxWidth + columnGap) / (panelWidth + columnGap)).coerceAtLeast(1)
        } else {
            1
        }
        if (available != memory.available) {
            memory.available = available
            memory.level = null
            memory.columnOf = emptyMap()
        }

        val footerPlaceable = footer?.let { text ->
            subcompose(FOOTER_KEY) { StatsFooterLine(text) }.first().measure(item)
        }
        fun measureSet(tag: String, set: List<StatsSection>): List<Pair<Placeable, List<Placeable>>> =
            set.mapIndexed { si, section ->
                subcompose("$tag-h$si") { StatsSectionHeader(section.group) }.first().measure(item) to
                    section.rows.mapIndexed { ri, row ->
                        subcompose("$tag-r$si-$ri") { StatsRowLine(row) }.first().measure(item)
                    }
            }
        fun blocksOf(set: List<StatsSection>, measured: List<Pair<Placeable, List<Placeable>>>): List<StatsBlockHeights> =
            set.mapIndexed { i, section ->
                StatsBlockHeights(section.group.name, measured[i].first.height, measured[i].second.map { it.height })
            } + listOfNotNull(footerPlaceable?.let { StatsBlockHeights(FOOTER_KEY, null, listOf(it.height)) })

        val full = measureSet("full", sections)
        val fullBlocks = blocksOf(sections, full)
        val denseMeasured by lazy { measureSet("dense", dense) }
        val denseBlocks by lazy { blocksOf(dense, denseMeasured) }
        val rowStep = (full.flatMap { it.second }.maxOfOrNull { it.height } ?: 0) + gap
        val hysteresis = rowStep + spacing.sm.roundToPx()
        val level = statsPanelLevel(
            fullHeight = statsColumnHeight(fullBlocks, statsSingleColumn(fullBlocks), gap, padV),
            denseHeight = { statsColumnHeight(denseBlocks, statsSingleColumn(denseBlocks), gap, padV) },
            available = available,
            previous = memory.level,
            hysteresis = hysteresis
        )
        val tag = if (level == StatsPanelLevel.FULL) "full" else "dense"
        val shown = if (level == StatsPanelLevel.FULL) sections else dense
        val measured = if (level == StatsPanelLevel.FULL) full else denseMeasured
        val blocks = if (level == StatsPanelLevel.FULL) fullBlocks else denseBlocks
        val columns = if (level == StatsPanelLevel.COLUMNS) {
            flowStatsColumns(blocks, available, gap, padV, maxColumns, memory.columnOf, hysteresis)
        } else {
            listOf(statsSingleColumn(blocks))
        }
        memory.level = level
        memory.columnOf = statsColumnOf(blocks, columns)

        val heights = columns.map { statsColumnHeight(blocks, it, gap, padV) }
        val backgrounds = heights.mapIndexed { c, height ->
            subcompose("panel-$c") {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            color = Color.Black.copy(alpha = 0.72f),
                            shape = panelShape
                        )
                )
            }.first().measure(Constraints.fixed(panelWidth, height))
        }
        val columnItems = columns.mapIndexed { c, chunks ->
            chunks.flatMap { chunk ->
                if (chunk.block >= shown.size) return@flatMap listOfNotNull(footerPlaceable)
                val (header, rows) = measured[chunk.block]
                val head = if (chunk.from == 0) {
                    header
                } else {
                    subcompose("$tag-h${chunk.block}-c$c") { StatsSectionHeader(shown[chunk.block].group) }
                        .first().measure(item)
                }
                listOf(head) + rows.subList(chunk.from, chunk.to)
            }
        }
        val width = (columns.size * panelWidth + (columns.size - 1).coerceAtLeast(0) * columnGap)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (heights.maxOrNull() ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            columnItems.forEachIndexed { c, items ->
                val x = width - (c + 1) * panelWidth - c * columnGap
                backgrounds[c].placeRelative(x, 0)
                var y = padV
                items.forEachIndexed { i, placeable ->
                    if (i > 0) y += gap
                    placeable.placeRelative(x + padH, y)
                    y += placeable.height
                }
            }
        }
    }
}

@Composable
private fun StatsSectionHeader(group: StatsGroup) {
    Column(verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xxs)) {
        Text(
            text = group.header.uppercase(Locale.ROOT),
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.5.sp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.12f))
        )
    }
}

@Composable
private fun StatsRowLine(row: StatsRow) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(
                    color = when (row.dot) {
                        StatsDot.GOOD -> DotGood
                        StatsDot.WARN -> DotWarn
                        StatsDot.BAD -> DotBad
                        StatsDot.NONE -> Color.Transparent
                    },
                    shape = CircleShape
                )
        )
        Text(
            text = row.label,
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 10.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(88.dp)
        )
        if (row.marquee) {
            Text(
                text = row.value,
                color = Color.White,
                fontSize = 10.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .weight(1f)
                    .basicMarquee(
                        iterations = 3,
                        velocity = 20.dp,
                        initialDelayMillis = 2000
                    )
            )
        } else {
            Text(
                text = row.value,
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatsFooterLine(text: String) {
    Text(
        text = text,
        color = Color.White.copy(alpha = 0.7f),
        fontSize = 10.sp
    )
}

internal class ProcessCpuSampler {
    private var lastCpuTicks: Long = -1L
    private var lastElapsedMs: Long = -1L
    private val clockTicksPerSecond: Long =
        try {
            android.system.Os.sysconf(android.system.OsConstants._SC_CLK_TCK)
        } catch (_: Throwable) {
            100L
        }
    private val cores: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

    fun samplePercent(): Int? {
        val ticks = readOwnCpuTicks() ?: return null
        val nowMs = SystemClock.elapsedRealtime()
        val result = if (lastCpuTicks >= 0L && nowMs > lastElapsedMs) {
            val cpuMs = (ticks - lastCpuTicks) * 1000.0 / clockTicksPerSecond
            val wallMs = (nowMs - lastElapsedMs).toDouble()
            ((cpuMs / (wallMs * cores)) * 100.0).toInt().coerceIn(0, 100)
        } else {
            null
        }
        lastCpuTicks = ticks
        lastElapsedMs = nowMs
        return result
    }

    private fun readOwnCpuTicks(): Long? = try {
        val stat = File("/proc/self/stat").readText()
        val fields = stat.substringAfterLast(')').trim().split(' ')
        val utime = fields.getOrNull(11)?.toLongOrNull() ?: return null
        val stime = fields.getOrNull(12)?.toLongOrNull() ?: return null
        utime + stime
    } catch (_: Throwable) {
        null
    }
}

private fun readCpuClockInfo(): CpuClockInfo? {
    var bestCurKhz = 0L
    var bestCapKhz = 0L
    var bestMaxKhz = 0L
    val cpuCount = Runtime.getRuntime().availableProcessors().coerceIn(1, 16)
    for (i in 0 until cpuCount) {
        val base = "/sys/devices/system/cpu/cpu$i/cpufreq"
        val cur = readLongSysfs("$base/scaling_cur_freq") ?: readLongSysfs("$base/cpuinfo_cur_freq") ?: 0L
        val cap = readLongSysfs("$base/scaling_max_freq") ?: 0L
        val max = readLongSysfs("$base/cpuinfo_max_freq") ?: 0L
        if (cur > bestCurKhz) bestCurKhz = cur
        if (cap > bestCapKhz) bestCapKhz = cap
        if (max > bestMaxKhz) bestMaxKhz = max
    }
    if (bestCurKhz <= 0L) return null
    return CpuClockInfo(
        curGhz = bestCurKhz / 1_000_000.0,
        capGhz = bestCapKhz.takeIf { it > 0L }?.div(1_000_000.0),
        maxGhz = bestMaxKhz.takeIf { it > 0L }?.div(1_000_000.0)
    )
}

private fun readLongSysfs(path: String): Long? = try {
    File(path).readText().trim().toLongOrNull()
} catch (_: Throwable) {
    null
}

private fun readDisplayInfo(context: Context): DisplayInfoSample? = runCatching {
    val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.display
    } else {
        @Suppress("DEPRECATION")
        (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
    }
    val mode = display?.mode ?: return null
    val modesCount = runCatching { display.supportedModes.size }.getOrDefault(1).coerceAtLeast(1)
    DisplayInfoSample(
        width = mode.physicalWidth,
        height = mode.physicalHeight,
        refreshHz = mode.refreshRate,
        modeCount = modesCount
    )
}.getOrNull()

private fun fallbackAudioRouteLabel(context: Context): String? = runCatching {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
    val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val preferred = devices.firstOrNull {
        it.type == android.media.AudioDeviceInfo.TYPE_HDMI_EARC ||
            it.type == android.media.AudioDeviceInfo.TYPE_HDMI_ARC ||
            it.type == android.media.AudioDeviceInfo.TYPE_HDMI ||
            it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
    } ?: devices.firstOrNull() ?: return null
    when (preferred.type) {
        android.media.AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        android.media.AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
        android.media.AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI eARC"
        android.media.AudioDeviceInfo.TYPE_LINE_DIGITAL -> "SPDIF"
        android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
        android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
        android.media.AudioDeviceInfo.TYPE_USB_DEVICE -> "USB"
        else -> "Audio out"
    }
}.getOrNull()

@OptIn(UnstableApi::class)
private fun resolveHdrLabel(videoFormat: Format?, isHdrVideo: Boolean): String {
    if (videoFormat?.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION) return "Dolby Vision"
    val transfer = videoFormat?.colorInfo?.colorTransfer ?: Format.NO_VALUE
    return when (transfer) {
        C.COLOR_TRANSFER_ST2084 -> "HDR10"
        C.COLOR_TRANSFER_HLG -> "HLG"
        C.COLOR_TRANSFER_SDR -> "SDR"
        else -> if (isHdrVideo) "HDR" else "SDR"
    }
}

@OptIn(UnstableApi::class)
private fun resolvePixelFormatLabel(videoFormat: Format?): String? {
    if (videoFormat == null) return null
    val lumaBits = videoFormat.colorInfo?.lumaBitdepth?.takeIf { it > 0 }
    val bits = lumaBits ?: run {
        val codecs = videoFormat.codecs?.lowercase(Locale.ROOT).orEmpty()
        when {
            codecs.startsWith("hev1.2") || codecs.startsWith("hvc1.2") -> 10
            codecs.startsWith("av01.0.0") || codecs.startsWith("av01.0.1") -> {
                if (codecs.contains(".10")) 10 else 8
            }
            videoFormat.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION -> 10
            videoFormat.colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 ||
                videoFormat.colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> 10
            else -> 8
        }
    }
    return "${bits}-bit 4:2:0"
}

@OptIn(UnstableApi::class)
private fun shortVideoCodecName(format: Format?, fallback: String?): String? {
    return when (format?.sampleMimeType) {
        MimeTypes.VIDEO_H264 -> "avc"
        MimeTypes.VIDEO_H265 -> "hevc"
        MimeTypes.VIDEO_AV1 -> "av1"
        MimeTypes.VIDEO_VP9 -> "vp9"
        MimeTypes.VIDEO_DOLBY_VISION -> "dv"
        MimeTypes.VIDEO_MP4V -> "mp4v"
        MimeTypes.VIDEO_MPEG2 -> "mpeg2"
        MimeTypes.VIDEO_VC1 -> "vc1"
        else -> fallback?.lowercase(Locale.ROOT)
    }
}

@OptIn(UnstableApi::class)
private fun shortAudioCodecName(format: Format?, fallback: String?): String? {
    return when (format?.sampleMimeType) {
        MimeTypes.AUDIO_AAC -> "aac"
        MimeTypes.AUDIO_AC3 -> "ac3"
        MimeTypes.AUDIO_E_AC3 -> "eac3"
        MimeTypes.AUDIO_E_AC3_JOC -> "eac3-joc"
        MimeTypes.AUDIO_TRUEHD -> "truehd"
        MimeTypes.AUDIO_DTS -> "dts"
        MimeTypes.AUDIO_DTS_HD -> "dts-hd"
        MimeTypes.AUDIO_DTS_X -> "dts-x"
        MimeTypes.AUDIO_OPUS -> "opus"
        MimeTypes.AUDIO_FLAC -> "flac"
        MimeTypes.AUDIO_MPEG, MimeTypes.AUDIO_MPEG_L2 -> "mpeg"
        MimeTypes.AUDIO_VORBIS -> "vorbis"
        MimeTypes.AUDIO_RAW -> "pcm"
        else -> fallback?.lowercase(Locale.ROOT)
    }
}

@OptIn(UnstableApi::class)
private fun resolveAudioOutputLabel(format: Format?, channels: Int?): String? {
    if (format == null) return null
    val layout = when (channels) {
        1 -> "mono"
        2 -> "stereo"
        6 -> "5.1"
        8 -> "7.1"
        else -> channels?.let { "${it}ch" }
    }
    return if (layout != null) "PCM $layout" else null
}

private fun formatFps(fps: Float): String {
    val rounded = kotlin.math.round(fps)
    return if (abs(fps - rounded) < 0.05f) {
        "${rounded.toInt()} fps"
    } else {
        String.format(Locale.getDefault(), "%.2f fps", fps)
    }
}

private fun extractHost(url: String): String? = runCatching {
    if (url.isBlank()) null else URI(url).host?.takeIf { it.isNotBlank() }
}.getOrNull()

private fun formatDurationHms(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

private fun formatStatsBitrate(bps: Long): String = when {
    bps >= 1_000_000L -> String.format(Locale.getDefault(), "%.1f Mbit/s", bps / 1_000_000.0)
    bps >= 1_000L -> String.format(Locale.getDefault(), "%.0f kbit/s", bps / 1_000.0)
    else -> "$bps bit/s"
}

private fun formatBytesHuman(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(Locale.getDefault(), "%.2f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.getDefault(), "%.0f KB", bytes / 1_024.0)
    else -> "$bytes B"
}
