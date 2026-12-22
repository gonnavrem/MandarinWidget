package io.github.gonnavrem.mandarinwidget.domain.importexport

import io.github.gonnavrem.mandarinwidget.domain.model.VocabList
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class CanonicalExportWord(
    val hanzi: String,
    val traditional: String = "",
    val pinyin: String = "",
    val meaning: String = "",
    val meanings: List<String>? = null,
    val level: String = ""
)

@Serializable
data class CanonicalExportDocument(
    val format: String = SmartVocabImporter.CANONICAL_FORMAT_ID,
    val name: String,
    val description: String = "",
    val words: List<CanonicalExportWord>
)

/**
 * Exports custom vocabulary lists to canonical `mandarinwidget.v1` JSON or RFC-4180 CSV.
 */
object VocabExporter {

    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = false
    }

    private const val CSV_HEADER = "hanzi,pinyin,meaning,level,traditional"

    fun exportToJson(list: VocabList, words: List<VocabWord>): String {
        val doc = CanonicalExportDocument(
            format = SmartVocabImporter.CANONICAL_FORMAT_ID,
            name = list.name,
            description = list.description,
            words = words.map { word ->
                val primary = word.primaryMeaning.ifBlank { word.meanings.firstOrNull().orEmpty() }
                CanonicalExportWord(
                    hanzi = word.simplified,
                    traditional = word.traditional.ifBlank { word.simplified },
                    pinyin = word.pinyin,
                    meaning = primary,
                    meanings = word.meanings.takeIf { it.size > 1 },
                    level = word.level
                )
            }
        )
        return prettyJson.encodeToString(doc)
    }

    fun exportToCsv(words: List<VocabWord>): String {
        val sb = StringBuilder()
        sb.append(CSV_HEADER).append("\r\n")
        for (word in words) {
            val primary = word.primaryMeaning.ifBlank { word.meanings.firstOrNull().orEmpty() }
            val traditional = word.traditional.ifBlank { word.simplified }
            sb.append(escapeCsvField(word.simplified)).append(',')
            sb.append(escapeCsvField(word.pinyin)).append(',')
            sb.append(escapeCsvField(primary)).append(',')
            sb.append(escapeCsvField(word.level)).append(',')
            sb.append(escapeCsvField(traditional)).append("\r\n")
        }
        return sb.toString()
    }

    internal fun escapeCsvField(value: String): String {
        val needsQuoting = value.any { it == ',' || it == '"' || it == '\r' || it == '\n' }
        if (!needsQuoting) return value
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
