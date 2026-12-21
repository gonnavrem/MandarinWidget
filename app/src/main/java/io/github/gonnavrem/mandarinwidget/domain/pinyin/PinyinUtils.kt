package io.github.gonnavrem.mandarinwidget.domain.pinyin

import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import io.github.gonnavrem.mandarinwidget.domain.model.TonePalette

data class ToneSpan(
    val start: Int,
    val end: Int,
    val tone: Int,
    val colorArgb: Int
)

object PinyinUtils {

    private val NUMERIC_SYLLABLE_REGEX = Regex("([a-zA-ZüÜ:]+)([1-5])")
    private val TOKEN_RUN_REGEX = Regex("[a-zA-Z0-9:āáǎàēéěèīíǐìōóǒòūúǔùüǖǘǚǜĀÁǍÀĒÉĚÈĪÍǏÌŌÓǑÒŪÚǓÙÜǕǗǙǛ]+")
    private val VOWEL_CLASS = "aāáǎàeēéěèiīíǐìoōóǒòuūúǔùüǖǘǚǜvAĀÁǍÀEĒÉĚÈIĪÍǏÌOŌÓǑÒUŪÚǓÙÜǕǗǙǛV"
    private val DIACRITIC_SYLLABLE_REGEX = Regex(
        "(?:zh|ch|sh|Zh|Ch|Sh|ZH|CH|SH|[bpmfdtnlgkhjqxrzcsywBPMFDTNLGKHJQXRZCSYW])?[$VOWEL_CLASS]+(?:(?:ng|NG|Ng|nG|n|N|r|R)(?![$VOWEL_CLASS]))?"
    )

    private val TONE_MARKS: Map<Char, CharArray> = mapOf(
        'a' to charArrayOf('ā', 'á', 'ǎ', 'à'),
        'e' to charArrayOf('ē', 'é', 'ě', 'è'),
        'i' to charArrayOf('ī', 'í', 'ǐ', 'ì'),
        'o' to charArrayOf('ō', 'ó', 'ǒ', 'ò'),
        'u' to charArrayOf('ū', 'ú', 'ǔ', 'ù'),
        'ü' to charArrayOf('ǖ', 'ǘ', 'ǚ', 'ǜ'),
        'A' to charArrayOf('Ā', 'Á', 'Ǎ', 'À'),
        'E' to charArrayOf('Ē', 'É', 'Ě', 'È'),
        'I' to charArrayOf('Ī', 'Í', 'Ǐ', 'Ì'),
        'O' to charArrayOf('Ō', 'Ó', 'Ǒ', 'Ò'),
        'U' to charArrayOf('Ū', 'Ú', 'Ǔ', 'Ù'),
        'Ü' to charArrayOf('Ǖ', 'Ǘ', 'Ǚ', 'Ǜ')
    )

    private val DIACRITIC_TO_TONE: Map<Char, Int> = buildMap {
        TONE_MARKS.values.forEach { forms ->
            put(forms[0], 1)
            put(forms[1], 2)
            put(forms[2], 3)
            put(forms[3], 4)
        }
    }

    /**
     * Converts numeric pinyin (e.g. "ni3 hao3", "lv4", "nu:3", "ma5") into
     * standard tone-marked pinyin ("nǐ hǎo", "lǜ", "nǚ", "ma").
     */
    fun numericToToneMarks(input: String): String {
        if (input.isBlank()) return input
        return NUMERIC_SYLLABLE_REGEX.replace(input) { match ->
            val rawSyllable = match.groupValues[1]
            val tone = match.groupValues[2].toInt()
            convertSingleSyllable(rawSyllable, tone)
        }
    }

    private fun convertSingleSyllable(rawSyllable: String, tone: Int): String {
        val normalized = rawSyllable
            .replace("u:", "ü")
            .replace("U:", "Ü")
            .replace('v', 'ü')
            .replace('V', 'Ü')

        if (tone == 5 || tone !in 1..4) {
            return normalized
        }

        val targetIndex = findToneMarkIndex(normalized)
        if (targetIndex < 0) return normalized

        val targetChar = normalized[targetIndex]
        val markedChar = TONE_MARKS[targetChar]?.get(tone - 1) ?: return normalized
        return buildString(normalized.length) {
            append(normalized, 0, targetIndex)
            append(markedChar)
            append(normalized, targetIndex + 1, normalized.length)
        }
    }

    /**
     * Standard Mandarin tone mark placement rules:
     * 1. 'a' or 'e' always takes the tone mark.
     * 2. In 'ou', 'o' takes the tone mark.
     * 3. Otherwise, the last vowel takes the tone mark.
     */
    private fun findToneMarkIndex(syllable: String): Int {
        val lower = syllable.lowercase()

        val aIndex = lower.indexOf('a')
        if (aIndex >= 0) return aIndex

        val eIndex = lower.indexOf('e')
        if (eIndex >= 0) return eIndex

        val ouIndex = lower.indexOf("ou")
        if (ouIndex >= 0) return ouIndex

        for (i in lower.length - 1 downTo 0) {
            if (lower[i] in "aeiouü") {
                return i
            }
        }
        return -1
    }

