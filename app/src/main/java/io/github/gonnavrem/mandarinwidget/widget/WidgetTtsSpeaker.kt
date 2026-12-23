package io.github.gonnavrem.mandarinwidget.widget

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.widget.Toast
import io.github.gonnavrem.mandarinwidget.R
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight zh-CN TTS helper designed for BroadcastReceiver.goAsync() windows
 * (no foreground service or persistent notification). Releases TextToSpeech cleanly
 * on completion, error, or safety timeout.
 */
object WidgetTtsSpeaker {

    private const val TAG = "WidgetTtsSpeaker"
    private const val SAFETY_TIMEOUT_MS = 8_500L

    fun speak(
        context: Context,
        text: String,
        speechRate: Float = 0.85f,
        onComplete: () -> Unit = {}
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            onComplete()
            return
        }

        val appContext = context.applicationContext
        val mainHandler = Handler(Looper.getMainLooper())
        val finished = AtomicBoolean(false)
        var ttsRef: TextToSpeech? = null
        var timeoutRunnable: Runnable? = null

        fun cleanupAndFinish() {
            if (!finished.compareAndSet(false, true)) return
            timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            val engine = ttsRef
            ttsRef = null
            if (engine != null) {
                try {
                    engine.stop()
                    engine.shutdown()
                } catch (e: Exception) {
                    Log.w(TAG, "Error shutting down TextToSpeech", e)
                }
            }
            onComplete()
        }

        mainHandler.post {
            val timeout = Runnable {
                Log.w(TAG, "TTS playback timed out after ${SAFETY_TIMEOUT_MS}ms")
                cleanupAndFinish()
            }
            timeoutRunnable = timeout
            mainHandler.postDelayed(timeout, SAFETY_TIMEOUT_MS)

            val utteranceId = "mw_tts_${UUID.randomUUID()}"
            lateinit var tts: TextToSpeech
            tts = TextToSpeech(appContext) { status ->
                if (finished.get()) {
                    try {
                        tts.shutdown()
                    } catch (e: Exception) {
                        Log.w(TAG, "Error shutting down late TTS instance", e)
                    }
                    return@TextToSpeech
                }

                if (status != TextToSpeech.SUCCESS) {
                    Log.w(TAG, "TextToSpeech init failed with status=$status")
                    showMissingVoiceToast(appContext, mainHandler)
                    cleanupAndFinish()
                    return@TextToSpeech
                }

                val langResult = tts.setLanguage(Locale.SIMPLIFIED_CHINESE)
                if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                    langResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    Log.w(TAG, "Mandarin zh-CN voice data missing or unsupported (code=$langResult)")
                    showMissingVoiceToast(appContext, mainHandler)
                    cleanupAndFinish()
                    return@TextToSpeech
                }

                tts.setSpeechRate(speechRate.coerceIn(0.6f, 1.2f))
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit

                    override fun onDone(id: String?) {
                        mainHandler.post { cleanupAndFinish() }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        mainHandler.post { cleanupAndFinish() }
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        Log.w(TAG, "TTS utterance error code=$errorCode")
                        mainHandler.post { cleanupAndFinish() }
                    }
                })

                val speakResult = tts.speak(trimmed, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                if (speakResult != TextToSpeech.SUCCESS) {
                    Log.w(TAG, "TTS speak() returned error code=$speakResult")
                    cleanupAndFinish()
                }
            }
            ttsRef = tts
        }
    }

    private fun showMissingVoiceToast(context: Context, mainHandler: Handler) {
        mainHandler.post {
            Toast.makeText(
                context,
                context.getString(R.string.widget_tts_missing_chinese_voice),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
