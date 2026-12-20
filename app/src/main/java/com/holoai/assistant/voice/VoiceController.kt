package com.holoai.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Hands-free talking: speech-to-text via [SpeechRecognizer] and
 * text-to-speech via [TextToSpeech]. All callbacks are posted to the main thread.
 */
class VoiceController(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var savedVolumes: Map<Int, Int>? = null

    private val startListeningRunnable = Runnable { actuallyStartListening() }

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

    @Volatile
    private var ttsReady = false
    private var pendingSpeakText: String? = null
    private var pendingSpeakDone: (() -> Unit)? = null
    private var currentSpeakDone: (() -> Unit)? = null

    private var speechResult: ((String) -> Unit)? = null
    private var speechError: ((Int) -> Unit)? = null

    var onListeningChanged: ((Boolean) -> Unit)? = null
    var onSpeakingChanged: ((Boolean) -> Unit)? = null

    private val utteranceListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            mainHandler.post { onSpeakingChanged?.invoke(true) }
        }

        override fun onDone(utteranceId: String?) = finishSpeaking()

        override fun onError(utteranceId: String?) = finishSpeaking()

        override fun onError(utteranceId: String?, errorCode: Int) = finishSpeaking()
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            // Do not restore volumes here: the recognizer's end beep plays around
            // result delivery, after this callback. Restore on results/error.
            mainHandler.post { onListeningChanged?.invoke(false) }
        }

        override fun onError(error: Int) {
            restoreStreamsAfterListening()
            mainHandler.post { onListeningChanged?.invoke(false) }
            speechError?.invoke(error)
        }

        override fun onResults(results: Bundle?) {
            restoreStreamsAfterListening()
            mainHandler.post { onListeningChanged?.invoke(false) }
            val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            speechResult?.invoke(texts?.firstOrNull().orEmpty())
        }

        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    init {
        initTts()
    }

    fun isRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    fun listen(onResult: (String) -> Unit, onError: (Int) -> Unit) {
        speechResult = onResult
        speechError = onError
        if (!isRecognitionAvailable()) {
            mainHandler.post { onListeningChanged?.invoke(false) }
            onError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)
            return
        }
        // Briefly mute the streams the recognition service beeps on, then start
        // listening a moment later so the start beep is silenced. Volumes are
        // restored as soon as speech ends/errors/returns a result.
        muteStreamsForListening()
        mainHandler.removeCallbacks(startListeningRunnable)
        mainHandler.postDelayed(startListeningRunnable, 250)
    }

    private fun actuallyStartListening() {
        try {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                    setRecognitionListener(recognitionListener)
                }
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toString())
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            recognizer?.startListening(intent)
            mainHandler.post { onListeningChanged?.invoke(true) }
        } catch (_: Exception) {
            restoreStreamsAfterListening()
            mainHandler.post { onListeningChanged?.invoke(false) }
            speechError?.invoke(SpeechRecognizer.ERROR_CLIENT)
        }
    }

    private fun muteStreamsForListening() {
        val am = audioManager ?: return
        if (savedVolumes != null) return
        // STREAM_MUSIC included: modern Google recognizer beeps on the media
        // stream. Media is muted only while a listen session is active and is
        // restored on result/error/stop, so TTS replies are never silenced.
        val streams = listOf(
            AudioManager.STREAM_SYSTEM,
            AudioManager.STREAM_NOTIFICATION,
            AudioManager.STREAM_RING,
            AudioManager.STREAM_MUSIC
        )
        savedVolumes = streams.associateWith { stream ->
            try {
                am.getStreamVolume(stream)
            } catch (_: Exception) {
                0
            }
        }
        streams.forEach { stream ->
            try {
                am.setStreamVolume(stream, 0, 0)
            } catch (_: Exception) {
            }
        }
    }

    private fun restoreStreamsAfterListening() {
        val am = audioManager ?: return
        val saved = savedVolumes ?: return
        savedVolumes = null
        saved.forEach { (stream, volume) ->
            try {
                am.setStreamVolume(stream, volume, 0)
            } catch (_: Exception) {
            }
        }
    }

    fun stopListening() {
        mainHandler.removeCallbacks(startListeningRunnable)
        restoreStreamsAfterListening()
        try {
            recognizer?.cancel()
        } catch (_: Exception) {
        }
        mainHandler.post { onListeningChanged?.invoke(false) }
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (!ttsReady) {
            initTts()
            pendingSpeakText = text
            pendingSpeakDone = onDone
            mainHandler.post { onSpeakingChanged?.invoke(true) }
            return
        }
        speakNow(text, onDone)
    }

    fun stopSpeaking() {
        currentSpeakDone = null
        pendingSpeakText = null
        pendingSpeakDone = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        mainHandler.post { onSpeakingChanged?.invoke(false) }
    }

    fun release() {
        mainHandler.removeCallbacks(startListeningRunnable)
        restoreStreamsAfterListening()
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ttsReady = false
    }

    private fun initTts() {
        if (tts != null) return
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                try {
                    tts?.language = Locale.getDefault()
                } catch (_: Exception) {
                }
                val text = pendingSpeakText
                val done = pendingSpeakDone
                pendingSpeakText = null
                pendingSpeakDone = null
                if (!text.isNullOrBlank()) {
                    speakNow(text, done)
                } else {
                    done?.invoke()
                }
            } else {
                val done = pendingSpeakDone
                pendingSpeakText = null
                pendingSpeakDone = null
                mainHandler.post { onSpeakingChanged?.invoke(false) }
                done?.invoke()
            }
        }
        tts?.setOnUtteranceProgressListener(utteranceListener)
    }

    private fun speakNow(text: String, onDone: (() -> Unit)?) {
        currentSpeakDone = onDone
        mainHandler.post { onSpeakingChanged?.invoke(true) }
        val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "holo_reply")
        if (result == TextToSpeech.ERROR) {
            currentSpeakDone = null
            mainHandler.post { onSpeakingChanged?.invoke(false) }
            onDone?.invoke()
        }
    }

    private fun finishSpeaking() {
        val done = currentSpeakDone
        currentSpeakDone = null
        mainHandler.post {
            onSpeakingChanged?.invoke(false)
            done?.invoke()
        }
    }
}
