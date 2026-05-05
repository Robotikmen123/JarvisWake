package com.jarvis.wake

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import java.util.Locale
import java.util.concurrent.Executors

class WakeService : Service() {

    companion object {
        private const val TAG = "WakeService"
        private const val CHANNEL_ID = "jarvis_wake"
        private const val NOTIF_ID = 17

        const val ACTION_DETECTED   = "com.jarvis.wake.DETECTED"
        const val ACTION_LISTENING  = "com.jarvis.wake.LISTENING"
        const val ACTION_ERROR      = "com.jarvis.wake.ERROR"
        const val EXTRA_TEXT        = "text"

        // Tetikleyici kelimeler — hepsi gecmek zorunda DEGIL,
        // sadece "jarvis" gecsin yeter (yanlis tetikleme riskine karsi
        // alternatif: jarvis + (geldim/eve) ikilisini ara)
        private val TRIGGERS = listOf(
            "jarvis ben geldim",
            "jarvis geldim",
            "jarvis eve geldim",
            "jarvis ben",
        )
    }

    private var recognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sender = Executors.newSingleThreadExecutor()
    private var lastFire = 0L
    private var running = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIF_ID, buildNotif("Dinleniyor..."))
        startRecognizerLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    private fun startRecognizerLoop() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            broadcast(ACTION_ERROR, "Cihazda Google ses tanima yok")
            stopSelf()
            return
        }
        running = true
        mainHandler.post { restartListening() }
    }

    private fun restartListening() {
        if (!running) return
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(listener)
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            }
            recognizer?.startListening(intent)
            broadcast(ACTION_LISTENING, "Dinleniyor")
        } catch (e: Exception) {
            Log.e(TAG, "restartListening failed: ${e.message}", e)
            mainHandler.postDelayed({ restartListening() }, 1500)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(p0: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(p0: Float) {}
        override fun onBufferReceived(p0: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(p0: Int, p1: Bundle?) {}

        override fun onError(error: Int) {
            // No match veya speech timeout durumlari normal — yeniden basla
            mainHandler.postDelayed({ restartListening() }, 200)
        }

        override fun onPartialResults(partial: Bundle?) {
            handleResults(partial)
        }

        override fun onResults(results: Bundle?) {
            handleResults(results)
            mainHandler.postDelayed({ restartListening() }, 100)
        }
    }

    private fun handleResults(bundle: Bundle?) {
        val data = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        for (raw in data) {
            val text = raw.lowercase(Locale("tr", "TR"))
            broadcast(ACTION_LISTENING, text)
            if (matches(text)) {
                fire(text)
                return
            }
        }
    }

    private fun matches(text: String): Boolean {
        if (!text.contains("jarvis")) return false
        // jarvis + (ben veya geldim veya eve) varsa kabul et
        return TRIGGERS.any { text.contains(it) } ||
                (text.contains("jarvis") && (text.contains("geldim") || text.contains("eve")))
    }

    private fun fire(text: String) {
        val now = System.currentTimeMillis()
        if (now - lastFire < 5_000) return  // 5 sn icinde tekrar tetikleme
        lastFire = now

        val prefs = getSharedPreferences("jarvis_wake", Context.MODE_PRIVATE)
        val mac   = prefs.getString("mac", "D8-43-AE-5F-CC-34") ?: "D8-43-AE-5F-CC-34"
        val bcst  = prefs.getString("broadcast", "192.168.1.255") ?: "192.168.1.255"

        sender.execute { WolSender.send(mac, bcst) }
        broadcast(ACTION_DETECTED, text)
        updateNotif("PC uyandiriliyor: \"$text\"")
        mainHandler.postDelayed({ updateNotif("Dinleniyor...") }, 4000)
    }

    private fun broadcast(action: String, text: String) {
        sendBroadcast(Intent(action).apply {
            setPackage(packageName)
            putExtra(EXTRA_TEXT, text)
        })
    }

    // -------- Notification --------

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Jarvis Wake",
                    NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotif(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Jarvis Wake")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    private fun updateNotif(text: String) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotif(text))
    }
}
