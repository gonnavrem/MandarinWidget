package io.github.gonnavrem.mandarinwidget.data.db

import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HskSeedParserTest {

    private fun resolveHskAssetFile(): File {
        val candidates = listOf(
            File("src/main/assets/${HskSeedParser.ASSET_FILE_NAME}"),
            File("app/src/main/assets/${HskSeedParser.ASSET_FILE_NAME}")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error(
                "Could not locate ${HskSeedParser.ASSET_FILE_NAME} from working dir ${File(".").absolutePath}"
            )
    }

    @Test
    fun parsesBundledHskAssetWithAllHsk2AndHsk3LevelsAndZeroMalformedRows() {
        val assetFile = resolveHskAssetFile()
        assertTrue("Expected non-empty HSK gzip asset", assetFile.length() > 0L)

        val result = assetFile.inputStream().use { stream ->
            HskSeedParser.parseGzipStream(stream)
        }

        assertTrue(
            "Expected >= 10,000 raw HSK entries, got ${result.rawEntryCount}",
            result.rawEntryCount >= 10_000
        )
        assertEquals("Expected 0 malformed rows in bundled HSK asset", 0, result.malformedCount)
        assertTrue("Expected expanded words >= raw entries", result.words.size >= result.rawEntryCount)

        val hsk2Words = result.words.filter { it.listId == BuiltinListIds.HSK2 }
        val hsk3Words = result.words.filter { it.listId == BuiltinListIds.HSK3 }

        val hsk2Levels = hsk2Words.groupingBy { it.level }.eachCount()
        val hsk3Levels = hsk3Words.groupingBy { it.level }.eachCount()

        assertEquals(HskSeedParser.HSK2_LEVELS.toSet(), hsk2Levels.keys)
        for (level in HskSeedParser.HSK2_LEVELS) {
            assertTrue("Expected > 0 words in HSK 2.0 $level", (hsk2Levels[level] ?: 0) > 0)
        }

        assertEquals(HskSeedParser.HSK3_LEVELS.toSet(), hsk3Levels.keys)
        for (level in HskSeedParser.HSK3_LEVELS) {
            assertTrue("Expected > 0 words in HSK 3.0 $level", (hsk3Levels[level] ?: 0) > 0)
        }

        // Verify field invariants across all parsed words
        for (word in result.words) {
            assertTrue("Empty simplified in $word", word.simplified.isNotBlank())
            assertTrue("Empty traditional in $word", word.traditional.isNotBlank())
            assertTrue("Empty pinyin in $word", word.pinyin.isNotBlank())
            assertTrue("Empty meanings in $word", word.meanings.isNotEmpty())
            assertTrue("Empty primaryMeaning in $word", word.primaryMeaning.isNotBlank())
            assertTrue("Empty level in $word", word.level.isNotBlank())
        }
    }

    @Test
    fun parseJsonCountsMalformedRowsCleanly() {
        val sampleJson = """
            [
              {
                "simplified": "你好",
                "traditional": "你好",
                "pinyin": "nǐ hǎo",
                "pinyinNumeric": "ni3 hao3",
                "meanings": ["hello"],
                "levels": ["old-1", "new-1"]
              },
              {
                "simplified": "",
                "pinyin": "x",
                "meanings": ["bad"],
                "levels": ["old-1"]
              },
              {
                "simplified": "怪",
                "pinyin": "guài",
                "meanings": ["strange"],
                "levels": ["unknown-99"]
              }
            ]
        """.trimIndent()

        val result = HskSeedParser.parseJson(sampleJson)
        assertEquals(3, result.rawEntryCount)
        assertEquals(2, result.malformedCount)
        assertEquals(2, result.words.size)
        assertEquals(
            setOf(BuiltinListIds.HSK2 to "HSK 1", BuiltinListIds.HSK3 to "HSK 1"),
            result.words.map { it.listId to it.level }.toSet()
        )
    }

    @Test
    fun parseStreamSupportsBothPlainJsonAndGzipStreams() {
        val sampleJson = """
            [
              {
                "simplified": "谢谢",
                "traditional": "謝謝",
                "pinyin": "xiè xie",
                "pinyinNumeric": "xie4 xie5",
                "meanings": ["to thank"],
                "levels": ["old-1", "new-1"]
              }
            ]
        """.trimIndent()

        val plainResult = HskSeedParser.parseStream(sampleJson.byteInputStream(Charsets.UTF_8))
        assertEquals(1, plainResult.rawEntryCount)
        assertEquals(0, plainResult.malformedCount)
        assertEquals(2, plainResult.words.size)

        val gzipResult = resolveHskAssetFile().inputStream().use { stream ->
            HskSeedParser.parseStream(stream)
        }
        assertTrue(gzipResult.rawEntryCount >= 10_000)
        assertEquals(0, gzipResult.malformedCount)
    }
}
