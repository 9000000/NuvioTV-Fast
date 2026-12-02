package com.nuvio.tv.core.tts

import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Transliterates English words, acronyms, and character/place names into Vietnamese phonetic
 * text so Google TTS with a Vietnamese voice (`vi-VN`) pronounces them naturally without needing
 * voice switching or causing audio stutter/latency.
 */
@Singleton
class EnglishToVietnameseTransliterator internal constructor(
    private val dictionaryProvider: () -> TtsPhoneticDictionary.ParsedDictionary,
    private val preloadAction: (() -> Unit)? = null,
) {
    @Inject
    constructor(dictionary: TtsPhoneticDictionary) : this(
        dictionaryProvider = { dictionary.getDictionary() },
        preloadAction = { dictionary.preloadAsync() },
    )

    // Constructor for testing
    constructor(preset: TtsPhoneticDictionary.ParsedDictionary) : this(
        dictionaryProvider = { preset },
        preloadAction = null,
    )

    fun preloadAsync() {
        preloadAction?.invoke()
    }

    private data class SentenceContext(
        val isAllCapsSentence: Boolean,
        val hasVietnameseDiacritics: Boolean,
    ) {
        val isAllCapsVietnameseSentence: Boolean
            get() = isAllCapsSentence && hasVietnameseDiacritics
    }

    private data class PhoneticUnit(
        val isVowel: Boolean,
        val value: String,
    )

    companion object {
        private const val MIN_ALL_CAPS_SENTENCE_WORDS = 2
        private const val ALL_CAPS_NUMERATOR = 10
        private const val ALL_CAPS_THRESHOLD = 8
        private const val MIN_ACRONYM_LENGTH = 2
        private const val MAX_CONSONANT_ACRONYM_LENGTH = 5
        private const val MAX_SHORT_ACRONYM_LENGTH = 3
        private const val FOUR_LETTER_ACRONYM_LENGTH = 4
        private const val MIN_PROPER_NAME_LENGTH = 3
        private const val MIN_MULTISYLLABLE_NAME_LENGTH = 4
        private const val MIN_SILENT_E_STEM_LENGTH = 4

        /**
         * Word tokens keep internal apostrophes (`O'Conner`, `John's`, `You’re`) while leaving
         * surrounding single quotation marks (`'Tony Stark'`, `'Thanos'`) in the non-word group.
         */
        private val TOKEN_REGEX = Regex(
            "([\\p{L}\\p{N}]+(?:['’][\\p{L}\\p{N}]+)*)|([^\\p{L}\\p{N}]+)",
        )

        /** Matches URLs and email addresses anywhere in a subtitle line so they stay untouched. */
        private val URL_EMAIL_REGEX = Regex(
            "https?://\\S+|www\\.\\S+|[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}.-]+\\.[\\p{L}]{2,}",
            RegexOption.IGNORE_CASE,
        )

        private fun isWordBoundaryChar(ch: Char): Boolean =
            ch == '_' || Character.isLetterOrDigit(ch)

        /**
         * Common non-diacritic Vietnamese words (including valid `oo` words and common ALL-CAPS
         * subtitle words) that must NEVER be transliterated or spelled out as acronyms.
         */
        val VIETNAMESE_STOP_WORDS: Set<String> = setOf(
            // pronouns, people, family
            "anh", "em", "con", "chau", "ong", "ba", "me", "chu", "bac", "co", "di",
            "toi", "ta", "ban", "no", "ho", "chung", "nguoi", "minh", "ai", "gi",
            // classifiers, numbers, quantifiers
            "cai", "chiec", "mot", "bon", "nam", "sau", "bay", "tam", "chin", "muoi",
            "tram", "ngan", "trieu", "ty", "khong", "nhieu", "it", "nua", "luon", "het",
            // particles, prepositions, conjunctions
            "khi", "nhung", "trong", "nha", "cho", "la", "va", "voi", "cung", "nhu",
            "ma", "nao", "dau", "sao", "the", "nay", "kia", "day", "ay", "tren", "duoi",
            "ngoai", "truoc", "sau", "giua", "ben", "canh", "gan", "xa", "ve", "tu",
            "den", "qua", "vao", "ra", "len", "xuong", "hoac", "neu", "thi",
            "vi", "nen", "de", "do", "boi", "lai", "cu", "hay", "roi", "chua", "van",
            "sap", "moi", "vua", "da", "dang", "se", "phai", "bi", "duoc", "rat", "lam",
            // verbs & common subtitle words
            "thay", "xem", "nghe", "noi", "biet", "hieu", "muon", "can", "thich", "yeu",
            "ghet", "an", "uong", "ngu", "ngoi", "dung", "chay", "tao", "lay", "dua",
            "nhan", "giu", "bo", "quen", "nho", "tin", "so", "lo", "vui", "buon",
            "giup", "cuu", "chet", "song", "mau", "nhanh", "cham", "quay", "keo",
            "xin", "phim", "trai", "theo", "quan", "mang", "chia", "loi", "cong", "than",
            "binh", "thong", "phong", "khoa", "nhin", "cuoi", "chuyen", "thuong", "truong",
            // adjectives
            "tot", "xau", "sai", "that", "gia", "cao", "thap", "to", "be", "lon",
            "nang", "nhe", "nong", "lanh", "am", "mat", "sang", "dep", "kho",
            // time
            "ngay", "gio", "phut", "giay", "tuan", "thang", "tien",
            // nature, places, everyday objects (including Vietnamese `oo` loanwords)
            "troi", "dat", "nuoc", "lua", "may", "mua", "bien", "nui", "rung", "cay",
            "hoa", "chim", "ca", "duong", "pho", "lang", "dong", "tay", "xe", "cua",
            "boong", "xoong", "soong", "mooc", "cooc",
            // common given names & unspaced Vietnamese place names
            "lan", "mai", "hai", "huong", "linh", "trang", "tuan", "hung", "thanh",
            "quang", "phuong", "thuy", "ngan", "duc", "giang", "kim", "nga",
            "thao", "kien", "phuc", "son", "hieu",
            "vietnam", "hanoi", "saigon", "danang",
        )

        /** Word-final consonants that never occur at the end of a native Vietnamese word. */
        private val NON_VIETNAMESE_FINAL_CHARS = setOf('b', 'd', 'k', 'l', 'r', 's', 'v', 'x')

        /** Letters that do not exist in the Vietnamese alphabet. */
        private val ENGLISH_EXCLUSIVE_CHARS = charArrayOf('j', 'w', 'z', 'f')

        /**
         * Letter combinations that never occur in standard native Vietnamese orthography, used as
         * a safe signal that a token is foreign. Vietnamese `oo` loanwords (`boong`, `xoong`, ...)
         * are explicitly protected via [VIETNAMESE_STOP_WORDS].
         */
        private val ENGLISH_ONLY_CLUSTERS: Array<String> = arrayOf(
            "tion", "sion", "ight", "ough",
            "sh", "ck", "wh", "wr", "kn", "ee", "ea", "oo", "ou", "ow",
            "kr", "kl", "br", "bl", "dr", "fl", "fr", "gl", "gr", "pl", "pr",
            "sl", "sp", "st", "sk", "sm", "sn", "sw", "tw", "dw",
        )

        private val ENGLISH_VOWELS = setOf('a', 'e', 'i', 'o', 'u', 'y')

        private val SUFFIX_RULES: List<Pair<String, String>> = listOf(
            "tious" to "sớt", "cious" to "sớt", "tion" to "sần", "sion" to "sần",
            "ture" to "chơ", "dger" to "giơ", "tcher" to "chơ", "cher" to "chơ",
            "sher" to "sơ", "ther" to "đơ", "ger" to "giơ", "ster" to "xờ tơ",
            "ble" to "bồ", "ple" to "pồ", "tle" to "tồ", "dle" to "đồ",
            "fle" to "phồ", "gle" to "gồ", "cle" to "cồ", "kle" to "cồ",
        )

        private val VOWEL_DIGRAPH_RULES: List<Pair<String, String>> = listOf(
            "ought" to "ót", "eigh" to "ây", "ight" to "ai", "ough" to "âu", "augh" to "o",
            "ee" to "i", "ea" to "i", "ie" to "i", "ei" to "ây", "oo" to "u",
            "ou" to "ao", "ow" to "âu", "oy" to "oi", "oi" to "oi",
            "ay" to "ây", "ey" to "ây", "ai" to "ai",
            "au" to "o", "aw" to "o", "ew" to "iu", "ue" to "u", "oa" to "ô", "oe" to "ô",
        )

        private val CONSONANT_DIGRAPH_RULES: List<Pair<String, String>> = listOf(
            "tch" to "ch", "dge" to "gi", "sch" to "s", "ck" to "c",
            "sh" to "s", "ch" to "ch", "th" to "th", "ph" to "ph",
            "wh" to "u", "wr" to "r", "kn" to "n", "qu" to "qu", "ng" to "ng", "tz" to "t",
        )

        private val VALID_VN_ONSETS: Set<String> = setOf(
            "", "b", "c", "ch", "d", "đ", "g", "gh", "gi", "h", "k", "kh",
            "l", "m", "n", "ng", "ngh", "nh", "p", "ph", "qu", "r", "s", "t", "th", "tr", "v", "x",
        )

        private val EPENTHETIC_ONSET_MAP: Map<String, String> = mapOf(
            "s" to "xờ", "x" to "xờ", "b" to "bờ", "c" to "cờ", "k" to "cờ", "ch" to "cờ",
            "d" to "đờ", "đ" to "đờ", "p" to "pờ", "ph" to "phờ", "g" to "gờ", "t" to "tờ",
        )

        private val OFFGLIDE_VOWELS: Set<String> = setOf(
            "ai", "ao", "au", "ây", "eo", "êu", "iu", "oi", "ôi", "ơi", "ui", "ưu",
        )

        private val STOP_CODAS: Set<String> = setOf("c", "ch", "p", "t")

        private val ACUTE_VOWEL_MAP: Map<Char, Char> = mapOf(
            'a' to 'á', 'ă' to 'ắ', 'â' to 'ấ', 'e' to 'é', 'ê' to 'ế',
            'i' to 'í', 'o' to 'ó', 'ô' to 'ố', 'ơ' to 'ớ', 'u' to 'ú', 'ư' to 'ứ', 'y' to 'ý',
        )

        private val TONED_VOWELS: Set<Char> = setOf(
            'á', 'ắ', 'ấ', 'é', 'ế', 'í', 'ó', 'ố', 'ớ', 'ú', 'ứ', 'ý',
            'à', 'ằ', 'ầ', 'è', 'ề', 'ì', 'ò', 'ồ', 'ờ', 'ù', 'ừ', 'ỳ',
            'ả', 'ẳ', 'ẩ', 'ẻ', 'ể', 'ỉ', 'ỏ', 'ổ', 'ở', 'ủ', 'ử', 'ỷ',
            'ã', 'ẵ', 'ẫ', 'ẽ', 'ễ', 'ĩ', 'õ', 'ỗ', 'ỡ', 'ũ', 'ữ', 'ỹ',
            'ạ', 'ặ', 'ậ', 'ẹ', 'ệ', 'ị', 'ọ', 'ộ', 'ợ', 'ụ', 'ự', 'ỵ',
        )

        private val FRONT_VOWEL_STARTS: Set<Char> = setOf(
            'e', 'ê', 'i', 'y', 'é', 'ế', 'í', 'ý',
            'è', 'ề', 'ì', 'ẻ', 'ể', 'ỉ', 'ẽ', 'ễ', 'ĩ', 'ẹ', 'ệ', 'ị',
        )

        private val SECOND_CHAR_ACCENT_DIPHTHONGS: Set<String> = setOf(
            "oa", "oe", "uy", "uê", "iê", "uô", "ươ", "ia", "ua", "ưa",
        )

        /** Characters that unambiguously belong to Vietnamese accented orthography. */
        private val VIETNAMESE_SPECIFIC_CHARS = charArrayOf(
            'à', 'á', 'ả', 'ã', 'ạ', 'ă', 'ằ', 'ắ', 'ẳ', 'ẵ', 'ặ', 'â', 'ầ', 'ấ', 'ẩ', 'ẫ', 'ậ',
            'è', 'é', 'ẻ', 'ẽ', 'ẹ', 'ê', 'ề', 'ế', 'ể', 'ễ', 'ệ',
            'ì', 'í', 'ỉ', 'ĩ', 'ị',
            'ò', 'ó', 'ỏ', 'õ', 'ọ', 'ô', 'ồ', 'ố', 'ổ', 'ỗ', 'ộ', 'ơ', 'ờ', 'ớ', 'ở', 'ỡ', 'ợ',
            'ù', 'ú', 'ủ', 'ũ', 'ụ', 'ư', 'ừ', 'ứ', 'ử', 'ữ', 'ự',
            'ỳ', 'ý', 'ỷ', 'ỹ', 'ỵ',
            'đ',
            'À', 'Á', 'Ả', 'Ã', 'Ạ', 'Ă', 'Ằ', 'Ắ', 'Ẳ', 'Ẵ', 'Ặ', 'Â', 'Ầ', 'Ấ', 'Ẩ', 'Ẫ', 'Ậ',
            'È', 'É', 'Ẻ', 'Ẽ', 'Ẹ', 'Ê', 'Ề', 'Ế', 'Ể', 'Ễ', 'Ệ',
            'Ì', 'Í', 'Ỉ', 'Ĩ', 'Ị',
            'Ò', 'Ó', 'Ỏ', 'Õ', 'Ọ', 'Ô', 'Ồ', 'Ố', 'Ổ', 'Ỗ', 'Ộ', 'Ơ', 'Ờ', 'Ớ', 'Ở', 'Ỡ', 'Ợ',
            'Ù', 'Ú', 'Ủ', 'Ũ', 'Ụ', 'Ư', 'Ừ', 'Ứ', 'Ử', 'Ữ', 'Ự',
            'Ỳ', 'Ý', 'Ỷ', 'Ỹ', 'Ỵ',
            'Đ',
        ).toSet()

        private val ACRONYM_SPELLOUT: Map<Char, String> = mapOf(
            'A' to "ây", 'B' to "bi", 'C' to "xi", 'D' to "đi", 'E' to "i",
            'F' to "ép", 'G' to "giê", 'H' to "hát", 'I' to "ai", 'J' to "giây",
            'K' to "cây", 'L' to "e lờ", 'M' to "em", 'N' to "en", 'O' to "ô",
            'P' to "pi", 'Q' to "kiu", 'R' to "a rờ", 'S' to "ét", 'T' to "ti",
            'U' to "u", 'V' to "vi", 'W' to "đắp liu", 'X' to "ích", 'Y' to "quai",
            'Z' to "dét",
        )
    }

    /**
     * Transliterates [text] by identifying multi-word/hyphenated English names and phrases,
     * dictionary matches, true acronyms, and unknown foreign proper names while preserving URLs,
     * emails, punctuation, and Vietnamese words (including ALL-CAPS and diacritic-less lines).
     */
    fun transliterate(text: String): String {
        if (text.isBlank()) return text

        val dict = dictionaryProvider()
        val phrasesByFirstWord = dict.phrasesByFirstWord
        val words = dict.words
        val sentenceContext = analyzeSentenceContext(text)
        val protectedSpans = findProtectedSpans(text)
        val sb = StringBuilder(text.length + 32)
        var skipUntil = 0
        var protectedIdx = 0

        for (match in TOKEN_REGEX.findAll(text)) {
            val matchStart = match.range.first
            val matchEndExclusive = match.range.last + 1
            if (matchStart < skipUntil) continue

            while (protectedIdx < protectedSpans.size && protectedSpans[protectedIdx].last < matchStart) {
                protectedIdx++
            }
            if (protectedIdx < protectedSpans.size) {
                val span = protectedSpans[protectedIdx]
                if (matchStart in span) {
                    sb.append(text, matchStart, span.last + 1)
                    skipUntil = span.last + 1
                    continue
                }
            }

            val token = match.value
            val isWord = match.groups[1] != null
            if (!isWord) {
                sb.append(token)
                continue
            }

            val phraseEnd = tryAppendMatchedPhrase(
                text = text,
                matchStart = matchStart,
                token = token,
                phrasesByFirstWord = phrasesByFirstWord,
                sentenceContext = sentenceContext,
                out = sb,
            )
            if (phraseEnd >= 0) {
                skipUntil = consumeTrailingPossessive(text, phraseEnd)
                continue
            }

            sb.append(transliterateSingleToken(token, words, sentenceContext))
            skipUntil = matchEndExclusive
        }

        return sb.toString()
    }

    private fun analyzeSentenceContext(text: String): SentenceContext {
        var letterWords = 0
        var allUpperWords = 0
        var hasViDiacritics = false
        var inWord = false
        var wordHasLetter = false
        var wordAllUpper = true

        for (ch in text) {
            if (!hasViDiacritics && ch in VIETNAMESE_SPECIFIC_CHARS) {
                hasViDiacritics = true
            }
            if (ch.isLetter()) {
                if (!inWord) {
                    inWord = true
                    wordHasLetter = true
                    wordAllUpper = ch.isUpperCase()
                } else if (!ch.isUpperCase()) {
                    wordAllUpper = false
                }
            } else if (ch != '\'' && ch != '’') {
                if (inWord && wordHasLetter) {
                    letterWords++
                    if (wordAllUpper) allUpperWords++
                }
                inWord = false
                wordHasLetter = false
                wordAllUpper = true
            }
        }
        if (inWord && wordHasLetter) {
            letterWords++
            if (wordAllUpper) allUpperWords++
        }

        val isAllCaps = allUpperWords >= MIN_ALL_CAPS_SENTENCE_WORDS &&
            allUpperWords * ALL_CAPS_NUMERATOR >= letterWords * ALL_CAPS_THRESHOLD
        return SentenceContext(
            isAllCapsSentence = isAllCaps,
            hasVietnameseDiacritics = hasViDiacritics,
        )
    }

    private fun findProtectedSpans(text: String): List<IntRange> {
        val mightContainUrlOrEmail = text.contains("://") ||
            text.contains('@') ||
            text.contains("www.", ignoreCase = true)
        if (!mightContainUrlOrEmail) return emptyList()
        return URL_EMAIL_REGEX.findAll(text).map { it.range }.toList()
    }

    private fun tryAppendMatchedPhrase(
        text: String,
        matchStart: Int,
        token: String,
        phrasesByFirstWord: Map<String, List<TtsPhoneticDictionary.PhraseEntry>>,
        sentenceContext: SentenceContext,
        out: StringBuilder,
    ): Int {
        if (phrasesByFirstWord.isEmpty()) return -1
        if (matchStart > 0 && isWordBoundaryChar(text[matchStart - 1])) return -1

        val normalizedFirst = normalizeLookupToken(token)
        val candidates = phrasesByFirstWord[normalizedFirst] ?: return -1

        for (candidate in candidates) {
            val endIndex = matchPhraseAt(text, matchStart, candidate.rawKey)
            if (endIndex < 0) continue
            val matchedSlice = text.substring(matchStart, endIndex)
            if (!candidate.caseRule.matches(matchedSlice, sentenceContext.isAllCapsVietnameseSentence)) {
                continue
            }
            out.append(candidate.phonetic)
            return endIndex
        }
        return -1
    }

    private fun matchPhraseAt(text: String, startIndex: Int, rawKey: String): Int {
        var ti = startIndex
        var ki = 0
        val textLen = text.length
        val keyLen = rawKey.length

        while (ki < keyLen) {
            if (ti >= textLen) return -1
            val kc = rawKey[ki]
            if (kc == ' ') {
                if (!text[ti].isWhitespace()) return -1
                while (ti < textLen && text[ti].isWhitespace()) ti++
                ki++
                continue
            }
            if (normalizeMatchChar(text[ti]) != kc) return -1
            ti++
            ki++
        }

        if (ti < textLen && isWordBoundaryChar(text[ti])) return -1
        return ti
    }

    private fun consumeTrailingPossessive(text: String, endIndex: Int): Int {
        if (endIndex + 2 > text.length) return endIndex
        val quote = text[endIndex]
        val sChar = text[endIndex + 1]
        val isPossessive = (quote == '\'' || quote == '’') && (sChar == 's' || sChar == 'S')
        if (!isPossessive) return endIndex
        val afterPossessive = endIndex + 2
        return if (afterPossessive == text.length || !isWordBoundaryChar(text[afterPossessive])) {
            afterPossessive
        } else {
            endIndex
        }
    }

    private fun normalizeMatchChar(ch: Char): Char = when (ch) {
        '’' -> '\''
        in 'A'..'Z' -> (ch.code + 32).toChar()
        else -> ch.lowercaseChar()
    }

    private fun normalizeLookupToken(token: String): String =
        token.replace('’', '\'').lowercase(Locale.ROOT)

    private fun transliterateSingleToken(
        token: String,
        dictionaryWords: Map<String, TtsPhoneticDictionary.WordEntry>,
        sentenceContext: SentenceContext,
    ): String {
        if (token.any { it in VIETNAMESE_SPECIFIC_CHARS }) {
            return token
        }

        // Possessive 's / ’s / 'S (e.g. John's, John’s, JOHN'S): transliterate base name only.
        val baseToken = stripPossessiveSuffix(token)
        val lowerBase = normalizeLookupToken(baseToken)

        // 1. Direct dictionary match respecting entry case rules (ANY / UPPER_ONLY / CAPITALIZED_ONLY).
        val dictEntry = dictionaryWords[lowerBase]
        if (dictEntry != null && dictEntry.caseRule.matches(baseToken, sentenceContext.isAllCapsVietnameseSentence)) {
            return dictEntry.phonetic
        }

        // 2. Known Vietnamese stop word: leave untouched.
        if (VIETNAMESE_STOP_WORDS.contains(lowerBase)) {
            return token
        }

        // 3. True initialism / acronym match guarded against ALL-CAPS Vietnamese & pronounceable words.
        if (shouldSpellOutAcronym(baseToken, sentenceContext)) {
            return baseToken.map { ACRONYM_SPELLOUT[it] ?: it.toString() }.joinToString(" ")
        }

        // 4. Fallback context-aware G2P syllabification for unknown English proper names.
        if (isLikelyEnglishProperName(baseToken, sentenceContext)) {
            val transliterated = applyRuleBasedPhonetics(baseToken)
            if (transliterated.isNotBlank() && !transliterated.equals(baseToken, ignoreCase = true)) {
                return transliterated
            }
        }

        return token
    }

    private fun stripPossessiveSuffix(token: String): String {
        if (token.length <= 2) return token
        val quote = token[token.length - 2]
        val suffix = token[token.length - 1]
        return if ((quote == '\'' || quote == '’') && (suffix == 's' || suffix == 'S')) {
            token.substring(0, token.length - 2)
        } else {
            token
        }
    }

    private fun shouldSpellOutAcronym(baseToken: String, sentenceContext: SentenceContext): Boolean {
        val len = baseToken.length
        if (len !in MIN_ACRONYM_LENGTH..MAX_CONSONANT_ACRONYM_LENGTH) return false
        if (!baseToken.all { it in 'A'..'Z' }) return false

        val hasAnyVowel = baseToken.any { it == 'A' || it == 'E' || it == 'I' || it == 'O' || it == 'U' || it == 'Y' }
        // Consonant-only tokens (KGB, BBC, CNN, HDR, MPV, VPN, CCTV, LGBT) cannot be Vietnamese words.
        if (!hasAnyVowel) return true

        // Avoid spelling out regular Vietnamese words (XIN, PHIM, TRAI, TRA) in ALL-CAPS subtitles.
        if (sentenceContext.isAllCapsSentence) return false

        if (len <= MAX_SHORT_ACRONYM_LENGTH) return true

        if (len == FOUR_LETTER_ACRONYM_LENGTH) {
            val hasBasicVowel = baseToken.any { it == 'A' || it == 'E' || it == 'I' || it == 'O' || it == 'U' }
            return !hasBasicVowel || hasThreeConsecutiveConsonants(baseToken)
        }

        return false
    }

    private fun hasThreeConsecutiveConsonants(upperToken: String): Boolean {
        var streak = 0
        for (ch in upperToken) {
            val isVowel = ch == 'A' || ch == 'E' || ch == 'I' || ch == 'O' || ch == 'U' || ch == 'Y'
            if (isVowel) {
                streak = 0
            } else {
                streak++
                if (streak >= 3) return true
            }
        }
        return false
    }

    private fun isLikelyEnglishProperName(token: String, sentenceContext: SentenceContext): Boolean {
        if (token.length < MIN_PROPER_NAME_LENGTH) return false
        if (!token.all { it.isLetter() }) return false
        val lower = token.lowercase(Locale.ROOT)
        if (VIETNAMESE_STOP_WORDS.contains(lower)) return false
        if (hasEnglishExclusiveLetter(lower) || hasEnglishOnlyCluster(lower)) return true

        // Vietnamese words are strictly monosyllabic (one contiguous vowel cluster) and never end
        // in b/d/k/l/r/s/v/x. For capitalized proper nouns (outside ALL-CAPS Vietnamese lines),
        // multi-syllable tokens like "Derek", "Leonard", "Baratheon", "Meredith" are safely foreign.
        if (token.length >= MIN_MULTISYLLABLE_NAME_LENGTH &&
            token.first().isUpperCase() &&
            !sentenceContext.isAllCapsVietnameseSentence
        ) {
            if (countVowelGroups(lower) >= 2 || hasNonVietnameseCoda(lower)) {
                return true
            }
        }
        return false
    }

    private fun countVowelGroups(lower: String): Int {
        var groups = 0
        var inVowel = false
        for (ch in lower) {
            val isV = ch in ENGLISH_VOWELS
            if (isV && !inVowel) {
                groups++
                inVowel = true
            } else if (!isV) {
                inVowel = false
            }
        }
        return groups
    }

    private fun hasNonVietnameseCoda(lower: String): Boolean {
        val last = lower.last()
        if (last in NON_VIETNAMESE_FINAL_CHARS) return true
        return last == 'g' && lower.length >= 2 && lower[lower.length - 2] != 'n'
    }

    private fun hasEnglishExclusiveLetter(lower: String): Boolean =
        lower.any { it in ENGLISH_EXCLUSIVE_CHARS }

    private fun hasEnglishOnlyCluster(lower: String): Boolean =
        ENGLISH_ONLY_CLUSTERS.any { lower.contains(it) }

    /**
     * Context-aware grapheme-to-phoneme fallback with Vietnamese syllabification so unknown names
     * become space-separated Vietnamese-phonotactic syllables rather than unpronounceable blobs.
     */
    private fun applyRuleBasedPhonetics(name: String): String {
        val lower = name.lowercase(Locale.ROOT)
        val tailSyllables = mutableListOf<String>()
        var stem = lower
        var matchedSuffix = false

        for ((suffix, phonetic) in SUFFIX_RULES) {
            if (stem.length >= suffix.length + 2 && stem.endsWith(suffix)) {
                stem = stem.substring(0, stem.length - suffix.length)
                tailSyllables.add(0, phonetic)
                matchedSuffix = true
                break
            }
        }

        if (!matchedSuffix &&
            stem.length >= MIN_SILENT_E_STEM_LENGTH &&
            stem.endsWith('e') &&
            stem[stem.length - 2] !in ENGLISH_VOWELS &&
            stem.substring(0, stem.length - 1).any { it in ENGLISH_VOWELS }
        ) {
            stem = when {
                stem.endsWith("ce") -> stem.substring(0, stem.length - 2) + "s"
                stem.endsWith("dge") -> {
                    tailSyllables.add(0, "giơ")
                    stem.substring(0, stem.length - 3)
                }
                stem.endsWith("ge") -> {
                    tailSyllables.add(0, "giơ")
                    stem.substring(0, stem.length - 2)
                }
                else -> stem.substring(0, stem.length - 1)
            }
        }

        val units = tokenizePhoneticUnits(stem)
        val syllables = buildVietnameseSyllables(units, tailSyllables)
        val joined = syllables.filter { it.isNotEmpty() }.joinToString(" ")
        if (joined.isEmpty()) return name

        return if (name.first().isUpperCase()) {
            joined.replaceFirstChar { it.titlecase(Locale.ROOT) }
        } else {
            joined
        }
    }

    private fun tokenizePhoneticUnits(stem: String): List<PhoneticUnit> {
        val units = ArrayList<PhoneticUnit>(stem.length)
        var i = 0
        val n = stem.length

        while (i < n) {
            val vowelDigraph = matchPrefixRule(stem, i, VOWEL_DIGRAPH_RULES)
            if (vowelDigraph != null) {
                units.add(PhoneticUnit(isVowel = true, value = vowelDigraph.second))
                i += vowelDigraph.first.length
                continue
            }

            // R-controlled vowels ONLY reduce when 'r' is NOT followed by another vowel.
            if (i + 1 < n && stem[i + 1] == 'r' && stem[i] in "aeiou") {
                val nextIsVowel = i + 2 < n && stem[i + 2] in ENGLISH_VOWELS
                if (!nextIsVowel) {
                    val mapped = when (stem[i]) {
                        'a' -> "a"
                        'o' -> "o"
                        else -> "ơ"
                    }
                    units.add(PhoneticUnit(isVowel = true, value = mapped))
                    i += 2
                    continue
                }
            }

            val consonantDigraph = matchPrefixRule(stem, i, CONSONANT_DIGRAPH_RULES)
            if (consonantDigraph != null) {
                appendConsonantUnit(units, consonantDigraph.second)
                i += consonantDigraph.first.length
                continue
            }

            if (stem.startsWith("gh", i)) {
                if (i == 0) appendConsonantUnit(units, "g")
                i += 2
                continue
            }

            val ch = stem[i]
            if (ch in ENGLISH_VOWELS) {
                if (ch == 'y' && i == 0 && i + 1 < n && stem[i + 1] in ENGLISH_VOWELS) {
                    appendConsonantUnit(units, "d")
                } else {
                    val vowelVal = when (ch) {
                        'y' -> "i"
                        'o' -> "o"
                        else -> ch.toString()
                    }
                    units.add(PhoneticUnit(isVowel = true, value = vowelVal))
                }
                i++
                continue
            }

            val nextCh = if (i + 1 < n) stem[i + 1] else '\u0000'
            val mappedConsonant = mapSingleConsonant(ch, nextCh, isWordStart = i == 0)
            appendConsonantUnit(units, mappedConsonant)
            i++
        }

        return units
    }

    private fun matchPrefixRule(
        stem: String,
        offset: Int,
        rules: List<Pair<String, String>>,
    ): Pair<String, String>? {
        for (rule in rules) {
            if (stem.startsWith(rule.first, offset)) return rule
        }
        return null
    }

    private fun mapSingleConsonant(ch: Char, nextCh: Char, isWordStart: Boolean): String = when (ch) {
        'c' -> if (nextCh == 'e' || nextCh == 'i' || nextCh == 'y') "x" else "c"
        'g' -> if (nextCh == 'e' || nextCh == 'i' || nextCh == 'y') "gi" else "g"
        'j' -> "gi"
        'f' -> "ph"
        'w' -> "u"
        'z' -> "d"
        'k', 'q' -> "c"
        'd' -> "đ"
        'x' -> if (isWordStart) "x" else "c"
        else -> ch.toString()
    }

    private fun appendConsonantUnit(units: MutableList<PhoneticUnit>, consonant: String) {
        if (units.isNotEmpty() && !units.last().isVowel && units.last().value == consonant) return
        units.add(PhoneticUnit(isVowel = false, value = consonant))
    }

    private fun buildVietnameseSyllables(
        units: List<PhoneticUnit>,
        tailSyllables: List<String>,
    ): List<String> {
        val vowelIndices = ArrayList<Int>(units.size)
        for (idx in units.indices) {
            if (units[idx].isVowel) vowelIndices.add(idx)
        }
        if (vowelIndices.isEmpty()) return tailSyllables

        val syllables = ArrayList<String>(vowelIndices.size + tailSyllables.size + 1)
        val firstV = vowelIndices[0]
        val leadCons = (0 until firstV).map { units[it].value }
        var currentOnset = resolveLeadingOnset(leadCons, syllables)

        for (viPos in vowelIndices.indices) {
            val vIdx = vowelIndices[viPos]
            val vowel = units[vIdx].value
            val coda: String
            val upcomingOnset: String

            if (viPos + 1 < vowelIndices.size) {
                val nextVIdx = vowelIndices[viPos + 1]
                val midCons = (vIdx + 1 until nextVIdx).map { units[it].value }
                when {
                    midCons.isEmpty() -> {
                        coda = ""
                        upcomingOnset = ""
                    }
                    midCons.size == 1 -> {
                        coda = ""
                        upcomingOnset = midCons[0]
                    }
                    else -> {
                        val lastTwo = midCons[midCons.size - 2] + midCons[midCons.size - 1]
                        if (lastTwo in VALID_VN_ONSETS) {
                            coda = mapToVietnameseCoda(midCons.subList(0, midCons.size - 2))
                            upcomingOnset = lastTwo
                        } else {
                            coda = mapToVietnameseCoda(midCons.subList(0, midCons.size - 1))
                            upcomingOnset = midCons.last()
                        }
                    }
                }
            } else {
                val remCons = (vIdx + 1 until units.size).map { units[it].value }
                coda = mapToVietnameseCoda(remCons)
                upcomingOnset = ""
            }

            syllables.add(formatVietnameseSyllable(currentOnset, vowel, coda))
            currentOnset = upcomingOnset
        }

        syllables.addAll(tailSyllables)
        return syllables
    }

    private fun resolveLeadingOnset(leadCons: List<String>, outSyllables: MutableList<String>): String {
        if (leadCons.isEmpty()) return ""
        if (leadCons.size == 1) return leadCons[0]

        val lastTwo = leadCons[leadCons.size - 2] + leadCons[leadCons.size - 1]
        if (lastTwo in VALID_VN_ONSETS) {
            if (leadCons.size >= 3) {
                EPENTHETIC_ONSET_MAP[leadCons[0]]?.let(outSyllables::add)
            }
            return lastTwo
        }

        EPENTHETIC_ONSET_MAP[leadCons[0]]?.let(outSyllables::add)
        return leadCons.last()
    }

    private fun mapToVietnameseCoda(consonants: List<String>): String {
        for (c in consonants) {
            when (c) {
                "r", "h", "w", "y", "u" -> continue
                "c", "k", "g", "x" -> return "c"
                "p", "b", "f", "ph", "v" -> return "p"
                "t", "d", "đ", "th", "s", "z" -> return "t"
                "ch", "sh" -> return "ch"
                "ng" -> return "ng"
                "nh" -> return "nh"
                "m" -> return "m"
                "n", "l" -> return "n"
            }
        }
        return ""
    }

    private fun formatVietnameseSyllable(rawOnset: String, rawVowel: String, rawCoda: String): String {
        var onset = if (rawOnset in VALID_VN_ONSETS || rawOnset == "u") rawOnset else ""
        var vowel = if (rawVowel == "o" && rawCoda.isEmpty()) "ô" else rawVowel
        var coda = if (vowel in OFFGLIDE_VOWELS) "" else rawCoda

        if (coda == "ch" && vowel !in setOf("a", "ê", "i")) {
            coda = if (vowel in setOf("ơ", "e", "o", "ô", "u", "ư")) "t" else "c"
        }
        if (coda == "nh" && vowel !in setOf("a", "ê", "i")) {
            coda = "n"
        }
        if (coda in STOP_CODAS) {
            vowel = applyAcuteTone(vowel)
        }

        if (onset == "u") {
            return formatWGlideSyllable(vowel, coda)
        }

        val isFrontVowel = vowel.isNotEmpty() && vowel[0] in FRONT_VOWEL_STARTS
        onset = when {
            onset == "c" && isFrontVowel -> "k"
            onset == "k" && !isFrontVowel -> "c"
            onset == "g" && isFrontVowel -> "gh"
            onset == "ng" && isFrontVowel -> "ngh"
            else -> onset
        }

        return when {
            onset == "gi" && vowel == "i" -> "gi$coda"
            onset == "gi" && vowel == "í" -> "gí$coda"
            onset == "qu" && vowel == "u" -> "cu$coda"
            onset == "qu" && vowel == "ú" -> "cú$coda"
            else -> "$onset$vowel$coda"
        }
    }

    private fun formatWGlideSyllable(vowel: String, coda: String): String {
        val isStop = coda in STOP_CODAS
        return when {
            vowel.startsWith('a') || vowel.startsWith('á') ->
                if (isStop) "oá$coda" else "oa${vowel.drop(1)}$coda"
            vowel.startsWith('e') || vowel.startsWith('é') ->
                if (isStop) "oé$coda" else "oe${vowel.drop(1)}$coda"
            vowel.startsWith('i') || vowel.startsWith('í') ->
                (if (isStop) "uý" else "uy") + coda
            vowel.startsWith('o') || vowel.startsWith('ô') || vowel.startsWith('ó') || vowel.startsWith('ố') ->
                (if (isStop) "uố" else "uô") + coda
            vowel.startsWith('ơ') || vowel.startsWith('ớ') ->
                (if (isStop) "uớ" else "uơ") + coda
            else -> "$vowel$coda"
        }
    }

    private fun applyAcuteTone(vowel: String): String {
        if (vowel.any { it in TONED_VOWELS }) return vowel
        if (vowel.length == 1) {
            return (ACUTE_VOWEL_MAP[vowel[0]] ?: vowel[0]).toString()
        }
        return if (vowel in SECOND_CHAR_ACCENT_DIPHTHONGS) {
            val accented = ACUTE_VOWEL_MAP[vowel[1]] ?: vowel[1]
            "${vowel[0]}$accented"
        } else {
            val accented = ACUTE_VOWEL_MAP[vowel[0]] ?: vowel[0]
            "$accented${vowel.substring(1)}"
        }
    }
}
