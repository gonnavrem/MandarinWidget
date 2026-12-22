package io.github.gonnavrem.mandarinwidget.domain.importexport

import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartVocabImporterTest {

    private val stubDictionary: Map<String, VocabWord> = mapOf(
        "机场" to VocabWord(
            listId = BuiltinListIds.HSK3,
            level = "HSK 2",
            simplified = "机场",
            traditional = "機場",
            pinyin = "jīchǎng",
            pinyinNumeric = "ji1chang3",
            meanings = listOf("airport", "airfield"),
            primaryMeaning = "airport",
            radical = "木",
            classifiers = listOf("个", "座"),
            pos = listOf("n"),
            frequency = 420
        ),
        "你好" to VocabWord(
            listId = BuiltinListIds.HSK3,
            level = "HSK 1",
            simplified = "你好",
            traditional = "你好",
            pinyin = "nǐ hǎo",
            pinyinNumeric = "ni3 hao3",
            meanings = listOf("hello", "hi"),
            primaryMeaning = "hello",
            frequency = 12
        ),
        "学习" to VocabWord(
            listId = BuiltinListIds.HSK3,
            level = "HSK 1",
            simplified = "学习",
            traditional = "學習",
            pinyin = "xuéxí",
            pinyinNumeric = "xue2xi2",
            meanings = listOf("to learn", "to study"),
            primaryMeaning = "to learn",
            frequency = 95
        )
    )

    // Scenario 1: Canonical mandarinwidget.v1 JSON import
    @Test
    fun parse_canonicalMandarinWidgetV1Json() {
        val input = """
            {
              "format": "mandarinwidget.v1",
              "name": "Travel Essentials",
              "description": "Useful phrases",
              "words": [
                {
                  "hanzi": "机场",
                  "traditional": "機場",
                  "pinyin": "jīchǎng",
                  "meaning": "airport",
                  "level": "Transport"
                },
                {
                  "hanzi": "酒店",
                  "traditional": "酒店",
                  "pinyin": "jiǔdiàn",
                  "meaning": "hotel",
                  "level": "Lodging"
                }
              ]
            }
        """.trimIndent()

        val result = SmartVocabImporter.parse(input)
        assertEquals(ImportFormat.CANONICAL_JSON, result.detectedFormat)
        assertEquals("Travel Essentials", result.suggestedName)
        assertEquals("Useful phrases", result.suggestedDescription)
        assertEquals(listOf("Transport", "Lodging"), result.detectedLevels)
        assertEquals(2, result.entries.size)
        assertEquals(0, result.enrichedCount)
        assertTrue(result.skippedLines.isEmpty())

        val first = result.entries[0]
        assertEquals("机场", first.simplified)
        assertEquals("機場", first.traditional)
        assertEquals("jīchǎng", first.pinyin)
        assertEquals("airport", first.primaryMeaning)
        assertEquals("Transport", first.level)
    }

    // Scenario 2: Generic JSON array with aliased keys (word, reading, definition, tag)
    @Test
    fun parse_genericJsonArrayWithAliasedKeys() {
        val input = """
            [
              {
                "word": "咖啡",
                "reading": "ka1fei1",
                "definition": "coffee",
                "tag": "Food & Drink"
              },
              {
                "zh": "茶",
                "py": "cha2",
                "en": "tea",
                "category": "Food & Drink"
              }
            ]
        """.trimIndent()

        val result = SmartVocabImporter.parse(input)
        assertEquals(ImportFormat.GENERIC_JSON, result.detectedFormat)
        assertEquals(2, result.entries.size)
        assertEquals(listOf("Food & Drink"), result.detectedLevels)
        assertTrue(result.skippedLines.isEmpty())

        assertEquals("咖啡", result.entries[0].simplified)
        assertEquals("kāfēi", result.entries[0].pinyin)
        assertEquals("coffee", result.entries[0].primaryMeaning)
        assertEquals("Food & Drink", result.entries[0].level)

        assertEquals("茶", result.entries[1].simplified)
        assertEquals("chá", result.entries[1].pinyin)
        assertEquals("tea", result.entries[1].primaryMeaning)
    }

    // Scenario 3: Pleco multi-category export preserving levels, traditional forms, and normalized pinyin
    @Test
    fun parse_plecoMultiCategoryExport() {
        val input = """
            // Travel
            机场[機場]	ji1chang3	airport
            护照[護照]	hu4zhao4	passport

            // Greetings
            你好[你好]	ni3 hao3	hello; hi
            谢谢[謝謝]	xie4xie5	thank you
        """.trimIndent()

        val result = SmartVocabImporter.parse(input)
        assertEquals(ImportFormat.PLECO, result.detectedFormat)
        assertEquals(listOf("Travel", "Greetings"), result.detectedLevels)
        assertEquals(4, result.entries.size)
        assertTrue(result.skippedLines.isEmpty())

        val airport = result.entries[0]
        assertEquals("机场", airport.simplified)
        assertEquals("機場", airport.traditional)
        assertEquals("jīchǎng", airport.pinyin)
        assertEquals("ji1chang3", airport.pinyinNumeric)
        assertEquals("airport", airport.primaryMeaning)
        assertEquals("Travel", airport.level)

        val thanks = result.entries[3]
        assertEquals("谢谢", thanks.simplified)
        assertEquals("謝謝", thanks.traditional)
        assertEquals("xièxie", thanks.pinyin)
        assertEquals("Greetings", thanks.level)
    }

    // Scenario 4: Headered CSV with quoted commas in definitions
    @Test
    fun parse_headeredCsvWithQuotedCommasAndQuotes() {
        val input = listOf(
            "hanzi,pinyin,meaning,level,traditional",
            "你好,nǐ hǎo,\"hello, hi\",Unit 1,你好",
            "说,shuō,\"to speak, to say \"\"hello\"\"\",Unit 1,說",
            "再见,zàijiàn,\"goodbye, see you again\",,再見"
        ).joinToString("\n")

        val result = SmartVocabImporter.parse(input)
        assertEquals(ImportFormat.CSV, result.detectedFormat)
        assertEquals(3, result.entries.size)
        assertEquals(listOf("Unit 1"), result.detectedLevels)
        assertTrue(result.skippedLines.isEmpty())

        assertEquals("hello, hi", result.entries[0].primaryMeaning)
        assertEquals("to speak, to say \"hello\"", result.entries[1].primaryMeaning)
        assertEquals("說", result.entries[1].traditional)
        assertEquals("", result.entries[2].level)
        assertEquals("再見", result.entries[2].traditional)
    }

    // Scenario 5: Headerless TSV (Anki-style) and semicolon/pipe-delimited text
    @Test
    fun parse_headerlessTsvSemicolonAndPipeDelimited() {
        val ankiTsv = """
            #separator:tab
            #html:false
            朋友	peng2you5	friend	Basics
            老师	lao3shi1	teacher	Basics
        """.trimIndent()

        val tsvResult = SmartVocabImporter.parse(ankiTsv)
        assertEquals(ImportFormat.TSV, tsvResult.detectedFormat)
        assertEquals(2, tsvResult.entries.size)
        assertEquals("péngyou", tsvResult.entries[0].pinyin)
        assertEquals("friend", tsvResult.entries[0].primaryMeaning)
        assertEquals("Basics", tsvResult.entries[0].level)

        val semicolonInput = """
            水;shui3;water;Drinks
            牛奶;niu2nai3;milk;Drinks
        """.trimIndent()
        val semiResult = SmartVocabImporter.parse(semicolonInput)
        assertEquals(ImportFormat.DELIMITED, semiResult.detectedFormat)
        assertEquals(2, semiResult.entries.size)
        assertEquals("shuǐ", semiResult.entries[0].pinyin)
        assertEquals("water", semiResult.entries[0].primaryMeaning)
        assertEquals("Drinks", semiResult.entries[0].level)

        val pipeInput = """
            书|shu1|book|School
            笔|bi3|pen|School
        """.trimIndent()
        val pipeResult = SmartVocabImporter.parse(pipeInput)
        assertEquals(ImportFormat.DELIMITED, pipeResult.detectedFormat)
        assertEquals(2, pipeResult.entries.size)
        assertEquals("shū", pipeResult.entries[0].pinyin)
        assertEquals("book", pipeResult.entries[0].primaryMeaning)
        assertEquals("School", pipeResult.entries[0].level)
    }

    // Scenario 6: Numeric pinyin normalization inside imported rows
    @Test
    fun parse_normalizesNumericPinyinIncludingUmlautVariants() {
        val input = """
            hanzi,pinyin,meaning
            你好,ni3 hao3,hello
            绿色,lv4se4,green
            女人,nu:3ren2,woman
        """.trimIndent()

        val result = SmartVocabImporter.parse(input)
        assertEquals(ImportFormat.CSV, result.detectedFormat)
        assertEquals(3, result.entries.size)
        assertEquals("nǐ hǎo", result.entries[0].pinyin)
        assertEquals("ni3 hao3", result.entries[0].pinyinNumeric)
        assertEquals("lǜsè", result.entries[1].pinyin)
        assertEquals("nǚrén", result.entries[2].pinyin)
    }

    // Scenario 7: Plain-text Hanzi-only input auto-enriched via stubbed local dictionary lookup
    @Test
    fun parse_plainTextHanziOnlyAutoEnrichedViaLocalDictionary() {
        val input = """
            机场
            学习
            未知词
        """.trimIndent()

        val result = SmartVocabImporter.parse(input) { hanzi -> stubDictionary[hanzi] }
        assertEquals(ImportFormat.PLAIN_TEXT, result.detectedFormat)
        assertEquals(3, result.entries.size)
        assertEquals(2, result.enrichedCount)
        assertTrue(result.skippedLines.isEmpty())

        val airport = result.entries[0]
        assertTrue(airport.wasEnriched)
        assertEquals("機場", airport.traditional)
        assertEquals("jīchǎng", airport.pinyin)
        assertEquals("airport", airport.primaryMeaning)
        assertEquals(listOf("airport", "airfield"), airport.meanings)
        assertEquals("木", airport.radical)

        val study = result.entries[1]
        assertTrue(study.wasEnriched)
        assertEquals("學習", study.traditional)
        assertEquals("xuéxí", study.pinyin)
        assertEquals("to learn", study.primaryMeaning)

        val unknown = result.entries[2]
        assertFalse(unknown.wasEnriched)
        assertEquals("未知词", unknown.simplified)
        assertEquals("未知词", unknown.traditional)
        assertEquals("", unknown.pinyin)
        assertEquals("", unknown.primaryMeaning)
    }

    // Scenario 8: Empty/comment/malformed lines skipped cleanly without throwing exceptions
    @Test
    fun parse_skipsEmptyCommentsAndMalformedLinesCleanly() {
        val plainWithNoise = """
            # My custom study notes

            // Ignored comment line
            你好 - hello, hi
            学习 (xue2xi2) to study
            not chinese at all 12345
            ???

            机场
        """.trimIndent()

        val result = SmartVocabImporter.parse(plainWithNoise) { hanzi -> stubDictionary[hanzi] }
        assertEquals(ImportFormat.PLAIN_TEXT, result.detectedFormat)
        assertEquals(3, result.entries.size)
        assertEquals(2, result.skippedLines.size)

        assertEquals("你好", result.entries[0].simplified)
        assertEquals("hello, hi", result.entries[0].primaryMeaning)
        assertEquals("nǐ hǎo", result.entries[0].pinyin)

        assertEquals("学习", result.entries[1].simplified)
        assertEquals("xuéxí", result.entries[1].pinyin)
        assertEquals("to study", result.entries[1].primaryMeaning)
        assertEquals("學習", result.entries[1].traditional)

        assertEquals("机场", result.entries[2].simplified)
        assertEquals("jīchǎng", result.entries[2].pinyin)

        // Malformed JSON and completely blank input never throw
        val badJson = SmartVocabImporter.parse("{ broken json")
        assertEquals(ImportFormat.UNKNOWN, badJson.detectedFormat)
        assertTrue(badJson.entries.isEmpty())
        assertEquals(1, badJson.skippedLines.size)

        val blankResult = SmartVocabImporter.parse("   \n\t\n  ")
        assertEquals(ImportFormat.UNKNOWN, blankResult.detectedFormat)
        assertTrue(blankResult.entries.isEmpty())
        assertTrue(blankResult.skippedLines.isEmpty())
    }
}
