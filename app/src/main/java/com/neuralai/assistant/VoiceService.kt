package com.neuralai.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

class VoiceService : Service() {
    companion object {
        const val ACTION_START = "com.neuralai.assistant.START"
        const val ACTION_UPDATE = "com.neuralai.assistant.UPDATE"
        const val EXTRA_MESSAGE = "message"
        private const val CHANNEL_ID = "neural_voice"
        private const val NOTIFICATION_ID = 77
    }

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private var recognizer: SpeechRecognizer? = null
    private var active = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START && !active) {
            startForeground(NOTIFICATION_ID, buildNotification())
            active = true
            broadcast("Listening started. Ask a question.")
            listenAgain(350)
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setContentTitle("NEURAL AI is listening")
            .setContentText("Voice questions are converted to text. Replies appear in chat.")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "NEURAL AI microphone", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun listenAgain(delay: Long) {
        if (!active) return
        handler.postDelayed({
            if (!active) return@postDelayed
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                    broadcast("Speech recognition is unavailable on this device.")
                    stopSelf()
                    return@postDelayed
                }
                recognizer?.destroy()
                recognizer = SpeechRecognizer.createSpeechRecognizer(this)
                recognizer?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: android.os.Bundle?) { broadcast("Listening…") }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() { broadcast("Processing your question…") }
                    override fun onError(error: Int) { listenAgain(1200) }
                    override fun onResults(results: android.os.Bundle?) {
                        val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!spoken.isNullOrBlank()) {
                            broadcast("You: $spoken")
                            askGemini(spoken)
                        }
                        listenAgain(700)
                    }
                    override fun onPartialResults(partialResults: android.os.Bundle?) {}
                    override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
                })
                val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, getSharedPreferences("neural", MODE_PRIVATE).getString("language", "en-IN"))
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                recognizer?.startListening(speechIntent)
            } catch (e: Exception) {
                broadcast("Speech listener restarting…")
                listenAgain(1800)
            }
        }, delay)
    }

    private fun askGemini(question: String) {
        executor.execute {
            try {
                val answer = GeminiClient.ask(this, question)
                broadcast("NEURAL AI: $answer")
            } catch (e: Exception) {
                broadcast("AI error: ${e.message ?: "Please check your internet and API key."}")
            }
        }
    }

    private fun broadcast(message: String) {
        sendBroadcast(Intent(ACTION_UPDATE).setPackage(packageName).putExtra(EXTRA_MESSAGE, message))
    }

    override fun onDestroy() {
        active = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        executor.shutdownNow()
        broadcast("Listening stopped.")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
