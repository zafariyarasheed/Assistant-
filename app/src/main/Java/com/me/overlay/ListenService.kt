package com.me.overlay
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.*
import android.provider.Settings
import android.speech.*
import android.view.*

// Background me wake word sunta hai ("assistant" + kaam), phir VoiceActivity se kaam karwata hai.
class ListenService : Service(), RecognitionListener {
    private val h = Handler(Looper.getMainLooper())
    private var sr: SpeechRecognizer? = null; private var awaitUntil = 0L; private var dot: View? = null
    private val p get() = getSharedPreferences("p", 0)
    private fun wake() = p.getString("wake", "assistant")!!.lowercase().trim().ifBlank { "assistant" }
    private fun wm() = getSystemService(WindowManager::class.java)

    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == "stop") { p.edit().putBoolean("lon", false).apply(); stopSelf(); return START_NOT_STICKY }
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("l", "Assistant sun raha hai", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0, Intent(this, ListenService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "l").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Assistant sun raha hai")
            .setContentText("Bolo: \"${wake()}\" aur kaam").addAction(0, "Band karo", stop).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(2, n)
        if (!Gate.ok(this)) { p.edit().putBoolean("lon", false).apply(); stopSelf(); return START_NOT_STICKY }
        addDot()
        if (sr == null) { sr = SpeechRecognizer.createSpeechRecognizer(this); sr?.setRecognitionListener(this) }
        h.removeCallbacksAndMessages(null); h.post { begin() }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        h.removeCallbacksAndMessages(null); sr?.destroy(); sr = null
        dot?.let { try { wm().removeView(it) } catch (x: Exception) {} }; super.onDestroy()
    }
    // 1px overlay: isse Android background se VoiceActivity kholne deta hai
    private fun addDot() {
        if (dot != null || !Settings.canDrawOverlays(this)) return
        val v = View(this)
        wm().addView(v, WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT)); dot = v
    }
    private fun begin() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, p.getString("lang", "en-IN")).putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        try { sr?.startListening(i) } catch (e: Exception) { retry(1500) }
    }
    private fun retry(ms: Long) { h.postDelayed({ if (p.getBoolean("lon", false)) begin() }, ms) }
    override fun onError(e: Int) {
        if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { p.edit().putBoolean("lon", false).apply(); stopSelf(); return }
        if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || e == SpeechRecognizer.ERROR_CLIENT) sr?.cancel()
        retry(if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 200 else 1500)
    }
    override fun onResults(b: Bundle?) {
        b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { process(it.lowercase().trim()) }
        retry(300)
    }
    private fun process(t: String) {
        val w = wake(); val idx = t.indexOf(w)
        val cmd = when {
            idx >= 0 -> t.substring(idx + w.length).trim().trimStart(',', ' ')
            System.currentTimeMillis() < awaitUntil -> t
            else -> return
        }
        awaitUntil = 0
        if (cmd.isEmpty()) { // sirf naam bola: beep, agla vaakya kaam hai
            awaitUntil = System.currentTimeMillis() + 7000
            try { ToneGenerator(AudioManager.STREAM_MUSIC, 80).startTone(ToneGenerator.TONE_PROP_BEEP, 150) } catch (x: Exception) {}
            return
        }
        startActivity(Intent(this, VoiceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("cmd", cmd))
    }
    override fun onReadyForSpeech(p: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(v: Float) {}
    override fun onBufferReceived(b: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(b: Bundle?) {}
    override fun onEvent(t: Int, b: Bundle?) {}
}
