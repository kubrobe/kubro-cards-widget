package com.kubrobe.kubrocards.data

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID

/** Reads Korean aloud with the phone's text-to-speech (Google's Korean voice works best). */
object Speaker {
    enum class Result { SPOKEN, NO_KOREAN_VOICE, NO_ENGINE }

    private var tts: TextToSpeech? = null
    private var ready: CompletableDeferred<Boolean>? = null
    private var korean: Boolean = false

    private suspend fun engine(context: Context): TextToSpeech? {
        val existing = tts
        val r = ready
        if (existing != null && r != null) return if (r.await()) existing else null
        val done = CompletableDeferred<Boolean>()
        ready = done
        tts = TextToSpeech(context.applicationContext) { status -> done.complete(status == TextToSpeech.SUCCESS) }
        val ok = withTimeoutOrNull(5000) { done.await() } ?: false
        if (!ok) { shutdown(); return null }
        val engine = tts ?: return null
        val lang = engine.setLanguage(Locale.KOREAN)
        korean = lang != TextToSpeech.LANG_MISSING_DATA && lang != TextToSpeech.LANG_NOT_SUPPORTED
        engine.setSpeechRate(0.85f)
        return engine
    }

    /** Speaks and waits until done (up to 8 s), so the widget's tap handler stays alive meanwhile. */
    suspend fun speak(context: Context, text: String): Result {
        if (text.isBlank()) return Result.SPOKEN
        val engine = engine(context) ?: return Result.NO_ENGINE
        if (!korean) return Result.NO_KOREAN_VOICE
        val id = UUID.randomUUID().toString()
        val finished = CompletableDeferred<Unit>()
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { if (utteranceId == id) finished.complete(Unit) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { if (utteranceId == id) finished.complete(Unit) }
        })
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        withTimeoutOrNull(8000) { finished.await() }
        return Result.SPOKEN
    }

    fun shutdown() {
        tts?.shutdown(); tts = null; ready = null
    }
}
