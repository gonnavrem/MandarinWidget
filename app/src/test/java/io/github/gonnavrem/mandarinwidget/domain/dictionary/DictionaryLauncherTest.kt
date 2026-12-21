package io.github.gonnavrem.mandarinwidget.domain.dictionary

import io.github.gonnavrem.mandarinwidget.domain.model.WebDictionary
import org.junit.Assert.assertEquals
import org.junit.Test

class DictionaryLauncherTest {

    private val sampleHanzi = "你好"
    private val expectedEncoded = "%E4%BD%A0%E5%A5%BD"

    @Test
    fun buildPlecoUriString_urlEncodesHanzi() {
        assertEquals(
            "plecoapi://x-callback-url/df?hw=$expectedEncoded",
            DictionaryLauncher.buildPlecoUriString(sampleHanzi)
        )
        assertEquals(
            "plecoapi://x-callback-url/df?hw=$expectedEncoded",
            DictionaryLauncher.buildPlecoUriString("  $sampleHanzi  ")
        )
    }

    @Test
    fun buildWebDictionaryUrl_supportsAllFourBuiltInDictionaries() {
        assertEquals(
            "https://www.mdbg.net/chinese/dictionary?page=worddict&wdrst=0&wdqb=$expectedEncoded",
            DictionaryLauncher.buildWebDictionaryUrl(sampleHanzi, WebDictionary.MDBG)
        )
        assertEquals(
            "https://en.wiktionary.org/wiki/$expectedEncoded#Chinese",
            DictionaryLauncher.buildWebDictionaryUrl(sampleHanzi, WebDictionary.WIKTIONARY)
        )
        assertEquals(
            "https://www.dong-chinese.com/dictionary/search/$expectedEncoded",
            DictionaryLauncher.buildWebDictionaryUrl(sampleHanzi, WebDictionary.DONG_CHINESE)
        )
        assertEquals(
            "https://www.yellowbridge.com/chinese/dictionary.php?word=$expectedEncoded",
            DictionaryLauncher.buildWebDictionaryUrl(sampleHanzi, WebDictionary.YELLOWBRIDGE)
        )
    }

    @Test
    fun buildWebDictionaryUrl_substitutesCustomPlaceholderAndFallsBackSafely() {
        val customTemplate = "https://dict.example.com/search?term={hanzi}&lang=zh"
        assertEquals(
            "https://dict.example.com/search?term=$expectedEncoded&lang=zh",
            DictionaryLauncher.buildWebDictionaryUrl(sampleHanzi, WebDictionary.CUSTOM, customTemplate)
        )

        // Missing {hanzi} placeholder falls back to MDBG
        assertEquals(
            "https://www.mdbg.net/chinese/dictionary?page=worddict&wdrst=0&wdqb=$expectedEncoded",
            DictionaryLauncher.buildWebDictionaryUrl(sampleHanzi, WebDictionary.CUSTOM, "https://invalid.example.com/")
        )
        assertEquals(
            "https://www.mdbg.net/chinese/dictionary?page=worddict&wdrst=0&wdqb=$expectedEncoded",
            DictionaryLauncher.buildWebDictionaryUrl(sampleHanzi, WebDictionary.CUSTOM, "")
        )
    }
}
