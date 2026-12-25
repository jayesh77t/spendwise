package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.data.local.SpokenLang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SpeechPhase {
    IDLE,
    PREPARING,
    LISTENING,
    PROCESSING,
    ERROR,
}

enum class RecognitionMode {
    OFFLINE,
    SYSTEM,
}

data class SpeechCaptureState(
    val phase: SpeechPhase = SpeechPhase.IDLE,
    val activeMode: RecognitionMode = RecognitionMode.OFFLINE,
    val activeLocale: String = "en-IN",
    val partialText: String = "",
    val finalText: String = "",
    val rmsDb: Float = 0f,
    val errorMessage: String? = null,
    val isAvailable: Boolean = true,
) {
    val isListening: Boolean
        get() = phase == SpeechPhase.PREPARING || phase == SpeechPhase.LISTENING
    val isBusy: Boolean
        get() = phase == SpeechPhase.PREPARING || phase == SpeechPhase.LISTENING || phase == SpeechPhase.PROCESSING
}

class OfflineSpeechRecognizer(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var sessionId = 0
    private var activeCallback: ((String) -> Unit)? = null
    private var activeLangCode: String = SpokenLang.ENGLISH
    private var fallbackAttempted = false
    private var userInitiatedStop = false
    private var deliveredFinal = false

    private var readyWatchdog: Runnable? = null
    private var stopWatchdog: Runnable? = null

    private val _state = MutableStateFlow(
        SpeechCaptureState(isAvailable = checkAnyRecognitionAvailable())
    )
    val state: StateFlow<SpeechCaptureState> = _state.asStateFlow()

    private fun checkAnyRecognitionAvailable(): Boolean {
        val onDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        } else {
            false
        }
        return onDevice || SpeechRecognizer.isRecognitionAvailable(appContext)
    }

    fun startListening(langCode: String, onFinalResult: (String) -> Unit) {
        mainHandler.post {
            activeLangCode = langCode
            activeCallback = onFinalResult
            fallbackAttempted = false
            userInitiatedStop = false
            deliveredFinal = false

            if (!checkAnyRecognitionAvailable()) {
                _state.value = _state.value.copy(
                    phase = SpeechPhase.ERROR,
                    isAvailable = false,
                    rmsDb = 0f,
                    errorMessage = "Speech recognition is unavailable on this device. Install Google Speech Services and offline language packs.",
                )
                return@post
            }

            // Try offline / on-device recognition first
            startSession(preferOffline = true)
        }
    }

    private fun startSession(preferOffline: Boolean) {
        cancelWatchdogs()
        destroyRecognizerOnly()

        val currentSession = ++sessionId
        userInitiatedStop = false
        deliveredFinal = false

        val localeTag = when (activeLangCode) {
            SpokenLang.HINDI -> "hi-IN"
            SpokenLang.MARATHI -> "mr-IN"
            else -> "en-IN"
        }

        val canUseOnDevice = preferOffline &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)

        val actualMode = if (preferOffline && (canUseOnDevice || Build.VERSION.SDK_INT < Build.VERSION_CODES.S)) {
            RecognitionMode.OFFLINE
        } else if (preferOffline) {
            // Device has no dedicated on-device service; try standard recognizer with EXTRA_PREFER_OFFLINE first
            RecognitionMode.OFFLINE
        } else {
            RecognitionMode.SYSTEM
        }

        _state.value = SpeechCaptureState(
            phase = SpeechPhase.PREPARING,
            activeMode = actualMode,
            activeLocale = localeTag,
            partialText = "",
            finalText = "",
            rmsDb = 0f,
            errorMessage = null,
            isAvailable = true,
        )

        val createdRecognizer = try {
            if (canUseOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
            } else {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }
        } catch (_: Exception) {
            if (preferOffline && !fallbackAttempted) {
                fallbackAttempted = true
                startSession(preferOffline = false)
            } else {
                _state.value = _state.value.copy(
                    phase = SpeechPhase.ERROR,
                    rmsDb = 0f,
                    errorMessage = "Could not open microphone recognizer. Please tap the mic to try again.",
                )
            }
            return
        }

        recognizer = createdRecognizer
        createdRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (currentSession != sessionId) return
                cancelReadyWatchdog()
                _state.value = _state.value.copy(
                    phase = SpeechPhase.LISTENING,
                    errorMessage = null,
                )
            }

            override fun onBeginningOfSpeech() {
                if (currentSession != sessionId) return
                cancelReadyWatchdog()
                _state.value = _state.value.copy(phase = SpeechPhase.LISTENING)
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (currentSession != sessionId) return
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _state.value = _state.value.copy(rmsDb = normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                if (currentSession != sessionId) return
                cancelReadyWatchdog()
                _state.value = _state.value.copy(
                    phase = SpeechPhase.PROCESSING,
                    rmsDb = 0f,
                )
                scheduleStopWatchdog(currentSession)
            }

            override fun onError(error: Int) {
                if (currentSession != sessionId) return
                cancelWatchdogs()
                val partial = _state.value.partialText.trim()

                // 1) If user tapped Stop manually, rescue any partial transcript instead of saying "Recognition cancelled."
                if (userInitiatedStop && (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                    if (partial.isNotEmpty() && !deliveredFinal) {
                        deliverTranscript(partial)
                    } else {
                        _state.value = _state.value.copy(
                            phase = SpeechPhase.IDLE,
                            rmsDb = 0f,
                            errorMessage = "No speech captured. Tap the mic to try again.",
                        )
                    }
                    return
                }

                // 2) Auto-fallback from offline → standard system recognizer once if offline pack missing/hung
                val isOfflineFallbackCandidate = actualMode == RecognitionMode.OFFLINE && !fallbackAttempted && (
                    error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                        error == SpeechRecognizer.ERROR_NETWORK ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_SERVER ||
                        error == SpeechRecognizer.ERROR_CLIENT
                    )
                if (isOfflineFallbackCandidate && !deliveredFinal) {
                    fallbackAttempted = true
                    startSession(preferOffline = false)
                    return
                }

                // 3) If partial text already captured on a transient error, still use it!
                if (partial.isNotEmpty() && !deliveredFinal && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    deliverTranscript(partial)
                    return
                }

                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check if another app is using the mic."
                    SpeechRecognizer.ERROR_CLIENT -> "Mic stopped before speech finished. Tap the mic and try speaking again."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Speech service needs the offline voice pack or internet connection."
                    SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch any words. Speak closer to the mic and try again."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech engine is busy. Wait a moment and tap mic again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard. Tap mic and speak right away."
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                        "Speech pack for $localeTag unavailable. Download it in Voice Language Packs or switch language."
                    else -> "Voice recognition error ($error). Tap the mic to try again."
                }
                _state.value = _state.value.copy(
                    phase = SpeechPhase.ERROR,
                    rmsDb = 0f,
                    errorMessage = msg,
                )
            }

            override fun onResults(results: Bundle?) {
                if (currentSession != sessionId) return
                cancelWatchdogs()
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull().orEmpty().trim()
                val partial = _state.value.partialText.trim()
                val chosen = best.ifEmpty { partial }
                if (chosen.isNotEmpty()) {
                    deliverTranscript(chosen)
                } else {
                    _state.value = _state.value.copy(
                        phase = SpeechPhase.IDLE,
                        rmsDb = 0f,
                        errorMessage = "Didn't catch any words. Tap mic to retry.",
                    )
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (currentSession != sessionId) return
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull().orEmpty().trim()
                if (text.isNotEmpty()) {
                    _state.value = _state.value.copy(partialText = text)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1000L)
            if (preferOffline) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }

        try {
            createdRecognizer.startListening(intent)
            scheduleReadyWatchdog(currentSession, preferOffline)
        } catch (e: Exception) {
            if (preferOffline && !fallbackAttempted) {
                fallbackAttempted = true
                startSession(preferOffline = false)
            } else {
                _state.value = _state.value.copy(
                    phase = SpeechPhase.ERROR,
                    rmsDb = 0f,
                    errorMessage = "Could not start microphone: ${e.localizedMessage ?: "Unknown error"}",
                )
            }
        }
    }

    private fun deliverTranscript(text: String) {
        deliveredFinal = true
        _state.value = _state.value.copy(
            phase = SpeechPhase.IDLE,
            rmsDb = 0f,
            finalText = text,
            partialText = text,
            errorMessage = null,
        )
        activeCallback?.invoke(text)
    }

    private fun scheduleReadyWatchdog(currentSession: Int, wasOffline: Boolean) {
        cancelReadyWatchdog()
        val task = Runnable {
            if (currentSession != sessionId) return@Runnable
            if (_state.value.phase == SpeechPhase.PREPARING) {
                if (wasOffline && !fallbackAttempted) {
                    fallbackAttempted = true
                    startSession(preferOffline = false)
                } else {
                    destroyRecognizerOnly()
                    _state.value = _state.value.copy(
                        phase = SpeechPhase.ERROR,
                        rmsDb = 0f,
                        errorMessage = "Microphone took too long to respond. Tap the mic to try again.",
                    )
                }
            }
        }
        readyWatchdog = task
        mainHandler.postDelayed(task, 5000L)
    }

    private fun scheduleStopWatchdog(currentSession: Int) {
        stopWatchdog?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable {
            if (currentSession != sessionId) return@Runnable
            if (_state.value.phase == SpeechPhase.PROCESSING && !deliveredFinal) {
                val partial = _state.value.partialText.trim()
                destroyRecognizerOnly()
                if (partial.isNotEmpty()) {
                    deliverTranscript(partial)
                } else {
                    _state.value = _state.value.copy(
                        phase = SpeechPhase.IDLE,
                        rmsDb = 0f,
                        errorMessage = "No words returned in time. Tap the mic to try again.",
                    )
                }
            }
        }
        stopWatchdog = task
        mainHandler.postDelayed(task, 3000L)
    }

    private fun cancelReadyWatchdog() {
        readyWatchdog?.let { mainHandler.removeCallbacks(it) }
        readyWatchdog = null
    }

    private fun cancelWatchdogs() {
        cancelReadyWatchdog()
        stopWatchdog?.let { mainHandler.removeCallbacks(it) }
        stopWatchdog = null
    }

    fun stopListening() {
        mainHandler.post {
            userInitiatedStop = true
            val currentSession = sessionId
            val currentPhase = _state.value.phase

            if (currentPhase == SpeechPhase.PREPARING) {
                // Stopped before recognizer was even ready — cancel cleanly without scary error
                cancelWatchdogs()
                sessionId++
                destroyRecognizerOnly()
                _state.value = _state.value.copy(
                    phase = SpeechPhase.IDLE,
                    rmsDb = 0f,
                    errorMessage = null,
                )
                return@post
            }

            _state.value = _state.value.copy(
                phase = SpeechPhase.PROCESSING,
                rmsDb = 0f,
            )
            try {
                recognizer?.stopListening()
            } catch (_: Exception) {
                val partial = _state.value.partialText.trim()
                if (partial.isNotEmpty()) {
                    deliverTranscript(partial)
                } else {
                    _state.value = _state.value.copy(phase = SpeechPhase.IDLE, rmsDb = 0f)
                }
                return@post
            }
            scheduleStopWatchdog(currentSession)
        }
    }

    private fun destroyRecognizerOnly() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    fun stopAndDestroy() {
        mainHandler.post {
            cancelWatchdogs()
            sessionId++
            activeCallback = null
            destroyRecognizerOnly()
            _state.value = _state.value.copy(
                phase = SpeechPhase.IDLE,
                rmsDb = 0f,
            )
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    fun reportError(message: String) {
        _state.value = _state.value.copy(
            phase = SpeechPhase.ERROR,
            rmsDb = 0f,
            errorMessage = message,
        )
    }

}
