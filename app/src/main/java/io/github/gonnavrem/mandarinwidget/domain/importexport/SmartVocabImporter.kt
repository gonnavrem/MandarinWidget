package io.github.gonnavrem.mandarinwidget.domain.importexport

import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.pinyin.PinyinUtils
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class ImportFormat {
    CANONICAL_JSON,
    GENERIC_JSON,
    PLECO,
    CSV,
    TSV,
    DELIMITED,
    PLAIN_TEXT,
    UNKNOWN
}

data class SkippedImportLine(
    val lineNumber: Int,
    val rawText: String,
    val reason: String
)

data class ImportedWordEntry(
    val simplified: String,
    val traditional: String = "",
    val pinyin: String = "",
    val pinyinNumeric: String = "",
    val meanings: List<String> = emptyList(),
    val primaryMeaning: String = "",
    val level: String = "",
    val radical: String = "",
    val classifiers: List<String> = emptyList(),
    val pos: List<String> = emptyList(),
    val frequency: Int = 0,
    val wasEnriched: Boolean = false
) {
    fun toVocabWord(listId: String): VocabWord {
        val resolvedTraditional = traditional.ifBlank { simplified }
        val resolvedMeanings = when {
            meanings.isNotEmpty() -> meanings
            primaryMeaning.isNotBlank() -> listOf(primaryMeaning)
            else -> emptyList()
        }
        val resolvedPrimary = primaryMeaning.ifBlank { resolvedMeanings.firstOrNull().orEmpty() }
        return VocabWord(
            listId = listId,
            level = level,
            simplified = simplified,
            traditional = resolvedTraditional,
            pinyin = pinyin,
            pinyinNumeric = pinyinNumeric,
            meanings = resolvedMeanings,
            primaryMeaning = resolvedPrimary,
            radical = radical,
            classifiers = classifiers,
            pos = pos,
            frequency = frequency
        )
    }
}

data class ImportPreviewResult(
    val detectedFormat: ImportFormat,
    val suggestedName: String? = null,
    val suggestedDescription: String? = null,
    val detectedLevels: List<String> = emptyList(),
    val entries: List<ImportedWordEntry> = emptyList(),
    val enrichedCount: Int = 0,
    val skippedLines: List<SkippedImportLine> = emptyList()
) {
    fun toVocabWords(listId: String): List<VocabWord> = entries.map { it.toVocabWord(listId) }
}

/**
 * Smart flexible vocabulary importer supporting:
 * 1. Canonical JSON (`mandarinwidget.v1`)
 * 2. Generic JSON arrays / wrapped objects with common field aliases
 * 3. Pleco flashcard exports (`// Category` + `simp[trad]\tpinyin\tmeaning`)
 * 4. Anki / CSV / TSV / semicolon / pipe delimited text (with delimiter & header sniffing)
 * 5. Plain text / Hanzi-only lines (`hanzi`, `hanzi - meaning`, `hanzi (pinyin) meaning`)
 */
object SmartVocabImporter {

    const val CANONICAL_FORMAT_ID = "mandarinwidget.v1"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val NUMERIC_PINYIN_DETECT_REGEX = Regex("[a-zA-ZüÜ:]+[1-5]")
    private val PINYIN_DIACRITIC_CHARS = setOf(
        'ā', 'á', 'ǎ', 'à', 'ē', 'é', 'ě', 'è', 'ī', 'í', 'ǐ', 'ì',
        'ō', 'ó', 'ǒ', 'ò', 'ū', 'ú', 'ǔ', 'ù', 'ü', 'ǖ', 'ǘ', 'ǚ', 'ǜ',
        'Ā', 'Á', 'Ǎ', 'À', 'Ē', 'É', 'Ě', 'È', 'Ī', 'Í', 'Ǐ', 'Ì',
        'Ō', 'Ó', 'Ǒ', 'Ò', 'Ū', 'Ú', 'Ǔ', 'Ù', 'Ü', 'Ǖ', 'Ǘ', 'Ǚ', 'Ǜ'
    )

