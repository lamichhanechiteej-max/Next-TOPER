package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AiMessage
import com.example.data.model.StudyResource
import com.example.data.repository.AiTutorRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

sealed interface AiTurnState {
    data object Idle : AiTurnState
    data object Loading : AiTurnState
    data class Streaming(val partialText: String) : AiTurnState
    data class Error(val message: String) : AiTurnState
}

enum class VoiceState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    PAUSED,
}

class AiAssistantViewModel(
    private val appContext: Context,
    private val userId: String,
    private val aiRepo: AiTutorRepository,
) : ViewModel() {
    private val _history = MutableStateFlow<List<AiMessage>>(emptyList())
    val history: StateFlow<List<AiMessage>> = _history.asStateFlow()

    private val _turnState = MutableStateFlow<AiTurnState>(AiTurnState.Idle)
    val turnState: StateFlow<AiTurnState> = _turnState.asStateFlow()

    private val _matchedResources = MutableStateFlow<List<StudyResource>>(emptyList())
    val matchedResources: StateFlow<List<StudyResource>> = _matchedResources.asStateFlow()

    private val _voiceState = MutableStateFlow(VoiceState.IDLE)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    private val _voiceTranscript = MutableStateFlow("")
    val voiceTranscript: StateFlow<String> = _voiceTranscript.asStateFlow()

    private val _voiceStatusNote = MutableStateFlow("")
    val voiceStatusNote: StateFlow<String> = _voiceStatusNote.asStateFlow()

    private val _continuousMode = MutableStateFlow(true)
    val continuousMode: StateFlow<Boolean> = _continuousMode.asStateFlow()

    private var attachedImage: Bitmap? = null
    private val _hasAttachedImage = MutableStateFlow(false)
    val hasAttachedImage: StateFlow<Boolean> = _hasAttachedImage.asStateFlow()

    private var pdfContextText: String? = null
    private val _attachedPdfTitle = MutableStateFlow<String?>(null)
    val attachedPdfTitle: StateFlow<String?> = _attachedPdfTitle.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var voiceLanguage = "en"
    private var maleVoice = true
    private var latestResources: List<StudyResource> = emptyList()
    private var onActivityCallback: (() -> Unit)? = null

    init {
        viewModelScope.launch {
            aiRepo.observeAiHistory(userId)
                .catch { Log.w("AiVM", "AI history stream error", it) }
                .collect { _history.value = it }
        }
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _voiceState.value = VoiceState.SPEAKING
                    }

                    override fun onDone(utteranceId: String?) {
                        if (_voiceState.value == VoiceState.SPEAKING) {
                            if (_continuousMode.value) {
                                _voiceState.value = VoiceState.LISTENING
                                startListeningInternal()
                            } else {
                                _voiceState.value = VoiceState.IDLE
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _voiceState.value = VoiceState.IDLE
                    }
                })
            }
        }
    }

    fun attachImageUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@launch
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@launch
                val maxDim = 1024
                val scale = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height, 1f)
                attachedImage = Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
                _hasAttachedImage.value = true
            } catch (e: Exception) {
                Log.e("AiVM", "Image attach failed", e)
            }
        }
    }

    fun clearAttachedImage() {
        attachedImage = null
        _hasAttachedImage.value = false
    }

    fun attachPdfContext(title: String, text: String) {
        _attachedPdfTitle.value = title
        pdfContextText = text
    }

    fun clearPdfContext() {
        _attachedPdfTitle.value = null
        pdfContextText = null
    }

    fun setContinuousMode(enabled: Boolean) {
        _continuousMode.value = enabled
    }

    fun askQuestion(
        question: String,
        language: String,
        isOnline: Boolean,
        hasResourceAccess: Boolean,
        publicResources: List<StudyResource>,
        speakResponse: Boolean = false,
        maleVoicePreferred: Boolean = true,
        onStudyActivity: () -> Unit = {},
    ) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() && attachedImage == null) return
        if (!isOnline) {
            _turnState.value = AiTurnState.Error("Internet connection is required for the AI Assistant. Your downloaded PDFs and notes still work offline.")
            return
        }
        voiceLanguage = language
        maleVoice = maleVoicePreferred
        latestResources = publicResources
        onActivityCallback = onStudyActivity

        val imageToSend = attachedImage
        attachedImage = null
        _hasAttachedImage.value = false

        val matched = if (hasResourceAccess) {
            aiRepo.findMatchingResources(trimmed, publicResources)
        } else {
            emptyList()
        }
        _matchedResources.value = matched

        viewModelScope.launch {
            _turnState.value = AiTurnState.Loading
            if (speakResponse) _voiceState.value = VoiceState.THINKING

            val userDisplayText = if (imageToSend != null) "[Image] $trimmed" else trimmed
            aiRepo.saveMessage(userId, "user", userDisplayText.ifBlank { "Please explain this image." }, language)

            try {
                val reply = aiRepo.streamReply(
                    promptText = trimmed.ifBlank { "Explain and solve the question shown in this image step by step." },
                    language = language,
                    historyMessages = _history.value,
                    attachedImage = imageToSend,
                    pdfContext = pdfContextText,
                    accessibleResources = matched,
                    onChunk = { partial ->
                        _turnState.value = AiTurnState.Streaming(partial)
                    },
                )
                if (reply.isNotBlank()) {
                    aiRepo.saveMessage(userId, "model", reply, language)
                    _turnState.value = AiTurnState.Idle
                    onStudyActivity()
                    if (speakResponse) {
                        speakText(reply, language, maleVoicePreferred)
                    }
                } else {
                    _turnState.value = AiTurnState.Error("AI returned an empty response. Please try again.")
                    if (speakResponse) _voiceState.value = VoiceState.IDLE
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("AiVM", "AI timed out", e)
                _turnState.value = AiTurnState.Error("AI response timed out. Please try again.")
                if (speakResponse) _voiceState.value = VoiceState.IDLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AiVM", "AI generation failed", e)
                _turnState.value = AiTurnState.Error(e.localizedMessage ?: "AI request failed.")
                if (speakResponse) _voiceState.value = VoiceState.IDLE
            }
        }
    }

    fun startVoiceConversation(
        language: String,
        maleVoicePreferred: Boolean,
        hasResourceAccess: Boolean,
        publicResources: List<StudyResource>,
        onStudyActivity: () -> Unit,
    ) {
        voiceLanguage = language
        maleVoice = maleVoicePreferred
        latestResources = publicResources
        onActivityCallback = onStudyActivity
        _voiceStatusNote.value = if (language == "ne") {
            "Turn-based Nepali voice (सुनिरहेको छ...)"
        } else {
            "Turn-based voice mode (Listening...)"
        }
        interruptSpeaking()
        _voiceState.value = VoiceState.LISTENING
        startListeningInternal(hasResourceAccess)
    }

    private fun startListeningInternal(hasResourceAccess: Boolean = true) {
        viewModelScope.launch(Dispatchers.Main) {
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                    _voiceState.value = VoiceState.IDLE
                    _voiceStatusNote.value = "Speech recognition service is unavailable on this device."
                    return@launch
                }
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _voiceState.value = VoiceState.LISTENING
                            _voiceStatusNote.value = if (voiceLanguage == "ne") "बोल्नुहोस्..." else "Listening — speak now..."
                        }

                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {
                            _voiceStatusNote.value = "Processing speech..."
                        }

                        override fun onError(error: Int) {
                            val msg = when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap Start or speak clearer."
                                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition."
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                                else -> "Voice recognition stopped (code $error)."
                            }
                            _voiceStatusNote.value = msg
                            _voiceState.value = VoiceState.IDLE
                        }

                        override fun onResults(results: Bundle?) {
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val spoken = matches?.firstOrNull().orEmpty().trim()
                            _voiceTranscript.value = spoken
                            if (spoken.isNotEmpty()) {
                                askQuestion(
                                    question = spoken,
                                    language = voiceLanguage,
                                    isOnline = true,
                                    hasResourceAccess = hasResourceAccess,
                                    publicResources = latestResources,
                                    speakResponse = true,
                                    maleVoicePreferred = maleVoice,
                                    onStudyActivity = { onActivityCallback?.invoke() },
                                )
                            } else {
                                _voiceState.value = VoiceState.IDLE
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            if (!partial.isNullOrBlank()) _voiceTranscript.value = partial
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (voiceLanguage == "ne") "ne-NP" else "en-US")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                Log.e("AiVM", "Voice start error", e)
                _voiceState.value = VoiceState.IDLE
                _voiceStatusNote.value = e.localizedMessage ?: "Could not start microphone."
            }
        }
    }

    private fun speakText(text: String, language: String, preferMale: Boolean) {
        if (!ttsReady) {
            _voiceState.value = VoiceState.IDLE
            return
        }
        val locale = if (language == "ne") Locale("ne", "NP") else Locale.US
        tts?.language = locale
        // Pick male voice when available and preferred
        if (preferMale) {
            try {
                val maleVoiceMatch = tts?.voices?.firstOrNull { v ->
                    v.locale.language == locale.language &&
                        (v.name.contains("male", ignoreCase = true) || v.name.contains("m-", ignoreCase = true) || v.name.contains("iom", ignoreCase = true))
                }
                if (maleVoiceMatch != null) tts?.voice = maleVoiceMatch
                tts?.setPitch(0.88f)
            } catch (_: Exception) {
            }
        } else {
            tts?.setPitch(1.02f)
        }
        val clean = text.replace(Regex("[*_#`]+"), " ").take(1200)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun interruptSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        if (_voiceState.value == VoiceState.SPEAKING) {
            _voiceState.value = VoiceState.PAUSED
        }
    }

    fun stopVoice() {
        try {
            tts?.stop()
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
        _voiceState.value = VoiceState.IDLE
        _voiceStatusNote.value = "Voice stopped."
    }

    fun clearHistory() = viewModelScope.launch {
        aiRepo.clearHistory(userId)
        _matchedResources.value = emptyList()
    }

    override fun onCleared() {
        super.onCleared()
        try {
            speechRecognizer?.destroy()
            tts?.shutdown()
        } catch (_: Exception) {
        }
    }
}
