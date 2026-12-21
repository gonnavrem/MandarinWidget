package io.github.gonnavrem.mandarinwidget.domain.dictionary

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.gonnavrem.mandarinwidget.domain.model.GlobalSettings
import io.github.gonnavrem.mandarinwidget.domain.model.WebDictionary
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object DictionaryLauncher {

    const val HANZI_PLACEHOLDER = "{hanzi}"
    private const val PLECO_URI_PREFIX = "plecoapi://x-callback-url/df?hw="

    fun encodeHanzi(hanzi: String): String =
        URLEncoder.encode(hanzi.trim(), StandardCharsets.UTF_8.name())
            .replace("+", "%20")

    fun buildPlecoUriString(hanzi: String): String =
        "$PLECO_URI_PREFIX${encodeHanzi(hanzi)}"

    fun buildWebDictionaryUrl(
        hanzi: String,
        dictionary: WebDictionary,
        customTemplate: String = ""
    ): String {
        val encoded = encodeHanzi(hanzi)
        return when (dictionary) {
            WebDictionary.MDBG ->
                "https://www.mdbg.net/chinese/dictionary?page=worddict&wdrst=0&wdqb=$encoded"
            WebDictionary.WIKTIONARY ->
                "https://en.wiktionary.org/wiki/$encoded#Chinese"
            WebDictionary.DONG_CHINESE ->
                "https://www.dong-chinese.com/dictionary/search/$encoded"
            WebDictionary.YELLOWBRIDGE ->
                "https://www.yellowbridge.com/chinese/dictionary.php?word=$encoded"
            WebDictionary.CUSTOM -> {
                val trimmed = customTemplate.trim()
                if (trimmed.contains(HANZI_PLACEHOLDER)) {
                    trimmed.replace(HANZI_PLACEHOLDER, encoded)
                } else {
                    "https://www.mdbg.net/chinese/dictionary?page=worddict&wdrst=0&wdqb=$encoded"
                }
            }
        }
    }

    fun isPlecoInstalled(context: Context): Boolean {
        val probeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(buildPlecoUriString("你好")))
        return context.packageManager.resolveActivity(probeIntent, 0) != null
    }

    fun openPlecoOrFallback(
        context: Context,
        hanzi: String,
        settings: GlobalSettings
    ): Boolean {
        if (isPlecoInstalled(context)) {
            if (launchViewIntent(context, buildPlecoUriString(hanzi))) {
                return true
            }
        }
        return openWebDictionary(
            context = context,
            hanzi = hanzi,
            dictionary = settings.preferredWebDictionary,
            customTemplate = settings.customDictionaryUrlTemplate
        )
    }

    fun openWebDictionary(
        context: Context,
        hanzi: String,
        dictionary: WebDictionary,
        customTemplate: String = ""
    ): Boolean {
        val url = buildWebDictionaryUrl(hanzi, dictionary, customTemplate)
        return launchViewIntent(context, url)
    }

    private fun launchViewIntent(context: Context, uriString: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
