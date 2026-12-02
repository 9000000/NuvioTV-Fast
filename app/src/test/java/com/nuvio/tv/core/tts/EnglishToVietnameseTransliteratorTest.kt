package com.nuvio.tv.core.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.util.Locale

class EnglishToVietnameseTransliteratorTest {

    private lateinit var parsedDict: TtsPhoneticDictionary.ParsedDictionary
    private lateinit var transliterator: EnglishToVietnameseTransliterator
    private var assetFile: File? = null

    @Before
    fun setUp() {
        assetFile = listOf(
            File("src/main/assets/tts_en_vi_dict.tsv"),
            File("app/src/main/assets/tts_en_vi_dict.tsv"),
        ).firstOrNull { it.exists() }

        val inputStream = if (assetFile != null) {
            FileInputStream(assetFile!!)
        } else {
            val sampleTsv = """
                # word	phonetic	case_rule
                tony stark	Tô ni Xờ tác
                doctor strange	Đốc tơ Xờ tơ ren
                john wick	Giôn Uých
                harry potter	Ha ri Pót tơ
                new york	Niu Oóc
                spider-man	Xờ pai đơ Men
                obi-wan	Ô bi Oan
                obi-wan kenobi	Ô bi Oan Kê nô bi
                fast & furious	Phát en Phiu ri ớt
                wi-fi	oai phai
                middle-earth	Mi đờ ớt
                feyd-rautha	Phây Rô tha
                k.o	cây ô	upper
                who	vê kép hát ô	upper
                us	iu ét	upper
                doctor who	Đốc tơ Hu
                chen	Chen	title
                don	Đôn	title
                thanos	Tha nốt
                hello	hê lô
                thank you	thanh kiu
                fbi	ép bi ai	upper
                cia	xi ai ây	upper
                usd	u ét đi	upper
                baines	Bên
                marcus	Mác cớt
                deadpool	Đét pun
                wolverine	Uôn vơ rin
                megatron	Mê ga tron
                grogu	Gờ rô gu
                john	Giôn
                covid	Cô vít
            """.trimIndent()
            sampleTsv.byteInputStream(Charsets.UTF_8)
        }

        parsedDict = TtsPhoneticDictionary.parseFromInputStream(inputStream)
        transliterator = EnglishToVietnameseTransliterator(parsedDict)
    }

