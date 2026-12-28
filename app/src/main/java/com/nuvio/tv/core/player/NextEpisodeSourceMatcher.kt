package com.nuvio.tv.core.player

import androidx.compose.runtime.Immutable
import com.nuvio.tv.core.debrid.DirectDebridStreamFilter
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.DebridSettings
import com.nuvio.tv.domain.model.DebridStreamAudioChannel
import com.nuvio.tv.domain.model.DebridStreamAudioTag
import com.nuvio.tv.domain.model.DebridStreamEncode
import com.nuvio.tv.domain.model.DebridStreamQuality
import com.nuvio.tv.domain.model.DebridStreamResolution
import com.nuvio.tv.domain.model.DebridStreamVisualTag
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import com.nuvio.tv.domain.model.indexOfPluginBingeMatch
import com.nuvio.tv.domain.model.scraperIdFromPluginBingeGroup
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class StreamVariantTag {
    VIETSUB,
    THUYET_MINH,
    LONG_TIENG,
    ENGSUB,
    DUAL_AUDIO,
    MULTI_SUB,
    RAW
}

@Immutable
data class NextEpisodeSourceReference(
    val addonName: String,
    val stream: Stream? = null,
    val streamName: String? = null,
    val streamDescription: String? = null,
    val sourceFilename: String? = null,
    val bingeGroup: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val videoSize: Long? = null,
    val serverConnectionId: String? = null,
    val pluginSourceName: String? = null,
    val currentSeason: Int? = null,
    val currentEpisode: Int = 0,
    val nextSeason: Int? = null,
    val nextEpisode: Int = 0,
    val playbackTechnicalHints: String? = null
)

@Immutable
data class StreamSpecFingerprint(
    val bingeGroup: String?,
    val filename: String?,
    val p2pInfoHash: String?,
    val sourceName: String,
    val serverConnectionId: String?,
    val pluginSourceName: String?,
    val normalizedTitleTemplate: String,
    val normalizedSubtitleTemplate: String,
    val facts: DirectDebridStreamFilter.StreamFacts,
    val variantTags: Set<StreamVariantTag>,
    val badgeNames: Set<String>,
    val debridService: String?,
    val expectedNextFilename: String? = null
)

object NextEpisodeSourceMatcher {

    private val defaultDebridSettings = DebridSettings()
    private val resolutionOrder = DebridStreamResolution.defaultOrder
        .filter { it != DebridStreamResolution.UNKNOWN }

    private val combiningMarksRegex = Regex("\\p{M}+")
    private val resolutionTagRegex = Regex(
        """(?i)\b(2160p?|4k|uhd|1440p?|2k|1080p?|fhd|720p?|hd|576p?|480p?|360p?|sd)\b"""
    )
    private val sXeYEpisodeRegex = Regex("""(?i)\bS\s*\d{1,3}\s*E\s*\d{1,4}\b""")
    private val xEpisodeRegex = Regex("""(?i)(?<!\d)\d{1,2}x\d{1,4}\b""")
    private val titledEpisodeRegex = Regex("""(?i)\b(?:tap|episode|ep\.?)\s*\d{1,4}\b""")
    private val standaloneEpCodeRegex = Regex("""(?i)(?<!\w)E\d{1,4}(?!\w)""")
    private val fileSizeRegex = Regex("""(?i)\b\d+(?:[.,]\d+)?\s*(?:gb|gib|mb|mib|tb|tib)\b""")
    private val whitespaceAndPunctRegex = Regex("""[^\p{L}\p{N}]+""")