    private val PLECO_HEADWORD_REGEX = Regex("^(.+?)\\[(.+?)]$")
    private val PLAIN_PAREN_REGEX = Regex("^([^\\s(\\[（]+)\\s*[(\\[（]([^)\\]）]+)[)\\]）]\\s*(?:[-–—:：]\\s*)?(.*)$")
    private val PLAIN_SEP_REGEX = Regex("^(.+?)\\s*(?:[-–—]+|[:：])\\s*(.+)$")

    private val HANZI_KEYS = setOf(
        "hanzi", "simplified", "simp", "word", "zh", "chinese",
        "term", "character", "characters", "front", "expression", "vocab"
    )
    private val TRADITIONAL_KEYS = setOf("traditional", "trad", "hant")
    private val PINYIN_KEYS = setOf("pinyin", "reading", "pronunciation", "py")
    private val MEANING_KEYS = setOf(
        "meaning", "meanings", "definition", "definitions",
        "english", "en", "es", "translation", "translations", "gloss", "back"
    )
    private val LEVEL_KEYS = setOf(
        "level", "category", "tag", "tags", "group", "deck", "hsk", "unit", "lesson"
    )
    private val JSON_ARRAY_CONTAINER_KEYS = listOf(
        "words", "entries", "items", "vocab", "vocabulary", "cards", "data"
    )

    private data class RawEntry(
        val simplified: String,
        val traditional: String = "",
        val pinyin: String = "",
        val meanings: List<String> = emptyList(),
        val primaryMeaning: String = "",
        val level: String = ""
    )

    private data class ParseOutcome(
        val format: ImportFormat,
        val suggestedName: String? = null,
        val suggestedDescription: String? = null,
        val rawEntries: List<RawEntry> = emptyList(),
        val skippedLines: List<SkippedImportLine> = emptyList()
    )

    fun parse(
        rawInput: String,
        lookupByHanzi: (String) -> VocabWord? = { null }
    ): ImportPreviewResult {
        val cleaned = rawInput.removePrefix("\uFEFF")
        if (cleaned.isBlank()) {
            return ImportPreviewResult(detectedFormat = ImportFormat.UNKNOWN)
        }

        val trimmed = cleaned.trim()
        val outcome = when {
            trimmed.startsWith("{") || trimmed.startsWith("[") -> parseJson(trimmed)
            isPlecoFormat(cleaned) -> parsePleco(cleaned)
            else -> parseDelimitedOrPlainText(cleaned)
        }

        val enrichedEntries = ArrayList<ImportedWordEntry>(outcome.rawEntries.size)
        var enrichedCount = 0

        for (raw in outcome.rawEntries) {
            val finalized = normalizeAndEnrich(raw, lookupByHanzi)
            if (finalized.wasEnriched) {
                enrichedCount++
            }
            enrichedEntries.add(finalized)
        }

        val detectedLevels = enrichedEntries
            .map { it.level }
            .filter { it.isNotBlank() }
            .distinct()

        return ImportPreviewResult(
            detectedFormat = outcome.format,
            suggestedName = outcome.suggestedName,
            suggestedDescription = outcome.suggestedDescription,
            detectedLevels = detectedLevels,
            entries = enrichedEntries,
            enrichedCount = enrichedCount,
            skippedLines = outcome.skippedLines
        )
    }

    // -------------------------------------------------------------------------
    // JSON Parsing (Canonical mandarinwidget.v1 & Generic JSON)
    // -------------------------------------------------------------------------

