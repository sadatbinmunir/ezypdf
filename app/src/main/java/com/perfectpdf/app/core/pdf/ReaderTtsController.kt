package com.perfectpdf.app.core.pdf

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class TtsUiState(
    val isVisible: Boolean = false,
    val isSpeaking: Boolean = false,
    val isReady: Boolean = false,
    val speechRate: Float = 1.0f,
    val currentPageIndex: Int = 0,
    val statusMessage: String? = null
)

/**
 * Offline Android TextToSpeech controller for reading extracted PDF page text aloud.
 */
class ReaderTtsController(
    context: Context,
    private val onPageFinished: (completedPageIndex: Int) -> Unit
) {
    private val _state = MutableStateFlow(TtsUiState())
    val state: StateFlow<TtsUiState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var appContext: Context = context.applicationContext
    private var isInitialized = false
    private var pendingSpeak: Pair<Int, String>? = null

    fun ensureInitialized() {
        if (tts != null) return
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isInitialized = true
                tts?.language = Locale.getDefault()
                tts?.setSpeechRate(_state.value.speechRate)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _state.value = _state.value.copy(isSpeaking = true, statusMessage = null)
                    }

                    override fun onDone(utteranceId: String?) {
                        val pageIdx = _state.value.currentPageIndex
                        _state.value = _state.value.copy(isSpeaking = false)
                        if (utteranceId?.startsWith("page_") == true) {
                            onPageFinished(pageIdx)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.value = _state.value.copy(
                            isSpeaking = false,
                            statusMessage = "Speech playback failed."
                        )
                    }
                })
                _state.value = _state.value.copy(isReady = true)
                pendingSpeak?.let { (pageIdx, text) ->
                    pendingSpeak = null
                    speakPage(pageIdx, text)
                }
            } else {
                _state.value = _state.value.copy(
                    isReady = false,
                    statusMessage = "Text-to-Speech unavailable on this device."
                )
            }
        }
    }

    fun showBar(currentPageIndex: Int) {
        ensureInitialized()
        _state.value = _state.value.copy(isVisible = true, currentPageIndex = currentPageIndex)
    }

    fun speakPage(pageIndex: Int, text: String) {
        ensureInitialized()
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            _state.value = _state.value.copy(
                isVisible = true,
                isSpeaking = false,
                currentPageIndex = pageIndex,
                statusMessage = "No selectable text on page ${pageIndex + 1}."
            )
            return
        }
        _state.value = _state.value.copy(
            isVisible = true,
            currentPageIndex = pageIndex,
            statusMessage = null
        )
        if (!isInitialized) {
            pendingSpeak = pageIndex to cleaned
            return
        }
        val engine = tts ?: return
        engine.setSpeechRate(_state.value.speechRate)
        // Android TTS enforces a per-utterance length cap; keep chunks under 3800 chars.
        val chunks = chunkText(cleaned, maxLen = 3600)
        chunks.forEachIndexed { idx, chunk ->
            val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val isLast = idx == chunks.lastIndex
            val utteranceId = if (isLast) "page_${pageIndex}_${UUID.randomUUID()}" else "chunk_${UUID.randomUUID()}"
            engine.speak(chunk, mode, null, utteranceId)
        }
    }

    fun pauseOrStop() {
        pendingSpeak = null
        runCatching { tts?.stop() }
        _state.value = _state.value.copy(isSpeaking = false)
    }

    fun hideAndStop() {
        pauseOrStop()
        _state.value = _state.value.copy(isVisible = false, statusMessage = null)
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.75f, 2.0f)
        _state.value = _state.value.copy(speechRate = clamped)
        tts?.setSpeechRate(clamped)
    }

    fun shutdown() {
        pendingSpeak = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isInitialized = false
    }

    private fun chunkText(text: String, maxLen: Int): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val chunks = mutableListOf<String>()
        var index = 0
        while (index < text.length) {
            var end = (index + maxLen).coerceAtMost(text.length)
            if (end < text.length) {
                val lastSpace = text.lastIndexOf(' ', startIndex = end)
                if (lastSpace > index + maxLen / 2) end = lastSpace
            }
            chunks.add(text.substring(index, end).trim())
            index = end
        }
        return chunks.filter { it.isNotEmpty() }
    }
}