    private val vietsubRegex = Regex("""(?i)\b(?:vietsub|viet\s*-?\s*sub|sub\s*-?\s*viet|phu\s*de\s*viet|phu\s*de)\b""")
    private val thuyetMinhRegex = Regex("""(?i)(?:\b(?:thuyet\s*minh|thuyetminh|voiceover)\b|[\[(|]\s*tm\s*[\])|]|\btm\s*[-|])""")
    private val longTiengRegex = Regex("""(?i)(?:\b(?:long\s*tieng|longtieng|dub\s*viet|vietdub)\b|[\[(|]\s*lt\s*[\])|]|\blt\s*[-|])""")
    private val engsubRegex = Regex("""(?i)\b(?:engsub|eng\s*-?\s*sub|english\s*sub|hardsub\s*eng)\b""")
    private val dualAudioRegex = Regex("""(?i)\b(?:dual\s*-?\s*audio|multi\s*-?\s*audio)\b""")
    private val multiSubRegex = Regex("""(?i)\b(?:multi\s*-?\s*sub|multisub)\b""")
    private val rawRegex = Regex("""(?i)\braw\b""")

    private val dvVisualTags = setOf(
        DebridStreamVisualTag.DV,
        DebridStreamVisualTag.DV_ONLY,
        DebridStreamVisualTag.HDR_DV
    )
    private val hdrVisualTags = setOf(
        DebridStreamVisualTag.HDR,
        DebridStreamVisualTag.HDR10,
        DebridStreamVisualTag.HDR10_PLUS,
        DebridStreamVisualTag.HLG,
        DebridStreamVisualTag.HDR_ONLY,
        DebridStreamVisualTag.HDR_DV
    )

    fun matchesReferenceAddon(group: AddonStreams, reference: NextEpisodeSourceReference): Boolean {
        val refServerConnectionId = reference.serverConnectionId?.trim()?.takeIf { it.isNotEmpty() }
        if (refServerConnectionId != null &&
            group.streams.any { it.serverTarget?.item?.connectionId == refServerConnectionId }
        ) {
            return true
        }
        val targetAddon = reference.addonName.trim()
        if (targetAddon.isEmpty()) return false
        return group.addonName.trim().equals(targetAddon, ignoreCase = true)
    }

    fun matchesReferenceAddon(stream: Stream, reference: NextEpisodeSourceReference): Boolean {
        val refServerConnectionId = reference.serverConnectionId?.trim()?.takeIf { it.isNotEmpty() }
        if (refServerConnectionId != null && stream.serverTarget?.item?.connectionId == refServerConnectionId) {
            return true
        }
        val targetAddon = reference.addonName.trim()
        if (targetAddon.isEmpty()) return false
        return stream.addonName.trim().equals(targetAddon, ignoreCase = true)
    }

    fun referenceFingerprint(reference: NextEpisodeSourceReference): StreamSpecFingerprint {
        val baseStream = buildReferenceBaseStream(reference)
        val rawFingerprint = fingerprintOf(
            stream = baseStream,
            expectedNextFilename = resolveExpectedNextFilename(reference, baseStream)
        )
        val techHints = reference.playbackTechnicalHints?.trim().orEmpty()
        if (techHints.isEmpty()) return rawFingerprint

        val fallbackStream = emptyStream(
            addonName = reference.addonName,
            description = techHints
        )
        val fallbackFacts = DirectDebridStreamFilter.facts(fallbackStream, defaultDebridSettings)
        val mergedFacts = mergeUnknownFacts(rawFingerprint.facts, fallbackFacts)
        return rawFingerprint.copy(facts = mergedFacts)
    }

    fun fingerprintOf(
        stream: Stream,
        expectedNextFilename: String? = null
    ): StreamSpecFingerprint {
        val rawFacts = DirectDebridStreamFilter.facts(stream, defaultDebridSettings)
        val primaryText = listOfNotNull(stream.name, stream.title).joinToString(" ")
        val detailText = listOfNotNull(
            stream.description,
            stream.title,
            stream.behaviorHints?.filename,
            stream.clientResolve?.torrentName,
            stream.clientResolve?.filename,
            stream.debridCacheStatus?.cachedName
        ).joinToString(" ")

        return StreamSpecFingerprint(
            bingeGroup = stream.behaviorHints?.bingeGroup?.trim()?.takeIf { it.isNotEmpty() },
            filename = resolveEffectiveFilename(stream),
            p2pInfoHash = stream.getEffectiveInfoHash()?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
            sourceName = extractSourceName(stream),
            serverConnectionId = stream.serverTarget?.item?.connectionId?.trim()?.takeIf { it.isNotEmpty() },
            pluginSourceName = stream.pluginSourceName?.trim()?.takeIf { it.isNotEmpty() },
            normalizedTitleTemplate = normalizeEpisodeTemplate(primaryText),
            normalizedSubtitleTemplate = normalizeEpisodeTemplate(detailText),
            facts = rawFacts,
            variantTags = extractVariantTags("$primaryText $detailText"),
            badgeNames = stream.badges.mapNotNull { badge ->
                badge.name.trim().lowercase().takeIf { it.isNotEmpty() }
            }.toSet(),
            debridService = (stream.clientResolve?.service ?: stream.debridCacheStatus?.providerId)
                ?.trim()
                ?.lowercase()
                ?.takeIf { it.isNotEmpty() },
            expectedNextFilename = expectedNextFilename
        )
    }

