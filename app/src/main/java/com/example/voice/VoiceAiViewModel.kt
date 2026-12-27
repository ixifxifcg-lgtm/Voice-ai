package com.example.voice

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.local.PulseVoiceDatabase
import com.example.data.local.SpeedMode
import com.example.data.local.VoiceSettings
import com.example.data.local.VoiceTurnEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "VoiceAiViewModel"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface VoiceStageState {
    data object Idle : VoiceStageState
    data class Listening(val partialText: String) : VoiceStageState
    data class Thinking(val userPrompt: String) : VoiceStageState
    data class Streaming(
        val userPrompt: String,
        val partialReply: String,
        val ttftMs: Long,
        val engineLabel: String
    ) : VoiceStageState

    data class Ready(
        val turn: VoiceTurnEntity
    ) : VoiceStageState

    data class Error(
        val userPrompt: String,
        val message: String
    ) : VoiceStageState
}

data class VoiceDashboardState(
    val stage: VoiceStageState = VoiceStageState.Idle,
    val isOnline: Boolean = true,
    val isSpeaking: Boolean = false,
    val amplitude: Float = 0f,
    val settings: VoiceSettings = VoiceSettings(),
    val history: List<VoiceTurnEntity> = emptyList(),
    val statusBanner: String? = null
)

class VoiceAiViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val database = PulseVoiceDatabase.getInstance(appContext)
    private val voiceTurnDao = database.voiceTurnDao()
    private val preferencesRepository = PreferencesRepository(appContext)
    private val connectivityObserver = ConnectivityObserver(appContext)
    private val offlineEngine = OfflineVoiceEngine(appContext, voiceTurnDao)

    private val voiceOutput = VoiceOutputManager(appContext) {
        if (settingsFlow.value.continuousConversation && _stageState.value is VoiceStageState.Ready) {
            viewModelScope.launch {
                startVoiceCaptureIfPermitted?.invoke()
            }
        }
    }

    var startVoiceCaptureIfPermitted: (() -> Unit)? = null

    private val speechInput = SpeechInputManager(
        context = appContext,
        onFinalTranscript = { transcript ->
            submitPrompt(transcript)
        },
        onSpeechError = { errMsg ->
            _statusBanner.value = errMsg
            if (_stageState.value is VoiceStageState.Listening) {
                _stageState.value = VoiceStageState.Idle
            }
        }
    )

    private val voiceSystemInstruction = content {
        text(
            "You are PulseVoice, an ultra-low-latency voice AI assistant built by Viraj Kumar Sinha. " +
                "Optimize every reply for immediate spoken playback: lead directly with the answer in 1 to 3 crisp sentences unless the user asks for deep detail. " +
                "Do not use markdown asterisks, bullet symbols, or raw code blocks unless explicitly requested."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.6f
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = voiceSystemInstruction
        )

    private val balancedPrimaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val ultraFastModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val _stageState = MutableStateFlow<VoiceStageState>(VoiceStageState.Idle)
    private val _statusBanner = MutableStateFlow<String?>(null)

    private val settingsFlow: StateFlow<VoiceSettings> = preferencesRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, VoiceSettings())

    private val historyFlow: StateFlow<List<VoiceTurnEntity>> = voiceTurnDao.observeAllTurns()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var activeInferenceJob: Job? = null

    val uiState: StateFlow<VoiceDashboardState> = combine(
        combine(
            _stageState,
            connectivityObserver.isOnline,
            voiceOutput.isSpeaking,
            speechInput.amplitude
        ) { stage, online, speaking, amp ->
            QuadState(stage, online, speaking, amp)
        },
        settingsFlow,
        historyFlow,
        _statusBanner
    ) { quad, settings, history, banner ->
        val effectiveOnline = quad.isOnline && !settings.forceOfflineMode
        val effectiveStage = if (quad.stage is VoiceStageState.Listening) {
            VoiceStageState.Listening(speechInput.partialTranscript.value)
        } else {
            quad.stage
        }
        VoiceDashboardState(
            stage = effectiveStage,
            isOnline = effectiveOnline,
            isSpeaking = quad.isSpeaking,
            amplitude = quad.amplitude,
            settings = settings,
            history = history,
            statusBanner = banner
        )
    }.combine(speechInput.partialTranscript) { state, partial ->
        if (state.stage is VoiceStageState.Listening) {
            state.copy(stage = VoiceStageState.Listening(partial))
        } else {
            state
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VoiceDashboardState()
    )

    init {
        viewModelScope.launch {
            settingsFlow.collect { settings ->
                voiceOutput.setSpeechRate(settings.speechRate)
            }
        }
    }

    fun startListening() {
        _statusBanner.value = null
        // Barge-in: immediately interrupt active TTS or inference
        activeInferenceJob?.cancel()
        voiceOutput.stop()
        val useOfflineRecognizer = !connectivityObserver.refresh() || settingsFlow.value.forceOfflineMode
        _stageState.value = VoiceStageState.Listening("")
        speechInput.startListening(preferOffline = useOfflineRecognizer)
    }

    fun stopListening() {
        speechInput.stopListening()
        if (_stageState.value is VoiceStageState.Listening) {
            val partial = speechInput.partialTranscript.value.trim()
            if (partial.isNotEmpty()) {
                submitPrompt(partial)
            } else {
                _stageState.value = VoiceStageState.Idle
            }
        }
    }

    fun stopSpeakingOrCancel() {
        activeInferenceJob?.cancel()
        voiceOutput.stop()
        speechInput.stopListening()
        if (_stageState.value is VoiceStageState.Thinking || _stageState.value is VoiceStageState.Streaming) {
            _stageState.value = VoiceStageState.Idle
        }
    }

    fun replayTurn(turn: VoiceTurnEntity) {
        voiceOutput.speakImmediate(turn.assistantText)
    }

    fun submitPrompt(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return

        _statusBanner.value = null
        speechInput.stopListening()
        voiceOutput.stop()
        activeInferenceJob?.cancel()

        val settings = settingsFlow.value
        val onlineNow = connectivityObserver.refresh() && !settings.forceOfflineMode

        activeInferenceJob = viewModelScope.launch {
            val startMs = SystemClock.elapsedRealtime()

            if (!onlineNow) {
                runOfflineTurn(prompt, startMs, settings.speakReplies)
                return@launch
            }

            _stageState.value = VoiceStageState.Thinking(prompt)
            try {
                val recentTurns = voiceTurnDao.getRecentTurns(6).reversed()
                val chatHistory: List<Content> = buildList {
                    for (t in recentTurns) {
                        if (!t.isOfflineQueued) {
                            add(content("user") { text(t.userText) })
                            add(content("model") { text(t.assistantText) })
                        }
                    }
                }

                val speakSessionId = if (settings.speakReplies) voiceOutput.beginStreamSession() else -1
                var usedEngineLabel = if (settings.speedMode == SpeedMode.ULTRA_FAST) {
                    "FLASH-LITE"
                } else {
                    "HYDROGEN"
                }
                var firstTokenMs = -1L

                val replyText = executeStreamingAi(
                    speedMode = settings.speedMode,
                    history = chatHistory,
                    userMessage = prompt,
                    onAttemptStart = { label ->
                        usedEngineLabel = label
                    },
                    onTokenChunk = { partial, delta, chunker ->
                        if (firstTokenMs < 0L) {
                            firstTokenMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                        }
                        _stageState.value = VoiceStageState.Streaming(
                            userPrompt = prompt,
                            partialReply = partial,
                            ttftMs = firstTokenMs,
                            engineLabel = usedEngineLabel
                        )
                        if (settings.speakReplies) {
                            chunker.append(delta).forEach { (segment, isFirst) ->
                                voiceOutput.enqueueStreamSegment(speakSessionId, segment, isFirst)
                            }
                        }
                    },
                    onStreamComplete = { chunker ->
                        if (settings.speakReplies) {
                            chunker.flushRemainder()?.let { (segment, isFirst) ->
                                voiceOutput.enqueueStreamSegment(speakSessionId, segment, isFirst)
                            }
                        }
                    }
                )

                val totalMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                val finalTtft = if (firstTokenMs > 0L) firstTokenMs else totalMs

                if (replyText.isNotBlank()) {
                    val savedId = voiceTurnDao.insertTurn(
                        VoiceTurnEntity(
                            userText = prompt,
                            assistantText = replyText,
                            sourceEngine = usedEngineLabel,
                            ttftMs = finalTtft,
                            totalMs = totalMs,
                            isOfflineQueued = false
                        )
                    )
                    val savedTurn = VoiceTurnEntity(
                        id = savedId,
                        userText = prompt,
                        assistantText = replyText,
                        sourceEngine = usedEngineLabel,
                        ttftMs = finalTtft,
                        totalMs = totalMs,
                        isOfflineQueued = false
                    )
                    _stageState.value = VoiceStageState.Ready(savedTurn)
                } else {
                    _stageState.value = VoiceStageState.Error(
                        userPrompt = prompt,
                        message = "Model returned an empty response."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice AI request timed out", e)
                _stageState.value = VoiceStageState.Error(
                    userPrompt = prompt,
                    message = "Response timed out. Check connection or switch to Offline Mode."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice AI generation failed", e)
                // If network dropped mid-flight, fallback transparently only if genuinely offline
                if (!connectivityObserver.refresh()) {
                    runOfflineTurn(prompt, startMs, settings.speakReplies)
                } else {
                    _stageState.value = VoiceStageState.Error(
                        userPrompt = prompt,
                        message = e.localizedMessage ?: "Voice AI request failed."
                    )
                }
            }
        }
    }

    private suspend fun runOfflineTurn(
        prompt: String,
        startMs: Long,
        speakReplies: Boolean
    ) {
        val offlineReply = offlineEngine.respond(prompt)
        val elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
        if (speakReplies) {
            voiceOutput.speakImmediate(offlineReply.text)
        }
        val entity = VoiceTurnEntity(
            userText = prompt,
            assistantText = offlineReply.text,
            sourceEngine = "OFFLINE",
            ttftMs = elapsedMs,
            totalMs = elapsedMs,
            isOfflineQueued = offlineReply.isOfflineQueuedForCloud
        )
        val savedId = voiceTurnDao.insertTurn(entity)
        _stageState.value = VoiceStageState.Ready(entity.copy(id = savedId))
    }

    private suspend fun executeStreamingAi(
        speedMode: SpeedMode,
        history: List<Content>,
        userMessage: String,
        onAttemptStart: (String) -> Unit,
        onTokenChunk: (partial: String, delta: String, chunker: StreamingSpeechChunker) -> Unit,
        onStreamComplete: (StreamingSpeechChunker) -> Unit
    ): String {
        if (speedMode == SpeedMode.ULTRA_FAST) {
            onAttemptStart("FLASH-LITE")
            return withTimeout(FALLBACK_TIMEOUT_MS) {
                streamWithModel(ultraFastModel, history, userMessage, onTokenChunk, onStreamComplete)
            }
        }

        return runWithFallback(
            onPrimaryAttempt = { onAttemptStart("HYDROGEN") },
            onFallbackAttempt = { onAttemptStart("FLASH-LITE") }
        ) { model ->
            streamWithModel(model, history, userMessage, onTokenChunk, onStreamComplete)
        }
    }

    private suspend fun streamWithModel(
        model: GenerativeModel,
        history: List<Content>,
        userMessage: String,
        onTokenChunk: (partial: String, delta: String, chunker: StreamingSpeechChunker) -> Unit,
        onStreamComplete: (StreamingSpeechChunker) -> Unit
    ): String {
        val chat = model.startChat(history = history)
        val accumulated = StringBuilder()
        val speechChunker = StreamingSpeechChunker()
        chat.sendMessageStream(userMessage).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                onTokenChunk(accumulated.toString(), delta, speechChunker)
            }
        }
        onStreamComplete(speechChunker)
        return accumulated.toString().trim()
    }

    private suspend fun <T> runWithFallback(
        onPrimaryAttempt: () -> Unit,
        onFallbackAttempt: () -> Unit,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            onPrimaryAttempt()
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(balancedPrimaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        onFallbackAttempt()
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(ultraFastModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    fun setSpeedMode(mode: SpeedMode) {
        viewModelScope.launch { preferencesRepository.setSpeedMode(mode) }
    }

    fun toggleSpeakReplies() {
        val next = !settingsFlow.value.speakReplies
        if (!next) voiceOutput.stop()
        viewModelScope.launch { preferencesRepository.setSpeakReplies(next) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { preferencesRepository.setSpeechRate(rate) }
    }

    fun setContinuousConversation(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setContinuousConversation(enabled) }
    }

    fun setForceOfflineMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setForceOfflineMode(enabled) }
    }

    fun deleteTurn(id: Long) {
        viewModelScope.launch { voiceTurnDao.deleteTurnById(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            voiceTurnDao.clearAll()
            _stageState.value = VoiceStageState.Idle
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    override fun onCleared() {
        super.onCleared()
        speechInput.release()
        voiceOutput.release()
        connectivityObserver.release()
    }
}

private data class QuadState(
    val stage: VoiceStageState,
    val isOnline: Boolean,
    val isSpeaking: Boolean,
    val amplitude: Float
)
