package com.nuvio.tv.core.tts

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads and caches the English-to-Vietnamese phonetic dictionary from `assets/tts_en_vi_dict.tsv`.
 */
@Singleton
class TtsPhoneticDictionary @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /**
     * Matching policy for letter case on a dictionary entry, optionally declared in TSV column 3.
     */
    enum class CaseRule {
        /** Matches regardless of letter case (default). */
        ANY,

        /** Matches only when all letters in the source span are uppercase (e.g. `US`, `WHO`, `UK`). */
        UPPER_ONLY,

        /** Matches only when the source token starts with an uppercase letter (e.g. `Chen`, `Don`). */
        CAPITALIZED_ONLY,
        ;

        fun matches(sourceText: String, isAllCapsVietnameseSentence: Boolean = false): Boolean = when (this) {
            ANY -> true
            UPPER_ONLY -> {
                var hasLetter = false
                for (ch in sourceText) {
                    if (ch.isLetter()) {
                        hasLetter = true
                        if (!ch.isUpperCase()) return false
                    }
                }
                hasLetter
            }
            CAPITALIZED_ONLY -> {
                val firstLetter = sourceText.firstOrNull { it.isLetter() } ?: return false
                if (!firstLetter.isUpperCase()) return false
                // In an ALL-CAPS Vietnamese sentence, an all-uppercase ambiguous word like "CHEN"
                // is almost certainly regular Vietnamese rather than an English proper noun.
                if (isAllCapsVietnameseSentence && sourceText.all { !it.isLetter() || it.isUpperCase() }) {
                    return false
                }
                true
            }
        }

        companion object {
            fun parse(raw: String?): CaseRule = when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "upper", "upper_only" -> UPPER_ONLY
                "title", "cap", "capitalized", "capitalized_only" -> CAPITALIZED_ONLY
                else -> ANY
            }
        }
    }

    data class WordEntry(
        val phonetic: String,
        val caseRule: CaseRule = CaseRule.ANY,
    )

    data class PhraseEntry(
        val tokens: List<String>,
        val rawKey: String,
        val phonetic: String,
        val caseRule: CaseRule = CaseRule.ANY,
    )

    data class ParsedDictionary(
        val phrases: List<PhraseEntry>,
        val words: Map<String, WordEntry>,
        val phrasesByFirstWord: Map<String, List<PhraseEntry>> = emptyMap(),
    )

    companion object {
        const val DEFAULT_DICT_ASSET_PATH = "tts_en_vi_dict.tsv"
        private const val TAG = "TtsPhoneticDictionary"
        private const val MAX_LOAD_FAILURES = 3

        private val WHITESPACE_REGEX = Regex("\\s+")

        /**
         * Canonical word-token pattern shared with [EnglishToVietnameseTransliterator].
         * Apostrophes are only part of a word when surrounded by letters/digits so quote marks
         * never attach to word tokens while `O'Conner`, `John's`, and `You're` stay intact.
         */
        internal val WORD_TOKEN_REGEX = Regex("[\\p{L}\\p{N}]+(?:['][\\p{L}\\p{N}]+)*")

        private val preloadExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "NuvioTtsDictLoader").apply {
                isDaemon = true
                // Avoid priority inversion when the main thread waits on loadLock during startup.
                priority = Thread.NORM_PRIORITY - 1
            }
        }

        internal fun normalizeKey(raw: String): String =
            raw.trim()
                .replace('’', '\'')
                .replace(WHITESPACE_REGEX, " ")
                .lowercase(Locale.ROOT)

        internal fun isSingleWordKey(normalizedKey: String): Boolean =
            WORD_TOKEN_REGEX.matches(normalizedKey)

        fun parseFromInputStream(inputStream: InputStream): ParsedDictionary {
            val phrases = mutableListOf<PhraseEntry>()
            val words = mutableMapOf<String, WordEntry>()

            BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)).useLines { lines ->
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                    val parts = trimmed.split('\t')
                    if (parts.size < 2) continue
                    val key = normalizeKey(parts[0])
                    val value = parts[1].trim()
                    if (key.isEmpty() || value.isEmpty()) continue
                    val caseRule = if (parts.size >= 3) CaseRule.parse(parts[2]) else CaseRule.ANY

                    // Any key containing spaces, hyphens, dots, ampersands, etc. cannot match a
                    // single tokenizer word and must be indexed in phrasesByFirstWord.
                    if (!isSingleWordKey(key)) {
                        val tokens = WORD_TOKEN_REGEX.findAll(key).map { it.value }.toList()
                        if (tokens.isNotEmpty()) {
                            phrases.add(
                                PhraseEntry(
                                    tokens = tokens,
                                    rawKey = key,
                                    phonetic = value,
                                    caseRule = caseRule,
                                ),
                            )
                        }
                    } else {
                        words[key] = WordEntry(phonetic = value, caseRule = caseRule)
                    }
                }
            }

            // Sort phrases with more tokens first, then longer string length first so longer
            // matches (e.g. "obi-wan kenobi") always beat prefixes (e.g. "obi-wan").
            phrases.sortWith(
                compareByDescending<PhraseEntry> { it.tokens.size }
                    .thenByDescending { it.rawKey.length }
            )

            // Index phrases by their first canonical word token for O(1) lookup.
            val byFirstWord = HashMap<String, MutableList<PhraseEntry>>()
            for (phrase in phrases) {
                val firstWord = phrase.tokens.firstOrNull() ?: continue
                byFirstWord.getOrPut(firstWord) { ArrayList(2) }.add(phrase)
            }

            return ParsedDictionary(
                phrases = phrases,
                words = words,
                phrasesByFirstWord = byFirstWord,
            )
        }
    }

    @Volatile private var cachedDictionary: ParsedDictionary? = null
    private var loadFailureCount: Int = 0
    private val loadLock = Any()

    /** Preloads the dictionary off the main thread so first TTS cue has zero file I/O latency. */
    fun preloadAsync() {
        if (cachedDictionary != null) return
        preloadExecutor.execute { getDictionary() }
    }

    fun getDictionary(): ParsedDictionary {
        cachedDictionary?.let { return it }
        synchronized(loadLock) {
            cachedDictionary?.let { return it }
            val loaded = runCatching {
                context.assets.open(DEFAULT_DICT_ASSET_PATH).use { input ->
                    parseFromInputStream(input)
                }
            }.onFailure { e ->
                loadFailureCount++
                Log.w(TAG, "Failed loading TTS phonetic dictionary from $DEFAULT_DICT_ASSET_PATH (attempt $loadFailureCount)", e)
            }.getOrNull()

            if (loaded != null) {
                cachedDictionary = loaded
                return loaded
            }

            val empty = ParsedDictionary(emptyList(), emptyMap())
            if (loadFailureCount >= MAX_LOAD_FAILURES) {
                cachedDictionary = empty
            }
            return empty
        }
    }
}
