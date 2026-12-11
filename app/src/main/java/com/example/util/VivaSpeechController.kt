package com.example.util

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

private const val TAG = "VivaSpeechController"

class VivaSpeechController(
    private val context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onVoiceLevelChanged: (Float) -> Unit,
    private val onTranscriptResult: (String) -> Unit,
    private val onSpeechError: (String) -> Unit,
    private val onLocaleWarningChanged: (String?) -> Unit = {}
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingUtterance: String? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var activeLocale: Locale = Locale.US
    private var activeLanguageName: String = "English"

    @Volatile
    var muted: Boolean = false

    val speechRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                applyActiveLocale()
                tts?.setSpeechRate(1.08f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post { onSpeakingChanged(true) }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post { onSpeakingChanged(false) }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post { onSpeakingChanged(false) }
                    }
                })
                pendingUtterance?.let {
                    pendingUtterance = null
                    speak(it)
                }
            } else {
                Log.w(TAG, "TextToSpeech init failed with status $status")
                mainHandler.post {
                    onLocaleWarningChanged("Voice synthesis unavailable on this device — text-mode Viva is active.")
                }
            }
        }
    }

    /**
     * Binds strict BCP-47 locale tag (e.g., "en-US", "hi-IN", "ml-IN") to both
     * TextToSpeech and SpeechRecognizer, surfacing an inline note if device lacks voice data.
     */
    fun setLanguageCode(bcp47Code: String, languageDisplayName: String) {
        activeLanguageName = languageDisplayName.ifBlank { bcp47Code }
        val normalizedTag = bcp47Code.trim().ifBlank { "en-US" }
        val parsed = Locale.forLanguageTag(normalizedTag)
        activeLocale = if (parsed.language.isNullOrBlank()) Locale.US else parsed
        if (ttsReady) {
            applyActiveLocale()
        }
    }

    private fun applyActiveLocale() {
        val result = tts?.setLanguage(activeLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
        val ttsMissing = result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED
        val sttMissing = !speechRecognitionAvailable

        val warning = when {
            ttsMissing && sttMissing ->
                "Voice pack & speech input for $activeLanguageName (${activeLocale.toLanguageTag()}) unavailable on this device — text-mode Viva active."
            ttsMissing ->
                "Spoken TTS pack for $activeLanguageName (${activeLocale.toLanguageTag()}) not installed on device — questions shown on screen & text-mode active."
            sttMissing ->
                "On-device speech recognition unavailable — use the quick text input below."
            else -> null
        }
        mainHandler.post { onLocaleWarningChanged(warning) }
    }

    fun speak(text: String) {
        if (muted || text.isBlank()) {
            onSpeakingChanged(false)
            return
        }
        if (!ttsReady) {
            pendingUtterance = text
            return
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "viva_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        pendingUtterance = null
        tts?.stop()
        mainHandler.post { onSpeakingChanged(false) }
    }

    fun startListening() {
        mainHandler.post {
            // Interrupt TTS immediately when user taps mic or orb
            stopSpeaking()
            if (!speechRecognitionAvailable) {
                onSpeechError("Speech recognition unavailable on this device. Use the quick text bar below.")
                return@post
            }

            try {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            onListeningChanged(true)
                        }

                        override fun onBeginningOfSpeech() {
                            onListeningChanged(true)
                        }

                        override fun onRmsChanged(rmsdB: Float) {
                            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                            onVoiceLevelChanged(normalized)
                        }

                        override fun onBufferReceived(buffer: ByteArray?) = Unit

                        override fun onEndOfSpeech() {
                            onListeningChanged(false)
                            onVoiceLevelChanged(0f)
                        }

                        override fun onError(error: Int) {
                            onListeningChanged(false)
                            onVoiceLevelChanged(0f)
                            val msg = when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic or type below."
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Try again or type below."
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                    "Voice recognition needs network. Use text input below."
                                else -> "Voice capture paused. Tap mic or type below."
                            }
                            onSpeechError(msg)
                        }

                        override fun onResults(results: Bundle?) {
                            onListeningChanged(false)
                            onVoiceLevelChanged(0f)
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val spoken = matches?.firstOrNull()?.trim().orEmpty()
                            if (spoken.isNotEmpty()) {
                                onTranscriptResult(spoken)
                            } else {
                                onSpeechError("Empty voice capture. Try again or type below.")
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) = Unit
                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    })
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLocale.toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, activeLocale.toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                }
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                onListeningChanged(false)
                onSpeechError("Unable to start microphone. Use text input below.")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            onListeningChanged(false)
            onVoiceLevelChanged(0f)
        }
    }

    fun release() {
        mainHandler.post {
            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
                speechRecognizer = null
            } catch (_: Exception) {
            }
            try {
                tts?.stop()
                tts?.shutdown()
                tts = null
            } catch (_: Exception) {
            }
        }
    }
}
