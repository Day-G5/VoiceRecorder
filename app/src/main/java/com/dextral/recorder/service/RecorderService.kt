package com.dextral.recorder.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dextral.recorder.MainActivity
import com.dextral.recorder.R
import com.dextral.recorder.RecorderApp
import com.dextral.recorder.audio.AudioFiles
import com.dextral.recorder.audio.RecorderEngine
import com.dextral.recorder.core.Fmt
import com.dextral.recorder.core.QualityPreset
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Foreground service (type microphone) that owns the recording, so it continues with the screen off or the app in the background.
 * Audio is streamed to a ".part" file as it is recorded; [stopAndSave] turns it into the final file. A kill mid-recording
 * leaves the part file, which is recovered at the next launch.
 */
class RecorderService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var engine: RecorderEngine? = null
    private var partFile: File? = null
    private var finalName: String? = null
    private var preset = QualityPreset.AAC_128
    private var wakeLock: PowerManager.WakeLock? = null
    private var focusRequest: AudioFocusRequest? = null
    private val tick = object : Runnable {
        override fun run() {
            if (engine != null) { notifyNow(); main.postDelayed(this, 1000) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start(QualityPreset.fromName(intent.getStringExtra(EXTRA_PRESET)))
            ACTION_PAUSE -> pause(interrupted = false)
            ACTION_RESUME -> resume()
            ACTION_STOP -> stopAndSave()
            ACTION_TOGGLE -> if (RecorderState.state.value.status == Status.PAUSED) resume() else pause(false)
            else -> Unit
        }
        if (engine == null && RecorderState.state.value.status == Status.IDLE) stopSelf()
        return START_NOT_STICKY // never restart on our own: a silent restart would record without the user knowing
    }

    private fun start(p: QualityPreset) {
        // startForegroundService() requires startForeground() promptly, whatever happens next.
        try {
            enterForeground(buildNotification("Starting…", paused = false))
        } catch (e: Exception) { // e.g. SecurityException on API 34+ when the mic permission was revoked meanwhile
            fail("Could not start recording: ${e.message}")
            return
        }
        if (engine != null || RecorderState.state.value.status == Status.SAVING) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            fail("Microphone permission is needed to record.")
            return
        }
        preset = p
        val repo = (application as RecorderApp).container.repo
        val (part, name) = repo.newPartFile(p)
        val e = RecorderEngine(p, part, ::onProgress) { msg -> main.post { onEngineError(msg) } }
        if (!e.start()) {
            part.delete(); repo.releasePart(part)
            fail("Could not open the microphone. Is another app using it?")
            return
        }
        engine = e; partFile = part; finalName = name
        RecorderState.clearLevels()
        RecorderState.update { RecState(Status.RECORDING, 0, false, p) }
        requestFocus()
        acquireWakeLock()
        main.post(tick)
    }

    private fun fail(msg: String) {
        RecorderState.update { RecState() }
        RecorderState.emit(RecorderState.Event.Message(msg))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun onEngineError(msg: String) {
        if (engine != null) {
            RecorderState.emit(RecorderState.Event.Message("Recording stopped: $msg. What was recorded is saved."))
            stopAndSave()
        }
    }

    private fun onProgress(elapsedMs: Long, level: Float) { // engine thread
        RecorderState.pushLevel(level)
        RecorderState.update { it.copy(elapsedMs = elapsedMs) }
    }

    private fun pause(interrupted: Boolean) {
        val e = engine ?: return
        if (RecorderState.state.value.status != Status.RECORDING) return
        e.pause()
        RecorderState.update { it.copy(status = Status.PAUSED, interrupted = interrupted) }
        notifyNow()
    }

    private fun resume() {
        val e = engine ?: return
        if (RecorderState.state.value.status != Status.PAUSED) return
        requestFocus()
        e.resume()
        RecorderState.update { it.copy(status = Status.RECORDING, interrupted = false) }
        notifyNow()
    }

    private fun stopAndSave() {
        val e = engine ?: run { stopSelf(); return }
        engine = null
        main.removeCallbacks(tick)
        RecorderState.update { it.copy(status = Status.SAVING) }
        val part = partFile!!
        val name = finalName!!
        val wav = preset.wav
        val app = application as RecorderApp
        worker.execute {
            e.stop()
            val repo = app.container.repo
            val ok = AudioFiles.finish(part, File(repo.dir, name), wav)
            if (ok) repo.releasePart(part) // on failure the part stays registered until the next launch recovers it
            if (ok) app.container.ads.countSavedRecording()
            else RecorderState.emit(RecorderState.Event.Message("Saving failed. The raw audio is kept and will be recovered on next launch."))
            main.post {
                abandonFocus()
                releaseWakeLock()
                RecorderState.update { RecState(preset = preset) }
                RecorderState.clearLevels()
                if (ok) RecorderState.emit(RecorderState.Event.Saved(name))
                scope.launch { repo.refresh() }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    // ---- audio focus: a call or another app taking audio pauses the recording; the user resumes it ----

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pause(interrupted = true)
            else -> Unit // never auto-resume: the user decides when recording continues
        }
    }

    private fun requestFocus() {
        val am = getSystemService(AudioManager::class.java)
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener(focusListener, main)
            .build()
        focusRequest = req
        am.requestAudioFocus(req) // if denied we still record; focus loss callbacks are best effort
    }

    private fun abandonFocus() {
        focusRequest?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "recorder:rec").apply { acquire(12 * 60 * 60 * 1000L) }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    // ---- notification ----

    private fun enterForeground(n: Notification) {
        createChannel()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, n, type)
    }

    private fun notifyNow() {
        val s = RecorderState.state.value
        val text = when {
            s.status == Status.PAUSED && s.interrupted -> "Paused (interrupted) · ${Fmt.duration(s.elapsedMs)}"
            s.status == Status.PAUSED -> "Paused · ${Fmt.duration(s.elapsedMs)}"
            else -> "Recording · ${Fmt.duration(s.elapsedMs)}"
        }
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text, s.status == Status.PAUSED))
    }

    private fun buildNotification(text: String, paused: Boolean): Notification {
        fun action(a: String, req: Int) = PendingIntent.getService(
            this, req, Intent(this, RecorderService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, if (paused) "Resume" else "Pause", action(if (paused) ACTION_RESUME else ACTION_PAUSE, 1))
            .addAction(0, "Stop", action(ACTION_STOP, 2))
            .build()
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Recording", NotificationManager.IMPORTANCE_LOW))
        }
    }

    override fun onDestroy() {
        // The system is tearing us down while recording (e.g. a kill): close the file so the data is as intact as possible.
        engine?.let { e ->
            engine = null
            val part = partFile
            val name = finalName
            val wav = preset.wav
            val app = application as RecorderApp
            worker.execute { // never block the main thread here
                e.stop()
                if (part != null && name != null && AudioFiles.finish(part, File(app.container.repo.dir, name), wav)) {
                    app.container.repo.releasePart(part)
                    app.container.ads.countSavedRecording()
                }
            }
        }
        main.removeCallbacks(tick)
        abandonFocus()
        releaseWakeLock()
        if (RecorderState.isActive) RecorderState.update { RecState() }
        worker.shutdown()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.dextral.recorder.START"
        const val ACTION_PAUSE = "com.dextral.recorder.PAUSE"
        const val ACTION_RESUME = "com.dextral.recorder.RESUME"
        const val ACTION_STOP = "com.dextral.recorder.STOP"
        const val ACTION_TOGGLE = "com.dextral.recorder.TOGGLE"
        const val EXTRA_PRESET = "preset"
        private const val CHANNEL = "recording"
        private const val NOTIF_ID = 1

        fun start(context: Context, preset: QualityPreset) {
            ContextCompat.startForegroundService(
                context, Intent(context, RecorderService::class.java).setAction(ACTION_START).putExtra(EXTRA_PRESET, preset.name),
            )
        }

        fun send(context: Context, action: String) {
            context.startService(Intent(context, RecorderService::class.java).setAction(action))
        }
    }
}
