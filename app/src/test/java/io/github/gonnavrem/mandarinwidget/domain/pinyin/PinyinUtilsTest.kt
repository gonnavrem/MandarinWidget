package io.github.gonnavrem.mandarinwidget.domain.pinyin

import io.github.gonnavrem.mandarinwidget.domain.model.TonePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PinyinUtilsTest {

    @Test
    fun numericToToneMarks_convertsStandardAndEdgeCases() {
        assertEquals("nǐ hǎo", PinyinUtils.numericToToneMarks("ni3 hao3"))
        assertEquals("lǜ", PinyinUtils.numericToToneMarks("lv4"))
        assertEquals("nǚ", PinyinUtils.numericToToneMarks("nv3"))
        assertEquals("nǚ", PinyinUtils.numericToToneMarks("nu:3"))
        assertEquals("hǎo", PinyinUtils.numericToToneMarks("hao3"))
        assertEquals("liú", PinyinUtils.numericToToneMarks("liu2"))
        assertEquals("duì", PinyinUtils.numericToToneMarks("dui4"))
        assertEquals("guó", PinyinUtils.numericToToneMarks("guo2"))
        assertEquals("ma", PinyinUtils.numericToToneMarks("ma5"))
    }

    @Test
    fun numericToToneMarks_respectsVowelPrecedenceAndConcatenation() {
        assertEquals("lóu", PinyinUtils.numericToToneMarks("lou2"))
        assertEquals("lüè", PinyinUtils.numericToToneMarks("lu:e4"))
        assertEquals("nǐhǎo", PinyinUtils.numericToToneMarks("ni3hao3"))
        assertEquals("Zhōngguó", PinyinUtils.numericToToneMarks("Zhong1guo2"))
        assertEquals("nǐ hǎo ma", PinyinUtils.numericToToneMarks("ni3 hao3 ma5"))
        // Already tone-marked pinyin remains unchanged
        assertEquals("nǐ hǎo", PinyinUtils.numericToToneMarks("nǐ hǎo"))
    }

    @Test
    fun extractTones_supportsNumericPinyin() {
        assertEquals(listOf(3, 3), PinyinUtils.extractTones("ni3 hao3"))
        assertEquals(listOf(1, 2, 3, 4, 5), PinyinUtils.extractTones("ma1 ma2 ma3 ma4 ma5"))
        assertEquals(listOf(1, 3), PinyinUtils.extractTones("ji1chang3"))
        assertEquals(listOf(4), PinyinUtils.extractTones("lv4"))
        assertEquals(listOf(3), PinyinUtils.extractTones("nu:3"))
    }

    @Test
    fun extractTones_supportsToneMarkedPinyin() {
        assertEquals(listOf(3, 3), PinyinUtils.extractTones("nǐ hǎo"))
        assertEquals(listOf(1, 2, 3, 4, 5), PinyinUtils.extractTones("mā má mǎ mà ma"))
        assertEquals(listOf(1, 3), PinyinUtils.extractTones("jīchǎng"))
        assertEquals(listOf(4, 5), PinyinUtils.extractTones("bàba"))
        assertEquals(listOf(1, 2), PinyinUtils.extractTones("zhōngguó"))
        assertEquals(listOf(1, 1), PinyinUtils.extractTones("xī'ān"))
        assertEquals(emptyList<Int>(), PinyinUtils.extractTones("   "))
    }

    @Test
    fun toneColor_returnsDistinctValidColorsForTones1To5AcrossAllPalettes() {
        for (palette in TonePalette.entries) {
            val colors = (1..5).map { tone -> PinyinUtils.toneColor(tone, palette) }
            // All 5 tones in each palette should have distinct colors and opaque alpha
            assertEquals(5, colors.toSet().size)
            colors.forEach { argb ->
                assertEquals(0xFF, (argb ushr 24) and 0xFF)
                assertNotEquals(0, argb)
            }
            // Out-of-range tones fall back to tone 5 neutral color
            assertEquals(colors[4], PinyinUtils.toneColor(0, palette))
            assertEquals(colors[4], PinyinUtils.toneColor(9, palette))
        }
    }

    @Test
    fun computeToneSpans_matchesExactSubstringRangesAndColors() {
        val text = "nǐ hǎo"
        val spans = PinyinUtils.computeToneSpans(text, TonePalette.PLECO_CLASSIC)
        assertEquals(2, spans.size)
        assertEquals("nǐ", text.substring(spans[0].start, spans[0].end))
        assertEquals(3, spans[0].tone)
        assertEquals(PinyinUtils.toneColor(3, TonePalette.PLECO_CLASSIC), spans[0].colorArgb)
        assertEquals("hǎo", text.substring(spans[1].start, spans[1].end))
        assertEquals(3, spans[1].tone)
    }
}