    @Test
    fun dictionaryAssetHasZeroPhonotacticOrStructuralViolations() {
        val file = assetFile ?: return
        val seenKeys = HashSet<String>()
        val duplicates = mutableListOf<String>()
        val violations = mutableListOf<String>()

        file.readLines(Charsets.UTF_8).forEachIndexed { idx, raw ->
            val lineNo = idx + 1
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachIndexed
            val parts = trimmed.split('\t')
            if (parts.size < 2) {
                violations.add("L$lineNo malformed line: $raw")
                return@forEachIndexed
            }
            val normalizedKey = TtsPhoneticDictionary.normalizeKey(parts[0])
            val phonetic = parts[1].trim()
            if (!seenKeys.add(normalizedKey)) {
                duplicates.add("L$lineNo duplicate key '$normalizedKey'")
            }

            // Ensure no composite key (hyphen/dot/ampersand/space) ever lands in single-word map
            if (!TtsPhoneticDictionary.isSingleWordKey(normalizedKey)) {
                assertFalse(
                    "Composite key '$normalizedKey' must not be in single-word map",
                    parsedDict.words.containsKey(normalizedKey),
                )
            }

            val phoneticViolations = validateVietnamesePhonetics(phonetic)
            if (phoneticViolations.isNotEmpty()) {
                violations.add("L$lineNo '$normalizedKey' -> '$phonetic': ${phoneticViolations.joinToString("; ")}")
            }
        }

        assertTrue("Duplicate keys found: $duplicates", duplicates.isEmpty())
        assertTrue("Dictionary phonotactic violations:\n${violations.take(20).joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun transliteratesMultiWordCharacterAndPlaceNames() {
        val input = "Tôi đã gặp Tony Stark ở New York."
        val output = transliterator.transliterate(input)
        assertTrue("Got: $output", output.contains("Tô ni Xờ tác"))
        assertTrue("Got: $output", output.contains("Niu Oóc"))
        assertFalse(output.contains("Tony Stark"))
        assertFalse(output.contains("New York"))
    }

    @Test
    fun transliteratesHyphenatedAndDottedDictionaryEntries() {
        assertEquals("Xờ pai đơ Men đang cứu thành phố.", transliterator.transliterate("Spider-Man đang cứu thành phố."))
        assertEquals("Kết nối oai phai ở Mi đờ ớt.", transliterator.transliterate("Kết nối Wi-Fi ở Middle-Earth."))
        assertEquals("Ô bi Oan đã hạ gục đối thủ bằng cây ô!", transliterator.transliterate("Obi-Wan đã hạ gục đối thủ bằng K.O!"))
        assertEquals("Phây Rô tha xuất hiện.", transliterator.transliterate("Feyd-Rautha xuất hiện."))
        assertEquals("Ô bi Oan Kê nô bi", transliterator.transliterate("Obi-Wan Kenobi"))
    }

    @Test
    fun handlesCurlyApostrophesSingleQuotesAndUppercasePossessive() {
        val curly = transliterator.transliterate("John’s xe hơi đang ở King’s Landing.")
        assertTrue("Got: $curly", curly.contains("Giôn xe hơi"))
        assertTrue("Got: $curly", curly.contains("King xờ len đing"))
        assertFalse(curly.contains("’s"))

        val contraction = transliterator.transliterate("You’re welcome, Brian O’Conner!")
        assertTrue("Got: $contraction", contraction.contains("du a oen căm"))
        assertTrue("Got: $contraction", contraction.contains("Bờ rai ân Ô Co nơ"))

        val upperPossessive = transliterator.transliterate("JOHN'S CAR ĐANG CHẠY.")
        assertTrue("Got: $upperPossessive", upperPossessive.startsWith("Giôn"))
        assertFalse(upperPossessive.contains("JOHN'S"))

        val phrasePossessive = transliterator.transliterate("Tony Stark's xe hơi và Spider-Man’s bộ giáp.")
        assertTrue("Got: $phrasePossessive", phrasePossessive.contains("Tô ni Xờ tác xe hơi"))
        assertTrue("Got: $phrasePossessive", phrasePossessive.contains("Xờ pai đơ Men bộ giáp"))

        val singleQuoted = transliterator.transliterate("Họ gọi anh ta là 'Tony Stark' hoặc 'Thanos'.")
        assertEquals("Họ gọi anh ta là 'Tô ni Xờ tác' hoặc 'Tha nốt'.", singleQuoted)
    }

    @Test
    fun protectsAllCapsVietnameseSubtitlesWhileKeepingRealAcronyms() {
        assertEquals("XIN CHÀO CÁC BẠN!", transliterator.transliterate("XIN CHÀO CÁC BẠN!"))
        assertEquals("PHIM HÀNH ĐỘNG MỸ", transliterator.transliterate("PHIM HÀNH ĐỘNG MỸ"))
        assertEquals("ANH TRAI TÔI LÀ BÁC SĨ", transliterator.transliterate("ANH TRAI TÔI LÀ BÁC SĨ"))
        assertEquals("ĐỪNG CHEN LẤN!", transliterator.transliterate("ĐỪNG CHEN LẤN!"))

        val mixedAcronym = transliterator.transliterate("ĐẶC VỤ FBI VÀ CIA ĐANG ĐIỀU TRA.")
        assertEquals("ĐẶC VỤ ép bi ai VÀ xi ai ây ĐANG ĐIỀU TRA.", mixedAcronym)

        val consonantOnly = transliterator.transliterate("BỆNH VIỆN KGB")
        assertEquals("BỆNH VIỆN cây giê bi", consonantOnly)

        val covid = transliterator.transliterate("Dịch COVID-19")
        assertEquals("Dịch Cô vít-19", covid)

        // Pronounceable 4-6 letter ALL-CAPS names must not be spelled letter-by-letter
        val morgan = transliterator.transliterate("Đội trưởng MORGAN và CARL.")
        assertFalse("Must not spell MORGAN letter-by-letter: $morgan", morgan.contains("em ô"))
        assertFalse("Must not spell CARL letter-by-letter: $morgan", morgan.contains("xi ây"))
    }

    @Test
    fun respectsCaseSensitiveDictionaryFlags() {
        // "Doctor Who" -> Đốc tơ Hu, "WHO" -> vê kép hát ô, lowercase "who" untouched
        assertEquals("Đốc tơ Hu đang đến!", transliterator.transliterate("Doctor Who đang đến!"))
        assertEquals("Tổ chức vê kép hát ô thông báo.", transliterator.transliterate("Tổ chức WHO thông báo."))
        assertFalse(transliterator.transliterate("Who is there?").contains("uốc hắt ô"))

        // "US" -> iu ét, lowercase "us" untouched
        assertEquals("Đại sứ quán iu ét.", transliterator.transliterate("Đại sứ quán US."))
        assertFalse(transliterator.transliterate("Help us!").contains("iu ét"))

        // Ambiguous Vietnamese words only transliterate when Capitalized
        assertEquals("Ông Đôn đến thăm.", transliterator.transliterate("Ông Don đến thăm."))
        assertEquals("don dẹp nhà cửa", transliterator.transliterate("don dẹp nhà cửa"))
        assertEquals("Mi a rất vui.", transliterator.transliterate("Mia rất vui."))
        assertEquals("uống nước mia", transliterator.transliterate("uống nước mia"))
    }

    @Test
    fun protectsVietnameseOoLoanwordsAndUrlsAndEmailsMidSentence() {
        assertEquals("Con mèo đang nằm trên boong tàu.", transliterator.transliterate("Con mèo đang nằm trên boong tàu."))
        assertEquals("Bà ấy mua cái xoong mới.", transliterator.transliterate("Bà ấy mua cái xoong mới."))

        val urlSentence = "Truy cập https://example.com/Spider-Man để xem phim."
        assertEquals(urlSentence, transliterator.transliterate(urlSentence))

        val emailAndWww = "Liên hệ admin@gmail.com hoặc vào www.nuvio.tv nhé."
        assertEquals(emailAndWww, transliterator.transliterate(emailAndWww))
    }

    @Test
    fun transliteratesCuratedNamesAndCommonWordsNaturally() {
        assertEquals("Đốc tơ Xờ tơ ren và Giôn Uých đang tới.", transliterator.transliterate("Doctor Strange và John Wick đang tới."))
        assertEquals("Tha nốt đã tiêu diệt tất cả.", transliterator.transliterate("Thanos đã tiêu diệt tất cả."))
        assertTrue(transliterator.transliterate("Hello, tôi xin lỗi. Thank you rất nhiều.").contains("thanh kiu"))
        assertEquals("Lúc Xờ cai oóc cơ chiến đấu với Đát Vây đơ.", transliterator.transliterate("Luke Skywalker chiến đấu với Darth Vader."))
        assertEquals("Ủy viên Go đơn ở Gô tham xi ti.", transliterator.transliterate("Ủy viên Gordon ở Gotham City."))
        assertEquals("Mác cớt và Bên đến Luân Đôn.", transliterator.transliterate("Marcus và Baines đến Luân Đôn."))
        assertEquals("Mác cớt và Bên đến Luân Đôn.", transliterator.transliterate("Marcus và Baines đến London."))
        assertEquals("Đét pun tên thật là Uết Uyn xơn.", transliterator.transliterate("Deadpool tên thật là Wade Wilson."))
        assertEquals("Cờ rít tin cầm khẩu pít tôn bằng cờ rít tồ.", transliterator.transliterate("Christine cầm khẩu pistol bằng crystal."))
        assertEquals("Bắt xe buýt đi gặp phan cứng.", transliterator.transliterate("Bắt xe bus đi gặp fan cứng."))
        assertEquals("Chào mừng bạn đến với Nu vi ô ti vi.", transliterator.transliterate("Chào mừng bạn đến với Nuvio TV."))
    }

    @Test
    fun spellsOutAcronymsAndCurrencies() {
        val input = "Đặc vụ FBI và CIA đang điều tra."
        val output = transliterator.transliterate(input)
        assertTrue(output.contains("ép bi ai"))
        assertTrue(output.contains("xi ai ây"))

        assertEquals("u ét đi", transliterator.transliterate("USD"))
        assertEquals("em ai ti", transliterator.transliterate("MIT"))
    }

    @Test
    fun handlesPossessiveCase() {
        val input = "Đây là John's xe hơi."
        val output = transliterator.transliterate(input)
        assertEquals("Đây là Giôn xe hơi.", output)
    }

    @Test
    fun leavesVietnameseWithoutDiacriticsUntouched() {
        val input = "Anh ay thuc su rat trai va thu. Minh khong biet gi ca."
        val output = transliterator.transliterate(input)
        assertEquals(input, output)
    }

    @Test
    fun ruleBasedFallbackProducesValidVietnameseSyllablesWithoutForeignLetters() {
        val unknownNames = listOf(
            "Fitzgerald",
            "Fletcher",
            "Hofstadter",
            "Wolowitz",
            "Sheldon",
            "Faraday",
            "Derek",
            "Leonard",
            "Baratheon",
            "Meredith",
            "Fury",
            "Force",
            "Zyxwulf",
            "Broadchurch",
        )
        for (name in unknownNames) {
            val output = transliterator.transliterate(name)
            assertFalse("Expected '$name' to be transliterated", output.equals(name, ignoreCase = true))
            val violations = validateVietnamesePhonetics(output)
            assertTrue(
                "Invalid Vietnamese phonetics for '$name' -> '$output': $violations",
                violations.isEmpty(),
            )
        }

        // Verify intervocalic 'r' is preserved (not eaten by r-controlled vowel rules)
        assertTrue("Got: ${transliterator.transliterate("Faraday")}", transliterator.transliterate("Faraday").contains("ra"))
        assertTrue("Got: ${transliterator.transliterate("Fury")}", transliterator.transliterate("Fury").contains("ri"))
        assertTrue("Got: ${transliterator.transliterate("Derek")}", transliterator.transliterate("Derek").contains("r"))
    }

    @Test
    fun transliteratesNewPlanNames() {
        val input = "Deadpool, Wolverine và Megatron cùng Grogu."
        val output = transliterator.transliterate(input)
        assertTrue(output.contains("Đét pun"))
        assertTrue(output.contains("Uôn vơ rin"))
        assertTrue(output.contains("Mê ga tron"))
        assertTrue(output.contains("Gờ rô gu"))
    }

    @Test
    fun protectsVietnameseNonDiacriticStopWords() {
        val sentences = listOf(
            "Anh ấy đang đi làm.",
            "Em có khỏe không?",
            "Minh và Nam vừa mới về.",
            "Con gái của Lan đang học bài.",
            "Khi nào chúng ta đi xem phim?",
            "Tôi là người Việt Nam.",
        )

        for (sentence in sentences) {
            assertEquals(sentence, transliterator.transliterate(sentence))
        }
    }

    @Test
    fun preservesPunctuationAndStructure() {
        val input = "Chào bạn! Tony Stark, bạn có ở đó không?"
        val output = transliterator.transliterate(input)
        assertEquals("Chào bạn! Tô ni Xờ tác, bạn có ở đó không?", output)
    }

    @Test
    fun blankAndEmptyInputsReturnDirectly() {
        assertEquals("", transliterator.transliterate(""))
        assertEquals("   ", transliterator.transliterate("   "))
    }

    @Test
    fun transliteratesPunctuatedMultiWordPhrasesWithoutPerCueRegexOverhead() {
        val input = "Obi-Wan Kenobi xem Fast & Furious cùng Tony Stark ở New York!"
        val startNs = System.nanoTime()
        var output = ""
        repeat(500) {
            output = transliterator.transliterate(input)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        assertEquals("Ô bi Oan Kê nô bi xem Phát en Phiu ri ớt cùng Tô ni Xờ tác ở Niu Oóc!", output)
        assertTrue("500 transliterations took ${elapsedMs}ms (expected < 500ms)", elapsedMs < 500L)
    }

    companion object {
        private val VI_VOWELS =
            "aeiouyàáảãạăằắẳẵặâầấẩẫậèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵ".toSet()
        private val VI_ONSETS = setOf(
            "", "b", "c", "ch", "d", "đ", "g", "gh", "gi", "h", "k", "kh",
            "l", "m", "n", "ng", "ngh", "nh", "p", "ph", "qu", "r", "s", "t", "th", "tr", "v", "x",
        )
        private val VI_CODAS = setOf("", "c", "ch", "m", "n", "ng", "nh", "p", "t")
        private val OFFGLIDE_NUCLEI = setOf("ai", "ao", "au", "ây", "eo", "êu", "iu", "oi", "ôi", "ơi", "ui", "ưu")
        private val FOREIGN_LETTERS = setOf('f', 'j', 'w', 'z')

        private fun validateVietnamesePhonetics(phonetic: String): List<String> {
            val errors = mutableListOf<String>()
            val lower = phonetic.lowercase(Locale.ROOT)
            if (lower.any { it in FOREIGN_LETTERS }) {
                errors.add("contains non-Vietnamese letter (f/j/w/z)")
            }
            for (syl in lower.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
                val (onset, rest) = when {
                    syl.startsWith("qu") && syl.length > 2 && syl[2] in VI_VOWELS -> "qu" to syl.substring(2)
                    syl.startsWith("gi") && syl.length > 2 && syl[2] in VI_VOWELS -> "gi" to syl.substring(2)
                    else -> {
                        val firstVowelIdx = syl.indexOfFirst { it in VI_VOWELS }
                        if (firstVowelIdx < 0) {
                            errors.add("syllable '$syl' has no vowel")
                            continue
                        }
                        syl.substring(0, firstVowelIdx) to syl.substring(firstVowelIdx)
                    }
                }
                val lastVowelIdx = rest.indexOfLast { it in VI_VOWELS }
                if (lastVowelIdx < 0) {
                    errors.add("syllable '$syl' has no vowel nucleus")
                    continue
                }
                val nucleus = rest.substring(0, lastVowelIdx + 1)
                val coda = rest.substring(lastVowelIdx + 1)
                if (nucleus.any { it !in VI_VOWELS }) {
                    errors.add("merged syllable '$syl'")
                }
                if (onset !in VI_ONSETS) {
                    errors.add("invalid Vietnamese onset '$onset' in '$syl'")
                }
                if (coda !in VI_CODAS) {
                    errors.add("invalid Vietnamese coda '$coda' in '$syl'")
                }
                if (nucleus in OFFGLIDE_NUCLEI && coda.isNotEmpty()) {
                    errors.add("offglide nucleus '$nucleus' with coda '$coda' in '$syl'")
                }
            }
            return errors
        }
    }
}
