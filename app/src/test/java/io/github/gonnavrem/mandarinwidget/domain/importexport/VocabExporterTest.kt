package io.github.gonnavrem.mandarinwidget.domain.importexport

import io.github.gonnavrem.mandarinwidget.domain.model.VocabList
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabExporterTest {

    private val sampleList = VocabList(
        id = "custom-travel",
        name = "Travel & Daily",
        description = "Phrases with commas, \"quotes\", and mixed levels",
        isBuiltin = false,
        createdAt = 1_700_000_000_000L
    )

    private val sampleWords = listOf(
        VocabWord(
            id = 1L,
            listId = sampleList.id,
            level = "Transport",
            simplified = "机场",
            traditional = "機場",
            pinyin = "jīchǎng",
            meanings = listOf("airport", "airfield"),
            primaryMeaning = "airport"
        ),
        VocabWord(
            id = 2L,
            listId = sampleList.id,
            level = "",
            simplified = "说",
            traditional = "說",
            pinyin = "shuō",
            meanings = listOf("to speak, to say \"hello\""),
            primaryMeaning = "to speak, to say \"hello\""
        ),
        VocabWord(
            id = 3L,
            listId = sampleList.id,
            level = "Unit 2, Part A",
            simplified = "再见",
            traditional = "再見",
            pinyin = "zàijiàn",
            meanings = listOf("goodbye, see you again"),
            primaryMeaning = "goodbye, see you again"
        )
    )

    @Test
    fun exportToJson_roundTripsLosslesslyViaSmartVocabImporter() {
        val exportedJson = VocabExporter.exportToJson(sampleList, sampleWords)
        assertTrue(exportedJson.contains("\"format\": \"mandarinwidget.v1\""))

        val reimported = SmartVocabImporter.parse(exportedJson)
        assertEquals(ImportFormat.CANONICAL_JSON, reimported.detectedFormat)
        assertEquals(sampleList.name, reimported.suggestedName)
        assertEquals(sampleList.description, reimported.suggestedDescription)
        assertTrue(reimported.skippedLines.isEmpty())
        assertEquals(sampleWords.size, reimported.entries.size)

        val restoredWords = reimported.toVocabWords(sampleList.id)
        for (i in sampleWords.indices) {
            val expected = sampleWords[i]
            val actual = restoredWords[i]
            assertEquals(expected.simplified, actual.simplified)
            assertEquals(expected.traditional, actual.traditional)
            assertEquals(expected.pinyin, actual.pinyin)
            assertEquals(expected.primaryMeaning, actual.primaryMeaning)
            assertEquals(expected.meanings, actual.meanings)
            assertEquals(expected.level, actual.level)
        }
    }

    @Test
    fun exportToCsv_roundTripsLosslesslyIncludingCommasQuotesAndLevels() {
        val exportedCsv = VocabExporter.exportToCsv(sampleWords)
        assertTrue(exportedCsv.startsWith("hanzi,pinyin,meaning,level,traditional\r\n"))

        val reimported = SmartVocabImporter.parse(exportedCsv)
        assertEquals(ImportFormat.CSV, reimported.detectedFormat)
        assertTrue(reimported.skippedLines.isEmpty())
        assertEquals(sampleWords.size, reimported.entries.size)

        val restoredWords = reimported.toVocabWords(sampleList.id)
        for (i in sampleWords.indices) {
            val expected = sampleWords[i]
            val actual = restoredWords[i]
            assertEquals(expected.simplified, actual.simplified)
            assertEquals(expected.traditional, actual.traditional)
            assertEquals(expected.pinyin, actual.pinyin)
            assertEquals(expected.primaryMeaning, actual.primaryMeaning)
            assertEquals(expected.level, actual.level)
        }
    }
}