    fun scoreSimilarity(
        candidate: Stream,
        reference: NextEpisodeSourceReference,
        referenceFingerprint: StreamSpecFingerprint = referenceFingerprint(reference)
    ): Int {
        val candFp = fingerprintOf(candidate, referenceFingerprint.expectedNextFilename)
        var score = 0

        // 1. Series / pack / internal server identity
        val refBinge = referenceFingerprint.bingeGroup
        val candBinge = candFp.bingeGroup
        if (refBinge != null && candBinge != null) {
            if (refBinge == candBinge) {
                score += 1000
            } else if (scraperIdFromPluginBingeGroup(refBinge) != null &&
                indexOfPluginBingeMatch(refBinge, listOf(candBinge)) == 0
            ) {
                score += 950
            }
        }

        if (FilenameEpisodeMatcher.matches(candFp.filename, referenceFingerprint.expectedNextFilename)) {
            score += 600
        }

        if (referenceFingerprint.p2pInfoHash != null &&
            referenceFingerprint.p2pInfoHash == candFp.p2pInfoHash
        ) {
            score += 450
        }

        if (referenceFingerprint.serverConnectionId != null &&
            referenceFingerprint.serverConnectionId == candFp.serverConnectionId
        ) {
            score += 400
        }

        if (referenceFingerprint.pluginSourceName != null &&
            referenceFingerprint.pluginSourceName.equals(candFp.pluginSourceName, ignoreCase = true)
        ) {
            score += 400
        }

        if (referenceFingerprint.sourceName.isNotEmpty() &&
            referenceFingerprint.sourceName.equals(candFp.sourceName, ignoreCase = true)
        ) {
            score += 350
        }

        if (referenceFingerprint.normalizedTitleTemplate.isNotEmpty() &&
            candFp.normalizedTitleTemplate.isNotEmpty()
        ) {
            if (referenceFingerprint.normalizedTitleTemplate == candFp.normalizedTitleTemplate) {
                score += 300
            } else {
                val sim = tokenJaccardSimilarity(
                    referenceFingerprint.normalizedTitleTemplate,
                    candFp.normalizedTitleTemplate
                )
                if (sim >= 0.6) score += (240.0 * sim).roundToInt()
            }
        }

        if (referenceFingerprint.normalizedSubtitleTemplate.isNotEmpty() &&
            candFp.normalizedSubtitleTemplate.isNotEmpty()
        ) {
            if (referenceFingerprint.normalizedSubtitleTemplate == candFp.normalizedSubtitleTemplate) {
                score += 180
            } else {
                val sim = tokenJaccardSimilarity(
                    referenceFingerprint.normalizedSubtitleTemplate,
                    candFp.normalizedSubtitleTemplate
                )
                if (sim >= 0.4) score += (180.0 * sim).roundToInt()
            }
        }

        // 2. Technical specs & language / translation variants
        score += scoreResolution(referenceFingerprint.facts.resolution, candFp.facts.resolution)
        score += scoreVariantAndLanguage(referenceFingerprint, candFp)
        score += scoreQuality(referenceFingerprint.facts.quality, candFp.facts.quality)
        score += scoreVisualTags(referenceFingerprint.facts.visualTags, candFp.facts.visualTags)
        score += scoreEncode(referenceFingerprint.facts.encode, candFp.facts.encode)
        score += scoreAudio(referenceFingerprint.facts, candFp.facts)

        if (referenceFingerprint.facts.releaseGroup.isNotEmpty() &&
            referenceFingerprint.facts.releaseGroup.equals(candFp.facts.releaseGroup, ignoreCase = true)
        ) {
            score += 90
        }

        if (referenceFingerprint.debridService != null &&
            referenceFingerprint.debridService == candFp.debridService
        ) {
            score += 40
        }

        val sharedBadges = referenceFingerprint.badgeNames.intersect(candFp.badgeNames)
        if (sharedBadges.isNotEmpty()) {
            score += min(60, sharedBadges.size * 20)
        }

        val refSize = referenceFingerprint.facts.size
        val candSize = candFp.facts.size
        if (refSize != null && candSize != null && refSize > 0L && candSize > 0L) {
            val ratio = min(refSize, candSize).toDouble() / max(refSize, candSize).toDouble()
            score += (30.0 * ratio).roundToInt()
        }

        return score
    }