    /**
     * Extracts per-syllable tones (1..5) from either numeric or tone-marked pinyin.
     */
    fun extractTones(pinyin: String): List<Int> {
        if (pinyin.isBlank()) return emptyList()
        return computeToneSpans(pinyin, TonePalette.PLECO_CLASSIC).map { it.tone }
    }

    /**
     * Computes character-index spans and resolved ARGB colors for every pinyin syllable.
     */
    fun computeToneSpans(pinyin: String, palette: TonePalette): List<ToneSpan> {
        if (pinyin.isBlank()) return emptyList()
        val spans = mutableListOf<ToneSpan>()

        for (runMatch in TOKEN_RUN_REGEX.findAll(pinyin)) {
            val runText = runMatch.value
            val runStart = runMatch.range.first

            val numericMatches = NUMERIC_SYLLABLE_REGEX.findAll(runText).toList()
            if (numericMatches.isNotEmpty()) {
                var cursor = 0
                for (nm in numericMatches) {
                    if (nm.range.first > cursor) {
                        val prefix = runText.substring(cursor, nm.range.first)
                        addDiacriticSpans(prefix, runStart + cursor, palette, spans)
                    }
                    val tone = nm.groupValues[2].toInt()
                    spans += ToneSpan(
                        start = runStart + nm.range.first,
                        end = runStart + nm.range.last + 1,
                        tone = tone,
                        colorArgb = toneColor(tone, palette)
                    )
                    cursor = nm.range.last + 1
                }
                if (cursor < runText.length) {
                    val suffix = runText.substring(cursor)
                    addDiacriticSpans(suffix, runStart + cursor, palette, spans)
                }
            } else {
                addDiacriticSpans(runText, runStart, palette, spans)
            }
        }
        return spans
    }

    private fun addDiacriticSpans(
        segment: String,
        offset: Int,
        palette: TonePalette,
        out: MutableList<ToneSpan>
    ) {
        val matches = DIACRITIC_SYLLABLE_REGEX.findAll(segment).toList()
        if (matches.isEmpty()) {
            if (segment.any { it.isLetter() }) {
                val tone = detectDiacriticTone(segment)
                out += ToneSpan(
                    start = offset,
                    end = offset + segment.length,
                    tone = tone,
                    colorArgb = toneColor(tone, palette)
                )
            }
            return
        }
        for (m in matches) {
            val tone = detectDiacriticTone(m.value)
            out += ToneSpan(
                start = offset + m.range.first,
                end = offset + m.range.last + 1,
                tone = tone,
                colorArgb = toneColor(tone, palette)
            )
        }
    }

    private fun detectDiacriticTone(syllable: String): Int {
        for (ch in syllable) {
            val tone = DIACRITIC_TO_TONE[ch]
            if (tone != null) return tone
        }
        return 5
    }

    /**
     * Resolves an ARGB color for Mandarin tones 1..5 in the given palette.
     */
    fun toneColor(tone: Int, palette: TonePalette): Int {
        val normalizedTone = if (tone in 1..5) tone else 5
        return when (palette) {
            TonePalette.PLECO_CLASSIC -> when (normalizedTone) {
                1 -> 0xFFE53935.toInt()
                2 -> 0xFF43A047.toInt()
                3 -> 0xFF1E88E5.toInt()
                4 -> 0xFF8E24AA.toInt()
                else -> 0xFF757575.toInt()
            }
            TonePalette.PASTEL_SOFT -> when (normalizedTone) {
                1 -> 0xFFFF8A80.toInt()
                2 -> 0xFFA5D6A7.toInt()
                3 -> 0xFF81D4FA.toInt()
                4 -> 0xFFCE93D8.toInt()
                else -> 0xFFB0BEC5.toInt()
            }
            TonePalette.HIGH_CONTRAST -> when (normalizedTone) {
                1 -> 0xFFFF1744.toInt()
                2 -> 0xFF00E676.toInt()
                3 -> 0xFF2979FF.toInt()
                4 -> 0xFFD500F9.toInt()
                else -> 0xFF9E9E9E.toInt()
            }
            TonePalette.INK_WARM -> when (normalizedTone) {
                1 -> 0xFFC62828.toInt()
                2 -> 0xFF2E7D32.toInt()
                3 -> 0xFF283593.toInt()
                4 -> 0xFF6A1B9A.toInt()
                else -> 0xFF6D6862.toInt()
            }
        }
    }

    /**
     * Builds an Android SpannableStringBuilder with per-syllable ForegroundColorSpans
     * suitable for RemoteViews TextViews.
     */
    fun buildToneColoredSpannable(pinyin: String, palette: TonePalette): SpannableStringBuilder {
        val builder = SpannableStringBuilder(pinyin)
        for (span in computeToneSpans(pinyin, palette)) {
            builder.setSpan(
                ForegroundColorSpan(span.colorArgb),
                span.start,
                span.end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return builder
    }
}
