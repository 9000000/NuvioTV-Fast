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

    companion object {
        private val TOKEN_REGEX = Regex("([\\p{L}\\p{N}']+)|([^\\p{L}\\p{N}']+)")

        private fun isWordBoundaryChar(ch: Char): Boolean =
            ch == '_' || Character.isLetterOrDigit(ch)
        /**
         * Common non-diacritic Vietnamese words that might look like English words but must
         * NEVER be transliterated when appearing in Vietnamese subtitles.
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
            "den", "qua", "di", "vao", "ra", "len", "xuong", "hoac", "neu", "thi",
            "vi", "nen", "de", "do", "boi", "lai", "cu", "hay", "roi", "chua", "van",
            "sap", "moi", "vua", "da", "dang", "se", "phai", "bi", "duoc", "rat", "lam",
            // verbs
            "thay", "xem", "nghe", "noi", "biet", "hieu", "muon", "can", "thich", "yeu",
            "ghet", "an", "uong", "ngu", "ngoi", "dung", "chay", "tao", "lay", "dua",
            "nhan", "giu", "bo", "quen", "nho", "tin", "so", "lo", "vui", "buon",
            "giup", "cuu", "chet", "song", "mau", "nhanh", "cham", "quay", "keo",
            // adjectives
            "tot", "xau", "sai", "that", "gia", "cao", "thap", "to", "nho", "be", "lon",
            "nang", "nhe", "nong", "lanh", "am", "mat", "sang", "toi", "dep", "kho",
            // time
            "ngay", "gio", "phut", "giay", "tuan", "thang", "tien",
            // nature, places, everyday objects
            "troi", "dat", "nuoc", "lua", "may", "mua", "bien", "nui", "rung", "cay",
            "hoa", "chim", "ca", "duong", "pho", "lang", "dong", "tay", "xe", "cua",
            // common given names
            "lan", "mai", "hai", "huong", "linh", "trang", "tuan", "hung", "thanh",
            "quang", "phuong", "thuy", "ngan", "duc", "giang", "van", "kim", "nga",
            "thao", "kien", "phuc", "son", "hieu", "trieu"
        )

        /**
         * Dictionary keys that are also everyday Vietnamese words once diacritics are stripped.
         * They only transliterate when the source token is capitalised (a proper noun).
         */
        private val AMBIGUOUS_VIETNAMESE_KEYS: Set<String> = setOf("chen", "don", "mia", "sam")

        /** Letters that do not exist in the Vietnamese alphabet. */
        private val ENGLISH_EXCLUSIVE_CHARS = charArrayOf('j', 'w', 'z', 'f')

        /**
         * Letter combinations that never occur in Vietnamese orthography, used as a safe signal
         * that a token is foreign. Vietnamese-legal clusters (`th`, `tr`, `ch`, `nh`, `ng`,
         * `ph`, `kh`, `gi`, `qu`) are deliberately absent.
         */
        private val ENGLISH_ONLY_CLUSTERS: Array<String> = arrayOf(
            "tion", "sion", "ight", "ough",
            "sh", "ck", "wh", "wr", "kn", "ee", "ea", "oo", "ou", "ow",
            "kr", "kl", "br", "bl", "dr", "fl", "fr", "gl", "gr", "pl", "pr",
            "sl", "sp", "st", "sk", "sm", "sn", "sw", "tw", "dw"
        )

        /** Vietnamese vowel nuclei, used to detect a silent trailing `e` in English names. */
        private val VOWEL_CHARS = "aeiouyàáảãạăâèéẻẽẹêìíỉĩịòóỏõọôơùúủũụưỳýỷỹỵ".toSet()

        /**
         * Greedy longest-match rewrite table used by [applyRuleBasedPhonetics]. Ordered by
         * descending key length so multi-letter graphemes win over single letters. Only graphemes
         * that are genuinely different from Vietnamese orthography are listed; everything else is
         * copied through so the `vi-VN` voice can read it.
         */
        private val PHONETIC_RULES: List<Pair<String, String>> = listOf(
            "ought" to "ót", "tion" to "sần", "sion" to "sần", "eigh" to "ây", "ight" to "ai",
            "ough" to "âu", "augh" to "a",
            "tch" to "ch", "dge" to "gi", "sch" to "s",
            "ck" to "c", "sh" to "s", "wh" to "u", "wr" to "r", "kn" to "n", "gh" to "",
            "ph" to "ph", "th" to "th", "ch" to "ch", "qu" to "qu", "ng" to "ng", "nh" to "nh",
            "ee" to "i", "ea" to "i", "ie" to "i", "oo" to "u", "ou" to "au", "ow" to "âu",
            "oy" to "oi", "ay" to "ây", "ey" to "ây", "ai" to "ai", "oi" to "oi", "au" to "au",
            "aw" to "o", "ew" to "iu", "ue" to "u", "oa" to "oa", "oe" to "o",
            "er" to "ơ", "ir" to "ơ", "ur" to "ơ", "or" to "o", "ar" to "a",
            "j" to "gi", "w" to "u", "z" to "d", "f" to "ph", "y" to "i"
        )

        /** Characters that unambiguously belong to Vietnamese or other non-English alphabets. */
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
            'Đ'
        ).toSet()

        private val ACRONYM_SPELLOUT: Map<Char, String> = mapOf(
            'A' to "ây", 'B' to "bi", 'C' to "xi", 'D' to "đi", 'E' to "i",
            'F' to "ép", 'G' to "giê", 'H' to "hát", 'I' to "ai", 'J' to "giây",
            'K' to "cây", 'L' to "e lờ", 'M' to "em", 'N' to "en", 'O' to "ô",
            'P' to "pi", 'Q' to "kiu", 'R' to "a rờ", 'S' to "ét", 'T' to "ti",
            'U' to "u", 'V' to "vi", 'W' to "đắp liu", 'X' to "ích", 'Y' to "quai",
            'Z' to "dét"
        )
    }

    /**
     * Transliterates [text] by identifying multi-word English names/phrases, dictionary matches,
     * acronyms, and foreign proper names, mapping them to Vietnamese phonetics.
     */
    fun transliterate(text: String): String {
        if (text.isBlank()) return text
        if (text.startsWith("http://") || text.startsWith("https://")) return text

        val dict = dictionaryProvider()
        val phrasesByFirstWord = dict.phrasesByFirstWord
        val words = dict.words
        val lowerText = text.lowercase(Locale.ROOT)
        val sb = StringBuilder(text.length + 32)
        var skipUntil = 0

        for (match in TOKEN_REGEX.findAll(text)) {
            val matchStart = match.range.first
            val matchEndExclusive = match.range.last + 1
            if (matchStart < skipUntil) continue

            val token = match.value
            val isWord = match.groups[1] != null

            if (!isWord) {
                sb.append(token)
                continue
            }

            // O(1) multi-word phrase lookup indexed by first word (zero per-cue regex compilation).
            if (phrasesByFirstWord.isNotEmpty() &&
                (matchStart == 0 || !isWordBoundaryChar(text[matchStart - 1]))
            ) {
                val candidates = phrasesByFirstWord[token.lowercase(Locale.ROOT)]
                if (candidates != null) {
                    var matchedPhrase: TtsPhoneticDictionary.PhraseEntry? = null
                    for (candidate in candidates) {
                        val endIndex = matchStart + candidate.rawKey.length
                        if (endIndex <= lowerText.length &&
                            lowerText.startsWith(candidate.rawKey, matchStart) &&
                            (endIndex == text.length || !isWordBoundaryChar(text[endIndex]))
                        ) {
                            matchedPhrase = candidate
                            break
                        }
                    }
                    if (matchedPhrase != null) {
                        sb.append(matchedPhrase.phonetic)
                        skipUntil = matchStart + matchedPhrase.rawKey.length
                        continue
                    }
                }
            }

            sb.append(transliterateSingleToken(token, words))
            skipUntil = matchEndExclusive
        }

        return sb.toString()
    }

    private fun transliterateSingleToken(token: String, dictionaryWords: Map<String, String>): String {
        // If token has Vietnamese specific accented characters, it is definitely Vietnamese
        if (token.any { it in VIETNAMESE_SPECIFIC_CHARS }) {
            return token
        }

        // Possessive 's (e.g. John's, Stark's): transliterate the base name only. The trailing
        // "'s" is dropped instead of appending " của", because appending it after the name
        // produced ungrammatical Vietnamese (e.g. "Giôn của xe hơi").
        var baseToken = token
        if (token.length > 2 && (token.endsWith("'s") || token.endsWith("’s"))) {
            baseToken = token.substring(0, token.length - 2)
        }

        val lowerBase = baseToken.lowercase(Locale.ROOT)

        // 1. Direct dictionary match. This runs BEFORE the stop-word check so that curated
        //    names ("cho", "day", "song", ...) are not shadowed by the Vietnamese stop list.
        val dictMatch = dictionaryWords[lowerBase]
        if (dictMatch != null && !isBlockedByAmbiguity(lowerBase, baseToken)) {
            return dictMatch
        }

        // 2. Known Vietnamese stop word: leave it untouched.
        if (VIETNAMESE_STOP_WORDS.contains(lowerBase)) {
            return token
        }

        // 3. Acronym match (e.g. FBI, CIA, MIT, KGB - 2 to 6 all-uppercase letters)
        if (baseToken.length in 2..6 && baseToken.all { it in 'A'..'Z' }) {
            return baseToken.map { ACRONYM_SPELLOUT[it] ?: it.toString() }.joinToString(" ")
        }

        // 4. Fallback rule-based transliteration for unknown English proper names
        if (isLikelyEnglishProperName(baseToken)) {
            val transliterated = applyRuleBasedPhonetics(baseToken)
            if (transliterated.isNotBlank() && !transliterated.equals(baseToken, ignoreCase = true)) {
                return transliterated
            }
        }

        return token
    }

    /**
     * Some dictionary keys double as everyday Vietnamese words without diacritics
     * (`chen` = chen, `don` = đón, `mia` = mía, `sam` = sấm). They must only fire for
     * capitalised proper nouns, never for lowercase Vietnamese text.
     */
    private fun isBlockedByAmbiguity(lowerKey: String, token: String): Boolean =
        lowerKey in AMBIGUOUS_VIETNAMESE_KEYS && !token.first().isUpperCase()

    private fun isLikelyEnglishProperName(token: String): Boolean {
        if (token.length < 3) return false
        if (!token.all { it.isLetter() }) return false
        val lower = token.lowercase(Locale.ROOT)
        if (VIETNAMESE_STOP_WORDS.contains(lower)) return false
        // Tokens without any English-exclusive letter or cluster are far more likely to be
        // plain Vietnamese written without diacritics, so they are left alone.
        return hasEnglishExclusiveLetter(lower) || hasEnglishOnlyCluster(lower)
    }

    private fun hasEnglishExclusiveLetter(lower: String): Boolean =
        lower.any { it in ENGLISH_EXCLUSIVE_CHARS }

    private fun hasEnglishOnlyCluster(lower: String): Boolean =
        ENGLISH_ONLY_CLUSTERS.any { lower.contains(it) }

    /**
     * Grapheme-to-phoneme fallback for names the dictionary does not cover. Rewrites the most
     * English-typical clusters and vowels into Vietnamese-friendly syllables instead of copying
     * the Latin spelling, which the `vi-VN` voice would otherwise read as gibberish.
     */
    private fun applyRuleBasedPhonetics(name: String): String {
        val lower = name.lowercase(Locale.ROOT)
        val sb = StringBuilder(lower.length + 8)
        var i = 0
        while (i < lower.length) {
            var matched = false
            for ((from, to) in PHONETIC_RULES) {
                if (lower.startsWith(from, i)) {
                    sb.append(to)
                    i += from.length
                    matched = true
                    break
                }
            }
            if (!matched) {
                sb.append(lower[i])
                i++
            }
        }

        var result = sb.toString()

        // Silent trailing 'e' (e.g. "strange" -> "xtrên", "bumblebee" already ends in a vowel).
        if (result.length > 3 && result.endsWith("e") &&
            result[result.length - 2].lowercaseChar() !in VOWEL_CHARS
        ) {
            result = result.dropLast(1)
        }

        // Collapse accidental duplicate consonants produced by the rewrites ("xt" + "t").
        if (result.length > 4) {
            val collapsed = StringBuilder(result.length)
            for (ch in result) {
                if (collapsed.isNotEmpty() && collapsed.last() == ch && ch.isLetter() && ch !in VOWEL_CHARS) continue
                collapsed.append(ch)
            }
            result = collapsed.toString()
        }

        return result.replaceFirstChar { it.titlecase(Locale.ROOT) }
    }
}