    private data class ScoredStream(
        val stream: Stream,
        val score: Int,
        val index: Int
    )

    private fun rankBySimilarity(
        candidates: List<Stream>,
        reference: NextEpisodeSourceReference,
        refFp: StreamSpecFingerprint
    ): List<Stream> {
        if (candidates.size <= 1) return candidates
        // Precompute similarity once per candidate (Schwartzian transform) to avoid O(N log N) regex work.
        return candidates
            .mapIndexed { index, stream ->
                ScoredStream(
                    stream = stream,
                    score = scoreSimilarity(stream, reference, refFp),
                    index = index
                )
            }
            .sortedWith(
                compareByDescending<ScoredStream> { it.score }
                    .thenBy { it.index }
            )
            .map { it.stream }
    }

    /**
     * Ranks playable streams from the reference add-on by similarity descending (keeping original
     * index as tie-breaker). When [regexPattern] is configured, only matching streams are candidates.
     */
    fun rankSameAddonCandidates(
        streams: List<Stream>,
        reference: NextEpisodeSourceReference,
        regexPattern: String = "",
        referenceFingerprint: StreamSpecFingerprint = referenceFingerprint(reference),
        allowUncachedTorrents: Boolean = false
    ): List<Stream> {
        val sameAddonPlayable = streams.filter { stream ->
            matchesReferenceAddon(stream, reference) &&
                !stream.isExternal() &&
                StreamAutoPlaySelector.isPlayable(stream, allowUncachedTorrents = allowUncachedTorrents) &&
                isSafePackEpisodeCandidate(stream, referenceFingerprint)
        }
        if (sameAddonPlayable.isEmpty()) return emptyList()

        val regexConfigured = StreamAutoPlayPolicy.isRegexSelectionConfigured(regexPattern)
        if (regexConfigured) {
            val matching = StreamAutoPlaySelector.filterRegexMatchingStreams(
                sameAddonPlayable,
                regexPattern,
                allowUncachedTorrents = allowUncachedTorrents
            )
            val matchingSet = matching.toHashSet()
            val nonMatching = sameAddonPlayable.filterNot { it in matchingSet }
            return rankBySimilarity(matching, reference, referenceFingerprint) +
                rankBySimilarity(nonMatching, reference, referenceFingerprint)
        }

        return rankBySimilarity(sameAddonPlayable, reference, referenceFingerprint)
    }

