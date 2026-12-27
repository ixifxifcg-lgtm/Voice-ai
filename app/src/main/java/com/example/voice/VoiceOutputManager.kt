package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "VoiceOutputManager"

class VoiceOutputManager(
    context: Context,
    private val onAllUtterancesFinished: () -> Unit = {}
) {
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var currentSpeechRate = 1.15f

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val activeUtterances = AtomicInteger(0)
    private val pendingQueue = mutableListOf<Pair<String, Boolean>>()
    private var streamSessionId = 0

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                val langResult = engine?.setLanguage(Locale.getDefault())
                if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                    langResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    engine?.setLanguage(Locale.US)
                }
                engine?.setSpeechRate(currentSpeechRate)
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        val remaining = activeUtterances.decrementAndGet().coerceAtLeast(0)
                        if (remaining == 0) {
                            _isSpeaking.value = false
                            onAllUtterancesFinished()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        val remaining = activeUtterances.decrementAndGet().coerceAtLeast(0)
                        if (remaining == 0) {
                            _isSpeaking.value = false
                        }
                    }
                })
                isReady = true
                flushPendingIfReady()
            } else {
                Log.w(TAG, "TextToSpeech initialization failed with status=$status")
            }
        }
    }

    fun setSpeechRate(rate: Float) {
        currentSpeechRate = rate.coerceIn(0.8f, 1.8f)
        if (isReady) {
            tts?.setSpeechRate(currentSpeechRate)
        }
    }

    fun speakImmediate(text: String) {
        val clean = cleanForSpeech(text)
        if (clean.isBlank()) return
        streamSessionId++
        enqueueSegment(clean, flush = true)
    }

    fun beginStreamSession(): Int {
        stop()
        streamSessionId++
        return streamSessionId
    }

    fun enqueueStreamSegment(sessionId: Int, text: String, isFirstSegment: Boolean) {
        if (sessionId != streamSessionId) return
        val clean = cleanForSpeech(text)
        if (clean.isBlank()) return
        enqueueSegment(clean, flush = isFirstSegment)
    }

    fun stop() {
        streamSessionId++
        synchronized(pendingQueue) {
            pendingQueue.clear()
        }
        activeUtterances.set(0)
        _isSpeaking.value = false
        try {
            tts?.stop()
        } catch (_: Exception) {
            // Ignore
        }
    }

    fun release() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
            // Ignore
        }
        tts = null
        isReady = false
    }

    private fun enqueueSegment(text: String, flush: Boolean) {
        if (!isReady) {
            synchronized(pendingQueue) {
                if (flush) pendingQueue.clear()
                pendingQueue.add(text to flush)
            }
            return
        }
        if (flush) {
            activeUtterances.set(0)
        }
        activeUtterances.incrementAndGet()
        _isSpeaking.value = true
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val utteranceId = "pv_${System.nanoTime()}"
        tts?.speak(text, mode, null, utteranceId)
    }

    private fun flushPendingIfReady() {
        val items = synchronized(pendingQueue) {
            val copy = pendingQueue.toList()
            pendingQueue.clear()
            copy
        }
        items.forEachIndexed { index, (text, flush) ->
            enqueueSegment(text, flush = flush && index == 0)
        }
    }

    private fun cleanForSpeech(raw: String): String {
        return raw
            .replace("**", "")
            .replace("*", "")
            .replace("`", "")
            .replace("#", "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

/**
 * Extracts speakable sentences/clauses as soon as they stream in so TTS starts
 * talking before the full LLM response finishes generating.
 */
class StreamingSpeechChunker {
    private val pending = StringBuilder()
    private var emittedFirst = false

    fun append(delta: String): List<Pair<String, Boolean>> {
        pending.append(delta)
        val out = mutableListOf<Pair<String, Boolean>>()

        while (true) {
            val current = pending.toString()
            val boundaryIdx = findSpeakBoundary(current, isInitial = !emittedFirst)
            if (boundaryIdx < 0) break

            val chunk = current.substring(0, boundaryIdx + 1).trim()
            pending.delete(0, boundaryIdx + 1)
            if (chunk.isNotEmpty()) {
                val isFirst = !emittedFirst
                emittedFirst = true
                out.add(chunk to isFirst)
            }
        }
        return out
    }

    fun flushRemainder(): Pair<String, Boolean>? {
        val leftover = pending.toString().trim()
        pending.clear()
        if (leftover.isEmpty()) return null
        val isFirst = !emittedFirst
        emittedFirst = true
        return leftover to isFirst
    }

    private fun findSpeakBoundary(text: String, isInitial: Boolean): Int {
        for (i in text.indices) {
            val c = text[i]
            if (c == '.' || c == '!' || c == '?' || c == '\n') {
                if (i >= 4) return i
            }
        }
        // For the very first spoken clause, speak at a comma/colon/semicolon once >= 28 chars
        // so first-audio latency feels near-instant.
        if (isInitial && text.length >= 28) {
            for (i in 24 until text.length) {
                val c = text[i]
                if (c == ',' || c == ';' || c == ':') return i
            }
        }
        // If a very long sentence keeps streaming without punctuation, flush on a word boundary
        if (text.length >= 110) {
            val spaceIdx = text.lastIndexOf(' ', 105)
            if (spaceIdx > 40) return spaceIdx
        }
        return -1
    }
}
