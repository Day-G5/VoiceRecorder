package com.dextral.recorder.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.dextral.recorder.core.QualityPreset
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Reads the microphone on its own thread and streams it to a [PcmSink]. Pause really stops the AudioRecord
 * (the mic indicator goes off) and resume restarts it. Elapsed time is counted from samples, so pauses are excluded.
 */
class RecorderEngine(
    private val preset: QualityPreset,
    private val file: File,
    private val onProgress: (elapsedMs: Long, level: Float) -> Unit,
    private val onError: (String) -> Unit,
) {
    @Volatile private var paused = false
    @Volatile private var stopped = false
    private val lock = Object()
    private var thread: Thread? = null
    private var record: AudioRecord? = null
    private var sink: PcmSink? = null

    /** Returns false (and releases everything) when the microphone or encoder cannot be opened. */
    @SuppressLint("MissingPermission") // checked by the service before starting
    fun start(): Boolean {
        try {
            val minBuf = AudioRecord.getMinBufferSize(preset.sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) return false
            val rec = AudioRecord(
                MediaRecorder.AudioSource.MIC, preset.sampleRate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf * 2, 16 * 1024),
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return false }
            record = rec
            sink = PcmSink.create(preset, file)
            rec.startRecording()
            if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) { cleanup(); return false }
        } catch (e: Exception) {
            cleanup()
            return false
        }
        thread = Thread(::loop, "recorder-engine").also { it.start() }
        return true
    }

    private fun cleanup() {
        runCatching { record?.release() }
        runCatching { sink?.close() }
        record = null
        sink = null
    }

    private fun loop() {
        val rec = record!!
        val s = sink!!
        val buf = ShortArray(2048)
        var samples = 0L
        var lastFlush = System.currentTimeMillis()
        try {
            while (!stopped) {
                if (paused) {
                    rec.stop()
                    s.flush()
                    onProgress(samples * 1000 / preset.sampleRate, 0f)
                    synchronized(lock) { while (paused && !stopped) lock.wait() }
                    if (stopped) break
                    rec.startRecording()
                    continue
                }
                val n = rec.read(buf, 0, buf.size)
                if (n < 0) { onError("Microphone error ($n)"); break }
                if (n == 0) continue
                s.write(buf, n)
                samples += n
                onProgress(samples * 1000 / preset.sampleRate, level(buf, n))
                val now = System.currentTimeMillis()
                if (now - lastFlush > 1000) { s.flush(); lastFlush = now }
            }
        } catch (e: Exception) {
            onError(e.message ?: "Recording failed")
        } finally {
            runCatching { rec.stop() }
            rec.release()
            runCatching { s.close() }
        }
    }

    private fun level(buf: ShortArray, n: Int): Float {
        var peak = 0
        for (i in 0 until n) peak = maxOf(peak, abs(buf[i].toInt()))
        return sqrt(peak / 32768f).coerceIn(0f, 1f) // sqrt makes quiet speech visible
    }

    fun pause() { paused = true }

    fun resume() = synchronized(lock) { paused = false; lock.notifyAll() }

    /** Blocks until the file is closed (a second at most normally). */
    fun stop() {
        stopped = true
        synchronized(lock) { lock.notifyAll() }
        thread?.join(5000)
    }
}