    /**
     * Ranks playable streams outside the reference add-on when [allowCrossAddonFallback] is true.
     * Respects [source], [selectedAddons], [selectedPlugins], and [StreamAutoPlayMode.REGEX_MATCH].
     */
    fun rankFallbackCandidates(
        streams: List<Stream>,
        reference: NextEpisodeSourceReference,
        mode: StreamAutoPlayMode,
        regexPattern: String,
        source: StreamAutoPlaySource,
        installedAddonNames: Set<String>,
        selectedAddons: Set<String>,
        selectedPlugins: Set<String>,
        allowCrossAddonFallback: Boolean,
        referenceFingerprint: StreamSpecFingerprint = referenceFingerprint(reference),
        allowUncachedTorrents: Boolean = false
    ): List<Stream> {
        if (!allowCrossAddonFallback) return emptyList()

        val otherStreams = streams.filter { stream ->
            !matchesReferenceAddon(stream, reference) && isSafePackEpisodeCandidate(stream, referenceFingerprint)
        }
        if (otherStreams.isEmpty()) return emptyList()

        val scoped = StreamAutoPlaySelector.filterCandidateStreams(
            streams = otherStreams,
            source = source,
            installedAddonNames = installedAddonNames,
            selectedAddons = selectedAddons,
            selectedPlugins = selectedPlugins
        )
        val modeFiltered = when (mode) {
            StreamAutoPlayMode.REGEX_MATCH -> {
                if (StreamAutoPlayPolicy.isRegexSelectionConfigured(regexPattern)) {
                    StreamAutoPlaySelector.filterRegexMatchingStreams(
                        scoped,
                        regexPattern,
                        allowUncachedTorrents = allowUncachedTorrents
                    )
                } else {
                    emptyList()
                }
            }
            StreamAutoPlayMode.MANUAL,
            StreamAutoPlayMode.FIRST_STREAM -> scoped.filter {
                !it.isExternal() && StreamAutoPlaySelector.isPlayable(it, allowUncachedTorrents = allowUncachedTorrents)
            }
        }
        if (modeFiltered.isEmpty()) return emptyList()

        return rankBySimilarity(modeFiltered, reference, referenceFingerprint)
    }

    fun rankAllCandidates(
        streams: List<Stream>,
        reference: NextEpisodeSourceReference,
        mode: StreamAutoPlayMode,
        regexPattern: String,
        source: StreamAutoPlaySource,
        installedAddonNames: Set<String>,
        selectedAddons: Set<String>,
        selectedPlugins: Set<String>,
        allowCrossAddonFallback: Boolean,
        referenceFingerprint: StreamSpecFingerprint = referenceFingerprint(reference),
        allowUncachedTorrents: Boolean = false
    ): List<Stream> {
        val sameAddon = rankSameAddonCandidates(
            streams = streams,
            reference = reference,
            regexPattern = if (mode == StreamAutoPlayMode.REGEX_MATCH) regexPattern else "",
            referenceFingerprint = referenceFingerprint,
            allowUncachedTorrents = allowUncachedTorrents
        )
        val crossAddon = rankFallbackCandidates(
            streams = streams,
            reference = reference,
            mode = mode,
            regexPattern = regexPattern,
            source = source,
            installedAddonNames = installedAddonNames,
            selectedAddons = selectedAddons,
            selectedPlugins = selectedPlugins,
            allowCrossAddonFallback = allowCrossAddonFallback,
            referenceFingerprint = referenceFingerprint,
            allowUncachedTorrents = allowUncachedTorrents
        )
        return sameAddon + crossAddon
    }

    private fun buildReferenceBaseStream(reference: NextEpisodeSourceReference): Stream {
        val existing = reference.stream
        if (existing != null) {
            val hints = existing.behaviorHints
            val mergedHints = if (
                reference.sourceFilename != null ||
                reference.bingeGroup != null ||
                reference.videoSize != null
            ) {
                (hints ?: StreamBehaviorHints(null, null, null, null)).copy(
                    filename = hints?.filename ?: reference.sourceFilename,
                    bingeGroup = hints?.bingeGroup ?: reference.bingeGroup,
                    videoSize = hints?.videoSize ?: reference.videoSize
                )
            } else {
                hints
            }
            return existing.copy(
                addonName = existing.addonName.ifBlank { reference.addonName },
                name = existing.name ?: reference.streamName,
                description = existing.description ?: reference.streamDescription,
                infoHash = existing.infoHash ?: reference.infoHash,
                fileIdx = existing.fileIdx ?: reference.fileIdx,
                pluginSourceName = existing.pluginSourceName ?: reference.pluginSourceName,
                behaviorHints = mergedHints
            )
        }

        return emptyStream(
            addonName = reference.addonName,
            name = reference.streamName,
            description = reference.streamDescription,
            infoHash = reference.infoHash,
            fileIdx = reference.fileIdx,
            pluginSourceName = reference.pluginSourceName,
            behaviorHints = StreamBehaviorHints(
                notWebReady = null,
                bingeGroup = reference.bingeGroup,
                countryWhitelist = null,
                proxyHeaders = null,
                videoSize = reference.videoSize,
                filename = reference.sourceFilename
            )
        )
    }

