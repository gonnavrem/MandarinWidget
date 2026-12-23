package io.github.gonnavrem.mandarinwidget.data.db

import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.model.VocabList
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

@Serializable
data class RawHskEntry(
    val simplified: String = "",
    val traditional: String = "",
    val pinyin: String = "",
    val pinyinNumeric: String = "",
    val meanings: List<String> = emptyList(),
    val radical: String = "",
    val classifiers: List<String> = emptyList(),
    val pos: List<String> = emptyList(),
    val frequency: Int = 0,
    val levels: List<String> = emptyList()
)

data class HskSeedParseResult(
    val words: List<VocabWord>,
    val rawEntryCount: Int,
    val malformedCount: Int
)

object HskSeedParser {

    const val ASSET_FILE_NAME = "hsk_complete.json.gz"
    const val PACKAGED_ASSET_FILE_NAME = "hsk_complete.json"

    val HSK2_LIST = VocabList(
        id = BuiltinListIds.HSK2,
        name = "HSK 2.0",
        description = "HSK 1–6",
        isBuiltin = true,
        createdAt = 0L
    )

    val HSK3_LIST = VocabList(
        id = BuiltinListIds.HSK3,
        name = "HSK 3.0",
        description = "HSK 1–6, 7–9",
        isBuiltin = true,
        createdAt = 0L
    )

    val HSK2_LEVELS: List<String> = listOf(
        "HSK 1", "HSK 2", "HSK 3", "HSK 4", "HSK 5", "HSK 6"
    )

    val HSK3_LEVELS: List<String> = listOf(
        "HSK 1", "HSK 2", "HSK 3", "HSK 4", "HSK 5", "HSK 6", "HSK 7-9"
    )

    private val LEVEL_TAG_MAP: Map<String, Pair<String, String>> = mapOf(
        "old-1" to (BuiltinListIds.HSK2 to "HSK 1"),
        "old-2" to (BuiltinListIds.HSK2 to "HSK 2"),
        "old-3" to (BuiltinListIds.HSK2 to "HSK 3"),
        "old-4" to (BuiltinListIds.HSK2 to "HSK 4"),
        "old-5" to (BuiltinListIds.HSK2 to "HSK 5"),
        "old-6" to (BuiltinListIds.HSK2 to "HSK 6"),
        "new-1" to (BuiltinListIds.HSK3 to "HSK 1"),
        "new-2" to (BuiltinListIds.HSK3 to "HSK 2"),
        "new-3" to (BuiltinListIds.HSK3 to "HSK 3"),
        "new-4" to (BuiltinListIds.HSK3 to "HSK 4"),
        "new-5" to (BuiltinListIds.HSK3 to "HSK 5"),
        "new-6" to (BuiltinListIds.HSK3 to "HSK 6"),
        "new-7" to (BuiltinListIds.HSK3 to "HSK 7-9")
    )

    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun parseStream(stream: InputStream): HskSeedParseResult {
        val buffered = if (stream.markSupported()) stream else BufferedInputStream(stream)
        buffered.mark(2)
        val b0 = buffered.read()
        val b1 = buffered.read()
        buffered.reset()
        return if (b0 == 0x1F && b1 == 0x8B) {
            parseGzipStream(buffered)
        } else {
            val text = buffered.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseJson(text)
        }
    }

    fun parseGzipStream(gzipStream: InputStream): HskSeedParseResult {
        val text = GZIPInputStream(gzipStream).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parseJson(text)
    }

    fun parseJson(jsonText: String): HskSeedParseResult {
        val entries = json.decodeFromString<List<RawHskEntry>>(jsonText)
        val resultWords = ArrayList<VocabWord>(entries.size * 2)
        var malformedCount = 0

        for (entry in entries) {
            val simplified = entry.simplified.trim()
            val pinyin = entry.pinyin.trim()
            val cleanedMeanings = entry.meanings.map { it.trim() }.filter { it.isNotEmpty() }

            if (simplified.isEmpty() || pinyin.isEmpty() || cleanedMeanings.isEmpty() || entry.levels.isEmpty()) {
                malformedCount++
                continue
            }

            val traditional = entry.traditional.trim().ifEmpty { simplified }
            val pinyinNumeric = entry.pinyinNumeric.trim()
            val primaryMeaning = cleanedMeanings.first()
            val radical = entry.radical.trim()
            val classifiers = entry.classifiers.map { it.trim() }.filter { it.isNotEmpty() }
            val pos = entry.pos.map { it.trim() }.filter { it.isNotEmpty() }

            val seenTargets = HashSet<Pair<String, String>>(entry.levels.size)
            var entryHadMalformedLevel = false

            for (rawLevel in entry.levels) {
                val mapped = LEVEL_TAG_MAP[rawLevel.trim()]
                if (mapped == null) {
                    entryHadMalformedLevel = true
                    continue
                }
                if (seenTargets.add(mapped)) {
                    resultWords.add(
                        VocabWord(
                            id = 0L,
                            listId = mapped.first,
                            level = mapped.second,
                            simplified = simplified,
                            traditional = traditional,
                            pinyin = pinyin,
                            pinyinNumeric = pinyinNumeric,
                            meanings = cleanedMeanings,
                            primaryMeaning = primaryMeaning,
                            radical = radical,
                            classifiers = classifiers,
                            pos = pos,
                            frequency = entry.frequency
                        )
                    )
                }
            }

            if (entryHadMalformedLevel || seenTargets.isEmpty()) {
                malformedCount++
            }
        }

        return HskSeedParseResult(
            words = resultWords,
            rawEntryCount = entries.size,
            malformedCount = malformedCount
        )
    }

    fun mapLevelTag(rawTag: String): Pair<String, String>? = LEVEL_TAG_MAP[rawTag.trim()]
}