    private fun parseJson(trimmed: String): ParseOutcome {
        val root: JsonElement = try {
            json.parseToJsonElement(trimmed)
        } catch (e: SerializationException) {
            return ParseOutcome(
                format = ImportFormat.UNKNOWN,
                skippedLines = listOf(
                    SkippedImportLine(
                        lineNumber = 1,
                        rawText = trimmed.lineSequence().firstOrNull().orEmpty().take(120),
                        reason = "Invalid JSON: ${e.message ?: "parse error"}"
                    )
                )
            )
        } catch (e: IllegalArgumentException) {
            return ParseOutcome(
                format = ImportFormat.UNKNOWN,
                skippedLines = listOf(
                    SkippedImportLine(
                        lineNumber = 1,
                        rawText = trimmed.lineSequence().firstOrNull().orEmpty().take(120),
                        reason = "Invalid JSON: ${e.message ?: "parse error"}"
                    )
                )
            )
        }

        return when (root) {
            is JsonArray -> {
                val (entries, skipped) = parseJsonWordArray(root)
                ParseOutcome(
                    format = ImportFormat.GENERIC_JSON,
                    rawEntries = entries,
                    skippedLines = skipped
                )
            }
            is JsonObject -> {
                val lowerMap = root.entries.associate { it.key.lowercase() to it.value }
                val formatField = (lowerMap["format"] as? JsonPrimitive)?.contentOrNull
                val isCanonical = formatField.equals(CANONICAL_FORMAT_ID, ignoreCase = true)

                val wordsArray = if (isCanonical) {
                    lowerMap["words"] as? JsonArray
                } else {
                    JSON_ARRAY_CONTAINER_KEYS.firstNotNullOfOrNull { key -> lowerMap[key] as? JsonArray }
                }

                if (wordsArray == null) {
                    return ParseOutcome(
                        format = if (isCanonical) ImportFormat.CANONICAL_JSON else ImportFormat.GENERIC_JSON,
                        skippedLines = listOf(
                            SkippedImportLine(
                                lineNumber = 1,
                                rawText = trimmed.take(120),
                                reason = "JSON object does not contain a word array"
                            )
                        )
                    )
                }

                val name = (lowerMap["name"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                val description = (lowerMap["description"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                val (entries, skipped) = parseJsonWordArray(wordsArray)

                ParseOutcome(
                    format = if (isCanonical) ImportFormat.CANONICAL_JSON else ImportFormat.GENERIC_JSON,
                    suggestedName = name,
                    suggestedDescription = description,
                    rawEntries = entries,
                    skippedLines = skipped
                )
            }
            else -> ParseOutcome(
                format = ImportFormat.UNKNOWN,
                skippedLines = listOf(
                    SkippedImportLine(1, trimmed.take(120), "Unsupported JSON root element")
                )
            )
        }
    }

    private fun parseJsonWordArray(array: JsonArray): Pair<List<RawEntry>, List<SkippedImportLine>> {
        val entries = ArrayList<RawEntry>(array.size)
        val skipped = ArrayList<SkippedImportLine>()

        array.forEachIndexed { index, element ->
            val obj = element as? JsonObject
            if (obj == null) {
                skipped.add(SkippedImportLine(index + 1, element.toString().take(120), "Expected JSON object"))
                return@forEachIndexed
            }

            val lowerMap = obj.entries.associate { it.key.lowercase() to it.value }
            val rawHanzi = firstStringByAliases(lowerMap, HANZI_KEYS).trim()
            if (rawHanzi.isEmpty()) {
                skipped.add(SkippedImportLine(index + 1, obj.toString().take(120), "Missing hanzi/simplified field"))
                return@forEachIndexed
            }

            val (simplified, bracketTrad) = splitPlecoHeadword(rawHanzi)
            val traditional = firstStringByAliases(lowerMap, TRADITIONAL_KEYS).trim().ifEmpty { bracketTrad }
            val pinyin = firstStringByAliases(lowerMap, PINYIN_KEYS).trim()
            val level = firstStringByAliases(lowerMap, LEVEL_KEYS).trim()

            val primaryMeaningFromField = (lowerMap["meaning"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val meaningsList = extractStringListByAliases(lowerMap, MEANING_KEYS)
            val resolvedPrimary = primaryMeaningFromField.ifEmpty { meaningsList.firstOrNull().orEmpty() }
            val resolvedMeanings = when {
                meaningsList.isNotEmpty() -> meaningsList
                resolvedPrimary.isNotEmpty() -> listOf(resolvedPrimary)
                else -> emptyList()
            }

            entries.add(
                RawEntry(
                    simplified = simplified,
                    traditional = traditional,
                    pinyin = pinyin,
                    meanings = resolvedMeanings,
                    primaryMeaning = resolvedPrimary,
                    level = level
                )
            )
        }

        return entries to skipped
    }

    private fun firstStringByAliases(map: Map<String, JsonElement>, aliases: Set<String>): String {
        for (key in aliases) {
            val elem = map[key] ?: continue
            when (elem) {
                is JsonPrimitive -> {
                    val value = elem.contentOrNull?.trim().orEmpty()
                    if (value.isNotEmpty()) return value
                }
                is JsonArray -> {
                    val first = elem.firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    if (!first.isNullOrEmpty()) return first
                }
                else -> Unit
            }
        }
        return ""
    }

    private fun extractStringListByAliases(map: Map<String, JsonElement>, aliases: Set<String>): List<String> {
        // Prefer array field (e.g. "meanings") if present, else fall back to single string field.
        for (key in aliases) {
            val arr = map[key] as? JsonArray ?: continue
            val values = arr.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
            if (values.isNotEmpty()) return values
        }
        for (key in aliases) {
            val prim = map[key] as? JsonPrimitive ?: continue
            val value = prim.contentOrNull?.trim().orEmpty()
            if (value.isNotEmpty()) return listOf(value)
        }
        return emptyList()
    }

    // -------------------------------------------------------------------------
    // Pleco Export Parsing (`// Category` + `simp[trad]\tpinyin\tmeaning`)
    // -------------------------------------------------------------------------

    private fun isPlecoFormat(input: String): Boolean {
        val lines = input.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return false

        val hasCategoryHeader = lines.any { it.startsWith("//") }
        val hasTabWithBracketHeadword = lines.any { line ->
            !line.startsWith("//") && '\t' in line && PLECO_HEADWORD_REGEX.matches(line.substringBefore('\t').trim())
        }
        if (hasTabWithBracketHeadword) return true
        if (hasCategoryHeader && lines.any { !it.startsWith("//") && '\t' in it }) return true
        return false
    }

    private fun parsePleco(input: String): ParseOutcome {
        val entries = ArrayList<RawEntry>()
        val skipped = ArrayList<SkippedImportLine>()
        var currentLevel = ""

        input.lineSequence().forEachIndexed { idx, rawLine ->
            val lineNumber = idx + 1
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEachIndexed

            if (trimmed.startsWith("//")) {
                currentLevel = trimmed.removePrefix("//").trim()
                return@forEachIndexed
            }

            if (trimmed.startsWith("#")) return@forEachIndexed

            val parts = rawLine.split('\t')
            val rawHeadword = parts.getOrNull(0)?.trim().orEmpty()
            if (rawHeadword.isEmpty()) {
                skipped.add(SkippedImportLine(lineNumber, rawLine, "Empty headword"))
                return@forEachIndexed
            }

            val (simplified, traditional) = splitPlecoHeadword(rawHeadword)
            if (simplified.isEmpty()) {
                skipped.add(SkippedImportLine(lineNumber, rawLine, "Empty simplified headword"))
                return@forEachIndexed
            }

            val pinyin = parts.getOrNull(1)?.trim().orEmpty()
            val meaning = if (parts.size >= 3) {
                parts.drop(2).joinToString(" ").trim()
            } else {
                ""
            }

            entries.add(
                RawEntry(
                    simplified = simplified,
                    traditional = traditional,
                    pinyin = pinyin,
                    meanings = if (meaning.isNotEmpty()) listOf(meaning) else emptyList(),
                    primaryMeaning = meaning,
                    level = currentLevel
                )
            )
        }

        return ParseOutcome(
            format = ImportFormat.PLECO,
            rawEntries = entries,
            skippedLines = skipped
        )
    }

    // -------------------------------------------------------------------------
    // Delimited (CSV / TSV / ; / |) & Plain Text Parsing
    // -------------------------------------------------------------------------

    private fun parseDelimitedOrPlainText(input: String): ParseOutcome {
        val ankiSeparator = detectAnkiSeparatorHint(input)
        val nonCommentLines = input.lineSequence()
            .map { it.trimEnd('\r') }
            .filter { line ->
                val t = line.trim()
                t.isNotEmpty() && !t.startsWith("#") && !t.startsWith("//")
            }
            .toList()

        if (nonCommentLines.isEmpty()) {
            return ParseOutcome(format = ImportFormat.UNKNOWN)
        }

        val delimiter = ankiSeparator ?: detectDelimiter(nonCommentLines)
        if (delimiter != null) {
            return parseDelimited(input, delimiter)
        }

        return parsePlainText(input)
    }

    private fun detectAnkiSeparatorHint(input: String): Char? {
        for (rawLine in input.lineSequence().take(10)) {
            val t = rawLine.trim()
            if (!t.startsWith("#separator:", ignoreCase = true)) continue
            val value = t.substringAfter(':').trim().lowercase()
            return when (value) {
                "tab", "\\t" -> '\t'
                "comma", "," -> ','
                "semicolon", ";" -> ';'
                "pipe", "|" -> '|'
                else -> null
            }
        }
        return null
    }

    private fun detectDelimiter(lines: List<String>): Char? {
        val sample = lines.take(20)
        val candidates = listOf('\t', ',', ';', '|')

        // 1. Check if first line is a recognizable header for any candidate delimiter
        for (delim in candidates) {
            val firstRow = parseSingleDelimitedLine(sample.first(), delim)
            if (firstRow.size >= 2 && detectHeaderMapping(firstRow) != null) {
                return delim
            }
        }

        // 2. Score candidates across sample lines
        for (delim in candidates) {
            val rows = sample.map { parseSingleDelimitedLine(it, delim) }
            val multiColCount = rows.count { it.size >= 2 }
            if (multiColCount == 0) continue

            // Avoid misclassifying plain text like "你好 - hello, hi" or "机场 (jīchǎng) airport, airfield" as CSV
            if (delim == ',' || delim == ';') {
                val looksLikePlainText = sample.count { line ->
                    val trimmedLine = line.trim()
                    val paren = PLAIN_PAREN_REGEX.matchEntire(trimmedLine)
                    val sep = PLAIN_SEP_REGEX.matchEntire(trimmedLine)
                    (paren != null && containsCjk(paren.groupValues[1]) && delim !in paren.groupValues[1]) ||
                        (sep != null && containsCjk(sep.groupValues[1]) && delim !in sep.groupValues[1])
                }
                if (looksLikePlainText >= multiColCount) continue
            }

            if (multiColCount * 2 >= sample.size) {
                return delim
            }
        }

        return null
    }

    private data class ColumnMapping(
        val hanziIndex: Int,
        val pinyinIndex: Int?,
        val meaningIndex: Int?,
        val levelIndex: Int?,
        val traditionalIndex: Int?
    )

    private fun detectHeaderMapping(row: List<String>): ColumnMapping? {
        var hanziIdx: Int? = null
        var pinyinIdx: Int? = null
        var meaningIdx: Int? = null
        var levelIdx: Int? = null
        var tradIdx: Int? = null
        var recognizedCount = 0

        row.forEachIndexed { idx, rawCell ->
            val key = rawCell.trim().lowercase()
            when {
                hanziIdx == null && key in HANZI_KEYS -> {
                    hanziIdx = idx
                    recognizedCount++
                }
                tradIdx == null && key in TRADITIONAL_KEYS -> {
                    tradIdx = idx
                    recognizedCount++
                }
                pinyinIdx == null && key in PINYIN_KEYS -> {
                    pinyinIdx = idx
                    recognizedCount++
                }
                meaningIdx == null && key in MEANING_KEYS -> {
                    meaningIdx = idx
                    recognizedCount++
                }
                levelIdx == null && key in LEVEL_KEYS -> {
                    levelIdx = idx
                    recognizedCount++
                }
            }
        }

        return if (hanziIdx != null && recognizedCount >= 2) {
            ColumnMapping(
                hanziIndex = hanziIdx!!,
                pinyinIndex = pinyinIdx,
                meaningIndex = meaningIdx,
                levelIndex = levelIdx,
                traditionalIndex = tradIdx
            )
        } else {
            null
        }
    }

    private fun parseDelimited(input: String, delimiter: Char): ParseOutcome {
        val format = when (delimiter) {
            ',' -> ImportFormat.CSV
            '\t' -> ImportFormat.TSV
            else -> ImportFormat.DELIMITED
        }

        val records = parseDelimitedRecords(input, delimiter)
        val entries = ArrayList<RawEntry>()
        val skipped = ArrayList<SkippedImportLine>()

        var headerMapping: ColumnMapping? = null
        var headerChecked = false

        for ((lineNumber, rawLine, cells) in records) {
            val trimmedLine = rawLine.trim()
            if (trimmedLine.isEmpty() || trimmedLine.startsWith("#") || trimmedLine.startsWith("//")) {
                continue
            }

            if (!headerChecked) {
                headerChecked = true
                val detected = detectHeaderMapping(cells)
                if (detected != null) {
                    headerMapping = detected
                    continue
                }
            }

            val mapping = headerMapping
            if (mapping != null) {
                val rawHanzi = cells.getOrNull(mapping.hanziIndex)?.trim().orEmpty()
                if (rawHanzi.isEmpty()) {
                    skipped.add(SkippedImportLine(lineNumber, rawLine, "Missing hanzi column"))
                    continue
                }
                val (simplified, bracketTrad) = splitPlecoHeadword(rawHanzi)
                val traditional = mapping.traditionalIndex?.let { cells.getOrNull(it)?.trim().orEmpty() }
                    .orEmpty()
                    .ifEmpty { bracketTrad }
                val pinyin = mapping.pinyinIndex?.let { cells.getOrNull(it)?.trim().orEmpty() }.orEmpty()
                val meaning = mapping.meaningIndex?.let { cells.getOrNull(it)?.trim().orEmpty() }.orEmpty()
                val level = mapping.levelIndex?.let { cells.getOrNull(it)?.trim().orEmpty() }.orEmpty()

                entries.add(
                    RawEntry(
                        simplified = simplified,
                        traditional = traditional,
                        pinyin = pinyin,
                        meanings = if (meaning.isNotEmpty()) listOf(meaning) else emptyList(),
                        primaryMeaning = meaning,
                        level = level
                    )
                )
            } else {
                val rawHanzi = cells.getOrNull(0)?.trim().orEmpty()
                if (rawHanzi.isEmpty() || !containsCjk(rawHanzi)) {
                    skipped.add(SkippedImportLine(lineNumber, rawLine, "Missing or invalid hanzi in first column"))
                    continue
                }
                val (simplified, bracketTrad) = splitPlecoHeadword(rawHanzi)
                val col1 = cells.getOrNull(1)?.trim().orEmpty()
                val col2 = cells.getOrNull(2)?.trim().orEmpty()
                val col3 = cells.getOrNull(3)?.trim().orEmpty()
                val col4 = cells.getOrNull(4)?.trim().orEmpty()

                val pinyin: String
                val meaning: String
                val level: String
                val traditional: String

                if (cells.size == 2) {
                    if (looksLikePinyin(col1)) {
                        pinyin = col1
                        meaning = ""
                    } else {
                        pinyin = ""
                        meaning = col1
                    }
                    level = ""
                    traditional = bracketTrad
                } else {
                    pinyin = col1
                    meaning = col2
                    level = col3
                    traditional = col4.ifEmpty { bracketTrad }
                }

                entries.add(
                    RawEntry(
                        simplified = simplified,
                        traditional = traditional,
                        pinyin = pinyin,
                        meanings = if (meaning.isNotEmpty()) listOf(meaning) else emptyList(),
                        primaryMeaning = meaning,
                        level = level
                    )
                )
            }
        }

        return ParseOutcome(
            format = format,
            rawEntries = entries,
            skippedLines = skipped
        )
    }

    private data class DelimitedRecord(
        val startLine: Int,
        val rawText: String,
        val fields: List<String>
    )

    /**
     * RFC-4180 compliant quote-aware delimited parser supporting quoted fields with
     * embedded delimiters, escaped quotes (`""`), and embedded newlines.
     */
    private fun parseDelimitedRecords(input: String, delimiter: Char): List<DelimitedRecord> {
        val records = ArrayList<DelimitedRecord>()
        val fields = ArrayList<String>()
        val currentField = StringBuilder()
        val currentRaw = StringBuilder()

        var inQuotes = false
        var lineNumber = 1
        var recordStartLine = 1
        var i = 0
        val n = input.length

        while (i < n) {
            val ch = input[i]
            if (inQuotes) {
                currentRaw.append(ch)
                if (ch == '"') {
                    if (i + 1 < n && input[i + 1] == '"') {
                        currentField.append('"')
                        currentRaw.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    if (ch == '\n') lineNumber++
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> {
                        currentRaw.append(ch)
                        if (currentField.isEmpty()) {
                            inQuotes = true
                        } else {
                            currentField.append(ch)
                        }
                    }
                    delimiter -> {
                        currentRaw.append(ch)
                        fields.add(currentField.toString())
                        currentField.setLength(0)
                    }
                    '\r' -> {
                        // Consume \r\n as a single newline
                        if (i + 1 < n && input[i + 1] == '\n') {
                            i++
                        }
                        fields.add(currentField.toString())
                        records.add(DelimitedRecord(recordStartLine, currentRaw.toString(), fields.toList()))
                        fields.clear()
                        currentField.setLength(0)
                        currentRaw.setLength(0)
                        lineNumber++
                        recordStartLine = lineNumber
                    }
                    '\n' -> {
                        fields.add(currentField.toString())
                        records.add(DelimitedRecord(recordStartLine, currentRaw.toString(), fields.toList()))
                        fields.clear()
                        currentField.setLength(0)
                        currentRaw.setLength(0)
                        lineNumber++
                        recordStartLine = lineNumber
                    }
                    else -> {
                        currentRaw.append(ch)
                        currentField.append(ch)
                    }
                }
            }
            i++
        }

        if (currentRaw.isNotEmpty() || fields.isNotEmpty()) {
            fields.add(currentField.toString())
            records.add(DelimitedRecord(recordStartLine, currentRaw.toString(), fields.toList()))
        }

        return records
    }

    private fun parseSingleDelimitedLine(line: String, delimiter: Char): List<String> {
        return parseDelimitedRecords(line, delimiter).firstOrNull()?.fields.orEmpty()
    }

    // -------------------------------------------------------------------------
    // Plain Text / Hanzi-Only Parsing
    // -------------------------------------------------------------------------

    private fun parsePlainText(input: String): ParseOutcome {
        val entries = ArrayList<RawEntry>()
        val skipped = ArrayList<SkippedImportLine>()

        input.lineSequence().forEachIndexed { idx, rawLine ->
            val lineNumber = idx + 1
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) {
                return@forEachIndexed
            }

            // Pattern 1: hanzi (pinyin) meaning  OR  hanzi[trad] meaning
            val parenMatch = PLAIN_PAREN_REGEX.matchEntire(trimmed)
            if (parenMatch != null && containsCjk(parenMatch.groupValues[1])) {
                val head = parenMatch.groupValues[1].trim()
                val bracketContent = parenMatch.groupValues[2].trim()
                val tail = parenMatch.groupValues[3].trim()

                val isTraditionalBracket = containsCjk(bracketContent)
                val (simplified, existingTrad) = splitPlecoHeadword(head)
                val traditional = if (isTraditionalBracket) bracketContent else existingTrad
                val pinyin = if (isTraditionalBracket) "" else bracketContent

                entries.add(
                    RawEntry(
                        simplified = simplified,
                        traditional = traditional,
                        pinyin = pinyin,
                        meanings = if (tail.isNotEmpty()) listOf(tail) else emptyList(),
                        primaryMeaning = tail
                    )
                )
                return@forEachIndexed
            }

            // Pattern 2: hanzi - meaning / hanzi : meaning
            val sepMatch = PLAIN_SEP_REGEX.matchEntire(trimmed)
            if (sepMatch != null && containsCjk(sepMatch.groupValues[1])) {
                val head = sepMatch.groupValues[1].trim()
                val meaning = sepMatch.groupValues[2].trim()
                val (simplified, traditional) = splitPlecoHeadword(head)
                entries.add(
                    RawEntry(
                        simplified = simplified,
                        traditional = traditional,
                        meanings = if (meaning.isNotEmpty()) listOf(meaning) else emptyList(),
                        primaryMeaning = meaning
                    )
                )
                return@forEachIndexed
            }

            // Pattern 3: Hanzi-only line
            if (containsCjk(trimmed)) {
                val (simplified, traditional) = splitPlecoHeadword(trimmed)
                entries.add(
                    RawEntry(
                        simplified = simplified,
                        traditional = traditional
                    )
                )
                return@forEachIndexed
            }

            skipped.add(SkippedImportLine(lineNumber, rawLine, "No Chinese characters or recognized format found"))
        }

        return ParseOutcome(
            format = ImportFormat.PLAIN_TEXT,
            rawEntries = entries,
            skippedLines = skipped
        )
    }

    // -------------------------------------------------------------------------
    // Normalization & Local Dictionary Enrichment
    // -------------------------------------------------------------------------

    private fun normalizeAndEnrich(
        raw: RawEntry,
        lookupByHanzi: (String) -> VocabWord?
    ): ImportedWordEntry {
        val rawPinyin = raw.pinyin.trim()
        val isNumeric = NUMERIC_PINYIN_DETECT_REGEX.containsMatchIn(rawPinyin)
        var pinyin = if (rawPinyin.isNotEmpty()) PinyinUtils.numericToToneMarks(rawPinyin) else ""
        var pinyinNumeric = if (isNumeric) rawPinyin else ""
        var traditional = raw.traditional.trim()
        var meanings = raw.meanings.map { it.trim() }.filter { it.isNotEmpty() }
        var primaryMeaning = raw.primaryMeaning.trim().ifEmpty { meanings.firstOrNull().orEmpty() }
        var radical = ""
        var classifiers = emptyList<String>()
        var pos = emptyList<String>()
        var frequency = 0
        var wasEnriched = false

        val needsEnrichment = pinyin.isEmpty() || primaryMeaning.isEmpty() || traditional.isEmpty()
        if (needsEnrichment) {
            val match = lookupByHanzi(raw.simplified)
                ?: traditional.takeIf { it.isNotEmpty() }?.let { lookupByHanzi(it) }

            if (match != null) {
                if (pinyin.isEmpty() && match.pinyin.isNotBlank()) {
                    pinyin = PinyinUtils.numericToToneMarks(match.pinyin)
                    if (pinyinNumeric.isEmpty()) {
                        pinyinNumeric = match.pinyinNumeric
                    }
                    wasEnriched = true
                }
                if (primaryMeaning.isEmpty()) {
                    val dictPrimary = match.primaryMeaning.ifBlank { match.meanings.firstOrNull().orEmpty() }
                    if (dictPrimary.isNotBlank()) {
                        primaryMeaning = dictPrimary
                        meanings = if (match.meanings.isNotEmpty()) match.meanings else listOf(dictPrimary)
                        wasEnriched = true
                    }
                }
                if (traditional.isEmpty() && match.traditional.isNotBlank()) {
                    traditional = match.traditional
                    wasEnriched = true
                }
                radical = match.radical
                classifiers = match.classifiers
                pos = match.pos
                frequency = match.frequency
            }
        }

        if (traditional.isEmpty()) {
            traditional = raw.simplified
        }

        return ImportedWordEntry(
            simplified = raw.simplified,
            traditional = traditional,
            pinyin = pinyin,
            pinyinNumeric = pinyinNumeric,
            meanings = if (meanings.isNotEmpty()) meanings else listOfNotNull(primaryMeaning.takeIf { it.isNotEmpty() }),
            primaryMeaning = primaryMeaning,
            level = raw.level.trim(),
            radical = radical,
            classifiers = classifiers,
            pos = pos,
            frequency = frequency,
            wasEnriched = wasEnriched
        )
    }

    private fun splitPlecoHeadword(headword: String): Pair<String, String> {
        val match = PLECO_HEADWORD_REGEX.matchEntire(headword.trim())
        return if (match != null) {
            match.groupValues[1].trim() to match.groupValues[2].trim()
        } else {
            headword.trim() to ""
        }
    }

    private fun looksLikePinyin(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (containsCjk(trimmed)) return false
        if (trimmed.any { it in PINYIN_DIACRITIC_CHARS }) return true
        if (NUMERIC_PINYIN_DETECT_REGEX.containsMatchIn(trimmed)) return true
        return false
    }

    private fun containsCjk(text: String): Boolean {
        return text.any { ch ->
            ch in '\u4E00'..'\u9FFF' ||
                ch in '\u3400'..'\u4DBF' ||
                ch in '\uF900'..'\uFAFF'
        }
    }
}