    private fun resolveExpectedNextFilename(
        reference: NextEpisodeSourceReference,
        baseStream: Stream
    ): String? {
        val sourceFilename = reference.sourceFilename?.takeIf { it.isNotBlank() }
            ?: resolveEffectiveFilename(baseStream)
            ?: return null
        return FilenameEpisodeMatcher.buildNextFilename(
            filename = sourceFilename,
            currentSeason = reference.currentSeason,
            currentEpisode = reference.currentEpisode,
            nextSeason = reference.nextSeason,
            nextEpisode = reference.nextEpisode
        )
    }

    private fun resolveEffectiveFilename(stream: Stream): String? =
        stream.behaviorHints?.filename?.takeIf { it.isNotBlank() }
            ?: stream.clientResolve?.filename?.takeIf { it.isNotBlank() }
            ?: stream.clientResolve?.stream?.raw?.filename?.takeIf { it.isNotBlank() }
            ?: stream.debridCacheStatus?.cachedName?.takeIf { it.isNotBlank() }

    internal fun isSafePackEpisodeCandidate(
        stream: Stream,
        referenceFingerprint: StreamSpecFingerprint
    ): Boolean {
        val referenceHash = referenceFingerprint.p2pInfoHash ?: return true
        val candidateHash = stream.getEffectiveInfoHash()?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (candidateHash != referenceHash) return true

        val candidateFilename = resolveEffectiveFilename(stream)
        val expectedNextFilename = referenceFingerprint.expectedNextFilename
        if (expectedNextFilename != null &&
            FilenameEpisodeMatcher.matches(
                candidateFilename = candidateFilename,
                expectedFilename = expectedNextFilename
            )
        ) {
            return true
        }
        // Raw torrent/magnet season packs share one infoHash across every episode; TorrServer
        // or the torrent engine picks the exact target episode file from torrent metadata.
        if (stream.isTorrent() && stream.url.isNullOrBlank()) {
            if (candidateFilename.isNullOrBlank()) return true
            val referenceFilename = referenceFingerprint.filename
            if (referenceFilename != null &&
                FilenameEpisodeMatcher.matches(candidateFilename, referenceFilename)
            ) {
                return false
            }
            return true
        }
        return expectedNextFilename == null && !stream.url.isNullOrBlank()
    }

    private fun extractSourceName(stream: Stream): String {
        val pluginSource = stream.pluginSourceName?.trim().orEmpty()
        if (pluginSource.isNotEmpty()) return pluginSource

        val firstLine = stream.name?.lineSequence()
            ?.map { it.trim() }
            ?.firstOrNull { it.isNotEmpty() }
            .orEmpty()
        if (firstLine.isEmpty()) return ""

        val cleaned = resolutionTagRegex.replace(firstLine, " ")
            .replace(whitespaceAndPunctRegex, " ")
            .trim()
        return cleaned.ifEmpty { firstLine }
    }

    private fun normalizeEpisodeTemplate(raw: String): String {
        if (raw.isBlank()) return ""
        val folded = foldVietnameseAccents(raw)
        return folded
            .let { sXeYEpisodeRegex.replace(it, " ") }
            .let { xEpisodeRegex.replace(it, " ") }
            .let { titledEpisodeRegex.replace(it, " ") }
            .let { standaloneEpCodeRegex.replace(it, " ") }
            .let { fileSizeRegex.replace(it, " ") }
            .replace(whitespaceAndPunctRegex, " ")
            .trim()
            .lowercase()
    }

