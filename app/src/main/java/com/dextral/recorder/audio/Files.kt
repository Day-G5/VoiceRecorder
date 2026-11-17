package com.dextral.recorder.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import com.dextral.recorder.core.Adts
import com.dextral.recorder.core.AdtsReader
import com.dextral.recorder.core.PartFile
import com.dextral.recorder.core.RecordingNames
import com.dextral.recorder.core.Recovery
import com.dextral.recorder.core.RecoveryAction
import com.dextral.recorder.core.TrimMath
import com.dextral.recorder.core.TrimRange
import com.dextral.recorder.core.Wav
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** File-level audio operations: finishing, recovering, measuring and trimming recordings. */
object AudioFiles {
    /** ADTS stream -> M4A (no re-encode). Returns false when the stream holds no frames. */
    fun adtsToM4a(adts: File, out: File): Boolean {
        val tmp = File(out.path + ".tmp") // never leave a half-written file under the final name
        tmp.delete()
        val ok = try {
            muxAdts(adts, tmp)
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
        if (!ok || tmp.length() == 0L || !tmp.renameTo(out)) {
            tmp.delete()
            return false
        }
        return true
    }

    private fun muxAdts(adts: File, out: File): Boolean {
        BufferedInputStream(FileInputStream(adts), 64 * 1024).use { input ->
            val reader = AdtsReader(input)
            val first = reader.next() ?: return false
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, reader.sampleRate, reader.channels)
            format.setByteBuffer("csd-0", ByteBuffer.wrap(Adts.audioSpecificConfig(reader.sampleRate, reader.channels)))
            val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var started = false
            try {
                val track = muxer.addTrack(format)
                muxer.start()
                started = true
                val frameUs = Adts.frameDurationUs(reader.sampleRate)
                val info = MediaCodec.BufferInfo()
                var n = 0L
                var payload: ByteArray? = first
                while (payload != null) {
                    info.set(0, payload.size, n * frameUs, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    muxer.writeSampleData(track, ByteBuffer.wrap(payload), info)
                    n++
                    payload = reader.next()
                }
                muxer.stop() // writes the moov box: a failure here must NOT count as success
                started = false
            } finally {
                if (started) runCatching { muxer.stop() }
                runCatching { muxer.release() }
            }
        }
        return true
    }

    /** Patches the WAV header of an unfinished/finished file to match its real length. */
    fun fixWavHeader(file: File): Boolean {
        RandomAccessFile(file, "rw").use { raf ->
            if (raf.length() < Wav.HEADER_SIZE) return false
            val h = ByteArray(Wav.HEADER_SIZE)
            raf.readFully(h)
            val info = Wav.parse(h) ?: return false
            val data = Wav.recoveredDataLength(raf.length(), info.blockAlign)
            raf.seek(0)
            raf.write(Wav.header(data, info.sampleRate, info.channels, info.bitsPerSample))
            raf.setLength(Wav.HEADER_SIZE + data)
        }
        return true
    }

    /** Finishes a stream file into [target]; deletes the stream on success. */
    fun finish(part: File, target: File, wav: Boolean): Boolean {
        val ok = try {
            if (wav) {
                fixWavHeader(part) && part.renameTo(target)
            } else {
                adtsToM4a(part, target).also { if (!it) target.delete() }
            }
        } catch (e: Exception) {
            target.delete()
            File(target.path + ".tmp").delete()
            false
        }
        if (ok && !wav) part.delete()
        return ok
    }

    /** Recovers every leftover ".part" file in [dir] (skipping the active ones from [skip]). Returns the number of recordings recovered. */
    fun recoverAll(dir: File, skip: () -> Set<String>): Int {
        val files = dir.listFiles() ?: return 0
        files.filter { it.name.endsWith(".tmp") }.forEach { it.delete() } // interrupted remux leftovers (the .part is intact)
        val skipNames = skip() // read AFTER listing: a part file seen in the listing was registered before it was created
        val parts = files.filter { it.isFile && RecordingNames.isPart(it.name) && it.name !in skipNames }.map { PartFile(it.name, it.length()) }
        val existing = files.filter { !RecordingNames.isPart(it.name) }.map { it.name }.toSet()
        var recovered = 0
        for (action in Recovery.plan(parts, existing)) {
            when (action) {
                is RecoveryAction.Discard -> File(dir, action.part).delete()
                is RecoveryAction.Recover -> {
                    val part = File(dir, action.part)
                    if (finish(part, File(dir, action.target), action.wav)) recovered++
                    else part.renameTo(File(dir, action.part.replace(RecordingNames.PART_MARK + ".", ".unreadable."))) // keep unreadable data out of the way, never delete it
                }
            }
        }
        return recovered
    }

    fun durationMs(file: File): Long {
        if (file.extension.equals("wav", true)) {
            return runCatching {
                val h = ByteArray(Wav.HEADER_SIZE)
                FileInputStream(file).use { it.read(h) }
                Wav.parse(h)?.let { Wav.durationMs(Wav.recoveredDataLength(file.length(), it.blockAlign), it) } ?: 0L
            }.getOrDefault(0L)
        }
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.path)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            runCatching { r.release() }
        }
    }

    /** Copies [range] of [src] into [dst] as a new file. M4A: samples are copied without re-encoding. WAV: bytes are copied. */
    fun trim(src: File, dst: File, range: TrimRange): Boolean = try {
        if (src.extension.equals("wav", true)) trimWav(src, dst, range) else trimM4a(src, dst, range)
    } catch (e: Exception) {
        dst.delete()
        false
    }

    private fun trimWav(src: File, dst: File, range: TrimRange): Boolean {
        RandomAccessFile(src, "r").use { raf ->
            val h = ByteArray(Wav.HEADER_SIZE)
            raf.readFully(h)
            val info = Wav.parse(h) ?: return false
            val total = Wav.recoveredDataLength(raf.length(), info.blockAlign)
            val (off, len) = TrimMath.pcmByteRange(range, info.sampleRate, info.blockAlign, total)
            if (len <= 0) return false
            dst.outputStream().buffered().use { out ->
                out.write(Wav.header(len, info.sampleRate, info.channels, info.bitsPerSample))
                raf.seek(Wav.HEADER_SIZE + off)
                val buf = ByteArray(64 * 1024)
                var left = len
                while (left > 0) {
                    val n = raf.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n < 0) break
                    out.write(buf, 0, n)
                    left -= n
                }
            }
        }
        return true
    }

    private fun trimM4a(src: File, dst: File, range: TrimRange): Boolean {
        val ex = MediaExtractor()
        ex.setDataSource(src.path)
        var track = -1
        for (i in 0 until ex.trackCount) {
            if (ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { track = i; break }
        }
        if (track < 0) { ex.release(); return false }
        ex.selectTrack(track)
        val muxer = MediaMuxer(dst.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        var written = 0
        try {
            val out = muxer.addTrack(ex.getTrackFormat(track))
            muxer.start()
            started = true
            val startUs = range.startMs * 1000
            val endUs = range.endMs * 1000
            ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val buf = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            var firstUs = -1L
            while (true) {
                buf.clear()
                val size = ex.readSampleData(buf, 0)
                if (size < 0) break
                val t = ex.sampleTime
                if (t > endUs) break
                if (t >= startUs) {
                    if (firstUs < 0) firstUs = t
                    info.set(0, size, TrimMath.shiftedUs(t, firstUs), MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    muxer.writeSampleData(out, buf, info)
                    written++
                }
                ex.advance()
            }
            muxer.stop()
            started = false
        } finally {
            if (started) runCatching { muxer.stop() }
            runCatching { muxer.release() }
            ex.release()
        }
        if (written == 0) dst.delete()
        return written > 0
    }
}