    private fun extractVariantTags(raw: String): Set<StreamVariantTag> {
        if (raw.isBlank()) return emptySet()
        val folded = foldVietnameseAccents(raw)
        return buildSet {
            if (vietsubRegex.containsMatchIn(folded)) add(StreamVariantTag.VIETSUB)
            if (thuyetMinhRegex.containsMatchIn(folded)) add(StreamVariantTag.THUYET_MINH)
            if (longTiengRegex.containsMatchIn(folded)) add(StreamVariantTag.LONG_TIENG)
            if (engsubRegex.containsMatchIn(folded)) add(StreamVariantTag.ENGSUB)
            if (dualAudioRegex.containsMatchIn(folded)) add(StreamVariantTag.DUAL_AUDIO)
            if (multiSubRegex.containsMatchIn(folded)) add(StreamVariantTag.MULTI_SUB)
            if (rawRegex.containsMatchIn(folded)) add(StreamVariantTag.RAW)
        }
    }

    private fun foldVietnameseAccents(input: String): String {
        val replaced = input.replace('đ', 'd').replace('Đ', 'D')
        val normalized = Normalizer.normalize(replaced, Normalizer.Form.NFD)
        return combiningMarksRegex.replace(normalized, "")
    }

    private fun tokenJaccardSimilarity(left: String, right: String): Double {
        val leftTokens = tokenizeSignificant(left)
        if (leftTokens.isEmpty()) return 0.0
        val rightTokens = tokenizeSignificant(right)
        if (rightTokens.isEmpty()) return 0.0
        val (smaller, larger) = if (leftTokens.size <= rightTokens.size) {
            leftTokens to rightTokens
        } else {
            rightTokens to leftTokens
        }
        var intersection = 0
        for (token in smaller) {
            if (token in larger) intersection++
        }
        val union = leftTokens.size + rightTokens.size - intersection
        return if (union == 0) 0.0 else intersection.toDouble() / union.toDouble()
    }

    private fun tokenizeSignificant(text: String): HashSet<String> {
        val tokens = HashSet<String>()
        var start = 0
        val len = text.length
        while (start < len) {
            while (start < len && text[start] == ' ') start++
            var end = start
            while (end < len && text[end] != ' ') end++
            if (end - start > 1) {
                tokens.add(text.substring(start, end))
            }
            start = end
        }
        return tokens
    }

    private fun mergeUnknownFacts(
        raw: DirectDebridStreamFilter.StreamFacts,
        fallback: DirectDebridStreamFilter.StreamFacts
    ): DirectDebridStreamFilter.StreamFacts = raw.copy(
        resolution = if (raw.resolution != DebridStreamResolution.UNKNOWN) raw.resolution else fallback.resolution,
        encode = if (raw.encode != DebridStreamEncode.UNKNOWN) raw.encode else fallback.encode,
        visualTags = if (raw.visualTags.any { it != DebridStreamVisualTag.UNKNOWN }) {
            raw.visualTags
        } else {
            fallback.visualTags
        },
        audioTags = if (raw.audioTags.any { it != DebridStreamAudioTag.UNKNOWN }) {
            raw.audioTags
        } else {
            fallback.audioTags
        },
        audioChannels = if (raw.audioChannels.any { it != DebridStreamAudioChannel.UNKNOWN }) {
            raw.audioChannels
        } else {
            fallback.audioChannels
        }
    )

    private fun scoreResolution(
        expected: DebridStreamResolution,
        actual: DebridStreamResolution
    ): Int {
        if (expected == DebridStreamResolution.UNKNOWN || actual == DebridStreamResolution.UNKNOWN) return 0
        if (expected == actual) return 260
        val expectedIdx = resolutionOrder.indexOf(expected)
        val actualIdx = resolutionOrder.indexOf(actual)
        if (expectedIdx < 0 || actualIdx < 0) return -60
        return if (abs(expectedIdx - actualIdx) == 1) -60 else -180
    }

    private fun scoreVariantAndLanguage(
        refFp: StreamSpecFingerprint,
        candFp: StreamSpecFingerprint
    ): Int {
        var delta = 0
        if (refFp.variantTags.isNotEmpty() && candFp.variantTags.isNotEmpty()) {
            val shared = refFp.variantTags.intersect(candFp.variantTags)
            delta += when {
                refFp.variantTags == candFp.variantTags -> 240
                shared.isNotEmpty() -> 120
                else -> -260
            }
        }
        val refLangs = refFp.facts.languages.toSet()
        val candLangs = candFp.facts.languages.toSet()
        if (refLangs.isNotEmpty() && candLangs.isNotEmpty()) {
            val sharedLangs = refLangs.intersect(candLangs)
            delta += when {
                refLangs == candLangs -> 150
                sharedLangs.isNotEmpty() -> 90
                else -> -180
            }
        }
        return delta
    }

    private fun scoreQuality(expected: DebridStreamQuality, actual: DebridStreamQuality): Int {
        if (expected == DebridStreamQuality.UNKNOWN || actual == DebridStreamQuality.UNKNOWN) return 0
        return if (expected == actual) 140 else -80
    }

    private fun scoreVisualTags(
        expected: List<DebridStreamVisualTag>,
        actual: List<DebridStreamVisualTag>
    ): Int {
        val refKnown = expected.filter { it != DebridStreamVisualTag.UNKNOWN }.toSet()
        val actKnown = actual.filter { it != DebridStreamVisualTag.UNKNOWN }.toSet()
        if (refKnown.isEmpty() || actKnown.isEmpty()) return 0

        val refDv = refKnown.any { it in dvVisualTags }
        val actDv = actKnown.any { it in dvVisualTags }
        val refHdr = refKnown.any { it in hdrVisualTags }
        val actHdr = actKnown.any { it in hdrVisualTags }
        val refSdr = DebridStreamVisualTag.SDR in refKnown || (!refDv && !refHdr)
        val actSdr = DebridStreamVisualTag.SDR in actKnown || (!actDv && !actHdr)

        return when {
            refKnown == actKnown -> 130
            (refDv && actDv) || (refHdr && actHdr) || (refSdr && actSdr) -> 90
            else -> -90
        }
    }

    private fun scoreEncode(expected: DebridStreamEncode, actual: DebridStreamEncode): Int {
        if (expected == DebridStreamEncode.UNKNOWN || actual == DebridStreamEncode.UNKNOWN) return 0
        return if (expected == actual) 110 else -60
    }

    private fun scoreAudio(
        expected: DirectDebridStreamFilter.StreamFacts,
        actual: DirectDebridStreamFilter.StreamFacts
    ): Int {
        var delta = 0
        val expTags = expected.audioTags.filter { it != DebridStreamAudioTag.UNKNOWN }.toSet()
        val actTags = actual.audioTags.filter { it != DebridStreamAudioTag.UNKNOWN }.toSet()
        if (expTags.isNotEmpty() && actTags.isNotEmpty()) {
            delta += if (expTags.intersect(actTags).isNotEmpty()) 80 else -30
        }
        val expChannels = expected.audioChannels.filter { it != DebridStreamAudioChannel.UNKNOWN }.toSet()
        val actChannels = actual.audioChannels.filter { it != DebridStreamAudioChannel.UNKNOWN }.toSet()
        if (expChannels.isNotEmpty() && actChannels.isNotEmpty()) {
            delta += if (expChannels.intersect(actChannels).isNotEmpty()) 50 else -20
        }
        return delta
    }

    private fun emptyStream(
        addonName: String,
        name: String? = null,
        description: String? = null,
        infoHash: String? = null,
        fileIdx: Int? = null,
        pluginSourceName: String? = null,
        behaviorHints: StreamBehaviorHints? = null
    ): Stream = Stream(
        name = name,
        title = null,
        description = description,
        url = null,
        ytId = null,
        infoHash = infoHash,
        fileIdx = fileIdx,
        externalUrl = null,
        behaviorHints = behaviorHints,
        addonName = addonName,
        addonLogo = null,
        pluginSourceName = pluginSourceName
    )
}
